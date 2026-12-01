package hakatacity.broadcast;

/** 放送の種類。 */
public final class BroadcastType {

    /** 車内放送（車掌マイク） */
    public static final byte TRAIN = 1;
    /** 駅放送（駅マイク） */
    public static final byte STATION = 2;

    private BroadcastType() {
    }

    public static boolean isValid(byte type) {
        return type == TRAIN || type == STATION;
    }
}
