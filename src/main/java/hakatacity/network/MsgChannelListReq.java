package hakatacity.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.broadcast.station.StationRegistry;
import hakatacity.core.ServerTasks;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;

/** クライアント → サーバー：チャンネル一覧をください（駅マイクの選択画面を開いた）。 */
public class MsgChannelListReq implements IMessage {

    public MsgChannelListReq() {
    }

    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static class Handler implements IMessageHandler<MsgChannelListReq, IMessage> {
        @Override
        public IMessage onMessage(MsgChannelListReq message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            ServerTasks.add(new Runnable() {
                @Override
                public void run() {
                    HakataNetwork.CHANNEL.sendTo(
                            new MsgChannelList(StationRegistry.get(player.worldObj).channelNames()), player);
                }
            });
            return null;
        }
    }
}
