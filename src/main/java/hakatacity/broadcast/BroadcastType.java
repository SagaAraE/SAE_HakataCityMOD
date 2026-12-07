package hakatacity.broadcast;

/** 放送の種類。 */
public final class BroadcastType {

    /** 車内放送（車掌マイク） */
    public static final byte TRAIN = 1;
    /** 駅放送（駅マイク） */
    public static final byte STATION = 2;
    /** 車外放送（車掌マイクの車外モード）。車掌のいる側の側面に向けて放送する */
    public static final byte TRAIN_OUTSIDE = 3;
    /** M/C直通通話（車掌マイクのMC通話モード）。編成の両端の乗務員室・運転台にだけ聞こえる */
    public static final byte CREW_CALL = 4;
    /** 近接ボイスチャット（マイクを持っていないとき）。誰でも使え、近くの人に聞こえる */
    public static final byte PROXIMITY = 5;

    private BroadcastType() {
    }

    public static boolean isValid(byte type) {
        return type == TRAIN || type == STATION || type == TRAIN_OUTSIDE || type == CREW_CALL || type == PROXIMITY;
    }

    /** 車掌マイクの放送（車内・車外・MC通話）か。 */
    public static boolean isConductor(byte type) {
        return type == TRAIN || type == TRAIN_OUTSIDE || type == CREW_CALL;
    }
}
