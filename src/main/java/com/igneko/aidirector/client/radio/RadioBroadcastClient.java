package com.igneko.aidirector.client.radio;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.igneko.aidirector.core.TheAIDirector;
import com.igneko.aidirector.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Transmisión de campo de la radio del refugio, en el cliente: chasquido de radio, la voz (fuerte y
 * sin atenuación, la oye igual todo el que está dentro) y los subtítulos en el idioma del audio.
 *
 * <p>Los subtítulos se leen de {@code assets/aidirector/radio/broadcasts.json}; cada frase entra y
 * sale con un fundido, y el texto se va "encendiendo" a medida que se pronuncia. El recuadro va en
 * la franja inferior central, por encima de la barra rápida, la salud y los mensajes de acción, y
 * se dibuja por debajo de todo el HUD para no tapar nada.
 */
@Mod.EventBusSubscriber(modid = TheAIDirector.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class RadioBroadcastClient {

    private static final ResourceLocation CUES = new ResourceLocation(TheAIDirector.MOD_ID, "radio/broadcasts.json");
    /** Ticks de chasquido antes de que empiece la voz. */
    private static final int VOICE_DELAY = 8;
    private static final float FADE = 0.3f;
    private static final float LINGER = 0.9f;
    /** Separación entre el borde inferior de la pantalla y el recuadro (barra rápida + salud + mensajes). */
    private static final int BOTTOM_MARGIN = 80;
    private static final int LINE_HEIGHT = 10;

    record Cue(float start, float end, String text) {}

    record Broadcast(String id, String label, int accent, float duration, List<Cue> cues) {}

    @Nullable private static Broadcast current;
    @Nullable private static List<List<String>> wrapped;
    private static int wrappedFor = -1;
    private static long ticks;
    private static long startTick;
    private static boolean voiceStarted;

    private RadioBroadcastClient() {}

    /** Arranca la transmisión {@code clip} (llega del servidor al asegurar un refugio). */
    public static void start(String clip) {
        current = load(clip);
        wrapped = null;
        startTick = ticks;
        voiceStarted = false;
        play(ModSounds.RADIO_SQUELCH_IN.get(), 0.7f);
    }

    public static boolean isActive() {
        return current != null;
    }

    // ------------------------------------------------------------------ ciclo

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            current = null;
            return;
        }
        if (mc.isPaused()) return; // el audio también se pausa: los subtítulos esperan con él
        ticks++;
        Broadcast b = current;
        if (b == null) return;
        long elapsed = ticks - startTick;
        if (!voiceStarted && elapsed >= VOICE_DELAY) {
            voiceStarted = true;
            RegistryObject<SoundEvent> voice = ModSounds.RADIO_BROADCASTS.get(b.id());
            if (voice != null) play(voice.get(), 1f);
        }
        // Las grabaciones ya traen su pitido de cierre: no hace falta otro chasquido al final.
        float t = (elapsed - VOICE_DELAY) / 20f;
        if (t > b.duration() + LINGER) current = null;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        current = null;
    }

    private static void play(SoundEvent sound, float volume) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound.getLocation(), SoundSource.VOICE, volume, 1f,
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    // ------------------------------------------------------------------ datos

    private static Broadcast load(String clip) {
        try {
            Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(CUES);
            if (res.isPresent()) {
                try (Reader reader = res.get().openAsReader()) {
                    JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                    if (root.has(clip)) return parse(clip, root.getAsJsonObject(clip));
                }
            }
        } catch (Exception e) {
            com.mojang.logging.LogUtils.getLogger().warn("No se pudieron leer los subtítulos de radio {}: {}", clip, e.toString());
        }
        return new Broadcast(clip, "RADIO", 0xFFB000, 8f, List.of());
    }

    static Broadcast parse(String clip, JsonObject o) {
        List<Cue> cues = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("cues")) {
            JsonArray c = e.getAsJsonArray();
            cues.add(new Cue(c.get(0).getAsFloat(), c.get(1).getAsFloat(), c.get(2).getAsString()));
        }
        int accent = o.has("color") ? Integer.parseInt(o.get("color").getAsString().replace("#", ""), 16) : 0xFFB000;
        return new Broadcast(clip, o.get("label").getAsString(), accent & 0xFFFFFF, o.get("duration").getAsFloat(), cues);
    }

    // ------------------------------------------------------------------ dibujo

    @Mod.EventBusSubscriber(modid = TheAIDirector.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Overlay {
        private Overlay() {}

        @SubscribeEvent
        public static void register(RegisterGuiOverlaysEvent event) {
            // Por debajo de todo el HUD: nunca tapa la barra rápida, la salud, la mira ni el chat.
            event.registerBelowAll("radio_broadcast", RadioBroadcastClient::render);
        }
    }

    private static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Broadcast b = current;
        Minecraft mc = Minecraft.getInstance();
        if (b == null || mc.options.hideGui) return;
        float since = (ticks - startTick + (mc.isPaused() ? 0 : partialTick)) / 20f;
        float t = since - VOICE_DELAY / 20f;

        float in = ease(clamp(since / 0.4f));
        float out = clamp((b.duration() + LINGER - t) / 0.45f);
        float a = in * out;
        if (a <= 0.02f) return;

        Font font = mc.font;
        int maxText = Math.max(120, Math.min(300, width - 48));
        if (wrapped == null || wrappedFor != maxText) {
            List<List<String>> list = new ArrayList<>();
            for (Cue c : b.cues()) list.add(wrap(font, c.text(), maxText));
            wrapped = list;
            wrappedFor = maxText;
        }
        int lines = 1, textW = 0;
        for (List<String> w : wrapped) {
            lines = Math.max(lines, w.size());
            for (String s : w) textW = Math.max(textW, font.width(s));
        }
        int headerW = 22 + font.width(b.label());
        int boxW = Math.min(width - 16, Math.max(textW, headerW) + 24);
        int boxH = 7 + 9 + 5 + lines * LINE_HEIGHT + 4;
        int x0 = (width - boxW) / 2;
        int y0 = height - BOTTOM_MARGIN - boxH;
        int accent = b.accent();

        g.pose().pushPose();
        g.pose().translate(0, (1f - in) * 8f, 0);

        // Recuadro: fondo oscuro translúcido, filos del color de la emisora y barra lateral.
        g.fill(x0, y0, x0 + boxW, y0 + boxH, argb(0.72f * a, 0x0B0D10));
        g.fill(x0, y0, x0 + boxW, y0 + 1, argb(a, accent));
        g.fill(x0, y0 + boxH - 1, x0 + boxW, y0 + boxH, argb(0.45f * a, accent));
        g.fill(x0, y0 + 1, x0 + 2, y0 + boxH - 1, argb(0.9f * a, accent));

        // Cabecera: piloto rojo "en el aire", barras de señal y nombre de la emisora.
        boolean onAir = t >= 0 && t <= b.duration();
        float time = (ticks + partialTick) / 20f;
        int hx = (width - headerW) / 2, hy = y0 + 7;
        boolean blink = ((ticks / 8) & 1) == 0;
        g.fill(hx, hy + 2, hx + 4, hy + 6, argb(a * (blink || !onAir ? 1f : 0.25f), onAir ? 0xFF3030 : 0x803030));
        for (int i = 0; i < 4; i++) {
            float level = onAir ? 0.35f + 0.65f * Math.abs((float) Math.sin(time * (7.3f + i * 2.1f) + i * 1.7f)) : 0.2f;
            int h = Math.max(1, Math.round(8 * level * (0.55f + i * 0.15f)));
            int bx = hx + 7 + i * 3;
            g.fill(bx, hy + 8 - h, bx + 2, hy + 8, argb(a, accent));
        }
        g.drawString(font, b.label(), hx + 22, hy, argb(a, accent), true);
        g.fill(x0 + 8, hy + 12, x0 + boxW - 8, hy + 13, argb(0.25f * a, accent));

        // Frase actual, con fundido de entrada/salida y el texto ya pronunciado encendido.
        int idx = currentCue(b, t);
        if (idx >= 0) {
            Cue c = b.cues().get(idx);
            float visibleEnd = visibleEnd(b, idx);
            float ca = a * ease(clamp((t - c.start()) / FADE)) * clamp((visibleEnd - t) / FADE);
            if (ca > 0.02f) {
                List<String> w = wrapped.get(idx);
                int total = 0;
                for (String s : w) total += s.length();
                float p = clamp((t - c.start()) / Math.max(0.1f, c.end() - c.start()));
                int lit = Math.round(p * total);
                int ty = hy + 19 + (lines - w.size()) * LINE_HEIGHT / 2;
                for (String s : w) {
                    int lx = (width - font.width(s)) / 2;
                    int n = Math.max(0, Math.min(s.length(), lit));
                    String on = s.substring(0, n), off = s.substring(n);
                    g.drawString(font, on, lx, ty, argb(ca, 0xFFF6E0), true);
                    if (!off.isEmpty()) g.drawString(font, off, lx + font.width(on), ty, argb(ca * 0.85f, 0x9C9C9C), true);
                    lit -= s.length();
                    ty += LINE_HEIGHT;
                }
            }
        }
        g.pose().popPose();
    }

    /** Última frase que ya ha empezado y sigue visible, o -1. */
    private static int currentCue(Broadcast b, float t) {
        for (int i = b.cues().size() - 1; i >= 0; i--) {
            Cue c = b.cues().get(i);
            if (t >= c.start()) return t < visibleEnd(b, i) ? i : -1;
        }
        return -1;
    }

    private static float visibleEnd(Broadcast b, int i) {
        float end = b.cues().get(i).end() + 0.6f;
        if (i + 1 < b.cues().size()) return Math.min(end, b.cues().get(i + 1).start());
        return Math.max(end, b.duration() + LINGER);
    }

    private static List<String> wrap(Font font, String text, int max) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (word.isEmpty()) continue;
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && font.width(candidate) > max) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (!line.isEmpty()) out.add(line.toString());
        if (out.isEmpty()) out.add("");
        return out;
    }

    private static int argb(float alpha, int rgb) {
        int al = Math.round(clamp(alpha) * 255);
        return Math.max(al, 5) << 24 | (rgb & 0xFFFFFF);
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float ease(float v) {
        return 1f - (1f - v) * (1f - v) * (1f - v);
    }
}
