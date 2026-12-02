package hakatacity.broadcast.item;

import hakatacity.HakataCityMod;
import hakatacity.broadcast.station.ChannelSelection;
import hakatacity.core.ModContent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import java.util.List;

/**
 * 駅マイク。設定したチャンネル（単独／複数）と同じ名前の放送スピーカーへ放送する。
 * 手に持って空中を右クリックすると、チャンネル選択画面が開く。
 */
public class ItemStationMic extends Item {

    /** 放送するチャンネルの選び方（単独／複数）。 */
    public static ChannelSelection getSelection(ItemStack stack) {
        return ChannelSelection.readFrom(stack != null ? stack.getTagCompound() : null);
    }

    public static void setSelection(ItemStack stack, ChannelSelection sel) {
        if (stack.getTagCompound() == null) {
            stack.setTagCompound(new NBTTagCompound());
        }
        sel.writeTo(stack.getTagCompound());
    }

    /** 表示用のチャンネル名（例：「博多駅1番線 ほか2」）。未設定なら空文字。 */
    public static String getChannelSummary(ItemStack stack) {
        return getSelection(stack).summary(StatCollector.translateToLocal("sae_hakatacity.gui.othersFormat"));
    }

    public ItemStationMic() {
        setUnlocalizedName("sae_hakatacity.station_mic");
        setTextureName("sae_hakatacity:station_mic");
        setMaxStackSize(1);
        setCreativeTab(ModContent.tab);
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
        String ch = getChannelSummary(stack);
        if (ch.isEmpty()) {
            list.add(StatCollector.translateToLocal("sae_hakatacity.tooltip.noChannel"));
        } else {
            list.add(StatCollector.translateToLocalFormatted("sae_hakatacity.tooltip.channel", ch));
        }
        list.add(StatCollector.translateToLocal("sae_hakatacity.tooltip.stationMic"));
    }
}
