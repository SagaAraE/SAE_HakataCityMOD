package hakatacity.client;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import hakatacity.client.audio.ClientVoice;
import hakatacity.client.audio.VoiceSender;
import hakatacity.client.gui.GuiChannelSelect;
import hakatacity.client.gui.GuiSpeakerSettings;
import hakatacity.core.CommonProxy;
import hakatacity.network.MsgVoiceOut;
import net.minecraft.client.Minecraft;
import net.minecraftforge.common.MinecraftForge;

import java.util.List;

/** クライアント側の初期化（シングルプレイ用にサーバー側の処理も親クラスで登録される）。 */
public class ClientProxy extends CommonProxy {

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        super.preInit(event);
        ClientConfig.init(event.getSuggestedConfigurationFile());
    }

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);
        ClientEvents.registerKeys();
        VoiceSender.init();
        ClientEvents events = new ClientEvents();
        FMLCommonHandler.instance().bus().register(events); // ClientTickEvent / 切断
        MinecraftForge.EVENT_BUS.register(events);          // 画面表示・範囲の枠線・ワールドを閉じたとき
        hakatacity.client.audio.BellPlayer.startIndex();    // 車両の zip のベルを先に探しておく
        hakatacity.client.render.RenderKantera kantera = new hakatacity.client.render.RenderKantera();
        net.minecraftforge.client.MinecraftForgeClient.registerItemRenderer(hakatacity.core.ModContent.kantera, kantera);
        MinecraftForge.EVENT_BUS.register(new hakatacity.client.render.KanteraHeldRenderer(kantera));
    }

    @Override
    public void playDoorChime(int carId, int count) {
        hakatacity.client.audio.DoorChimePlayer.enqueue(carId, count);
    }

    @Override
    public void playBell(int carId) {
        hakatacity.client.audio.BellPlayer.enqueue(carId);
    }

    @Override
    public boolean isCtrlDown() {
        return net.minecraft.client.gui.GuiScreen.isCtrlKeyDown();
    }

    @Override
    public void openChannelGui() {
        Minecraft mc = Minecraft.getMinecraft();
        hakatacity.broadcast.station.ChannelSelection sel = mc.thePlayer != null
                ? hakatacity.broadcast.item.ItemStationMic.getSelection(mc.thePlayer.getHeldItem())
                : new hakatacity.broadcast.station.ChannelSelection();
        mc.displayGuiScreen(new GuiChannelSelect(null, null, sel, new GuiChannelSelect.Callback() {
            @Override
            public void done(hakatacity.broadcast.station.ChannelSelection selection) {
                hakatacity.network.HakataNetwork.CHANNEL.sendToServer(
                        new hakatacity.network.MsgSetMicChannel(selection));
            }
        }));
    }

    @Override
    public void openRemoteGui(final hakatacity.network.MsgOpenRemoteGui msg) {
        // 通信スレッドから呼ばれるので、次のクライアントtick（メインスレッド）で開く
        ClientEvents.pendingRemoteGui = msg;
    }

    @Override
    public void openSpeakerGui(int x, int y, int z) {
        Minecraft.getMinecraft().displayGuiScreen(new GuiSpeakerSettings(x, y, z));
    }

    @Override
    public void handleVoiceOut(MsgVoiceOut msg) {
        ClientVoice.onVoiceOut(msg);
    }

    @Override
    public void handleVoiceEnd(int speakerId) {
        if (hakatacity.client.audio.RemoteVoice.isRemote(speakerId)) {
            hakatacity.client.audio.RemoteVoice.onEnd(speakerId);
        } else {
            ClientVoice.onVoiceEnd(speakerId);
        }
    }

    @Override
    public void handleRemoteState(hakatacity.network.MsgRemoteState msg) {
        hakatacity.client.audio.RemoteVoice.onState(msg);
    }

    @Override
    public void handleVoiceDenied() {
        VoiceSender.onDenied();
    }

    @Override
    public void handleChannelList(List<String> channels) {
        GuiChannelSelect.receive(channels);
    }
}
