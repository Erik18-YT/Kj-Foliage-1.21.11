package com.khaojee05.kjgrass;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

final class Bench {
   private static final String[] NAMES = new String[]{
      "no grass drawn (the game alone)",
      "grass as it is",
      "wind forced off",
      "only LOD0 (the nearest)",
      "only LOD1",
      "only LOD2 and farther",
      "grass as it is (again)"
   };
   private static final long WARM_NS = 1500000000L;
   private static final long MIN_NS = 4000000000L;
   private static final long MAX_NS = 12000000000L;
   private static final int MIN_FRAMES = 12;
   private static volatile int phase = -1;
   private static long phaseStart;
   private static long lastFrame;
   private static final List<Double> times = new ArrayList<>();
   private static final double[] medians = new double[NAMES.length];
   private static final int[] cols = new int[NAMES.length];
   private static final long[] verts = new long[NAMES.length];
   private static int lastCols;
   private static long lastVerts;

   private Bench() {
   }

   static boolean running() {
      return phase >= 0;
   }

   static boolean skip(int tier) {
      switch (phase) {
         case 0:
            return true;
         case 1:
         case 2:
         default:
            return false;
         case 3:
            return tier != 0;
         case 4:
            return tier != 1;
         case 5:
            return tier < 2;
      }
   }

   static boolean windOff() {
      return phase == 2;
   }

   static void noteDraw(int columns, long vertices) {
      lastCols = columns;
      lastVerts = vertices;
   }

   static void start() {
      Arrays.fill(medians, 0.0);
      times.clear();
      phase = 0;
      long now = System.nanoTime();
      phaseStart = now;
      lastFrame = 0L;
      say("KJ Foliage bench: " + NAMES.length + " steps, about a minute. Stand still, do not touch the mouse.");
   }

   static void frame() {
      int p = phase;
      if (p >= 0) {
         long now = System.nanoTime();
         if (lastFrame != 0L && now - phaseStart > 1500000000L) {
            times.add((now - lastFrame) / 1000000.0);
         }

         lastFrame = now;
         long elapsed = now - phaseStart;
         if (elapsed >= 12000000000L || elapsed >= 5500000000L && times.size() >= 12) {
            double[] a = times.stream().mapToDouble(Double::doubleValue).sorted().toArray();
            medians[p] = a.length == 0 ? 0.0 : a[a.length / 2];
            cols[p] = lastCols;
            verts[p] = lastVerts;
            times.clear();
            phaseStart = now;
            lastFrame = 0L;
            if (p + 1 >= NAMES.length) {
               phase = -1;
               report();
            } else {
               phase = p + 1;
            }
         }
      }
   }

   private static String line(int i) {
      double ms = medians[i];
      String f = ms > 0.0 ? String.format(Locale.ROOT, "%.0f ms = %.1f fps", ms, 1000.0 / ms) : "no frames";
      String v = i != 0 && cols[i] != 0 ? String.format(Locale.ROOT, " (%d columns, %.2f M vertices)", cols[i], verts[i] / 1000000.0) : "";
      return i + 1 + ". " + NAMES[i] + ": " + f + v;
   }

   private static void report() {
      say("KJ Foliage bench, median time of a frame:");

      for (int i = 0; i < NAMES.length; i++) {
         say(line(i));
      }

      if (cols[1] > 0 && cols[3] == cols[1] && cols[4] == cols[1] && cols[5] == cols[1]) {
         say(
            "WARNING: the grass drawn did not change from step to step (a shader pack on?). These times do NOT measure the grass. Compare the frame rate with /kjgrass enabled false and true instead."
         );
      }

      double base = medians[0];
      double all = (medians[1] + medians[NAMES.length - 1]) / 2.0;
      if (base > 0.0 && all > 0.0) {
         say(String.format(Locale.ROOT, "The grass costs about %.0f ms of %.0f ms (the game alone: %.0f ms = %.1f fps).", all - base, all, base, 1000.0 / base));
      }
   }

   private static void say(String s) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         mc.player.sendSystemMessage(Component.literal(s));
      }
   }
}
