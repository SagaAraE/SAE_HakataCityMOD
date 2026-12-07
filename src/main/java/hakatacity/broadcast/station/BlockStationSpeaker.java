package hakatacity.broadcast.station;

import hakatacity.HakataCityMod;
import hakatacity.core.ClientState;
import hakatacity.core.ModContent;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import hakatacity.core.BroadcastPermission;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

/**
 * 駅の放送スピーカー。右クリックで設定画面（OPのみ）。
 * クリエイティブで Ctrl＋ホイールクリックすると、設定が入ったままのスピーカーを取れ、置くと同じ設定になる。
 */
public class BlockStationSpeaker extends BlockContainer {

    public BlockStationSpeaker() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setBlockName("sae_hakatacity.station_speaker");
        setBlockTextureName("sae_hakatacity:station_speaker");
        setCreativeTab(ModContent.tab);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileEntityStationSpeaker();
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
                                    int side, float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            if (ClientState.isAdmin) {
                HakataCityMod.proxy.openSpeakerGui(x, y, z);
            } else {
                player.addChatMessage(new ChatComponentTranslation("sae_hakatacity.msg.adminOnly"));
            }
        }
        return true;
    }

    /** Ctrl＋ホイールクリック（クリエイティブ）で、設定が入ったままのスピーカーを取れるようにする。 */
    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z) {
        ItemStack stack = super.getPickBlock(target, world, x, y, z);
        if (stack != null && HakataCityMod.proxy.isCtrlDown()) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof TileEntityStationSpeaker) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setTag(TileEntityStationSpeaker.ITEM_TAG, ((TileEntityStationSpeaker) te).settingsTag());
                stack.setTagCompound(tag);
            }
        }
        return stack;
    }

    /** 設定入りのスピーカーを置いたら、その設定を引き継ぐ（置いた人がOPのときだけ）。 */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world.isRemote || stack == null || !stack.hasTagCompound()
                || !stack.getTagCompound().hasKey(TileEntityStationSpeaker.ITEM_TAG)) {
            return;
        }
        if (!(placer instanceof EntityPlayer) || !BroadcastPermission.isAdmin((EntityPlayer) placer)) {
            return;
        }
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TileEntityStationSpeaker) {
            NBTTagCompound s = stack.getTagCompound().getCompoundTag(TileEntityStationSpeaker.ITEM_TAG);
            int up, down;
            if (s.hasKey("Up")) {
                up = s.getInteger("Up");
                down = s.getInteger("Down");
            } else {
                int[] ud = TileEntityStationSpeaker.fromOldWidthY(s.getInteger("WY"));
                up = ud[0];
                down = ud[1];
            }
            ((TileEntityStationSpeaker) te).applySettings(s.getString("Channel"),
                    s.getInteger("WX"), up, down, s.getInteger("WZ"),
                    s.hasKey("Echo") ? s.getByte("Echo") : EchoMode.DEFAULT);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if (!world.isRemote) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof TileEntityStationSpeaker) {
                ((TileEntityStationSpeaker) te).unregister();
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }
}
