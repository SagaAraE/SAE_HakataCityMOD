package hakatacity.broadcast.station;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.storage.MapStorage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * 放送スピーカーの登録簿（サーバー側、ワールドデータに保存）。
 * 読み込まれていない場所のスピーカーもチャンネル一覧に出し、放送先を探せるようにする。
 * スピーカーの設置・設定変更・破壊のたびに更新する。全ディメンション分を1つにまとめて持つ。
 */
public class StationRegistry extends WorldSavedData {

    public static final String NAME = "sae_hakatacity_speakers";

    /** チャンネル名の並び順（大文字小文字を区別しない名前順） */
    public static final Comparator<String> NAME_ORDER = new Comparator<String>() {
        @Override
        public int compare(String a, String b) {
            int c = String.CASE_INSENSITIVE_ORDER.compare(a, b);
            return c != 0 ? c : a.compareTo(b);
        }
    };

    /** スピーカー1台分の情報 */
    public static final class Entry {
        public final int dim, x, y, z;
        public final String channel;
        /** X・Z の幅と、高さ（上・下、足元の高さで判定） */
        public final int widthX, up, down, widthZ;
        public final byte echo;

        public Entry(int dim, int x, int y, int z, String channel, int widthX, int up, int down, int widthZ,
                     byte echo) {
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.channel = channel;
            this.widthX = widthX;
            this.up = up;
            this.down = down;
            this.widthZ = widthZ;
            this.echo = echo;
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<String, Entry>();

    public StationRegistry(String name) {
        super(name);
    }

    public static StationRegistry get(World world) {
        MapStorage storage = world.mapStorage;
        StationRegistry reg = (StationRegistry) storage.loadData(StationRegistry.class, NAME);
        if (reg == null) {
            reg = new StationRegistry(NAME);
            storage.setData(NAME, reg);
        }
        return reg;
    }

    private static String key(int dim, int x, int y, int z) {
        return dim + ":" + x + ":" + y + ":" + z;
    }

    /** 登録する（チャンネル名が空なら登録を消す）。中身が同じなら何もしない。 */
    public void put(Entry e) {
        String k = key(e.dim, e.x, e.y, e.z);
        if (e.channel == null || e.channel.isEmpty()) {
            remove(e.dim, e.x, e.y, e.z);
            return;
        }
        Entry old = entries.get(k);
        if (old != null && old.channel.equals(e.channel) && old.widthX == e.widthX
                && old.up == e.up && old.down == e.down && old.widthZ == e.widthZ && old.echo == e.echo) {
            return;
        }
        entries.put(k, e);
        markDirty();
    }

    public void remove(int dim, int x, int y, int z) {
        if (entries.remove(key(dim, x, y, z)) != null) {
            markDirty();
        }
    }

    /** 登録されているチャンネル名（重複なし、名前順）。 */
    public List<String> channelNames() {
        TreeSet<String> set = new TreeSet<String>(NAME_ORDER);
        for (Entry e : entries.values()) {
            set.add(e.channel);
        }
        return new ArrayList<String>(set);
    }

    public boolean hasChannel(String channel) {
        for (Entry e : entries.values()) {
            if (e.channel.equals(channel)) {
                return true;
            }
        }
        return false;
    }

    /** そのチャンネルのスピーカー（全ディメンション）。 */
    public List<Entry> byChannel(String channel) {
        List<Entry> list = new ArrayList<Entry>();
        for (Entry e : entries.values()) {
            if (e.channel.equals(channel)) {
                list.add(e);
            }
        }
        return list;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        entries.clear();
        NBTTagList list = nbt.getTagList("Speakers", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            int up, down;
            if (t.hasKey("Up")) {
                up = t.getInteger("Up");
                down = t.getInteger("Down");
            } else {
                int[] ud = TileEntityStationSpeaker.fromOldWidthY(t.getInteger("WY"));
                up = ud[0];
                down = ud[1];
            }
            Entry e = new Entry(t.getInteger("Dim"), t.getInteger("X"), t.getInteger("Y"), t.getInteger("Z"),
                    t.getString("Channel"), t.getInteger("WX"), up, down, t.getInteger("WZ"),
                    t.hasKey("Echo") ? EchoMode.clean(t.getByte("Echo")) : EchoMode.DEFAULT);
            if (!e.channel.isEmpty()) {
                entries.put(key(e.dim, e.x, e.y, e.z), e);
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (Entry e : entries.values()) {
            NBTTagCompound t = new NBTTagCompound();
            t.setInteger("Dim", e.dim);
            t.setInteger("X", e.x);
            t.setInteger("Y", e.y);
            t.setInteger("Z", e.z);
            t.setString("Channel", e.channel);
            t.setInteger("WX", e.widthX);
            t.setInteger("Up", e.up);
            t.setInteger("Down", e.down);
            t.setInteger("WZ", e.widthZ);
            t.setByte("Echo", e.echo);
            list.appendTag(t);
        }
        nbt.setTag("Speakers", list);
    }
}
