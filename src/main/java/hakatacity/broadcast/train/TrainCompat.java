package hakatacity.broadcast.train;

import hakatacity.core.ServerConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * KaizPatchX（RTM）との連携。ビルド時に KaizPatchX の jar が要らないよう、すべてリフレクションで呼ぶ。
 * KaizPatchX が無い環境では available() が false になり、車内放送だけが使えなくなる。
 *
 * 使っているもの（KaizPatchX master で確認）：
 *  ・jp.ngt.rtm.entity.train.EntityTrainBase … getFormation()、getModelSet().getConfig().trainDistance、getBogie(int)
 *  ・jp.ngt.rtm.entity.train.util.Formation   … size()、get(int)（FormationEntry。フィールド train を持つ）
 *  ・jp.ngt.rtm.entity.train.parts.EntityFloor … getVehicle()（親の車両）
 */
public final class TrainCompat {

    /** 車両の幅の半分（KaizPatchX の TRAIN_WIDTH = 2.75 の半分）＋少しの余裕 */
    public static final double HALF_WIDTH = 1.375D + 0.3D;
    /** 車両の基準位置から、床より下・天井より上をどこまで車内とみなすか */
    public static final double BELOW = 1.5D;
    public static final double ABOVE = 4.5D;

    private static boolean available;
    private static Class<?> trainClass;
    private static Class<?> floorClass;

    /** シングルプレイでは内部サーバーと画面の2つのスレッドから使うので、同期付きにする */
    private static final Map<Entity, Float> HALF_LENGTH_CACHE =
            Collections.synchronizedMap(new WeakHashMap<Entity, Float>());
    /** 見つけたメソッドの控え（クラス名#メソッド名 → メソッド。見つからなかったものは NONE） */
    private static final Map<String, Method> METHOD_CACHE = new ConcurrentHashMap<String, Method>();
    private static final Method NONE;

    static {
        Method none = null;
        try {
            none = Object.class.getDeclaredMethod("toString");
        } catch (NoSuchMethodException ignored) {
            // 起こらない
        }
        NONE = none;
    }

    private TrainCompat() {
    }

    public static void init() {
        try {
            trainClass = Class.forName("jp.ngt.rtm.entity.train.EntityTrainBase");
            available = true;
        } catch (Throwable t) {
            available = false;
        }
        try {
            floorClass = Class.forName("jp.ngt.rtm.entity.train.parts.EntityFloor");
        } catch (Throwable t) {
            floorClass = null;
        }
    }

    public static boolean available() {
        return available;
    }

    public static boolean isTrain(Entity e) {
        return available && e != null && trainClass.isInstance(e);
    }

    public static boolean isFloor(Entity e) {
        return floorClass != null && e != null && floorClass.isInstance(e);
    }

    // ---------------------------------------------------------------- 編成・車両の情報

    /** 床（座席・立ち位置）の親の車両。取れなければ null。 */
    public static Entity getFloorVehicle(Entity floor) {
        Object v = call(floor, "getVehicle");
        return v instanceof Entity ? (Entity) v : null;
    }

    /** 編成の車両を、編成の並び順で返す。編成が取れなければその車両だけ。 */
    public static List<Entity> getFormationCars(Entity train) {
        try {
            Object formation = call(train, "getFormation");
            if (formation == null) {
                return Collections.singletonList(train);
            }
            Object sizeObj = call(formation, "size");
            if (!(sizeObj instanceof Integer)) {
                return Collections.singletonList(train);
            }
            int size = (Integer) sizeObj;
            List<Entity> cars = new ArrayList<Entity>(size);
            Method get = findMethod(formation.getClass(), "get", int.class);
            for (int i = 0; i < size; i++) {
                Object entry = get != null ? get.invoke(formation, i) : null;
                Object car = entry != null ? readField(entry, "train") : null;
                if (car instanceof Entity && !((Entity) car).isDead) {
                    cars.add((Entity) car);
                }
            }
            if (!cars.contains(train)) {
                return Collections.singletonList(train);
            }
            return cars;
        } catch (Throwable t) {
            return Collections.singletonList(train);
        }
    }

    /** 車両の半分の長さ（ブロック）。モデルの trainDistance（中心から連結面までの距離）を使う。 */
    public static float getHalfLength(Entity train) {
        Float cached = HALF_LENGTH_CACHE.get(train);
        if (cached != null) {
            return cached;
        }
        float value = (float) ServerConfig.defaultHalfLength;
        try {
            Object modelSet = call(train, "getModelSet");
            Object cfg = modelSet != null ? call(modelSet, "getConfig") : null;
            Object d = cfg != null ? readField(cfg, "trainDistance") : null;
            if (d instanceof Number && ((Number) d).floatValue() > 0.5F) {
                value = ((Number) d).floatValue();
            }
        } catch (Throwable ignored) {
            // 取れなければ設定の値
        }
        HALF_LENGTH_CACHE.put(train, value);
        return value;
    }

