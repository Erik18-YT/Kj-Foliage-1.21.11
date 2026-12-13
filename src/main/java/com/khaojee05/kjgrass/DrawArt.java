package com.khaojee05.kjgrass;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;

public final class DrawArt {
   public static final int CW = 96;
   public static final int CH = 64;
   public static final int[] BRUSHES = new int[]{1, 2, 3, 4, 6, 8, 12};
   private static final int PIX = 4;
   private static final float TONE_STRENGTH = 1.0F;
   private static final float WARM_STRENGTH = 0.55F;
   private static final float[] TONE_COOL = boost(0.9F, 1.03F, 1.11F, 1.0F);
   private static final float[] TONE_MID = new float[]{1.0F, 1.0F, 1.0F};
   private static final float[] TONE_WARM = boost(1.02F, 1.03F, 0.77F, 0.55F);
   private static final float SHADE_FOOT = 0.78F;
   private static final float SHADE_TIP = 1.18F;
   public static final DrawArt.Canvas canvas = new DrawArt.Canvas();
   private static byte[] drawing;
   public static boolean active = false;
   private static int lastToken = 0;
   private static boolean failedForToken = false;
   private static boolean loaded = false;
   private static int[] original;
   public static String status = "";
   private static final String FILE = "grass.png";
   private static final String[] OLD_FILES = new String[]{"tall.png", "medium.png", "short.png"};
   public static final int TUFT_GAP = 3;
   private static final int TUFT_MIN_CELLS = 8;
   private static final float TUFT_FILL = 0.85F;
   private static final float PAPER_BLOCKS = 1.1F;
   private static final float PICK_SIGMA = 0.1F;
   private static final float ASPECT_MAX = 4.0F;
   private static final float ASPECT_MIN = 0.3F;
   public static final int MAX_TUFTS = 8;
   private static volatile DrawArt.Plan plan;
   private static DrawArt.Plan pendingPlan;
   private static final float SOFT_MIN_ROWS = 38.0F;
   private static final float GRAD_FOOT = 0.76F;
   private static final float GRAD_TIP = 1.32F;
   private static int[] preset2Art;
   private static boolean preset2ArtTried;
   private static final int[][] ART_KINDS = new int[][]{{16, 16, 0}, {21, 21, 13}, {23, 23, 14}, {17, 17, 1}, {18, 18, 3}, {19, 19, 6}, {22, 22, 15}};

   private static float[] boost(float r, float g, float b, float strength) {
      float[] t = new float[]{(float)Math.pow(r, strength), (float)Math.pow(g, strength), (float)Math.pow(b, strength)};
      float y = 0.3F * t[0] + 0.59F * t[1] + 0.11F * t[2];
      return new float[]{t[0] / y, t[1] / y, t[2] / y};
   }

   private DrawArt() {
   }

   public static boolean hasDrawing() {
      loadOnce();
      return drawing != null;
   }

   private static Path dir() {
      return KJGrassClient.platform.configDir().resolve("kjgrass_draw");
   }

   private static void writeMask(Path p, byte[] m) throws IOException {
      BufferedImage bi = new BufferedImage(96, 64, 2);

      for (int y = 0; y < 64; y++) {
         for (int x = 0; x < 96; x++) {
            bi.setRGB(x, y, m[y * 96 + x] != 0 ? -1 : 0);
         }
      }

      Files.createDirectories(p.getParent());
      ImageIO.write(bi, "png", p.toFile());
   }

   private static byte[] readMask(Path p) {
      try {
         if (!Files.exists(p)) {
            return null;
         } else {
            BufferedImage bi = ImageIO.read(p.toFile());
            if (bi != null && bi.getWidth() == 96 && bi.getHeight() == 64) {
               byte[] m = new byte[6144];
               boolean any = false;

               for (int y = 0; y < 64; y++) {
                  for (int x = 0; x < 96; x++) {
                     boolean on = (bi.getRGB(x, y) >>> 24 & 0xFF) >= 128;
                     m[y * 96 + x] = (byte)(on ? -1 : 0);
                     any |= on;
                  }
               }

               return any ? m : null;
            } else {
               return null;
            }
         }
      } catch (Throwable var7) {
         KJGrassClient.LOGGER.warn("Draw: could not read {}", p, var7);
         return null;
      }
   }

   private static void setDrawing(byte[] m) {
      drawing = m;
   }

   private static byte[] readCurrentDrawing() {
      byte[] d = readMask(dir().resolve("grass.png"));

      for (int i = 0; d == null && i < OLD_FILES.length; i++) {
         d = readMask(dir().resolve(OLD_FILES[i]));
      }

      GrassConfig cfg = KJGrassClient.config;
      if (d == null && cfg != null && cfg.drawPreset > 0) {
         d = DrawPresets.mask(cfg.drawPreset);
      }

      return d;
   }

