package hakatacity.broadcast.remote;

import hakatacity.broadcast.station.TileEntityStationSpeaker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

/** 遠隔放送ブロックのデータ：流すチャンネル、流す音声、前回のレッドストーン信号の状態。 */
public class TileEntityRemoteBroadcaster extends TileEntity {

    private String channel = "";
    private String sound = RemoteClips.CHIME;
    public boolean lastPowered;

    public String getChannel() {
        return channel;
    }

    public String getSound() {
        return sound;
    }

    public void applySettings(String newChannel, String newSound) {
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
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setString("Channel", channel);
        nbt.setString("Sound", sound);
        nbt.setBoolean("Powered", lastPowered);
    }
}