    /**
     * 車両の前後方向（水平面の単位ベクトル {x, z}）。
     * 台車2つの位置から求め、取れなければ車両の向き（rotationYaw）から求める。向きの正負は問わない。
     */
    public static double[] getAxis(Entity train) {
        try {
            Method getBogie = findMethod(train.getClass(), "getBogie", int.class);
            if (getBogie != null) {
                Object b0 = getBogie.invoke(train, 0);
                Object b1 = getBogie.invoke(train, 1);
                if (b0 instanceof Entity && b1 instanceof Entity) {
                    double dx = ((Entity) b1).posX - ((Entity) b0).posX;
                    double dz = ((Entity) b1).posZ - ((Entity) b0).posZ;
                    double len = Math.sqrt(dx * dx + dz * dz);
                    if (len > 0.5D) {
                        return new double[] {dx / len, dz / len};
                    }
                }
            }
        } catch (Throwable ignored) {
            // 向きから求める
        }
        double yaw = Math.toRadians(train.rotationYaw);
        return new double[] {Math.sin(yaw), Math.cos(yaw)};
    }

    // ---------------------------------------------------------------- 位置の判定

    /** その点が車両の中（箱の中）にあるか。margin だけ広げて判定する。 */
    public static boolean isInsideCar(Entity car, float halfLength, double x, double y, double z, double margin) {
        return distanceOutsideCar(car, halfLength, x, y, z) <= margin;
    }

    /** 車両の箱の外側までの距離（中なら0）。 */
    public static double distanceOutsideCar(Entity car, float halfLength, double x, double y, double z) {
        double[] axis = getAxis(car);
        double dx = x - car.posX;
        double dz = z - car.posZ;
        double along = dx * axis[0] + dz * axis[1];
        double side = dx * axis[1] - dz * axis[0];
        double oa = Math.max(0.0D, Math.abs(along) - halfLength);
        double os = Math.max(0.0D, Math.abs(side) - HALF_WIDTH);
        double oy = 0.0D;
        if (y < car.posY - BELOW) {
            oy = car.posY - BELOW - y;
        } else if (y > car.posY + ABOVE) {
            oy = y - (car.posY + ABOVE);
        }
        return Math.sqrt(oa * oa + os * os + oy * oy);
    }

    /**
     * その点が、編成の先頭・最後尾車両の「乗務員室」（外側の端から zone ブロック以内）にあるか。
     * 1両だけの編成なら、両端とも乗務員室とみなす。
     */
    public static boolean isInCrewZone(Entity car, List<Entity> cars, double x, double z, double zone) {
        int idx = cars.indexOf(car);
        if (idx < 0) {
            return false;
        }
        float half = getHalfLength(car);
        double[] axis = getAxis(car);
        double along = (x - car.posX) * axis[0] + (z - car.posZ) * axis[1];
        if (cars.size() == 1) {
            return half - Math.abs(along) <= zone;
        }
        Entity neighbor;
        if (idx == 0) {
            neighbor = cars.get(1);
        } else if (idx == cars.size() - 1) {
            neighbor = cars.get(cars.size() - 2);
        } else {
            return false; // 中間の車両
        }
        double toNeighbor = (neighbor.posX - car.posX) * axis[0] + (neighbor.posZ - car.posZ) * axis[1];
        double outerEnd = toNeighbor > 0.0D ? -half : half;
        return Math.abs(along - outerEnd) <= zone;
    }

