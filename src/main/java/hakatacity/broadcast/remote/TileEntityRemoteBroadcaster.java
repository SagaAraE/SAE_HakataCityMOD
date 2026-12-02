package hakatacity.broadcast.remote;

import hakatacity.broadcast.announce.AnnounceIndex;
import hakatacity.broadcast.station.ChannelSelection;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * 遠隔放送ブロックのデータ。
 *  ・放送パターン 1〜15（レッドストーン信号の強さで選ぶ）。各パターンは名前と、並べた部品（最大16個）
 *  ・流すチャンネル（単独／複数）
 *  ・再生モード（1回／連続）
 *  ・前回の信号の強さ
 */
public class TileEntityRemoteBroadcaster extends TileEntity {

    public static final int MAX_NAME = 32;

    private final String[] names = new String[AnnounceIndex.PATTERNS];
    @SuppressWarnings("unchecked")
    private final List<String>[] patterns = new List[AnnounceIndex.PATTERNS];
    private ChannelSelection channels = new ChannelSelection();
    private boolean continuous;
    public int lastStrength;

    public TileEntityRemoteBroadcaster() {
        for (int i = 0; i < AnnounceIndex.PATTERNS; i++) {
            names[i] = "";
            patterns[i] = new ArrayList<String>();
        }
    }

    /** 信号の強さ（1〜15）のパターン。範囲外・空なら空のリスト。 */
    public List<String> pattern(int strength) {
        if (strength < 1 || strength > AnnounceIndex.PATTERNS) {
            return new ArrayList<String>();
        }
        return new ArrayList<String>(patterns[strength - 1]);
    }

    public List<String> activeChannels() {
        return channels.active();
    }

    public boolean isContinuous() {
        return continuous;
    }

    @Override
    public boolean canUpdate() {
        return false;
    }

    /** 設定（パターン・チャンネル・再生モード）を NBT にする。画面とのやり取りにも使う。 */
    public NBTTagCompound settingsTag() {
        NBTTagCompound nbt = new NBTTagCompound();
        writeSettings(nbt);
        return nbt;
    }

    private void writeSettings(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < AnnounceIndex.PATTERNS; i++) {
            NBTTagCompound p = new NBTTagCompound();
            p.setString("Name", names[i]);
            NBTTagList parts = new NBTTagList();
            for (String s : patterns[i]) {
                parts.appendTag(new NBTTagString(s));
            }
            p.setTag("Parts", parts);
            list.appendTag(p);
        }
        nbt.setTag("Patterns", list);
        channels.writeTo(nbt);
        nbt.setBoolean("Continuous", continuous);
    }

    /** 設定を読み込む（値は範囲内に収める）。 */
    public void applySettingsTag(NBTTagCompound nbt) {
        NBTTagList list = nbt.getTagList("Patterns", 10);
        for (int i = 0; i < AnnounceIndex.PATTERNS; i++) {
            names[i] = "";
            patterns[i].clear();
            if (i >= list.tagCount()) {
                continue;
            }
            NBTTagCompound p = list.getCompoundTagAt(i);
            String n = p.getString("Name");
            names[i] = n.length() > MAX_NAME ? n.substring(0, MAX_NAME) : n;
            NBTTagList parts = p.getTagList("Parts", 8);
            for (int k = 0; k < parts.tagCount() && patterns[i].size() < AnnounceIndex.MAX_PARTS; k++) {
                String s = parts.getStringTagAt(k);
                if (s != null && !s.isEmpty() && s.length() <= 64) {
                    patterns[i].add(s);
                }
            }
        }
        channels = ChannelSelection.readFrom(nbt);
        continuous = nbt.getBoolean("Continuous");
        markDirty();
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        applySettingsTag(nbt);
        lastStrength = nbt.getInteger("Strength");
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        writeSettings(nbt);
        nbt.setInteger("Strength", lastStrength);
    }
}
