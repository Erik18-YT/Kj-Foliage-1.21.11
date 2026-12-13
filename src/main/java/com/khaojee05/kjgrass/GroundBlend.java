package com.khaojee05.kjgrass;

import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.awt.image.Raster;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3fc;

final class GroundBlend {
   private static final float MIN = 0.5F;
   private static final float MAX = 1.7F;
   private static final float CHROMA = 0.65F;
   private static final float GAIN = 1.6F;
   private static final float WARM = 1.0F;
   private static final float TARGET_SD = 0.26F;
   private static final float GAIN_MAX = 3.4F;
   private static final GroundBlend.Tex NONE = new GroundBlend.Tex(0, 0, null, null, null, 1.0F, 1.0F, 1.0F);
   private static final ConcurrentHashMap<Object, GroundBlend.Tex> TEX = new ConcurrentHashMap<>();
   private static final ConcurrentHashMap<Object, GroundBlend.Tex> TEXV = new ConcurrentHashMap<>();
   private static volatile String state = "not used";
   private static volatile boolean warned = false;
   private static final float LEVEL_CHROMA = 0.5F;
   private static final float LEVEL_MIN = 0.35F;
   private static final float LEVEL_MAX = 1.4F;

   static String state() {
      return state;
   }

   static void reload() {
      TEX.clear();
      TEXV.clear();
      state = "not used";
      warned = false;
   }

   static boolean faceOf(BlockState st, BlockPos pos, GroundBlend.Face out) {
      try {
         BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(st);
         if (model == null) {
            return false;
         } else {
            RandomSource rnd = RandomSource.create(st.getSeed(pos));
            List<BlockStateModelPart> parts = new ArrayList<>();
            model.collectParts(rnd, parts);
            BakedQuad q = null;

            for (BlockStateModelPart part : parts) {
               List<BakedQuad> quads = part.getQuads(Direction.UP);
               if (quads != null && !quads.isEmpty()) {
                  q = quads.get(0);
                  break;
               }
            }

            if (q == null) {
               return false;
            } else {
               float[] x = new float[4];
               float[] z = new float[4];
               float[] u = new float[4];
               float[] v = new float[4];

               for (int i = 0; i < 4; i++) {
                  Vector3fc p = q.position(i);
                  x[i] = p.x();
                  z[i] = p.z();
                  long uv = q.packedUV(i);
                  u[i] = UVPair.unpackU(uv);
                  v[i] = UVPair.unpackV(uv);
               }

               TextureAtlasSprite sprite = q.materialInfo().sprite();
               GroundBlend.Tex tex = texOf(sprite.contents().name());
               out.van = vanillaOf(sprite.contents().name());
               out.tinted = q.materialInfo().isTinted();
               return fill(out, tex, x, z, u, v, sprite.getU0(), sprite.getU1(), sprite.getV0(), sprite.getV1());
            }
         }
      } catch (Throwable var15) {
         if (!warned) {
            warned = true;
            state = "error: " + var15;
            KJGrassClient.LOGGER.warn("Ground colour: could not read the top face of a ground block", var15);
         }

         return false;
      }
   }

   private static GroundBlend.Tex texOf(Identifier name) {
      GroundBlend.Tex t = TEX.get(name);
      if (t == null) {
         t = read(
            Minecraft.getInstance()
               .getResourceManager()
               .getResource(Identifier.fromNamespaceAndPath(name.getNamespace(), "textures/" + name.getPath() + ".png"))
         );
         TEX.put(name, t);
         state = "read " + name + (t == NONE ? " (not readable)" : "");
      }

      return t;
   }

   private static GroundBlend.Tex vanillaOf(Identifier name) {
      GroundBlend.Tex t = TEXV.get(name);
      if (t == null) {
         List<Resource> stack = Minecraft.getInstance()
            .getResourceManager()
            .getResourceStack(Identifier.fromNamespaceAndPath(name.getNamespace(), "textures/" + name.getPath() + ".png"));
         t = stack.isEmpty() ? NONE : read(Optional.of(stack.get(0)));
         TEXV.put(name, t);
      }

      return t;
   }

