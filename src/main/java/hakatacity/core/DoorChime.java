package hakatacity.core;

import hakatacity.broadcast.train.TrainCompat;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgDoorChime;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * sd_ 車両（trainName に「sd_」を含み、「sd_nc_」を含まない車両。大文字・小文字は区別しない）の扉のチャイム（サーバー側）。
 *  ・扉が開いたら1回、閉まったら2回、その車両の位置から鳴らす（RTMの操作・コマンド・このmodの操作のどれでも）
 *  ・乗務員室で Enter（運転台に着席していればスペースも）を押している間は、チャイムを切れ目なく繰り返す。
 *    その間は、開扉・閉扉のチャイムは鳴らさない。離したら、鳴っている1回を最後まで鳴らして止まる
 */
public final class DoorChime {

    /** チャイム1回の長さ（tick、1.524秒） */
    private static final int LENGTH_TICKS = 31;
    /** 押している合図が途切れてから、離したとみなすまで（tick） */
    private static final int HOLD_TIMEOUT = 4;
    private static final double SEND_RANGE = 24.0D;

    /** 車両 → 前のtickの扉の状態 */
    private static final Map<Entity, Integer> LAST_DOOR = new WeakHashMap<Entity, Integer>();
    /** 車両 → 繰り返しを続ける最後の時刻 */
    private static final Map<Entity, Long> HOLD_UNTIL = new WeakHashMap<Entity, Long>();
    /** 車両 → 次の繰り返しのチャイムを鳴らしてよい時刻 */
    private static final Map<Entity, Long> NEXT_REPEAT = new WeakHashMap<Entity, Long>();

    private DoorChime() {
    }

    /** 対象の車両か（「sd_」「sd_nc_」は大文字・小文字を区別しない） */
    public static boolean isTarget(String trainName) {
        if (trainName == null) {
            return false;
        }
        String n = trainName.toLowerCase(java.util.Locale.ROOT);
        return n.contains("sd_") && !n.contains("sd_nc_");
    }

    /** 乗務員室で繰り返しのキーを押している（CrewControl から2tickごとに呼ばれる）。編成の全車両に印を付ける。 */
    public static void hold(Entity car) {
        if (!isTarget(TrainCompat.getModelName(car))) {
            return;
        }
        long until = car.worldObj.getTotalWorldTime() + HOLD_TIMEOUT;
        for (Entity c : TrainCompat.getFormationCars(car)) {
            HOLD_UNTIL.put(c, until);
        }
    }

    /** 毎tick（サーバー）で呼ぶ。 */
    public static void tick() {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || !TrainCompat.available()) {
            return;
        }
        for (WorldServer world : server.worldServers) {
            if (world == null) {
                continue;
            }
            long now = world.getTotalWorldTime();
            for (Object o : world.loadedEntityList.toArray()) {
                Entity e = (Entity) o;
                if (!TrainCompat.isTrain(e) || e.isDead || !isTarget(TrainCompat.getModelName(e))) {
                    continue;
                }
                Long until = HOLD_UNTIL.get(e);
                boolean holding = until != null && until >= now;
                int door = TrainCompat.getStateData(e, TrainCompat.STATE_DOOR);
                Integer prev = LAST_DOOR.put(e, door);
                if (holding) {
                    Long next = NEXT_REPEAT.get(e);
                    if (next == null || now >= next) {
                        send(world, e, 1);
                        NEXT_REPEAT.put(e, now + LENGTH_TICKS);
                    }
                } else if (prev != null && prev != door) {
                    boolean opened = (door & ~prev) != 0;
                    send(world, e, opened ? 1 : 2);
                }
            }
        }
    }

    private static void send(WorldServer world, Entity car, int count) {
        MsgDoorChime msg = new MsgDoorChime(car.getEntityId(), count);
        for (Object o : world.playerEntities) {
            EntityPlayerMP p = (EntityPlayerMP) o;
            if (p.getDistanceSqToEntity(car) <= SEND_RANGE * SEND_RANGE) {
                HakataNetwork.CHANNEL.sendTo(msg, p);
            }
        }
    }
}
