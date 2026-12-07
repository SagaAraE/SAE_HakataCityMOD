package hakatacity.broadcast.station;

import hakatacity.core.ServerConfig;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

/**
 * 放送スピーカーのデータ：チャンネル名、範囲、エコーの種類。
 * 範囲は X・Z がこのブロックを中心とした幅、高さは「上○・下○ブロック」で、聞く人の足元の高さで判定する
 * （足元が このブロックの下○ブロック 〜 このブロックの上○ブロック にあれば聞こえる）。
 */
public class TileEntityStationSpeaker extends TileEntity {

    public static final int MAX_CHANNEL_LENGTH = 32;
    public static final int DEFAULT_WIDTH_XZ = 16;
    /** 高さの初期値（以前の幅Y 6 と同じ聞こえ方） */
    public static final int DEFAULT_UP = 1;
    public static final int DEFAULT_DOWN = 4;

    private String channel = "";
    private int widthX = DEFAULT_WIDTH_XZ;
    private int up = DEFAULT_UP;
    private int down = DEFAULT_DOWN;
    private int widthZ = DEFAULT_WIDTH_XZ;
    private byte echo = EchoMode.DEFAULT;

    /** 読み込み後、最初のtickで登録簿と突き合わせる */
    private boolean synced;

    public String getChannel() {
        return channel;
    }

    public int getWidthX() {
        return widthX;
    }

    public int getUp() {
        return up;
    }

    public int getDown() {
        return down;
    }

    /** 上・下の最大値（範囲の最大値の半分） */
    public static int maxUpDown() {
        return Math.max(0, ServerConfig.stationMaxWidth / 2);
    }

    /**
     * 以前の版の「幅Y（目の高さで判定・このブロックを中心）」を、聞こえる範囲がほぼ同じになる上・下に直す。
     * @return {上, 下}
     */
    public static int[] fromOldWidthY(int wy) {
        double half = Math.max(1, wy) / 2.0D;
        return new int[] {(int) Math.max(0L, Math.round(half - 2.12D)), (int) Math.max(0L, Math.round(half + 1.12D))};
    }

    public int getWidthZ() {
        return widthZ;
    }

    public byte getEcho() {
        return echo;
    }

    /** 設定を変える（サーバー側）。値は範囲内に収めてから保存し、周りのクライアントと登録簿にも反映する。 */
    public void applySettings(String newChannel, int wx, int newUp, int newDown, int wz, int echoMode) {
        channel = cleanChannel(newChannel);
        echo = EchoMode.clean(echoMode);
        int max = ServerConfig.stationMaxWidth;
        widthX = clamp(wx, 1, max);
        up = clamp(newUp, 0, maxUpDown());
        down = clamp(newDown, 0, maxUpDown());
        widthZ = clamp(wz, 1, max);
        markDirty();
        if (worldObj != null) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
        syncRegistry();
    }

    public static String cleanChannel(String s) {
        if (s == null) {
            return "";
        }
        s = s.replace('§', ' ').trim();
        return s.length() > MAX_CHANNEL_LENGTH ? s.substring(0, MAX_CHANNEL_LENGTH) : s;
    }

    private static int clamp(int v, int min, int max) {
        return v < min ? min : (v > max ? max : v);
    }

    /** 登録簿へ反映する（サーバー側）。 */
    public void syncRegistry() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        StationRegistry.get(worldObj).put(new StationRegistry.Entry(worldObj.provider.dimensionId,
                xCoord, yCoord, zCoord, channel, widthX, up, down, widthZ, echo));
    }

    /** 壊されたとき（サーバー側）。 */
    public void unregister() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        StationRegistry.get(worldObj).remove(worldObj.provider.dimensionId, xCoord, yCoord, zCoord);
    }

    @Override
    public void updateEntity() {
        if (!synced && worldObj != null && !worldObj.isRemote) {
            synced = true;
            syncRegistry();
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        readSettings(nbt);
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        writeSettings(nbt);
    }

    /** 設定入りのスピーカー（Ctrl＋ホイールクリックで取ったもの）に入れる、設定のタグ名 */
    public static final String ITEM_TAG = "SpeakerSettings";

    /** 今の設定を、アイテムに入れる形で返す。 */
    public NBTTagCompound settingsTag() {
        NBTTagCompound nbt = new NBTTagCompound();
        writeSettings(nbt);
        return nbt;
    }

    private void readSettings(NBTTagCompound nbt) {
        channel = cleanChannel(nbt.getString("Channel"));
        widthX = nbt.hasKey("WX") ? Math.max(1, nbt.getInteger("WX")) : DEFAULT_WIDTH_XZ;
        if (nbt.hasKey("Up")) {
            up = Math.max(0, nbt.getInteger("Up"));
            down = Math.max(0, nbt.getInteger("Down"));
        } else if (nbt.hasKey("WY")) {
            int[] ud = fromOldWidthY(nbt.getInteger("WY"));
            up = ud[0];
            down = ud[1];
        } else {
            up = DEFAULT_UP;
            down = DEFAULT_DOWN;
        }
        widthZ = nbt.hasKey("WZ") ? Math.max(1, nbt.getInteger("WZ")) : DEFAULT_WIDTH_XZ;
        echo = nbt.hasKey("Echo") ? EchoMode.clean(nbt.getByte("Echo")) : EchoMode.DEFAULT;
    }

    private void writeSettings(NBTTagCompound nbt) {
        nbt.setString("Channel", channel);
        nbt.setInteger("WX", widthX);
        nbt.setInteger("Up", up);
        nbt.setInteger("Down", down);
        nbt.setInteger("WZ", widthZ);
        nbt.setByte("Echo", echo);
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound nbt = new NBTTagCompound();
        writeSettings(nbt);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, nbt);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        readSettings(pkt.func_148857_g());
    }
}
