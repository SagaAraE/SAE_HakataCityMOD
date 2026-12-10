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

    private static final ResourceLocation TEX_FLARE = new ResourceLocation(DOMAIN, "textures/models/kantera_flare.png");

    /** フレア：レンズの中心（モデルの座標）、大きさ（ブロック）、遠くでの最小の見た目の大きさ（距離に対する割合）、濃さ */
    private static final float LENS_X = 0.0F, LENS_Y = 5.75F, LENS_Z = 3.3F;
    private static final float FLARE_SIZE = 0.5F;
    private static final float FLARE_MIN_ANGLE = 0.03F;
    private static final float FLARE_ALPHA = 0.6F;
    private static final java.nio.FloatBuffer MATRIX = org.lwjgl.BufferUtils.createFloatBuffer(16);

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

    /** 手に持ったときの高さ（ブロック） */
    private static final float HELD_HEIGHT = 0.7F;
    /** 持ち手を握る位置（モデルの上端からの下がり、メタセコイアの単位） */
    private static final float GRIP = 1.0F;

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        if (type == ItemRenderType.EQUIPPED) {
            return; // 三人称は renderHeld（プレイヤーを描くとき）で、手の位置に直接描く
        }
        GL11.glPushMatrix();
        switch (type) {
            case INVENTORY:
                // 1ブロック分の枠に収める（中心が原点）
                GL11.glScalef(0.95F / MODEL_HEIGHT, 0.95F / MODEL_HEIGHT, 0.95F / MODEL_HEIGHT);
                GL11.glTranslatef(0.0F, -MODEL_HEIGHT / 2.0F, 0.0F);
                GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
                break;
            case ENTITY:
                GL11.glScalef(1.8F / MODEL_HEIGHT, 1.8F / MODEL_HEIGHT, 1.8F / MODEL_HEIGHT);
                GL11.glTranslatef(0.0F, -MODEL_HEIGHT / 2.0F, 0.0F);
                break;
            case EQUIPPED_FIRST_PERSON:
            default: {
                // 画面右下で、持ち手を上にしてぶら下げる。レンズは斜めにこちらを向く
                // （この座標は 0.4 倍に縮められているので、高さ 0.84 ブロック分 = 2.1）
                float s = 2.1F / MODEL_HEIGHT;
                GL11.glTranslatef(0.55F, 1.0F, 0.3F);
                GL11.glScalef(s, s, s);
                GL11.glTranslatef(0.0F, -MODEL_HEIGHT + GRIP, 0.0F);
                break;
            }
        }
        draw(ItemKantera.getMode(item));
        GL11.glPopMatrix();
    }

    /**
     * 三人称：プレイヤーの右腕の手の位置に、持ち手を合わせて真下にぶら下げて描く（RenderPlayerEvent.Specials.Post から）。
     * 腕を振っても、カンテラは常に真下を向く。レンズは体の前を向く。
     */
    public void renderHeld(net.minecraft.client.model.ModelRenderer arm, ItemStack item) {
        GL11.glPushMatrix();
        arm.postRender(0.0625F);
        GL11.glTranslatef(-0.0625F, 0.625F, 0.0F); // 手の位置
        // 腕の回転を打ち消して、体に対して真下を向かせる（postRender は Z→Y→X の順に回すので逆順に戻す）
        GL11.glRotatef(-arm.rotateAngleX * (180F / (float) Math.PI), 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(-arm.rotateAngleY * (180F / (float) Math.PI), 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-arm.rotateAngleZ * (180F / (float) Math.PI), 0.0F, 0.0F, 1.0F);
        // プレイヤーの模型は下向きが +Y なので上下を返す（同時にレンズを体の前に向ける）
        GL11.glRotatef(180.0F, 1.0F, 0.0F, 0.0F);
        float s = HELD_HEIGHT / MODEL_HEIGHT;
        GL11.glScalef(s, s, s);
        GL11.glTranslatef(0.0F, -MODEL_HEIGHT + GRIP, 0.0F);
        int mode = ItemKantera.getMode(item);
        draw(mode);
        if (mode != ItemKantera.OFF) {
            drawFlare(mode);
        }
        GL11.glPopMatrix();
    }

    /**
     * フレア（円形で外へ薄くなる光）：レンズの中心に、いつもこちらを向く板を光を足し合わせる描き方で描く。
     * 遠くでも画面上で一定以上の大きさを保ち、レンズがこちらを向いているほど明るい（後ろからは見えない）。
     */
    private void drawFlare(int mode) {
        MATRIX.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX);
        float[] m = new float[16];
        MATRIX.get(m);
        // 目から見た座標に直す（列優先の並び）
        float px = m[0] * LENS_X + m[4] * LENS_Y + m[8] * LENS_Z + m[12];
        float py = m[1] * LENS_X + m[5] * LENS_Y + m[9] * LENS_Z + m[13];
        float pz = m[2] * LENS_X + m[6] * LENS_Y + m[10] * LENS_Z + m[14];
        float nx = m[8], ny = m[9], nz = m[10]; // レンズの向き（モデルの +Z）
        float dist = (float) Math.sqrt(px * px + py * py + pz * pz);
        float nlen = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (dist < 1.0E-3F || nlen < 1.0E-6F) {
            return;
        }
        float facing = -(px * nx + py * ny + pz * nz) / (dist * nlen); // 1 = 正面からこちらを向く
        if (facing <= 0.0F) {
            return;
        }
        float half = Math.max(FLARE_SIZE, dist * FLARE_MIN_ANGLE) / 2.0F;
        float r, g, b;
        if (mode == ItemKantera.RED) {
            r = 1.0F; g = 0.25F; b = 0.2F;
        } else if (mode == ItemKantera.GREEN) {
            r = 0.3F; g = 1.0F; b = 0.5F;
        } else {
            r = 1.0F; g = 1.0F; b = 0.95F;
        }
        float lastX = OpenGlHelper.lastBrightnessX, lastY = OpenGlHelper.lastBrightnessY;
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDepthMask(false);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        Minecraft.getMinecraft().getTextureManager().bindTexture(TEX_FLARE);
        GL11.glColor4f(r, g, b, FLARE_ALPHA * facing);
        // 目の方へ少しだけ寄せて、レンズにめり込まないようにする
        float k = Math.max(0.0F, dist - 0.05F) / dist;
        float cx = px * k, cy = py * k, cz = pz * k;
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0.0F, 1.0F);
        GL11.glVertex3f(cx - half, cy - half, cz);
        GL11.glTexCoord2f(1.0F, 1.0F);
        GL11.glVertex3f(cx + half, cy - half, cz);
        GL11.glTexCoord2f(1.0F, 0.0F);
        GL11.glVertex3f(cx + half, cy + half, cz);
        GL11.glTexCoord2f(0.0F, 0.0F);
        GL11.glVertex3f(cx - half, cy + half, cz);
        GL11.glEnd();
        GL11.glPopAttrib();
        GL11.glDepthMask(true);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastX, lastY);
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
