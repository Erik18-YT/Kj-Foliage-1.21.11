package com.khaojee05.kjgrass;

final class PlantAtlas {
   static final int BASE = 280;
   static final int SPRITES = 32;
   static final String[] NAMES = new String[]{
      "yfan_0",
      "yfan_1",
      "yfan_2",
      "pspr_0",
      "pspr_1",
      "pspr_2",
      "pspr_3",
      "pspr_4",
      "gcl_0",
      "gcl_1",
      "gcl_2",
      "jungle_c0",
      "jungle_c1",
      "jungle_c2",
      "mu_red",
      "mu_brn",
      "mu_sar",
      "mu_sab",
      "mu_sbr",
      "mu_sbb",
      "mu_stem",
      "mu_pale",
      "mu_top",
      "jungle2_c0",
      "jungle2_c1",
      "jungle2_c2",
      "aloc_c0",
      "aloc_c1",
      "aloc_c2",
      "reed_0",
      "reed_1",
      "reed_2"
   };

   static int region(int sprite, boolean smooth, boolean right) {
      return 280 + 4 * sprite + (smooth ? 2 : 0) + (right ? 1 : 0);
   }

   private PlantAtlas() {
   }
}
