package com.khaojee05.kjgrass;

import com.google.common.collect.UnmodifiableIterator;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;

public final class PlantSet {
   public static final ThreadLocal<Boolean> BYPASS = ThreadLocal.withInitial(() -> Boolean.FALSE);
   private static volatile Map<BlockState, PlantSet.Info> infos = Map.of();
   private static final Set<BlockState> FAILED = ConcurrentHashMap.newKeySet();
   private static volatile boolean needReload = false;
   private static boolean applied = false;
   static volatile int count = 0;
   private static volatile boolean replaceFerns = false;
   private static volatile boolean hideGrass = false;
   private static volatile boolean grassFlagged = false;
   private static volatile boolean movePlants = true;
   private static boolean plantsMoved = true;
   private static volatile boolean staticWish = false;
   private static boolean staticApplied = false;
   private static volatile boolean modPlants = true;
   private static boolean modPlantsApplied = true;
   private static volatile int coverStates = 0;
   private static final AtomicInteger COVER_HITS = new AtomicInteger();
   private static final ConcurrentHashMap<BlockState, BlockState> NO_COVER = new ConcurrentHashMap<>();
   private static final String[] MOD_GRASS_NOT = new String[]{
      "seagrass",
      "block",
      "seed",
      "path",
      "bale",
      "hay",
      "thatch",
      "roof",
      "carpet",
      "slab",
      "stair",
      "wall",
      "layer",
      "pampas",
      "fence",
      "door",
      "pane",
      "torch",
      "sign"
   };
   private static volatile String lastFailure = "";

   private PlantSet() {
   }

   static boolean flagged(BlockState s) {
      return s instanceof KjPlantState k && k.kj$flagged();
   }

   static boolean coverFern(BlockState s) {
      return s instanceof KjPlantState k && k.kj$coverFern();
   }

   static int coverStates() {
      return coverStates;
   }

   static int coverHits() {
      return COVER_HITS.get();
   }

   private static <T extends Comparable<T>> boolean coverIs(BlockState s, Property<T> p, String name) {
      return name.equals(p.getName(s.getValue(p)));
   }

   private static <T extends Comparable<T>> BlockState noCover(BlockState s, Property<T> p) {
      for (T v : p.getPossibleValues()) {
         if ("none".equals(p.getName(v))) {
            return (BlockState)s.setValue(p, v);
         }
      }

      return s;
   }

   public static BlockState stripCover(BlockState s) {
      if (s instanceof KjPlantState k && k.kj$coverFern()) {
         BlockState r = NO_COVER.get(s);
         if (r == null) {
            Property<?> p = s.getBlock().getStateDefinition().getProperty("cover");
            r = p == null ? s : noCover(s, p);
            NO_COVER.put(s, r);
         }

         if (r != s) {
            COVER_HITS.incrementAndGet();
         }

         return r;
      } else {
         return s;
      }
   }

   static PlantSet.Info info(BlockState s) {
      return infos.get(s);
   }

   static boolean applied() {
      return applied;
   }

   static boolean fernsReplaced() {
      return applied && replaceFerns;
   }

   static boolean replacingFerns() {
      return replaceFerns;
   }

   static void setWishes(boolean hide, boolean move) {
      hideGrass = hide;
      movePlants = move;
   }

   static void setStaticGrassWish(boolean on) {
      staticWish = on;
   }

   static boolean staticGrass() {
      return applied && staticApplied && !plantsMoved;
   }

   static void setModPlantsWish(boolean on) {
      modPlants = on;
   }

   static boolean wishesApplied() {
      return grassFlagged == hideGrass && plantsMoved == movePlants && modPlantsApplied == modPlants && staticApplied == staticWish;
   }

   static boolean moving() {
      return applied && plantsMoved;
   }

   static boolean drawing() {
      return applied && (plantsMoved || staticApplied);
   }

   static boolean grassHidden() {
      return grassFlagged;
   }

   private static boolean isGrassPlant(BlockState s) {
      Identifier key = BuiltInRegistries.BLOCK.getKey(s.getBlock());
      String path = key.getPath();
      return !"minecraft".equals(key.getNamespace())
         ? isModGrassPlant(s, path)
         : path.equals("short_grass") || path.equals("grass") || path.equals("tall_grass");
   }

   private static boolean isModGrassPlant(BlockState s, String path) {
      if (!path.contains("grass")) {
         return false;
      } else {
         for (String no : MOD_GRASS_NOT) {
            if (path.contains(no)) {
               return false;
            }
         }

         try {
            return s.getFluidState().isEmpty() && !s.hasBlockEntity() && s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
         } catch (Throwable var6) {
            return false;
         }
      }
   }

