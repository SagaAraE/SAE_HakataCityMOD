package hakatacity.core;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgPermission;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 各プレイヤーに「放送できるか」「スピーカーを設定できるか」を知らせる（サーバー側）。
 * ログイン時・2秒ごと（/op・/deop の反映）・/hosomod の切り替え時に確認し、変わっていれば送る。
 * クライアントはこれを画面の出し分けに使うだけで、実際の許可はサーバーが毎回判定する。
 */
public class PermissionTracker {

    private static final int CHECK_TICKS = 40;

    private static PermissionTracker instance;

    /** 最後に知らせた値（bit0 = 放送可、bit1 = 管理可） */
    private final Map<UUID, Integer> last = new HashMap<UUID, Integer>();

    public PermissionTracker() {
        instance = this;
    }

    public static void recheckAll() {
        MinecraftServer server = MinecraftServer.getServer();
        if (instance == null || server == null) {
            return;
        }
        for (Object o : server.getConfigurationManager().playerEntityList) {
            instance.check((EntityPlayer) o);
        }
    }

    private void check(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        boolean broadcast = BroadcastPermission.canBroadcast(player);
        boolean admin = BroadcastPermission.isAdmin(player);
        int value = (broadcast ? 1 : 0) | (admin ? 2 : 0);
        Integer prev = last.get(player.getUniqueID());
        if (prev == null || prev != value) {
            last.put(player.getUniqueID(), value);
            HakataNetwork.CHANNEL.sendTo(new MsgPermission(broadcast, admin), (EntityPlayerMP) player);
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.worldObj.isRemote) {
            return;
        }
        if (event.player.ticksExisted % CHECK_TICKS == 0) {
            check(event.player);
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        last.remove(event.player.getUniqueID());
        check(event.player);
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        last.remove(event.player.getUniqueID());
    }
}
