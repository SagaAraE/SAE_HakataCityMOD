package hakatacity.broadcast.server;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import hakatacity.broadcast.BroadcastType;
import hakatacity.broadcast.item.ItemConductorMic;
import hakatacity.broadcast.item.ItemStationMic;
import hakatacity.broadcast.remote.RemoteBroadcastServer;
import hakatacity.broadcast.station.StationRegistry;
import hakatacity.broadcast.train.TrainCompat;
import hakatacity.core.BroadcastPermission;
import hakatacity.core.ServerConfig;
import hakatacity.core.ServerTasks;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgVoiceDenied;
import hakatacity.network.MsgVoiceEndOut;
import hakatacity.network.MsgVoiceFrames;
import hakatacity.network.MsgVoiceOut;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * 放送の中継（サーバー側）。
 * 通信スレッドから届いた「開始・音声・終了」をいったん待ち行列に積み、サーバーのtickで処理する。
 *  ・開始時と5tickごとに、権限・手に持ったマイク・車掌の位置（車内放送）を確認する。満たさなければ止める
 *  ・音声は、聞かせる相手（車内放送：編成の近く、駅放送：そのチャンネルのスピーカーの範囲内）にだけ送る
 *  ・放送している本人も、聞かせる範囲にいれば自分の放送が聞こえる
 */
public class VoiceServer {

    private static final int KIND_START = 0;
    private static final int KIND_FRAMES = 1;
    private static final int KIND_END = 2;

    /** 確認の間隔（tick） */
    private static final int CHECK_TICKS = 5;
    /** 音声が途切れてから放送を終わりにするまで（tick） */
    private static final int TIMEOUT_TICKS = 40;
    /** 1秒（20tick）あたりに受け付ける音声の数の上限（本来は50） */
    private static final int MAX_FRAMES_PER_SECOND = 70;
    /** 車内放送の相手を探すときの余裕（ブロック） */
    private static final double TRAIN_SEARCH_MARGIN = 3.0D;
    /** 駅放送で、範囲より少し外の人にも送っておく余裕（ブロック。動いた直後に途切れないように） */
    private static final double STATION_SEND_MARGIN = 2.0D;
    /** 車外放送が届く距離（車両の側面から、ブロック） */
    public static final double OUTSIDE_RANGE = 16.0D;
    /** 車外放送で、車掌が車両の中心線からこれ以上離れていないと放送できない（ブロック） */
    private static final double OUTSIDE_MIN_SIDE = 0.3D;
    /** 1人に送るスピーカーの数の上限 */
    private static final int MAX_SPEAKERS_PER_LISTENER = 64;

    private static final class Event {
        final EntityPlayerMP player;
        final int kind;
        final byte type;
        final int seq;
        final List<byte[]> frames;

        Event(EntityPlayerMP player, int kind, byte type, int seq, List<byte[]> frames) {
            this.player = player;
            this.kind = kind;
            this.type = type;
            this.seq = seq;
            this.frames = frames;
        }
    }

    private static final class Session {
        final EntityPlayerMP player;
        final byte type;
        List<String> channels = new ArrayList<String>();
        List<Entity> cars = new ArrayList<Entity>();
        float[] halfLengths = new float[0];
        /** 車外放送で放送する側の向き（水平の単位ベクトル） */
        float sideX, sideZ;
        final List<byte[]> pending = new ArrayList<byte[]>();
        int pendingSeq = -1;
        int lastFrameTick;
        int windowStart;
        int windowCount;
        /** これまでに音声を送った相手（終了の知らせを送るため） */
        final Set<EntityPlayerMP> listeners = new HashSet<EntityPlayerMP>();

        Session(EntityPlayerMP player, byte type) {
            this.player = player;
            this.type = type;
        }
    }

    private static final ConcurrentLinkedQueue<Event> EVENTS = new ConcurrentLinkedQueue<Event>();
    private static final Map<UUID, Session> SESSIONS = new HashMap<UUID, Session>();
    private static int tick;
    private static boolean recheckRequested;

    // ---------------------------------------------------------------- 通信スレッドから