   static boolean grassHideWorks() {
      BlockState g = ((Block)BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("minecraft", "short_grass"))).defaultBlockState();
      return flagged(g) && g.getRenderShape() == RenderShape.INVISIBLE;
   }

   static boolean takeoverWorks() {
      if (plantsMoved) {
         return hideWorks();
      } else {
         return !grassFlagged && !staticApplied ? true : grassHideWorks();
      }
   }

   static boolean hideWorks() {
      BlockState poppy = Blocks.POPPY.defaultBlockState();
      return flagged(poppy) && poppy.getRenderShape() == RenderShape.INVISIBLE;
   }

   static String lastFailure() {
      return lastFailure;
   }

   static void fail(BlockState s, String why) {
      if (FAILED.add(s)) {
         lastFailure = s + " (" + why + ")";
         if (s instanceof KjPlantState k) {
            k.kj$setFlagged(false);
         }

         needReload = true;
         KJGrassClient.LOGGER.warn("KJ Grass: no model captured for {} ({}), drawn by the game again", s, why);
      }
   }

   static boolean takeReload() {
      boolean r = needReload;
      needReload = false;
      return r;
   }

   static int apply(boolean on, boolean replace) {
      replaceFerns = on && replace;
      grassFlagged = hideGrass;
      plantsMoved = movePlants;
      modPlantsApplied = modPlants;
      staticApplied = staticWish;
      Map<BlockState, PlantSet.Info> map = new IdentityHashMap<>();
      NO_COVER.clear();
      int covers = 0;

      for (Block b : BuiltInRegistries.BLOCK) {
         Property<?> coverProp = replaceFerns && "windfall".equals(BuiltInRegistries.BLOCK.getKey(b).getNamespace())
            ? b.getStateDefinition().getProperty("cover")
            : null;
         UnmodifiableIterator var7 = b.getStateDefinition().getPossibleStates().iterator();

         while (var7.hasNext()) {
            BlockState s = (BlockState)var7.next();
            PlantSet.Info i;
            if (hideGrass && isGrassPlant(s)) {
               i = new PlantSet.Info(0.0F, s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF), true);
            } else {
               i = on && !FAILED.contains(s) ? classify(s) : null;
            }

            if (s instanceof KjPlantState k) {
               k.kj$setFlagged(i != null);
               boolean cf = coverProp != null && coverIs(s, coverProp, "fern");
               k.kj$setCoverFern(cf);
               if (cf) {
                  covers++;
               }
            }

            if (i != null) {
               map.put(s, i);
            }
         }
      }

      infos = map;
      applied = on;
      count = map.size();
      coverStates = covers;
      return count;
   }

   private static PlantSet.Info classify(BlockState s) {
      Block b = s.getBlock();
      if (!(b instanceof VegetationBlock)) {
         return null;
      } else if (s.getFluidState().isEmpty() && !s.hasBlockEntity()) {
         Identifier key = BuiltInRegistries.BLOCK.getKey(b);
         String path = key.getPath();
         if (!modPlants && !"minecraft".equals(key.getNamespace())) {
            return null;
         } else {
            boolean tall = s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF);
            if (!path.equals("short_grass") && !path.equals("grass") && !path.equals("tall_grass")) {
               if (!path.contains("seagrass")
                  && !path.contains("kelp")
                  && !path.contains("lily_pad")
                  && !path.contains("azalea")
                  && !path.contains("dripleaf")
                  && !path.contains("vine")
                  && !path.contains("propagule")) {
                  if (!replaceFerns || !path.equals("fern") && !path.equals("large_fern")) {
                     if (!movePlants) {
                        return null;
                     } else {
                        float amp;
                        if (path.contains("mushroom")) {
                           amp = 0.06F;
                        } else if (path.contains("fungus")) {
                           amp = 0.08F;
                        } else if (b instanceof SaplingBlock || path.contains("sapling")) {
                           amp = 0.22F;
                        } else if (path.contains("roots") || path.contains("sprouts")) {
                           amp = 0.35F;
                        } else if (path.equals("dead_bush")) {
                           amp = 0.45F;
                        } else if (path.contains("stem")) {
                           amp = 0.35F;
                        } else if (path.equals("sweet_berry_bush")) {
                           amp = 0.3F;
                        } else if (path.equals("pink_petals")) {
                           amp = 0.15F;
                        } else if (path.equals("pitcher_crop")) {
                           amp = 0.4F;
                        } else if (b instanceof CropBlock) {
                           amp = 0.5F;
                        } else if (path.equals("fern")) {
                           amp = 1.0F;
                        } else if (path.equals("large_fern")) {
                           amp = 0.8F;
                        } else if (b instanceof FlowerBlock) {
                           amp = 0.65F;
                        } else {
                           if (!tall) {
                              return null;
                           }

                           amp = 0.52F;
                        }

                        return new PlantSet.Info(amp, tall, false, path.equals("fern") || path.equals("large_fern"));
                     }
                  } else {
                     return new PlantSet.Info(0.0F, path.equals("large_fern"), true);
                  }
               } else {
                  return null;
               }
            } else if (!"minecraft".equals(key.getNamespace())) {
               return null;
            } else if (movePlants) {
               return new PlantSet.Info(tall ? 0.85F : 0.95F, tall, false, true);
            } else {
               return staticApplied ? new PlantSet.Info(0.0F, tall, false, true) : null;
            }
         }
      } else {
         return null;
      }
   }

   record Info(float amp, boolean tall, boolean replaced, boolean grassy) {
      Info(float amp, boolean tall) {
         this(amp, tall, false, false);
      }

      Info(float amp, boolean tall, boolean replaced) {
         this(amp, tall, replaced, false);
      }
   }
}
