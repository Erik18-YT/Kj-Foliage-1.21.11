package com.khaojee05.kjgrass;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;

final class DrawUpload {
   private DrawUpload() {
   }

   private static TextureAtlasSprite sprite(Minecraft mc) {
      try {
         Identifier id = Identifier.fromNamespaceAndPath("kjgrass", "tuft_atlas");
         TextureAtlasSprite s = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(id);
         if (s != null && id.equals(s.contents().name()) && s.contents().width() == 1024 && s.contents().height() == 3696) {
            return s;
         }
      } catch (Throwable var3) {
      }

      return null;
   }

   static int token() {
      TextureAtlasSprite s = sprite(Minecraft.getInstance());
      return s == null ? 0 : System.identityHashCode(s) | 1;
   }

   static int[] halve(int[] p, int w, int h) {
      int nw = Math.max(1, w >> 1);
      int nh = Math.max(1, h >> 1);
      int[] o = new int[nw * nh];

      for (int y = 0; y < nh; y++) {
         for (int x = 0; x < nw; x++) {
            long a = 0L;
            long r = 0L;
            long g = 0L;
            long b = 0L;

            for (int k = 0; k < 4; k++) {
               int q = p[Math.min(h - 1, y * 2 + (k >> 1)) * w + Math.min(w - 1, x * 2 + (k & 1))];
               int qa = q >>> 24 & 0xFF;
               a += qa;
               r += (q >> 16 & 0xFF) * qa;
               g += (q >> 8 & 0xFF) * qa;
               b += (q & 0xFF) * qa;
            }

            int oa = (int)((a + 2L) / 4L);
            int or = a > 0L ? (int)(r / a) : 128;
            int og = a > 0L ? (int)(g / a) : 128;
            int ob = a > 0L ? (int)(b / a) : 128;
            o[y * nw + x] = oa << 24 | or << 16 | og << 8 | ob;
         }
      }

      return o;
   }

   static void reloadResources() {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         try {
            mc.reloadResourcePacks();
         } catch (Throwable var2) {
            KJGrassClient.LOGGER.warn("Draw: the resource reload failed", var2);
         }
      });
   }

   static boolean upload(int[] argb, int w, int h) {
      Minecraft mc = Minecraft.getInstance();
      TextureAtlasSprite sprite = sprite(mc);
      if (sprite == null) {
         KJGrassClient.LOGGER.warn("Draw: the tuft sprite is not in the block atlas, nothing uploaded");
         return false;
      } else {
         TextureAtlas atlas = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
         GpuTexture tex = atlas.getTexture();
         int aw = tex.getWidth(0);
         int ah = tex.getHeight(0);
         int ox = Math.round(sprite.getU0() * aw);
         int oy = Math.round(sprite.getV0() * ah);
         int levels = Math.max(1, Math.min(9, tex.getMipLevels()));
         int usable = levels;

         while (usable > 1 && ((ox | oy) & (1 << usable - 1) - 1) != 0) {
            usable--;
         }

         KJGrassClient.LOGGER
            .info(
               "Draw: upload {}x{} into the block atlas {}x{}: picture corner ({}, {}), sprite corner ({}, {}), {} of {} mip levels",
               new Object[]{w, h, aw, ah, ox, oy, sprite.getX(), sprite.getY(), usable, levels}
            );
         int[] cur = argb;
         int cw = w;
         int ch = h;

         for (int level = 0; level < usable; level++) {
            if (level > 0) {
               cur = halve(cur, cw, ch);
               cw = Math.max(1, cw >> 1);
               ch = Math.max(1, ch >> 1);
            }

            ByteBuffer buf = ByteBuffer.allocateDirect(cw * ch * 4).order(ByteOrder.nativeOrder());

            for (int i = 0; i < cw * ch; i++) {
               int p = cur[i];
               buf.put(i * 4, (byte)(p >> 16)).put(i * 4 + 1, (byte)(p >> 8)).put(i * 4 + 2, (byte)p).put(i * 4 + 3, (byte)(p >>> 24));
            }

            buf.position(0);
            buf.limit(cw * ch * 4);
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(tex, buf, level, 0, ox >> level, oy >> level, cw, ch);
         }

         return true;
      }
   }
}
