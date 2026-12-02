package hakatacity.client.audio;

import hakatacity.broadcast.announce.AnnounceIndex;
import hakatacity.broadcast.audio.AdpcmCodec;
import hakatacity.broadcast.station.EchoMode;
import hakatacity.network.MsgRemoteState;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 遠隔放送の再生（クライアント）。サーバーから届いた「部品の並び・経過時間」をもとに、
 * 自分のリソースパックから部品を読み込んでつなげ、駅放送と同じ聞こえ方（VoiceStream）で鳴らす。
 * 試聴（設定画面）もここで行う。
 */
public final class RemoteVoice {

    private static final int RATE = AdpcmCodec.SAMPLE_RATE;
    private static final int N = AdpcmCodec.FRAME_SAMPLES;
    /** 先に作っておく数（20ms単位） */
    private static final int AHEAD = 5;
    /** 部品の読み込みを待つ最長時間。過ぎたら無音として進める */
    private static final long LOAD_WAIT_MS = 1500L;
    /** 試聴用の番号 */
    public static final int PREVIEW_ID = Integer.MIN_VALUE + 1;

    private static final class Source {
        final int speakerId;
        int playId = -1;
        List<String> parts = new ArrayList<String>();
        int[] starts = new int[0]; // 各部品の始まり（サンプル）
        int totalSamples;
        long pos;
        long waitSince;
        boolean serverEnded;

        Source(int speakerId) {
            this.speakerId = speakerId;
        }

        void setParts(List<String> list) {
            parts = list;
            starts = new int[list.size() + 1];
            int s = 0;
            for (int i = 0; i < list.size(); i++) {
                starts[i] = s;
                s += AnnounceIndex.lengthMs(list.get(i)) * (RATE / 1000);
                ClipCache.request(list.get(i));
            }
            starts[list.size()] = s;
            totalSamples = s;
        }
    }

    private static final Map<Integer, Source> SOURCES = new ConcurrentHashMap<Integer, Source>();

    private RemoteVoice() {
    }

    // ---------------------------------------------------------------- 通信スレッドから

    public static void onState(MsgRemoteState m) {
        VoiceStream s = ClientVoice.remoteStream(m.speakerId);
        s.speakers = m.speakers;
        s.edgeGain = m.edgeGain;
        s.duck = m.duck ? 0.3F : 1.0F;
        Source src = SOURCES.get(m.speakerId);
        if (src == null) {
            src = new Source(m.speakerId);
            SOURCES.put(m.speakerId, src);
        }
        synchronized (src) {
            if (src.playId != m.playId && !m.parts.isEmpty()) {
                src.playId = m.playId;
                src.setParts(new ArrayList<String>(m.parts));
                src.pos = (long) m.elapsedMs * (RATE / 1000);
                src.waitSince = 0L;
                src.serverEnded = false;
            }
        }
    }

    /** サーバーから「終わり」が届いた（今ある分を流し終えたら終わる）。 */
    public static void onEnd(int speakerId) {
        Source src = SOURCES.get(speakerId);
        if (src != null) {
            synchronized (src) {
                src.serverEnded = true;
            }
        } else {
            ClientVoice.onVoiceEnd(speakerId);
        }
    }

    // ---------------------------------------------------------------- 試聴

    /** 部品の並びを、自分だけに鳴らす（エコーなし）。 */
    public static void preview(List<String> parts) {
        stopPreview();
        if (parts.isEmpty()) {
            return;
        }
        VoiceStream s = ClientVoice.remoteStream(PREVIEW_ID);
        s.echoMode = EchoMode.INDOOR;
        Source src = new Source(PREVIEW_ID);
        src.playId = 0;
        src.setParts(new ArrayList<String>(parts));
        src.serverEnded = true;
        SOURCES.put(PREVIEW_ID, src);
    }

    public static void stopPreview() {
        SOURCES.remove(PREVIEW_ID);
        ClientVoice.STREAMS.remove(PREVIEW_ID);
    }

    public static void clear() {
        SOURCES.clear();
    }

    // ---------------------------------------------------------------- メインスレッド（毎tick）

    public static void tick() {
        if (SOURCES.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        Iterator<Source> it = SOURCES.values().iterator();
        while (it.hasNext()) {
            Source src = it.next();
            VoiceStream s = ClientVoice.STREAMS.get(src.speakerId);
            if (s == null) {
                it.remove();
                continue;
            }
            synchronized (src) {
                while (s.queue.size() < AHEAD && src.pos < src.totalSamples) {
                    short[] frame = new short[N];
                    if (!fill(src, frame, now)) {
                        break; // 部品の読み込み待ち
                    }
                    s.queue.add(frame);
                    src.pos += N;
                }
                s.lastPacketMs = now;
                if (src.pos >= src.totalSamples && src.serverEnded) {
                    s.ended = true;
                    it.remove();
                }
            }
        }
    }

    /** 今の位置から 20ms 分を作る。読み込み待ちで作れなければ false。 */
    private static boolean fill(Source src, short[] frame, long now) {
        for (int i = 0; i < N; i++) {
            long p = src.pos + i;
            if (p >= src.totalSamples) {
                break;
            }
            int part = partAt(src, p);
            if (part < 0) {
                break;
            }
            short[] pcm = ClipCache.get(src.parts.get(part));
            if (pcm == null) {
                if (src.waitSince == 0L) {
                    src.waitSince = now;
                }
                if (now - src.waitSince < LOAD_WAIT_MS) {
                    return false;
                }
                continue; // 読めない部品は無音で進める
            }
            src.waitSince = 0L;
            int idx = (int) (p - src.starts[part]);
            frame[i] = idx < pcm.length ? pcm[idx] : 0;
        }
        return true;
    }

    private static int partAt(Source src, long p) {
        for (int k = 0; k < src.parts.size(); k++) {
            if (p < src.starts[k + 1]) {
                return k;
            }
        }
        return -1;
    }

    /** 遠隔放送・試聴の番号か。 */
    public static boolean isRemote(int speakerId) {
        return speakerId < 0 && speakerId != ClientVoice.TEST_ID;
    }
}
