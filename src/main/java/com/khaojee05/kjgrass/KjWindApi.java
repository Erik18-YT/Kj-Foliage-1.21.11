package com.khaojee05.kjgrass;

public final class KjWindApi {
   static volatile long lastRead = 0L;

   private KjWindApi() {
   }

   public static int version() {
      return 1;
   }

   public static boolean active() {
      GrassConfig cfg = KJGrassClient.config;
      GrassManager m = KJGrassClient.manager;
      return cfg != null && m != null && cfg.enabled && m.windRunning();
   }

   public static double[] sample(double x, double z) {
      GrassManager m = KJGrassClient.manager;
      if (!active()) {
         return null;
      } else {
         lastRead = System.nanoTime();
         return m.windAt(x, z);
      }
   }
}
