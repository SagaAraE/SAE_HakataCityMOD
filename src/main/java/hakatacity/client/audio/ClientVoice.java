package hakatacity.client.audio;

import hakatacity.broadcast.BroadcastType;
import hakatacity.broadcast.audio.AdpcmCodec;
import hakatacity.broadcast.item.ItemStationMic;
import hakatacity.broadcast.server.VoiceServer;
import hakatacity.broadcast.station.EchoMode;
import hakatacity.broadcast.train.TrainCompat;
import hakatacity.client.ClientConfig;
import hakatacity.network.MsgVoiceOut;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 放送の受信（クライアント）。
 * 届いた音声を人ごとの VoiceStream に積み、毎tick、自分の位置から音量と左右の寄りを計算する。
 *  ・車内放送：編成のどれかの車両の中なら100%。外では離れるほど小さく、漏れる距離で0
 *  ・駅放送：範囲内にあるスピーカーごとに、近いほど大きく範囲の端で edgeGain になる量を求めて合成
 *            （2乗和の平方根、上限1）。聞こえる方向は、寄与の大きいスピーカーの方へ少し寄せる
 */
public final class ClientVoice {

    /** 遅れがこれ以上たまったら古いものを捨てる（20ms単位） */
    private static final int MAX_QUEUE = 12;
    private static final int TRIM_TO = 6;
    /** 届かなくなってから片付けるまで */
    private static final long STALE_MS = 3000L;
    /** 左右の寄りの最大（-1〜1 のうち） */
    private static final float MAX_PAN = 0.4F;

    public static final Map<Integer, VoiceStream> STREAMS = new ConcurrentHashMap<Integer, VoiceStream>();

    /** マイクテスト用の、自分の声の受信状態の番号と種類 */
    public static final int TEST_ID = Integer.MIN_VALUE;
    public static final byte TEST_TYPE = 0;
    /** マイクテスト用の圧縮（マイクのスレッドだけが使う）。実際の放送と同じ音質で聞かせる */
    private static final AdpcmCodec TEST_CODEC = new AdpcmCodec();

    private ClientVoice() {
    }

    // ---------------------------------------------------------------- 通信スレッドから

    public static void onVoiceOut(MsgVoiceOut m) {
        VoiceStream s = STREAMS.get(m.speakerId);
        if (s == null || (s.ended && s.queue.isEmpty())) {
            s = new VoiceStream(m.speakerId);
            STREAMS.put(m.speakerId, s);
        }
        s.type = m.type;
        s.profile = m.type;
        if (BroadcastType.isConductor(m.type)) {
            s.carIds = m.carIds;
            s.halfLengths = m.halfLengths;
            s.leak = m.leak;
            if (m.type == BroadcastType.TRAIN_OUTSIDE) {
                // 車外放送は専用の音質（いつも割れた音）・地下用の半分程度のエコー
                s.sideX = m.sideX;
                s.sideZ = m.sideZ;
                s.profile = BroadcastType.TRAIN_OUTSIDE;
                s.echoMode = EchoMode.OUTSIDE;
            } else if (m.type == BroadcastType.CREW_CALL) {
                // MC通話は電話らしい音（エコーなし）
                s.profile = BroadcastType.CREW_CALL;
            }
        } else if (m.type == BroadcastType.PROXIMITY) {
            s.leak = m.leak; // 聞こえる距離
        } else {
            int[][] sp = new int[m.spX.length][];
            for (int i = 0; i < sp.length; i++) {
                sp[i] = new int[] {m.spX[i], m.spY[i], m.spZ[i], m.spWX[i], m.spUp[i], m.spWZ[i],
                        i < m.spEcho.length ? m.spEcho[i] : EchoMode.DEFAULT, m.spDown[i]};
            }
            s.speakers = sp;
            s.edgeGain = m.edgeGain;
        }
        for (int i = 0; i < m.frames.size(); i++) {
            int seq = m.firstSeq + i;
            if (s.lastSeq >= 0 && seq <= s.lastSeq && s.lastSeq - seq < 1000) {
                continue; // 古い・重複
            }
            short[] pcm = AdpcmCodec.decode(m.frames.get(i));
            if (pcm == null) {
                continue;
            }
            if (s.lastSeq >= 0 && seq > s.lastSeq + 1 && seq - s.lastSeq <= 5) {
                for (int k = s.lastSeq + 1; k < seq; k++) {
                    s.queue.add(new short[AdpcmCodec.FRAME_SAMPLES]); // 抜けた分は無音で埋める
                }
            }
            s.lastSeq = seq;
            s.queue.add(pcm);
        }
        while (s.queue.size() > MAX_QUEUE) {
            while (s.queue.size() > TRIM_TO) {
                s.queue.poll();
            }
        }
        s.ended = false;
        s.lastPacketMs = System.currentTimeMillis();
        VoiceMixer.ensureRunning();
    }