    public static void onStart(EntityPlayerMP player, byte type) {
        EVENTS.add(new Event(player, KIND_START, type, 0, null));
    }

    public static void onFrames(EntityPlayerMP player, int seq, List<byte[]> frames) {
        EVENTS.add(new Event(player, KIND_FRAMES, (byte) 0, seq, frames));
    }

    public static void onEnd(EntityPlayerMP player) {
        EVENTS.add(new Event(player, KIND_END, (byte) 0, 0, null));
    }

    /** /hosomod で切り替えた直後に呼ぶ。次のtickで全員の放送を確認し直す。 */
    public static void recheckAll() {
        recheckRequested = true;
    }

    // ---------------------------------------------------------------- サーバーのtick

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        tick++;
        ServerTasks.runAll();

        Event e;
        int guard = 0;
        while ((e = EVENTS.poll()) != null && guard++ < 5000) {
            handle(e);
        }

        boolean recheck = recheckRequested;
        recheckRequested = false;
        Iterator<Session> it = SESSIONS.values().iterator();
        List<Session> ended = new ArrayList<Session>();
        while (it.hasNext()) {
            Session s = it.next();
            if (tick - s.lastFrameTick > TIMEOUT_TICKS || s.player.isDead
                    || s.player.playerNetServerHandler == null) {
                ended.add(s);
                it.remove();
                continue;
            }
            if (recheck || tick % CHECK_TICKS == 0) {
                String reason = validate(s);
                if (reason != null) {
                    deny(s.player, reason);
                    ended.add(s);
                    it.remove();
                    continue;
                }
            }
            if (!s.pending.isEmpty()) {
                relay(s);
                s.pending.clear();
                s.pendingSeq = -1;
            }
        }
        for (Session s : ended) {
            finish(s);
        }
        RemoteBroadcastServer.tick();
        hakatacity.core.DoorChime.tick();
    }

    private static void handle(Event e) {
        UUID id = e.player.getUniqueID();
        if (e.kind == KIND_START) {
            Session old = SESSIONS.remove(id);
            if (old != null) {
                finish(old);
            }
            if (!BroadcastType.isValid(e.type)) {
                return;
            }
            Session s = new Session(e.player, e.type);
            s.lastFrameTick = tick;
            s.windowStart = tick;
            String reason = validate(s);
            if (reason != null) {
                deny(e.player, reason);
                return;
            }
            SESSIONS.put(id, s);
        } else if (e.kind == KIND_FRAMES) {
            Session s = SESSIONS.get(id);
            if (s == null || e.frames == null || e.frames.isEmpty()) {
                return;
            }
            if (tick - s.windowStart >= 20) {
                s.windowStart = tick;
                s.windowCount = 0;
            }
            s.lastFrameTick = tick;
            for (byte[] f : e.frames) {
                if (s.windowCount >= MAX_FRAMES_PER_SECOND || s.pending.size() >= MsgVoiceFrames.MAX_FRAMES) {
                    break; // 多すぎる分は捨てる
                }
                if (s.pendingSeq < 0) {
                    s.pendingSeq = e.seq;
                }
                s.pending.add(f);
                s.windowCount++;
            }
        } else if (e.kind == KIND_END) {
            Session s = SESSIONS.remove(id);
            if (s != null) {
                if (!s.pending.isEmpty()) {
                    relay(s);
                }
                finish(s);
            }
        }
    }

    /** 放送を続けてよいか確認する。だめなら理由（翻訳キー）を返す。車内放送ならここで編成を調べ直す。 */
    private static String validate(Session s) {
        EntityPlayerMP p = s.player;
        if (s.type == BroadcastType.PROXIMITY) {
            return null; // 近接ボイスチャットは誰でも使える
        }
        if (!BroadcastPermission.canBroadcast(p)) {
            return "sae_hakatacity.msg.noPermission";
        }
        ItemStack held = p.getHeldItem();
        if (BroadcastType.isConductor(s.type)) {
            if (held == null || !(held.getItem() instanceof ItemConductorMic)) {
                return "sae_hakatacity.msg.holdConductorMic";
            }
            if (!TrainCompat.available()) {
                return "sae_hakatacity.msg.noTrainMod";
            }
            Entity car = TrainCompat.findConductorCar(p, ServerConfig.conductorZone);
            if (car == null) {
                return "sae_hakatacity.msg.notCrewPosition";
            }
            if (s.type == BroadcastType.TRAIN_OUTSIDE) {
                // 車掌が車両の中心線より左右どちらにいるかで、放送する側を決める（中心付近なら放送できない）
                double[] axis = TrainCompat.getAxis(car);
                double px = axis[1], pz = -axis[0];
                double side = (p.posX - car.posX) * px + (p.posZ - car.posZ) * pz;
                if (Math.abs(side) < OUTSIDE_MIN_SIDE) {
                    return "sae_hakatacity.msg.outsideCenter";
                }
                double sign = side > 0.0D ? 1.0D : -1.0D;
                s.sideX = (float) (px * sign);
                s.sideZ = (float) (pz * sign);
            }
            s.cars = TrainCompat.getFormationCars(car);
            s.halfLengths = new float[s.cars.size()];
            for (int i = 0; i < s.cars.size(); i++) {
                s.halfLengths[i] = TrainCompat.getHalfLength(s.cars.get(i));
            }
            return null;
        }
        if (held == null || !(held.getItem() instanceof ItemStationMic)) {
            return "sae_hakatacity.msg.holdStationMic";
        }
        List<String> chs = ItemStationMic.getSelection(held).active();
        if (chs.isEmpty()) {
            return "sae_hakatacity.msg.noChannel";
        }
        StationRegistry reg = StationRegistry.get(p.worldObj);
        List<String> existing = new ArrayList<String>();
        for (String ch : chs) {
            if (reg.hasChannel(ch)) {
                existing.add(ch);
            }
        }
        if (existing.isEmpty()) {
            return "sae_hakatacity.msg.channelNotFound";
        }
        s.channels = existing;
        return null;
    }

    private static void deny(EntityPlayerMP player, String reason) {
        player.addChatMessage(new ChatComponentTranslation(reason));
        HakataNetwork.CHANNEL.sendTo(new MsgVoiceDenied(), player);
    }

    /** 放送の終わりを、これまでの相手に知らせる。 */
    private static void finish(Session s) {
        sendEnd(s.player.getEntityId(), s.listeners);
    }

    // ---------------------------------------------------------------- 聞かせる相手を決めて送る

    private static void relay(Session s) {
        if (s.type == BroadcastType.PROXIMITY) {
            relayProximity(s);
        } else if (BroadcastType.isConductor(s.type)) {
            relayTrain(s);
        } else {
            relayStation(s);
        }
    }

    private static MsgVoiceOut baseMessage(Session s) {
        MsgVoiceOut m = new MsgVoiceOut();
        m.speakerId = s.player.getEntityId();
        m.type = s.type;
        m.firstSeq = s.pendingSeq;
        m.frames = new ArrayList<byte[]>(s.pending);
        return m;
    }

    private static void relayTrain(Session s) {
        if (s.cars.isEmpty()) {
            return;
        }
        MsgVoiceOut m = baseMessage(s);
        // MC通話では、乗務員室とみなす範囲（ブロック）を送る
        m.leak = (float) (s.type == BroadcastType.CREW_CALL ? ServerConfig.conductorZone : ServerConfig.trainLeak);
        m.carIds = new int[s.cars.size()];
        for (int i = 0; i < s.cars.size(); i++) {
            m.carIds[i] = s.cars.get(i).getEntityId();
        }
        m.halfLengths = s.halfLengths;
        m.sideX = s.sideX;
        m.sideZ = s.sideZ;

        boolean call = s.type == BroadcastType.CREW_CALL;
        double reach = (s.type == BroadcastType.TRAIN_OUTSIDE ? OUTSIDE_RANGE : call ? 0.0D : ServerConfig.trainLeak)
                + TRAIN_SEARCH_MARGIN;
        for (Object o : s.player.worldObj.playerEntities) {
            EntityPlayerMP l = (EntityPlayerMP) o;
            if (call && l == s.player) {
                continue; // MC通話では、話している本人には返さない
            }
            for (int i = 0; i < s.cars.size(); i++) {
                Entity car = s.cars.get(i);
                double r = s.halfLengths[i] + reach;
                if (l.getDistanceSqToEntity(car) <= r * r) {
                    HakataNetwork.CHANNEL.sendTo(m, l);
                    s.listeners.add(l);
                    break;
                }
            }
        }
    }

    /** 近接ボイスチャット：同じワールドで、話している人から聞こえる距離以内の人（本人を除く）へ送る。 */
    private static void relayProximity(Session s) {
        MsgVoiceOut m = baseMessage(s);
        double range = ServerConfig.voiceChatRange;
        m.leak = (float) range;
        double r = range + 2.0D;
        for (Object o : s.player.worldObj.playerEntities) {
            EntityPlayerMP l = (EntityPlayerMP) o;
            if (l == s.player) {
                continue;
            }
            if (l.getDistanceSqToEntity(s.player) <= r * r) {
                HakataNetwork.CHANNEL.sendTo(m, l);
                s.listeners.add(l);
            }
        }
    }

    private static void relayStation(Session s) {
        relayToChannels(s.channels, s.player.getEntityId(), s.pendingSeq, new ArrayList<byte[]>(s.pending),
                s.listeners);
    }

    /**
     * 選んだチャンネル（複数可）の放送スピーカーの範囲内にいる人と、その人の近くのスピーカー。
     * 同じ人が複数のチャンネルの範囲にいても1人分にまとめる（二重に鳴らないように）。
     */
    public static Map<EntityPlayerMP, List<StationRegistry.Entry>> listenersOf(List<String> channels) {
        Map<EntityPlayerMP, List<StationRegistry.Entry>> result = new HashMap<EntityPlayerMP, List<StationRegistry.Entry>>();
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || channels == null || channels.isEmpty()) {
            return result;
        }
        WorldServer overworld = server.worldServerForDimension(0);
        if (overworld == null) {
            return result;
        }
        StationRegistry reg = StationRegistry.get(overworld);
        Map<Integer, List<StationRegistry.Entry>> byDim = new HashMap<Integer, List<StationRegistry.Entry>>();
        Set<String> seen = new HashSet<String>();
        for (String ch : channels) {
            for (StationRegistry.Entry sp : reg.byChannel(ch)) {
                String k = sp.dim + ":" + sp.x + ":" + sp.y + ":" + sp.z;
                if (!seen.add(k)) {
                    continue;
                }
                List<StationRegistry.Entry> list = byDim.get(sp.dim);
                if (list == null) {
                    list = new ArrayList<StationRegistry.Entry>();
                    byDim.put(sp.dim, list);
                }
                list.add(sp);
            }
        }
        for (Map.Entry<Integer, List<StationRegistry.Entry>> d : byDim.entrySet()) {
            WorldServer world = server.worldServerForDimension(d.getKey());
            if (world == null) {
                continue;
            }
            for (Object o : world.playerEntities) {
                EntityPlayerMP l = (EntityPlayerMP) o;
                List<StationRegistry.Entry> near = new ArrayList<StationRegistry.Entry>();
                for (StationRegistry.Entry sp : d.getValue()) {
                    if (inBox(sp, l.posX, l.posY, l.posZ, STATION_SEND_MARGIN)) {
                        near.add(sp);
                        if (near.size() >= MAX_SPEAKERS_PER_LISTENER) {
                            break;
                        }
                    }
                }
                if (!near.isEmpty()) {
                    result.put(l, near);
                }
            }
        }
        return result;
    }

    /** スピーカーの位置・範囲・エコーを {x, y, z, 幅X, 上, 幅Z, エコー, 下} の並びにする。 */
    public static int[][] speakerArray(List<StationRegistry.Entry> near) {
        int[][] a = new int[near.size()][];
        for (int i = 0; i < a.length; i++) {
            StationRegistry.Entry sp = near.get(i);
            a[i] = new int[] {sp.x, sp.y, sp.z, sp.widthX, sp.up, sp.widthZ, sp.echo, sp.down};
        }
        return a;
    }

    /** 選んだチャンネル（複数可）の放送スピーカーの範囲内にいる人へ、駅放送として音声を送る。 */
    public static void relayToChannels(List<String> channels, int speakerId, int firstSeq, List<byte[]> frames,
                                       Set<EntityPlayerMP> listeners) {
        if (frames.isEmpty()) {
            return;
        }
        for (Map.Entry<EntityPlayerMP, List<StationRegistry.Entry>> e : listenersOf(channels).entrySet()) {
            List<StationRegistry.Entry> near = e.getValue();
            MsgVoiceOut m = new MsgVoiceOut();
            m.speakerId = speakerId;
            m.type = BroadcastType.STATION;
            m.firstSeq = firstSeq;
            m.frames = frames;
            m.edgeGain = (float) ServerConfig.stationEdgeGain;
            int n = near.size();
            m.spX = new int[n];
            m.spY = new int[n];
            m.spZ = new int[n];
            m.spWX = new short[n];
            m.spUp = new short[n];
            m.spDown = new short[n];
            m.spWZ = new short[n];
            m.spEcho = new byte[n];
            for (int i = 0; i < n; i++) {
                StationRegistry.Entry sp = near.get(i);
                m.spX[i] = sp.x;
                m.spY[i] = sp.y;
                m.spZ[i] = sp.z;
                m.spWX[i] = (short) sp.widthX;
                m.spUp[i] = (short) sp.up;
                m.spDown[i] = (short) sp.down;
                m.spWZ[i] = (short) sp.widthZ;
                m.spEcho[i] = sp.echo;
            }
            HakataNetwork.CHANNEL.sendTo(m, e.getKey());
            listeners.add(e.getKey());
        }
    }

    /** 放送の終わりを、これまでの相手に知らせる（遠隔放送ブロックからも使う）。 */
    public static void sendEnd(int speakerId, Set<EntityPlayerMP> listeners) {
        MsgVoiceEndOut msg = new MsgVoiceEndOut(speakerId);
        for (EntityPlayerMP l : listeners) {
            if (l.playerNetServerHandler != null && !l.isDead) {
                HakataNetwork.CHANNEL.sendTo(msg, l);
            }
        }
        listeners.clear();
    }

    /** 選んだチャンネルのどれかで、今だれかが駅マイクで放送しているか（遠隔放送の音量を下げるため）。 */
    public static boolean isAnyChannelLive(List<String> channels) {
        for (Session s : SESSIONS.values()) {
            if (s.type == BroadcastType.STATION) {
                for (String ch : s.channels) {
                    if (channels.contains(ch)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** その点が、スピーカーの範囲（ブロック中心を中心とした直方体）を margin だけ広げた中にあるか。 */
    /** 範囲内か。y は足元の高さ（足元が スピーカーの下 down ブロック 〜 上 up ブロック にあれば範囲内）。 */
    private static boolean inBox(StationRegistry.Entry sp, double x, double y, double z, double margin) {
        return Math.abs(x - (sp.x + 0.5D)) <= sp.widthX / 2.0D + margin
                && y >= sp.y - sp.down - margin && y <= sp.y + 1 + sp.up + margin
                && Math.abs(z - (sp.z + 0.5D)) <= sp.widthZ / 2.0D + margin;
    }

    // ---------------------------------------------------------------- 後片付け

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Session s = SESSIONS.remove(event.player.getUniqueID());
        if (s != null) {
            finish(s);
        }
        for (Session other : SESSIONS.values()) {
            other.listeners.remove(event.player);
        }
        RemoteBroadcastServer.removeListener(event.player);
    }

    @SubscribeEvent
    public void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        Session s = SESSIONS.remove(event.player.getUniqueID());
        if (s != null) {
            finish(s);
        }
    }

    /** サーバー停止時（シングルプレイでワールドを閉じたとき）に呼ぶ。 */
    public static void reset() {
        SESSIONS.clear();
        EVENTS.clear();
        RemoteBroadcastServer.reset();
        ServerTasks.clear();
    }
}
