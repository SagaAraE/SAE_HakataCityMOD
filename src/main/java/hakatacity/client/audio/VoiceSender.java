package hakatacity.client.audio;

import hakatacity.broadcast.BroadcastType;
import hakatacity.broadcast.audio.AdpcmCodec;
import hakatacity.broadcast.item.ItemConductorMic;
import hakatacity.broadcast.item.ItemStationMic;
import hakatacity.core.ClientState;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgVoiceEnd;
import hakatacity.network.MsgVoiceFrames;
import hakatacity.network.MsgVoiceStart;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * 放送の送信（クライアント）。毎tick、送信キーと手に持ったマイクを見て、送信の開始・終了を決める。
 *  ・車掌マイクを持って送信キー → 車内放送
 *  ・駅マイクを持って送信キー → 駅放送（マイクに設定したチャンネルへ）
 * マイクのスレッドで圧縮した音声は待ち行列に積み、tickごとにまとめてサーバーへ送る。
 * 実際に放送できるか（権限・車掌の位置・チャンネル）はサーバーが判定し、だめなら MsgVoiceDenied が届く。
 */
public final class VoiceSender {

    private static final class Frame {
        final int seq;
        final byte[] data;

        Frame(int seq, byte[] data) {
            this.seq = seq;
            this.data = data;
        }
    }

    private static final ConcurrentLinkedQueue<Frame> OUT = new ConcurrentLinkedQueue<Frame>();
    private static final AdpcmCodec ENCODER = new AdpcmCodec();
    private static volatile boolean resetEncoder;
    private static volatile int seq;

    /** 送信中か（表示用） */
    public static volatile boolean transmitting;
    /** 送信中の放送の種類 */
    public static volatile byte type;
    /** 断られたので、キーを離すまで送らない */
    private static boolean deniedUntilRelease;

    private VoiceSender() {
    }

    public static void init() {
        MicCapture.setTestListener(new MicCapture.Listener() {
            @Override
            public void onFrame(short[] pcm) {
                ClientVoice.feedTest(pcm);
            }
        });
        MicCapture.setListener(new MicCapture.Listener() {
            @Override
            public void onFrame(short[] pcm) {
                if (!transmitting) {
                    return;
                }
                if (resetEncoder) {
                    resetEncoder = false;
                    ENCODER.reset();
                }
                OUT.add(new Frame(seq++, ENCODER.encode(pcm)));
            }
        });
    }

    /** 毎tick（クライアントtickの終わり）に呼ぶ。 */
    public static void tick(boolean keyDown) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.theWorld == null) {
            if (transmitting) {
                stop(false);
            }
            return;
        }
        if (!keyDown) {
            deniedUntilRelease = false;
        }
        byte want = 0;
        ItemStack held = mc.thePlayer.getHeldItem();
        if (held != null && held.getItem() instanceof ItemConductorMic) {
            int mode = ItemConductorMic.getMode(held);
            want = mode == ItemConductorMic.MODE_OUTSIDE ? BroadcastType.TRAIN_OUTSIDE
                    : mode == ItemConductorMic.MODE_CALL ? BroadcastType.CREW_CALL : BroadcastType.TRAIN;
        } else if (held != null && held.getItem() instanceof ItemStationMic) {
            want = BroadcastType.STATION;
        } else {
            want = BroadcastType.PROXIMITY; // マイクを持っていなければ近接ボイスチャット（誰でも使える）
        }
        boolean shouldSend = keyDown && want != 0 && !deniedUntilRelease && mc.currentScreen == null;
        if (shouldSend && !transmitting && want != BroadcastType.PROXIMITY && !ClientState.canBroadcast) {
            mc.thePlayer.addChatMessage(new ChatComponentTranslation("sae_hakatacity.msg.noPermission"));
            deniedUntilRelease = true;
            shouldSend = false;
        }
        if (shouldSend && (!transmitting || type != want)) {
            if (transmitting) {
                stop(true);
            }
            start(want);
        } else if (!shouldSend && transmitting) {
            stop(true);
        }
        flush();
    }

    private static void start(byte t) {
        OUT.clear();
        resetEncoder = true;
        type = t;
        HakataNetwork.CHANNEL.sendToServer(new MsgVoiceStart(t));
        transmitting = true;
        MicCapture.setTransmit(true);
    }

    private static void stop(boolean notify) {
        transmitting = false;
        MicCapture.setTransmit(false);
        if (notify) {
            flush();
            HakataNetwork.CHANNEL.sendToServer(new MsgVoiceEnd());
        }
        OUT.clear();
    }

    /** たまった音声をまとめて送る。 */
    private static void flush() {
        if (OUT.isEmpty()) {
            return;
        }
        List<byte[]> frames = new ArrayList<byte[]>();
        int first = -1;
        int expected = -1;
        Frame f;
        while ((f = OUT.peek()) != null && frames.size() < MsgVoiceFrames.MAX_FRAMES) {
            if (first >= 0 && f.seq != expected) {
                break; // 番号が飛んだら次のパケットにする
            }
            OUT.poll();
            if (first < 0) {
                first = f.seq;
            }
            expected = f.seq + 1;
            frames.add(f.data);
        }
        if (!frames.isEmpty()) {
            HakataNetwork.CHANNEL.sendToServer(new MsgVoiceFrames(first, frames));
        }
        // 古いものがたまりすぎたら捨てる（通信が詰まったとき）
        while (OUT.size() > MsgVoiceFrames.MAX_FRAMES * 2) {
            OUT.poll();
        }
    }

    /** サーバーに断られた。 */
    public static void onDenied() {
        if (transmitting) {
            stop(false);
        }
        deniedUntilRelease = true;
    }

    /** サーバーから切断したとき。 */
    public static void reset() {
        transmitting = false;
        MicCapture.setTransmit(false);
        OUT.clear();
        deniedUntilRelease = false;
    }
}
