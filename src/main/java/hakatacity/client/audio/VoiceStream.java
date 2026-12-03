package hakatacity.client.audio;

import hakatacity.broadcast.BroadcastType;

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
    /** どちらの加工をかけるか（車内放送・駅放送）。マイクテストでは手に持ったマイクで決まる */
    public volatile byte profile = BroadcastType.TRAIN;

    public final ConcurrentLinkedQueue<short[]> queue = new ConcurrentLinkedQueue<short[]>();
    public volatile boolean ended;
    public volatile long lastPacketMs;
    public int lastSeq = -1; // 通信スレッドだけが使う

    // 位置情報（届いたものを丸ごと差し替える）
    public volatile int[] carIds = new int[0];
    public volatile float[] halfLengths = new float[0];
    public volatile float leak;
    public volatile float sideX, sideZ;
    public volatile int[][] speakers = new int[0][]; // {x, y, z, wx, wy, wz}
    public volatile float edgeGain;
    /** 遠隔放送で、駅マイクの放送中に音量を下げる割合（1 = そのまま） */
    public volatile float duck = 1F;
    /** 駅放送の受信側加工：するか・一番大きく聞こえるスピーカーとの正規化距離・2番目の分の割合・その遅れ（サンプル） */
    public volatile boolean receiver;
    public volatile float recvD;
    public volatile float share2;
    public volatile int delay2;

    // メインスレッドが決める聞こえ方
    public volatile float targetGain;
    public volatile float targetPan;
    /** 駅放送のエコーの種類（一番大きく聞こえるスピーカーの設定。マイクテストは地下用） */
    public volatile byte echoMode = hakatacity.broadcast.station.EchoMode.DEFAULT;

    // ---- 再生スレッド専用 ----
    boolean started;
    int underrun;
    float gain;
    float pan;
    /** 放送らしい音にする加工（profile が変わったら作り直す） */
    VoiceEffect fx;
    /** 声が途切れたあとも、エコーの残りを鳴らす残り回数（20ms単位） */
    int echoTail;

    public VoiceStream(int speakerId) {
        this.speakerId = speakerId;
    }
}
