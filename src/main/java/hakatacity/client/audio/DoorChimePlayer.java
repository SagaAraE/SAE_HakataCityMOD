package hakatacity.client.audio;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * sd_ 車両の扉のチャイム（クライアント側）。サーバーから「この車両で n 回」と届いたら、
 * 車両の位置から、1回ずつ続けて鳴らす（16ブロックで聞こえなくなるまで小さくなる）。
 */
public final class DoorChimePlayer {

    private static final String RES = "/assets/sae_hakatacity/sounds/sd_doorchime.ogg";
    /** チャイム1回の長さ（ミリ秒） */
    public static final long LENGTH_MS = 1524L;
    private static final float RANGE = 16.0F;

    private static final ConcurrentLinkedQueue<int[]> PENDING = new ConcurrentLinkedQueue<int[]>();
    /** {車両ID, 鳴らす時刻} */
    private static final List<long[]> SCHEDULED = new ArrayList<long[]>();
    private static byte[] chime;

    private DoorChimePlayer() {
    }

    public static void enqueue(int carId, int count) {
        PENDING.add(new int[] {carId, count});
    }

    /** 毎tick（ゲームのスレッド）で呼ぶ。 */
    public static void tick() {
        long now = System.currentTimeMillis();
        int[] e;
        while ((e = PENDING.poll()) != null) {
            for (int i = 0; i < e[1]; i++) {
                SCHEDULED.add(new long[] {e[0], now + i * LENGTH_MS});
            }
        }
        Minecraft mc = Minecraft.getMinecraft();
        Iterator<long[]> it = SCHEDULED.iterator();
        while (it.hasNext()) {
            long[] s = it.next();
            if (s[1] > now) {
                continue;
            }
            it.remove();
            if (mc.theWorld == null) {
                continue;
            }
            Entity car = mc.theWorld.getEntityByID((int) s[0]);
            if (car == null) {
                continue;
            }
            if (chime == null) {
                chime = BellPlayer.readResource(RES);
            }
            BellPlayer.playBytes(chime, (float) car.posX, (float) car.posY + 1.5F, (float) car.posZ, 2, RANGE);
        }
    }

    public static void clear() {
        PENDING.clear();
        SCHEDULED.clear();
    }
}
