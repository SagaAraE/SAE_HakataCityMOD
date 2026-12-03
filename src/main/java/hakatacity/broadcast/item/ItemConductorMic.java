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

    /** 以前の版の車外モードの印（読むだけ） */
    private static final String TAG_OUTSIDE = "Outside";
    private static final String TAG_MODE = "Mode";

    public static final int MODE_INSIDE = 0;
    public static final int MODE_OUTSIDE = 1;
    public static final int MODE_CALL = 2;
    private static final int MODE_COUNT = 3;

    private static final String[] MSG_KEYS = {
            "sae_hakatacity.msg.modeInside", "sae_hakatacity.msg.modeOutside", "sae_hakatacity.msg.modeCall"};
    private static final String[] TOOLTIP_KEYS = {
            "sae_hakatacity.tooltip.modeInside", "sae_hakatacity.tooltip.modeOutside",
            "sae_hakatacity.tooltip.modeCall"};

    /** モード（車内／車外／MC通話）。 */
    public static int getMode(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return MODE_INSIDE;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag.hasKey(TAG_MODE)) {
            int m = tag.getInteger(TAG_MODE);
            return m >= 0 && m < MODE_COUNT ? m : MODE_INSIDE;
        }
        return tag.getBoolean(TAG_OUTSIDE) ? MODE_OUTSIDE : MODE_INSIDE;
    }

    /** 車外モードか。 */
    public static boolean isOutside(ItemStack stack) {
        return getMode(stack) == MODE_OUTSIDE;
    }

    /** MC通話モードか。 */
    public static boolean isCall(ItemStack stack) {
        return getMode(stack) == MODE_CALL;
    }

    /** 右クリックで 車内 → 車外 → MC通話 と切り替える（サーバー側で切り替えて知らせる）。 */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote) {
            int mode = (getMode(stack) + 1) % MODE_COUNT;
            if (stack.getTagCompound() == null) {
                stack.setTagCompound(new NBTTagCompound());
            }
            stack.getTagCompound().removeTag(TAG_OUTSIDE);
            stack.getTagCompound().setInteger(TAG_MODE, mode);
            player.addChatMessage(new ChatComponentTranslation(MSG_KEYS[mode]));
        }
        return stack;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(StatCollector.translateToLocal(TOOLTIP_KEYS[getMode(stack)]));
        list.add(StatCollector.translateToLocal("sae_hakatacity.tooltip.conductorMic"));
    }
}
