package hakatacity.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.HakataCityMod;
import io.netty.buffer.ByteBuf;

/** サーバー → クライアント：sd_ 車両の扉のチャイムを、この車両の位置から count 回鳴らす。 */
public class MsgDoorChime implements IMessage {

    public int carId;
    public byte count;

    public MsgDoorChime() {
    }

    public MsgDoorChime(int carId, int count) {
        this.carId = carId;
        this.count = (byte) count;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        carId = buf.readInt();
        count = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(carId);
        buf.writeByte(count);
    }

    public static class Handler implements IMessageHandler<MsgDoorChime, IMessage> {
        @Override
        public IMessage onMessage(MsgDoorChime message, MessageContext ctx) {
            HakataCityMod.proxy.playDoorChime(message.carId, message.count);
            return null;
        }
    }
}
