package hakatacity;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import hakatacity.broadcast.server.VoiceServer;
import hakatacity.core.CommandHosoMode;
import hakatacity.core.CommonProxy;

/**
 * SAE_HakataCityMOD 本体。
 * いまは放送機能（車内放送・駅放送）だけ。将来ほかの機能（ポーズなど）もここへまとめる。
 * KaizPatchX（RTM）とはリフレクションで連携するので、無くても起動する（車内放送だけ使えない）。
 */
@Mod(modid = HakataCityMod.MODID, name = HakataCityMod.NAME, version = Tags.VERSION,
        acceptedMinecraftVersions = "[1.7.10]", dependencies = "after:RTM")
public class HakataCityMod {

    public static final String MODID = "sae_hakatacity";
    public static final String NAME = "SAE HakataCity";

    @Mod.Instance(MODID)
    public static HakataCityMod instance;

    @SidedProxy(clientSide = "hakatacity.client.ClientProxy", serverSide = "hakatacity.core.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        proxy.preInit(event);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init(event);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        proxy.postInit(event);
    }

    /** サーバー（シングルプレイの内部サーバーを含む）の起動時に /hosomod を登録する。 */
    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandHosoMode());
    }

    /** サーバー停止時（シングルプレイでワールドを閉じたときを含む）に、放送の状態を片付ける。 */
    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        VoiceServer.reset();
    }
}
