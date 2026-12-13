package com.khaojee05.kjgrass;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class GrassConfigScreen extends Screen {
   private static final int TOP = 22;
   private static final int HEAD_H = 14;
   private static final int SEC_GAP = 6;
   private static final int COL_GAP = 12;
   private static final int MARGIN = 10;
   private static final int MIN_W = 130;
   private static final int MAX_W = 160;
   private static final int HEAD_COLOR = -1457046;
   private static final int LINE_COLOR = 1728053247;
   private static final int HINT_BG = -267386864;
   private static final int HINT_BORDER = -11851124;
   private static final int HINT_TEXT = -1644826;
   private static int rowH = 20;
   private static final Map<String, String> SLIDER_HINTS = Map.ofEntries(
      Map.entry("grasssize", "How wide every tuft of grass is."),
      Map.entry("density", "How many tufts there are per block. More looks fuller and costs more frames."),
      Map.entry("height", "How tall the grass grows."),
      Map.entry(
         "groundmoss",
         "How much little moss covers the ground under the grass, tall grass too, so the ground is not seen between the tufts. 0 = none (the grass as it was), 1 = the default, more = thicker (a little more work for the graphics card)."
      ),
      Map.entry("heightvar", "How much the height changes from tuft to tuft (0: all the same)."),
      Map.entry(
         "lean",
         "How much the grass leans and how differently from tuft to tuft: some stand up, some tilt, some fall over, any way (0: upright, all combed the way of the wind)."
      ),
      Map.entry(
         "walltaper",
         "How much the grass is narrowed and lowered where it stands next to a wall or a drop of a block. 1 = as before (the grass stays inside its block), 0 = full width and height right up to the block face."
      ),
      Map.entry(
         "curl",
         "How much every blade of grass twists like a screw as it goes up. 0 = flat cards, 1 = a light twist (the default), more = twisted harder (look at the grass from above or at an angle). Helps the grass look less like cut cards."
      ),
      Map.entry(
         "recover",
         "How many seconds the grass you walked through takes to stand up again. Low = it gets up quickly, high = your path stays in the grass for longer (the Trail switch above must be on)."
      ),
      Map.entry("colorvar", "How much the colour changes between tufts and patches (0: all the same)."),
      Map.entry("brightness", "Brightness of the grass and of the clover."),
      Map.entry("wind", "How hard the wind bends the grass (0: no wind)."),
      Map.entry("windspeed", "How fast the gusts and waves travel over the field."),
      Map.entry("renderdist", "How far the grass is drawn, in chunks. Far grass is drawn simpler."),
      Map.entry(
         "neardetail",
         "How far from you the grass is drawn in full detail (the heaviest level). Lower = more frames per second on a weak graphics card; the grass beyond it is drawn a little simpler. 1 = the default."
      )
   );
   private final Screen parent;
   private final List<GrassConfigScreen.Tip> tips = new ArrayList<>();
   private final List<GrassConfigScreen.Head> heads = new ArrayList<>();
   private Button stylePixel;
   private Button styleStylized;
   private Button styleDraw;

   public GrassConfigScreen(Screen parent) {
      super(Component.literal("KJ Foliage 2.0.0 settings"));
      this.parent = parent;
   }

   private static GrassConfigScreen.Item slider(String key) {
      return new GrassConfigScreen.Item((x, y, w) -> new ConfigUi.OptSlider(x, y, w, rowH, ConfigUi.opt(key)), SLIDER_HINTS.get(key));
   }

   private static GrassConfigScreen.Item toggle(String name, String hint, Supplier<Boolean> get, Consumer<Boolean> set) {
      return new GrassConfigScreen.Item((x, y, w) -> ConfigUi.toggle(x, y, w, rowH, name, get, set), hint);
   }

   private void refreshStyleButtons() {
      GrassConfig cfg = KJGrassClient.config;
      boolean draw = !cfg.pixelStyle && cfg.drawStyle;
      boolean pix = cfg.pixelStyle;
      if (this.stylePixel != null) {
         this.stylePixel.setMessage(Component.literal(pix ? "[Pixel]" : "Pixel"));
      }

      if (this.styleStylized != null) {
         this.styleStylized.setMessage(Component.literal(!pix && !draw ? "[Stylized]" : "Stylized"));
      }

      if (this.styleDraw != null) {
         this.styleDraw.setMessage(Component.literal(draw ? "[Draw (demo)]" : "Draw (demo)..."));
      }
   }

   private void chooseStyle(int mode) {
      GrassConfig cfg = KJGrassClient.config;
      cfg.pixelStyle = mode == 0;
      cfg.drawStyle = mode == 2;
      cfg.save();
      KJGrassClient.LOGGER.info("Draw: style chosen: {}", mode == 0 ? "Pixel" : (mode == 1 ? "Stylized" : "Draw"));
      DrawArt.tick();
      KJGrassClient.manager.markAllDirty();
      this.refreshStyleButtons();
      if (mode == 2) {
         Minecraft.getInstance().gui.setScreen(new DrawScreen(this));
      }
   }

   private List<GrassConfigScreen.Section> sections() {
      GrassConfig cfg = KJGrassClient.config;
      List<GrassConfigScreen.Section> s = new ArrayList<>();
      s.add(
         new GrassConfigScreen.Section(
            "Style and colour",
            List.of(
               new GrassConfigScreen.Item((x, y, w) -> {
                  int wl = (w - 2) / 2;
                  this.stylePixel = Button.builder(Component.literal("Pixel"), b -> this.chooseStyle(0)).bounds(x, y, wl, rowH).build();
                  this.styleStylized = Button.builder(Component.literal("Stylized"), b -> this.chooseStyle(1)).bounds(x + wl + 2, y, w - wl - 2, rowH).build();
                  this.addRenderableWidget(this.styleStylized);
                  this.tips.add(new GrassConfigScreen.Tip(this.styleStylized, "Stylized: the same tufts with soft, smooth leaves."));
                  this.refreshStyleButtons();
                  return this.stylePixel;
               }, "Pixel: pixel-art grass with stepped colours."),
               new GrassConfigScreen.Item(
                  (x, y, w) -> {
                     this.styleDraw = Button.builder(Component.literal("Draw (demo)..."), b -> this.chooseStyle(2)).bounds(x, y, w, rowH).build();
                     this.refreshStyleButtons();
                     return this.styleDraw;
                  },
                  "Draw (demo): the grass of the author (Preset 1, the default) or a grass you draw yourself, as smooth leaves or as Pixel blocks (the Look button of the panel; the clover, ferns and flowers follow it). Choosing it opens the drawing panel: Preset 1 / 2 are in it, and Remove drawing clears the grass."
               ),
               slider("colorvar"),
               slider("brightness")
            )
         )
      );
      s.add(
         new GrassConfigScreen.Section(
            "Shape",
            List.of(
               slider("grasssize"),
               slider("density"),
               slider("groundmoss"),
               slider("height"),
               slider("heightvar"),
               slider("lean"),
               slider("curl"),
               slider("walltaper")
            )
         )
      );
      List<GrassConfigScreen.Item> wind = new ArrayList<>();
      wind.add(
         toggle(
            "Wind",
            "ON: the wind of this mod moves the grass, flowers and crops (instead of the shader pack's wind) and the leaves of Windfall. OFF: no wind from this mod: the grass stands still and the game / shader pack draws the plants.",
            () -> cfg.windOn,
            v -> cfg.windOn = v
         )
      );
      wind.add(slider("wind"));
      wind.add(slider("windspeed"));
      wind.add(toggle("Weather wind", "ON: stronger wind in rain and storms, calmer on sunny mornings.", () -> cfg.weatherWind, v -> cfg.weatherWind = v));
      if (LivingWindBridge.installed()) {
         wind.add(
            toggle(
               "Follow Living Wind",
               "ON: the grass wind blows the way the wind of the Living Wind mod blows (its direction, turning slowly and smoothly when it changes). The strength and the gusts stay the grass's own. OFF: one fixed direction.",
               () -> cfg.livingWindSync,
               v -> cfg.livingWindSync = v
            )
         );
      }

      s.add(new GrassConfigScreen.Section("Wind", wind));
      s.add(
         new GrassConfigScreen.Section(
            "Resource pack",
            List.of(
               toggle(
                  "Resource pack grass",
                  "ON: the grass plants of the game / your resource pack are drawn on top of the tufts. OFF: only the tufts of this mod. The colour of the pack is taken either way.",
                  () -> cfg.packGrass,
                  v -> cfg.packGrass = v
               ),
               toggle(
                  "Wind on mod plants",
                  "ON: the wind of this mod also moves the plants and flowers that other mods add. OFF: only the plants of Minecraft get it; the plants of other mods stay as they are.",
                  () -> cfg.modPlantWind,
                  v -> cfg.modPlantWind = v
               )
            )
         )
      );
      s.add(
         new GrassConfigScreen.Section(
            "Effects",
            List.of(
               toggle("Trail", "Grass lies down where you, mobs and items move through it.", () -> cfg.trample, v -> cfg.trample = v),
               slider("recover"),
               toggle("Particles", "Grass bits, pollen and fireflies drifting in the wind.", () -> cfg.ambient, v -> cfg.ambient = v),
               toggle(
                  "Biome plants",
                  "Purslane and dwarf yucca in the deserts, badlands and savanna, wild ginger and alocasia in the swamps and by the water (a few in the oak and birch forests, all kinds under dark oaks and jungle trees, none under spruces, no alocasia in birch forests), jungle leaf (two kinds) in the jungle and under dark oaks, reeds along the water and in the swamps. Needs textured tufts.",
                  () -> cfg.biomePlants,
                  v -> cfg.biomePlants = v
               ),
               slider("renderdist"),
               slider("neardetail")
            )
         )
      );
      return s;
   }

   private static int columnHeight(List<GrassConfigScreen.Section> secs, int[] assign, int col, int step) {
      int h = 0;
      int k = 0;

      for (int i = 0; i < secs.size(); i++) {
         if (assign[i] == col) {
            h += secs.get(i).height(step);
            k++;
         }
      }

      return k > 0 ? h + (k - 1) * 6 : 0;
   }

   private static int partition(List<GrassConfigScreen.Section> secs, int cols, int step, int[] assign) {
      int n = secs.size();
      int[] cur = new int[n];
      int[] best = new int[n];
      long[] bestCost = new long[]{Long.MAX_VALUE};
      int[] bestMax = new int[]{Integer.MAX_VALUE};
      search(secs, cols, step, 0, cur, best, bestCost, bestMax);
      System.arraycopy(best, 0, assign, 0, n);
      return bestMax[0];
   }

   private static void search(List<GrassConfigScreen.Section> secs, int cols, int step, int i, int[] cur, int[] best, long[] bestCost, int[] bestMax) {
      int n = secs.size();
      if (i == n) {
         int[] hs = new int[cols];
         int mx = 0;
         int mn = Integer.MAX_VALUE;

         for (int c = 0; c < cols; c++) {
            hs[c] = columnHeight(secs, cur, c, step);
            if (hs[c] == 0) {
               return;
            }

            mx = Math.max(mx, hs[c]);
            mn = Math.min(mn, hs[c]);
         }

         long spread = 0L;

         for (int c = 0; c < cols; c++) {
            spread += (long)(hs[c] - mx) * (hs[c] - mx);
         }

         int inv = 0;

         for (int a = 0; a < n; a++) {
            for (int b = a + 1; b < n; b++) {
               if (cur[a] > cur[b]) {
                  inv++;
               }
            }
         }

         long cost = mx * 1000000000L + spread * 1000L + inv;
         if (cost < bestCost[0]) {
            bestCost[0] = cost;
            bestMax[0] = mx;
            System.arraycopy(cur, 0, best, 0, n);
         }
      } else {
         int usedMax = -1;

         for (int k = 0; k < i; k++) {
            usedMax = Math.max(usedMax, cur[k]);
         }

         for (int c = 0; c <= Math.min(cols - 1, usedMax + 1); c++) {
            cur[i] = c;
            search(secs, cols, step, i + 1, cur, best, bestCost, bestMax);
         }
      }
   }

   protected void init() {
      this.tips.clear();
      this.heads.clear();
      List<GrassConfigScreen.Section> secs = this.sections();
      int n = secs.size();
      int bottomY = this.height - 24;
      int limit = bottomY - 6;
      int maxCols = Math.max(1, Math.min(Math.min(4, n), (this.width - 20 + 12) / 142));
      int minCols = Math.min(maxCols, this.width >= 340 ? 2 : 1);
      int cols = maxCols;
      int step = 20;
      int[] assign = new int[n];
      boolean found = false;

      for (int st : new int[]{22, 20, 18}) {
         for (int c = minCols; c <= maxCols && !found; c++) {
            int[] aa = new int[n];
            int h = partition(secs, c, st, aa);
            if (22 + h <= limit) {
               cols = c;
               step = st;
               assign = aa;
               found = true;
            }
         }

         if (found) {
            break;
         }
      }

      if (!found) {
         step = 18;
         assign = new int[n];
         partition(secs, cols, step, assign);
      }

      rowH = Math.min(20, step - 2);
      int w = Math.max(100, Math.min(160, (this.width - 20 - (cols - 1) * 12) / cols));
      int left = (this.width - (cols * w + (cols - 1) * 12)) / 2;

      for (int cx = 0; cx < cols; cx++) {
         int x = left + cx * (w + 12);
         int y = 22;

         for (int i = 0; i < n; i++) {
            if (assign[i] == cx) {
               GrassConfigScreen.Section sec = secs.get(i);
               this.heads.add(new GrassConfigScreen.Head(sec.title(), x, y, w));
               y += 14;

               for (GrassConfigScreen.Item it : sec.items()) {
                  AbstractWidget wd = it.maker().make(x, y, w);
                  this.addRenderableWidget(wd);
                  if (it.hint() != null) {
                     this.tips.add(new GrassConfigScreen.Tip(wd, it.hint()));
                  }

                  y += step;
               }

               y += 6;
            }
         }
      }

      GrassConfig cfg = KJGrassClient.config;
      int bw = Math.min(130, (this.width - 20 - 12) / 3);
      int bx = this.width / 2 - (3 * bw + 12) / 2;
      AbstractWidget grass = ConfigUi.toggle(bx, bottomY, bw, "Grass", () -> cfg.enabled, v -> cfg.enabled = v);
      this.addRenderableWidget(grass);
      this.tips
         .add(
            new GrassConfigScreen.Tip(
               grass, "Switches all the grass of this mod off and on. While it is off nothing is drawn and the grass is dropped from memory."
            )
         );
      AbstractWidget reset = Button.builder(Component.literal("Reset to defaults"), b -> this.resetToDefaults()).bounds(bx + bw + 6, bottomY, bw, 20).build();
      this.addRenderableWidget(reset);
      this.tips.add(new GrassConfigScreen.Tip(reset, "Puts every setting back to its default."));
      this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.onClose()).bounds(bx + 2 * (bw + 6), bottomY, bw, 20).build());
   }

   private void resetToDefaults() {
      GrassConfig cfg = KJGrassClient.config;
      GrassConfig def = new GrassConfig();

      for (GrassConfig.Opt opt : GrassConfig.OPTIONS) {
         opt.set().accept(cfg, opt.get().apply(def));
      }

      cfg.pixelStyle = def.pixelStyle;
      cfg.drawStyle = def.drawStyle;
      cfg.drawPixel = def.drawPixel;
      cfg.drawDense = def.drawDense;
      cfg.drawPreset = def.drawPreset;
      cfg.packGrass = def.packGrass;
      cfg.windOn = def.windOn;
      cfg.modPlantWind = def.modPlantWind;
      cfg.weatherWind = def.weatherWind;
      cfg.trample = def.trample;
      cfg.enabled = def.enabled;
      cfg.ambient = def.ambient;
      cfg.shaderPackFallback = def.shaderPackFallback;
      cfg.livingWindSync = def.livingWindSync;
      cfg.sanitize();
      cfg.save();
      DrawArt.reloadDrawing();
      DrawArt.tick();
      KJGrassClient.manager.markAllDirty();
      this.rebuildWidgets();
   }

   public void extractBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
   }

   public void extractRenderState(GuiGraphics context, int mouseX, int mouseY, float delta) {
      super.extractRenderState(context, mouseX, mouseY, delta);
      context.centeredText(this.font, this.title, this.width / 2, 8, -1);

      for (GrassConfigScreen.Head h : this.heads) {
         context.text(this.font, Component.literal(h.title()).withStyle(ChatFormatting.BOLD), h.x(), h.y(), -1457046);
         context.fill(h.x(), h.y() + 11, h.x() + h.w(), h.y() + 12, 1728053247);
      }

      for (GrassConfigScreen.Tip t : this.tips) {
         if (t.widget().isMouseOver(mouseX, mouseY)) {
            this.drawHint(context, t.hint(), mouseX, mouseY);
            break;
         }
      }
   }

   private void drawHint(GuiGraphics context, String hint, int mx, int my) {
      List<String> lines = ConfigUi.wrap(this.font, hint, Math.min(220, this.width - 20) - 8);
      int tw = 0;

      for (String l : lines) {
         tw = Math.max(tw, this.font.width(l));
      }

      int w = tw + 8;
      int h = lines.size() * 10 + 6;
      int x = mx + 10;
      if (x + w > this.width - 4) {
         x = Math.max(4, mx - 10 - w);
      }

      int y = my + 14;
      if (y + h > this.height - 4) {
         y = Math.max(4, my - 6 - h);
      }

      context.nextStratum();
      context.fill(x - 1, y - 1, x + w + 1, y, -11851124);
      context.fill(x - 1, y + h, x + w + 1, y + h + 1, -11851124);
      context.fill(x - 1, y, x, y + h, -11851124);
      context.fill(x + w, y, x + w + 1, y + h, -11851124);
      context.fill(x, y, x + w, y + h, -267386864);

      for (int i = 0; i < lines.size(); i++) {
         context.text(this.font, lines.get(i), x + 4, y + 3 + i * 10, -1644826);
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void removed() {
      KJGrassClient.config.sanitize();
      KJGrassClient.config.save();
      KJGrassClient.manager.markAllDirty();
   }

   public void onClose() {
      Minecraft.getInstance().gui.setScreen(this.parent);
   }

   private record Head(String title, int x, int y, int w) {
   }

   private record Item(GrassConfigScreen.Maker maker, String hint) {
   }

   private interface Maker {
      AbstractWidget make(int var1, int var2, int var3);
   }

   private record Section(String title, List<GrassConfigScreen.Item> items) {
      int height(int step) {
         return 14 + this.items.size() * step;
      }
   }

   private record Tip(AbstractWidget widget, String hint) {
   }
}
