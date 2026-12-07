package hakatacity.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.HakataCityMod;
import io.netty.buffer.ByteBuf;

/** サーバー → クライアント：ベルを鳴らす（どの車両のベルか）。 */
public class MsgBell implements IMessage {

    public int carId;

    public MsgBell() {
    }

    public MsgBell(int carId) {
        this.carId = carId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        carId = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(carId);
    }

    public static class Handler implements IMessageHandler<MsgBell, IMessage> {
        @Override
        public IMessage onMessage(MsgBell message, MessageContext ctx) {
            HakataCityMod.proxy.playBell(message.carId);
            return null;
        }
    }
}
