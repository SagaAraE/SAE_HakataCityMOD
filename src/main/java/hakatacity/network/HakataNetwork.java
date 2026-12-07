package hakatacity.network;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** 通信チャンネル。 */
public final class HakataNetwork {

    public static SimpleNetworkWrapper CHANNEL;

    private HakataNetwork() {
    }

    public static void init() {
        CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("SAE_HakataCity");
        // クライアント → サーバー
        CHANNEL.registerMessage(MsgVoiceStart.Handler.class, MsgVoiceStart.class, 0, Side.SERVER);
        CHANNEL.registerMessage(MsgVoiceFrames.Handler.class, MsgVoiceFrames.class, 1, Side.SERVER);
        CHANNEL.registerMessage(MsgVoiceEnd.Handler.class, MsgVoiceEnd.class, 2, Side.SERVER);
        CHANNEL.registerMessage(MsgChannelListReq.Handler.class, MsgChannelListReq.class, 3, Side.SERVER);
        CHANNEL.registerMessage(MsgSetMicChannel.Handler.class, MsgSetMicChannel.class, 4, Side.SERVER);
        CHANNEL.registerMessage(MsgSpeakerSettings.Handler.class, MsgSpeakerSettings.class, 5, Side.SERVER);
        // サーバー → クライアント
        CHANNEL.registerMessage(MsgPermission.Handler.class, MsgPermission.class, 6, Side.CLIENT);
        CHANNEL.registerMessage(MsgVoiceOut.Handler.class, MsgVoiceOut.class, 7, Side.CLIENT);
        CHANNEL.registerMessage(MsgVoiceEndOut.Handler.class, MsgVoiceEndOut.class, 8, Side.CLIENT);
        CHANNEL.registerMessage(MsgVoiceDenied.Handler.class, MsgVoiceDenied.class, 9, Side.CLIENT);
        CHANNEL.registerMessage(MsgChannelList.Handler.class, MsgChannelList.class, 10, Side.CLIENT);
        CHANNEL.registerMessage(MsgOpenRemoteGui.Handler.class, MsgOpenRemoteGui.class, 11, Side.CLIENT);
        CHANNEL.registerMessage(MsgRemoteSettings.Handler.class, MsgRemoteSettings.class, 12, Side.SERVER);
        CHANNEL.registerMessage(MsgRemoteState.Handler.class, MsgRemoteState.class, 13, Side.CLIENT);
        CHANNEL.registerMessage(MsgSeatGuard.Handler.class, MsgSeatGuard.class, 14, Side.SERVER);
        CHANNEL.registerMessage(MsgCrewAction.Handler.class, MsgCrewAction.class, 15, Side.SERVER);
        CHANNEL.registerMessage(MsgBell.Handler.class, MsgBell.class, 16, Side.CLIENT);
        CHANNEL.registerMessage(MsgDoorChime.Handler.class, MsgDoorChime.class, 17, Side.CLIENT);
    }
}
