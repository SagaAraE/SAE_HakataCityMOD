package hakatacity.broadcast.station;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;

import java.util.List;

/** 放送スピーカーのアイテム。設定入り（Ctrl＋ホイールクリックで取ったもの）なら、その設定を説明に出す。 */
public class ItemBlockStationSpeaker extends ItemBlock {

    public ItemBlockStationSpeaker(Block block) {
        super(block);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        if (stack.hasTagCompound() && stack.getTagCompound().hasKey(TileEntityStationSpeaker.ITEM_TAG)) {
            NBTTagCompound s = stack.getTagCompound().getCompoundTag(TileEntityStationSpeaker.ITEM_TAG);
            String ch = s.getString("Channel");
            list.add(StatCollector.translateToLocalFormatted("sae_hakatacity.tooltip.speakerChannel",
                    ch.isEmpty() ? StatCollector.translateToLocal("sae_hakatacity.gui.none") : ch));
            int up, down;
            if (s.hasKey("Up")) {
                up = s.getInteger("Up");
                down = s.getInteger("Down");
            } else {
                int[] ud = TileEntityStationSpeaker.fromOldWidthY(s.getInteger("WY"));
                up = ud[0];
                down = ud[1];
            }
            list.add(StatCollector.translateToLocalFormatted("sae_hakatacity.tooltip.speakerRange",
                    s.getInteger("WX"), up, down, s.getInteger("WZ")));
            list.add(StatCollector.translateToLocalFormatted("sae_hakatacity.tooltip.speakerEcho",
                    StatCollector.translateToLocal(EchoMode.key(
                            s.hasKey("Echo") ? s.getByte("Echo") : EchoMode.DEFAULT))));
        }
    }
}
