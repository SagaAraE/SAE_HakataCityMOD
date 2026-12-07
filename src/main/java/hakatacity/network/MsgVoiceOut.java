package hakatacity.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.HakataCityMod;
import hakatacity.broadcast.BroadcastType;
import io.netty.buffer.ByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * サーバー → クライアント：放送の音声と、聞こえ方を計算するための位置情報。
 *  車内放送：編成の各車両のエンティティIDと、車両の半分の長さ。漏れる距離。
 *  駅放送：近くの放送スピーカーの位置と範囲（X・Y・Zの幅）、エコーの種類。範囲の端での音量。
 */
public class MsgVoiceOut implements IMessage {

    private static final int MAX_PARTS = 256;

    public int speakerId;
    public byte type;
    public int firstSeq;
    public List<byte[]> frames = new ArrayList<byte[]>();

    // 車内放送
    public int[] carIds = new int[0];
    public float[] halfLengths = new float[0];
    public float leak;
    /** 車外放送で放送する側の向き */
    public float sideX, sideZ;

    // 駅放送
    public int[] spX = new int[0], spY = new int[0], spZ = new int[0];
    public short[] spWX = new short[0], spUp = new short[0], spDown = new short[0], spWZ = new short[0];
    public byte[] spEcho = new byte[0];
    public float edgeGain;

    public MsgVoiceOut() {
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        speakerId = buf.readInt();
        type = buf.readByte();
        firstSeq = buf.readInt();
        int n = buf.readUnsignedByte();
        frames = n <= MsgVoiceFrames.MAX_FRAMES ? MsgVoiceFrames.readFrames(buf, n) : new ArrayList<byte[]>();
        if (frames.size() != n) {
            return;
        }
        if (BroadcastType.isConductor(type)) {
            leak = buf.readFloat();
            if (type == BroadcastType.TRAIN_OUTSIDE) {
                sideX = buf.readFloat();
                sideZ = buf.readFloat();
            }
            int c = Math.min(buf.readUnsignedShort(), MAX_PARTS);
            carIds = new int[c];
            halfLengths = new float[c];
            for (int i = 0; i < c; i++) {
                carIds[i] = buf.readInt();
                halfLengths[i] = buf.readFloat();
            }
        } else if (type == BroadcastType.PROXIMITY) {
            leak = buf.readFloat();
        } else if (type == BroadcastType.STATION) {
            edgeGain = buf.readFloat();
            int c = Math.min(buf.readUnsignedShort(), MAX_PARTS);
            spX = new int[c];
            spY = new int[c];
            spZ = new int[c];
            spWX = new short[c];
            spUp = new short[c];
            spDown = new short[c];
            spWZ = new short[c];
            spEcho = new byte[c];
            for (int i = 0; i < c; i++) {
                spX[i] = buf.readInt();
                spY[i] = buf.readInt();
                spZ[i] = buf.readInt();
                spWX[i] = buf.readShort();
                spUp[i] = buf.readShort();
                spDown[i] = buf.readShort();
                spWZ[i] = buf.readShort();
                spEcho[i] = buf.readByte();
            }
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(speakerId);
        buf.writeByte(type);
        buf.writeInt(firstSeq);
        MsgVoiceFrames.writeFrames(buf, frames);
        if (BroadcastType.isConductor(type)) {
            buf.writeFloat(leak);
            if (type == BroadcastType.TRAIN_OUTSIDE) {
                buf.writeFloat(sideX);
                buf.writeFloat(sideZ);
            }
            int c = Math.min(carIds.length, MAX_PARTS);
            buf.writeShort(c);
            for (int i = 0; i < c; i++) {
                buf.writeInt(carIds[i]);
                buf.writeFloat(halfLengths[i]);
            }
        } else if (type == BroadcastType.PROXIMITY) {
            buf.writeFloat(leak);
        } else if (type == BroadcastType.STATION) {
            buf.writeFloat(edgeGain);
            int c = Math.min(spX.length, MAX_PARTS);
            buf.writeShort(c);
            for (int i = 0; i < c; i++) {
                buf.writeInt(spX[i]);
                buf.writeInt(spY[i]);
                buf.writeInt(spZ[i]);
                buf.writeShort(spWX[i]);
                buf.writeShort(spUp[i]);
                buf.writeShort(spDown[i]);
                buf.writeShort(spWZ[i]);
                buf.writeByte(i < spEcho.length ? spEcho[i] : 0);
            }
        }
    }

    public static class Handler implements IMessageHandler<MsgVoiceOut, IMessage> {
        @Override
        public IMessage onMessage(MsgVoiceOut message, MessageContext ctx) {
            HakataCityMod.proxy.handleVoiceOut(message);
            return null;
        }
    }
}
