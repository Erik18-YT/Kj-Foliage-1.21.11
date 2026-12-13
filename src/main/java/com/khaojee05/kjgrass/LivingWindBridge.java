package com.khaojee05.kjgrass;

import java.lang.reflect.Method;

final class LivingWindBridge {
   static String state = "not installed";
   private static boolean looked = false;
   private static Method dirM;
   private static Method hasM;
   private static double heading = Double.NaN;
   private static long lastNanos = 0L;
   static final double MAX_TURN = 0.6;
   static final double FILTER_SECONDS = 12.0;
   private static double filtered = Double.NaN;
   private static double turnPerSecond = 0.0;

   static boolean installed() {
      return KJGrassClient.platform.isModLoaded("livingwind");
   }

   static double heading() {
      return heading;
   }

   private static boolean link() {
      if (!looked) {
         looked = true;

         try {
            Class<?> c = Class.forName("com.macatmovie.livingwind.api.ClientWindApi", false, LivingWindBridge.class.getClassLoader());
            dirM = c.getMethod("directionDegrees");
            hasM = c.getMethod("hasWindState");
         } catch (Throwable var1) {
            dirM = null;
            hasM = null;
         }
      }

      return dirM != null && hasM != null;
   }

   static double headingOf(double d) {
      return ((d + 180.0) % 360.0 + 360.0) % 360.0;
   }

   static double ease(double h, double t, double dt) {
      double diff = (t - h + 540.0) % 360.0 - 180.0;
      double d = Math.max(0.0, dt);
      double step = diff * Math.min(1.0, d * 0.8);
      double cap = 0.6 * d;
      step = Math.max(-cap, Math.min(cap, step));
      return ((h + step) % 360.0 + 360.0) % 360.0;
   }

   static void update(GrassConfig cfg) {
      if (cfg == null || !installed()) {
         state = "not installed";
         heading = Double.NaN;
         filtered = Double.NaN;
         lastNanos = 0L;
      } else if (!cfg.livingWindSync) {
         state = "off (the grass keeps its own direction)";
         heading = Double.NaN;
         filtered = Double.NaN;
         lastNanos = 0L;
      } else if (!link()) {
         state = "on, but the API of Living Wind was not found (another version?)";
         heading = Double.NaN;
      } else {
         try {
            if (!(Boolean)hasM.invoke(null)) {
               state = "on, waiting for the wind of the world";
               heading = Double.NaN;
               filtered = Double.NaN;
               lastNanos = 0L;
               return;
            }

            double target = headingOf(((Float)dirM.invoke(null)).doubleValue());
            long now = System.nanoTime();
            double dt = lastNanos == 0L ? 0.0 : Math.min(0.25, (now - lastNanos) * 1.0E-9);
            lastNanos = now;
            if (Double.isNaN(filtered)) {
               filtered = target;
            } else {
               double diff = (target - filtered + 540.0) % 360.0 - 180.0;
               filtered = ((filtered + diff * (1.0 - Math.exp(-dt / 12.0))) % 360.0 + 360.0) % 360.0;
            }

            double before = heading;
            heading = Double.isNaN(heading) ? filtered : ease(heading, filtered, dt);
            if (!Double.isNaN(before) && dt > 0.0) {
               double d = (heading - before + 540.0) % 360.0 - 180.0;
               turnPerSecond = turnPerSecond + (Math.abs(d) / dt - turnPerSecond) * Math.min(1.0, dt * 0.2);
            }

            state = String.format(
               "on, following Living Wind (heading %.0f, its direction %.0f, turning %.2f deg/s of at most %.1f)",
               heading,
               ((Float)dirM.invoke(null)).doubleValue(),
               turnPerSecond,
               0.6
            );
         } catch (Throwable var11) {
            state = "on, but reading it failed: " + var11;
            heading = Double.NaN;
         }
      }
   }

   private LivingWindBridge() {
   }
}
