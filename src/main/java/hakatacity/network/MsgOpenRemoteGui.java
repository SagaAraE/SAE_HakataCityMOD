package hakatacity.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.HakataCityMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;

import java.util.ArrayList;
import java.util.List;

/** サーバー → クライアント：遠隔放送ブロックの設定画面を開く（今の設定と、選べるチャンネルの一覧）。 */
public class MsgOpenRemoteGui implements IMessage {

    public int x, y, z;
    public NBTTagCompound settings = new NBTTagCompound();
    public List<String> channels = new ArrayList<String>();

    public MsgOpenRemoteGui() {
    }

    public MsgOpenRemoteGui(int x, int y, int z, NBTTagCompound settings, List<String> channels) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.settings = settings;
        this.channels = channels;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        settings = ByteBufUtils.readTag(buf);
        int n = Math.min(buf.readUnsignedShort(), 2000);
        channels = new ArrayList<String>();
        for (int i = 0; i < n; i++) {
            channels.add(ByteBufUtils.readUTF8String(buf));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        ByteBufUtils.writeTag(buf, settings);
        int n = Math.min(channels.size(), 2000);
        buf.writeShort(n);
        for (int i = 0; i < n; i++) {
            ByteBufUtils.writeUTF8String(buf, channels.get(i));
        }
    }

    public static class Handler implements IMessageHandler<MsgOpenRemoteGui, IMessage> {
        @Override
        public IMessage onMessage(MsgOpenRemoteGui message, MessageContext ctx) {
            HakataCityMod.proxy.openRemoteGui(message);
            return null;
        }
    }
}
