package hakatacity.broadcast.item;

import hakatacity.core.ModContent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import java.util.List;

/**
 * 車掌キー。手に持って乗務員室にいるとき、「]」で開扉・「[」で閉扉する（OPのみ）。
 * 操作するのは、車掌が寄っている側（車外放送と同じ判定）の扉。中央では何もしない。
 */
public class ItemConductorKey extends Item {

    public ItemConductorKey() {
        setUnlocalizedName("sae_hakatacity.conductor_key");
        setTextureName("sae_hakatacity:conductor_key");
        setMaxStackSize(1);
        setCreativeTab(ModContent.tab);
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(StatCollector.translateToLocal("sae_hakatacity.tooltip.conductorKey"));
    }
}
