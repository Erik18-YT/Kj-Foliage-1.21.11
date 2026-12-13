package com.khaojee05.kjgrass;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.lang.reflect.Method;

final class PackBridge {
   private static boolean tried = false;
   private static boolean ok = false;
   static String state = "not tried";

   private PackBridge() {
   }

   static boolean available() {
      if (!tried) {
         tried = true;

         try {
            KjGpu.packFormat();
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            Class<?> program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
            Method assign = api.getMethod("assignPipeline", RenderPipeline.class, program);
            assign.invoke(instance, KjGpu.packGrass(), Enum.valueOf(program, "TERRAIN_CUTOUT"));
            assign.invoke(instance, KjGpu.packPlant(), Enum.valueOf(program, "TERRAIN_CUTOUT"));
            ok = true;
            state = "grass and plants assigned to the pack's terrain program";
         } catch (Throwable var4) {
            ok = false;
            state = "not available: " + var4;
            KJGrassClient.LOGGER.warn("KJ Foliage: shader pack mode is not available ({})", var4.toString());
         }
      }

      return ok;
   }
}
