package com.khaojee05.kjgrass;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class ImpactField {
   public static final int MAX = 6;
   private static final float LIFE = 8.0F;
   public static final int LAND_SOFT = 0;
   public static final int LAND_HARD = 1;
   public static final int LAND_SLAM = 2;
   public static final int BLAST_SMALL = 3;
   public static final int BLAST_MEDIUM = 4;
   public static final int BLAST_LARGE = 5;
   public static final int BLAST_HUGE = 6;
   public static final int STOMP = 7;
   static final float[] U = new float[24];
   private final double[] ex = new double[6];
   private final double[] ez = new double[6];
   private final float[] born = new float[6];
   private final float[] amp = new float[6];
   private final int[] kind = new int[6];
   private final boolean[] live = new boolean[6];
   private float clock = 0.0F;
   private long lastNs = 0L;

   public void clear() {
      for (int i = 0; i < 6; i++) {
         this.live[i] = false;
      }

      this.update(null, null);
   }

   public void add(int k, double x, double z, float strength) {
      if (!(strength < 0.04F)) {
         int slot = -1;
         float oldest = -1.0F;

         for (int i = 0; i < 6; i++) {
            if (!this.live[i]) {
               slot = i;
               break;
            }

            float age = this.clock - this.born[i];
            if (age > oldest) {
               oldest = age;
               slot = i;
            }
         }

         this.live[slot] = true;
         this.ex[slot] = x;
         this.ez[slot] = z;
         this.born[slot] = this.clock;
         this.kind[slot] = Mth.clamp(k, 0, 7);
         this.amp[slot] = Math.min(strength, 0.97F);
      }
   }

   public void update(Minecraft mc, Vec3 cam) {
      long now = System.nanoTime();
      if (mc != null && this.lastNs != 0L && !mc.isPaused()) {
         this.clock = this.clock + Math.min(0.1F, (float)(now - this.lastNs) * 1.0E-9F);
      }

      this.lastNs = now;
      boolean off = cam != null && (KJGrassClient.config == null || !KJGrassClient.config.trample);

      for (int i = 0; i < 6; i++) {
         if (this.live[i] && (off || this.clock - this.born[i] > 8.0F)) {
            this.live[i] = false;
         }

         if (this.live[i] && cam != null) {
            U[i * 4] = (float)(this.ex[i] - cam.x);
            U[i * 4 + 1] = (float)(this.ez[i] - cam.z);
            U[i * 4 + 2] = this.clock - this.born[i];
            U[i * 4 + 3] = this.kind[i] + this.amp[i];
         } else {
            U[i * 4] = 0.0F;
            U[i * 4 + 1] = 0.0F;
            U[i * 4 + 2] = -1.0F;
            U[i * 4 + 3] = 0.0F;
         }
      }
   }

   static float[] snapshot(float dt) {
      return aged(U, dt);
   }

   static float[] aged(float[] u, float dt) {
      if (u == null) {
         return null;
      } else {
         float[] c = null;

         for (int i = 0; i < 6; i++) {
            if (u[i * 4 + 2] >= 0.0F) {
               if (c == null) {
                  c = new float[24];

                  for (int j = 0; j < 6; j++) {
                     c[j * 4 + 2] = -1.0F;
                  }
               }

               c[i * 4] = u[i * 4];
               c[i * 4 + 1] = u[i * 4 + 1];
               c[i * 4 + 2] = u[i * 4 + 2] + dt;
               c[i * 4 + 3] = u[i * 4 + 3];
            }
         }

         return c;
      }
   }

   public void landing(double x, double z, double speed, double mass) {
      double s = Math.sqrt(Math.max(0.04, mass)) * (speed - 0.35);
      if (!(speed < 0.65) && !(s < 0.2)) {
         int k = s < 0.5 ? 0 : (s < 1.1 ? 1 : 2);
         this.add(k, x, z, (float)Mth.clamp(0.14 + 0.27 * s, 0.14, 0.7));
      }
   }

   public void stomp(double x, double z, double mass) {
      this.add(7, x, z, (float)Mth.clamp(0.12 * Math.sqrt(mass), 0.18, 0.55));
   }

   public void explosion(Level level, double x, double y, double z, float power) {
      if (level != null) {
         int bx = Mth.floor(x);
         int bz = Mth.floor(z);
         int ground = level.getHeight(Types.MOTION_BLOCKING, bx, bz);
         if (!(y < ground - 6.0)) {
            double h = Math.max(0.0, y - ground);
            double reach = 3.0 + power;
            double lift = 1.0 / (1.0 + h / reach * (h / reach));
            int k = power <= 1.6F ? 3 : (power <= 4.5F ? 4 : (power <= 8.0F ? 5 : 6));
            this.add(k, x, z, (float)(Mth.clamp(0.25 + 0.06 * power, 0.22, 0.75) * lift));
         }
      }
   }

   public int liveCount() {
      int n = 0;

      for (int i = 0; i < 6; i++) {
         if (this.live[i]) {
            n++;
         }
      }

      return n;
   }

   static {
      for (int i = 0; i < 6; i++) {
         U[i * 4 + 2] = -1.0F;
      }
   }
}
