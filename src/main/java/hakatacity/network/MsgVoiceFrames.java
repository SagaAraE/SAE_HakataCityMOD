package hakatacity.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.broadcast.server.VoiceServer;
import io.netty.buffer.ByteBuf;

import java.util.ArrayList;
import java.util.List;

/** クライアント → サーバー：圧縮した音声（20msずつ、1tick分をまとめて送る）。 */
public class MsgVoiceFrames implements IMessage {

    /** 1パケットに入れる最大の数（読み込み時の上限） */
    public static final int MAX_FRAMES = 16;
    /** 1つの大きさの上限（バイト） */
    public static final int MAX_FRAME_BYTES = 1024;

    public int firstSeq;
    public List<byte[]> frames = new ArrayList<byte[]>();

    public MsgVoiceFrames() {
    }

    public MsgVoiceFrames(int firstSeq, List<byte[]> frames) {
        this.firstSeq = firstSeq;
        this.frames = frames;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        firstSeq = buf.readInt();
        int n = buf.readUnsignedByte();
        if (n > MAX_FRAMES) {
            n = 0; // 不正なデータは捨てる
        }
        frames = readFrames(buf, n);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(firstSeq);
        writeFrames(buf, frames);
    }

    static List<byte[]> readFrames(ByteBuf buf, int n) {
        List<byte[]> list = new ArrayList<byte[]>(n);
        for (int i = 0; i < n; i++) {
            int len = buf.readUnsignedShort();
            if (len > MAX_FRAME_BYTES || len > buf.readableBytes()) {
                list.clear();
                return list;
            }
            byte[] b = new byte[len];
            buf.readBytes(b);
            list.add(b);
        }
        return list;
    }

    static void writeFrames(ByteBuf buf, List<byte[]> frames) {
        int n = Math.min(frames.size(), MAX_FRAMES);
        buf.writeByte(n);
        for (int i = 0; i < n; i++) {
            byte[] b = frames.get(i);
            buf.writeShort(b.length);
            buf.writeBytes(b);
        }
    }

    public static class Handler implements IMessageHandler<MsgVoiceFrames, IMessage> {
        @Override
        public IMessage onMessage(MsgVoiceFrames message, MessageContext ctx) {
            VoiceServer.onFrames(ctx.getServerHandler().playerEntity, message.firstSeq, message.frames);
            return null;
        }
    }
}
