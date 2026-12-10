package hakatacity.client.render;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import hakatacity.item.ItemKantera;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderPlayerEvent;

/** 三人称で、プレイヤーが手に持ったカンテラを右手の位置に描く。 */
public class KanteraHeldRenderer {

    private final RenderKantera renderer;

    public KanteraHeldRenderer(RenderKantera renderer) {
        this.renderer = renderer;
    }

    @SubscribeEvent
    public void onSpecials(RenderPlayerEvent.Specials.Post event) {
        if (event.entityPlayer.isInvisible()) {
            return;
        }
        ItemStack held = event.entityPlayer.getHeldItem();
        if (held != null && held.getItem() instanceof ItemKantera) {
            renderer.renderHeld(event.renderer.modelBipedMain.bipedRightArm, held);
        }
    }
}
