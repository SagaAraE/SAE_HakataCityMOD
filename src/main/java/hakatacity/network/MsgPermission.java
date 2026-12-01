package hakatacity.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.core.ClientState;
import io.netty.buffer.ByteBuf;

/** サーバー → クライアント：「放送できるか」「スピーカーを設定できるか」。 */
public class MsgPermission implements IMessage {

    public boolean canBroadcast;
    public boolean isAdmin;

    public MsgPermission() {
    }

    public MsgPermission(boolean canBroadcast, boolean isAdmin) {
        this.canBroadcast = canBroadcast;
        this.isAdmin = isAdmin;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        canBroadcast = buf.readBoolean();
        isAdmin = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(canBroadcast);
        buf.writeBoolean(isAdmin);
    }

    public static class Handler implements IMessageHandler<MsgPermission, IMessage> {
        @Override
        public IMessage onMessage(MsgPermission message, MessageContext ctx) {
            ClientState.canBroadcast = message.canBroadcast;
            ClientState.isAdmin = message.isAdmin;
            return null;
        }
    }
}
