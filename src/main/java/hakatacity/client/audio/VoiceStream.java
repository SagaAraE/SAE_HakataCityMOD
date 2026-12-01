package hakatacity.client.audio;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * 1人分の放送の受信状態（クライアント）。
 *  ・通信スレッド：音声を元に戻して queue に積み、位置情報を更新する
 *  ・メインスレッド：位置から targetGain / targetPan を計算する
 *  ・再生スレッド：queue から取り出して混ぜる（started 以降のフィールドは再生スレッドだけが使う）
 */
public final class VoiceStream {

    public final int speakerId;
    public volatile byte type;

    public final ConcurrentLinkedQueue<short[]> queue = new ConcurrentLinkedQueue<short[]>();
    public volatile boolean ended;
    public volatile long lastPacketMs;
    public int lastSeq = -1; // 通信スレッドだけが使う

    // 位置情報（届いたものを丸ごと差し替える）
    public volatile int[] carIds = new int[0];
    public volatile float[] halfLengths = new float[0];
    public volatile float leak;
    public volatile int[][] speakers = new int[0][]; // {x, y, z, wx, wy, wz}
    public volatile float edgeGain;

    // メインスレッドが決める聞こえ方
    public volatile float targetGain;
    public volatile float targetPan;

    // ---- 再生スレッド専用 ----
    boolean started;
    int underrun;
    float gain;
    float pan;
    double hpPrevIn, hpPrevOut, lp1, lp2;
    /** 駅放送のエコー用（遅らせた音を入れておく輪の形のバッファ） */
    float[] echoBuf;
    int echoPos;
    /** 声が途切れたあとも、エコーの残りを鳴らす残り回数（20ms単位） */
    int echoTail;

    public VoiceStream(int speakerId) {
        this.speakerId = speakerId;
    }
}
