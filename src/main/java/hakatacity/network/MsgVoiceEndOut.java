package hakatacity.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.HakataCityMod;
import io.netty.buffer.ByteBuf;

/** サーバー → クライアント：その人の放送が終わった。 */
public class MsgVoiceEndOut implements IMessage {

    public int speakerId;

    public MsgVoiceEndOut() {
    }

    public MsgVoiceEndOut(int speakerId) {
        this.speakerId = speakerId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        speakerId = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(speakerId);
    }

    public static class Handler implements IMessageHandler<MsgVoiceEndOut, IMessage> {
        @Override
        public IMessage onMessage(MsgVoiceEndOut message, MessageContext ctx) {
            HakataCityMod.proxy.handleVoiceEnd(message.speakerId);
            return null;
        }
    }
}
