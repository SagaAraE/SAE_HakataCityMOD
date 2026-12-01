package hakatacity.broadcast.station;

import hakatacity.HakataCityMod;
import hakatacity.core.ClientState;
import hakatacity.core.ModContent;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

/** 駅の放送スピーカー。右クリックで設定画面（OPのみ）。 */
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
