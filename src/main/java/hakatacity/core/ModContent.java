package hakatacity.core;

import cpw.mods.fml.common.registry.GameRegistry;
import hakatacity.broadcast.item.ItemConductorMic;
import hakatacity.broadcast.item.ItemStationMic;
import hakatacity.broadcast.remote.BlockRemoteBroadcaster;
import hakatacity.broadcast.remote.TileEntityRemoteBroadcaster;
import hakatacity.broadcast.station.BlockStationSpeaker;
import hakatacity.broadcast.station.ItemBlockStationSpeaker;
import hakatacity.broadcast.station.TileEntityStationSpeaker;
import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

/** アイテム・ブロックの登録。入手はクリエイティブタブと /give のみ（レシピなし）。 */
public final class ModContent {

    public static CreativeTabs tab;
    public static Item conductorMic;
    public static Item stationMic;
    public static Item conductorKey;
    public static Block stationSpeaker;
    public static Block remoteBroadcaster;

    private ModContent() {
    }

    public static void register() {
        tab = new CreativeTabs("sae_hakatacity") {
            @Override
            public Item getTabIconItem() {
                return conductorMic;
            }
        };

        conductorMic = new ItemConductorMic();
        GameRegistry.registerItem(conductorMic, "conductor_mic");

        stationMic = new ItemStationMic();
        GameRegistry.registerItem(stationMic, "station_mic");

        conductorKey = new hakatacity.broadcast.item.ItemConductorKey();
        GameRegistry.registerItem(conductorKey, "conductor_key");

        stationSpeaker = new BlockStationSpeaker();
        GameRegistry.registerBlock(stationSpeaker, ItemBlockStationSpeaker.class, "station_speaker");
        GameRegistry.registerTileEntity(TileEntityStationSpeaker.class, "sae_hakatacity:station_speaker");

        remoteBroadcaster = new BlockRemoteBroadcaster();
        GameRegistry.registerBlock(remoteBroadcaster, "remote_broadcaster");
        GameRegistry.registerTileEntity(TileEntityRemoteBroadcaster.class, "sae_hakatacity:remote_broadcaster");
    }
}
