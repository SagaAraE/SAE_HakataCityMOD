package hakatacity.core;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

/**
 * 権限の判定（サーバー側）。
 *  ・放送：シングルプレイ（LAN公開した世界のホストを含む）は常に可。
 *          それ以外は、設定が「OPのみ」ならOP（権限レベル不問）だけ、「全員」なら誰でも。
 *  ・管理（放送スピーカーの設定変更、/hosomod）：OP（レベル不問）またはシングルプレイのホストのみ。
 */
public final class BroadcastPermission {

    private BroadcastPermission() {
    }

    /** 放送できるか。 */
    public static boolean canBroadcast(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) {
            return false;
        }
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) {
            return false;
        }
        if (isSingleplayerHost(server, player)) {
            return true;
        }
        return !ServerConfig.isOpOnly() || isOp(server, (EntityPlayerMP) player);
    }

    /** 放送スピーカーの設定を変更できるか。 */
    public static boolean isAdmin(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) {
            return false;
        }
        MinecraftServer server = MinecraftServer.getServer();
        return server != null && (isSingleplayerHost(server, player) || isOp(server, (EntityPlayerMP) player));
    }

    /** OP（ops.json に入っている）か。権限レベルは問わない。 */
    public static boolean isOp(MinecraftServer server, EntityPlayerMP player) {
        return server.getConfigurationManager().func_152596_g(player.getGameProfile());
    }

    /** シングルプレイの世界を遊んでいる本人（LAN公開時のホスト）か。 */
    public static boolean isSingleplayerHost(MinecraftServer server, EntityPlayer player) {
        return !server.isDedicatedServer() && player.getCommandSenderName().equals(server.getServerOwner());
    }
}