   private static boolean fill(
      GroundBlend.Face out, GroundBlend.Tex tex, float[] x, float[] z, float[] u, float[] v, float su0, float su1, float sv0, float sv1
   ) {
      if (tex != null && tex != NONE && su1 != su0 && sv1 != sv0) {
         float ku = 1.0F / (su1 - su0);
         float kv = 1.0F / (sv1 - sv0);
         float best = 0.0F;
         int bi = -1;
         int bj = -1;

         for (int i = 1; i < 4; i++) {
            for (int j = i + 1; j < 4; j++) {
               float det = (x[i] - x[0]) * (z[j] - z[0]) - (z[i] - z[0]) * (x[j] - x[0]);
               if (Math.abs(det) > Math.abs(best)) {
                  best = det;
                  bi = i;
                  bj = j;
               }
            }
         }

         if (bi >= 0 && !(Math.abs(best) < 1.0E-4F)) {
            float dxi = x[bi] - x[0];
            float dzi = z[bi] - z[0];
            float dxj = x[bj] - x[0];
            float dzj = z[bj] - z[0];
            float u0 = (u[0] - su0) * ku;
            float v0 = (v[0] - sv0) * kv;
            float dui = (u[bi] - su0) * ku - u0;
            float duj = (u[bj] - su0) * ku - u0;
            float dvi = (v[bi] - sv0) * kv - v0;
            float dvj = (v[bj] - sv0) * kv - v0;
            out.a1 = (dui * dzj - duj * dzi) / best;
            out.a2 = (dxi * duj - dxj * dui) / best;
            out.a0 = u0 - out.a1 * x[0] - out.a2 * z[0];
            out.b1 = (dvi * dzj - dvj * dzi) / best;
            out.b2 = (dxi * dvj - dxj * dvi) / best;
            out.b0 = v0 - out.b1 * x[0] - out.b2 * z[0];
            out.tex = tex;
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static GroundBlend.Tex read(Optional<Resource> res) {
      try {
         if (res.isEmpty()) {
            return NONE;
         } else {
            BufferedImage img;
            try (InputStream in = res.get().open()) {
               img = ImageIO.read(in);
            }

            if (img == null) {
               return NONE;
            } else {
               int w = img.getWidth();
               int h = Math.min(img.getHeight(), w);
               if (w >= 2 && h >= 2) {
                  boolean gray = img.getColorModel().getNumColorComponents() == 1 && !(img.getColorModel() instanceof IndexColorModel);
                  Raster raster = img.getRaster();
                  boolean hasAlpha = img.getColorModel().hasAlpha();
                  float[] r = new float[w * h];
                  float[] g = new float[w * h];
                  float[] b = new float[w * h];
                  double sr = 0.0;
                  double sg = 0.0;
                  double sb = 0.0;
                  long n = 0L;

                  for (int y = 0; y < h; y++) {
                     for (int x = 0; x < w; x++) {
                        double cr;
                        double cg;
                        double cb;
                        double ca;
                        if (gray) {
                           int bits = Math.max(1, img.getColorModel().getComponentSize(0));
                           double gv = (double)raster.getSample(x, y, 0) / ((1L << bits) - 1L);
                           cr = gv;
                           cg = gv;
                           cb = gv;
                           ca = hasAlpha ? (double)raster.getSample(x, y, 1) / ((1L << Math.max(1, img.getColorModel().getComponentSize(1))) - 1L) : 1.0;
                        } else {
                           int argb = img.getRGB(x, y);
                           ca = (argb >>> 24 & 0xFF) / 255.0;
                           cr = (argb >> 16 & 0xFF) / 255.0;
                           cg = (argb >> 8 & 0xFF) / 255.0;
                           cb = (argb & 0xFF) / 255.0;
                        }

                        int k = y * w + x;
                        r[k] = (float)cr;
                        g[k] = (float)cg;
                        b[k] = (float)cb;
                        if (ca >= 0.5) {
                           sr += cr;
                           sg += cg;
                           sb += cb;
                           n++;
                        }
                     }
                  }

                  if (n < 4L) {
                     return NONE;
                  } else {
                     float mr = (float)(sr / n);
                     float mg = (float)(sg / n);
                     float mb = (float)(sb / n);
                     return !(mr < 0.02F) && !(mg < 0.02F) && !(mb < 0.02F) ? new GroundBlend.Tex(w, h, r, g, b, mr, mg, mb) : NONE;
                  }
               } else {
                  return NONE;
               }
            }
         }
      } catch (Throwable var33) {
         return NONE;
      }
   }

   private static boolean greyTinted(GroundBlend.Tex t) {
      float mx = Math.max(t.mr, Math.max(t.mg, t.mb));
      float mn = Math.min(t.mr, Math.min(t.mg, t.mb));
      return mx - mn < 0.05F && 0.3F * t.mr + 0.59F * t.mg + 0.11F * t.mb < 0.8F;
   }

   static void level(GroundBlend.Face f, int gr, int gg, int gb, float pfr, float pfg, float pfb, float[] out) {
      out[0] = 1.0F;
      out[1] = 1.0F;
      out[2] = 1.0F;
      GroundBlend.Tex t = f.tex;
      GroundBlend.Tex v = f.van;
      if (t != null && v != null && t != NONE && v != NONE) {
         float g0 = Math.max(0.02F, gr / 255.0F);
         float g1 = Math.max(0.02F, gg / 255.0F);
         float g2 = Math.max(0.02F, gb / 255.0F);
         boolean vanTinted = t == v ? f.tinted : greyTinted(v);
         float l0 = t.mr * (f.tinted ? g0 : 1.0F) / (Math.max(0.02F, v.mr * (vanTinted ? g0 : 1.0F)) * Math.max(0.2F, pfr));
         float l1 = t.mg * (f.tinted ? g1 : 1.0F) / (Math.max(0.02F, v.mg * (vanTinted ? g1 : 1.0F)) * Math.max(0.2F, pfg));
         float l2 = t.mb * (f.tinted ? g2 : 1.0F) / (Math.max(0.02F, v.mb * (vanTinted ? g2 : 1.0F)) * Math.max(0.2F, pfb));
         float lum = Math.max(0.05F, 0.3F * l0 + 0.59F * l1 + 0.11F * l2);
         out[0] = Math.max(0.35F, Math.min(1.4F, lum * (float)Math.pow(l0 / lum, 0.5)));
         out[1] = Math.max(0.35F, Math.min(1.4F, lum * (float)Math.pow(l1 / lum, 0.5)));
         out[2] = Math.max(0.35F, Math.min(1.4F, lum * (float)Math.pow(l2 / lum, 0.5)));
      }
   }

   static void ratio(GroundBlend.Face f, float fx, float fz, float[] out) {
      GroundBlend.Tex t = f.tex;
      fx = Math.max(0.001F, Math.min(0.999F, fx));
      fz = Math.max(0.001F, Math.min(0.999F, fz));
      float u = f.a0 + f.a1 * fx + f.a2 * fz;
      float v = f.b0 + f.b1 * fx + f.b2 * fz;
      u -= (float)Math.floor(u);
      v -= (float)Math.floor(v);
      int w = t.w;
      int h = t.h;
      int tx = Math.min(w - 1, (int)(u * w));
      int tz = Math.min(h - 1, (int)(v * h));
      int xl = tx == 0 ? w - 1 : tx - 1;
      int xr = tx == w - 1 ? 0 : tx + 1;
      int zu = tz == 0 ? h - 1 : tz - 1;
      int zd = tz == h - 1 ? 0 : tz + 1;
      int c = tz * w + tx;
      int l = tz * w + xl;
      int r = tz * w + xr;
      int up = zu * w + tx;
      int dn = zd * w + tx;
      float cr = (t.r[c] * 0.5F + (t.r[l] + t.r[r] + t.r[up] + t.r[dn]) * 0.125F) / t.mr;
      float cg = (t.g[c] * 0.5F + (t.g[l] + t.g[r] + t.g[up] + t.g[dn]) * 0.125F) / t.mg;
      float cb = (t.b[c] * 0.5F + (t.b[l] + t.b[r] + t.b[up] + t.b[dn]) * 0.125F) / t.mb;
      float lum = 0.3F * cr + 0.59F * cg + 0.11F * cb;
      out[0] = Math.max(0.5F, Math.min(1.7F, 1.0F + (lum + (cr - lum) * 0.65F - 1.0F) * t.gain));
      out[1] = Math.max(0.5F, Math.min(1.7F, 1.0F + (lum + (cg - lum) * 0.65F - 1.0F) * t.gain));
      out[2] = Math.max(0.5F, Math.min(1.7F, 1.0F + (lum + (cb - lum) * 0.65F - 1.0F) * t.gain));
      float wm = 1.0F * (lum - 1.0F);
      out[0] = Math.max(0.5F, Math.min(1.7F, out[0] * (1.0F + wm)));
      out[2] = Math.max(0.5F, Math.min(1.7F, out[2] * (1.0F - wm)));
   }

   private GroundBlend() {
   }

   static final class Face {
      GroundBlend.Tex tex;
      GroundBlend.Tex van;
      boolean tinted;
      float a0;
      float a1;
      float a2;
      float b0;
      float b1;
      float b2;
   }

   static final class Tex {
      final int w;
      final int h;
      final float[] r;
      final float[] g;
      final float[] b;
      final float mr;
      final float mg;
      final float mb;
      final float gain;

      Tex(int w, int h, float[] r, float[] g, float[] b, float mr, float mg, float mb) {
         this.w = w;
         this.h = h;
         this.r = r;
         this.g = g;
         this.b = b;
         this.mr = mr;
         this.mg = mg;
         this.mb = mb;
         double s2 = 0.0;
         int nn = w * h;

         for (int i = 0; i < nn; i++) {
            double d = 0.3 * r[i] / mr + 0.59 * g[i] / mg + 0.11 * b[i] / mb - 1.0;
            s2 += d * d;
         }

         double sd = Math.sqrt(s2 / Math.max(1, nn)) * 0.8;
         this.gain = (float)Math.max(1.6F, Math.min(3.4F, 0.26F / Math.max(0.03, sd)));
      }
   }
}
