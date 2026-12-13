package com.khaojee05.kjgrass;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class GrassBlocks {
   private static final ConcurrentHashMap<Block, Boolean> MOD_GRASS = new ConcurrentHashMap<>();
   private static final ConcurrentHashMap<Block, Byte> SLAB_KIND = new ConcurrentHashMap<>();
   private static final byte SLAB_NONE = 0;
   private static final byte SLAB_SOIL = 1;
   private static final byte SLAB_GRASS = 2;

   private GrassBlocks() {
   }

   static boolean is(BlockState s) {
      return s.is(Blocks.GRASS_BLOCK) || isModGrass(s) || isSlabGrass(s);
   }

   static boolean isSlabGrass(BlockState s) {
      return slabKind(s.getBlock()) == 2;
   }

   static boolean isTerrainSlab(Block b) {
      return slabKind(b) != 0;
   }

   private static byte slabKind(Block b) {
      Byte k = SLAB_KIND.get(b);
      if (k == null) {
         k = detectSlab(b);
         SLAB_KIND.put(b, k);
      }

      return k;
   }

   private static byte detectSlab(Block b) {
      try {
         if (!b.defaultBlockState().hasProperty(BlockStateProperties.SLAB_TYPE)) {
            return 0;
         } else {
            Identifier id = BuiltInRegistries.BLOCK.getKey(b);
            if (id != null && !"minecraft".equals(id.getNamespace())) {
               String p = id.getPath();
               if (!p.contains("stair")
                  && !p.contains("wall")
                  && !p.contains("fence")
                  && !p.contains("bale")
                  && !p.contains("hay")
                  && !p.contains("thatch")
                  && !p.contains("roof")
                  && !p.contains("brick")
                  && !p.contains("plank")
                  && !p.contains("tile")) {
                  boolean ground = p.contains("path") || p.contains("farmland");
                  boolean grass = p.contains("grass") || p.contains("lawn") || p.contains("turf");
                  if (!grass) {
                     for (String w : p.split("_")) {
                        if (w.equals("sod") || w.equals("meadow") || w.equals("pasture")) {
                           grass = true;
                           break;
                        }
                     }
                  }

                  if (grass && !ground && !p.contains("tall") && !p.contains("plant") && !p.contains("seed") && !p.contains("carpet") && !p.contains("layer")) {
                     return 2;
                  } else {
                     return (byte)(!ground
                           && !grass
                           && !p.contains("dirt")
                           && !p.contains("podzol")
                           && !p.contains("mycelium")
                           && !p.contains("coarse")
                           && !p.contains("rooted")
                           && !p.contains("mud")
                        ? 0
                        : 1);
                  }
               } else {
                  return 0;
               }
            } else {
               return 0;
            }
         }
      } catch (Throwable var9) {
         return 0;
      }
   }

   static boolean isModGrass(BlockState s) {
      Block b = s.getBlock();
      Boolean known = MOD_GRASS.get(b);
      if (known == null) {
         known = detect(b);
         MOD_GRASS.put(b, known);
      }

      return known;
   }

   private static boolean detect(Block b) {
      try {
         Identifier id = BuiltInRegistries.BLOCK.getKey(b);
         if (id != null && !"minecraft".equals(id.getNamespace())) {
            String p = id.getPath();
            boolean named = p.contains("grass") || p.contains("lawn") || p.contains("turf");
            if (!named) {
               for (String w : p.split("_")) {
                  if (w.equals("sod") || w.equals("meadow") || w.equals("pasture")) {
                     named = true;
                     break;
                  }
               }
            }

            if (!named) {
               return false;
            } else {
               return !p.contains("slab")
                     && !p.contains("stair")
                     && !p.contains("wall")
                     && !p.contains("fence")
                     && !p.contains("path")
                     && !p.contains("farmland")
                     && !p.contains("carpet")
                     && !p.contains("layer")
                     && !p.contains("bale")
                     && !p.contains("hay")
                     && !p.contains("thatch")
                     && !p.contains("roof")
                     && !p.contains("tall")
                     && !p.contains("plant")
                     && !p.contains("seed")
                     && !p.contains("pane")
                     && !p.contains("door")
                  ? b.defaultBlockState().isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP)
                  : false;
            }
         } else {
            return false;
         }
      } catch (Throwable var8) {
         return false;
      }
   }

   static int color(ClientLevel world, BlockPos pos) {
      try {
         BlockState st = world.getBlockState(pos);
         List<BlockTintSource> tints = Minecraft.getInstance().getBlockColors().getTintSources(st);
         if (tints != null && !tints.isEmpty() && tints.get(0) != null) {
            return tints.get(0).colorInWorld(st, world, pos) & 16777215;
         }

         if (!st.is(Blocks.GRASS_BLOCK)) {
            int mc = st.getMapColor(world, pos).col;
            if (mc != 0) {
               return mc & 16777215;
            }
         }
      } catch (Throwable var5) {
      }

      return BiomeColors.getAverageGrassColor(world, pos);
   }

   static int plantColor(ClientLevel world, BlockPos pos) {
      try {
         BlockState fern = Blocks.FERN.defaultBlockState();
         List<BlockTintSource> tints = Minecraft.getInstance().getBlockColors().getTintSources(fern);
         if (tints != null && !tints.isEmpty() && tints.get(0) != null) {
            return tints.get(0).colorInWorld(fern, world, pos) & 16777215;
         }
      } catch (Throwable var4) {
      }

      return BiomeColors.getAverageGrassColor(world, pos);
   }

   private static String hex(int c) {
      return String.format(Locale.ROOT, "%06X", c & 16777215);
   }

   static String describe(ClientLevel world, BlockPos feet) {
      StringBuilder sb = new StringBuilder();

      try {
         BlockPos g = feet;
         BlockState st = world.getBlockState(feet);

         for (int i = 0; i < 5 && !is(st); i++) {
            g = g.below();
            st = world.getBlockState(g);
         }

         sb.append("ground ")
            .append(BuiltInRegistries.BLOCK.getKey(st.getBlock()))
            .append(is(st) ? " (grass block or grass slab)" : " (NOT a grass block of this mod: stand on grass)");
         sb.append(" | biome ").append(world.getBiome(g).unwrapKey().map(Object::toString).orElse("?"));
         sb.append(" | biome colour #").append(hex(BiomeColors.getAverageGrassColor(world, g)));
         List<BlockTintSource> tints = Minecraft.getInstance().getBlockColors().getTintSources(st);
         sb.append(" | block colour ")
            .append(tints != null && !tints.isEmpty() && tints.get(0) != null ? "#" + hex(tints.get(0).colorInWorld(st, world, g)) : "none");
         int used = color(world, g);
         sb.append(" | tufts start from #").append(hex(used)).append(", after the pack texture #").append(hex(PackTint.apply(used, true)));

         try {
            sb.append(" | map colour #").append(hex(st.getMapColor(world, g).col)).append(" (used when the block has no colour of its own)");
         } catch (Throwable var8) {
            sb.append(" | map colour ?");
         }

         sb.append(" | PackTint ").append(PackTint.state());
      } catch (Throwable var9) {
         sb.append("error ").append(var9);
      }

      return sb.toString();
   }
}
