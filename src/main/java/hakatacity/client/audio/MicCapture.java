package hakatacity.client.audio;

import hakatacity.broadcast.audio.AdpcmCodec;
import hakatacity.client.ClientConfig;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Line;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;
import java.util.ArrayList;
import java.util.List;

/**
 * マイク入力（クライアント、専用スレッド）。
 * 送信中か、設定画面でレベルメーターの表示・マイクテストをしている間だけマイクを開き、使わなくなって1秒たったら閉じる。
 * （Gliby's Voice Chat とマイクを取り合う時間を短くするため）
 * 取り込んだ音は 16kHz・モノラルにそろえ、送信音量を掛けて音割れ防止（リミッター）を通してから、
 * 20ms（320サンプル）ずつ listener に渡す。
 */
public final class MicCapture {

    /** 20msごとに呼ばれる（マイクのスレッドから）。 */
    public interface Listener {
        void onFrame(short[] pcm);
    }

    private static final int[] RATES = {16000, 48000, 44100, 32000, 22050, 8000};
    private static final long IDLE_CLOSE_MS = 1000L;

    private static volatile boolean transmit;
    private static volatile boolean meter;
    /** マイクテスト中（自分の声をそのまま自分に聞かせる） */
    private static volatile boolean test;
    private static volatile Listener testListener;
    private static volatile long lastWanted;
    private static volatile boolean restartRequested;
    private static volatile Listener listener;
    private static Thread thread;

    /** 入力レベル（0〜1、送信音量を掛けた後）。メーター表示用 */
    public static volatile float level;
    /** マイクを開けなかったときの理由（表示用）。開けたら null */
    public static volatile String error;
    /** 実際に開いたデバイスの名前（表示用） */
    public static volatile String openedDevice = "";

    private MicCapture() {
    }

    public static void setListener(Listener l) {
        listener = l;
    }

    public static void setTransmit(boolean on) {
        transmit = on;
        if (on) {
            ensureRunning();
        }
    }

    public static void setTestListener(Listener l) {
        testListener = l;
    }

    /** マイクテスト（設定画面）。オンの間、取り込んだ音を testListener に渡す。 */
    public static void setTest(boolean on) {
        test = on;
        if (on) {
            ensureRunning();
        }
    }

    public static boolean isTesting() {
        return test;
    }

    public static void setMeter(boolean on) {
        meter = on;
        if (on) {
            ensureRunning();
        }
    }

    /** デバイスを変えたので開き直す。 */
    public static void restart() {
        restartRequested = true;
        if (transmit || meter || test) {
            ensureRunning();
        }
    }

    public static boolean isTransmitting() {
        return transmit;
    }

