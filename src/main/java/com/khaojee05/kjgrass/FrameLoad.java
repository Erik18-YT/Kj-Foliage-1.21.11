package com.khaojee05.kjgrass;

final class FrameLoad {
   private static long last = 0L;
   private static volatile double ema = 16.0;

   private FrameLoad() {
   }

   static void frame() {
      long now = System.nanoTime();
      if (last != 0L) {
         double ms = (now - last) / 1000000.0;
         if (ms < 1000.0) {
            ema = ema + (Math.min(ms, 500.0) - ema) * 0.1;
         }
      }

      last = now;
      Bench.frame();
   }

   static int cap(int base) {
      double e = ema;
      if (e > 100.0) {
         return 1;
      } else {
         return e > 50.0 ? Math.max(1, base / 2) : base;
      }
   }

   static double frameMs() {
      return ema;
   }
}
