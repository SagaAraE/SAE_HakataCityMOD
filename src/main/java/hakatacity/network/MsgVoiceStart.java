package hakatacity.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.broadcast.server.VoiceServer;
import io.netty.buffer.ByteBuf;

/** クライアント → サーバー：放送を始める（送信キーを押した）。チャンネルは手に持ったマイクからサーバーが読む。 */
public class MsgVoiceStart implements IMessage {

    public byte type;

    public MsgVoiceStart() {
    }

    public MsgVoiceStart(byte type) {
        this.type = type;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        type = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(type);
    }

    public static class Handler implements IMessageHandler<MsgVoiceStart, IMessage> {
        @Override
        public IMessage onMessage(MsgVoiceStart message, MessageContext ctx) {
            VoiceServer.onStart(ctx.getServerHandler().playerEntity, message.type);
            return null;
        }
    }
}
