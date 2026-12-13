package com.khaojee05.kjgrass;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SingleQuadParticle.Layer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;

final class AmbientField {
   private static final Identifier BIT_ID = Identifier.fromNamespaceAndPath("kjgrass", "particle/bit");
   private static final Identifier SHRED_ID = Identifier.fromNamespaceAndPath("kjgrass", "particle/shred");
   private static final Identifier[] LEAF_IDS = new Identifier[]{
      Identifier.fromNamespaceAndPath("kjgrass", "particle/blade"),
      Identifier.fromNamespaceAndPath("kjgrass", "particle/blade"),
      Identifier.fromNamespaceAndPath("kjgrass", "particle/leaf"),
      Identifier.fromNamespaceAndPath("kjgrass", "particle/tuft")
   };
   private static final Identifier GLOW_ID = Identifier.fromNamespaceAndPath("kjgrass", "particle/glow");
   private static final int MAX_BITS = 150;
   private static final int MAX_POLLEN = 34;
   private static final int MAX_FIREFLY = 22;
   private final List<AmbientField.Mote> live = new ArrayList<>();
   private final Random rnd = new Random();
   private ClientLevel lastWorld;

   static boolean isNight(ClientLevel world) {
      long t = world.getDefaultClockTime() % 24000L;
      return t >= 13500L && t <= 22500L;
   }

