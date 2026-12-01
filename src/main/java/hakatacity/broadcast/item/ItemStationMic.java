package hakatacity.broadcast.item;

import hakatacity.HakataCityMod;
import hakatacity.broadcast.station.TileEntityStationSpeaker;
import hakatacity.core.ModContent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import java.util.List;

/**
 * 駅マイク。設定したチャンネルと同じ名前の放送スピーカーへ放送する。
 * 手に持って空中を右クリックすると、チャンネル選択画面が開く。
 */
public class ItemStationMic extends Item {

    private static final String TAG_CHANNEL = "Channel";

    public ItemStationMic() {
        setUnlocalizedName("sae_hakatacity.station_mic");
        setTextureName("sae_hakatacity:station_mic");
        setMaxStackSize(1);
        setCreativeTab(ModContent.tab);
    }

    public static String getChannel(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return "";
        }
        return stack.getTagCompound().getString(TAG_CHANNEL);
    }

    public static void setChannel(ItemStack stack, String channel) {
        if (stack.getTagCompound() == null) {
            stack.setTagCompound(new NBTTagCompound());
        }
        stack.getTagCompound().setString(TAG_CHANNEL, TileEntityStationSpeaker.cleanChannel(channel));
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) {
            HakataCityMod.proxy.openChannelGui();
        }
        return stack;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        String ch = getChannel(stack);
        if (ch.isEmpty()) {
            list.add(StatCollector.translateToLocal("sae_hakatacity.tooltip.noChannel"));
        } else {
            list.add(StatCollector.translateToLocalFormatted("sae_hakatacity.tooltip.channel", ch));
        }
        list.add(StatCollector.translateToLocal("sae_hakatacity.tooltip.stationMic"));
    }
}