   public static void loadOnce() {
      if (!loaded) {
         if (KJGrassClient.config != null) {
            loaded = true;

            try {
               byte[] d = readCurrentDrawing();
               setDrawing(d);
               byte[] cv = readMask(dir().resolve("canvas.png"));
               if (cv != null) {
                  System.arraycopy(cv, 0, canvas.px, 0, cv.length);
               } else if (d != null) {
                  System.arraycopy(d, 0, canvas.px, 0, d.length);
               }
            } catch (Throwable var2) {
               KJGrassClient.LOGGER.warn("Draw: could not load the drawings", var2);
            }
         }
      }
   }

   public static void reloadDrawing() {
      try {
         setDrawing(readCurrentDrawing());
      } catch (Throwable var1) {
         KJGrassClient.LOGGER.warn("Draw: could not read the drawing again", var1);
      }

      failedForToken = false;
   }

   public static String presetToCanvas(int n) {
      byte[] m = DrawPresets.mask(n);
      if (m == null) {
         return "There is no preset " + n + ".";
      } else {
         canvas.beginStroke();
         System.arraycopy(m, 0, canvas.px, 0, m.length);
         canvas.endStroke();
         return "Preset " + n + " is on the canvas: press Apply to make it the grass.";
      }
   }

   public static void saveCanvas() {
      try {
         writeMask(dir().resolve("canvas.png"), canvas.px);
      } catch (Throwable var1) {
         KJGrassClient.LOGGER.warn("Draw: could not save the canvas", var1);
      }
   }

   public static List<DrawArt.Tuft> findTufts(byte[] m) {
      ArrayList<DrawArt.Tuft> out = new ArrayList<>();
      if (m == null) {
         return out;
      } else {
         boolean[] col = new boolean[96];

         for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 96; x++) {
               if (m[y * 96 + x] != 0) {
                  col[x] = true;
               }
            }
         }

         int xx = 0;

         while (xx < 96) {
            if (!col[xx]) {
               xx++;
            } else {
               int e = xx;

               for (int j = xx + 1; j < 96; j++) {
                  if (col[j]) {
                     e = j;
                  } else if (j - e >= 3) {
                     break;
                  }
               }

               int top = 64;
               int bottom = -1;
               int cells = 0;

               for (int yy = 0; yy < 64; yy++) {
                  for (int xxx = xx; xxx <= e; xxx++) {
                     if (m[yy * 96 + xxx] != 0) {
                        top = Math.min(top, yy);
                        bottom = Math.max(bottom, yy);
                        cells++;
                     }
                  }
               }

               if (cells >= 8) {
                  out.add(new DrawArt.Tuft(xx, e, top, bottom, cells));
               }

               xx = e + 1;
            }
         }

         if (out.isEmpty()) {
            int x0 = 96;
            int x1 = -1;
            int top = 64;
            int bottom = -1;
            int cells = 0;

            for (int yy = 0; yy < 64; yy++) {
               for (int xxxx = 0; xxxx < 96; xxxx++) {
                  if (m[yy * 96 + xxxx] != 0) {
                     x0 = Math.min(x0, xxxx);
                     x1 = Math.max(x1, xxxx);
                     top = Math.min(top, yy);
                     bottom = Math.max(bottom, yy);
                     cells++;
                  }
               }
            }

            if (cells > 0) {
               out.add(new DrawArt.Tuft(x0, x1, top, bottom, cells));
            }
         }

