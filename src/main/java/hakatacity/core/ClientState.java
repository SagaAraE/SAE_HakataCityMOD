package hakatacity.core;

/**
 * クライアント側で覚えておく「自分は放送できるか」「スピーカーを設定できるか」。
 * サーバーから MsgPermission で届く。画面の出し分けに使うだけで、実際の許可はサーバーが判定する。
 * クライアント専用クラスは参照しないので、共通パッケージに置いている。
 */
public final class ClientState {

    /** サーバーから知らせが届くまでは使える扱いにする（最終的な判定はサーバー側） */
    public static volatile boolean canBroadcast = true;
    public static volatile boolean isAdmin = true;

    private ClientState() {
    }

    public static void reset() {
        canBroadcast = true;
        isAdmin = true;
    }
}
