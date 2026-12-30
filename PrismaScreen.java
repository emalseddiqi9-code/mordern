package de.prisma;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Glas-Menü mit Seitenleiste, Karten und Effekten. */
public final class PrismaScreen extends Screen {

    private static final int W = 430;
    private static final int H = 240;
    private static final int R = 14;
    private static final String[] PAGES = {"HUD", "Themes", "Effekte"};
    private static final String[][] HUD = {
            {"Totem-Zähler", "Totems im Inventar"},
            {"Potion-Timer", "Laufzeit deiner Effekte"},
            {"Koordinaten", "Deine XYZ-Position"}};
    private static final String[][] FX = {
            {"Hintergrund", "Animation passend zum Theme"},
            {"Cursor-Glow", "Licht folgt der Maus"},
            {"Funken", "Feuerwerk beim Klicken"},
            {"Lauflicht", "Leuchtender Rahmen"}};

    private static final class Spark {
        float x, y, vx, vy, life = 1f;
        int color;
    }

    private static int page;

    private final Map<String, Float> anim = new HashMap<>();
    private final List<Spark> sparks = new ArrayList<>();
    private long openedAt = System.currentTimeMillis();
    private long pageAt = openedAt;
    private long lastFrame = System.nanoTime();
    private float dockPos = page;
    private float glowX = -1f;
    private float glowY;
    private int px;
    private int py;
    private int seed;

