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
    public boolean continuous;
    public List<String> sounds = new ArrayList<String>();
    /** 選べるチャンネル（名前順） */
    public List<String> channels = new ArrayList<String>();

    public MsgOpenRemoteGui() {
    }

    public MsgOpenRemoteGui(int x, int y, int z, String channel, String sound, boolean continuous,
                            List<String> sounds, List<String> channels) {
        this.continuous = continuous;
        this.channels = channels;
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
        continuous = buf.readBoolean();
        sounds = readList(buf);
        channels = readList(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        ByteBufUtils.writeUTF8String(buf, channel);
        ByteBufUtils.writeUTF8String(buf, sound);
        buf.writeBoolean(continuous);
        writeList(buf, sounds);
        writeList(buf, channels);
    }

    private static List<String> readList(ByteBuf buf) {
        int n = Math.min(buf.readUnsignedShort(), 2000);
        List<String> list = new ArrayList<String>();
        for (int i = 0; i < n; i++) {
            list.add(ByteBufUtils.readUTF8String(buf));
        }
        return list;
    }

    private static void writeList(ByteBuf buf, List<String> list) {
        int n = Math.min(list.size(), 2000);
        buf.writeShort(n);
        for (int i = 0; i < n; i++) {
            ByteBufUtils.writeUTF8String(buf, list.get(i));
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
