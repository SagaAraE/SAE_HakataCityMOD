package hakatacity.client;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import hakatacity.broadcast.BroadcastType;
import hakatacity.broadcast.item.ItemStationMic;
import hakatacity.broadcast.station.TileEntityStationSpeaker;
import hakatacity.client.audio.ClientVoice;
import hakatacity.client.audio.VoiceSender;
import hakatacity.client.gui.GuiBroadcastSettings;
import hakatacity.client.gui.GuiSpeakerSettings;
import hakatacity.core.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/**
 * クライアントのイベント処理。
 *  ・毎tick：送信キーを見て送信の開始・終了、受信中の放送の音量計算
 *  ・設定キーで放送設定画面を開く
 *  ・送信中は画面左上に「放送中」と表示
 *  ・駅マイクを持っている間・スピーカー設定画面を開いている間は、近くの放送スピーカーの範囲を枠線で表示
 */
public class ClientEvents {

    /** 送信キー（押している間だけ送信。初期値 B。操作設定から変更できる） */
    public static final KeyBinding TALK =
            new KeyBinding("key.sae_hakatacity.talk", Keyboard.KEY_B, "key.categories.sae_hakatacity");
    /** 放送設定画面を開くキー（初期値 F7） */
    public static final KeyBinding SETTINGS =
            new KeyBinding("key.sae_hakatacity.settings", Keyboard.KEY_F7, "key.categories.sae_hakatacity");
    public static final KeyBinding DOOR_OPEN =
            new KeyBinding("key.sae_hakatacity.doorOpen", Keyboard.KEY_RBRACKET, "key.categories.sae_hakatacity");
    public static final KeyBinding DOOR_CLOSE =
            new KeyBinding("key.sae_hakatacity.doorClose", Keyboard.KEY_LBRACKET, "key.categories.sae_hakatacity");
    public static final KeyBinding BELL =
            new KeyBinding("key.sae_hakatacity.bell", Keyboard.KEY_O, "key.categories.sae_hakatacity");
    public static final KeyBinding CHIME =
            new KeyBinding("key.sae_hakatacity.chime", Keyboard.KEY_RETURN, "key.categories.sae_hakatacity");

    /** 範囲の枠線を表示する距離（ブロック） */
    private static final double RANGE_VIEW_DISTANCE = 96.0D;

    /** 次のtickで開く遠隔放送ブロックの設定画面（通信スレッドから渡される） */
    public static volatile hakatacity.network.MsgOpenRemoteGui pendingRemoteGui;

    public static void registerKeys() {
        ClientRegistry.registerKeyBinding(TALK);
        ClientRegistry.registerKeyBinding(SETTINGS);
        ClientRegistry.registerKeyBinding(DOOR_OPEN);
        ClientRegistry.registerKeyBinding(DOOR_CLOSE);
        ClientRegistry.registerKeyBinding(BELL);
        ClientRegistry.registerKeyBinding(CHIME);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        hakatacity.client.audio.BellPlayer.tick();
        hakatacity.client.audio.DoorChimePlayer.tick();
        crewKeys(mc);
        hakatacity.network.MsgOpenRemoteGui remote = pendingRemoteGui;
        if (remote != null) {
            pendingRemoteGui = null;
            mc.displayGuiScreen(new hakatacity.client.gui.GuiRemoteBroadcaster(remote));
        }
        while (SETTINGS.isPressed()) {
            if (mc.currentScreen == null && mc.thePlayer != null) {
                mc.displayGuiScreen(new GuiBroadcastSettings());
            }
        }
        // 座席での破壊を止めるかどうかを、サーバーに知らせる（接続後と、設定を変えたとき）
        if (mc.thePlayer != null && mc.getNetHandler() != null
                && (sentSeatGuard == null || sentSeatGuard != ClientConfig.seatGuard)) {
            sentSeatGuard = ClientConfig.seatGuard;
            hakatacity.network.HakataNetwork.CHANNEL.sendToServer(
                    new hakatacity.network.MsgSeatGuard(ClientConfig.seatGuard));
        }
        boolean keyDown = TALK.getIsKeyPressed();
        VoiceSender.tick(keyDown);
        hakatacity.client.audio.RemoteVoice.tick();
        ClientVoice.tick();
    }

