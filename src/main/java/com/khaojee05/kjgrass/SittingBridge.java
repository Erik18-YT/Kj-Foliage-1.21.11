package com.khaojee05.kjgrass;

import java.lang.reflect.Field;

final class SittingBridge {
   static String state = "not installed";
   private static boolean looked = false;
   private static Field animF;

   static boolean installed() {
      return KJGrassClient.platform.isModLoaded("sittingplus");
   }

   private static boolean link() {
      if (!looked) {
         looked = true;

         try {
            ClassLoader cl = SittingBridge.class.getClassLoader();
            Class<?> client = Class.forName("com.saltywater.sittingplus.SittingPlusClient", false, cl);
            animF = client.getDeclaredField("sitAnimationPlayer");
            animF.setAccessible(true);
         } catch (Throwable var2) {
            animF = null;
         }
      }

      return animF != null;
   }

   static boolean playing() {
      if (installed() && link()) {
         try {
            return animF.get(null) != null;
         } catch (Throwable var1) {
            return false;
         }
      } else {
         return false;
      }
   }
}
