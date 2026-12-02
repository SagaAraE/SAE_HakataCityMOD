package hakatacity.broadcast.station;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 放送するチャンネルの選び方（駅マイク・遠隔放送ブロック共通）。
 *  単独モード：1つのチャンネル / 複数モード：チェックを付けたチャンネル全部
 * モードを切り替えても、それぞれの選択は覚えておく。
 */
public final class ChannelSelection {

    public static final int MAX_MULTI = 64;

    public boolean multi;
    public String single = "";
    public final List<String> list = new ArrayList<String>();

    /** 今のモードで放送するチャンネル。 */
    public List<String> active() {
        if (multi) {
            return new ArrayList<String>(list);
        }
        return single.isEmpty() ? new ArrayList<String>() : new ArrayList<String>(Collections.singletonList(single));
    }

    public boolean isEmpty() {
        return active().isEmpty();
    }

    /** 表示用（例：「博多駅1番線」「博多駅1番線 ほか2」）。空なら空文字。 */
    public String summary(String othersFormat) {
        List<String> a = active();
        if (a.isEmpty()) {
            return "";
        }
        if (a.size() == 1) {
            return a.get(0);
        }
        return String.format(othersFormat, a.get(0), a.size() - 1);
    }

    public void writeTo(NBTTagCompound nbt) {
        nbt.setBoolean("Multi", multi);
        nbt.setString("Channel", single);
        NBTTagList l = new NBTTagList();
        for (String s : list) {
            l.appendTag(new NBTTagString(s));
        }
        nbt.setTag("Channels", l);
    }

    public static ChannelSelection readFrom(NBTTagCompound nbt) {
        ChannelSelection c = new ChannelSelection();
        if (nbt == null) {
            return c;
        }
        c.multi = nbt.getBoolean("Multi");
        c.single = TileEntityStationSpeaker.cleanChannel(nbt.getString("Channel"));
        NBTTagList l = nbt.getTagList("Channels", 8);
        for (int i = 0; i < l.tagCount() && c.list.size() < MAX_MULTI; i++) {
            String s = TileEntityStationSpeaker.cleanChannel(l.getStringTagAt(i));
            if (!s.isEmpty() && !c.list.contains(s)) {
                c.list.add(s);
            }
        }
        return c;
    }
}
