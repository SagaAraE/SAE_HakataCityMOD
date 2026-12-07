package hakatacity.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.broadcast.station.TileEntityStationSpeaker;
import hakatacity.core.BroadcastPermission;
import hakatacity.core.ServerTasks;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;

/** クライアント → サーバー：放送スピーカーの設定（チャンネル名・範囲・エコー）を保存する。OPのみ。 */
public class MsgSpeakerSettings implements IMessage {

    public int x, y, z;
    public String channel = "";
    public int widthX, up, down, widthZ;
    public byte echo;

    public MsgSpeakerSettings() {
    }

    public MsgSpeakerSettings(int x, int y, int z, String channel, int widthX, int up, int down, int widthZ, byte echo) {
        this.echo = echo;
        this.x = x;
        this.y = y;
        this.z = z;
        this.channel = channel;
        this.widthX = widthX;
        this.up = up;
        this.down = down;
        this.widthZ = widthZ;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        channel = ByteBufUtils.readUTF8String(buf);
        widthX = buf.readShort();
        up = buf.readShort();
        down = buf.readShort();
        widthZ = buf.readShort();
        echo = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        ByteBufUtils.writeUTF8String(buf, channel);
        buf.writeShort(widthX);
        buf.writeShort(up);
        buf.writeShort(down);
        buf.writeShort(widthZ);
        buf.writeByte(echo);
    }

    public static class Handler implements IMessageHandler<MsgSpeakerSettings, IMessage> {
        @Override
        public IMessage onMessage(final MsgSpeakerSettings m, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            ServerTasks.add(new Runnable() {
                @Override
                public void run() {
                    if (!BroadcastPermission.isAdmin(player)) {
                        player.addChatMessage(new ChatComponentTranslation("sae_hakatacity.msg.adminOnly"));
                        return;
                    }
                    if (player.getDistanceSq(m.x + 0.5D, m.y + 0.5D, m.z + 0.5D) > 16.0D * 16.0D) {
                        return; // 遠すぎる
                    }
                    TileEntity te = player.worldObj.getTileEntity(m.x, m.y, m.z);
                    if (te instanceof TileEntityStationSpeaker) {
                        ((TileEntityStationSpeaker) te).applySettings(m.channel, m.widthX, m.up, m.down, m.widthZ, m.echo);
                        player.addChatMessage(new ChatComponentTranslation("sae_hakatacity.msg.speakerSaved",
                                ((TileEntityStationSpeaker) te).getChannel()));
                    }
                }
            });
            return null;
        }
    }
}