   void tick(Minecraft mc, GrassConfig cfg) {
      ClientLevel world = mc.level;
      if (world != this.lastWorld) {
         this.live.clear();
         this.lastWorld = world;
      }

      this.live.removeIf(m -> !m.isAlive());
      int mode = 0;

      try {
         mode = ((ParticleStatus)mc.options.particles().get()).ordinal();
      } catch (Throwable var40) {
         mode = 0;
      }

      if (world != null && mc.player != null && cfg.enabled && cfg.ambient && mode < 2) {
         if (!mc.isPaused() && world.dimensionType().hasSkyLight()) {
            float rain = world.getRainLevel(1.0F);
            boolean night = isNight(world);
            long dayT = world.getDefaultClockTime() % 24000L;
            boolean day = dayT < 12000L || dayT >= 23500L;
            double px = mc.player.getX();
            double pz = mc.player.getZ();
            double scale = mode == 1 ? 0.5 : 1.0;
            int bits = 0;
            int pollen = 0;
            int flies = 0;

            for (AmbientField.Mote m : this.live) {
               if (m.kind == 3) {
                  flies++;
               } else if (m.kind == 2) {
                  pollen++;
               } else if (!m.burst) {
                  bits++;
               }
            }

            boolean wantBits = rain < 0.5F && bits < Math.round(150.0 * scale);
            boolean wantPollen = rain < 0.3F && day && pollen < Math.round(34.0 * scale);
            boolean wantFlies = rain < 0.3F && night && flies < Math.round(22.0 * scale);
            if (wantBits || wantPollen || wantFlies) {
               for (int k = 0; k < 12; k++) {
                  if (!(this.rnd.nextDouble() > scale)) {
                     double a = this.rnd.nextDouble() * Math.PI * 2.0;
                     double r = 3.0 + 28.0 * Math.sqrt(this.rnd.nextDouble());
                     int bx = (int)Math.floor(px + Math.cos(a) * r);
                     int bz = (int)Math.floor(pz + Math.sin(a) * r);
                     if (world.hasChunk(bx >> 4, bz >> 4)) {
                        int top = world.getHeight(Types.MOTION_BLOCKING, bx, bz);
                        BlockPos groundPos = new BlockPos(bx, top - 1, bz);
                        BlockState ground = world.getBlockState(groundPos);
                        if (GrassBlocks.is(ground)) {
                           double x = bx + this.rnd.nextDouble();
                           double z = bz + this.rnd.nextDouble();
                           int pick = this.rnd.nextInt(6);
                           if (pick == 0 && wantFlies) {
                              if (this.rnd.nextFloat() < 0.35F && this.waterNear(world, bx, bz)) {
                                 this.spawnFirefly(mc, world, x, top + 0.3 + this.rnd.nextDouble() * 1.8, z);
                              }
                           } else if (pick == 1 && wantPollen) {
                              float w = GrassMeshBuilder.flowerPatch(bx, bz);
                              if (w > 0.25F && this.rnd.nextFloat() < 0.05F + 0.4F * w) {
                                 this.spawnPollen(mc, world, x, top + 0.25 + this.rnd.nextDouble() * 1.1, z);
                              }
                           } else if (wantBits) {
                              double[] wd = KJGrassClient.manager.windAt(x, z);
                              double blow = Math.max(0.0, Math.min(1.3, wd[2] * Math.max(0.0, Math.min(1.8, wd[3] / 2.145F))));
                              if (this.rnd.nextDouble() < 0.1 + 0.6 * blow * blow) {
                                 this.spawnBit(mc, world, groundPos, cfg, x, top + 0.15 + this.rnd.nextDouble() * 0.9, z);
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      } else {
         for (AmbientField.Mote mx : this.live) {
            mx.remove();
         }

         this.live.clear();
      }
   }

   void burstBit(Minecraft mc, GrassConfig cfg, double x, double y, double z, double vx, double vz) {
      ClientLevel world = mc.level;
      if (world != null && cfg.enabled && cfg.ambient) {
         int mode = 0;

         try {
            mode = ((ParticleStatus)mc.options.particles().get()).ordinal();
         } catch (Throwable var23) {
            mode = 0;
         }

         if (mode < 2 && (mode != 1 || !this.rnd.nextBoolean())) {
            int flying = 0;

            for (AmbientField.Mote m : this.live) {
               if (m.burst) {
                  flying++;
               }
            }

            if (flying < 110) {
               BlockPos gp = BlockPos.containing(x, y - 0.5, z);
               if (!GrassBlocks.is(world.getBlockState(gp))) {
                  gp = gp.below();
                  if (!GrassBlocks.is(world.getBlockState(gp))) {
                     return;
                  }
               }

               TextureAtlasSprite sp = this.sprite(mc, LEAF_IDS[this.rnd.nextInt(LEAF_IDS.length)]);
               if (sp != null) {
                  int rgb = 6986309;

                  try {
                     rgb = PackTint.apply(GrassBlocks.color(world, gp), true);
                  } catch (Throwable var22) {
                  }

                  float k = 0.66F * cfg.brightness * (0.9F + 0.35F * this.rnd.nextFloat());
                  float lt = this.rnd.nextFloat() < 0.3F ? 1.0F : 0.0F;
                  AmbientField.Mote mx = new AmbientField.Mote(world, x, y, z, 4, this.rnd.nextFloat() * 6.283F, sp);
                  mx.setColor(
                     Math.min(1.0F, (rgb >> 16 & 0xFF) / 255.0F * k * (1.0F + 0.22F * lt)),
                     Math.min(1.0F, (rgb >> 8 & 0xFF) / 255.0F * k * (1.0F + 0.1F * lt)),
                     Math.min(1.0F, (rgb & 0xFF) / 255.0F * k * (1.0F - 0.25F * lt))
                  );
                  mx.setLifetime(60 + this.rnd.nextInt(50));
                  mx.setSize(0.06F + 0.034F * this.rnd.nextFloat());
                  mx.baseAlpha = 1.0F;
                  mx.spin = (this.rnd.nextBoolean() ? 1.0F : -1.0F) * (0.07F + 0.16F * this.rnd.nextFloat());
                  mx.kick(vx, vz, 0.06F + 0.07F * this.rnd.nextFloat());
                  this.add(mc, mx);
               }
            }
         }
      }
   }

   private boolean waterNear(ClientLevel world, int x, int z) {
      MutableBlockPos p = new MutableBlockPos();

      for (int ring = 0; ring < 2; ring++) {
         int rad = ring == 0 ? 3 : 7;

         for (int i = 0; i < 8; i++) {
            double ang = i * (Math.PI / 4);
            int sx = x + (int)Math.round(Math.cos(ang) * rad);
            int sz = z + (int)Math.round(Math.sin(ang) * rad);
            if (world.hasChunk(sx >> 4, sz >> 4)) {
               int ty = world.getHeight(Types.MOTION_BLOCKING, sx, sz);
               p.set(sx, ty - 1, sz);
               if (!world.getFluidState(p).isEmpty()) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private TextureAtlasSprite sprite(Minecraft mc, Identifier id) {
      try {
         TextureAtlas atlas = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES);
         TextureAtlasSprite sp = atlas.getSprite(id);
         if (sp != null && id.equals(sp.contents().name())) {
            return sp;
         }

         TextureAtlasSprite fallback = atlas.getSprite(Identifier.fromNamespaceAndPath("minecraft", "generic_7"));
         if (fallback != null && "generic_7".equals(fallback.contents().name().getPath())) {
            return fallback;
         }
      } catch (Throwable var6) {
      }

      return null;
   }

   private void spawnBit(Minecraft mc, ClientLevel world, BlockPos groundPos, GrassConfig cfg, double x, double y, double z) {
      boolean shred = this.rnd.nextFloat() < 0.4F;
      TextureAtlasSprite sp = this.sprite(mc, shred ? SHRED_ID : BIT_ID);
      if (sp != null) {
         int rgb = 6986309;

         try {
            rgb = PackTint.apply(GrassBlocks.color(world, groundPos), true);
         } catch (Throwable var19) {
         }

         float k = 0.62F * cfg.brightness * (0.85F + 0.4F * this.rnd.nextFloat());
         float r = (rgb >> 16 & 0xFF) / 255.0F * k;
         float g = (rgb >> 8 & 0xFF) / 255.0F * k;
         float b = (rgb & 0xFF) / 255.0F * k;
         if (this.rnd.nextFloat() < 0.2F) {
            r *= 1.25F;
            g *= 1.08F;
            b *= 0.55F;
         }

         AmbientField.Mote m = new AmbientField.Mote(world, x, y, z, shred ? 1 : 0, this.rnd.nextFloat() * 6.283F, sp);
         m.setColor(Math.min(1.0F, r), Math.min(1.0F, g), Math.min(1.0F, b));
         m.setLifetime(120 + this.rnd.nextInt(140));
         m.setSize(shred ? 0.03F + 0.014F * this.rnd.nextFloat() : 0.021F + 0.01F * this.rnd.nextFloat());
         m.baseAlpha = 1.0F;
         this.add(mc, m);
      }
   }

   private void spawnPollen(Minecraft mc, ClientLevel world, double x, double y, double z) {
      TextureAtlasSprite sp = this.sprite(mc, BIT_ID);
      if (sp != null) {
         AmbientField.Mote m = new AmbientField.Mote(world, x, y, z, 2, this.rnd.nextFloat() * 6.283F, sp);
         float c = this.rnd.nextFloat();
         if (c < 0.5F) {
            m.setColor(1.0F, 0.95F, 0.78F);
         } else if (c < 0.82F) {
            m.setColor(1.0F, 1.0F, 0.95F);
         } else {
            m.setColor(1.0F, 0.9F, 0.52F);
         }

         m.setLifetime(150 + this.rnd.nextInt(130));
         m.setSize(0.012F + 0.007F * this.rnd.nextFloat());
         m.baseAlpha = 0.9F;
         this.add(mc, m);
      }
   }

   private void spawnFirefly(Minecraft mc, ClientLevel world, double x, double y, double z) {
      TextureAtlasSprite sp = this.sprite(mc, GLOW_ID);
      if (sp != null) {
         AmbientField.Mote m = new AmbientField.Mote(world, x, y, z, 3, this.rnd.nextFloat() * 6.283F, sp);
         m.setColor(1.0F, 1.0F, 0.55F);
         m.setLifetime(220 + this.rnd.nextInt(200));
         m.setSize(0.026F + 0.008F * this.rnd.nextFloat());
         m.baseAlpha = 1.0F;
         this.add(mc, m);
      }
   }

   private void add(Minecraft mc, AmbientField.Mote m) {
      mc.particleEngine.add(m);
      this.live.add(m);
   }

   static final class Mote extends SingleQuadParticle {
      static final int BIT = 0;
      static final int SHRED = 1;
      static final int POLLEN = 2;
      static final int FIREFLY = 3;
      static final int LEAF = 4;
      final int kind;
      private final float phase;
      private double fx;
      private double fz;
      float baseAlpha = 1.0F;
      private final double homeY;
      boolean burst;
      private float kickY;
      float spin;

      Mote(ClientLevel world, double x, double y, double z, int kind, float phase, TextureAtlasSprite sprite) {
         super(world, x, y, z, 0.0, 0.0, 0.0, sprite);
         this.kind = kind;
         this.phase = phase;
         this.homeY = y;
         this.hasPhysics = false;
         this.gravity = 0.0F;
         this.xd = 0.0;
         this.yd = 0.0;
         this.zd = 0.0;
         this.alpha = 0.0F;
      }

      void setSize(float s) {
         this.quadSize = s;
      }

      void kick(double vx, double vz, float vy) {
         this.xd = vx;
         this.zd = vz;
         this.kickY = vy;
         this.burst = true;
      }

      protected Layer getLayer() {
         return Layer.TRANSLUCENT;
      }

      public int getLightCoords(float tint) {
         return this.kind == 3 ? 15728880 : super.getLightCoords(tint);
      }

      public void tick() {
         this.xo = this.x;
         this.yo = this.y;
         this.zo = this.z;
         this.oRoll = this.roll;
         if (this.age++ >= this.lifetime) {
            this.remove();
         } else {
            if (this.kind == 3) {
               this.tickFirefly();
            } else if (this.kind == 2) {
               this.tickPollen();
            } else {
               this.tickBit();
            }

            this.move(this.xd, this.yd, this.zd);
            if ((this.age & 7) == 0) {
               Minecraft mc = Minecraft.getInstance();
               if (mc.player != null) {
                  double dx = this.x - mc.player.getX();
                  double dz = this.z - mc.player.getZ();
                  if (dx * dx + dz * dz > 2704.0) {
                     this.remove();
                     return;
                  }
               }

               BlockPos bp = BlockPos.containing(this.x, this.y, this.z);
               BlockState st = this.level.getBlockState(bp);
               if (!st.getCollisionShape(this.level, bp).isEmpty()) {
                  this.remove();
               }
            }
         }
      }

      private float fade() {
         return Math.max(0.0F, Math.min(1.0F, Math.min(this.age / 12.0F, (this.lifetime - this.age) / 24.0F)));
      }

      private void tickBit() {
         if (this.burst) {
            double[] bw = KJGrassClient.manager.windAt(this.x, this.z);
            double brel = Math.max(0.0, Math.min(1.8, bw[3] / 2.145F));
            double bsp = (0.012 + 0.06 * bw[2]) * brel;
            this.xd = this.xd + (bw[0] * bsp - this.xd) * 0.05;
            this.zd = this.zd + (bw[1] * bsp - this.zd) * 0.05;
            double bwob = 0.005 * Math.sin(this.age * 0.17 + this.phase * 1.7);
            this.xd = this.xd + -bw[1] * bwob;
            this.zd = this.zd + bw[0] * bwob;
            this.kickY *= 0.93F;
            if (this.kind == 4) {
               double sw = 0.004 * Math.sin(this.age * 0.21 + this.phase * 2.3);
               this.xd = this.xd + -bw[1] * sw;
               this.zd = this.zd + bw[0] * sw;
               this.yd = this.kickY - 0.004 + 0.005 * Math.sin(this.age * 0.16 + this.phase * 2.0) + (bw[2] - 0.45) * 0.004 * brel;
               this.roll = this.roll + this.spin * (0.55F + 0.45F * (float)Math.sin(this.age * 0.23 + this.phase * 3.0));
            } else {
               this.yd = this.kickY - 0.002 + 0.004 * Math.sin(this.age * 0.14 + this.phase * 2.0) + (bw[2] - 0.45) * 0.004 * brel;
               if (this.kind == 1) {
                  this.roll = this.roll + (0.1F * (float)Math.sin(this.age * 0.09 + this.phase) + 0.05F);
               }
            }

            this.alpha = this.baseAlpha * Math.max(0.0F, Math.min(1.0F, Math.min(this.age / 3.0F + 0.3F, (this.lifetime - this.age) / 20.0F)));
         } else {
            double[] w = KJGrassClient.manager.windAt(this.x, this.z);
            double rel = Math.max(0.0, Math.min(1.8, w[3] / 2.145F));
            double sp = (0.024 + 0.115 * w[2]) * rel;
            this.xd = this.xd + (w[0] * sp - this.xd) * 0.12;
            this.zd = this.zd + (w[1] * sp - this.zd) * 0.12;
            double wob = 0.006 * Math.sin(this.age * 0.21 + this.phase * 1.7);
            this.xd = this.xd + -w[1] * wob;
            this.zd = this.zd + w[0] * wob;
            this.yd = 0.022 * Math.exp(-this.age * 0.12) + (w[2] - 0.45) * 0.006 * rel - 0.0016 + 0.0035 * Math.sin(this.age * 0.17 + this.phase);
            if (this.kind == 1) {
               this.roll = this.roll + (0.1F * (float)Math.sin(this.age * 0.09 + this.phase) + 0.04F);
            }

            this.alpha = this.baseAlpha * this.fade();
         }
      }

      private void tickPollen() {
         double[] w = KJGrassClient.manager.windAt(this.x, this.z);
         double rel = Math.max(0.0, Math.min(1.8, w[3] / 2.145F));
         double sp = (0.01 + 0.055 * w[2]) * rel;
         this.xd = this.xd + (w[0] * sp - this.xd) * 0.12;
         this.zd = this.zd + (w[1] * sp - this.zd) * 0.12;
         double wob = 0.004 * Math.sin(this.age * 0.17 + this.phase * 1.7);
         this.xd = this.xd + -w[1] * wob;
         this.zd = this.zd + w[0] * wob;
         this.yd = 0.0055 * Math.sin(this.age * 0.11 + this.phase) + (this.homeY - this.y) * 0.002;
         this.alpha = this.baseAlpha * this.fade();
      }

      private void tickFirefly() {
         if (!AmbientField.isNight(this.level) && this.lifetime - this.age > 30) {
            this.lifetime = this.age + 30;
         }

         this.fx = this.fx * 0.9 + (Math.sin(this.age * 0.071 + this.phase * 3.1) * 0.5 + (this.random.nextDouble() - 0.5)) * 0.0016;
         this.fz = this.fz * 0.9 + (Math.cos(this.age * 0.063 + this.phase * 2.3) * 0.5 + (this.random.nextDouble() - 0.5)) * 0.0016;
         double[] w = KJGrassClient.manager.windAt(this.x, this.z);
         double rel = Math.max(0.0, Math.min(1.5, w[3] / 2.145F));
         this.xd = this.xd * 0.93 + this.fx * 3.0 + w[0] * 0.0025 * rel * w[2];
         this.zd = this.zd * 0.93 + this.fz * 3.0 + w[1] * 0.0025 * rel * w[2];
         this.yd = 0.0045 * Math.sin(this.age * 0.05 + this.phase) + (this.homeY - this.y) * 0.003;
         double pulse = Math.max(0.0, Math.sin(this.age * 0.16 + this.phase * 2.0));
         double flash = Math.min(1.0, pulse * 1.6);
         this.alpha = (0.3F + 0.7F * (float)(flash * flash)) * this.fade();
      }
   }
}