    /** マイクテスト：取り込んだ自分の声を、実際の放送と同じように圧縮・展開して自分に聞かせる（マイクのスレッドから）。 */
    public static void feedTest(short[] pcm) {
        VoiceStream s = STREAMS.get(TEST_ID);
        if (s == null || s.ended) {
            s = new VoiceStream(TEST_ID);
            s.type = TEST_TYPE;
            TEST_CODEC.reset();
            STREAMS.put(TEST_ID, s);
        }
        short[] decoded = AdpcmCodec.decode(TEST_CODEC.encode(pcm));
        if (decoded != null) {
            s.queue.add(decoded);
        }
        while (s.queue.size() > MAX_QUEUE) {
            s.queue.poll();
        }
        s.lastPacketMs = System.currentTimeMillis();
        VoiceMixer.ensureRunning();
    }

    /** マイクテストを終えた。 */
    public static void endTest() {
        VoiceStream s = STREAMS.get(TEST_ID);
        if (s != null) {
            s.ended = true;
        }
    }

    /** 遠隔放送・試聴用の受信状態（無ければ作る。駅放送の聞こえ方）。 */
    public static VoiceStream remoteStream(int speakerId) {
        VoiceStream s = STREAMS.get(speakerId);
        if (s == null || (s.ended && s.queue.isEmpty())) {
            s = new VoiceStream(speakerId);
            s.type = BroadcastType.STATION;
            s.profile = BroadcastType.STATION;
            s.lastPacketMs = System.currentTimeMillis();
            STREAMS.put(speakerId, s);
        }
        VoiceMixer.ensureRunning();
        return s;
    }

    public static void onVoiceEnd(int speakerId) {
        VoiceStream s = STREAMS.get(speakerId);
        if (s != null) {
            s.ended = true;
        }
    }

    public static void clear() {
        STREAMS.clear();
    }

    // ---------------------------------------------------------------- メインスレッド（毎tick）

