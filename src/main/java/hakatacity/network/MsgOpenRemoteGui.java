package hakatacity.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.HakataCityMod;
import io.netty.buffer.ByteBuf;

import java.util.ArrayList;
import java.util.List;

/** サーバー → クライアント：遠隔放送ブロックの設定画面を開く（今の設定と、選べる音声の一覧）。 */
public class MsgOpenRemoteGui implements IMessage {

    public int x, y, z;
    public String channel = "";
    public String sound = "";
    public List<String> sounds = new ArrayList<String>();

    public MsgOpenRemoteGui() {
    }

    public MsgOpenRemoteGui(int x, int y, int z, String channel, String sound, List<String> sounds) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.channel = channel;
        this.sound = sound;
        this.sounds = sounds;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        channel = ByteBufUtils.readUTF8String(buf);
        sound = ByteBufUtils.readUTF8String(buf);
        int n = Math.min(buf.readUnsignedShort(), 1000);
        sounds = new ArrayList<String>();
        for (int i = 0; i < n; i++) {
            sounds.add(ByteBufUtils.readUTF8String(buf));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        ByteBufUtils.writeUTF8String(buf, channel);
        ByteBufUtils.writeUTF8String(buf, sound);
        int n = Math.min(sounds.size(), 1000);
        buf.writeShort(n);
        for (int i = 0; i < n; i++) {
            ByteBufUtils.writeUTF8String(buf, sounds.get(i));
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
