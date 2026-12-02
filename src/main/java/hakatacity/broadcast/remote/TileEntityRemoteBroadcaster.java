package hakatacity.broadcast.remote;

import hakatacity.broadcast.station.TileEntityStationSpeaker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

/** 遠隔放送ブロックのデータ：流すチャンネル、流す音声、再生モード、前回のレッドストーン信号の状態。 */
public class TileEntityRemoteBroadcaster extends TileEntity {

    private String channel = "";
    private String sound = RemoteClips.CHIME;
    public boolean lastPowered;
    /** 連続再生モード（信号を受けている間、再生が終わるたびに続けて流す） */
    private boolean continuous;

    public boolean isContinuous() {
        return continuous;
    }

    public String getChannel() {
        return channel;
    }

    public String getSound() {
        return sound;
    }

    public void applySettings(String newChannel, String newSound, boolean newContinuous) {
        continuous = newContinuous;
        channel = TileEntityStationSpeaker.cleanChannel(newChannel);
        sound = newSound == null || newSound.isEmpty() ? RemoteClips.CHIME
                : (newSound.length() > 64 ? newSound.substring(0, 64) : newSound);
        markDirty();
    }

    @Override
    public boolean canUpdate() {
        return false;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        channel = TileEntityStationSpeaker.cleanChannel(nbt.getString("Channel"));
        sound = nbt.hasKey("Sound") ? nbt.getString("Sound") : RemoteClips.CHIME;
        lastPowered = nbt.getBoolean("Powered");
        continuous = nbt.getBoolean("Continuous");
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setString("Channel", channel);
        nbt.setString("Sound", sound);
        nbt.setBoolean("Powered", lastPowered);
        nbt.setBoolean("Continuous", continuous);
    }
}
