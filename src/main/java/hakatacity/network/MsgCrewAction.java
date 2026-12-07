package hakatacity.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.core.CrewControl;
import hakatacity.core.ServerTasks;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;

/** クライアント → サーバー：乗務員室からの車両の操作（放送の選択・放送・扉・ベル）。 */
public class MsgCrewAction implements IMessage {

    public static final byte ANNOUNCE_PREV = 0;
    public static final byte ANNOUNCE_NEXT = 1;
    public static final byte ANNOUNCE_PLAY = 2;
    public static final byte DOOR_OPEN = 3;
    public static final byte DOOR_CLOSE = 4;
    public static final byte BELL = 5;
    /** sd_ 車両の扉のチャイムを繰り返す（押している間、2tickごとに送る） */
    public static final byte CHIME_HOLD = 6;

    public byte action;

    public MsgCrewAction() {
    }

    public MsgCrewAction(byte action) {
        this.action = action;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(action);
    }

    public static class Handler implements IMessageHandler<MsgCrewAction, IMessage> {
        @Override
        public IMessage onMessage(final MsgCrewAction message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            ServerTasks.add(new Runnable() {
                @Override
                public void run() {
                    CrewControl.handle(player, message.action);
                }
            });
            return null;
        }
    }
}
