package hakatacity.client.audio;

import hakatacity.broadcast.audio.AdpcmCodec;
import hakatacity.client.ClientConfig;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;

/**
 * 放送の再生（クライアント、専用スレッド）。
 * 受信中の全員の音声を 20ms ずつ取り出し、放送らしい音に加工し（VoiceEffect）、
 * 音量と左右の寄りを付けて混ぜ、16kHz・ステレオで鳴らす。
 * 受信が無くなって2秒たったら出力を閉じる。
 * （Minecraft の音の仕組みは通さず、Java 標準の音声出力を使う）
 */
public final class VoiceMixer {

    private static final int RATE = AdpcmCodec.SAMPLE_RATE;
    private static final int N = AdpcmCodec.FRAME_SAMPLES;
    /** 何個たまってから鳴らし始めるか（20ms単位。揺れを吸収するため） */
    private static final int START_FRAMES = 3;
    private static final long IDLE_CLOSE_MS = 2000L;

    /** 駅放送のエコー・残響を、声が終わってから残す長さ（20ms単位、約1.5秒） */
    private static final int ECHO_TAIL_FRAMES = 75;
    private static final short[] SILENCE = new short[N];

    private static Thread thread;

    private VoiceMixer() {
    }

    public static synchronized void ensureRunning() {
        if (thread != null && thread.isAlive()) {
            return;
        }
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                loop();
            }
        }, "HakataCity Voice");
        thread.setDaemon(true);
        thread.start();
    }

    private static void loop() {
        SourceDataLine line = null;
        long idleSince = System.currentTimeMillis();
        float[] left = new float[N];
        float[] right = new float[N];
        byte[] out = new byte[N * 4];
        try {
            while (true) {
                if (ClientVoice.STREAMS.isEmpty()) {
                    if (System.currentTimeMillis() - idleSince > IDLE_CLOSE_MS) {
                        synchronized (VoiceMixer.class) {
                            if (ClientVoice.STREAMS.isEmpty()) {
                                thread = null;
                                return;
                            }
                        }
                    }
                    sleep(10);
                    continue;
                }
                idleSince = System.currentTimeMillis();
                if (line == null) {
                    line = openLine();
                    if (line == null) {
                        // 出力を開けない。届いた音は捨てて、少し待ってやり直す
                        for (VoiceStream s : ClientVoice.STREAMS.values()) {
                            s.queue.clear();
                        }
                        sleep(1000);
                        continue;
                    }
                }
                java.util.Arrays.fill(left, 0F);
                java.util.Arrays.fill(right, 0F);
                boolean any = false;
                for (VoiceStream s : ClientVoice.STREAMS.values()) {
                    if (mix(s, left, right)) {
                        any = true;
                    }
                }
                if (!any) {
                    sleep(5);
                    continue;
                }
                for (int i = 0; i < N; i++) {
                    int l = toPcm(left[i]);
                    int r = toPcm(right[i]);
                    out[i * 4] = (byte) l;
                    out[i * 4 + 1] = (byte) (l >> 8);
                    out[i * 4 + 2] = (byte) r;
                    out[i * 4 + 3] = (byte) (r >> 8);
                }
                line.write(out, 0, out.length); // 出力の余裕が無いときはここで待つ（再生の速さに合わせる）
            }
        } catch (Throwable t) {
            t.printStackTrace();
        } finally {
            if (line != null) {
                try {
                    line.drain();
                    line.stop();
                    line.close();
                } catch (Throwable ignored) {
                    // 閉じられなくても終わる
                }
            }
            synchronized (VoiceMixer.class) {
                if (thread == Thread.currentThread()) {
                    thread = null;
                }
            }
        }
    }

    /** 1人分を混ぜる。鳴らしたら true。 */
    private static boolean mix(VoiceStream s, float[] left, float[] right) {
        if (!s.started) {
            if (s.queue.size() >= START_FRAMES || (s.ended && !s.queue.isEmpty())) {
                s.started = true;
                s.underrun = 0;
            } else {
                return false;
            }
        }
        byte profile = s.profile;
        if (s.fx == null || s.fx.profile != profile) {
            s.fx = new VoiceEffect(profile);
        }
        s.fx.setEchoMode(s.echoMode);
        s.fx.setReceiver(s.receiver, s.recvD, s.share2, s.delay2);
        boolean echo = s.fx.hasEcho();
        // 遠隔放送装置の音声（負の番号。マイクテストを除く）にはノイズを入れない
        boolean noisy = s.speakerId >= 0 || s.speakerId == ClientVoice.TEST_ID;
        boolean voice = false;
        short[] pcm = s.queue.poll();
        if (pcm == null) {
            if (echo && s.echoTail > 0) {
                s.echoTail--;
                pcm = SILENCE; // 声が途切れても、エコーの残りだけ鳴らす
            } else {
                if (!s.ended && ++s.underrun > 10) {
                    s.started = false; // 長く途切れたら、またためてから鳴らす
                }
                return false;
            }
        } else {
            voice = true;
            s.underrun = 0;
            if (echo) {
                s.echoTail = ECHO_TAIL_FRAMES;
            }
        }
        double noise = voice && noisy ? ClientConfig.noiseVolume / 100.0D : 0.0D;
        if (profile == hakatacity.broadcast.BroadcastType.CREW_CALL) {
            noise *= 0.3D; // MC通話はノイズ控えめ
        } else if (profile == hakatacity.broadcast.BroadcastType.PROXIMITY) {
            noise = 0.0D; // 近接ボイスチャットはノイズなし
        }
        float g0 = s.gain, g1 = s.targetGain;
        float p0 = s.pan, p1 = s.targetPan;
        for (int i = 0; i < N; i++) {
            double y = s.fx.process(pcm[i] / 32768.0D, noise);
            float f = i / (float) N;
            float g = g0 + (g1 - g0) * f;
            float p = p0 + (p1 - p0) * f;
            double angle = (p + 1.0D) * Math.PI / 4.0D;
            float v = (float) (y * g);
            // 直接音だけ左右に寄せ、響きは左右それぞれにそのまま出す
            left[i] += v * (float) (Math.cos(angle) * Math.sqrt(2.0D)) + (float) (s.fx.wetL * g);
            right[i] += v * (float) (Math.sin(angle) * Math.sqrt(2.0D)) + (float) (s.fx.wetR * g);
        }
        s.gain = g1;
        s.pan = p1;
        return true;
    }

    private static int toPcm(float v) {
        // 大きすぎるときは柔らかく抑える
        if (v > 0.9F) {
            v = 0.9F + 0.1F * (float) Math.tanh((v - 0.9F) / 0.1F);
        } else if (v < -0.9F) {
            v = -0.9F - 0.1F * (float) Math.tanh((-v - 0.9F) / 0.1F);
        }
        return Math.round(v * 32767F);
    }

    private static SourceDataLine openLine() {
        try {
            AudioFormat fmt = new AudioFormat(RATE, 16, 2, true, false);
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
            SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info);
            line.open(fmt, N * 4 * 6); // 約120ms分
            line.start();
            return line;
        } catch (Throwable t) {
            return null;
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
