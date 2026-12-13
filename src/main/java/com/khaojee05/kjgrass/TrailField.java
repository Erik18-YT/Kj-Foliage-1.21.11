package com.khaojee05.kjgrass;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public final class TrailField {
   public static final int N = 256;
   public static final double CELL = 0.5;
   private static final double STAMP_RANGE = 26.0;
   private static final float RISE = 0.18F;
   private final float[] amount = new float[65536];
   private final float[] dirX = new float[65536];
   private final float[] dirZ = new float[65536];
   private final byte[] quick = new byte[65536];
   private boolean anyLive = true;
   private static final float CUT_NONE = 2.0F;
   private static final float CUT_LOW = 0.18F;
   private static final float CUT_REGROW_S = 100.0F;
   private static final double CUT_REACH = 2.9;
   private static final double CUT_FEET = 0.7;
   private static final double CUT_SPAN = Math.toRadians(48.0);
   private static final double CUT_WEDGE = Math.toRadians(20.0);
   private final float[] cut = new float[65536];
   private HashMap<Integer, Float> airVy;
   private final HashMap<Integer, Float> swingPrev;
   private final HashMap<Integer, Integer> swingLast;
   private final HashMap<Integer, Integer> swingDue;
   private final HashMap<Long, double[]> store;
   private int originX;
   private int originZ;
   private boolean originSet;
   private long tickNo;
   private GpuTexture texture;
   private GpuTextureView view;
   private final ByteBuffer pixels;
   private boolean needsUpload;
   private boolean cpuReady;

   public TrailField() {
      Arrays.fill(this.cut, 2.0F);
      this.airVy = new HashMap<>();
      this.swingPrev = new HashMap<>();
      this.swingLast = new HashMap<>();
      this.swingDue = new HashMap<>();
      this.store = new HashMap<>();
      this.originSet = false;
      this.tickNo = 0L;
      this.pixels = ByteBuffer.allocateDirect(262144).order(ByteOrder.nativeOrder());
      this.needsUpload = true;
      this.cpuReady = false;
   }

   public void init() {
      if (!this.cpuReady) {
         this.cpuReady = true;

         for (int i = 0; i < 65536; i++) {
            this.pixels.put(i * 4, (byte)0).put(i * 4 + 1, (byte)-128).put(i * 4 + 2, (byte)-128).put(i * 4 + 3, (byte)-1);
         }

         this.needsUpload = true;
      }
   }

   public GpuTextureView prepare() {
      if (this.texture == null) {
         this.texture = RenderSystem.getDevice().createTexture("KJ Foliage trail", 5, GpuFormat.RGBA8_UNORM, 256, 256, 1, 1);
         this.view = RenderSystem.getDevice().createTextureView(this.texture);
         this.needsUpload = true;
      }

      if (this.needsUpload) {
         this.needsUpload = false;
         this.pixels.position(0);
         this.pixels.limit(262144);
         RenderSystem.getDevice().createCommandEncoder().writeToTexture(this.texture, this.pixels, 0, 0, 0, 0, 256, 256);
         this.pixels.clear();
      }

      return this.view;
   }

   public byte[] copyPixels() {
      if (!this.cpuReady) {
         return null;
      } else {
         byte[] out = new byte[262144];
         ByteBuffer d = this.pixels.duplicate();
         d.clear();
         d.get(out);
         return out;
      }
   }

   public void clear() {
      Arrays.fill(this.amount, 0.0F);
      Arrays.fill(this.cut, 2.0F);
      Arrays.fill(this.dirX, 0.0F);
      Arrays.fill(this.dirZ, 0.0F);
      Arrays.fill(this.quick, (byte)0);
      this.store.clear();
      this.swingPrev.clear();
      this.swingLast.clear();
      this.swingDue.clear();
      this.originSet = false;
      this.anyLive = true;
   }

   public void tick(Minecraft mc, GrassConfig cfg) {
      if (this.cpuReady && mc.level != null && mc.player != null) {
         this.tickNo++;
         this.scrollTo((int)Math.floor(mc.player.getX() / 0.5), (int)Math.floor(mc.player.getZ() / 0.5));
         if ((this.tickNo & 1023L) == 0L) {
            this.pruneStore();
         }

         if (cfg.trample) {
            double cx = mc.player.getX();
            double cz = mc.player.getZ();
            HashMap<Integer, Float> nextAir = new HashMap<>();

            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof Projectile pr) {
                  this.projectileWake(mc, pr, cx, cz);
               } else {
                  boolean living = e instanceof LivingEntity;
                  if ((living || e instanceof ItemEntity) && !e.isSpectator()) {
                     boolean wading = e.isInWater() && e.onGround() && wadingInReeds(mc.level, e);
                     if (!e.isInWater() || wading) {
                        boolean seated = seated(mc, e);
                        if (seated || !notAStepper(e)) {
                           double dx = e.getX() - cx;
                           double dz = e.getZ() - cz;
                           if (!(dx * dx + dz * dz > 900.0)) {
                              if (!seated && !e.onGround()) {
                                 nextAir.put(e.getId(), (float)(e.getY() - e.yo));
                              } else if (wading || onGrassGround(mc.level, e)) {
                                 if (e instanceof Player pl) {
                                    if (seated) {
                                       this.stampBody(pl);
                                       continue;
                                    }

                                    this.swordCut(mc, cfg, pl);
                                 }

                                 double mx = e.getX() - e.xo;
                                 double mz = e.getZ() - e.zo;
                                 double speed = Math.sqrt(mx * mx + mz * mz);
                                 double mass = Math.max(0.04, (double)(e.getBbWidth() * e.getBbHeight()));
                                 double force = Math.sqrt(mass) * (0.5 + 5.0 * speed);
                                 if (e.isCrouching()) {
                                    force *= 0.6;
                                 }

                                 Float vy = this.airVy.get(e.getId());
                                 double impact = vy == null ? 0.0 : Math.max(0.0, -vy - 0.3) * 2.2 * Math.sqrt(mass);
                                 force += impact;
                                 if (vy != null) {
                                    KJGrassClient.impact.landing(e.getX(), e.getZ(), -vy, mass);
                                 }

                                 if (mass > 3.0 && speed > 0.06 && e.tickCount % 12 == 0) {
                                    KJGrassClient.impact.stomp(e.getX(), e.getZ(), mass);
                                 }

                                 double radius = e.getBbWidth() * 0.5 + 0.3 + 0.35 * force + impact * 0.9;
                                 radius = Math.min(radius, 7.0);
                                 float peak = (float)Math.min(1.0, 0.45 + 0.3 * force);
                                 double dirX = speed > 0.01 ? mx / speed : 0.0;
                                 double dirZ = speed > 0.01 ? mz / speed : 0.0;
                                 this.stamp(e.getX(), e.getZ(), radius, peak, dirX, dirZ);
                              }
                           }
                        }
                     }
                  }
               }
            }

            this.airVy = nextAir;
         }

         if (this.anyLive) {
            float dec = 1.0F / (cfg.recoverSeconds * 20.0F);
            float grow = (float)Math.exp(5.0E-4);
            boolean any = false;

            for (int z = 0; z < 256; z++) {
               for (int x = 0; x < 256; x++) {
                  int i = z * 256 + x;
                  float a = this.amount[i];
                  if (a > 0.0F) {
                     a = Math.max(0.0F, a - (this.quick[i] != 0 ? dec * 6.0F : dec));
                     this.amount[i] = a;
                     any = any || a > 0.0F;
                     if (a <= 0.0F) {
                        this.quick[i] = 0;
                     }
                  }

                  float c = this.cut[i];
                  if (c < 2.0F) {
                     c = Math.min(2.0F, c * grow);
                     this.cut[i] = c;
                     any = any || c < 2.0F;
                  }

                  int al = (int)(c / 2.0F * 255.0F + 0.5F);
                  int r = (int)(Math.min(a, 1.0F) * 255.0F);
                  int g = (int)((this.dirX[i] * 0.5F + 0.5F) * 255.0F);
                  int b = (int)((this.dirZ[i] * 0.5F + 0.5F) * 255.0F);
                  int o = i * 4;
                  this.pixels.put(o, (byte)r).put(o + 1, (byte)g).put(o + 2, (byte)b).put(o + 3, (byte)al);
               }
            }

            this.needsUpload = true;
            this.anyLive = any;
         }
      }
   }

   public List<String> describe(Minecraft mc) {
      ArrayList<String> out = new ArrayList<>();
      if (mc.level != null && mc.player != null) {
         double cx = mc.player.getX();
         double cz = mc.player.getZ();
         int walkers = 0;
         int stamping = 0;

         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof LivingEntity || e instanceof ItemEntity) {
               double dx = e.getX() - cx;
               double dz = e.getZ() - cz;
               double dist = Math.sqrt(dx * dx + dz * dz);
               if (!(dist > 30.0)) {
                  String why;
                  if (e.isSpectator()) {
                     why = "spectator, no trail";
                  } else if (e.isInWater()) {
                     why = "in water, no trail";
                  } else if (!e.onGround()) {
                     why = "in the air, no trail";
                  } else if (!onGrassGround(mc.level, e)) {
                     why = "no grass under it, no trail";
                  } else {
                     why = "LEAVES A TRAIL";
                     stamping++;
                  }

                  if (++walkers <= 12) {
                     out.add(
                        String.format(
                           Locale.ROOT,
                           "  %s \"%s\" %.0f blocks away, %+.0f high%s%s: %s",
                           e.getClass().getSimpleName(),
                           e.getName().getString(),
                           dist,
                           e.getY() - mc.player.getY(),
                           e.isInvisible() ? ", INVISIBLE" : "",
                           e == mc.player ? ", that is you" : "",
                           why
                        )
                     );
                  }
               }
            }
         }

         out.add(
            0,
            "KJ Grass trail "
               + (KJGrassClient.config.trample ? "on" : "OFF")
               + ": "
               + walkers
               + " living things / items within 30 blocks, "
               + stamping
               + " leave a trail now"
               + (walkers > 12 ? " (12 shown)" : "")
         );
         return out;
      } else {
         out.add("KJ Grass trail: no world");
         return out;
      }
   }

   private void swordCut(Minecraft mc, GrassConfig cfg, Player p) {
      int id = p.getId();
      int now = p.tickCount;
      Integer due = this.swingDue.remove(id);
      if (due != null) {
         if (now < due) {
            this.swingDue.put(id, due);
         } else if (now - due <= 4) {
            this.cutSlice(mc, cfg, p);
         }
      }

      if (p.isSwinging()
         && p.getCurrentSwing() != null
         && p.getCurrentSwing().hand() == InteractionHand.MAIN_HAND
         && p.getMainHandItem().typeHolder().is(ItemTags.SWORDS)) {
         float anim = p.getSwingAnimation(1.0F);
         Float prev = this.swingPrev.put(id, anim);
         if (prev == null || !(anim >= prev)) {
            Integer last = this.swingLast.get(id);
            int gap = Math.max(10, Math.round(0.9F * p.getCurrentItemAttackStrengthDelay()));
            if (last == null || now < last || now - last >= gap) {
               if (this.swingLast.size() > 256) {
                  this.swingLast.clear();
                  this.swingDue.clear();
                  this.swingPrev.clear();
               }

               this.swingLast.put(id, now);
               this.swingDue.put(id, now + 3);
            }
         }
      } else {
         this.swingPrev.remove(id);
      }
   }

   private void cutSlice(Minecraft mc, GrassConfig cfg, Player p) {
      double side = p.getMainArm() == HumanoidArm.LEFT ? -1.0 : 1.0;
      double yaw = Math.toRadians(p.getYRot());
      double fx = -Math.sin(yaw);
      double fz = Math.cos(yaw);
      double rx = -Math.cos(yaw);
      double rz = -Math.sin(yaw);
      double px = p.getX();
      double pz = p.getZ();
      int tx0 = (int)Math.floor((px - 2.9) / 0.5);
      int tx1 = (int)Math.floor((px + 2.9) / 0.5);
      int tz0 = (int)Math.floor((pz - 2.9) / 0.5);
      int tz1 = (int)Math.floor((pz + 2.9) / 0.5);

      for (int tz = tz0; tz <= tz1; tz++) {
         for (int tx = tx0; tx <= tx1; tx++) {
            double wx = (tx + 0.5) * 0.5 - px;
            double wz = (tz + 0.5) * 0.5 - pz;
            double d = Math.sqrt(wx * wx + wz * wz);
            if (!(d > 2.9)) {
               double da = Math.max(0.0, Math.abs(Math.atan2(wx * rx + wz * rz, wx * fx + wz * fz)) - CUT_SPAN);
               double wedge = Math.max(CUT_WEDGE, Math.atan2(0.7, d));
               if (!(da > wedge)) {
                  float edge = (float)Math.min(1.0, Math.min((2.9 - d) / 0.6, Math.min((d + 0.25) / 0.5, (wedge - da) / (wedge * 0.35))));
                  int hh = tx * 73856093 ^ tz * 19349663;
                  float base = 0.18F + 0.1F * (hh >>> 8 & 0xFF) / 255.0F;
                  float h = base + (1.2F - base) * (1.0F - edge);
                  int i = Math.floorMod(tz, 256) * 256 + Math.floorMod(tx, 256);
                  if (h < this.cut[i]) {
                     this.cut[i] = h;
                     this.anyLive = true;
                  }
               }
            }
         }
      }

      Random rnd = new Random(p.tickCount * 31L + p.getId());

      for (int k = 0; k < 14; k++) {
         double a = (rnd.nextDouble() * 2.0 - 1.0) * (CUT_SPAN + 0.5 * CUT_WEDGE);
         double r = 0.5 + 2.2 * rnd.nextDouble();
         double dx = fx * Math.cos(a) + rx * Math.sin(a);
         double dz = fz * Math.cos(a) + rz * Math.sin(a);
         double txx = -dz * -side;
         double tz = dx * -side;
         double v = 0.05 + 0.05 * rnd.nextDouble();
         KJGrassClient.ambient.burstBit(mc, cfg, px + dx * r, p.getY() + 0.25 + 0.6 * rnd.nextDouble(), pz + dz * r, dx * v + txx * 0.05, dz * v + tz * 0.05);
      }
   }

   private static long cellKey(int wx, int wz) {
      return (long)wx << 32 | wz & 4294967295L;
   }

   private void evictCell(int wx, int wz) {
      int i = Math.floorMod(wz, 256) * 256 + Math.floorMod(wx, 256);
      if (this.cut[i] < 2.0F) {
         this.store.put(cellKey(wx, wz), new double[]{this.cut[i], this.tickNo});
      }

      if (this.cut[i] < 2.0F || this.amount[i] > 0.0F) {
         this.anyLive = true;
      }

      this.cut[i] = 2.0F;
      this.amount[i] = 0.0F;
      this.dirX[i] = 0.0F;
      this.dirZ[i] = 0.0F;
      this.quick[i] = 0;
   }

   private void restoreCell(int wx, int wz) {
      double[] e = this.store.remove(cellKey(wx, wz));
      if (e != null) {
         double h = e[0] * Math.exp((this.tickNo - (long)e[1]) / 2000.0);
         if (h < 2.0) {
            this.cut[Math.floorMod(wz, 256) * 256 + Math.floorMod(wx, 256)] = (float)h;
            this.anyLive = true;
         }
      }
   }

   private void scrollTo(int nox, int noz) {
      if (!this.originSet) {
         this.originX = nox;
         this.originZ = noz;
         this.originSet = true;
      } else if (nox != this.originX || noz != this.originZ) {
         int half = 128;
         if (Math.abs(nox - this.originX) < 256 && Math.abs(noz - this.originZ) < 256) {
            while (this.originX != nox) {
               int step = nox > this.originX ? 1 : -1;
               int leave = step > 0 ? this.originX - 128 : this.originX + 128 - 1;
               int arrive = step > 0 ? this.originX + 128 : this.originX - 128 - 1;

               for (int wz = this.originZ - 128; wz < this.originZ + 128; wz++) {
                  this.evictCell(leave, wz);
                  if (!this.store.isEmpty()) {
                     this.restoreCell(arrive, wz);
                  }
               }

               this.originX += step;
            }

            while (this.originZ != noz) {
               int step = noz > this.originZ ? 1 : -1;
               int leave = step > 0 ? this.originZ - 128 : this.originZ + 128 - 1;
               int arrive = step > 0 ? this.originZ + 128 : this.originZ - 128 - 1;

               for (int wx = this.originX - 128; wx < this.originX + 128; wx++) {
                  this.evictCell(wx, leave);
                  if (!this.store.isEmpty()) {
                     this.restoreCell(wx, arrive);
                  }
               }

               this.originZ += step;
            }
         } else {
            for (int wzx = this.originZ - 128; wzx < this.originZ + 128; wzx++) {
               for (int wxx = this.originX - 128; wxx < this.originX + 128; wxx++) {
                  this.evictCell(wxx, wzx);
               }
            }

            this.originX = nox;
            this.originZ = noz;
            if (!this.store.isEmpty()) {
               for (Long k : new ArrayList<>(this.store.keySet())) {
                  int wxx = (int)(k >> 32);
                  int wzx = (int)k.longValue();
                  if (wxx >= this.originX - 128 && wxx < this.originX + 128 && wzx >= this.originZ - 128 && wzx < this.originZ + 128) {
                     this.restoreCell(wxx, wzx);
                  }
               }
            }
         }
      }
   }

   private void pruneStore() {
      if (this.store.size() > 100000) {
         this.store.clear();
      } else {
         double k = 5.0E-4;
         this.store.values().removeIf(e -> e[0] * Math.exp((this.tickNo - (long)e[1]) * 5.0E-4) >= 2.0);
      }
   }

   private void projectileWake(Minecraft mc, Projectile p, double cx, double cz) {
      if (!p.isSpectator() && !p.isInWater() && !p.isRemoved()) {
         double dx = p.getX() - cx;
         double dz = p.getZ() - cz;
         if (!(dx * dx + dz * dz > 676.0)) {
            double mx = p.getX() - p.xo;
            double my = p.getY() - p.yo;
            double mz = p.getZ() - p.zo;
            double flat = Math.sqrt(mx * mx + mz * mz);
            double speed = Math.sqrt(flat * flat + my * my);
            if (!(speed < 0.35)) {
               int bx = Mth.floor(p.getX());
               int bz = Mth.floor(p.getZ());
               int top = mc.level.getHeight(Types.MOTION_BLOCKING, bx, bz);
               double h = p.getY() - top;
               if (!(h < -0.6) && !(h > 3.0)) {
                  if (GrassMeshBuilder.isGrassGround(mc.level.getBlockState(new BlockPos(bx, top - 1, bz)))) {
                     double low = h <= 0.0 ? 1.0 : Math.max(0.0, 1.0 - h / 3.0);
                     low *= low;
                     float peak = (float)Math.min(0.85, (0.2 + 0.18 * speed) * 1.6 * low);
                     if (!(peak < 0.08F)) {
                        double radius = 0.7 + 0.12 * speed;
                        if (flat < 0.02) {
                           this.stamp(p.getX(), p.getZ(), radius, peak, 0.0, 0.0, true);
                        } else {
                           int n = Math.min(8, Math.max(1, (int)Math.ceil(flat / 0.45)));

                           for (int k = 1; k <= n; k++) {
                              double u = (double)k / n;
                              this.stamp(p.xo + mx * u, p.zo + mz * u, radius, peak, mx / flat, mz / flat, true);
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean seated(Minecraft mc, Entity e) {
      if (!(e instanceof Player pl)) {
         return false;
      } else if (pl == mc.player && SittingBridge.playing()) {
         return true;
      } else if (pl.getPose() == Pose.SITTING) {
         return true;
      } else {
         Entity v = pl.getVehicle();
         return v != null && (v instanceof ArmorStand || !(v instanceof LivingEntity) && v.getBbWidth() < 0.8F && v.getBbHeight() < 0.8F);
      }
   }

   private void stampBody(Player p) {
      double yaw = Math.toRadians(p.yBodyRot);
      double fx = -Math.sin(yaw);
      double fz = Math.cos(yaw);
      this.stamp(p.getX(), p.getZ(), 1.0, 0.97F, 0.0, 0.0);
      this.stamp(p.getX() + fx * 0.5, p.getZ() + fz * 0.5, 0.75, 0.97F, fx, fz);
   }

   private static boolean notAStepper(Entity e) {
      return e.isPassenger() || e instanceof ArmorStand || e.isInvisible() && !e.getPassengers().isEmpty();
   }

   private static boolean wadingInReeds(Level level, Entity e) {
      int x = Mth.floor(e.getX());
      int z = Mth.floor(e.getZ());
      int bedY = Mth.floor(e.getY() - 0.05);
      MutableBlockPos p = new MutableBlockPos(x, bedY, z);
      if (!GrassMeshBuilder.isShoreGround(level.getBlockState(p))) {
         return false;
      } else {
         int top = level.getHeight(Types.MOTION_BLOCKING, x, z);
         int depth = top - 1 - bedY;
         if (depth >= 1 && depth <= 2) {
            p.set(x, top - 1, z);
            return level.getFluidState(p).isSource() && level.getFluidState(p).is(FluidTags.WATER);
         } else {
            return false;
         }
      }
   }

   private static boolean onGrassGround(Level level, Entity e) {
      int x = Mth.floor(e.getX());
      int z = Mth.floor(e.getZ());
      int y = Mth.floor(e.getY() - 0.05);
      MutableBlockPos p = new MutableBlockPos();
      p.set(x, y, z);
      if (!GrassMeshBuilder.isGrassGround(level.getBlockState(p))) {
         return false;
      } else {
         int head = Mth.ceil(e.getY() + e.getBbHeight() - 0.01);
         int top = level.getHeight(Types.MOTION_BLOCKING, x, z);
         if (top <= head) {
            return true;
         } else {
            int stop = Math.min(top - 1, head + 48);

            for (int yy = head; yy <= stop; yy++) {
               p.set(x, yy, z);
               BlockState s = level.getBlockState(p);
               if (!s.isAir() && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS) && !s.getCollisionShape(level, p).isEmpty()) {
                  return false;
               }
            }

            return true;
         }
      }
   }

   private void stamp(double x, double z, double radius, float peak, double moveX, double moveZ) {
      this.stamp(x, z, radius, peak, moveX, moveZ, false);
   }

   private void stamp(double x, double z, double radius, float peak, double moveX, double moveZ, boolean fast) {
      this.anyLive = true;
      int tx0 = (int)Math.floor((x - radius) / 0.5);
      int tx1 = (int)Math.floor((x + radius) / 0.5);
      int tz0 = (int)Math.floor((z - radius) / 0.5);
      int tz1 = (int)Math.floor((z + radius) / 0.5);

      for (int tz = tz0; tz <= tz1; tz++) {
         for (int tx = tx0; tx <= tx1; tx++) {
            double wx = (tx + 0.5) * 0.5 - x;
            double wz = (tz + 0.5) * 0.5 - z;
            double d = Math.sqrt(wx * wx + wz * wz);
            if (!(d > radius)) {
               double inner = radius * 0.35;
               float s = (d <= inner ? 1.0F : (float)(1.0 - (d - inner) / (radius - inner))) * peak;
               int i = Math.floorMod(tz, 256) * 256 + Math.floorMod(tx, 256);
               if (s >= this.amount[i]) {
                  this.amount[i] = Math.min(s, this.amount[i] + 0.18F);
                  this.quick[i] = (byte)(fast ? 1 : 0);
                  double rx = d > 0.001 ? wx / d : 1.0;
                  double rz = d > 0.001 ? wz / d : 0.0;
                  double px = rx * 0.7 + moveX * 0.3;
                  double pz = rz * 0.7 + moveZ * 0.3;
                  double pl = Math.sqrt(px * px + pz * pz);
                  this.dirX[i] = pl > 1.0E-4 ? (float)(px / pl) : 1.0F;
                  this.dirZ[i] = pl > 1.0E-4 ? (float)(pz / pl) : 0.0F;
               }
            }
         }
      }
   }
}
