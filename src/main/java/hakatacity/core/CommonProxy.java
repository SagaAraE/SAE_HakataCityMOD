package hakatacity.core;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import hakatacity.broadcast.server.VoiceServer;
import hakatacity.broadcast.train.TrainCompat;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgVoiceOut;

import java.util.List;

/**
 * サーバー・クライアント共通の初期化。専用サーバーではこのクラスがそのまま使われる。
 * クライアントだけの処理（画面・音声の再生）は ClientProxy で上書きする。
 */
public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        ServerConfig.init(event.getModConfigurationDirectory());
        ModContent.register();
        HakataNetwork.init();
    }

    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance().bus().register(new PermissionTracker()); // PlayerTickEvent / ログイン
        FMLCommonHandler.instance().bus().register(new VoiceServer());       // ServerTickEvent / ログアウト
        SeatGuard guard = new SeatGuard();
        FMLCommonHandler.instance().bus().register(guard);                   // ログアウト
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(guard);  // 座席での破壊・攻撃を止める
    }

    public void postInit(FMLPostInitializationEvent event) {
        TrainCompat.init();
        TrainJsonIndex.start(); // 車両の json の "doorChime" を先に調べておく
    }

    // ---- クライアント専用の処理（サーバーでは何もしない） ----

    /** Ctrl キーが押されているか（クライアントのみ。サーバーでは常に false）。 */
    public boolean isCtrlDown() {
        return false;
    }

    /** 駅マイクのチャンネル選択画面を開く。 */
    public void openChannelGui() {
    }

    /** 遠隔放送ブロックの設定画面を開く。 */
    public void openRemoteGui(hakatacity.network.MsgOpenRemoteGui msg) {
    }

    /** 放送スピーカーの設定画面を開く。 */
    public void openSpeakerGui(int x, int y, int z) {
    }

    /** 遠隔放送の状態が届いた。 */
    /** sd_ 車両の扉のチャイムを鳴らす（クライアントのみ）。 */
    public void playDoorChime(int carId, int count) {
    }

    /** ベルを鳴らす（クライアントのみ）。 */
    public void playBell(int carId) {
    }

    public void handleRemoteState(hakatacity.network.MsgRemoteState msg) {
    }

    /** 届いた放送を再生する。 */
    public void handleVoiceOut(MsgVoiceOut msg) {
    }

    /** 放送が終わった。 */
    public void handleVoiceEnd(int speakerId) {
    }

    /** サーバーに放送を断られた（自分の送信を止める）。 */
    public void handleVoiceDenied() {
    }

    /** チャンネル一覧が届いた。 */
    public void handleChannelList(List<String> channels) {
    }
}
