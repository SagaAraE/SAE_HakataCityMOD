package hakatacity.broadcast.remote;

import hakatacity.broadcast.announce.AnnounceIndex;
import hakatacity.broadcast.server.VoiceServer;
import hakatacity.broadcast.station.StationRegistry;
import hakatacity.core.ServerConfig;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgRemoteState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.WorldServer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 遠隔放送の進行管理（サーバー側）。音声そのものは送らない。
 * 「どの部品を、いつから流しているか」と、聞く人の近くの放送スピーカーを、範囲内の人に知らせる。
 * 各プレイヤーのPCが、自分のリソースパックから部品を読み込んでつなげて鳴らす。
 *  ・1回モード：再生中に別の信号が来たら、そのパターンを順番待ちにして、終わってから続けて流す
 *  ・連続モード：信号を受けている間、終わるたびにその時点の強さのパターンを間を空けずに流す
 *  ・選んだチャンネルのどれかで駅マイクの放送をしている間は、音量を下げる（各プレイヤーのPCで下げる）
 * 部品の長さは mod に入れた一覧（AnnounceIndex）から求める。
 */
public final class RemoteBroadcastServer {

    private static final int MAX_QUEUE = 10;
    /** 状態を送り直す間隔（tick） */
    private static final int RESEND_TICKS = 5;

    private static final class Play {
        final int dim, x, y, z;
        final int speakerId;
        List<String> channels;
        boolean continuous;
        List<String> parts;
        int lengthMs;
        long startTick;
        int playId;
        final ArrayDeque<List<String>> queue = new ArrayDeque<List<String>>();
        final Set<EntityPlayerMP> listeners = new HashSet<EntityPlayerMP>();
        /** 今の再生をもう知らせた相手（新しく範囲に入った人にはすぐ送る） */
        final Set<EntityPlayerMP> partsSent = new HashSet<EntityPlayerMP>();
        long lastSendTick = -1000;

        Play(int dim, int x, int y, int z, int speakerId) {
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.speakerId = speakerId;
        }
    }

    private static final Map<String, Play> PLAYS = new HashMap<String, Play>();
    private static long tick;
    private static int nextPlayId = 1;

    private RemoteBroadcastServer() {
    }

    private static String key(int dim, int x, int y, int z) {
        return dim + ":" + x + ":" + y + ":" + z;
    }

    /** 信号を受けた（strength = 信号の強さ = パターン番号）。 */
    public static void trigger(int dim, int x, int y, int z, TileEntityRemoteBroadcaster te, int strength) {
        List<String> parts = te.pattern(strength);
        List<String> channels = te.activeChannels();
        if (parts.isEmpty() || channels.isEmpty() || AnnounceIndex.totalMs(parts) <= 0) {
            return;
        }
        String k = key(dim, x, y, z);
        Play p = PLAYS.get(k);
        if (p != null) {
            p.channels = channels;
            p.continuous = te.isContinuous();
            if (!p.continuous && p.queue.size() < MAX_QUEUE) {
                p.queue.add(parts);
            }
            return;
        }
        int id = -2 - (Math.abs(k.hashCode()) % 1000000000);
        p = new Play(dim, x, y, z, id);
        p.channels = channels;
        p.continuous = te.isContinuous();
        begin(p, parts);
        PLAYS.put(k, p);
    }

    private static void begin(Play p, List<String> parts) {
        p.parts = parts;
        p.lengthMs = AnnounceIndex.totalMs(parts);
        p.startTick = tick;
        p.playId = nextPlayId++;
        p.partsSent.clear();
        p.lastSendTick = -1000;
    }

    /** 遠隔放送ブロックが壊されたら、順番待ちを消す（流れている分は最後まで流す）。 */
    public static void cancelQueue(int dim, int x, int y, int z) {
        Play p = PLAYS.get(key(dim, x, y, z));
        if (p != null) {
            p.queue.clear();
            p.continuous = false;
        }
    }

    /** VoiceServer のサーバーtickから呼ばれる。 */
    public static void tick() {
        tick++;
        if (PLAYS.isEmpty()) {
            return;
        }
        Iterator<Play> it = PLAYS.values().iterator();
        while (it.hasNext()) {
            Play p = it.next();
            long elapsed = (tick - p.startTick) * 50L;
            if (elapsed >= p.lengthMs) {
                List<String> next = null;
                if (p.continuous) {
                    next = currentPattern(p);
                } else {
                    while (!p.queue.isEmpty() && (next == null || next.isEmpty())) {
                        next = p.queue.poll();
                    }
                }
                if (next == null || next.isEmpty() || AnnounceIndex.totalMs(next) <= 0) {
                    VoiceServer.sendEnd(p.speakerId, p.listeners);
                    it.remove();
                    continue;
                }
                begin(p, next); // 間を空けずに次を流す
                elapsed = 0;
            }
            send(p, (int) elapsed);
        }
    }

    /** 連続モード：ブロックが今受けている信号の強さのパターン（信号が無い・読み込まれていなければ null）。 */
    private static List<String> currentPattern(Play p) {
        MinecraftServer server = MinecraftServer.getServer();
        WorldServer world = server != null ? server.worldServerForDimension(p.dim) : null;
        if (world == null || !world.blockExists(p.x, p.y, p.z)) {
            return null;
        }
        TileEntity te = world.getTileEntity(p.x, p.y, p.z);
        if (!(te instanceof TileEntityRemoteBroadcaster)) {
            return null;
        }
        int strength = world.getStrongestIndirectPower(p.x, p.y, p.z);
        if (strength <= 0) {
            return null;
        }
        TileEntityRemoteBroadcaster rb = (TileEntityRemoteBroadcaster) te;
        p.channels = rb.activeChannels();
        return rb.pattern(strength);
    }

    /** 範囲内の人に、今の状態（部品の並び・経過時間・近くのスピーカー）を知らせる。 */
    private static void send(Play p, int elapsedMs) {
        Map<EntityPlayerMP, List<StationRegistry.Entry>> near = VoiceServer.listenersOf(p.channels);
        boolean resend = tick - p.lastSendTick >= RESEND_TICKS;
        boolean duck = VoiceServer.isAnyChannelLive(p.channels);
        for (Map.Entry<EntityPlayerMP, List<StationRegistry.Entry>> e : near.entrySet()) {
            EntityPlayerMP l = e.getKey();
            boolean newcomer = !p.partsSent.contains(l);
            if (!resend && !newcomer) {
                continue;
            }
            p.partsSent.add(l);
            MsgRemoteState m = new MsgRemoteState();
            m.speakerId = p.speakerId;
            m.playId = p.playId;
            m.elapsedMs = elapsedMs;
            m.duck = duck;
            m.edgeGain = (float) ServerConfig.stationEdgeGain;
            m.speakers = VoiceServer.speakerArray(e.getValue());
            m.parts = new ArrayList<String>(p.parts); // 範囲から出て戻ってきた人のため、毎回送る（16個まで・短い）
            HakataNetwork.CHANNEL.sendTo(m, l);
            p.listeners.add(l);
        }
        if (resend) {
            p.lastSendTick = tick;
        }
    }

    public static void removeListener(EntityPlayer player) {
        for (Play p : PLAYS.values()) {
            p.listeners.remove(player);
            p.partsSent.remove(player);
        }
    }

    public static void reset() {
        PLAYS.clear();
    }
}