    // ---------------------------------------------------------------- 乗務員室からの車両の操作

    /** ←→ と I は RTM の運転台の操作と同じキーなので、キー設定を使わずに直接読む（RTMと取り合わないように） */
    private static boolean prevLeft, prevRight, prevPlay;
    private static int bellCooldown;
    private static int chimeCooldown;

    private static void crewKeys(Minecraft mc) {
        boolean active = mc.thePlayer != null && mc.currentScreen == null && mc.inGameHasFocus;
        boolean left = active && Keyboard.isKeyDown(Keyboard.KEY_LEFT);
        boolean right = active && Keyboard.isKeyDown(Keyboard.KEY_RIGHT);
        boolean play = active && Keyboard.isKeyDown(Keyboard.KEY_I);
        if (active) {
            // 運転台に着席している人は RTM の操作に任せる
            boolean driver = hakatacity.broadcast.train.TrainCompat.isTrain(mc.thePlayer.ridingEntity);
            if (!driver) {
                if (left && !prevLeft) {
                    sendCrew(hakatacity.network.MsgCrewAction.ANNOUNCE_PREV);
                }
                if (right && !prevRight) {
                    sendCrew(hakatacity.network.MsgCrewAction.ANNOUNCE_NEXT);
                }
                if (play && !prevPlay) {
                    sendCrew(hakatacity.network.MsgCrewAction.ANNOUNCE_PLAY);
                }
            }
            if (DOOR_OPEN.isPressed()) {
                sendCrew(hakatacity.network.MsgCrewAction.DOOR_OPEN);
            }
            if (DOOR_CLOSE.isPressed()) {
                sendCrew(hakatacity.network.MsgCrewAction.DOOR_CLOSE);
            }
            // ベル：押しっぱなしなら 2tick に1回ずつ鳴らす
            if (bellCooldown > 0) {
                bellCooldown--;
            }
            if (BELL.getIsKeyPressed() && bellCooldown == 0) {
                sendCrew(hakatacity.network.MsgCrewAction.BELL);
                bellCooldown = 2;
            }
            // sd_ 車両の扉のチャイム：Enter（運転台に着席していればスペースも）を押している間、2tickごとに知らせる
            if (chimeCooldown > 0) {
                chimeCooldown--;
            }
            boolean chime = CHIME.getIsKeyPressed() || (driver && mc.gameSettings.keyBindJump.getIsKeyPressed());
            if (chime && chimeCooldown == 0) {
                sendCrew(hakatacity.network.MsgCrewAction.CHIME_HOLD);
                chimeCooldown = 2;
            }
        }
        prevLeft = left;
        prevRight = right;
        prevPlay = play;
    }

    private static void sendCrew(byte action) {
        hakatacity.network.HakataNetwork.CHANNEL.sendToServer(new hakatacity.network.MsgCrewAction(action));
    }

    /** サーバーに最後に知らせた「座席での破壊を止める」設定（null = まだ知らせていない） */
    private static volatile Boolean sentSeatGuard;

