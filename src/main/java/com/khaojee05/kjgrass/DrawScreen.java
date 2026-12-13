package com.khaojee05.kjgrass;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class DrawScreen extends Screen {
   private static final int PANEL_W = 128;
   private final Screen parent;
   private int brushIdx = 2;
   private boolean dense;
   private boolean pixelLook;
   private int ox;
   private int oy;
   private int cell;
   private boolean drawing;
   private boolean erasing;
   private boolean loggedStroke;
   private float lx;
   private float ly;
   private Button brushBtn;
   private Button denseBtn;
   private Button lookBtn;

   public DrawScreen(Screen parent) {
      super(Component.literal("Draw your grass (demo)"));
      this.parent = parent;
      DrawArt.loadOnce();
      this.dense = KJGrassClient.config.drawDense;
      this.pixelLook = KJGrassClient.config.drawPixel;
   }

   private void refresh() {
      this.brushBtn.setMessage(Component.literal("Brush: " + DrawArt.BRUSHES[this.brushIdx]));
      this.denseBtn.setMessage(Component.literal("Dense: " + (this.dense ? "ON" : "OFF")));
      this.lookBtn.setMessage(Component.literal("Look: " + (this.pixelLook ? "Pixel" : "Stylized")));
   }

   protected void init() {
      this.cell = Math.max(2, Math.min(8, Math.min((this.width - 128 - 50) / 96, (this.height - 70) / 64)));
      this.ox = 16;
      this.oy = Math.max(20, (this.height - 64 * this.cell - 52) / 2);
      int px = this.ox + 96 * this.cell + 14;
      int y = this.oy;
      int half = 63;
      this.brushBtn = (Button)this.addRenderableWidget(Button.builder(Component.literal("Brush"), b -> {
         this.brushIdx = (this.brushIdx + 1) % DrawArt.BRUSHES.length;
         this.refresh();
      }).bounds(px, y, 63, 20).build());
      this.denseBtn = (Button)this.addRenderableWidget(Button.builder(Component.literal("Dense"), b -> {
         this.dense = !this.dense;
         DrawArt.restyle(this.dense, this.pixelLook);
         this.refresh();
      }).bounds(px + 64 + 1, y, 63, 20).build());
      y += 22;
      this.addRenderableWidget(Button.builder(Component.literal("Undo"), b -> DrawArt.canvas.undo()).bounds(px, y, 63, 20).build());
      this.addRenderableWidget(Button.builder(Component.literal("Clear"), b -> DrawArt.canvas.clear()).bounds(px + 64 + 1, y, 63, 20).build());
      y += 22;
      this.lookBtn = (Button)this.addRenderableWidget(Button.builder(Component.literal("Look"), b -> {
         this.pixelLook = !this.pixelLook;
         DrawArt.restyle(this.dense, this.pixelLook);
         this.refresh();
      }).bounds(px, y, 128, 20).build());
      y += 22;
      this.addRenderableWidget(Button.builder(Component.literal("Preset 1"), b -> DrawArt.status = DrawArt.presetToCanvas(1)).bounds(px, y, 63, 20).build());
      this.addRenderableWidget(
         Button.builder(Component.literal("Preset 2"), b -> DrawArt.status = DrawArt.presetToCanvas(2)).bounds(px + 64 + 1, y, 63, 20).build()
      );
      y += 28;
      this.addRenderableWidget(Button.builder(Component.literal("Apply"), b -> {
         DrawArt.status = DrawArt.assign(this.dense, this.pixelLook);
         this.refresh();
      }).bounds(px, y, 128, 20).build());
      y += 22;
      this.addRenderableWidget(Button.builder(Component.literal("Remove drawing"), b -> {
         DrawArt.status = DrawArt.remove();
         this.refresh();
      }).bounds(px, y, 128, 20).build());
      y += 22;
      this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.onClose()).bounds(px, y, 128, 20).build());
      this.refresh();
   }

   private static String helpText() {
      return "Left click draws, right click erases.";
   }

   private boolean inside(double mx, double my) {
      return mx >= this.ox && my >= this.oy && mx < this.ox + 96 * this.cell && my < this.oy + 64 * this.cell;
   }

   private float cx(double mx) {
      return (float)((mx - this.ox) / this.cell);
   }

   private float cy(double my) {
      return (float)((my - this.oy) / this.cell);
   }

   private boolean pressAt(double mx, double my, int button) {
      boolean left = button == 1;
      boolean right = button == 3;
      if ((left || right) && this.inside(mx, my)) {
         if (!this.loggedStroke) {
            this.loggedStroke = true;
            KJGrassClient.LOGGER.info("Draw: panel: first stroke, mouse button {} ({})", button, right ? "erase" : "draw");
         }

         DrawArt.canvas.beginStroke();
         this.drawing = true;
         this.erasing = right;
         this.lx = this.cx(mx);
         this.ly = this.cy(my);
         DrawArt.canvas.dab(this.lx, this.ly, DrawArt.BRUSHES[this.brushIdx], this.erasing);
         return true;
      } else {
         return false;
      }
   }

   private boolean dragAt(double mx, double my) {
      if (!this.drawing) {
         return false;
      } else {
         float x = this.cx(mx);
         float y = this.cy(my);
         DrawArt.canvas.line(this.lx, this.ly, x, y, DrawArt.BRUSHES[this.brushIdx], this.erasing);
         this.lx = x;
         this.ly = y;
         return true;
      }
   }

   private boolean releaseAt() {
      if (!this.drawing) {
         return false;
      } else {
         this.drawing = false;
         DrawArt.canvas.endStroke();
         return true;
      }
   }

   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      return super.mouseClicked(e, doubleClick) || this.pressAt(e.x(), e.y(), e.button());
   }

   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      return this.dragAt(e.x(), e.y()) || super.mouseDragged(e, dx, dy);
   }

   public boolean mouseReleased(MouseButtonEvent e) {
      return this.releaseAt() || super.mouseReleased(e);
   }

   public void extractRenderState(GuiGraphics g, int mouseX, int mouseY, float delta) {
      super.extractRenderState(g, mouseX, mouseY, delta);
      g.centeredText(this.font, this.title, this.width / 2, 8, -1);
      int w = 96 * this.cell;
      int h = 64 * this.cell;
      g.fill(this.ox - 2, this.oy - 2, this.ox + w + 2, this.oy + h + 2, -16777216);
      g.fill(this.ox, this.oy, this.ox + w, this.oy + h, -13944235);
      g.fill(this.ox - 2, this.oy + h, this.ox + w + 2, this.oy + h + 4, -9745877);

      for (int y = 0; y < 64; y++) {
         for (int x = 0; x < 96; x++) {
            if (DrawArt.canvas.get(x, y)) {
               int x0 = this.ox + x * this.cell;
               int y0 = this.oy + y * this.cell;
               g.fill(x0, y0, x0 + this.cell, y0 + this.cell, -1184275);
            }
         }
      }

      int labelEnd = -1000;

      for (DrawArt.Tuft t : DrawArt.findTufts(DrawArt.canvas.px)) {
         int xa = this.ox + t.x0 * this.cell;
         int xb = this.ox + (t.x1 + 1) * this.cell;
         int yt = this.oy + t.top * this.cell - 3;
         int col = t.fraction() >= 0.7F ? -1457046 : (t.fraction() >= 0.35F ? -7350636 : -8408347);
         g.fill(xa, yt, xb, yt + 1, col);
         g.fill(xa, yt, xa + 1, yt + 3, col);
         g.fill(xb - 1, yt, xb, yt + 3, col);
         String lab = t.kind() + " " + t.rows();
         if (xa > labelEnd + 3) {
            g.text(this.font, lab, xa, yt - 10, col);
            labelEnd = xa + this.font.width(lab);
         }
      }

      if (this.inside(mouseX, mouseY)) {
         float rp = Math.max(0.5F, DrawArt.BRUSHES[this.brushIdx] * 0.5F) * this.cell;
         ring(g, mouseX, mouseY, rp, this.erasing ? -39322 : -1);
      }

      int ty = this.oy + h + 10;
      List<String> help = ConfigUi.wrap(this.font, helpText(), this.width - this.ox - 8);

      for (int i = 0; i < help.size(); i++) {
         g.text(this.font, help.get(i), this.ox, ty + i * 10, -6250336);
      }

      if (!DrawArt.status.isEmpty()) {
         List<String> st = ConfigUi.wrap(this.font, DrawArt.status, this.width - this.ox - 8);

         for (int i = 0; i < Math.min(2, st.size()); i++) {
            g.text(this.font, st.get(i), this.ox, ty + help.size() * 10 + 2 + i * 10, -1457046);
         }
      }
   }

   private static void ring(GuiGraphics g, int cx, int cy, float r, int color) {
      float ri = Math.max(0.0F, r - 1.2F);
      int n = (int)Math.ceil(r);

      for (int dy = -n; dy <= n; dy++) {
         float v = dy + 0.5F;
         if (!(v * v > r * r)) {
            int xo = Math.round((float)Math.sqrt(r * r - v * v));
            int y = cy + dy;
            if (v * v >= ri * ri) {
               g.fill(cx - xo, y, cx + xo + 1, y + 1, color);
            } else {
               int xi = Math.round((float)Math.sqrt(ri * ri - v * v));
               g.fill(cx - xo, y, cx - xi + 1, y + 1, color);
               g.fill(cx + xi, y, cx + xo + 1, y + 1, color);
            }
         }
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void removed() {
      DrawArt.saveCanvas();
   }

   public void onClose() {
      Minecraft.getInstance().gui.setScreen(this.parent);
   }
}
