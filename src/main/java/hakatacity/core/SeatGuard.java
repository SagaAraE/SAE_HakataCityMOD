package hakatacity.core;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import hakatacity.broadcast.train.TrainCompat;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * RTMの座席・運転台に座っている間、左クリックでブロックを壊したり、物を叩いたりできないようにする（サーバー側）。
 * 使うかどうかはプレイヤーごと（クライアントの設定画面）で選び、MsgSeatGuard で届く。届くまでは使う扱い。
 * OP・クリエイティブモードの人も同じ。
 */
public class SeatGuard {

    private static final Map<UUID, Boolean> ENABLED = new ConcurrentHashMap<UUID, Boolean>();

    public static void setEnabled(EntityPlayer player, boolean on) {
        ENABLED.put(player.getUniqueID(), on);
    }

    /** 座席・運転台に座っていて、この人が止める設定にしているか */
    public static boolean blocks(EntityPlayer player) {
        if (player == null || !isSeated(player)) {
            return false;
        }
        Boolean on = ENABLED.get(player.getUniqueID());
        return on == null || on;
    }

    /** RTMの車両（運転台）か座席に乗っているか（クライアントでも使う） */
    public static boolean isSeated(EntityPlayer player) {
        Entity riding = player.ridingEntity;
        return riding != null && TrainCompat.available()
                && (TrainCompat.isTrain(riding) || TrainCompat.isFloor(riding));
    }

    // MinecraftForge.EVENT_BUS

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK && !event.entityPlayer.worldObj.isRemote
                && blocks(event.entityPlayer)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onBreak(BlockEvent.BreakEvent event) {
        if (blocks(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onAttack(AttackEntityEvent event) {
        if (!event.entityPlayer.worldObj.isRemote && blocks(event.entityPlayer)) {
            event.setCanceled(true);
        }
    }

    // FML バス

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ENABLED.remove(event.player.getUniqueID());
        CrewControl.forget(event.player);
    }
}
