package hakatacity.core;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * 通信スレッドで受けた要求を、サーバーのメインスレッドで実行するための待ち行列。
 * （1.7.10 ではパケットの処理が通信スレッドで呼ばれるため、ワールドを触る処理はここに積む）
 * VoiceServer の ServerTickEvent で毎tick実行する。
 */
public final class ServerTasks {

    private static final ConcurrentLinkedQueue<Runnable> QUEUE = new ConcurrentLinkedQueue<Runnable>();

    private ServerTasks() {
    }

    public static void add(Runnable task) {
        QUEUE.add(task);
    }

    public static void runAll() {
        Runnable r;
        int guard = 0;
        while ((r = QUEUE.poll()) != null && guard++ < 10000) {
            try {
                r.run();
            } catch (RuntimeException e) {
                e.printStackTrace();
            }
        }
    }

    public static void clear() {
        QUEUE.clear();
    }
}
