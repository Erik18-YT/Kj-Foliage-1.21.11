package com.khaojee05.kjgrass;

import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

final class BuiltBlocks {
   static final byte NONE = 0;
   static final byte MADE = 1;
   static final byte FLAT = 2;
   private static final ConcurrentHashMap<Block, Byte> KIND = new ConcurrentHashMap<>();

   private BuiltBlocks() {
   }

   static byte kind(BlockState s) {
      Block b = s.getBlock();
      Byte k = KIND.get(b);
      if (k == null) {
         k = detect(b);
         KIND.put(b, k);
      }

      return k;
   }

   private static byte detect(Block b) {
      try {
         Identifier id = BuiltInRegistries.BLOCK.getKey(b);
         if (id == null) {
            return 0;
         } else if (GrassBlocks.isTerrainSlab(b)) {
            return 0;
         } else {
            String path = id.getPath();
            if (!path.equals("moss_carpet") && !path.equals("pale_moss_carpet")) {
               boolean made = false;
               boolean flat = false;

               for (String w : path.split("_")) {
                  switch (w) {
                     case "rail":
                     case "rails":
                     case "plate":
                     case "wire":
                     case "tripwire":
                     case "carpet":
                        flat = true;
                        break;
                     case "plank":
                     case "planks":
                     case "stairs":
                     case "stair":
                     case "slab":
                     case "wall":
                     case "fence":
                     case "gate":
                     case "door":
                     case "doors":
                     case "trapdoor":
                     case "brick":
                     case "bricks":
                     case "concrete":
                     case "terracotta":
                     case "lantern":
                     case "torch":
                     case "chest":
                     case "barrel":
                     case "table":
                     case "furnace":
                     case "bed":
                     case "sign":
                     case "glass":
                     case "pane":
                     case "lamp":
                     case "candle":
                     case "candles":
                     case "button":
                     case "lever":
                     case "campfire":
                     case "anvil":
                     case "bookshelf":
                     case "bale":
                     case "hay":
                     case "thatch":
                     case "roof":
                     case "tile":
                     case "tiles":
                     case "path":
                     case "scaffolding":
                     case "ladder":
                     case "chain":
                     case "hopper":
                     case "banner":
                     case "pot":
                     case "potted":
                     case "lectern":
                     case "loom":
                     case "smoker":
                     case "grindstone":
                     case "cauldron":
                     case "composter":
                     case "bell":
                     case "polished":
                     case "chiseled":
                     case "stripped":
                     case "wool":
                        made = true;
                  }
               }

               return (byte)(flat ? 2 : (made ? 1 : 0));
            } else {
               return 0;
            }
         }
      } catch (Throwable var11) {
         return 0;
      }
   }
}
