package com.khaojee05.kjgrass;

import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.awt.image.Raster;
import java.io.InputStream;
import java.util.Locale;
import java.util.Optional;
import javax.imageio.ImageIO;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

final class PackTint {
   private static final float VANILLA = 0.5709804F;
   private static final float MIN = 0.55F;
   private static final float MAX = 1.6F;
   private static final float VAN_ROOT = 0.92719775F;
   private static final float VAN_TIP = 1.1538461F;
   static volatile float rootR = 1.0F;
   static volatile float rootG = 1.0F;
   static volatile float rootB = 1.0F;
   static volatile float tipR = 1.0F;
   static volatile float tipG = 1.0F;
   static volatile float tipB = 1.0F;
   static volatile float fr = 1.0F;
   static volatile float fg = 1.0F;
   static volatile float fb = 1.0F;
   private static volatile String state = "not read";

   static String state() {
      return state;
   }

   static void reload(ResourceManager rm) {
      fr = 1.0F;
      fg = 1.0F;
      fb = 1.0F;
      tipB = 1.0F;
      tipG = 1.0F;
      tipR = 1.0F;
      rootB = 1.0F;
      rootG = 1.0F;
      rootR = 1.0F;

      try {
         Optional<Resource> res = rm.getResource(Identifier.fromNamespaceAndPath("minecraft", "textures/block/short_grass.png"));
         if (res.isEmpty()) {
            state = "no short_grass texture";
            return;
         }

         BufferedImage img;
         try (InputStream in = res.get().open()) {
            img = ImageIO.read(in);
         }

         if (img == null) {
            state = "texture not readable";
            return;
         }

         double[] avg = average(img);
         if (avg == null) {
            state = "texture almost empty";
            return;
         }

         rootR = clamp((float)(avg[3] / avg[0]) / 0.92719775F);
         rootG = clamp((float)(avg[4] / avg[1]) / 0.92719775F);
         rootB = clamp((float)(avg[5] / avg[2]) / 0.92719775F);
         tipR = clamp((float)(avg[6] / avg[0]) / 1.1538461F);
         tipG = clamp((float)(avg[7] / avg[1]) / 1.1538461F);
         tipB = clamp((float)(avg[8] / avg[2]) / 1.1538461F);
         fr = clamp((float)(avg[0] / 255.0) / 0.5709804F);
         fg = clamp((float)(avg[1] / 255.0) / 0.5709804F);
         fb = clamp((float)(avg[2] / 255.0) / 0.5709804F);
         state = String.format(Locale.ROOT, "x%.2f %.2f %.2f, root x%.2f %.2f %.2f, tip x%.2f %.2f %.2f", fr, fg, fb, rootR, rootG, rootB, tipR, tipG, tipB);
      } catch (Throwable var8) {
         state = "error: " + var8;
         KJGrassClient.LOGGER.warn("Could not read the grass texture of the resource pack", var8);
      }
   }

   private static float clamp(float v) {
      return Math.max(0.55F, Math.min(1.6F, v));
   }

   private static double[] average(BufferedImage img) {
      int w = img.getWidth();
      int h = Math.min(img.getHeight(), w);
      boolean gray = img.getColorModel().getNumColorComponents() == 1 && !(img.getColorModel() instanceof IndexColorModel);
      Raster raster = img.getRaster();
      boolean hasAlpha = img.getColorModel().hasAlpha();
      double[] sum = new double[9];
      long[] cnt = new long[3];
      int third = Math.max(1, h / 3);

      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            double r;
            double g;
            double b;
            double a;
            if (gray) {
               int bits = Math.max(1, img.getColorModel().getComponentSize(0));
               double v = raster.getSample(x, y, 0) * 255.0 / ((1L << bits) - 1L);
               r = v;
               g = v;
               b = v;
               a = hasAlpha ? raster.getSample(x, y, 1) * 255.0 / ((1L << Math.max(1, img.getColorModel().getComponentSize(1))) - 1L) : 255.0;
            } else {
               int argb = img.getRGB(x, y);
               a = argb >>> 24 & 0xFF;
               r = argb >> 16 & 0xFF;
               g = argb >> 8 & 0xFF;
               b = argb & 0xFF;
            }

            if (!(a < 128.0)) {
               sum[0] += r;
               sum[1] += g;
               sum[2] += b;
               cnt[0]++;
               if (y >= h - third) {
                  sum[3] += r;
                  sum[4] += g;
                  sum[5] += b;
                  cnt[1]++;
               } else if (y < third) {
                  sum[6] += r;
                  sum[7] += g;
                  sum[8] += b;
                  cnt[2]++;
               }
            }
         }
      }

      if (cnt[0] < 8L) {
         return null;
      } else {
         double[] out = new double[9];

         for (int c = 0; c < 3; c++) {
            out[c] = sum[c] / cnt[0];
            out[3 + c] = cnt[1] >= 4L ? sum[3 + c] / cnt[1] : out[c];
            out[6 + c] = cnt[2] >= 4L ? sum[6 + c] / cnt[2] : out[c];
         }

         return out;
      }
   }

   static int apply(int rgb, boolean on) {
      if (!on) {
         return rgb;
      } else {
         int r = Math.min(255, Math.round((rgb >> 16 & 0xFF) * fr));
         int g = Math.min(255, Math.round((rgb >> 8 & 0xFF) * fg));
         int b = Math.min(255, Math.round((rgb & 0xFF) * fb));
         return r << 16 | g << 8 | b;
      }
   }

   static float gradR(float f) {
      return rootR + (tipR - rootR) * f;
   }

   static float gradG(float f) {
      return rootG + (tipG - rootG) * f;
   }

   static float gradB(float f) {
      return rootB + (tipB - rootB) * f;
   }

   private PackTint() {
   }
}
