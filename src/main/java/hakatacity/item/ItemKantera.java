package hakatacity.item;

import hakatacity.core.ModContent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

/**
 * カンテラ（誰でも使える）。右クリックで色を切り替え、スニーク＋右クリックで消灯。
 * 状態：消灯 → 白 → 緑 → 白 → 赤 → 白 → 緑 → …（最初は消灯）
 */
public class ItemKantera extends Item {

    public static final int OFF = 0;
    /** 白（次は緑） */
    public static final int WHITE_TO_GREEN = 1;
    public static final int GREEN = 2;
    /** 白（次は赤） */
    public static final int WHITE_TO_RED = 3;
    public static final int RED = 4;

    private static final String TAG = "Mode";

    public ItemKantera() {
        setUnlocalizedName("sae_hakatacity.kantera");
        setTextureName("sae_hakatacity:kantera");
        setMaxStackSize(1);
        setCreativeTab(ModContent.tab);
    }

    public static int getMode(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return OFF;
        }
        int m = stack.getTagCompound().getInteger(TAG);
        return m >= OFF && m <= RED ? m : OFF;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote) {
            int mode = player.isSneaking() ? OFF : next(getMode(stack));
            if (stack.getTagCompound() == null) {
                stack.setTagCompound(new NBTTagCompound());
            }
            stack.getTagCompound().setInteger(TAG, mode);
        }
        return stack;
    }

    private static int next(int mode) {
        switch (mode) {
            case WHITE_TO_GREEN:
                return GREEN;
            case GREEN:
                return WHITE_TO_RED;
            case WHITE_TO_RED:
                return RED;
            default:
                return WHITE_TO_GREEN; // 消灯・赤の次は白
        }
    }
}