    public static void tick() {
        if (STREAMS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityClientPlayerMP player = mc.thePlayer;
        World world = mc.theWorld;
        long now = System.currentTimeMillis();
        float master = mc.gameSettings.getSoundLevel(SoundCategory.MASTER);
        Iterator<VoiceStream> it = STREAMS.values().iterator();
        while (it.hasNext()) {
            VoiceStream s = it.next();
            if (now - s.lastPacketMs > STALE_MS && (s.ended || s.queue.isEmpty())) {
                it.remove();
                continue;
            }
            if (s.type == TEST_TYPE) {
                // マイクテストは、手に持ったマイクの放送と同じ加工
                // （駅マイクなら駅放送、車外モードの車掌マイクなら車外放送、それ以外は車内放送）
                ItemStack held = player != null ? player.getHeldItem() : null;
                if (held != null && held.getItem() instanceof ItemStationMic) {
                    s.profile = BroadcastType.STATION;
                    s.echoMode = EchoMode.UNDERGROUND;
                } else if (held != null && held.getItem() instanceof hakatacity.broadcast.item.ItemConductorMic
                        && hakatacity.broadcast.item.ItemConductorMic.isOutside(held)) {
                    s.profile = BroadcastType.TRAIN_OUTSIDE;
                    s.echoMode = EchoMode.OUTSIDE;
                } else if (held != null && held.getItem() instanceof hakatacity.broadcast.item.ItemConductorMic
                        && hakatacity.broadcast.item.ItemConductorMic.isCall(held)) {
                    s.profile = BroadcastType.CREW_CALL;
                } else if (held != null && held.getItem() instanceof hakatacity.broadcast.item.ItemConductorMic) {
                    s.profile = BroadcastType.TRAIN;
                } else {
                    s.profile = BroadcastType.PROXIMITY; // マイクを持っていなければ近接ボイスチャット（加工なし）
                }
                s.targetGain = master; // マイクテストは受信音量に関係なく100%
                s.targetPan = 0F;
                continue;
            }
            if (s.speakerId == RemoteVoice.PREVIEW_ID) {
                s.targetGain = master; // 試聴は自分だけに、そのままの大きさで
                s.targetPan = 0F;
                continue;
            }
            if (player == null || world == null) {
                s.targetGain = 0F;
                continue;
            }
            // 1.7.10 のクライアントでは posY が目の高さ
            double x = player.posX, y = player.posY, z = player.posZ;
            if (s.type == BroadcastType.TRAIN) {
                s.targetGain = trainGain(world, s, x, y, z) * (ClientConfig.trainVolume / 100F) * master;
                s.targetPan = 0F;
            } else if (s.type == BroadcastType.TRAIN_OUTSIDE) {
                s.targetGain = outsideGain(world, s, x, y, z) * (ClientConfig.trainVolume / 100F) * master;
                s.targetPan = 0F;
            } else if (s.type == BroadcastType.CREW_CALL) {
                s.targetGain = callGain(world, player, s, x, y, z) * (ClientConfig.trainVolume / 100F) * master;
                s.targetPan = 0F;
            } else if (s.type == BroadcastType.PROXIMITY) {
                float[] gp = proximityGain(world, player, s);
                s.targetGain = gp[0] * (ClientConfig.voiceVolume / 100F) * master;
                s.targetPan = gp[1];
            } else {
                float[] gp = stationGain(s, x, player.boundingBox.minY, z, player.rotationYaw);
                s.targetGain = gp[0] * (ClientConfig.stationVolume / 100F) * master * s.duck;
                s.targetPan = gp[1];
                if (gp[2] >= 0F) {
                    s.echoMode = (byte) gp[2];
                }
                s.recvD = gp[3];
                s.share2 = gp[4];
                s.delay2 = (int) gp[5];
                s.receiver = gp[0] > 0F;
            }
        }
    }

    /** 近接ボイスチャット：この距離までは同じ大きさ（ブロック） */
    private static final double VOICE_FLAT = 4.0D;

    /**
     * 近接ボイスチャットの {音量(0〜1), 左右の寄り}。4ブロックまでは同じ大きさで、
     * そこから聞こえる距離（leak）で聞こえなくなるまで小さくなる。話している人の方向から聞こえる。
     */
    private static float[] proximityGain(World world, Entity player, VoiceStream s) {
        Entity speaker = world.getEntityByID(s.speakerId);
        if (speaker == null) {
            return new float[] {0F, 0F};
        }
        double range = s.leak > 0F ? s.leak : 20.0D;
        double dx = speaker.posX - player.posX;
        double dy = speaker.boundingBox.minY - player.boundingBox.minY;
        double dz = speaker.posZ - player.posZ;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float g;
        if (d <= VOICE_FLAT) {
            g = 1F;
        } else if (d >= range) {
            g = 0F;
        } else {
            g = (float) (1.0D - (d - VOICE_FLAT) / (range - VOICE_FLAT));
        }
        float pan = 0F;
        double h = Math.sqrt(dx * dx + dz * dz);
        if (h > 0.5D) {
            double yr = Math.toRadians(player.rotationYaw);
            double rightX = -Math.cos(yr), rightZ = -Math.sin(yr); // 自分の右手の向き
            pan = (float) Math.max(-1.0D, Math.min(1.0D, (dx * rightX + dz * rightZ) / h)) * MAX_PAN;
        }
        return new float[] {g, pan};
    }

    /**
     * MC通話の音量。編成の両端の車両の乗務員室（外側の端から leak ブロック以内）にいるか、
     * 運転台（車両そのもの）に乗っているときだけ聞こえる（1）。それ以外は聞こえない（0）。
     */
    private static float callGain(World world, Entity player, VoiceStream s, double x, double y, double z) {
        int[] ids = s.carIds;
        float[] halves = s.halfLengths;
        java.util.List<Entity> cars = new java.util.ArrayList<Entity>();
        for (int id : ids) {
            Entity car = world.getEntityByID(id);
            if (car == null) {
                return 0F; // 編成が見えていないときは鳴らさない（どちらが端か分からないため）
            }
            cars.add(car);
        }
        if (cars.isEmpty()) {
            return 0F;
        }
        double zone = s.leak > 0F ? s.leak : 3.0D;
        Entity riding = player.ridingEntity;
        if (riding != null) {
            if (cars.contains(riding)) {
                return 1F; // 運転台
            }
            if (TrainCompat.isFloor(riding)) {
                Entity car = TrainCompat.getFloorVehicle(riding);
                return cars.contains(car) && TrainCompat.isInCrewZone(car, cars, riding.posX, riding.posZ, zone)
                        ? 1F : 0F;
            }
        }
        for (int i = 0; i < cars.size() && i < halves.length; i++) {
            Entity car = cars.get(i);
            if (i != 0 && i != cars.size() - 1) {
                continue;
            }
            if (TrainCompat.distanceOutsideCar(car, halves[i], x, y, z) <= 0.0D
                    && TrainCompat.isInCrewZone(car, cars, x, z, zone)) {
                return 1F;
            }
        }
        return 0F;
    }

    private static float trainGain(World world, VoiceStream s, double x, double y, double z) {
        int[] ids = s.carIds;
        float[] halves = s.halfLengths;
        float leak = s.leak;
        float best = 0F;
        for (int i = 0; i < ids.length && i < halves.length; i++) {
            Entity car = world.getEntityByID(ids[i]);
            if (car == null) {
                continue;
            }
            double d = TrainCompat.distanceOutsideCar(car, halves[i], x, y, z);
            float g;
            if (d <= 0.0D) {
                g = 1F;
            } else if (leak > 0F) {
                g = (float) Math.max(0.0D, 1.0D - d / leak);
            } else {
                g = 0F;
            }
            if (g > best) {
                best = g;
                if (best >= 1F) {
                    break;
                }
            }
        }
        return best;
    }

    /** 車外放送が車内に漏れる大きさ、側面から届く端での大きさ */
    private static final float OUTSIDE_INSIDE_LEAK = 0.15F;
    private static final double OUTSIDE_EDGE_GAIN = 0.15D;
    /** 放送している人のまわり（同じ車両の前後この範囲＝乗務員室）で聞こえる大きさ */
    private static final float OUTSIDE_CREW_LEAK = 0.5F;
    private static final double OUTSIDE_CREW_RANGE = 3.0D;
    /** 側面からこの距離までは同じ大きさで聞こえる */
    private static final double OUTSIDE_FLAT = 5.0D;

    /**
     * 車外放送の音量。放送する側の側面から外へ16ブロックまで（前後は編成全体）。
     * 側面から5ブロックまでは同じ大きさで、その先は16ブロック先でかすかになるまで小さくなる。
     * 車内には少しだけ漏れる（放送している人のまわりの乗務員室は大きめ）。
     */
    private static float outsideGain(World world, VoiceStream s, double x, double y, double z) {
        int[] ids = s.carIds;
        float[] halves = s.halfLengths;
        double range = VoiceServer.OUTSIDE_RANGE;
        float best = 0F;
        Entity speaker = world.getEntityByID(s.speakerId);
        for (int i = 0; i < ids.length && i < halves.length; i++) {
            Entity car = world.getEntityByID(ids[i]);
            if (car == null) {
                continue;
            }
            if (TrainCompat.distanceOutsideCar(car, halves[i], x, y, z) <= 0.0D) {
                float leak = OUTSIDE_INSIDE_LEAK;
                if (speaker != null && TrainCompat.distanceOutsideCar(car, halves[i],
                        speaker.posX, y, speaker.posZ) <= 0.0D) {
                    double[] ax = TrainCompat.getAxis(car);
                    double d = (x - speaker.posX) * ax[0] + (z - speaker.posZ) * ax[1];
                    if (Math.abs(d) <= OUTSIDE_CREW_RANGE) {
                        leak = OUTSIDE_CREW_LEAK;
                    }
                }
                best = Math.max(best, leak);
                continue;
            }
            double[] axis = TrainCompat.getAxis(car);
            double px = axis[1], pz = -axis[0];
            double sign = px * s.sideX + pz * s.sideZ >= 0.0D ? 1.0D : -1.0D; // この車両で放送する側
            double dx = x - car.posX, dz = z - car.posZ;
            double along = dx * axis[0] + dz * axis[1];
            double side = (dx * px + dz * pz) * sign;
            if (Math.abs(along) > halves[i] + 1.0D || side < TrainCompat.HALF_WIDTH - 0.5D
                    || side > TrainCompat.HALF_WIDTH + range
                    || y < car.posY - 3.0D || y > car.posY + 8.0D) {
                continue;
            }
            double out = Math.max(0.0D, side - TrainCompat.HALF_WIDTH);
            float g = out <= OUTSIDE_FLAT ? 1F
                    : (float) Math.pow(OUTSIDE_EDGE_GAIN, (out - OUTSIDE_FLAT) / (range - OUTSIDE_FLAT));
            if (g > best) {
                best = g;
            }
        }
        return best;
    }

    /** 2番目のスピーカーの遅れ：距離の差1ブロックあたり（音速 343m/s） */
    private static final double DELAY_PER_BLOCK = AdpcmCodec.SAMPLE_RATE / 343.0D;
    /** 2番目のスピーカーの分は −6dB（音の強さで 1/4） */
    private static final double SECOND_POWER = 0.25D;

    /**
     * 駅放送の {音量(0〜1), 左右の寄り(-1〜1), 一番大きく聞こえるスピーカーのエコーの種類（無ければ -1）,
     * 一番大きく聞こえるスピーカーとの正規化距離(0〜1), 2番目のスピーカーの分の割合(0〜1), その遅れ(サンプル)}。
     */
    /** feetY は聞く人の足元の高さ */
    private static float[] stationGain(VoiceStream s, double x, double feetY, double z, float yaw) {
        int[][] sps = s.speakers;
        float edge = s.edgeGain;
        double sumSq = 0.0D;
        double dirX = 0.0D, dirZ = 0.0D;
        double bestG = 0.0D;
        int bestEcho = -1;
        double bestFrac = 0.0D, bestDist = 0.0D;
        double secondG = 0.0D, secondDist = 0.0D;
        for (int[] sp : sps) {
            // 高さは足元で判定する：足元が スピーカーの下 down ブロック 〜 上 up ブロック の間なら範囲内。
            // 一番大きく聞こえる高さはスピーカーのブロックの中ほどで、上下それぞれの端に向かって小さくなる
            double cx = sp[0] + 0.5D, cy = sp[1] + 0.5D, cz = sp[2] + 0.5D;
            int up = sp[4];
            int down = sp.length > 7 ? sp[7] : up;
            double dx = x - cx, dy = feetY - cy, dz = z - cz;
            double hx = sp[3] / 2.0D, hz = sp[5] / 2.0D;
            double hy = (dy >= 0.0D ? up : down) + 0.5D;
            if (Math.abs(dx) > hx || Math.abs(dy) > hy || Math.abs(dz) > hz) {
                continue; // 範囲の外
            }
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double g;
            double frac = 0.0D;
            if (d < 0.5D) {
                g = 1.0D;
            } else {
                // スピーカーから自分の方向へ伸ばしたとき、範囲の端までの距離
                double t = Double.MAX_VALUE;
                if (Math.abs(dx) > 1e-6) {
                    t = Math.min(t, hx / (Math.abs(dx) / d));
                }
                if (Math.abs(dy) > 1e-6) {
                    t = Math.min(t, hy / (Math.abs(dy) / d));
                }
                if (Math.abs(dz) > 1e-6) {
                    t = Math.min(t, hz / (Math.abs(dz) / d));
                }
                frac = Math.min(1.0D, d / Math.max(t, 0.5D));
                g = edge > 0F ? Math.pow(edge, frac) : 1.0D - frac;
            }
            if (g > bestG) {
                secondG = bestG;
                secondDist = bestDist;
                bestG = g;
                bestEcho = sp.length > 6 ? sp[6] : EchoMode.DEFAULT;
                bestFrac = frac;
                bestDist = d;
            } else if (g > secondG) {
                secondG = g;
                secondDist = d;
            }
            double g2 = g * g;
            sumSq += g2;
            double hd = Math.sqrt(dx * dx + dz * dz);
            if (hd > 0.5D) {
                dirX += g2 * (-dx / hd); // 自分 → スピーカーの向き
                dirZ += g2 * (-dz / hd);
            }
        }
        float gain = (float) Math.min(1.0D, Math.sqrt(sumSq));
        float pan = 0F;
        if (sumSq > 0.0D) {
            double yr = Math.toRadians(yaw);
            double rightX = -Math.cos(yr), rightZ = -Math.sin(yr); // 自分の右手の向き
            double dot = (dirX * rightX + dirZ * rightZ) / sumSq;
            pan = (float) Math.max(-1.0D, Math.min(1.0D, dot)) * MAX_PAN;
        }
        // 重ねて聞くなら、2番目のスピーカーの分（合計の大きさは変えずに、その内訳を遅らせる）
        float share2 = 0F;
        float delay = 0F;
        if (ClientConfig.mixSpeakers && secondG > 0.0D && sumSq > 0.0D) {
            share2 = (float) Math.min(1.0D, secondG * secondG * SECOND_POWER / sumSq);
            delay = (float) Math.min(VoiceEffect.MAX_DELAY2, Math.abs(secondDist - bestDist) * DELAY_PER_BLOCK);
        }
        return new float[] {gain, pan, bestEcho, (float) bestFrac, share2, delay};
    }
}
