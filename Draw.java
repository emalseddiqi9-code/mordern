package de.prisma;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Kleine Zeichen-Helfer: Farben, abgerundete Rechtecke. */
final class Draw {

    private Draw() {
    }

    static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }

    /** Multipliziert die vorhandene Alpha-Stufe einer ARGB-Farbe. */
    static int alpha(int argb, float mul) {
        int a = (int) (((argb >>> 24) & 0xFF) * clamp01(mul));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /** Setzt eine feste Alpha-Stufe (0..1) auf eine RGB-Farbe. */
    static int withAlpha(int rgb, float a) {
        return ((int) (clamp01(a) * 255f) << 24) | (rgb & 0xFFFFFF);
    }

    static int lerp(int a, int b, float t) {
        t = clamp01(t);
        int aa = (int) Math.round(((a >>> 24) & 0xFF) + (((b >>> 24) & 0xFF) - ((a >>> 24) & 0xFF)) * t);
        int ar = (int) Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int ag = (int) Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int ab = (int) Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (aa << 24) | (ar << 16) | (ag << 8) | ab;
    }

    static void round(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        roundGradient(g, x, y, w, h, r, c, c);
    }

    /** Zeichnet in echten Bildschirmpixeln, damit die Ecken glatt statt treppig sind. */
    static void roundGradient(GuiGraphics g, int x, int y, int w, int h, int r, int top, int bottom) {
        int s = Math.max(1, (int) Minecraft.getInstance().getWindow().getGuiScale());
        int pw = w * s;
        int ph = h * s;
        int pr = Math.max(0, Math.min(r * s, Math.min(pw, ph) / 2));
        g.pose().pushMatrix();
        g.pose().scale(1f / s, 1f / s);
        int ox = x * s;
        int oy = y * s;
        for (int row = 0; row < pr; row++) {
            double dy = pr - row - 0.5;
            double in = pr - Math.sqrt(Math.max(0.0, (double) pr * pr - dy * dy));
            int full = (int) Math.ceil(in);
            float edge = (float) (full - in);
            for (int half = 0; half < 2; half++) {
                int yy = half == 0 ? row : ph - 1 - row;
                int col = lerp(top, bottom, yy / (float) Math.max(1, ph - 1));
                g.fill(ox + full, oy + yy, ox + pw - full, oy + yy + 1, col);
                if (full > 0 && edge > 0.02f) {
                    int soft = alpha(col, edge);
                    g.fill(ox + full - 1, oy + yy, ox + full, oy + yy + 1, soft);
                    g.fill(ox + pw - full, oy + yy, ox + pw - full + 1, oy + yy + 1, soft);
                }
            }
        }
        if (top == bottom) {
            g.fill(ox, oy + pr, ox + pw, oy + ph - pr, top);
        } else {
            g.fillGradient(ox, oy + pr, ox + pw, oy + ph - pr,
                    lerp(top, bottom, pr / (float) Math.max(1, ph - 1)),
                    lerp(top, bottom, (ph - pr) / (float) Math.max(1, ph - 1)));
        }
        g.pose().popMatrix();
    }

    /** Pseudo-Zufall 0..1, abhängig von i und salt (zustandslos). */
    static float rnd(int i, int salt) {
        int h = i * 374761393 + salt * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0x7FFFFFFF) / (float) 0x7FFFFFFF;
    }
}