    /**
     * 車掌として放送できる位置なら、その車両を返す（できなければ null）。
     *  1. 車両に直接乗っている（運転台に着席）
     *  2. 床（座席・立ち位置）に乗っていて、そこが先頭・最後尾車両の乗務員室
     *  3. 何にも乗らずに車内に立っていて、そこが先頭・最後尾車両の乗務員室
     */
    public static Entity findConductorCar(EntityPlayer player, double zone) {
        if (!available) {
            return null;
        }
        Entity riding = player.ridingEntity;
        if (riding != null && isTrain(riding)) {
            return riding;
        }
        if (riding != null && isFloor(riding)) {
            Entity car = getFloorVehicle(riding);
            if (isTrain(car) && isInCrewZone(car, getFormationCars(car), riding.posX, riding.posZ, zone)) {
                return car;
            }
            return null;
        }
        if (riding != null) {
            return null;
        }
        AxisAlignedBB area = player.boundingBox.expand(24.0D, 8.0D, 24.0D);
        for (Object o : player.worldObj.getEntitiesWithinAABB(trainClass, area)) {
            Entity car = (Entity) o;
            if (car.isDead) {
                continue;
            }
            float half = getHalfLength(car);
            if (isInsideCar(car, half, player.posX, player.posY, player.posZ, 0.0D)
                    && isInCrewZone(car, getFormationCars(car), player.posX, player.posZ, zone)) {
                return car;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- 車両の放送・扉

    /** RTMの車両の状態の番号：扉（bit0 右・bit1 左）、放送の選択 */
    public static final int STATE_DOOR = 4;
    public static final int STATE_ANNOUNCEMENT = 9;

    /** 車両の設定の放送一覧（{表示名, "ドメイン:音"} の並び）。無ければ null。 */
    public static String[][] getAnnouncements(Entity train) {
        Object modelSet = call(train, "getModelSet");
        Object cfg = modelSet != null ? call(modelSet, "getConfig") : null;
        Object v = cfg != null ? readField(cfg, "sound_Announcement") : null;
        return v instanceof String[][] ? (String[][]) v : null;
    }

    /** 車両のモデルの名前（設定ファイルの trainName）。取れなければ null。 */
    public static String getModelName(Entity train) {
        Object modelSet = call(train, "getModelSet");
        Object cfg = modelSet != null ? call(modelSet, "getConfig") : null;
        Object v = cfg != null ? call(cfg, "getName") : null;
        return v instanceof String ? (String) v : null;
    }

    public static int getStateData(Entity train, int id) {
        try {
            Method m = findMethod(train.getClass(), "getTrainStateData", int.class);
            Object v = m != null ? m.invoke(train, id) : null;
            return v instanceof Number ? ((Number) v).intValue() : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 編成全体に状態を設定する（サーバー側）。 */
    public static boolean setStateData(Entity train, int id, int data) {
        try {
            Method m = findMethod(train.getClass(), "setTrainStateData", int.class, byte.class);
            if (m == null) {
                return false;
            }
            m.invoke(train, id, (byte) data);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static float getSpeed(Entity train) {
        Object v = call(train, "getSpeed");
        return v instanceof Number ? ((Number) v).floatValue() : 0F;
    }

    public static int getTrainDirection(Entity train) {
        Object v = call(train, "getTrainDirection");
        return v instanceof Number ? ((Number) v).intValue() : 0;
    }

    /** RTMの放送と同じように、編成の全車両から音を鳴らす（サーバー側）。 */
    public static void playOnFormation(Entity train, String sound, float range) {
        String[] sa = sound.split(":");
        if (sa.length != 2) {
            return;
        }
        try {
            Class<?> core = Class.forName("jp.ngt.rtm.RTMCore");
            Field pf = core.getField("proxy");
            Object proxy = pf.get(null);
            Method play = findMethod(proxy.getClass(), "playSound", Entity.class,
                    net.minecraft.util.ResourceLocation.class, float.class, float.class, float.class);
            if (play == null) {
                return;
            }
            net.minecraft.util.ResourceLocation rl = new net.minecraft.util.ResourceLocation(sa[0], sa[1]);
            for (Entity car : getFormationCars(train)) {
                play.invoke(proxy, car, rl, 1.0F, 1.0F, range);
            }
        } catch (Throwable ignored) {
            // RTM の仕組みが違えば鳴らさない
        }
    }

    /**
     * その点が車両の右側（車両のモデルの右）にあれば 1、左なら -1、中央（minSide 未満）なら 0。
     * 右は、車両のモデルの前（rotationYaw の向き）を向いたときの右。
     */
    public static int sideOfCar(Entity train, double x, double z, double minSide) {
        double yaw = Math.toRadians(train.rotationYaw);
        double rightX = -Math.cos(yaw), rightZ = Math.sin(yaw);
        double side = (x - train.posX) * rightX + (z - train.posZ) * rightZ;
        if (Math.abs(side) < minSide) {
            return 0;
        }
        return side > 0.0D ? 1 : -1;
    }

    /**
     * プレイヤーが、編成の両端の乗務員室か運転台にいるか（MC通話・ベルの聞こえる範囲）。
     */
    public static boolean isInCab(EntityPlayer player, List<Entity> cars, double zone) {
        Entity riding = player.ridingEntity;
        if (riding != null) {
            if (cars.contains(riding)) {
                return true;
            }
            if (isFloor(riding)) {
                Entity car = getFloorVehicle(riding);
                return car != null && cars.contains(car) && isInCrewZone(car, cars, riding.posX, riding.posZ, zone);
            }
        }
        for (int i = 0; i < cars.size(); i++) {
            if (i != 0 && i != cars.size() - 1) {
                continue;
            }
            Entity car = cars.get(i);
            if (isInsideCar(car, getHalfLength(car), player.posX, player.posY + 1.0D, player.posZ, 0.0D)
                    && isInCrewZone(car, cars, player.posX, player.posZ, zone)) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- リフレクションの小道具

    private static Object call(Object target, String name) {
        try {
            Method m = findMethod(target.getClass(), name);
            return m != null ? m.invoke(target) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        String key = cls.getName() + "#" + name + "#" + params.length;
        Method cached = METHOD_CACHE.get(key);
        if (cached != null) {
            return cached == NONE ? null : cached;
        }
        Method found = searchMethod(cls, name, params);
        METHOD_CACHE.put(key, found != null ? found : NONE);
        return found;
    }

    private static Method searchMethod(Class<?> cls, String name, Class<?>... params) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                // 親クラスを探す
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static Object readField(Object target, String name) {
        for (Class<?> c = target.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException ignored) {
                // 親クラスを探す
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }
}
