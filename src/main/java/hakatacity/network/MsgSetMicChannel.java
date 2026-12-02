package hakatacity.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.broadcast.item.ItemStationMic;
import hakatacity.broadcast.station.ChannelSelection;
import hakatacity.core.ServerTasks;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** クライアント → サーバー：手に持っている駅マイクのチャンネル（単独／複数）を変える。 */
public class MsgSetMicChannel implements IMessage {

    public NBTTagCompound selection = new NBTTagCompound();

    public MsgSetMicChannel() {
    }

    public MsgSetMicChannel(ChannelSelection sel) {
        sel.writeTo(selection);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        selection = ByteBufUtils.readTag(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeTag(buf, selection);
    }

    public static class Handler implements IMessageHandler<MsgSetMicChannel, IMessage> {
        @Override
        public IMessage onMessage(final MsgSetMicChannel message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            ServerTasks.add(new Runnable() {
                @Override
                public void run() {
                    ItemStack held = player.getHeldItem();
                    if (held != null && held.getItem() instanceof ItemStationMic) {
                        ItemStationMic.setSelection(held, ChannelSelection.readFrom(message.selection));
                        player.inventoryContainer.detectAndSendChanges();
                    }
                }
            });
            return null;
        }
    }
}
