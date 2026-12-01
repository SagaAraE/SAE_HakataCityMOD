package hakatacity.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import org.lwjgl.opengl.GL11;

/** 0〜500% などの整数を選ぶスライダー（バニラの設定画面のスライダーと同じ見た目）。 */
public class GuiPercentSlider extends GuiButton {

    private final String label;
    private final int min;
    private final int max;
    private final int step;
    private int value;
    private boolean dragging;

    public GuiPercentSlider(int id, int x, int y, int w, String label, int min, int max, int step, int value) {
        super(id, x, y, w, 20, "");
        this.label = label;
        this.min = min;
        this.max = max;
        this.step = step;
        setValue(value);
    }

    public int getValue() {
        return value;
    }

    public void setValue(int v) {
        int snapped = Math.round(v / (float) step) * step;
        value = snapped < min ? min : (snapped > max ? max : snapped);
        displayString = label + ": " + value + "%";
    }

    private float fraction() {
        return (value - min) / (float) (max - min);
    }

    private void setFromMouse(int mouseX) {
        float f = (float) (mouseX - (xPosition + 4)) / (float) (width - 8);
        f = f < 0F ? 0F : (f > 1F ? 1F : f);
        setValue(Math.round(min + (max - min) * f));
    }

    @Override
    public int getHoverState(boolean mouseOver) {
        return 0; // 背景は押せないボタンの見た目
    }

    @Override
    protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
        if (!visible) {
            return;
        }
        if (dragging) {
            setFromMouse(mouseX);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        int pos = (int) (fraction() * (float) (width - 8));
        drawTexturedModalRect(xPosition + pos, yPosition, 0, 66, 4, 20);
        drawTexturedModalRect(xPosition + pos + 4, yPosition, 196, 66, 4, 20);
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        if (super.mousePressed(mc, mouseX, mouseY)) {
            setFromMouse(mouseX);
            dragging = true;
            return true;
        }
        return false;
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY) {
        dragging = false;
    }
}
