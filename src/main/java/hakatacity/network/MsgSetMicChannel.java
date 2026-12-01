package hakatacity.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.broadcast.item.ItemStationMic;
import hakatacity.core.ServerTasks;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

/** クライアント → サーバー：手に持っている駅マイクのチャンネルを変える。 */
public class MsgSetMicChannel implements IMessage {

    public String channel = "";

    public MsgSetMicChannel() {
    }

    public MsgSetMicChannel(String channel) {
        this.channel = channel;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        channel = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, channel);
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
                        ItemStationMic.setChannel(held, message.channel);
                        player.inventoryContainer.detectAndSendChanges();
                    }
                }
            });
            return null;
        }
    }
}
