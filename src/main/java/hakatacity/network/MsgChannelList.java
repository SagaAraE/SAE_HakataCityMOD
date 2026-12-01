package hakatacity.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.HakataCityMod;
import io.netty.buffer.ByteBuf;

import java.util.ArrayList;
import java.util.List;

/** サーバー → クライアント：チャンネル名の一覧（名前順）。 */
public class MsgChannelList implements IMessage {

    private static final int MAX = 2000;

    public List<String> channels = new ArrayList<String>();

    public MsgChannelList() {
    }

    public MsgChannelList(List<String> channels) {
        this.channels = channels;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int n = buf.readUnsignedShort();
        channels = new ArrayList<String>();
        for (int i = 0; i < n && i < MAX; i++) {
            channels.add(ByteBufUtils.readUTF8String(buf));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        int n = Math.min(channels.size(), MAX);
        buf.writeShort(n);
        for (int i = 0; i < n; i++) {
            ByteBufUtils.writeUTF8String(buf, channels.get(i));
        }
    }

    public static class Handler implements IMessageHandler<MsgChannelList, IMessage> {
        @Override
        public IMessage onMessage(MsgChannelList message, MessageContext ctx) {
            HakataCityMod.proxy.handleChannelList(message.channels);
            return null;
        }
    }
}
