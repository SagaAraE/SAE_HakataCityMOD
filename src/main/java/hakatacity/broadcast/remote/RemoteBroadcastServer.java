package hakatacity.broadcast.remote;

import hakatacity.broadcast.audio.AdpcmCodec;
import hakatacity.broadcast.server.VoiceServer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 遠隔放送の再生（サーバー側）。レッドストーン信号を受けた遠隔放送ブロックごとに、
 * 音声を 20ms ずつ圧縮して、設定したチャンネルの駅放送スピーカーの範囲内の人へ流す。
 *  ・再生中にもう一度信号が来たら、終わってから続けてもう一度流す（少し間を空ける）
 *  ・同じチャンネルで駅マイクの放送をしている間は、遠隔放送の音量を下げる
 * VoiceServer のサーバーtickから呼ばれる。
 */
public final class RemoteBroadcastServer {

    /** 再生待ちにできる回数の上限 */
    private static final int MAX_QUEUE = 10;
    /** 続けて流すときの間（サンプル数、0.5秒） */
    private static final int GAP = AdpcmCodec.SAMPLE_RATE / 2;
    /** マイク放送中の音量 */
    private static final double DUCK_GAIN = 0.3D;
    private static final double DUCK_SMOOTH = 1.0D / (AdpcmCodec.SAMPLE_RATE * 0.2D);
    /** 1tick（50ms）あたりの 20ms の数 */
    private static final double FRAMES_PER_TICK = 2.5D;
    /** 始めに先に送っておく数（受け手の待ち時間をうめる） */
    private static final int PREBUFFER = 3;

    private static final class Play {
        final int speakerId;
        final String channel;
        final short[] pcm;
        final AdpcmCodec encoder = new AdpcmCodec();
        final Set<EntityPlayerMP> listeners = new HashSet<EntityPlayerMP>();
        int pos;
        int queued;
        int seq;
        double due = PREBUFFER;
        double duck = 1.0D;
        boolean finished;

        Play(int speakerId, String channel, short[] pcm) {
            this.speakerId = speakerId;
            this.channel = channel;
            this.pcm = pcm;
        }
    }

    private static final Map<String, Play> PLAYS = new HashMap<String, Play>();

    private RemoteBroadcastServer() {
    }

    private static String key(int dim, int x, int y, int z) {
        return dim + ":" + x + ":" + y + ":" + z;
    }

    /** 遠隔放送ブロックが信号を受けた。 */
    public static void trigger(int dim, int x, int y, int z, String channel, String sound) {
        if (channel == null || channel.isEmpty()) {
            return;
        }
        String k = key(dim, x, y, z);
        Play p = PLAYS.get(k);
        if (p != null && !p.finished) {
            if (p.queued < MAX_QUEUE) {
                p.queued++;
            }
            return;
        }
        short[] pcm = RemoteClips.load(sound);
        if (pcm == null || pcm.length == 0) {
            return;
        }
        // 放送している人の番号（エンティティ番号と重ならないよう負の数にする）
        int id = -2 - (Math.abs(k.hashCode()) % 1000000000);
        PLAYS.put(k, new Play(id, channel, pcm));
    }

    /** 遠隔放送ブロックが壊されたら、再生待ちを消す（流れている分は最後まで流す）。 */
    public static void cancelQueue(int dim, int x, int y, int z) {
        Play p = PLAYS.get(key(dim, x, y, z));
        if (p != null) {
            p.queued = 0;
        }
    }

    public static void tick() {
        if (PLAYS.isEmpty()) {
            return;
        }
        Iterator<Play> it = PLAYS.values().iterator();
        while (it.hasNext()) {
            Play p = it.next();
            double target = VoiceServer.isChannelLive(p.channel) ? DUCK_GAIN : 1.0D;
            p.due += FRAMES_PER_TICK;
            List<byte[]> frames = new ArrayList<byte[]>();
            int firstSeq = p.seq;
            while (p.due >= 1.0D && !p.finished && frames.size() < 16) {
                p.due -= 1.0D;
                short[] f = new short[AdpcmCodec.FRAME_SAMPLES];
                for (int i = 0; i < f.length; i++) {
                    if (p.pos >= p.pcm.length) {
                        if (p.queued > 0) {
                            p.queued--;
                            p.pos = -GAP;
                        } else {
                            p.finished = true;
                            break;
                        }
                    }
                    p.duck += (target - p.duck) * DUCK_SMOOTH;
                    int v = p.pos >= 0 ? p.pcm[p.pos] : 0;
                    f[i] = (short) Math.round(v * p.duck);
                    p.pos++;
                }
                frames.add(p.encoder.encode(f));
                p.seq++;
            }
            if (!frames.isEmpty()) {
                VoiceServer.relayToChannel(p.channel, p.speakerId, firstSeq, frames, p.listeners);
            }
            if (p.finished) {
                VoiceServer.sendEnd(p.speakerId, p.listeners);
                it.remove();
            }
        }
    }

    public static void removeListener(EntityPlayer player) {
        for (Play p : PLAYS.values()) {
            p.listeners.remove(player);
        }
    }

    public static void reset() {
        PLAYS.clear();
    }
}
