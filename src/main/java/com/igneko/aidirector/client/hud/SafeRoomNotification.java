package com.igneko.aidirector.client.hud;

import com.igneko.aidirector.core.TheAIDirector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Aviso lateral de "refugio asegurado": un panel que entra desde el borde derecho con un candado
 * abierto; el candado se cierra (chasquido y destello) y aparece el texto al lado. Sustituye al
 * título grande del centro, que chocaba con los subtítulos de la radio.
 */
@Mod.EventBusSubscriber(modid = TheAIDirector.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SafeRoomNotification {

    private static final int SLIDE_IN = 8, LOCK_AT = 16, LOCK_TIME = 4, TEXT_IN = 8, HOLD_UNTIL = 115, SLIDE_OUT = 10;
    private static final int PANEL_H = 30;
    /** Tamaño de cada "píxel" del candado. */
    private static final int U = 2;

    private static boolean active;
    private static boolean checkpoint;
    private static long ticks, start;
    private static boolean clicked;

    private SafeRoomNotification() {}

    public static void show(boolean isCheckpoint) {
        active = true;
        checkpoint = isCheckpoint;
        start = ticks;
        clicked = false;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_IN, 1f, 1f));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            active = false;
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        if (!active) return;
        long t = ticks - start;
        if (!clicked && t >= LOCK_AT + LOCK_TIME) {
            clicked = true;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.IRON_TRAPDOOR_CLOSE, 1.35f, 0.9f));
        }
        if (t > HOLD_UNTIL + SLIDE_OUT) active = false;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        active = false;
    }

    @Mod.EventBusSubscriber(modid = TheAIDirector.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Overlay {
        private Overlay() {}

        @SubscribeEvent
        public static void register(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("safe_room_secured", SafeRoomNotification::render);
        }
    }

    private static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.options.hideGui) return;
        float t = ticks - start + (mc.isPaused() ? 0 : partialTick);
        Font font = mc.font;
        Component title = Component.translatable("title.aidirector.saferoom.secured");
        Component sub = Component.translatable(checkpoint ? "title.aidirector.saferoom.checkpoint" : "title.aidirector.saferoom.rest");
        int panelW = 40 + Math.max(font.width(title), font.width(sub)) + 12;

        float in = ease(clamp(t / SLIDE_IN));
        float out = ease(clamp((t - HOLD_UNTIL) / SLIDE_OUT));
        int visible = Math.round(panelW * in * (1f - out));
        if (visible <= 0) return;
        int x = width - visible;
        int y = height / 4 + 8;

        float lock = clamp((t - LOCK_AT) / LOCK_TIME);   // 0 = abierto, 1 = cerrado
        boolean locked = lock >= 1f;
        int accent = locked ? 0x4CD964 : 0xE0A030;

        // Panel: fondo oscuro, filo superior y barra del lado de la pantalla del color del estado.
        g.fill(x, y, x + panelW, y + PANEL_H, 0xD00E1014);
        g.fill(x, y, x + 2, y + PANEL_H, 0xFF000000 | accent);
        g.fill(x, y, x + panelW, y + 1, 0x80000000 | accent);
        g.fill(x, y + PANEL_H - 1, x + panelW, y + PANEL_H, 0x40000000 | accent);

        // Destello al cerrarse.
        float flash = locked ? clamp(1f - (t - LOCK_AT - LOCK_TIME) / 10f) : 0f;
        if (flash > 0) {
            int grow = Math.round((1f - flash) * 8);
            g.fill(x + 6 - grow, y + 3 - grow / 2, x + 30 + grow, y + PANEL_H - 3 + grow / 2, alpha(0.45f * flash, 0x4CD964));
        }

        drawPadlock(g, x + 10, y + 6, lock, accent, flash);

        // Texto al lado del candado, cuando ya está cerrado.
        float text = clamp((t - LOCK_AT - LOCK_TIME) / TEXT_IN);
        if (text > 0.02f) {
            int tx = x + 34 + Math.round((1f - ease(text)) * 6);
            g.drawString(font, title, tx, y + 6, alpha(text, 0x6CFF8A), true);
            g.drawString(font, sub, tx, y + 17, alpha(text * 0.9f, 0xB8B8B8), true);
        }
    }

    /** Candado de 8×11 "píxeles": el arco baja y entra en el cuerpo al cerrarse. */
    private static void drawPadlock(GuiGraphics g, int x, int y, float lock, int bodyColor, float flash) {
        int lift = Math.round((1f - ease(lock)) * 3);   // abierto: el arco sube 3 píxeles
        int steel = 0xFFC9CED6, dark = 0xFF1A1C20;
        // Arco (asa): barra superior y dos patas; abierto, la derecha queda fuera del cuerpo.
        int sy = y - lift * U;
        px(g, x, sy, 1, 0, 6, 1, steel);
        px(g, x, sy, 1, 0, 1, 5, steel);
        int rightLeg = lock >= 1f ? 5 : 3;
        px(g, x, sy, 6, 0, 1, rightLeg, steel);
        // Cuerpo con contorno y bocallave.
        px(g, x, y, 0, 5, 8, 6, 0xFF000000 | bodyColor);
        px(g, x, y, 0, 5, 8, 1, 0x40FFFFFF);
        px(g, x, y, 3, 7, 2, 2, dark);
        px(g, x, y, 3.5f, 9, 1, 1, dark);
        if (flash > 0) px(g, x, y, 0, 5, 8, 6, alpha(0.6f * flash, 0xFFFFFF));
    }

    private static void px(GuiGraphics g, int ox, int oy, float ux, int uy, int uw, int uh, int color) {
        int x0 = ox + Math.round(ux * U), y0 = oy + uy * U;
        g.fill(x0, y0, x0 + uw * U, y0 + uh * U, color);
    }

    private static int alpha(float a, int rgb) {
        return Math.max(5, Math.round(clamp(a) * 255)) << 24 | (rgb & 0xFFFFFF);
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float ease(float v) {
        return 1f - (1f - v) * (1f - v) * (1f - v);
    }
}
