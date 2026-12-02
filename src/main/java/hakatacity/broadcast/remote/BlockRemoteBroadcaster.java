package hakatacity.broadcast.remote;

import hakatacity.broadcast.station.StationRegistry;
import hakatacity.core.BroadcastPermission;
import hakatacity.core.ModContent;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgOpenRemoteGui;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

/**
 * 遠隔放送ブロック。レッドストーン信号がオフ→オンになったとき、設定したチャンネルの駅放送スピーカーへ音声を流す。
 * 連続再生モードでは、信号を受けている間、再生が終わるたびに続けて流す（信号が切れたら今の分を最後まで流して止める）。
 * 右クリックで設定画面（OPのみ）。
 */
public class BlockRemoteBroadcaster extends BlockContainer {

    public BlockRemoteBroadcaster() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setBlockName("sae_hakatacity.remote_broadcaster");
        setBlockTextureName("sae_hakatacity:remote_broadcaster");
        setCreativeTab(ModContent.tab);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileEntityRemoteBroadcaster();
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
                                    int side, float hitX, float hitY, float hitZ) {
        if (!world.isRemote && player instanceof EntityPlayerMP) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (!BroadcastPermission.isAdmin(player)) {
                player.addChatMessage(new ChatComponentTranslation("sae_hakatacity.msg.adminOnly"));
            } else if (te instanceof TileEntityRemoteBroadcaster) {
                TileEntityRemoteBroadcaster rb = (TileEntityRemoteBroadcaster) te;
                HakataNetwork.CHANNEL.sendTo(new MsgOpenRemoteGui(x, y, z, rb.getChannel(), rb.getSound(),
                        rb.isContinuous(), RemoteClips.names(), StationRegistry.get(world).channelNames()),
                        (EntityPlayerMP) player);
            }
        }
        return true;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (!world.isRemote) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof TileEntityRemoteBroadcaster) {
                ((TileEntityRemoteBroadcaster) te).lastPowered = world.isBlockIndirectlyGettingPowered(x, y, z);
            }
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world.isRemote) {
            return;
        }
        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof TileEntityRemoteBroadcaster)) {
            return;
        }
        TileEntityRemoteBroadcaster rb = (TileEntityRemoteBroadcaster) te;
        boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z);
        if (powered && !rb.lastPowered) {
            RemoteBroadcastServer.trigger(world.provider.dimensionId, x, y, z, rb.getChannel(), rb.getSound(),
                    rb.isContinuous());
        }
        if (powered != rb.lastPowered) {
            rb.lastPowered = powered;
            rb.markDirty();
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if (!world.isRemote) {
            RemoteBroadcastServer.cancelQueue(world.provider.dimensionId, x, y, z);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }
}
