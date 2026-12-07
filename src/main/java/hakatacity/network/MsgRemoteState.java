package hakatacity.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import hakatacity.HakataCityMod;
import io.netty.buffer.ByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * サーバー → クライアント：遠隔放送の今の状態。
 * 流している部品の並び、始まってからの時間、音量を下げるか、聞く人の近くの放送スピーカー。
 * 音声そのものは各プレイヤーのリソースパックから鳴らす。
 */
public class MsgRemoteState implements IMessage {

    private static final int MAX_PARTS = 32;
    private static final int MAX_SPEAKERS = 256;

    public int speakerId;
    public int playId;
    public int elapsedMs;
    public boolean duck;
    public float edgeGain;
    /** {x, y, z, 幅X, 幅Y, 幅Z, エコー} */
    public int[][] speakers = new int[0][];
    public List<String> parts = new ArrayList<String>();

    public MsgRemoteState() {
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        speakerId = buf.readInt();
        playId = buf.readInt();
        elapsedMs = buf.readInt();
        duck = buf.readBoolean();
        edgeGain = buf.readFloat();
        int n = Math.min(buf.readUnsignedShort(), MAX_SPEAKERS);
        speakers = new int[n][];
        for (int i = 0; i < n; i++) {
            speakers[i] = new int[] {buf.readInt(), buf.readInt(), buf.readInt(),
                    buf.readShort(), buf.readShort(), buf.readShort(), buf.readByte(), buf.readShort()};
        }
        int p = Math.min(buf.readUnsignedByte(), MAX_PARTS);
        parts = new ArrayList<String>();
        for (int i = 0; i < p; i++) {
            parts.add(ByteBufUtils.readUTF8String(buf));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(speakerId);
        buf.writeInt(playId);
        buf.writeInt(elapsedMs);
        buf.writeBoolean(duck);
        buf.writeFloat(edgeGain);
        int n = Math.min(speakers.length, MAX_SPEAKERS);
        buf.writeShort(n);
        for (int i = 0; i < n; i++) {
            int[] s = speakers[i];
            buf.writeInt(s[0]);
            buf.writeInt(s[1]);
            buf.writeInt(s[2]);
            buf.writeShort(s[3]);
            buf.writeShort(s[4]);
            buf.writeShort(s[5]);
            buf.writeByte(s[6]);
            buf.writeShort(s.length > 7 ? s[7] : 0);
        }
        int p = Math.min(parts.size(), MAX_PARTS);
        buf.writeByte(p);
        for (int i = 0; i < p; i++) {
            ByteBufUtils.writeUTF8String(buf, parts.get(i));
        }
    }

    public static class Handler implements IMessageHandler<MsgRemoteState, IMessage> {
        @Override
        public IMessage onMessage(MsgRemoteState message, MessageContext ctx) {
            HakataCityMod.proxy.handleRemoteState(message);
            return null;
        }
    }
}
