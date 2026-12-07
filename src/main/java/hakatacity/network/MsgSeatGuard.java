package hakatacity.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.core.SeatGuard;
import io.netty.buffer.ByteBuf;

/** クライアント → サーバー：座席に座っている間、左クリックでの破壊などを止めるかどうか（設定画面の選択）。 */
public class MsgSeatGuard implements IMessage {

    public boolean enabled;

    public MsgSeatGuard() {
    }

    public MsgSeatGuard(boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        enabled = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(enabled);
    }

    public static class Handler implements IMessageHandler<MsgSeatGuard, IMessage> {
        @Override
        public IMessage onMessage(MsgSeatGuard message, MessageContext ctx) {
            SeatGuard.setEnabled(ctx.getServerHandler().playerEntity, message.enabled);
            return null;
        }
    }
}