    /** 座席に座っている間は、左クリック（破壊・攻撃）を手元でも止める（見た目だけ壊れて戻るのを防ぐ） */
    @SubscribeEvent
    public void onMouse(net.minecraftforge.client.event.MouseEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.button == 0 && event.buttonstate && ClientConfig.seatGuard && mc.thePlayer != null
                && mc.currentScreen == null && hakatacity.core.SeatGuard.isSeated(mc.thePlayer)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        sentSeatGuard = null;
        hakatacity.client.audio.DoorChimePlayer.clear();
        VoiceSender.reset();
        hakatacity.client.audio.RemoteVoice.clear();
        ClientVoice.clear();
        ClientState.reset();
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world.isRemote) {
            ClientVoice.clear();
        }
    }

    // ---------------------------------------------------------------- 放送中の表示

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL || !VoiceSender.transmitting) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        String key = VoiceSender.type == BroadcastType.TRAIN ? "sae_hakatacity.hud.trainOnAir"
                : VoiceSender.type == BroadcastType.TRAIN_OUTSIDE ? "sae_hakatacity.hud.outsideOnAir"
                : VoiceSender.type == BroadcastType.CREW_CALL ? "sae_hakatacity.hud.callOnAir"
                : VoiceSender.type == BroadcastType.PROXIMITY ? "sae_hakatacity.hud.voiceOnAir"
                : "sae_hakatacity.hud.stationOnAir";
        String text = StatCollector.translateToLocal(key);
        if (VoiceSender.type == BroadcastType.STATION && mc.thePlayer != null) {
            String ch = ItemStationMic.getChannelSummary(mc.thePlayer.getHeldItem());
            if (!ch.isEmpty()) {
                text += " [" + ch + "]";
            }
        }
        int w = mc.fontRenderer.getStringWidth(text);
        net.minecraft.client.gui.Gui.drawRect(2, 2, 10 + w, 14, 0x80000000);
        mc.fontRenderer.drawStringWithShadow(text, 6, 4, 0xFF5050);
    }

    // ---------------------------------------------------------------- 範囲の枠線

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        if (player == null || mc.theWorld == null) {
            return;
        }
        ItemStack held = player.getHeldItem();
        boolean holdingMic = held != null && held.getItem() instanceof ItemStationMic;
        GuiSpeakerSettings editing = mc.currentScreen instanceof GuiSpeakerSettings
                ? (GuiSpeakerSettings) mc.currentScreen : null;
        if (!holdingMic && editing == null) {
            return;
        }
        java.util.List<String> micChannels = holdingMic ? ItemStationMic.getSelection(held).active()
                : new java.util.ArrayList<String>();

        float pt = event.partialTicks;
        double px = player.lastTickPosX + (player.posX - player.lastTickPosX) * pt;
        double py = player.lastTickPosY + (player.posY - player.lastTickPosY) * pt;
        double pz = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * pt;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glLineWidth(2.0F);
        double maxSq = RANGE_VIEW_DISTANCE * RANGE_VIEW_DISTANCE;
        for (Object o : mc.theWorld.loadedTileEntityList) {
            if (!(o instanceof TileEntityStationSpeaker)) {
                continue;
            }
            TileEntityStationSpeaker sp = (TileEntityStationSpeaker) o;
            if (player.getDistanceSq(sp.xCoord + 0.5D, sp.yCoord + 0.5D, sp.zCoord + 0.5D) > maxSq) {
                continue;
            }
            boolean isEditing = editing != null
                    && editing.x == sp.xCoord && editing.y == sp.yCoord && editing.z == sp.zCoord;
            boolean sameChannel = micChannels.contains(sp.getChannel());
            if (isEditing) {
                GL11.glColor4f(1.0F, 1.0F, 0.3F, 0.9F);   // 編集中：黄
            } else if (sameChannel) {
                GL11.glColor4f(0.3F, 1.0F, 0.4F, 0.8F);   // マイクと同じチャンネル：緑
            } else {
                GL11.glColor4f(0.5F, 0.7F, 1.0F, 0.35F);  // ほかのチャンネル：薄い青
            }
            // 枠は「足元がこの中にあれば聞こえる」範囲（高さは スピーカーの下 down 〜 上 up ブロック）
            double cx = sp.xCoord + 0.5D, cz = sp.zCoord + 0.5D;
            double hx = sp.getWidthX() / 2.0D, hz = sp.getWidthZ() / 2.0D;
            double bottom = sp.yCoord - sp.getDown(), topY = sp.yCoord + 1 + sp.getUp();
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(cx - hx - px, bottom - py, cz - hz - pz,
                    cx + hx - px, topY - py, cz + hz - pz);
            RenderGlobal.drawOutlinedBoundingBox(box, -1);
        }
        GL11.glPopAttrib();
    }
}
