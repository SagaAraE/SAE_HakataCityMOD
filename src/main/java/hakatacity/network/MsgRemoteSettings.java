package hakatacity.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.broadcast.remote.TileEntityRemoteBroadcaster;
import hakatacity.core.BroadcastPermission;
import hakatacity.core.ServerTasks;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;

/** クライアント → サーバー：遠隔放送ブロックの設定（チャンネル・音声）を保存する。OPのみ。 */
public class MsgRemoteSettings implements IMessage {

    public int x, y, z;
    public String channel = "";
    public String sound = "";
    public boolean continuous;

    public MsgRemoteSettings() {
    }

    public MsgRemoteSettings(int x, int y, int z, String channel, String sound, boolean continuous) {
        this.continuous = continuous;
        this.x = x;
        this.y = y;
        this.z = z;
        this.channel = channel;
        this.sound = sound;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        channel = ByteBufUtils.readUTF8String(buf);
        sound = ByteBufUtils.readUTF8String(buf);
        continuous = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        ByteBufUtils.writeUTF8String(buf, channel);
        ByteBufUtils.writeUTF8String(buf, sound);
        buf.writeBoolean(continuous);
    }

    public static class Handler implements IMessageHandler<MsgRemoteSettings, IMessage> {
        @Override
        public IMessage onMessage(final MsgRemoteSettings m, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            ServerTasks.add(new Runnable() {
                @Override
                public void run() {
                    if (!BroadcastPermission.isAdmin(player)) {
                        player.addChatMessage(new ChatComponentTranslation("sae_hakatacity.msg.adminOnly"));
                        return;
                    }
                    if (player.getDistanceSq(m.x + 0.5D, m.y + 0.5D, m.z + 0.5D) > 16.0D * 16.0D) {
                        return;
                    }
                    TileEntity te = player.worldObj.getTileEntity(m.x, m.y, m.z);
                    if (te instanceof TileEntityRemoteBroadcaster) {
                        ((TileEntityRemoteBroadcaster) te).applySettings(m.channel, m.sound, m.continuous);
                        player.addChatMessage(new ChatComponentTranslation("sae_hakatacity.msg.remoteSaved",
                                ((TileEntityRemoteBroadcaster) te).getChannel()));
                    }
                }
            });
            return null;
        }
    }
}
