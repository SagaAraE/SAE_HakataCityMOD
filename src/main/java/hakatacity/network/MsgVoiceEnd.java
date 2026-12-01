package hakatacity.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.broadcast.server.VoiceServer;
import io.netty.buffer.ByteBuf;

/** クライアント → サーバー：放送を終える（送信キーを離した）。 */
public class MsgVoiceEnd implements IMessage {

    public MsgVoiceEnd() {
    }

    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static class Handler implements IMessageHandler<MsgVoiceEnd, IMessage> {
        @Override
        public IMessage onMessage(MsgVoiceEnd message, MessageContext ctx) {
            VoiceServer.onEnd(ctx.getServerHandler().playerEntity);
            return null;
        }
    }
}