         return out;
      }
   }

   static List<DrawArt.Tuft> tuftsForGame(byte[] m) {
      ArrayList<DrawArt.Tuft> all = new ArrayList<>(findTufts(m));
      all.sort((a, b) -> a.rows() != b.rows() ? Integer.compare(a.rows(), b.rows()) : Integer.compare(a.x0, b.x0));
      if (all.size() <= 8) {
         return all;
      } else {
         ArrayList<DrawArt.Tuft> keep = new ArrayList<>();

         for (int i = 0; i < 8; i++) {
            keep.add(all.get(Math.round(i * (all.size() - 1) / 7.0F)));
         }

         return keep;
      }
   }

   static int pickVariant(float ph, float u, int fallback) {
      DrawArt.Plan p = plan;
      if (p != null && p.f.length >= 2) {
         float want = Math.max(0.05F, Math.min(1.0F, ph * 0.85F / 1.1F));
         int n = p.f.length;
         float dmin = Float.MAX_VALUE;

         for (int i = 0; i < n; i++) {
            dmin = Math.min(dmin, Math.abs(p.f[i] - want));
         }

         float inv = 49.999996F;
         float sum = 0.0F;

         for (int i = 0; i < n; i++) {
            float d = Math.abs(p.f[i] - want);
            sum += (float)Math.exp(-(d * d - dmin * dmin) * inv);
         }

         float r = Math.max(0.0F, Math.min(0.9999F, u)) * sum;
         int t = n - 1;

         for (int i = 0; i < n; i++) {
            float d = Math.abs(p.f[i] - want);
            r -= (float)Math.exp(-(d * d - dmin * dmin) * inv);
            if (r < 0.0F) {
               t = i;
               break;
            }
         }

         int[] vs = p.variantsOf[t];
         float u2 = u * 61.37F + 0.137F;
         u2 -= (float)Math.floor(u2);
         return vs[Math.min(vs.length - 1, (int)(u2 * vs.length))];
      } else {
         return fallback;
      }
   }

   static boolean ownProportions() {
      DrawArt.Plan p = plan;
      return p != null && p.f.length > 1;
   }

   static float aspectOf(int variant, float fallback) {
      DrawArt.Plan p = plan;
      return p != null && variant >= 0 && variant < p.aspect.length ? p.aspect[variant] : fallback;
   }

   public static String tuftInfo(byte[] m) {
      List<DrawArt.Tuft> ts = findTufts(m);
      if (ts.isEmpty()) {
         return "";
      } else {
         StringBuilder sb = new StringBuilder();
         sb.append(ts.size()).append(ts.size() == 1 ? " tuft: " : " tufts: ");

         for (int i = 0; i < ts.size(); i++) {
            sb.append(i == 0 ? "" : ", ").append(ts.get(i).kind()).append(' ').append(ts.get(i).rows());
         }

         sb.append(" rows");
         if (ts.size() > 8) {
            sb.append(" (only ").append(8).append(" are used)");
         }

         return sb.toString();
      }
   }

   private static byte[] tuftMask(byte[] m, DrawArt.Tuft t) {
      byte[] o = new byte[6144];
      int sx = Math.round(47.5F - (t.x0 + t.x1) * 0.5F);
      int dy = 63 - t.bottom;

      for (int y = t.top; y <= t.bottom; y++) {
         for (int x = t.x0; x <= t.x1; x++) {
            if (m[y * 96 + x] != 0) {
               int nx = x + sx;
               int ny = y + dy;
               if (nx >= 0 && nx < 96 && ny >= 0 && ny < 64) {
                  o[ny * 96 + nx] = -1;
               }
            }
         }
      }

      return o;
   }

   private static int blockFor(float[] fr) {
      return Math.max(1, Math.min(4, Math.round(4.0F * fr[3] / 64.0F)));
   }

   private static float[] frameOf(DrawArt.Tuft t) {
      int ht = Math.max(6, Math.min(64, (int)Math.ceil(t.rows() / 0.85F)));
      int wt = Math.min(96, t.width() + 14);
      if (wt > 4.0F * ht) {
         ht = Math.min(64, (int)Math.ceil(wt / 4.0F));
      }

      if (wt < 0.3F * ht) {
         wt = Math.min(96, (int)Math.ceil(ht * 0.3F));
      }

      return new float[]{(96 - wt) * 0.5F, 64 - ht, wt, ht};
   }

   private static float smooth(float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      return t * t * (3.0F - 2.0F * t);
   }

   private static float[] alphaOf(byte[] m) {
      float[] a = new float[6144];
      float[] t = new float[6144];

      for (int y = 0; y < 64; y++) {
         for (int x = 0; x < 96; x++) {
            float s = 0.0F;

            for (int dy = -1; dy <= 1; dy++) {
               for (int dx = -1; dx <= 1; dx++) {
                  int xx = Math.max(0, Math.min(95, x + dx));
                  int yy = Math.max(0, Math.min(63, y + dy));
                  s += (m[yy * 96 + xx] != 0 ? 1.0F : 0.0F) * (dx == 0 ? 2 : 1) * (dy == 0 ? 2 : 1);
               }
            }

            t[y * 96 + x] = s / 16.0F;
         }
      }

      for (int i = 0; i < a.length; i++) {
         a[i] = smooth((t[i] - 0.25F) / 0.5F);
      }

      return a;
   }

   private static float[] hardAlpha(byte[] m) {
      float[] a = new float[6144];

      for (int i = 0; i < a.length; i++) {
         a[i] = m[i] != 0 ? 1.0F : 0.0F;
      }

      return a;
   }

   private static float[] heightLight(float[] A) {
      return heightLight(A, 96, 64);
   }

   private static float[] heightLight(float[] A, int w, int h) {
      int top = h;
      int bottom = -1;

      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            if (A[y * w + x] >= 0.5F) {
               top = Math.min(top, y);
               bottom = Math.max(bottom, y);
               break;
            }
         }
      }

      if (bottom < 0) {
         top = 0;
         bottom = h - 1;
      }

      int n = bottom - top + 1;
      float[] s = new float[w * h];

      for (int y = 0; y < h; y++) {
         float t = Math.max(0.0F, Math.min(1.0F, (bottom - y + 0.5F) / n));
         float v = 0.76F + 0.56000006F * smooth(t);

         for (int xx = 0; xx < w; xx++) {
            s[y * w + xx] = v;
         }
      }

      return s;
   }

   private static float bil(float[] a, float x, float y) {
      return bil(a, x, y, 96, 64);
   }

   private static float bil(float[] a, float x, float y, int w, int h) {
      if (!(x < 0.0F) && !(y < 0.0F) && !(x > w - 1) && !(y > h - 1)) {
         int x0 = (int)x;
         int y0 = (int)y;
         int x1 = Math.min(w - 1, x0 + 1);
         int y1 = Math.min(h - 1, y0 + 1);
         float fx = x - x0;
         float fy = y - y0;
         return (a[y0 * w + x0] * (1.0F - fx) + a[y0 * w + x1] * fx) * (1.0F - fy) + (a[y1 * w + x0] * (1.0F - fx) + a[y1 * w + x1] * fx) * fy;
      } else {
         int xi = Math.round(x);
         int yi = Math.round(y);
         return xi >= 0 && yi >= 0 && xi < w && yi < h ? a[yi * w + xi] : 0.0F;
      }
   }

   private static void layer(float[] A, float[] a0, float dx, float scale) {
      layer(A, a0, dx, scale, 96, 64);
   }

   private static void layer(float[] A, float[] a0, float dx, float scale, int w, int h) {
      float cx = (w - 1) * 0.5F;

      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            float sx = cx + (x - cx - dx) / scale;
            float sy = h - 1 + (y - (h - 1)) / scale;
            float a = bil(a0, sx, sy, w, h);
            if (!(a <= 0.0F)) {
               int i = y * w + x;
               A[i] = a + A[i] * (1.0F - a);
            }
         }
      }
   }

   private static float[][] variantSheet(byte[] m, int v, boolean dense, boolean pixel, int blk, boolean soft) {
      float[] a0 = soft ? alphaOf(m) : hardAlpha(m);
      float[] A = new float[6144];
      if (dense) {
         layer(A, a0, (v * 7 + 3) % 11 - 5, 0.8F + 0.04F * (v >> 1 & 3));
      }

      layer(A, a0, v * 5 % 7 - 3, 0.94F + 0.04F * ((v >> 1) % 3));
      float[][] out = new float[][]{heightLight(A), A};
      if (pixel) {
         pixelate(out, blk);
      }

      return out;
   }

   private static float[][] variantSheetHi(float[] hiTuft, int v, boolean dense) {
      int k = 6;
      int w = 576;
      int h = 384;
      float[] A = new float[221184];
      layer(A, hiTuft, (v * 5 % 7 - 3) * 6, 0.94F + 0.04F * ((v >> 1) % 3), 576, 384);
      return new float[][]{heightLight(A, 576, 384), A};
   }

   private static float[] tuftMaskHi(float[] hi, DrawArt.Tuft t) {
      int k = 6;
      int w = 576;
      int h = 384;
      float[] o = new float[221184];
      int sx = Math.round(47.5F - (t.x0 + t.x1) * 0.5F) * 6;
      int dy = (63 - t.bottom) * 6;
      int xa = Math.max(0, (t.x0 - 1) * 6);
      int xb = Math.min(576, (t.x1 + 2) * 6);
      int ya = Math.max(0, (t.top - 1) * 6);
      int yb = Math.min(384, (t.bottom + 2) * 6);

      for (int y = ya; y < yb; y++) {
         for (int x = xa; x < xb; x++) {
            float a = hi[y * 576 + x];
            if (!(a <= 0.0F)) {
               int nx = x + sx;
               int ny = y + dy;
               if (nx >= 0 && nx < 576 && ny >= 0 && ny < 384) {
                  o[ny * 576 + nx] = Math.min(1.0F, a * 1.2F);
               }
            }
         }
      }

      return o;
   }

   private static void pixelate(float[][] sh, int blk) {
      int by = 0;

      while (by < 64) {
         for (int bx = 0; bx < 96; bx += blk) {
            double sa = 0.0;
            double ss = 0.0;
            int n = 0;

            for (int yy = by; yy < Math.min(64, by + blk); yy++) {
               for (int xx = bx; xx < Math.min(96, bx + blk); xx++) {
                  int i = yy * 96 + xx;
                  float a = sh[1][i];
                  sa += a;
                  ss += sh[0][i] * a;
                  n++;
               }
            }

            boolean solid = sa / n >= 0.4;
            float shade = sa > 1.0E-6 ? (float)(ss / sa) : 1.0F;
            shade = Math.round(shade / 0.12F) * 0.12F;

            for (int yy = by; yy < Math.min(64, by + blk); yy++) {
               for (int xx = bx; xx < Math.min(96, bx + blk); xx++) {
                  int i = yy * 96 + xx;
                  sh[0][i] = shade;
                  sh[1][i] = solid ? 1.0F : 0.0F;
               }
            }
         }

         by += blk;
      }
   }

   private static float[][] resizeFrame(float[][] sheet, float[] fr, int dw, int dh) {
      return resizeFrame(sheet, fr, dw, dh, 96, 64);
   }

   private static float[][] resizeFrame(float[][] sheet, float[] fr, int dw, int dh, int w, int h) {
      float[] a = sheet[1];
      float[] ps = new float[a.length];

      for (int i = 0; i < ps.length; i++) {
         ps[i] = sheet[0][i] * a[i];
      }

      float sx = fr[2] / dw;
      float sy = fr[3] / dh;
      float k = (float)Math.min(4.0, Math.sqrt(Math.max(1.0F, 1.0F / sx) * Math.max(1.0F, 1.0F / sy)));
      int nx = Math.max(1, (int)Math.ceil(sx));
      int ny = Math.max(1, (int)Math.ceil(sy));
      float[] sh = new float[dw * dh];
      float[] al = new float[dw * dh];

      for (int j = 0; j < dh; j++) {
         for (int i = 0; i < dw; i++) {
            double sa = 0.0;
            double sp = 0.0;

            for (int b = 0; b < ny; b++) {
               float v = fr[1] + (j + (b + 0.5F) / ny) * sy - 0.5F;

               for (int c = 0; c < nx; c++) {
                  float u = fr[0] + (i + (c + 0.5F) / nx) * sx - 0.5F;
                  sa += bil(a, u, v, w, h);
                  sp += bil(ps, u, v, w, h);
               }
            }

            float av = (float)(sa / (nx * ny));
            if (k > 1.1F) {
               av = smooth((av - 0.5F) * k + 0.5F);
            }

            al[j * dw + i] = av;
            sh[j * dw + i] = sa > 1.0E-6 ? (float)(sp / sa) : 1.0F;
         }
      }

      return new float[][]{sh, al};
   }

   static float[] toneAt(float shade) {
      float t = Math.max(0.0F, Math.min(1.0F, (shade - 0.78F) / 0.39999998F));
      float[] a;
      float[] b;
      float u;
      if (t < 0.5F) {
         a = TONE_COOL;
         b = TONE_MID;
         u = smooth(t / 0.5F);
      } else {
         a = TONE_MID;
         b = TONE_WARM;
         u = smooth((t - 0.5F) / 0.5F);
      }

      return new float[]{a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u, a[2] + (b[2] - a[2]) * u};
   }

   private static int[] original() throws IOException {
      if (original == null) {
         try (InputStream in = DrawArt.class.getResourceAsStream("/assets/kjgrass/textures/tuft_atlas.png")) {
            if (in == null) {
               throw new IOException("tuft_atlas.png is not in the mod");
            }

            BufferedImage bi = ImageIO.read(in);
            if (bi == null || bi.getWidth() != 1024 || bi.getHeight() != 3696) {
               throw new IOException("tuft_atlas.png has an unexpected size");
            }

            original = bi.getRGB(0, 0, 1024, 3696, null, 0, 1024);
         }
      }

      return original;
   }

   private static synchronized int[] preset2Art() {
      if (!preset2ArtTried) {
         preset2ArtTried = true;

         try (InputStream in = DrawArt.class.getResourceAsStream("/assets/kjgrass/draw/preset2_art.png")) {
            if (in != null) {
               BufferedImage bi = ImageIO.read(in);
               if (bi != null && bi.getWidth() == 1024 && bi.getHeight() == 3696) {
                  preset2Art = bi.getRGB(0, 0, 1024, 3696, null, 0, 1024);
               } else {
                  KJGrassClient.LOGGER.warn("Draw: preset2_art.png has an unexpected size: Preset 2 is made from its cells");
               }
            }
         } catch (Throwable var5) {
            KJGrassClient.LOGGER.warn("Draw: could not read preset2_art.png: Preset 2 is made from its cells", var5);
         }
      }

      return preset2Art;
   }

   private static void paintArt(int[] out, int[] art, boolean pixel) {
      for (int[] k : ART_KINDS) {
         for (int v = 0; v < 8; v++) {
            int[] d = TuftData.PX[TuftData.region(v, k[0])];
            int[] s = TuftData.PX[TuftData.region(v, pixel ? k[2] : k[1])];

            for (int y = 0; y < d[3]; y++) {
               int sy = Math.min(s[3] - 1, y * s[3] / d[3]);

               for (int x = 0; x < d[2]; x++) {
                  int sx = Math.min(s[2] - 1, x * s[2] / d[2]);
                  out[(d[1] + y) * 1024 + d[0] + x] = art[(s[1] + sy) * 1024 + s[0] + sx];
               }
            }
         }
      }
   }

   private static double meanShade(int[] sprite, int kind, int v0, int nv) {
      double s = 0.0;
      long n = 0L;

      for (int v = v0; v < v0 + nv; v++) {
         int[] r = TuftData.PX[TuftData.region(v, kind)];

         for (int y = r[1]; y < r[1] + r[3]; y++) {
            for (int x = r[0]; x < r[0] + r[2]; x++) {
               int p = sprite[y * 1024 + x];
               if ((p >>> 24 & 0xFF) >= 128) {
                  s += (0.3 * (p >> 16 & 0xFF) + 0.59 * (p >> 8 & 0xFF) + 0.11 * (p & 0xFF)) / 255.0 * 1.45F;
                  n++;
               }
            }
         }
      }

      return n > 0L ? s / n : 0.8;
   }

   public static int[] buildSprite(boolean dense, boolean pixel) throws IOException {
      int[] base = original();
      int[] out = (int[])base.clone();
      byte[] m = drawing;
      pendingPlan = null;
      if (m != null) {
         if (DrawPresets.isPreset(m, 2)) {
            int[] art = preset2Art();
            if (art != null) {
               paintArt(out, art, pixel);
               return out;
            }
         }

         List<DrawArt.Tuft> ts = tuftsForGame(m);
         int nt = ts.size();
         if (nt == 0) {
            return out;
         }

         int[] kinds = new int[]{16, 21, 23, 17, 18, 19, 20, 22};
         int v0 = 0;
         int nv = 8;
         int[] tuftOf = new int[8];
         byte[][] tm = new byte[nt][];
         float[][] fr = new float[nt][];
         float[] hiAll = pixel ? null : DrawPresets.hiAlphaFor(m, 2);
         float[][] tmHi = hiAll != null ? new float[nt][] : null;

         for (int t = 0; t < nt; t++) {
            tm[t] = tuftMask(m, ts.get(t));
            fr[t] = frameOf(ts.get(t));
            if (tmHi != null) {
               tmHi[t] = tuftMaskHi(hiAll, ts.get(t));
            }
         }

         int hk = hiAll != null ? 6 : 1;
         float[][][] sheets = new float[8][][];
         float[] aspect = new float[8];

         for (int i = 0; i < 8; i++) {
            tuftOf[i] = Math.min(nt - 1, i * nt / 8);
            sheets[i] = tmHi != null
               ? variantSheetHi(tmHi[tuftOf[i]], 0 + i, dense)
               : variantSheet(tm[tuftOf[i]], 0 + i, dense, pixel, blockFor(fr[tuftOf[i]]), fr[tuftOf[i]][3] >= 38.0F);
            aspect[i] = fr[tuftOf[i]][2] / fr[tuftOf[i]][3];
         }

         float[] fh = new float[nt];
         int[][] variantsOf = new int[nt][];

         for (int tx = 0; tx < nt; tx++) {
            fh[tx] = ts.get(tx).fraction();
            int cnt = 0;

            for (int i = 0; i < 8; i++) {
               cnt += tuftOf[i] == tx ? 1 : 0;
            }

            variantsOf[tx] = new int[Math.max(1, cnt)];
            int k = 0;

            for (int i = 0; i < 8; i++) {
               if (tuftOf[i] == tx) {
                  variantsOf[tx][k++] = 0 + i;
               }
            }

            if (cnt == 0) {
               variantsOf[tx][0] = Math.min(7, tx * 8 / nt);
            }
         }

         pendingPlan = new DrawArt.Plan(fh, variantsOf, aspect);

         for (int kind : kinds) {
            int[] r0 = TuftData.PX[TuftData.region(0, kind)];
            float[][][] rs = new float[8][][];
            double mine = 0.0;
            long n = 0L;

            for (int ix = 0; ix < 8; ix++) {
               float[] f0 = fr[tuftOf[ix]];
               rs[ix] = tmHi != null
                  ? resizeFrame(sheets[ix], new float[]{f0[0] * hk, f0[1] * hk, f0[2] * hk, f0[3] * hk}, r0[2], r0[3], 96 * hk, 64 * hk)
                  : resizeFrame(sheets[ix], f0, r0[2], r0[3]);
               if (pixel) {
                  for (int j = 0; j < rs[ix][1].length; j++) {
                     rs[ix][1][j] = rs[ix][1][j] >= 0.5F ? 1.0F : 0.0F;
                  }
               }

               for (int j = 0; j < rs[ix][0].length; j++) {
                  if (rs[ix][1][j] >= 0.5F) {
                     mine += rs[ix][0][j];
                     n++;
                  }
               }
            }

            if (n != 0L) {
               float k = (float)(meanShade(base, kind, 0, 8) / (mine / n));

               for (int ix = 0; ix < 8; ix++) {
                  int[] r = TuftData.PX[TuftData.region(0 + ix, kind)];

                  for (int y = 0; y < r[3]; y++) {
                     for (int x = 0; x < r[2]; x++) {
                        int idx = y * r[2] + x;
                        float a = rs[ix][1][idx];
                        int ai = Math.max(0, Math.min(255, Math.round(a * 255.0F)));
                        float gf = rs[ix][0][idx] * k / 1.45F;
                        int rr;
                        int gg;
                        int bb;
                        if (ai < 2) {
                           bb = 128;
                           gg = 128;
                           rr = 128;
                        } else {
                           float[] tn = toneAt(rs[ix][0][idx]);
                           rr = Math.max(0, Math.min(255, Math.round(gf * tn[0] * 255.0F)));
                           gg = Math.max(0, Math.min(255, Math.round(gf * tn[1] * 255.0F)));
                           bb = Math.max(0, Math.min(255, Math.round(gf * tn[2] * 255.0F)));
                        }

                        out[(r[1] + y) * 1024 + r[0] + x] = ai << 24 | rr << 16 | gg << 8 | bb;
                     }
                  }
               }
            }
         }
      }

      return out;
   }

   public static boolean wanted() {
      GrassConfig cfg = KJGrassClient.config;
      return cfg != null && cfg.drawStyle && !cfg.pixelStyle;
   }

   public static String assign(boolean dense, boolean pixel) {
      loadOnce();
      if (canvas.isEmpty()) {
         return "The canvas is empty: draw a tuft of grass first (blades standing on the bottom edge).";
      } else {
         setDrawing((byte[])canvas.px.clone());

         try {
            writeMask(dir().resolve("grass.png"), drawing);

            for (String f : OLD_FILES) {
               Files.deleteIfExists(dir().resolve(f));
            }
         } catch (Throwable var6) {
            KJGrassClient.LOGGER.warn("Draw: could not save {}", "grass.png", var6);
         }

         saveCanvas();
         KJGrassClient.LOGGER.info("Draw: Apply: the drawing is the grass now");
         GrassConfig cfg = KJGrassClient.config;
         cfg.pixelStyle = false;
         cfg.drawStyle = true;
         cfg.drawDense = dense;
         cfg.drawPixel = pixel;
         cfg.save();
         failedForToken = false;
         boolean ok = applyToGame();
         KJGrassClient.manager.markAllDirty();
         String info = tuftInfo(drawing);
         return ok
            ? "Applied: the grass now uses your drawing (" + (info.isEmpty() ? "Draw style" : info) + ")."
            : "Could not put the drawing into the game's texture (see logs/latest.log). The game's own grass is unchanged.";
      }
   }

   public static void restyle(boolean dense, boolean pixel) {
      GrassConfig cfg = KJGrassClient.config;
      cfg.drawDense = dense;
      cfg.drawPixel = pixel;
      cfg.save();
      loadOnce();
      if (wanted()) {
         failedForToken = false;
         if (hasDrawing()) {
            applyToGame();
         }

         KJGrassClient.manager.markAllDirty();
      }
   }

   public static String remove() {
      loadOnce();
      setDrawing(null);
      GrassConfig cfg = KJGrassClient.config;
      cfg.drawPreset = 0;
      cfg.drawStyle = false;
      cfg.pixelStyle = false;
      cfg.save();

      try {
         Files.deleteIfExists(dir().resolve("grass.png"));

         for (String f : OLD_FILES) {
            Files.deleteIfExists(dir().resolve(f));
         }
      } catch (Throwable var5) {
         KJGrassClient.LOGGER.warn("Draw: could not delete the drawing", var5);
      }

      failedForToken = false;
      KJGrassClient.LOGGER.info("Draw: removed the drawing");
      tick();
      KJGrassClient.manager.markAllDirty();
      return "Removed: the grass is the normal Stylized grass again (the game reloads its resources once, like F3+T). Preset 1 / 2 and Apply bring a drawing back.";
   }

   public static boolean applyToGame() {
      try {
         loadOnce();
         int[] sprite = buildSprite(KJGrassClient.config.drawDense, KJGrassClient.config.drawPixel);
         boolean ok = DrawUpload.upload(sprite, 1024, 3696);
         plan = ok ? pendingPlan : null;
         active = ok;
         lastToken = DrawUpload.token();
         failedForToken = !ok;
         KJGrassClient.LOGGER
            .info(
               "Draw: the drawing is {} the game's atlas (dense {}; look {})",
               new Object[]{ok ? "now in" : "NOT put into", KJGrassClient.config.drawDense, KJGrassClient.config.drawPixel ? "Pixel" : "Stylized"}
            );
         return ok;
      } catch (Throwable var2) {
         KJGrassClient.LOGGER.warn("Draw: could not apply the drawings", var2);
         plan = null;
         failedForToken = true;
         lastToken = DrawUpload.token();
         return false;
      }
   }

   private static void revertGame() {
      active = false;
      plan = null;

      try {
         DrawUpload.reloadResources();
         KJGrassClient.LOGGER.info("Draw: left the Draw style: the game builds its atlas again itself (one resource reload, like F3+T)");
      } catch (Throwable var1) {
         KJGrassClient.LOGGER.warn("Draw: could not reload the resources (F3+T does the same by hand)", var1);
      }
   }

   public static void tick() {
      try {
         int tok = DrawUpload.token();
         if (tok == 0) {
            return;
         }

         if (wanted() && hasDrawing()) {
            if (tok != lastToken) {
               failedForToken = false;
               active = false;
               plan = null;
            }

            if (!active && !failedForToken) {
               applyToGame();
            }
         } else {
            if (tok != lastToken) {
               active = false;
               plan = null;
               lastToken = tok;
            }

            if (active) {
               revertGame();
            }
         }
      } catch (Throwable var1) {
         KJGrassClient.LOGGER.warn("Draw: tick failed", var1);
      }
   }

   public static final class Canvas {
      public final byte[] px = new byte[6144];
      private final ArrayDeque<byte[]> undo = new ArrayDeque<>();

      public boolean get(int x, int y) {
         return x >= 0 && y >= 0 && x < 96 && y < 64 && this.px[y * 96 + x] != 0;
      }

      public void beginStroke() {
         this.undo.addLast((byte[])this.px.clone());

         while (this.undo.size() > 40) {
            this.undo.removeFirst();
         }
      }

      public void endStroke() {
         if (!this.undo.isEmpty() && Arrays.equals(this.undo.peekLast(), this.px)) {
            this.undo.removeLast();
         }
      }

      public void dab(float cx, float cy, float diameter, boolean erase) {
         float r = Math.max(0.5F, diameter * 0.5F);
         int x0 = (int)Math.floor(cx - r);
         int x1 = (int)Math.ceil(cx + r);
         int y0 = (int)Math.floor(cy - r);
         int y1 = (int)Math.ceil(cy + r);

         for (int y = Math.max(0, y0); y <= Math.min(63, y1); y++) {
            for (int x = Math.max(0, x0); x <= Math.min(95, x1); x++) {
               float dx = x + 0.5F - cx;
               float dy = y + 0.5F - cy;
               if (dx * dx + dy * dy <= r * r || diameter <= 1.5F && x == (int)Math.floor(cx) && y == (int)Math.floor(cy)) {
                  this.px[y * 96 + x] = (byte)(erase ? 0 : -1);
               }
            }
         }
      }

      public void line(float x0, float y0, float x1, float y1, float diameter, boolean erase) {
         float len = (float)Math.hypot(x1 - x0, y1 - y0);
         int n = Math.max(1, (int)Math.ceil(len / 0.5F));

         for (int i = 0; i <= n; i++) {
            float t = (float)i / n;
            this.dab(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, diameter, erase);
         }
      }

      public boolean undo() {
         if (this.undo.isEmpty()) {
            return false;
         } else {
            System.arraycopy(this.undo.removeLast(), 0, this.px, 0, this.px.length);
            return true;
         }
      }

      public void clear() {
         this.beginStroke();
         Arrays.fill(this.px, (byte)0);
         this.endStroke();
      }

      public boolean isEmpty() {
         for (byte b : this.px) {
            if (b != 0) {
               return false;
            }
         }

         return true;
      }
   }

   private static final class Plan {
      final float[] f;
      final int[][] variantsOf;
      final float[] aspect;

      Plan(float[] f, int[][] variantsOf, float[] aspect) {
         this.f = f;
         this.variantsOf = variantsOf;
         this.aspect = aspect;
      }
   }

   public static final class Tuft {
      public final int x0;
      public final int x1;
      public final int top;
      public final int bottom;
      public final int cells;

      Tuft(int x0, int x1, int top, int bottom, int cells) {
         this.x0 = x0;
         this.x1 = x1;
         this.top = top;
         this.bottom = bottom;
         this.cells = cells;
      }

      public int rows() {
         return this.bottom - this.top + 1;
      }

      public int width() {
         return this.x1 - this.x0 + 1;
      }

      public float fraction() {
         return this.rows() / 64.0F;
      }

      public String kind() {
         float f = this.fraction();
         return f >= 0.7F ? "tall" : (f >= 0.35F ? "medium" : "short");
      }
   }
}
