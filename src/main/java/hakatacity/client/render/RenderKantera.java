package hakatacity.client.render;

import hakatacity.item.ItemKantera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.model.AdvancedModelLoader;
import net.minecraftforge.client.model.IModelCustom;
import org.lwjgl.opengl.GL11;

/**
 * カンテラの描画。本体（Base）、色に応じたテクスチャのレンズ（Lens）、色に応じたスイッチ（switch_R / W / B）。
 * 点灯中はレンズを明るく（暗い場所でも光って見えるように）描く。
 */
public class RenderKantera implements IItemRenderer {

    private static final String DOMAIN = "sae_hakatacity";
    private static final ResourceLocation MODEL = new ResourceLocation(DOMAIN, "models/kantera.obj");
    private static final ResourceLocation TEX_BASE = new ResourceLocation(DOMAIN, "textures/models/kantera_base.png");
    private static final ResourceLocation TEX_OFF = new ResourceLocation(DOMAIN, "textures/models/kantera_lens_off.png");
    private static final ResourceLocation TEX_RED = new ResourceLocation(DOMAIN, "textures/models/kantera_lens_red.png");
    private static final ResourceLocation TEX_WHITE =
            new ResourceLocation(DOMAIN, "textures/models/kantera_lens_white.png");
    private static final ResourceLocation TEX_GREEN =
            new ResourceLocation(DOMAIN, "textures/models/kantera_lens_green.png");

    /** モデルの高さ（メタセコイアの単位） */
    private static final float MODEL_HEIGHT = 19.0F;

    private IModelCustom model;

    private IModelCustom model() {
        if (model == null) {
            model = AdvancedModelLoader.loadModel(MODEL);
        }
        return model;
    }

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return type != ItemRenderType.FIRST_PERSON_MAP;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return type == ItemRenderType.ENTITY || type == ItemRenderType.INVENTORY;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        GL11.glPushMatrix();
        switch (type) {
            case INVENTORY:
                // 1ブロック分の枠に収める（中心が原点）
                GL11.glScalef(0.95F / MODEL_HEIGHT, 0.95F / MODEL_HEIGHT, 0.95F / MODEL_HEIGHT);
                GL11.glTranslatef(0.0F, -MODEL_HEIGHT / 2.0F, 0.0F);
                GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
                break;
            case ENTITY:
                GL11.glScalef(0.6F / MODEL_HEIGHT, 0.6F / MODEL_HEIGHT, 0.6F / MODEL_HEIGHT);
                GL11.glTranslatef(0.0F, -MODEL_HEIGHT / 2.0F, 0.0F);
                break;
            case EQUIPPED_FIRST_PERSON:
                // 手元（0〜1 の枠）で、持ち手を握って本体がぶら下がる形
                GL11.glTranslatef(0.6F, 0.35F, 0.6F);
                GL11.glRotatef(-60.0F, 0.0F, 1.0F, 0.0F);
                GL11.glScalef(0.7F / MODEL_HEIGHT, 0.7F / MODEL_HEIGHT, 0.7F / MODEL_HEIGHT);
                GL11.glTranslatef(0.0F, -MODEL_HEIGHT + 1.5F, 0.0F);
                break;
            case EQUIPPED:
            default:
                // 三人称：手の位置に持ち手が来るように、本体を下げる
                GL11.glTranslatef(0.6F, 0.3F, 0.5F);
                GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
                GL11.glScalef(0.6F / MODEL_HEIGHT, 0.6F / MODEL_HEIGHT, 0.6F / MODEL_HEIGHT);
                GL11.glTranslatef(0.0F, -MODEL_HEIGHT + 1.5F, 0.0F);
                break;
        }
        draw(ItemKantera.getMode(item));
        GL11.glPopMatrix();
    }

    private void draw(int mode) {
        Minecraft mc = Minecraft.getMinecraft();
        IModelCustom m = model();
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

        mc.getTextureManager().bindTexture(TEX_BASE);
        m.renderPart("Base");
        String sw = mode == ItemKantera.GREEN ? "switch_B" : mode == ItemKantera.RED ? "switch_R" : "switch_W";
        m.renderPart(sw);

        ResourceLocation lens = mode == ItemKantera.RED ? TEX_RED
                : mode == ItemKantera.GREEN ? TEX_GREEN
                : mode == ItemKantera.OFF ? TEX_OFF : TEX_WHITE;
        mc.getTextureManager().bindTexture(lens);
        if (mode != ItemKantera.OFF) {
            // 点灯中のレンズは明るさ最大で描く
            float lastX = OpenGlHelper.lastBrightnessX, lastY = OpenGlHelper.lastBrightnessY;
            boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_LIGHTING);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            m.renderPart("Lens");
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastX, lastY);
            if (lighting) {
                GL11.glEnable(GL11.GL_LIGHTING);
            }
        } else {
            m.renderPart("Lens");
        }
        if (cull) {
            GL11.glEnable(GL11.GL_CULL_FACE);
        }
    }
}
