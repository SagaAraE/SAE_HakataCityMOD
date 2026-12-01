package hakatacity.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.HakataCityMod;
import io.netty.buffer.ByteBuf;

/** サーバー → クライアント：放送できない（理由はチャットで別に知らせる）。送信キーを離すまで送信を止める。 */
public class MsgVoiceDenied implements IMessage {

    public MsgVoiceDenied() {
    }

    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static class Handler implements IMessageHandler<MsgVoiceDenied, IMessage> {
        @Override
        public IMessage onMessage(MsgVoiceDenied message, MessageContext ctx) {
            HakataCityMod.proxy.handleVoiceDenied();
            return null;
        }
    }
}
