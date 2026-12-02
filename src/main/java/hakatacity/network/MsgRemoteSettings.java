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
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;

/** クライアント → サーバー：遠隔放送ブロックの設定（パターン・チャンネル・再生モード）を保存する。OPのみ。 */
public class MsgRemoteSettings implements IMessage {

    public int x, y, z;
    public NBTTagCompound settings = new NBTTagCompound();

    public MsgRemoteSettings() {
    }

    public MsgRemoteSettings(int x, int y, int z, NBTTagCompound settings) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.settings = settings;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        settings = ByteBufUtils.readTag(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        ByteBufUtils.writeTag(buf, settings);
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
                    if (m.settings == null
                            || player.getDistanceSq(m.x + 0.5D, m.y + 0.5D, m.z + 0.5D) > 16.0D * 16.0D) {
                        return;
                    }
                    TileEntity te = player.worldObj.getTileEntity(m.x, m.y, m.z);
                    if (te instanceof TileEntityRemoteBroadcaster) {
                        ((TileEntityRemoteBroadcaster) te).applySettingsTag(m.settings);
                        player.addChatMessage(new ChatComponentTranslation("sae_hakatacity.msg.remoteSaved2"));
                    }
                }
            });
            return null;
        }
    }
}
