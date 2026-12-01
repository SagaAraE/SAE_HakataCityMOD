package hakatacity.client.gui;

import hakatacity.broadcast.item.ItemStationMic;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgChannelListReq;
import hakatacity.network.MsgSetMicChannel;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.List;

/**
 * 駅マイクのチャンネル選択画面（駅マイクを持って空中を右クリック）。
 * チャンネルは名前順。▲▼ボタン（↑↓キー・ホイールでも可）で前後のチャンネルへ、一覧の名前をクリックでも選べる。
 * 「決定」でマイクに保存する。
 */
public class GuiChannelSelect extends GuiScreen {

    private static final int ID_UP = 0;
    private static final int ID_DOWN = 1;
    private static final int ID_OK = 2;
    private static final int ID_CANCEL = 3;

    /** 一覧に一度に出す行数（奇数。真ん中が選択中） */
    private static final int ROWS = 7;
    private static final int ROW_H = 12;

    /** サーバーから届いた一覧（届くまでは null） */
    private static volatile List<String> received;

    private List<String> channels;
    private int selected;
    private String current = "";

    public static void receive(List<String> list) {
        received = list;
    }

    @Override
    public void initGui() {
        received = null;
        channels = null;
        ItemStack held = mc.thePlayer != null ? mc.thePlayer.getHeldItem() : null;
        current = ItemStationMic.getChannel(held);
        HakataNetwork.CHANNEL.sendToServer(new MsgChannelListReq());

        int cx = width / 2;
        int top = listTop();
        buttonList.clear();
        buttonList.add(new GuiButton(ID_UP, cx + 104, top, 20, 20, "▲"));
        buttonList.add(new GuiButton(ID_DOWN, cx + 104, top + ROWS * ROW_H - 20, 20, 20, "▼"));
        buttonList.add(new GuiButton(ID_OK, cx - 102, top + ROWS * ROW_H + 12, 100, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.decide")));
        buttonList.add(new GuiButton(ID_CANCEL, cx + 2, top + ROWS * ROW_H + 12, 100, 20,
                StatCollector.translateToLocal("gui.cancel")));
    }

    private int listTop() {
        return height / 2 - ROWS * ROW_H / 2 - 10;
    }

    @Override
    public void updateScreen() {
        List<String> r = received;
        if (channels == null && r != null) {
            channels = r;
            selected = Math.max(0, channels.indexOf(current));
        }
        if (mc.thePlayer == null || !(mc.thePlayer.getHeldItem() != null
                && mc.thePlayer.getHeldItem().getItem() instanceof ItemStationMic)) {
            mc.displayGuiScreen(null); // マイクを持ち替えたら閉じる
        }
    }

    private void move(int delta) {
        if (channels == null || channels.isEmpty()) {
            return;
        }
        selected = (selected + delta + channels.size()) % channels.size();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == ID_UP) {
            move(-1);
        } else if (button.id == ID_DOWN) {
            move(1);
        } else if (button.id == ID_OK) {
            if (channels != null && !channels.isEmpty()) {
                HakataNetwork.CHANNEL.sendToServer(new MsgSetMicChannel(channels.get(selected)));
            }
            mc.displayGuiScreen(null);
        } else if (button.id == ID_CANCEL) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_UP) {
            move(-1);
        } else if (key == Keyboard.KEY_DOWN) {
            move(1);
        } else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            actionPerformed((GuiButton) buttonList.get(ID_OK));
        } else {
            super.keyTyped(c, key);
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel > 0) {
            move(-1);
        } else if (wheel < 0) {
            move(1);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        if (button != 0 || channels == null || channels.isEmpty()) {
            return;
        }
        int cx = width / 2;
        int top = listTop();
        if (mouseX < cx - 100 || mouseX > cx + 100 || mouseY < top || mouseY >= top + ROWS * ROW_H) {
            return;
        }
        int row = (mouseY - top) / ROW_H;
        int idx = selected + row - ROWS / 2;
        if (idx >= 0 && idx < channels.size()) {
            selected = idx;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int cx = width / 2;
        int top = listTop();
        drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.channelTitle"),
                cx, top - 30, 0xFFFFFF);
        String cur = current.isEmpty() ? StatCollector.translateToLocal("sae_hakatacity.gui.none") : current;
        drawCenteredString(fontRendererObj,
                StatCollector.translateToLocalFormatted("sae_hakatacity.gui.currentChannel", cur),
                cx, top - 16, 0xA0A0A0);

        drawRect(cx - 100, top, cx + 100, top + ROWS * ROW_H, 0x80000000);
        if (channels == null) {
            drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.loading"),
                    cx, top + ROWS * ROW_H / 2 - 4, 0xA0A0A0);
        } else if (channels.isEmpty()) {
            drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.noChannels"),
                    cx, top + ROWS * ROW_H / 2 - 4, 0xA0A0A0);
        } else {
            for (int row = 0; row < ROWS; row++) {
                int idx = selected + row - ROWS / 2;
                if (idx < 0 || idx >= channels.size()) {
                    continue;
                }
                int y = top + row * ROW_H;
                boolean sel = idx == selected;
                if (sel) {
                    drawRect(cx - 100, y, cx + 100, y + ROW_H, 0x80406080);
                }
                String name = fontRendererObj.trimStringToWidth(channels.get(idx), 190);
                drawCenteredString(fontRendererObj, name, cx, y + 2, sel ? 0xFFFF60 : 0xE0E0E0);
            }
            drawCenteredString(fontRendererObj, (selected + 1) + " / " + channels.size(),
                    cx, top + ROWS * ROW_H + 2, 0x808080);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
