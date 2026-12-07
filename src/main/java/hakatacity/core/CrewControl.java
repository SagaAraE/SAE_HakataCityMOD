package hakatacity.core;

import hakatacity.broadcast.item.ItemConductorKey;
import hakatacity.broadcast.train.TrainCompat;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgBell;
import hakatacity.network.MsgCrewAction;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 乗務員室からの車両の操作（サーバー側）。どれもOPだけ、先頭・最後尾車両の乗務員室（または運転台）でだけ。
 *  ・車両の放送：←→で選び（運転台と共有）、I で流す（運転台に着席している人は RTM の操作に任せる）
 *  ・扉：車掌キーを持って「]」で開扉・「[」で閉扉。寄っている側の扉だけ。中央では何もしない
 *  ・ベル：O で、編成の両端の乗務員室・運転台に鳴らす（2tick に1回まで）
 * 条件に合わないときは、何も知らせずに無視する。
 */
public final class CrewControl {

    /** RTM の放送と同じ聞こえる距離 */
    private static final float ANNOUNCE_RANGE = 32.0F;
    /** 扉の左右を決める、車両の中心線からの寄り（車外放送と同じ） */
    private static final double MIN_SIDE = 0.3D;
    private static final int BELL_INTERVAL = 2;

    private static final Map<UUID, Long> LAST_BELL = new ConcurrentHashMap<UUID, Long>();

    private CrewControl() {
    }

    public static void handle(EntityPlayerMP player, byte action) {
        if (player == null || !TrainCompat.available() || !BroadcastPermission.isAdmin(player)) {
            return;
        }
        Entity car = TrainCompat.findConductorCar(player, ServerConfig.conductorZone);
        if (car == null) {
            return;
        }
        boolean driverSeat = player.ridingEntity == car;
        switch (action) {
            case MsgCrewAction.ANNOUNCE_PREV:
            case MsgCrewAction.ANNOUNCE_NEXT:
                if (!driverSeat) {
                    selectAnnouncement(player, car, action == MsgCrewAction.ANNOUNCE_NEXT ? 1 : -1);
                }
                break;
            case MsgCrewAction.ANNOUNCE_PLAY:
                if (!driverSeat) {
                    playAnnouncement(car);
                }
                break;
            case MsgCrewAction.DOOR_OPEN:
            case MsgCrewAction.DOOR_CLOSE:
                door(player, car, action == MsgCrewAction.DOOR_OPEN);
                break;
            case MsgCrewAction.BELL:
                bell(player, car);
                break;
            default:
                break;
        }
    }

    private static void selectAnnouncement(EntityPlayerMP player, Entity car, int delta) {
        String[][] list = TrainCompat.getAnnouncements(car);
        if (list == null || list.length == 0) {
            return;
        }
        int idx = TrainCompat.getStateData(car, TrainCompat.STATE_ANNOUNCEMENT);
        idx = ((idx + delta) % list.length + list.length) % list.length;
        if (TrainCompat.setStateData(car, TrainCompat.STATE_ANNOUNCEMENT, idx) && list[idx].length > 0) {
            player.addChatMessage(new ChatComponentTranslation("sae_hakatacity.msg.announceSelected", list[idx][0]));
        }
    }

    private static void playAnnouncement(Entity car) {
        String[][] list = TrainCompat.getAnnouncements(car);
        if (list == null || list.length == 0) {
            return;
        }
        int idx = TrainCompat.getStateData(car, TrainCompat.STATE_ANNOUNCEMENT);
        if (idx < 0 || idx >= list.length || list[idx].length < 2) {
            return;
        }
        TrainCompat.playOnFormation(car, list[idx][1], ANNOUNCE_RANGE);
    }

    private static void door(EntityPlayerMP player, Entity car, boolean open) {
        ItemStack held = player.getHeldItem();
        if (held == null || !(held.getItem() instanceof ItemConductorKey)) {
            return;
        }
        double x = player.ridingEntity != null ? player.ridingEntity.posX : player.posX;
        double z = player.ridingEntity != null ? player.ridingEntity.posZ : player.posZ;
        int side = TrainCompat.sideOfCar(car, x, z, MIN_SIDE);
        if (side == 0) {
            return; // 中央では何もしない
        }
        if (ServerConfig.doorSideInvert) {
            side = -side;
        }
        if (open && Math.abs(TrainCompat.getSpeed(car)) > 0.0F) {
            return; // 走行中は開扉しない（RTMと同じ）
        }
        // この車両に記録された状態は「この車両のモデルの右・左」。編成に渡すときは、
        // 車両の向き（trainDirection）が 0 でなければ左右を入れ替えた並びにする（RTMの Formation と同じ）
        boolean flipped = TrainCompat.getTrainDirection(car) != 0;
        int st = TrainCompat.getStateData(car, TrainCompat.STATE_DOOR);
        int carR = st & 1, carL = (st >> 1) & 1;
        if (side > 0) {
            carR = open ? 1 : 0;
        } else {
            carL = open ? 1 : 0;
        }
        int inR = flipped ? carL : carR;
        int inL = flipped ? carR : carL;
        TrainCompat.setStateData(car, TrainCompat.STATE_DOOR, inL << 1 | inR);
    }

    private static void bell(EntityPlayerMP player, Entity car) {
        long now = player.worldObj.getTotalWorldTime();
        Long last = LAST_BELL.get(player.getUniqueID());
        if (last != null && now - last < BELL_INTERVAL && now >= last) {
            return;
        }
        LAST_BELL.put(player.getUniqueID(), now);
        List<Entity> cars = TrainCompat.getFormationCars(car);
        MsgBell msg = new MsgBell(car.getEntityId());
        for (Object o : player.worldObj.playerEntities) {
            EntityPlayerMP l = (EntityPlayerMP) o;
            if (l == player || (l.getDistanceSqToEntity(car) < 200.0D * 200.0D
                    && TrainCompat.isInCab(l, cars, ServerConfig.conductorZone))) {
                HakataNetwork.CHANNEL.sendTo(msg, l);
            }
        }
    }

    public static void forget(EntityPlayer player) {
        LAST_BELL.remove(player.getUniqueID());
    }
}
