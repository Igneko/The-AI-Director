package com.igneko.aidirector.client.laststand;

import com.igneko.aidirector.core.laststand.LastStandScript;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import org.joml.Matrix4f;

/**
 * Lo que se dibuja encima de la imagen: el cartel "LAST STAND" con la franja de peligro diagonal, las
 * bandas negras de cine, los rótulos con el nombre de cada superviviente, los destellos y el aviso de
 * reunión alrededor de la alarma.
 */
final class LastStandOverlay {

    private static final int YELLOW = 0xFFD21F, RED = 0xE8262B, WHITE = 0xFFFFFF, INK = 0x0B0B0D, CRIMSON = 0xB3121A;
    private static final int[] CARD_COLORS = {0x4FC3F7, 0xFF8A3D, 0x7CFF6B, 0xFF4FA3, 0xFFD23F};

    private LastStandOverlay() {}

    static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        LastStandClient.Cinematic c = LastStandClient.active;
        if (c != null) {
            cinematic(g, mc.font, c, LastStandClient.time(partialTick), width, height);
        } else if (LastStandClient.gatherNeeded >= 0 && !mc.options.hideGui) {
            gathering(g, mc.font, width, height, partialTick);
        }
    }

    // ------------------------------------------------------------------ cinemática

    private static void cinematic(GuiGraphics g, Font font, LastStandClient.Cinematic c, double t, int w, int h) {
        // Bandas de cine (se retiran al final) y viñeta.
        double barsK = t > 16.7 ? clamp(1 - (t - 16.7) / 0.3) : 1;
        int bar = (int) Math.round(h * 0.11 * barsK);
        vignette(g, w, h, 0.5f);

        // Negro: el cartel del título y, con dos supervivientes, el fundido en el que pasan a la línea.
        double black = t < 3.8 ? 1 : clamp(1 - (t - 3.8) / 0.6);
        if (c.dap && t > LastStandScript.DIP_IN && t < LastStandScript.DIP_END) {
            black = Math.max(black, t < LastStandScript.DIP_HOLD ? (t - LastStandScript.DIP_IN) / (LastStandScript.DIP_HOLD - LastStandScript.DIP_IN)
                    : t < LastStandScript.DIP_OUT ? 1 : 1 - (t - LastStandScript.DIP_OUT) / (LastStandScript.DIP_END - LastStandScript.DIP_OUT));
        }
        if (black > 0.01) g.fill(0, 0, w, h, argb((float) black, 0x000000));

        if (t < 4.4) titleCard(g, font, c, t, w, h);

        // Rótulos con el nombre de cada superviviente en sus planos (tras el fundido, si lo hay).
        for (CinematicShots.Shot s : c.shots) {
            if (s.card() < 0 || t < s.t0() || t >= s.t1()) continue;
            double from = c.dap ? Math.max(s.t0(), LastStandScript.DIP_OUT) : s.t0();
            if (t < from) continue;
            LastStandClient.Member m = c.members.get(s.card());
            nameCard(g, font, m.name(), s.card(), c.solo(), t - from, s.t1() - from, w, h, bar);
        }

        // Destello del choque de puños.
        if (c.dap) impactFrame(g, t - LastStandScript.DAP_IMPACT_SECONDS, w, h);

        double textAt = LastStandClient.finalTextAt(c);
        if (t >= textAt && t < 16.7) holdTheLine(g, font, c.solo(), t - textAt, t, w, h);

        // Bandas negras.
        if (bar > 0) {
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
            int stripe = c.solo() ? CRIMSON : YELLOW;
            hazardStrip(g, 0, bar - 2, w, 2, t * 30, (float) clamp((t - 4.0) / 0.5) * 0.9f, stripe);
            hazardStrip(g, 0, h - bar, w, 2, -t * 30, (float) clamp((t - 4.0) / 0.5) * 0.9f, stripe);
        }

        // Golpe final en blanco: vuelve el control.
        if (t > 16.55) {
            double white = t < 16.8 ? (t - 16.55) / 0.25 : 1 - (t - 16.8) / 0.2;
            if (white > 0.01) g.fill(0, 0, w, h, argb((float) clamp(white), WHITE));
        }
    }

    private static void titleCard(GuiGraphics g, Font font, LastStandClient.Cinematic c, double t, int w, int h) {
        float a = (float) (t < 3.8 ? 1 : clamp(1 - (t - 3.8) / 0.5));
        boolean solo = c.solo();
        int stripe = solo ? CRIMSON : YELLOW;
        // Franja de peligro de la esquina inferior izquierda a la superior derecha, avanzando.
        hazardBand(g, w, h, (float) ease(clamp((t - 0.08) / 0.45)), (float) (t * (solo ? 30 : 46)), a, stripe);

        if (t >= 0.5) {
            double slam = Math.max(0, 1 - (t - 0.5) / 0.12);
            double shake = CinematicShots.pulse(t, 0.5, 0.45) * 4;
            float scale = (float) (Math.min(6.0, w / 70.0) * (1 + 1.3 * slam));
            Component title = Component.translatable(solo ? "laststand.aidirector.title_solo" : "laststand.aidirector.title");
            int tw = font.width(title);
            float cx = w / 2f + (float) (Math.sin(t * 93) * shake), cy = h / 2f - 4 * scale + (float) (Math.cos(t * 71) * shake);
            float pad = 6;
            g.pose().pushPose();
            g.pose().translate(cx, cy, 0);
            g.pose().scale(scale, scale, 1);
            g.fill((int) (-tw / 2f - pad), -3, (int) (tw / 2f + pad), 11, argb(0.88f * a, INK));
            g.fill((int) (-tw / 2f - pad), 11, (int) (tw / 2f + pad), 12, argb(a, RED));
            for (int[] o : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
                g.drawString(font, title, -tw / 2 + o[0], o[1], argb(0.55f * a, RED), false);
            }
            g.drawString(font, title, -tw / 2, 0, argb(a, WHITE), false);
            g.pose().popPose();

            // Subtítulo que se escribe solo.
            String sub = Component.translatable(solo ? "laststand.aidirector.subtitle_solo" : "laststand.aidirector.subtitle").getString();
            int chars = (int) Math.min(sub.length(), Math.max(0, (t - 1.1) / 0.7 * sub.length()));
            if (chars > 0) {
                float ss = Math.max(1.5f, scale / 3.2f);
                String shown = sub.substring(0, chars);
                g.pose().pushPose();
                g.pose().translate(w / 2f, cy + 13 * scale, 0);
                g.pose().scale(ss, ss, 1);
                g.drawString(font, shown, -font.width(sub) / 2, 0, argb(a, solo ? WHITE : YELLOW), true);
                g.pose().popPose();
            }
            float info = (float) clamp((t - 1.6) / 0.4) * a;
            if (info > 0.02) {
                g.drawCenteredString(font, Component.translatable("laststand.aidirector.location"), w / 2, (int) (h * 0.19), argb(info, 0xB8B8B8));
                g.drawCenteredString(font, Component.translatable("laststand.aidirector.survive", c.fightSeconds), w / 2, (int) (h * 0.79),
                        argb((float) clamp((t - 2.2) / 0.4) * a, RED));
            }
            double flash = CinematicShots.pulse(t, 0.5, 0.35);
            if (flash > 0) g.fill(0, 0, w, h, argb((float) (0.75 * flash), WHITE));
        }
    }

    private static void nameCard(GuiGraphics g, Font font, String name, int index, boolean solo, double local, double dur, int w, int h, int bar) {
        float in = (float) ease(clamp(local / 0.3));
        float out = (float) clamp((dur - local) / 0.25);
        float a = in * out;
        if (a < 0.02f) return;
        int color = solo ? RED : CARD_COLORS[index % CARD_COLORS.length];
        float nameScale = 2.6f;
        int nameW = (int) (font.width(name) * nameScale);
        int x = 26 - (int) ((1 - in) * 180);
        int y = h - bar - 62;
        int panelW = Math.max(nameW, 110) + 26;
        g.fill(x - 10, y - 8, x + panelW, y + 40, argb(0.6f * a, INK));
        g.fill(x - 10, y - 8, x - 6, y + 40, argb(a, color));
        g.fill(x - 6, y + 40, x + panelW, y + 41, argb(0.8f * a, color));
        hazardStrip(g, x + panelW - 34, y - 8, 34, 4, local * 40, a, solo ? CRIMSON : YELLOW);
        Component label = solo ? Component.translatable("laststand.aidirector.lone_wolf")
                : Component.translatable("laststand.aidirector.survivor", index + 1);
        g.drawString(font, label, x, y - 2, argb(a, color), false);
        g.pose().pushPose();
        g.pose().translate(x, y + 10, 0);
        g.pose().scale(nameScale, nameScale, 1);
        g.drawString(font, name, 0, 0, argb(a, WHITE), true);
        g.pose().popPose();
    }

    /**
     * Impact frame del choque de puños, al estilo de los cómics y el anime: un fotograma en blanco con líneas
     * de velocidad negras, dos con la imagen en negativo y líneas blancas, otro en negativo con el anillo
     * rojo, y después el destello que se apaga con una onda expansiva que sale de los puños.
     *
     * @param local segundos desde el choque
     */
    private static void impactFrame(GuiGraphics g, double local, int w, int h) {
        if (local < 0 || local > 0.6) return;
        float cx = w / 2f, cy = h / 2f;
        if (local < 0.045) {
            g.fill(0, 0, w, h, 0xFFFFFFFF);
            speedLines(g, cx, cy, w, h, 0xFF000000, 11);
        } else if (local < 0.11) {
            invert(g, w, h);
            speedLines(g, cx, cy, w, h, 0xF0FFFFFF, 23);
        } else if (local < 0.17) {
            invert(g, w, h);
            g.fill(0, 0, w, h, 0x40000000);
            ring(g, cx, cy, Math.min(w, h) * 0.22f, 5, 0xFF000000 | RED);
            speedLines(g, cx, cy, w, h, 0xC0000000, 37);
        } else {
            double k = (local - 0.17) / 0.43;
            float fade = (float) (1 - k);
            g.fill(0, 0, w, h, argb(0.6f * fade * fade, WHITE));
            float radius = (float) (Math.min(w, h) * (0.12 + k * 0.9));
            ring(g, cx, cy, radius, Math.max(1, Math.round(6 * fade)), argb(0.85f * fade, WHITE));
            ring(g, cx, cy, radius * 0.72f, Math.max(1, Math.round(3 * fade)), argb(0.6f * fade, YELLOW));
        }
    }

    /** Líneas de velocidad que salen del centro hacia los bordes (distintas en cada fotograma según {@code seed}). */
    private static void speedLines(GuiGraphics g, float cx, float cy, int w, int h, int color, int seed) {
        java.util.Random r = new java.util.Random(seed);
        float far = (float) Math.sqrt((double) w * w + (double) h * h);
        float inner = Math.min(w, h) * 0.16f;
        for (int i = 0; i < 56; i++) {
            float angle = (float) (i * Math.PI * 2 / 56 + r.nextFloat() * 0.09);
            float start = inner * (0.8f + r.nextFloat() * 1.1f);
            float thick = 1 + r.nextInt(4);
            g.pose().pushPose();
            g.pose().translate(cx, cy, 0);
            g.pose().mulPose(Axis.ZP.rotation(angle));
            g.fill((int) start, (int) (-thick / 2), (int) far, (int) Math.ceil(thick / 2), color);
            g.pose().popPose();
        }
    }

    /** Anillo (circunferencia de {@code thick} píxeles) hecho con segmentos. */
    private static void ring(GuiGraphics g, float cx, float cy, float radius, int thick, int color) {
        int segments = 64;
        float len = (float) (2 * Math.PI * radius / segments) + 1.5f;
        for (int i = 0; i < segments; i++) {
            float angle = (float) (i * Math.PI * 2 / segments);
            g.pose().pushPose();
            g.pose().translate(cx, cy, 0);
            g.pose().mulPose(Axis.ZP.rotation(angle));
            g.fill((int) radius, (int) (-len / 2), (int) radius + thick, (int) Math.ceil(len / 2), color);
            g.pose().popPose();
        }
    }

    /** Pone toda la imagen en negativo (fundido "1 − destino" sobre lo ya dibujado). */
    private static void invert(GuiGraphics g, int w, int h) {
        g.flush();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.blendFuncSeparate(
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ZERO,
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ZERO,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        Matrix4f m = g.pose().last().pose();
        com.mojang.blaze3d.vertex.BufferBuilder b = com.mojang.blaze3d.vertex.Tesselator.getInstance().getBuilder();
        b.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
        b.vertex(m, 0, h, 0).color(255, 255, 255, 255).endVertex();
        b.vertex(m, w, h, 0).color(255, 255, 255, 255).endVertex();
        b.vertex(m, w, 0, 0).color(255, 255, 255, 255).endVertex();
        b.vertex(m, 0, 0, 0).color(255, 255, 255, 255).endVertex();
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(b.end());
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }

    private static void holdTheLine(GuiGraphics g, Font font, boolean solo, double local, double t, int w, int h) {
        float a = (float) (clamp(local / 0.15) * clamp((16.7 - t) / 0.3));
        double slam = Math.max(0, 1 - local / 0.1);
        float scale = (float) (Math.min(4.0, w / 110.0) * (1 + 0.8 * slam));
        Component text = Component.translatable(solo ? "laststand.aidirector.hold_solo" : "laststand.aidirector.hold");
        int tw = font.width(text);
        g.pose().pushPose();
        g.pose().translate(w / 2f, h * 0.42f, 0);
        g.pose().scale(scale, scale, 1);
        g.fill(-tw / 2 - 5, -3, tw / 2 + 5, 11, argb(0.75f * a, INK));
        g.fill(-tw / 2 - 5, 11, tw / 2 + 5, 12, argb(a, RED));
        g.drawString(font, text, -tw / 2, 0, argb(a, WHITE), true);
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ reunión

    private static void gathering(GuiGraphics g, Font font, int w, int h, float partialTick) {
        int left = LastStandClient.gatherTicksLeft;
        boolean counting = left >= 0;
        double time = (LastStandClient.ticks + partialTick) / 20.0;
        int pw = 236, ph = 40, x = (w - pw) / 2, y = 10;
        g.fill(x, y, x + pw, y + ph, 0xC80B0B0D);
        hazardStrip(g, x, y, pw, 3, time * 30, 1f);
        hazardStrip(g, x, y + ph - 3, pw, 3, -time * 30, 1f);
        g.drawString(font, Component.translatable("laststand.aidirector.title"), x + 8, y + 8, 0xFF000000 | RED, true);
        int solo = LastStandClient.gatherSolo;
        Component line;
        int lineColor;
        if (counting) {
            line = Component.translatable(solo >= 0 ? "laststand.aidirector.starting_solo" : "laststand.aidirector.starting");
            lineColor = WHITE;
        } else if (solo >= 0) {
            line = Component.translatable("laststand.aidirector.solo_hint", solo, 3);
            lineColor = RED;
        } else {
            line = Component.translatable("laststand.aidirector.gather", LastStandClient.gatherInside, LastStandClient.gatherNeeded);
            lineColor = YELLOW;
        }
        if (solo >= 3) {
            g.drawString(font, Component.translatable("laststand.aidirector.title_solo"), x + 12 + font.width(Component.translatable("laststand.aidirector.title")),
                    y + 8, 0xFF000000 | WHITE, true);
        }
        g.drawString(font, line, x + 8, y + 22, 0xFF000000 | lineColor, true);
        if (counting) {
            int total = LastStandScript.GATHER_SECONDS * 20;
            int seconds = (left + 19) / 20;
            boolean blink = (LastStandClient.ticks / 5) % 2 == 0;
            String n = String.valueOf(seconds);
            g.pose().pushPose();
            g.pose().translate(x + pw - 14 - font.width(n) * 2.4f, y + 9, 0);
            g.pose().scale(2.4f, 2.4f, 1);
            g.drawString(font, n, 0, 0, 0xFF000000 | (blink && seconds <= 3 ? RED : WHITE), true);
            g.pose().popPose();
            float progress = 1f - (float) left / total;
            g.fill(x + 3, y + ph - 6, x + 3 + Math.round((pw - 6) * progress), y + ph - 4, 0xFF000000 | RED);
        } else {
            g.drawString(font, Component.translatable(solo >= 0 ? "laststand.aidirector.waiting_solo" : "laststand.aidirector.waiting"),
                    x + 8, y + ph + 4, 0xFFB8B8B8, true);
        }
    }

    // ------------------------------------------------------------------ piezas

    /** Franja diagonal de peligro (amarillo y negro) de la esquina inferior izquierda a la superior derecha. */
    private static void hazardBand(GuiGraphics g, int w, int h, float grow, float scroll, float alpha, int stripe) {
        if (grow <= 0 || alpha < 0.02f) return;
        double diag = Math.sqrt((double) w * w + (double) h * h);
        float angle = (float) Math.atan2(h, w);
        int band = Math.max(22, h / 8);
        int len = (int) (diag * grow);
        g.pose().pushPose();
        g.pose().translate(0, h, 0);
        g.pose().mulPose(Axis.ZP.rotation(-angle));
        g.fill(0, -band / 2 - 3, len, band / 2 + 3, argb(alpha, INK));
        g.fill(0, -band / 2 - 3, len, -band / 2 - 1, argb(alpha, stripe));
        g.fill(0, band / 2 + 1, len, band / 2 + 3, argb(alpha, stripe));
        stripes(g, 0, -band / 2, len, band, scroll, alpha, stripe);
        g.pose().popPose();
    }

    /** Franja recta (horizontal) de rayas de peligro, recortada a su rectángulo. */
    private static void hazardStrip(GuiGraphics g, int x, int y, int w, int h, double scroll, float alpha) {
        hazardStrip(g, x, y, w, h, scroll, alpha, YELLOW);
    }

    private static void hazardStrip(GuiGraphics g, int x, int y, int w, int h, double scroll, float alpha, int stripe) {
        if (alpha < 0.02f || w <= 0 || h <= 0) return;
        var m = g.pose().last().pose();
        org.joml.Vector4f a = m.transform(new org.joml.Vector4f(x, y, 0, 1));
        org.joml.Vector4f b = m.transform(new org.joml.Vector4f(x + w, y + h, 0, 1));
        g.enableScissor((int) Math.floor(Math.min(a.x, b.x)), (int) Math.floor(Math.min(a.y, b.y)),
                (int) Math.ceil(Math.max(a.x, b.x)), (int) Math.ceil(Math.max(a.y, b.y)));
        g.fill(x, y, x + w, y + h, argb(alpha, INK));
        stripes(g, x, y, w, h, (float) scroll, alpha, stripe);
        g.disableScissor();
    }

    /** Rayas amarillas inclinadas 45° dentro de un rectángulo (x, y, w, h), desplazadas {@code scroll}. */
    private static void stripes(GuiGraphics g, int x, int y, int w, int h, float scroll, float alpha, int stripe) {
        int period = Math.max(8, h * 2);
        g.pose().pushPose();
        g.pose().translate(x, y + h, 0);
        g.pose().mulPoseMatrix(new Matrix4f().m10(1f)); // inclina: x' = x + y
        int offset = Math.floorMod((int) scroll, period);
        for (int sx = -period * 2 + offset - h; sx < w + period; sx += period) {
            g.fill(sx, -h, sx + period / 2, 0, argb(alpha, stripe));
        }
        g.pose().popPose();
    }

    private static void vignette(GuiGraphics g, int w, int h, float strength) {
        int steps = 10, band = Math.max(2, Math.min(w, h) / 30);
        for (int i = 0; i < steps; i++) {
            int alpha = Math.round(255 * strength * 0.5f * (1f - (float) i / steps));
            int color = alpha << 24;
            int o = i * band;
            g.fill(o, o, w - o, o + band, color);
            g.fill(o, h - o - band, w - o, h - o, color);
            g.fill(o, o + band, o + band, h - o - band, color);
            g.fill(w - o - band, o + band, w - o, h - o - band, color);
        }
    }

    private static int argb(float alpha, int rgb) {
        int a = Math.round((float) clamp(alpha) * 255);
        return Math.max(a, 5) << 24 | (rgb & 0xFFFFFF);
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }

    private static double ease(double v) {
        return 1 - Math.pow(1 - v, 3);
    }
}
