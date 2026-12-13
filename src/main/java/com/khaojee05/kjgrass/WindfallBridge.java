package com.khaojee05.kjgrass;

import net.minecraft.client.Minecraft;

final class WindfallBridge {
   static final int MAX_WAVES = 3;
   static final float[] U = new float[28];
   static final String[] NAMES = new String[]{"WfWind", "WfWave0", "WfWave1", "WfWave2", "WfWave3", "WfWave4", "WfWave5"};
   static String state = "not installed";
   static final double PIVOT_MOVE = 48.0;
   private static volatile boolean pivotSet = false;
   private static volatile double pvx;
   private static volatile double pvz;
   private static double pivA;
   private static double pivB;

   static boolean installed() {
      return KJGrassClient.platform.isModLoaded("windfall");
   }

   static double headingDeg(GrassConfig cfg) {
      if (cfg == null) {
         return 90.0;
      } else {
         if (cfg.livingWindSync) {
            double lw = LivingWindBridge.heading();
            if (!Double.isNaN(lw)) {
               return lw;
            }
         }

         return cfg.windDirection;
      }
   }

   private static double wrap4096(double v) {
      return v - 4096.0 * Math.floor(v / 4096.0);
   }

   private static double wrapDiff(double v) {
      return v - 4096.0 * Math.floor((v + 2048.0) / 4096.0);
   }

   static double nearX(double v) {
      return pivotSet ? pvx + wrapDiff(v - pvx) : wrap4096(v);
   }

   static double nearZ(double v) {
      return pivotSet ? pvz + wrapDiff(v - pvz) : wrap4096(v);
   }

   static float wrapNearX(double v) {
      return (float)nearX(v);
   }

   static float wrapNearZ(double v) {
      return (float)nearZ(v);
   }

   static void updatePivot(Minecraft mc, double wx, double wz) {
      double sx = -wz;
      if (mc != null && mc.player != null) {
         double cx = wrap4096(mc.player.getX());
         double cz = wrap4096(mc.player.getZ());
         if (!pivotSet) {
            pivotSet = true;
            pvx = cx;
            pvz = cz;
            pivA = cx * wx + cz * wz;
            pivB = cx * sx + cz * wx;
         } else {
            double dx = wrapDiff(cx - pvx);
            double dz = wrapDiff(cz - pvz);
            if (dx * dx + dz * dz > 2304.0) {
               pivA += dx * wx + dz * wz;
               pivB += dx * sx + dz * wx;
               pvx = cx;
               pvz = cz;
            }
         }
      }

      if (!pivotSet) {
         U[24] = 0.0F;
         U[25] = 0.0F;
      } else {
         U[24] = (float)(pivA - (pvx * wx + pvz * wz));
         U[25] = (float)(pivB - (pvx * sx + pvz * wx));
      }
   }

   static void update(Minecraft mc, GrassConfig cfg, float tickDelta) {
      LivingWindBridge.update(cfg);
      double h = Math.toRadians(headingDeg(cfg));
      U[0] = (float)Math.sin(h);
      U[1] = (float)(-Math.cos(h));
      U[2] = 0.25F;
      U[3] = 0.0F;
      updatePivot(mc, Math.sin(h), -Math.cos(h));
      if (!installed()) {
         state = "not installed";
      } else {
         boolean reading = KjWindApi.lastRead != 0L && System.nanoTime() - KjWindApi.lastRead < 3000000000L;
         state = reading
            ? "on, Windfall is reading the grass wind"
            : "installed, but Windfall has not read the wind (in a world? use the Windfall of this package)";
      }
   }

   private WindfallBridge() {
   }
}
