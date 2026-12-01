package hakatacity.broadcast.item;

import hakatacity.core.ModContent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import java.util.List;

/** 車掌マイク。手に持って、乗務員室で送信キーを押している間だけ車内放送になる。 */
public class ItemConductorMic extends Item {

    public ItemConductorMic() {
        setUnlocalizedName("sae_hakatacity.conductor_mic");
        setTextureName("sae_hakatacity:conductor_mic");
        setMaxStackSize(1);
        setCreativeTab(ModContent.tab);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(StatCollector.translateToLocal("sae_hakatacity.tooltip.conductorMic"));
    }
}