    public PrismaScreen() {
        super(Component.literal("Prisma"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static int count() {
        return page == 0 ? HUD.length : page == 1 ? Theme.values().length : FX.length;
    }

    /** Kartenfläche als {x, y, w, h}; Zeichnen und Klicken nutzen dieselben Werte. */
    private int[] card(int i) {
        if (page == 1) {
            return new int[]{px + 118 + (i % 2) * 152, py + 52 + (i / 2) * 58, 146, 52};
        }
        return new int[]{px + 118, py + 52 + i * 43, 298, 38};
    }

    private int[] tab(int i) {
        return new int[]{px + 8, py + 52 + i * 30, 90, 26};
    }

    private static boolean inside(double mx, double my, int[] r) {
        return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
    }

    private static boolean value(int i) {
        PrismaConfig c = PrismaConfig.get();
        if (page == 0) {
            return i == 0 ? c.totem : i == 1 ? c.potion : c.coords;
        }
        return i == 0 ? c.effects : i == 1 ? c.glow : i == 2 ? c.sparks : c.border;
    }

    private static void flip(int i) {
        PrismaConfig c = PrismaConfig.get();
        if (page == 0) {
            if (i == 0) c.totem = !c.totem;
            else if (i == 1) c.potion = !c.potion;
            else c.coords = !c.coords;
        } else {
            if (i == 0) c.effects = !c.effects;
            else if (i == 1) c.glow = !c.glow;
            else if (i == 2) c.sparks = !c.sparks;
            else c.border = !c.border;
        }
    }

    private float step(String key, float goal, float dt) {
        float v = anim.getOrDefault(key, goal);
        v += (goal - v) * Math.min(1f, dt * 12f);
        anim.put(key, v);
        return v;
    }

    private void burst(float x, float y, int n, float speed) {
        if (!PrismaConfig.get().sparks) {
            return;
        }
        for (int i = 0; i < n && sparks.size() < 400; i++) {
            seed++;
            Spark s = new Spark();
            double a = Draw.rnd(seed, 1) * Math.PI * 2;
            float v = speed * (0.3f + 0.7f * Draw.rnd(seed, 2));
            s.x = x;
            s.y = y;
            s.vx = (float) Math.cos(a) * v;
            s.vy = (float) Math.sin(a) * v;
            s.color = Draw.rnd(seed, 3) > 0.5f ? Ui.accent : Ui.accent2;
            sparks.add(s);
        }
    }

    private void drawSparks(GuiGraphics g, float dt) {
        for (Iterator<Spark> it = sparks.iterator(); it.hasNext(); ) {
            Spark s = it.next();
            s.life -= dt * 1.3f;
            if (s.life <= 0f) {
                it.remove();
                continue;
            }
            s.vy += 90f * dt;
            s.x += s.vx * dt;
            s.y += s.vy * dt;
            int size = s.life > 0.55f ? 2 : 1;
            g.fill((int) s.x, (int) s.y, (int) s.x + size, (int) s.y + size, Draw.alpha(s.color, s.life));
        }
    }

    /** Zwei Lichtpunkte mit Schweif, die den Rahmen umrunden. */
    private void drawRunner(GuiGraphics g, float time, float e) {
        int around = 2 * (W + H);
        for (int n = 0; n < 2; n++) {
            float head = time * 140f + n * around / 2f;
            for (int k = 0; k < 45; k++) {
                float d = ((head - k * 2f) % around + around) % around;
                int x;
                int y;
                if (d < W) {
                    x = px + (int) d;
                    y = py - 2;
                } else if (d < W + H) {
                    x = px + W;
                    y = py + (int) (d - W);
                } else if (d < 2 * W + H) {
                    x = px + W - (int) (d - W - H);
                    y = py + H;
                } else {
                    x = px - 2;
                    y = py + H - (int) (d - 2 * W - H);
                }
                g.fill(x, y, x + 2, y + 2, Draw.alpha(n == 0 ? Ui.accent : Ui.accent2, (1f - k / 45f) * e));
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        Ui.tick();
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
        lastFrame = now;

        long ms = System.currentTimeMillis();
        float open = Draw.clamp01((ms - openedAt) / 350f) - 1f;
        float e = 1f + open * open * open;
        float time = (ms - openedAt) / 1000f;
        PrismaConfig cfg = PrismaConfig.get();

        g.fill(0, 0, this.width, this.height, ((int) (0xAA * e) << 24));
        px = (this.width - W) / 2;
        py = (this.height - H) / 2 + (int) ((1f - e) * 30f);

        float pulse = 0.75f + 0.25f * (float) Math.sin(time * 2.2f);
        for (int k = 8; k >= 1; k--) {
            Draw.round(g, px - k, py - k, W + 2 * k, H + 2 * k, R + k, Draw.alpha(Ui.accent, 0.014f * pulse * e));
        }
        Draw.round(g, px - 1, py - 1, W + 2, H + 2, R + 1, Draw.alpha(Ui.accent, 0.55f * e));
        Draw.roundGradient(g, px, py, W, H, R, Draw.alpha(Draw.lerp(0xFF101116, Ui.bg1, 0.45f), 0.95f * e), Draw.withAlpha(0x0A0B0F, 0.97f * e));

        g.enableScissor(px + 2, py + 2, px + W - 2, py + H - 2);
        if (cfg.effects) {
            Effects.draw(g, this.font, PrismaConfig.theme().effect, px, py, W, H, time, Ui.accent, Ui.accent2, 0.45f * e);
        }
        if (cfg.glow) {
            if (glowX < 0f) {
                glowX = mx;
                glowY = my;
            }
            glowX += (mx - glowX) * Math.min(1f, dt * 10f);
            glowY += (my - glowY) * Math.min(1f, dt * 10f);
            for (int r = 48; r >= 8; r -= 8) {
                Draw.round(g, (int) glowX - r, (int) glowY - r, r * 2, r * 2, r, Draw.alpha(Ui.accent, 0.028f * e));
            }
        }
        g.disableScissor();

        // Seitenleiste
        Draw.round(g, px + 4, py + 4, 98, H - 8, 11, Draw.withAlpha(0x000000, 0.35f * e));
        int tx = px + 18;
        for (int i = 0; i < 6; i++) {
            Component letter = Ui.bold(String.valueOf("PRISMA".charAt(i)));
            float wave = 0.5f + 0.5f * (float) Math.sin(time * 2.5f - i * 0.6f);
            g.drawString(this.font, letter, tx, py + 20, Draw.alpha(Draw.lerp(Ui.accent, Ui.accent2, wave), e), false);
            tx += this.font.width(letter) + 2;
        }
        dockPos += (page - dockPos) * Math.min(1f, dt * 14f);
        int markY = py + 52 + Math.round(dockPos * 30f);
        Draw.round(g, px + 8, markY, 90, 26, 8, Draw.alpha(Ui.accent, 0.18f * e));
        Draw.round(g, px + 8, markY + 6, 3, 14, 1, Draw.alpha(Ui.accent, e));
        for (int i = 0; i < PAGES.length; i++) {
            int[] r = tab(i);
            float alpha = i == page ? 1f : inside(mx, my, r) ? 0.85f : 0.5f;
            g.drawString(this.font, Ui.label(PAGES[i]), r[0] + 12, r[1] + 9, Draw.alpha(0xFFF4F4F8, alpha * e), false);
        }
        g.drawString(this.font, Ui.label("Right Shift"), px + 18, py + H - 22, Draw.alpha(0xFFF4F4F8, 0.3f * e), false);

        // Kopfzeile
        g.drawString(this.font, Ui.bold(PAGES[page]), px + 118, py + 20, Draw.alpha(0xFFFFFFFF, e), false);
        Component themeName = Ui.label(PrismaConfig.theme().label);
        int tw = this.font.width(themeName);
        Draw.round(g, px + W - tw - 34, py + 14, tw + 20, 18, 9, Draw.alpha(Ui.accent, 0.18f * e));
        g.drawString(this.font, themeName, px + W - tw - 24, py + 19, Draw.alpha(Ui.accent2, e), false);

        // Karten gleiten nacheinander ein
        for (int i = 0; i < count(); i++) {
            int[] r = card(i);
            float in = Draw.clamp01((ms - pageAt - i * 45L) / 260f);
            float a = (1f - (1f - in) * (1f - in)) * e;
            if (a < 0.05f) {
                continue;
            }
            float h = step(page + "h" + i, inside(mx, my, r) ? 1f : 0f, dt);
            boolean on = page == 1 ? cfg.theme == i : value(i);
            int x = r[0];
            int y = r[1] + (int) ((1f - a) * 14f) - Math.round(h * 3f);
            if (h > 0.01f || on) {
                float strength = Math.max(h, on ? 0.45f : 0f);
                Draw.round(g, x - 3, y - 3, r[2] + 6, r[3] + 6, 12, Draw.alpha(Ui.accent, 0.12f * strength * a));
                Draw.round(g, x - 1, y - 1, r[2] + 2, r[3] + 2, 10, Draw.alpha(Ui.accent, 0.8f * strength * a));
            }
            Draw.round(g, x, y, r[2], r[3], 9, Draw.withAlpha(0x15161C, 0.88f * a));
            Draw.round(g, x, y, r[2], r[3], 9, Draw.withAlpha(0xFFFFFF, (0.03f + 0.06f * h) * a));

            // Glanzstreifen beim Überfahren
            if (h > 0.05f) {
                int shine = x + (int) ((time * 130f) % (r[2] + 60)) - 30;
                g.enableScissor(x + 2, y + 2, x + r[2] - 2, y + r[3] - 2);
                for (int row = 0; row < r[3]; row += 2) {
                    g.fill(shine - row / 2, y + row, shine - row / 2 + 12, y + row + 2,
                            Draw.withAlpha(0xFFFFFF, 0.07f * h * a));
                }
                g.disableScissor();
            }

            if (page == 1) {
                Theme th = Theme.values()[i];
                Draw.roundGradient(g, x + 10, y + 9, 126, 16, 8, Draw.alpha(th.accent, a), Draw.alpha(th.accent2, a));
                g.drawString(this.font, Ui.label(th.label), x + 11, y + 34, Draw.alpha(0xFFF4F4F8, a), false);
            } else {
                String[] label = page == 0 ? HUD[i] : FX[i];
                g.drawString(this.font, Ui.bold(label[0]), x + 12, y + 8, Draw.alpha(0xFFF4F4F8, a), false);
                g.drawString(this.font, Ui.label(label[1]), x + 12, y + 22, Draw.alpha(0xFFF4F4F8, 0.45f * a), false);
                float an = step(page + "t" + i, on ? 1f : 0f, dt);
                int sx = x + r[2] - 38;
                Draw.round(g, sx, y + 12, 28, 14, 7, Draw.alpha(Draw.lerp(0xFF34353F, Ui.accent, an), a));
                Draw.round(g, sx + 2 + Math.round(an * 14f), y + 14, 10, 10, 5, Draw.alpha(0xFFFFFFFF, a));
            }
        }

        if (cfg.border) {
            drawRunner(g, time, e);
        }
        drawSparks(g, dt);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            double mx = event.x();
            double my = event.y();
            for (int i = 0; i < PAGES.length; i++) {
                if (inside(mx, my, tab(i))) {
                    if (page != i) {
                        page = i;
                        pageAt = System.currentTimeMillis();
                        burst((float) mx, (float) my, 18, 70f);
                    }
                    return true;
                }
            }
            for (int i = 0; i < count(); i++) {
                if (inside(mx, my, card(i))) {
                    if (page == 1) {
                        PrismaConfig.get().theme = i;
                        Ui.tick();
                        burst((float) mx, (float) my, 40, 130f);
                        int[] r = card(i);
                        burst(r[0], r[1], 20, 80f);
                        burst(r[0] + r[2], r[1], 20, 80f);
                    } else {
                        flip(i);
                        burst((float) mx, (float) my, value(i) ? 45 : 10, value(i) ? 120f : 40f);
                    }
                    PrismaConfig.save();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
