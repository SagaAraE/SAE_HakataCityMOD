package hakatacity.broadcast.item;

import hakatacity.core.ModContent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import java.util.List;

/**
 * 車掌マイク。手に持って、乗務員室で送信キーを押している間だけ放送する。
 * 右クリックで車内モード（車内に放送）と車外モード（車掌のいる側の側面に放送）を切り替える。
 */
public class ItemConductorMic extends Item {

    public ItemConductorMic() {
        setUnlocalizedName("sae_hakatacity.conductor_mic");
        setTextureName("sae_hakatacity:conductor_mic");
        setMaxStackSize(1);
        setCreativeTab(ModContent.tab);
    }

    private static final String TAG_OUTSIDE = "Outside";

    /** 車外モードか（false = 車内モード）。 */
    public static boolean isOutside(ItemStack stack) {
        return stack != null && stack.hasTagCompound() && stack.getTagCompound().getBoolean(TAG_OUTSIDE);
    }

    /** 右クリックで車内／車外モードを切り替える（サーバー側で切り替えて知らせる）。 */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote) {
            if (stack.getTagCompound() == null) {
                stack.setTagCompound(new NBTTagCompound());
            }
            boolean outside = !isOutside(stack);
            stack.getTagCompound().setBoolean(TAG_OUTSIDE, outside);
            player.addChatMessage(new ChatComponentTranslation(
                    outside ? "sae_hakatacity.msg.modeOutside" : "sae_hakatacity.msg.modeInside"));
        }
        return stack;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(StatCollector.translateToLocal(isOutside(stack)
                ? "sae_hakatacity.tooltip.modeOutside" : "sae_hakatacity.tooltip.modeInside"));
        list.add(StatCollector.translateToLocal("sae_hakatacity.tooltip.conductorMic"));
    }
}
