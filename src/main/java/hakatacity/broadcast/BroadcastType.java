package hakatacity.broadcast;

/** 放送の種類。 */
public final class BroadcastType {

    /** 車内放送（車掌マイク） */
    public static final byte TRAIN = 1;
    /** 駅放送（駅マイク） */
    public static final byte STATION = 2;
    /** 車外放送（車掌マイクの車外モード）。車掌のいる側の側面に向けて放送する */
    public static final byte TRAIN_OUTSIDE = 3;

    private BroadcastType() {
    }

    public static boolean isValid(byte type) {
        return type == TRAIN || type == STATION || type == TRAIN_OUTSIDE;
    }

    /** 車掌マイクの放送（車内・車外）か。 */
    public static boolean isConductor(byte type) {
        return type == TRAIN || type == TRAIN_OUTSIDE;
    }
}