    private static synchronized void ensureRunning() {
        lastWanted = System.currentTimeMillis();
        if (thread != null && thread.isAlive()) {
            return;
        }
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                loop();
            }
        }, "HakataCity Mic");
        thread.setDaemon(true);
        thread.start();
    }

    /** 入力に使えるデバイスの名前の一覧。 */
    public static List<String> listDevices() {
        List<String> names = new ArrayList<String>();
        try {
            Line.Info want = new Line.Info(TargetDataLine.class);
            for (Mixer.Info info : AudioSystem.getMixerInfo()) {
                Mixer mixer = AudioSystem.getMixer(info);
                if (mixer.isLineSupported(want) && !names.contains(info.getName())) {
                    names.add(info.getName());
                }
            }
        } catch (Throwable t) {
            // 一覧が取れなくても既定のデバイスは使える
        }
        return names;
    }

    // ---------------------------------------------------------------- スレッド本体

    private static void loop() {
        while (true) {
            restartRequested = false;
            TargetDataLine line = null;
            try {
                line = open();
                if (line == null) {
                    error = "sae_hakatacity.gui.micError";
                    sleep(500);
                } else {
                    error = null;
                    readLoop(line);
                }
            } catch (Throwable t) {
                error = "sae_hakatacity.gui.micError";
                sleep(500);
            } finally {
                if (line != null) {
                    try {
                        line.stop();
                        line.close();
                    } catch (Throwable ignored) {
                        // 閉じられなくても続ける
                    }
                }
                level = 0F;
            }
            synchronized (MicCapture.class) {
                if (!stillWanted()) {
                    thread = null;
                    return;
                }
            }
        }
    }

    private static boolean stillWanted() {
        if (transmit || meter || test) {
            lastWanted = System.currentTimeMillis();
            return true;
        }
        return System.currentTimeMillis() - lastWanted < IDLE_CLOSE_MS;
    }

    private static TargetDataLine open() {
        String wanted = ClientConfig.device;
        Mixer mixer = null;
        if (wanted != null && !wanted.isEmpty()) {
            for (Mixer.Info info : AudioSystem.getMixerInfo()) {
                if (info.getName().equals(wanted)) {
                    mixer = AudioSystem.getMixer(info);
                    break;
                }
            }
        }
        for (int channels = 1; channels <= 2; channels++) {
            for (int rate : RATES) {
                AudioFormat fmt = new AudioFormat(rate, 16, channels, true, false);
                DataLine.Info info = new DataLine.Info(TargetDataLine.class, fmt);
                try {
                    TargetDataLine line;
                    if (mixer != null) {
                        if (!mixer.isLineSupported(info)) {
                            continue;
                        }
                        line = (TargetDataLine) mixer.getLine(info);
                    } else {
                        if (!AudioSystem.isLineSupported(info)) {
                            continue;
                        }
                        line = (TargetDataLine) AudioSystem.getLine(info);
                    }
                    int bytesPer10ms = rate / 100 * channels * 2;
                    line.open(fmt, bytesPer10ms * 8);
                    line.start();
                    openedDevice = mixer != null ? wanted : "";
                    return line;
                } catch (Throwable ignored) {
                    // 次の形式を試す
                }
            }
        }
        return null;
    }

    private static void readLoop(TargetDataLine line) {
        AudioFormat fmt = line.getFormat();
        int rate = (int) fmt.getSampleRate();
        int channels = fmt.getChannels();
        int bytesPer10ms = rate / 100 * channels * 2;
        byte[] buf = new byte[bytesPer10ms];

        // 16kHz へのそろえ直し（線形補間。下げるときは先に高い音を削って折り返しを防ぐ）
        double step = rate / (double) AdpcmCodec.SAMPLE_RATE;
        double lpA = rate > AdpcmCodec.SAMPLE_RATE
                ? 1.0D - Math.exp(-2.0D * Math.PI * 6000.0D / rate) : 1.0D;
        double lp1 = 0.0D, lp2 = 0.0D;
        double prev = 0.0D;
        double pos = 0.0D; // 前のサンプル(prev)を0、今のサンプルを1とした位置

        short[] frame = new short[AdpcmCodec.FRAME_SAMPLES];
        int filled = 0;
        double env = 0.0D;
        final double release = 0.9995D;

        while (stillWanted() && !restartRequested) {
            int n = line.read(buf, 0, buf.length);
            if (n <= 0) {
                sleep(5);
                continue;
            }
            double gain = ClientConfig.sendVolume / 100.0D;
            for (int i = 0; i + channels * 2 <= n; i += channels * 2) {
                double s = (short) ((buf[i] & 0xFF) | (buf[i + 1] << 8));
                if (channels == 2) {
                    s = (s + (short) ((buf[i + 2] & 0xFF) | (buf[i + 3] << 8))) * 0.5D;
                }
                s /= 32768.0D;
                lp1 += lpA * (s - lp1);
                lp2 += lpA * (lp1 - lp2);
                double cur = lp2;
                // prev〜cur の間にある出力サンプルを作る
                while (pos <= 1.0D) {
                    double v = prev + (cur - prev) * pos;
                    pos += step;
                    // 送信音量 + 音割れ防止
                    double y = v * gain;
                    double a = Math.abs(y);
                    env = a > env ? a : env * release;
                    if (env > 0.95D) {
                        y *= 0.95D / env;
                    }
                    frame[filled++] = (short) Math.round(y * 32767.0D);
                    if (filled == frame.length) {
                        emit(frame);
                        frame = new short[AdpcmCodec.FRAME_SAMPLES];
                        filled = 0;
                    }
                }
                pos -= 1.0D;
                prev = cur;
            }
        }
    }

    /** 送信中に環境音を混ぜるか（車掌マイクのとき true。VoiceSender が決める） */
    public static volatile boolean envOnTransmit;

    private static void emit(short[] frame) {
        if ((transmit && envOnTransmit) || test) {
            EnvSound.mixInto(frame); // ゲーム内の音を少しだけマイクに混ぜる
        }
        int peak = 0;
        for (short v : frame) {
            int a = Math.abs((int) v);
            if (a > peak) {
                peak = a;
            }
        }
        float p = peak / 32767F;
        level = Math.max(p, level * 0.85F);
        Listener l = listener;
        if (transmit && l != null) {
            l.onFrame(frame);
        }
        Listener t = testListener;
        if (test && t != null) {
            t.onFrame(frame);
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
