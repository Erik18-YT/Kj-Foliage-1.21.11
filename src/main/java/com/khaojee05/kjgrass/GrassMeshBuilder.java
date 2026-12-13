package com.khaojee05.kjgrass;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicIntegerArray;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class GrassMeshBuilder {
   public static final int TIER_NEAR = 0;
   public static final int TIER_LITE = 1;
   public static final int TIER_MID = 2;
   public static final int TIER_MIDFAR = 3;
   public static final int TIER_FAR = 4;
   public static final int TIER_IMP = 5;
   static final int[] KEEP = new int[]{16, 16, 16, 10, 5, 0};
   private static final float[] WMUL = new float[]{1.0F, 1.0F, 1.0F, 1.2F, 1.6F, 1.0F};
   private static final ConcurrentLinkedQueue<ByteBuffer> POOL = new ConcurrentLinkedQueue<>();
   private static final String[] MASK_NEAR = new String[]{
      ".........#..............",
      ".........##.............",
      ".....##...##......#.....",
      "......##..##.....##.....",
      ".......#..##.....##.....",
      ".......#..##......#.....",
      "#......#..##.#....##..#.",
      "#..#...#..##..#...##..#.",
      "#..#.#.#..##..##..##..##",
      ".#.#.###..##..##...#.###",
      ".#.#.##..###.###...#.###",
      ".###.##.####.###..#####.",
      "..####.#####.###.######.",
      "..##########.###.#####..",
      "...#############.####...",
      ".....##########.###....."
   };
   private static final String[] MASK_MID = new String[]{
      "............", "...#.#......", "...#.#...#..", "...#.#...#..", "...#.#.#.#.#", ".#######.###", ".##########.", ".##########."
   };
   private static final String[] MASK_FAR = new String[]{"......", "......", ".###.#", ".####."};
   private static final float HEIGHT_SHADE = 0.3F;
   private static final float HEIGHT_OPEN = 0.58F;
   private static final float BRIGHTNESS = 0.684F;
   private static final float PACK_BRIGHTNESS = 0.684F;
   private static final float[] PIXEL_RAMP = new float[]{0.5F, 0.6F, 0.72F, 0.85F, 0.97F, 1.07F};
   private static final float[] BAND_EDGE = new float[]{0.0F, 0.1F, 0.22F, 0.36F, 0.52F, 0.72F, 1.0F};
   private static final int VARIANTS = 8;
   private static final float GROUND_PH_LO = 0.7F;
   private static final float GROUND_ASPECT = 2.4F;
   private static final boolean GROUND_CARDS = false;
   private static final float GROUND_H0 = 0.34F;
   private static final float GROUND_H1 = 0.34F;
   private static final float GROUND_PH_HI = 1.0F;
   private static final float SHADE_STEP = 0.16F;
   private static final float TIP_HIGHLIGHT = 0.2F;
   private static final float[][][][] RUNS_NEAR = runTable(MASK_NEAR, 2);
   private static final float[][][][] RUNS_MID = runTable(MASK_MID, 2);
   private static final float[][][][] RUNS_FAR = runTable(MASK_FAR, 1);
   private static final float REF_PH_NEAR = 0.62F;
   private static final float SMALL_PH = 0.5F;
   private static final float UNDER_K = 0.4F;
   private static final float UNDER_Q0 = 0.35F;
   private static final float UNDER_QW = 0.3F;
   private static final float UNDER_MIN = 0.31F;
   private static final float UNDER_MAX = 0.46F;
   private static final float STYLE_REF_PH = 0.6F;
   private static final float STYLE_MIN_PH = 0.2F;
   private static final float PIX_SMALL = 0.04F;
   private static final float SMALL_WIDE = 1.12F;
   private static final float LEAF_SCALE = 1.0F;
   private static final float LEAF_COUNT_K = 1.0F;
   private static final int MOSS_ROWS = 9;
   private static final float MOSS_W0 = 0.9F;
   private static final float MOSS_W1 = 0.4F;
   private static final float MOSS_COUNT_K = 0.6F;
   private static final float SMALL_COUNT_K = 0.8F;
   private static final float SMALL_EXTRA_W = 1.0F;
   private static final float SHORT_LEN_K = 1.0F;
   private static final float SOFT_BASE = 0.6F;
   private static final float SOFT_TIP = 1.1F;
   private static final float SOFT_LIN = 0.7F;
   private static final int MOSS_TEX_ROWS = 15;
   private static final int SMALL_TEX_EXTRA = 3;
   private static final int MOSS_BANDS = 3;
   private static final int SMALL_BANDS = 4;
   private boolean gradSoft = false;
   private static final float GRAD_BASE = 0.74F;
   private static final float GRAD_RISE = 0.65F;
   private static final float GRAD_TIP = 1.06F;
   private static final float GRAD_TOP_AT = 0.92F;
   private static final float GRAD_HUE = 0.0F;
   private boolean gradOn = false;
   private GroundBlend.Face groundFace;
   private GroundBlend.Face curGround;
   private boolean blendNow = false;
   private float blendF = 0.0F;
   private float blendK = 1.0F;
   private float curGx;
   private float curGz;
   private final float[] groundRat = new float[3];
   private final float[] groundLvl = new float[]{1.0F, 1.0F, 1.0F};
   private static final int CROP_MIN = 5;
   private static final int CROP_MAX = 15;
   private static final float[][][][] RUNS_CROP = cropTable();
   private static final float[][][] RUNS_MID_SPROUT = sproutTable();
   private static volatile Block grassLayer;
   private static volatile boolean layerLooked;
   private static final ConcurrentHashMap<Block, Optional<IntegerProperty>> LAYER_PROPS = new ConcurrentHashMap<>();
   private final ClientLevel world;
   private final GrassConfig cfg;
   private final int tier;
   private ByteBuffer out;
   private final boolean packMode;
   private final boolean tex;
   private final boolean decorOn;
   private final float atlasU;
   private final float atlasV;
   private final float originX;
   private final float originZ;
   private int light;
   private float tuftBias;
   private float planeSeedF;
   private float cvNow;
   private float tintR = 1.0F;
   private float tintG = 1.0F;
   private float tintB = 1.0F;
   private float flowerAmt;
   private float flowerR;
   private float flowerG;
   private float flowerB;
   static volatile boolean debugDecor = false;
   private float curSeedAge;
   private float flowerBand = 1.0F;
   private int curRank;
   private int minYSeen = Integer.MAX_VALUE;
   private int maxYSeen = Integer.MIN_VALUE;
   private int vertexCount = 0;
   private float decorThick = 1.0F;
   private boolean decorFlip = false;
   private static final int TOP_B = 6;
   private static final int BUILT_R = 6;
   private static final float BUILT_FULL = 2.0F;
   private static final float BUILT_END = 6.5F;
   private static final int[] RING_DX = new int[]{3, -3, 0, 0, 2, -2, 2, -2};
   private static final int[] RING_DZ = new int[]{0, 0, 3, -3, 2, 2, -2, -2};
   private final int[] ringBuf = new int[8];
   private static final float FRINGE_W = 1.7F;
   private static final float FRINGE_MIN = 0.14F;
   private final int[] frX = new int[25];
   private final int[] frZ = new int[25];
   private int frN = 0;
   private float curMoist;
   private float curConv;
   private float curEdge = 1.0F;
   private boolean curShelter;
   private final float[] mossFx = new float[12];
   private final float[] mossFz = new float[12];
   private final int[] mossFs = new int[12];
   private int mossFn;
   private float curRoom = 99.0F;
   private float curBuilt;
   private boolean curFlat;
   private float curFrost = 0.0F;
   private float curCool = 0.0F;
   private float frostNow = 0.0F;
   private float curGrowth = 1.0F;
   private float curTallCond = 1.0F;
   private int curSteps = 0;
   private float curCc = 0.0F;
   private final MutableBlockPos sMp = new MutableBlockPos();
   private static final int[] SIDE_DX = new int[]{-1, 1, 0, 0};
   private static final int[] SIDE_DZ = new int[]{0, 0, -1, 1};
   private int nOkKnown = 0;
   private float curTop = 1.0F;
   private boolean curSlab = false;
   private final float[] gnd = new float[9];
   private int gKnown = 0;
   private final MutableBlockPos gMp = new MutableBlockPos();
   private boolean blkImp;
   private boolean blkTufts = true;
   private static final int CLR_MAX = 20;
   private static final float CLR_CLOVER_BASE = 0.12F;
   private static final float CLR_CLOVER_SHORT = 0.5F;
   private static final float CLR_CLOVER_COVER = 0.8F;
   private static final float CLR_CLOVER_RIM = 0.9F;
   private static final float CLR_BUSH_RIM = 1.0F;
   private static final float SKIRT_W = 1.7F;
   private static final float SKIRT_MIN = 0.28F;
   private static final int OPEN_R = 3;
   private final float[] clrX = new float[20];
   private final float[] clrZ = new float[20];
   private final float[] clrRX = new float[20];
   private final float[] clrRZ = new float[20];
   private final float[] clrC = new float[20];
   private final float[] clrS = new float[20];
   private final float[] clrStr = new float[20];
   private final boolean[] clrBush = new boolean[20];
   private int clrN = 0;
   private static final float[] V_Q = new float[]{
      -0.0387F,
      0.1948F,
      0.2362F,
      0.2653F,
      0.2884F,
      0.3082F,
      0.3258F,
      0.3418F,
      0.3567F,
      0.3707F,
      0.384F,
      0.3969F,
      0.4091F,
      0.4211F,
      0.4328F,
      0.4442F,
      0.4555F,
      0.4666F,
      0.4776F,
      0.4885F,
      0.4994F,
      0.5104F,
      0.5213F,
      0.5323F,
      0.5434F,
      0.5547F,
      0.5661F,
      0.5778F,
      0.5898F,
      0.6022F,
      0.615F,
      0.6284F,
      0.6425F,
      0.6574F,
      0.6734F,
      0.691F,
      0.7108F,
      0.7341F,
      0.7629F,
      0.8043F,
      1.0254F
   };
   private static final float[] CLASS_Q = new float[]{0.0F, 0.1F, 0.16F, 0.22F, 0.4F, 0.5F, 0.62F, 0.8F, 0.88F, 0.94F, 1.0F};
   private static final float[] CLASS_H = new float[]{0.13F, 0.17F, 0.23F, 0.32F, 0.42F, 0.52F, 0.66F, 0.88F, 1.05F, 1.3F, 1.6F};
   private static final float[] CLASS_H_OPEN = new float[]{0.17F, 0.3F, 0.44F, 0.62F, 0.84F, 0.98F, 1.1F, 1.22F, 1.38F, 1.52F, 1.62F};
   private static final float OPEN_TALL = 1.0F;
   private static final float[] DENS_Q = new float[]{0.0F, 0.1F, 0.3F, 0.5F, 0.9F, 1.0F};
   private static final float[] DENS_K = new float[]{1.8F, 1.8F, 1.35F, 1.0F, 0.95F, 0.9F};
   private static final float MOSS_H = 0.3F;
   private static final float MOSS_OLD_SHARE = 1.0F;
   private static final float HCLASS_MID = 0.62F;
   private static final float HEIGHT_VAR_K = 0.88F;
   private static final float COLOR_VAR_K = 0.9F;
   private static final float CLASS_MIX = 0.22F;
   private static final float FERN_R_MIN = 0.5F;
   private static final float FERN_R_MAX = 1.3F;
   private static final float FERN_TALL = 1.25F;
   private static final int[] FERN_ROWS_NEAR = new int[]{0, 1, 2, 3, 4, 5};
   private static final int[] FERN_ROWS_SMALL = new int[]{0, 2, 3, 4, 5};
   private static final int[] FERN_ROWS_LITE = new int[]{0, 3, 5};
   private static final int[] FERN_ROWS_MID = new int[]{0, 5};
   private final int[] fernCol = new int[18];
   private static final float[][] FERN_VARIETY = new float[][]{
      {1.0F, 1.0F, 1.0F}, {0.94F, 1.0F, 1.03F}, {1.06F, 1.02F, 0.92F}, {0.9F, 0.95F, 0.96F}, {1.03F, 1.01F, 0.94F}
   };
   private static final int BIO_OTHER = 0;
   private static final int BIO_DESERT = 1;
   private static final int BIO_BADLANDS = 2;
   private static final int BIO_SAVANNA = 3;
   private static final int BIO_FOREST = 4;
   private static final int BIO_DARK = 5;
   private static final int BIO_TAIGA = 6;
   private static final int BIO_JUNGLE = 7;
   private static final int BIO_SPARSE = 8;
   private static final int BIO_SWAMP = 9;
   private static final int BIO_RIVER = 10;
   private static final int BIO_NONE = 11;
   private static final float[][] BIO_PATCH = new float[][]{
      {0.0F, 0.0F, 0.0F, 0.0F, 0.0F},
      {0.46F, 0.0F, 0.24F, 0.0F, 0.0F},
      {0.36F, 0.0F, 0.28F, 0.0F, 0.0F},
      {0.16F, 0.0F, 0.3F, 0.0F, 0.0F},
      {0.0F, 0.5F, 0.0F, 0.0F, 0.3F},
      {0.0F, 0.8F, 0.0F, 0.0F, 0.52F},
      {0.0F, 0.0F, 0.0F, 0.0F, 0.0F},
      {0.0F, 0.45F, 0.0F, 0.85F, 0.45F},
      {0.0F, 0.25F, 0.0F, 0.55F, 0.3F},
      {0.0F, 0.7F, 0.0F, 0.0F, 0.6F},
      {0.0F, 0.35F, 0.0F, 0.0F, 0.52F},
      {0.0F, 0.0F, 0.0F, 0.0F, 0.0F}
   };
   private static final int PATCH_KINDS = 5;
   private static final float[] BIO_REED = new float[]{0.42F, 0.34F, 0.3F, 0.42F, 0.46F, 0.4F, 0.4F, 0.5F, 0.46F, 0.92F, 0.88F, 0.0F};
   private static final float[] PATCH_DENS = new float[]{1.4F, 8.0F, 0.55F, 2.6F, 2.6F};
   private static final float BIG_COMPANY = 0.8F;
   private static final int PCELL = 12;
   private static final int RCELL = 10;
   private static final float RCLUMP = 2.8F;
   private static final float[] KIND_GAP = new float[]{0.55F, 0.28F, 0.78F, 0.31F, 0.34F};
   private static final float[] PLANT_WIND = new float[]{0.6F, 0.3F, 0.5F, 0.6F, 0.6F, 0.85F, 0.0F};
   private static final int REED_BASE = 9551193;
   private static final float[] PLANT_TONE = new float[]{1.0F, 0.94F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F};
   private static final TagKey<Biome> TAG_DESERT = TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("c", "is_desert"));
   private static final TagKey<Biome> TAG_SWAMP = TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("c", "is_swamp"));
   private static final TagKey<Biome> TAG_JUNGLE = TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("c", "is_jungle"));
   private final int[] plantRowSel = new int[16];
   private final int[] plantRowCol = new int[16];
   private static final float[] BIO_CLASS_K = new float[]{1.0F, 1.0F, 1.0F, 1.0F, 0.65F, 0.5F, 0.75F, 0.8F, 0.9F, 0.85F, 1.0F, 1.0F};
   private final HashMap<Long, Integer> bioCellKind = new HashMap<>();
   private static final float[] BIO_FERN_K = new float[]{0.0F, 0.0F, 0.0F, 0.0F, 0.85F, 1.0F, 1.0F, 1.0F, 0.7F, 0.6F, 0.2F, 0.5F};
   private static final int NOT_FOUND = Integer.MIN_VALUE;
   private final byte[] plantClaim = new byte[256];
   private int claimX0;
   private int claimZ0;
   private boolean claimOn;
   private int plN;
   private float[] plX = new float[192];
   private float[] plZ = new float[192];
   private float[] plRoot = new float[192];
   private float[] plSy = new float[192];
   private int[] plGy = new int[192];
   private int[] plLy = new int[192];
   private int[] plKind = new int[192];
   private int[] plMi = new int[192];
   private int[] plHs = new int[192];
   private float[] plYaw = new float[192];
   private int ptN;
   private final float[] ptX = new float[400];
   private final float[] ptZ = new float[400];
   private final float[] ptR = new float[400];
   private final int[] ptKind = new int[400];
   private final int[] ptMi = new int[400];
   private final int[] ptHc = new int[400];
   private static final AtomicIntegerArray PLANT_STAT = new AtomicIntegerArray(42);
   private static final int[] TREE_DX = new int[]{0, 4, -4, 0, 0, 6, -6, 3, -3, 3, -3, 7, -7, 0, 0, 5};
   private static final int[] TREE_DZ = new int[]{0, 0, 0, 4, -4, 3, -3, 6, -6, -6, 6, 0, 0, 7, -7, -5};
   private static final float MUSH_MORE = 1.8F;
   private static final float MUSH_THICK_K = 0.7F;
   private static final float MUSH_TREE_MIN = 0.72F;
   private static final float MUSH_TREE_VAR = 0.26F;
   private static final int[] SHELF_TINT = new int[]{16777215, 16048844, 15256744, 16773340, 15653568, 16308408};
   private static final int[] MDX = new int[]{1, -1, 0, 0};
   private static final int[] MDZ = new int[]{0, 0, 1, -1};
   private static final float MUSH_FLOOR = 0.12F;
   private static final float MUSH_FLOOR_MAX = 0.6F;
   private static final float[] LVL_DX = new float[]{1.0F, -1.0F, 0.0F, 0.0F, 0.7071F, -0.7071F, 0.7071F, -0.7071F};
   private static final float[] LVL_DZ = new float[]{0.0F, 0.0F, 1.0F, -1.0F, 0.7071F, 0.7071F, -0.7071F, -0.7071F};
   private static final int[] DEBUG_FLOWER = new int[]{255, 230, 0};
   private static final int[][] TINY_COL = new int[][]{
      {246, 245, 238}, {246, 245, 238}, {246, 245, 238}, {246, 245, 238}, {244, 236, 204}, {246, 228, 150}, {238, 184, 204}, {238, 184, 204}, {196, 176, 232}
   };
   private static final int CP_CELL = 3;
   private static final float CP_COLONY_AT = 0.28F;
   private static final float CP_BASE = 0.72F;
   private static final float CP_PRESENCE = 3.0F;
   private static final float CP_PLANTS = 40.0F;
   private static final float CP_BUILT_PRESENCE = 0.75F;
   private static final float CP_FLOWER_CUT = 0.9F;
   private static final float CP_FOREST = 0.85F;
   private static final float CP_WILD = 0.38F;
   private float cpX;
   private float cpZ;
   private float cpRX;
   private float cpRZ;
   private boolean cpBuiltOnly;
   private boolean cpForestOnly;
   private int cpSeed;
   private static final int BP_CELL = 3;
   private static final float BP_MARGIN = 0.6F;
   private static final float BP_FIELD_AT = 0.64F;
   private static final float BP_FIELD_W = 0.14F;
   private static final float BP_OWN_PRES = 0.75F;
   private static final float BP_FLOWER_PRES = 0.25F;
   private static final float BP_FOREST_CELLS = 0.45F;
   private static final float FIELD_LOW_BUSH = 0.8F;
   private static final float FIELD_LOW_FLOWER = 0.15F;
   private static final float BP_CLASS_FIELD = 0.2F;
   private static final float BP_CLASS_FOREST = 0.45F;
   private boolean bpForestOnly;
   private static final float BP_CLOVER_KEEP = 0.65F;
   private static final float BP_SMALL = 0.35F;
   private static final float BP_MEDIUM = 0.4F;
   private static final float BP_GAP = 1.08F;
   private static final float BP_PLANTS = 120.0F;
   private static final float BP_LOBE = 0.22F;
   private static final float BP_AMAX = 2.5F;
   private static final float BP_STRAY_R = 1.15F;
   private static final float BP_FLOWERED = 0.35F;
   private static final float BP_FLOWER_RATE = 0.05F;
   private static final int[] BP_FL_SPECIES = new int[]{0, 1, 2, 3, 4, 8};
   private float bpX;
   private float bpZ;
   private float bpRX;
   private float bpRZ;
   private int bpSeed;
   private HashMap<Long, GrassMeshBuilder.BushP> bpCache;
   private static final int FP_CELL = 5;
   private static final float FLOWER_FIELD_GROW = 0.55F;
   private static final int[][][] SP_COL = new int[][][]{
      {{246, 245, 238}, {250, 248, 240}, {244, 236, 204}},
      {{248, 206, 52}, {244, 190, 40}, {250, 222, 92}},
      {{236, 150, 190}, {226, 120, 168}, {244, 182, 206}},
      {{170, 130, 215}, {140, 110, 205}, {196, 160, 230}},
      {{100, 140, 230}, {132, 172, 242}, {80, 112, 212}},
      {{224, 56, 44}, {238, 98, 40}, {246, 142, 50}},
      {{248, 247, 240}, {244, 240, 224}, {250, 236, 236}},
      {{240, 196, 48}, {246, 214, 80}, {232, 168, 40}},
      {{250, 236, 242}, {240, 200, 214}, {246, 246, 236}}
   };
   private static final float[] SP_SZ0 = new float[]{0.42F, 0.55F, 0.85F, 0.65F, 0.7F, 1.1F, 1.2F, 1.15F, 0.4F};
   private static final float[] SP_SZ1 = new float[]{0.6F, 0.85F, 1.15F, 0.95F, 1.0F, 1.55F, 1.6F, 1.55F, 0.55F};
   private static final float[] SP_SINK0 = new float[]{0.65F, 0.2F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7F};
   private static final float[] SP_SINK1 = new float[]{0.8F, 0.4F, 0.05F, 0.15F, 0.05F, 0.0F, 0.0F, 0.0F, 0.85F};
   private static final float[] SP_R0 = new float[]{0.9F, 0.8F, 0.8F, 0.8F, 0.7F, 0.8F, 0.8F, 0.8F, 0.9F};
   private static final float[] SP_R1 = new float[]{1.8F, 1.6F, 1.5F, 1.5F, 1.3F, 1.5F, 1.6F, 1.4F, 1.7F};
   private static final float[] SP_DENS = new float[]{3.4F, 3.0F, 2.0F, 2.4F, 2.0F, 1.3F, 1.2F, 1.2F, 3.0F};
   private static final float[] SP_W = new float[]{1.3F, 1.2F, 1.0F, 1.0F, 0.8F, 0.7F, 0.8F, 0.6F, 0.9F};
   private static final float SP_W_SUM = 8.3F;
   private int packR;
   private int packG;
   private int packB;
   private static final float[][] SEED_RAMP = new float[][]{
      {0.0F, 250.0F, 248.0F, 238.0F},
      {0.22F, 244.0F, 236.0F, 204.0F},
      {0.38F, 230.0F, 210.0F, 146.0F},
      {0.55F, 206.0F, 172.0F, 112.0F},
      {0.76F, 168.0F, 126.0F, 82.0F},
      {1.0F, 132.0F, 94.0F, 62.0F}
   };
   private boolean lvlNow = false;
   private final long[] lvlKey = new long[64];
   private final float[] lvlVal = new float[192];
   private final byte[] lvlOk = new byte[64];

   private static ByteBuffer acquire() {
      ByteBuffer b = POOL.poll();
      if (b == null) {
         b = ByteBuffer.allocateDirect(1048576).order(ByteOrder.nativeOrder());
      }

      b.clear();
      return b;
   }

   static void release(ByteBuffer b) {
      if (b != null && b.capacity() >= 1048576 && b.capacity() <= 100663296 && POOL.size() < 6) {
         b.clear();
         POOL.offer(b);
      }
   }

   private static int smallRows(float ph) {
      float t = Math.max(0.0F, Math.min(1.0F, (ph - 0.26F) / 0.34F));
      return Math.round(8.0F + 7.0F * t);
   }

   private static int smoothCrop(int rows) {
      return rows <= 6 ? 0 : (rows <= 8 ? 1 : (rows <= 12 ? 2 : 3));
   }

   private static float[][][][] runTable(String[] mask, int maxN) {
      float[][][][] t = new float[8][maxN + 1][][];

      for (int v = 0; v < 8; v++) {
         for (int n = 1; n <= maxN; n++) {
            t[v][n] = runs(mask, n, v);
         }
      }

      return t;
   }

   private float[][] runsFor(float ph, int variant) {
      if (this.tier == 0) {
         return RUNS_NEAR[variant][Math.max(1, Math.min(2, Math.round(ph / 0.62F)))];
      } else if (this.tier == 1) {
         return ph < 0.5F ? RUNS_MID_SPROUT[variant] : RUNS_MID[variant][1];
      } else {
         return RUNS_FAR[variant][1];
      }
   }

   private static boolean[][] upsample(String[] mask, int n) {
      int rows = mask.length;
      int cols = 0;

      for (String row : mask) {
         cols = Math.max(cols, row.length());
      }

      boolean[][] out = new boolean[rows * n][cols * n];

      for (int r = 0; r < rows * n; r++) {
         for (int c = 0; c < cols * n; c++) {
            if (n == 1) {
               out[r][c] = solid(mask, r, c);
            } else {
               float sr = (r + 0.5F) / n - 0.5F;
               float sc = (c + 0.5F) / n - 0.5F;
               int r0 = (int)Math.floor(sr);
               int c0 = (int)Math.floor(sc);
               float fr = sr - r0;
               float fc = sc - c0;
               float v = 0.0F;

               for (int dr = 0; dr < 2; dr++) {
                  for (int dc = 0; dc < 2; dc++) {
                     if (solid(mask, Math.min(rows - 1, r0 + dr), c0 + dc)) {
                        v += (dr == 0 ? 1.0F - fr : fr) * (dc == 0 ? 1.0F - fc : fc);
                     }
                  }
               }

               float thr = 0.5F + (hash2(r, c, n) - 0.5F) * 0.16F;
               out[r][c] = v > thr;
            }
         }
      }

      return out;
   }

   private static float[][] clumpBlades(int variant, int rows, int cols) {
      boolean wide = cols >= 20;
      boolean moss = rows <= 7;
      int nTall = moss ? 5 : (wide ? (rows >= 10 ? 5 : 4) : 3);
      int n = moss ? nTall : nTall * 2 - 1;
      float cx = cols * 0.5F;
      float lean = (hash2(variant * 53, rows, 61) - 0.5F) * 0.5F;
      float[][] b = new float[n][];

      for (int i = 0; i < n; i++) {
         float u = ((float)i / (n - 1) - 0.5F) * 2.0F * 0.92F;
         float au = Math.abs(u);
         boolean tall = moss || (i & 1) == 0;
         float jh = hash2(variant * 31 + i, rows, 41);
         float jx = hash2(variant * 37 + i, rows, 43);
         float jc = hash2(variant * 41 + i, rows, 47);
         float jw = hash2(variant * 43 + i, rows, 53);
         float dir = u < 0.0F ? -1.0F : 1.0F;
         float h = rows * (0.86F + 0.14F * (1.0F - au * au)) * (0.92F + 0.08F * jh);
         if (moss) {
            h *= 0.7F + 0.3F * jh;
         }

         if (!tall) {
            h *= 0.15F + 0.08F * jx;
         }

         int hp = Math.max(3, Math.min(rows, Math.round(h)));
         float rootX = cx + u * (moss ? 7.0F : Math.min(cols * 0.31F, 1.8F + rows * 0.45F)) + (jx - 0.5F) * 0.9F;
         float ts = (0.1F + 0.72F * au) * (0.8F + 0.4F * jc);
         if (!tall) {
            ts *= 0.8F;
            if (jc < 0.3F) {
               dir = -dir;
            }
         }

         ts = Math.min(ts, 0.95F);
         if (moss) {
            ts = Math.min(1.0F, ts * 1.3F + 0.1F);
         }

         float total = 0.52F * ts * hp;
         float room = Math.max(0.5F, cols * 0.5F - 1.2F - Math.abs(rootX - cx));
         if (dir * (rootX - cx) > 0.0F && total > room) {
            ts *= room / total;
         }

         float s1 = dir * ts * 0.04F + lean * 0.4F;
         float s2 = dir * ts * 0.48F / hp;
         float sway = (jw - 0.5F) * 1.6F * Math.min(1.0F, hp / 8.0F);
         float width = moss ? 2.1F : (tall ? 3.0F : 2.1F);
         float tone = (tall ? 0.02F : -0.1F) + (hash2(variant * 41 + i, rows, 59) - 0.5F) * 0.1F;
         b[i] = new float[]{rootX, width, hp, s1, s2, tone, sway};
      }

      Arrays.sort(b, (p, q) -> Float.compare(p[2], q[2]));
      return b;
   }

   private static float bladeX(float[] bl, float k) {
      return bl[0] + bl[3] * k + bl[4] * k * k + bl[6] * (float)Math.sin((Math.PI * 7.0 / 5.0) * k / Math.max(1.0F, bl[2]));
   }

   private static float bladeW(float[] bl, float k) {
      float t = Math.min(1.0F, k / bl[2]);
      float sl = (bladeX(bl, k + 0.25F) - bladeX(bl, Math.max(0.0F, k - 0.25F))) * 2.0F;
      return bl[1] * (float)Math.pow(Math.max(0.0F, 1.0F - t), 0.62F) * Math.min(1.8F, (float)Math.sqrt(1.0F + sl * sl));
   }

   private static String[] sproutMask(int variant, int rows, int cols) {
      boolean[][] g = new boolean[rows][cols];
      float[][] blades = clumpBlades(variant, rows, cols);
      float lo = cols;
      float hi = 0.0F;

      for (float[] bl : blades) {
         lo = Math.min(lo, bl[0]);
         hi = Math.max(hi, bl[0]);
      }

      int ss = 4;

      for (int r = 0; r < rows; r++) {
         for (int c = 0; c < cols; c++) {
            int hit = 0;

            for (int sy = 0; sy < 4; sy++) {
               float k = rows - 1 - r + (sy + 0.5F) / 4.0F;

               for (int sx = 0; sx < 4; sx++) {
                  float x = c + (sx + 0.5F) / 4.0F;

                  for (float[] bl : blades) {
                     if (k <= bl[2] && Math.abs(x - bladeX(bl, k)) <= Math.max(bladeW(bl, k), 0.8F) * 0.5F) {
                        hit++;
                        break;
                     }
                  }
               }
            }

            g[r][c] = hit >= 8;
         }
      }

      int base = rows <= 7 ? 0 : Math.max(1, Math.round(rows * 0.09F));

      for (int k = 0; k < Math.min(base, rows); k++) {
         float ext = 1.0F - 0.7F * k / base;

         for (int x = (int)Math.floor(lo - ext + 0.5F); x <= (int)Math.floor(hi + ext + 0.5F); x++) {
            if (x >= 0 && x < cols) {
               g[rows - 1 - k][x] = true;
            }
         }
      }

      if (rows >= 8) {
         for (int k = 0; k < 2; k++) {
            int rr = rows - 1 - k;
            int inL = k == 0
               ? 1 + (hash2(variant * 59, rows, 71) < (rows >= 10 ? 0.5F : 0.2F) ? 1 : 0)
               : (rows >= 10 && hash2(variant * 61, rows, 73) < 0.5F ? 1 : 0);
            int inR = k == 0
               ? 1 + (hash2(variant * 67, rows, 79) < (rows >= 10 ? 0.5F : 0.2F) ? 1 : 0)
               : (rows >= 10 && hash2(variant * 71, rows, 83) < 0.5F ? 1 : 0);
            int c0 = 0;

            while (c0 < cols - 1 && !g[rr][c0]) {
               c0++;
            }

            if (k == 0 || g[rr][Math.min(cols - 1, c0 + 1)]) {
               for (int t = 0; t < inL && c0 + t < cols; t++) {
                  g[rr][c0 + t] = false;
               }
            }

            int c1 = cols - 1;

            while (c1 > 0 && !g[rr][c1]) {
               c1--;
            }

            if (k == 0 || g[rr][Math.max(0, c1 - 1)]) {
               for (int t = 0; t < inR && c1 - t >= 0; t++) {
                  g[rr][c1 - t] = false;
               }
            }
         }

         int blx = 0;

         while (blx < cols - 1 && !g[rows - 1][blx]) {
            blx++;
         }

         int br = cols - 1;

         while (br > 0 && !g[rows - 1][br]) {
            br--;
         }

         for (int nn = 0; nn < (rows >= 14 ? 2 : (rows >= 12 ? 1 : 0)) && br - blx > 7; nn++) {
            int nc = blx + 3 + (int)(hash2(variant * 73 + nn, rows, 83) * (br - blx - 6));
            if (g[rows - 1][nc - 1] && g[rows - 1][nc + 1]) {
               g[rows - 1][nc] = false;
            }
         }
      }

      if (cols >= 20 && rows >= 8) {
         ArrayList<int[]> hol = new ArrayList<>();

         for (int c = 2; c < cols - 2; c++) {
            for (int r = rows - 3; r >= Math.max(1, rows - 8); r--) {
               if (!g[r][c] && g[r + 1][c] && (g[r][c - 1] || g[r][c + 1])) {
                  hol.add(new int[]{r, c});
                  break;
               }
            }
         }

         int carved = 0;
         int lastC = -9;
         int through = rows >= 12 && hash2(variant * 83, rows, 103) < 0.5F && hol.size() > 0 ? (int)(hash2(variant * 89, rows, 107) * hol.size()) : -1;

         for (int hi2 = 0; hi2 < hol.size() && carved < 4; hi2++) {
            int rx = hol.get(hi2)[0];
            int c = hol.get(hi2)[1];
            boolean thru = hi2 == through;
            if (thru || !(hash2(variant * 79 + c, rows, 97) >= 0.45F) && Math.abs(c - lastC) >= 3) {
               int dc = hash2(variant * 97 + c, rows, 109) < 0.5F ? -1 : 1;
               int len = thru ? rows : 2 + (hash2(variant * 101 + c, rows, 113) < 0.4F ? 1 : 0);

               for (int sI = 0; sI < len; sI++) {
                  int rr = rx + 1 + sI;
                  int cc = c + dc * (sI / 2);
                  if (rr > (thru ? rows - 1 : rows - 2) || cc < 0 || cc >= cols) {
                     break;
                  }

                  g[rr][cc] = false;
               }

               carved++;
               lastC = c;
            }
         }
      }

      String[] out = new String[rows];

      for (int rx = 0; rx < rows; rx++) {
         StringBuilder sb = new StringBuilder(cols);

         for (int c = 0; c < cols; c++) {
            sb.append((char)(g[rx][c] ? '#' : '.'));
         }

         out[rx] = sb.toString();
      }

      return out;
   }

   private static float[][][] sproutTable() {
      float[][][] t = new float[8][][];

      for (int v = 0; v < 8; v++) {
         t[v] = runs(sproutMask(v, 8, 12), 1, v);
      }

      return t;
   }

   private static float[][][][] cropTable() {
      float[][][][] t = new float[8][11][][];

      for (int v = 0; v < 8; v++) {
         for (int r = 5; r <= 15; r++) {
            t[v][r - 5] = runs(sproutMask(v, r, 24), 1, v);
         }
      }

      return t;
   }

   private static float hash2(int a, int b, int c) {
      int h = a * 374761393 + b * 668265263 + c * 1274126177;
      h = (h ^ h >>> 13) * 1274126177;
      h ^= h >>> 16;
      return (h & 16777215) / 1.6777216E7F;
   }

   private static float vn2(float x, float y, int seed) {
      int xi = (int)Math.floor(x);
      int yi = (int)Math.floor(y);
      float fx = x - xi;
      float fy = y - yi;
      fx = fx * fx * (3.0F - 2.0F * fx);
      fy = fy * fy * (3.0F - 2.0F * fy);
      float a = hash2(xi, yi, seed);
      float b = hash2(xi + 1, yi, seed);
      float c = hash2(xi, yi + 1, seed);
      float d = hash2(xi + 1, yi + 1, seed);
      float lo = a + (b - a) * fx;
      float hi = c + (d - c) * fx;
      return lo + (hi - lo) * fy;
   }

   private static float rampAt(float f) {
      int b = 0;

      while (b < 5 && f >= BAND_EDGE[b + 1]) {
         b++;
      }

      float p = b + (f - BAND_EDGE[b]) / (BAND_EDGE[b + 1] - BAND_EDGE[b]);
      float pc = Math.max(0.0F, Math.min(5.0F, p - 0.5F));
      int i = Math.min(4, (int)Math.floor(pc));
      float t = pc - i;
      return PIXEL_RAMP[i] * (1.0F - t) + PIXEL_RAMP[i + 1] * t;
   }

   private static float shadeField(float u, float f, float kTip, int variant, int srcCols, int srcRows) {
      return shadeField(u, f, kTip, variant, srcCols, srcRows, 1);
   }

   private static float shadeField(float u, float f, float kTip, int variant, int srcCols, int srcRows, int n) {
      float x = u * srcCols;
      float y = f * srcRows;
      float streak = vn2(x * 0.55F, y * 0.2F, 11 + variant * 7) * 2.0F - 1.0F;
      float blotch = vn2(x * 0.22F + y * 0.16F, y * 0.24F - x * 0.05F, 29 + variant * 13) * 2.0F - 1.0F;
      float th = variant * 2.399963F + 0.6F;
      float grad = ((u - 0.5F) * (float)Math.cos(th) + (f - 0.5F) * (float)Math.sin(th)) * 1.6F;
      float field = 0.5F * streak + 0.35F * blotch + 0.35F * grad;
      if (n > 1) {
         field += 0.3F * (vn2(x * 1.1F * n, y * 0.45F * n, 53 + variant * 5) * 2.0F - 1.0F);
      }

      float w = 0.3F + 0.7F * smooth((f - 0.05F) / 0.45F);
      float tip = f < 0.5F ? 0.0F : 0.2F * Math.max(0.0F, 1.0F - kTip / 2.0F);
      return rampAt(f) + 0.28F * field * w + tip;
   }

   private static float[][] runs(String[] mask, int n, int variant) {
      boolean[][] g = upsample(mask, n);
      int rows = g.length;
      int cols = g[0].length;
      int srcRows = rows / n;
      int srcCols = cols / n;
      ArrayList<float[]> out = new ArrayList<>();
      HashMap<String, float[]> open = new HashMap<>();

      for (int r = 0; r < rows; r++) {
         float y0 = (float)(rows - 1 - r) / rows;
         float y1 = (float)(rows - r) / rows;
         float fm = (y0 + y1) * 0.5F;
         int c = 0;

         while (c < cols) {
            if (!g[r][c]) {
               c++;
            } else {
               int runStart = c;
               int pal = cellPalette(g, r, c, fm, cols, rows, n, variant, srcCols, srcRows);
               c++;

               while (c < cols && g[r][c] && cellPalette(g, r, c, fm, cols, rows, n, variant, srcCols, srcRows) == pal) {
                  c++;
               }

               String key = runStart + "," + c + "," + pal;
               float[] prev = open.get(key);
               if (prev != null && Math.abs(prev[2] - y1) < 1.0E-4F) {
                  prev[2] = y0;
               } else {
                  prev = new float[]{(float)runStart / cols, (float)c / cols, y0, y1, pal, pal * 0.16F};
                  out.add(prev);
                  open.put(key, prev);
               }
            }
         }
      }

      return out.toArray(new float[0][]);
   }

   private static int cellPalette(boolean[][] g, int r, int c, float fm, int cols, int rows, int n, int variant, int srcCols, int srcRows) {
      int k = 0;

      while (r - 1 - k >= 0 && g[r - 1 - k][c]) {
         k++;
      }

      float u = (c / n * n + n * 0.5F) / cols;
      int rb = rows - 1 - r;
      float f = (rb / n * n + n * 0.5F) / rows;
      return Math.round(shadeField(u, f, (float)k / n, variant, srcCols, srcRows, n) / 0.16F);
   }

   private static boolean solid(String[] mask, int r, int c) {
      return r >= 0 && r < mask.length && c >= 0 && c < mask[r].length() && mask[r].charAt(c) == '#';
   }

   private static void lookupLayer() {
      if (!layerLooked) {
         try {
            Identifier id = Identifier.fromNamespaceAndPath("windfall", "grass_layer");
            if (BuiltInRegistries.BLOCK.containsKey(id)) {
               grassLayer = (Block)BuiltInRegistries.BLOCK.getValue(id);
            }
         } catch (Throwable var1) {
            grassLayer = null;
         }

         layerLooked = true;
      }
   }

   private static IntegerProperty layerProp(Block b) {
      return LAYER_PROPS.computeIfAbsent(
            b,
            bl -> {
               Identifier id = BuiltInRegistries.BLOCK.getKey(bl);
               return "windfall".equals(id.getNamespace())
                     && id.getPath().endsWith("_layer")
                     && bl.getStateDefinition().getProperty("layers") instanceof IntegerProperty ip
                  ? Optional.of(ip)
                  : Optional.empty();
            }
         )
         .orElse(null);
   }

   private static float layerFrac(BlockState s) {
      IntegerProperty p = layerProp(s.getBlock());
      return p == null ? -1.0F : (float)((Integer)s.getValue(p)).intValue() / (p.getPossibleValues().size() + 1);
   }

   private static float slabTop(BlockState s) {
      if (!s.getFluidState().isEmpty()) {
         return -1.0F;
      } else {
         return s.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM ? 0.5F : 1.0F;
      }
   }

   static float partialFrac(BlockState s) {
      float t = layerFrac(s);
      if (t > 0.0F) {
         return t;
      } else {
         return s.hasProperty(BlockStateProperties.SLAB_TYPE) && s.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM && s.getFluidState().isEmpty()
            ? 0.5F
            : -1.0F;
      }
   }

   static boolean isGrassGround(BlockState s) {
      return grassTop(s) >= 0.0F || s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.ROOTED_DIRT) || s.is(Blocks.PODZOL);
   }

   private static float grassTop(BlockState s) {
      if (s.is(Blocks.GRASS_BLOCK)) {
         return 1.0F;
      } else {
         Block gl = grassLayer;
         if (gl != null && s.is(gl)) {
            Property<?> cover = gl.getStateDefinition().getProperty("cover");
            return cover != null && s.getValue(cover) instanceof StringRepresentable si && "snow".equals(si.getSerializedName()) ? -1.0F : layerFrac(s);
         } else if (GrassBlocks.isModGrass(s)) {
            return 1.0F;
         } else {
            return GrassBlocks.isSlabGrass(s) ? slabTop(s) : -1.0F;
         }
      }
   }

   private GrassMeshBuilder(ClientLevel world, GrassConfig cfg, int tier, int cx, int cz, float atlasU, float atlasV, boolean packMode) {
      this.packMode = packMode;
      this.world = world;
      this.cfg = cfg;
      this.tier = tier;
      this.tex = cfg.texMesh && TuftData.ready;
      this.decorOn = this.tex;
      this.atlasU = atlasU;
      this.atlasV = atlasV;
      this.originX = cx << 4;
      this.originZ = cz << 4;
   }

   public static GrassMeshBuilder.Result build(ClientLevel world, int cx, int cz, int tier, GrassConfig cfg) {
      return build(world, cx, cz, tier, cfg, false, 0.5F, 0.5F);
   }

   public static GrassMeshBuilder.Result build(ClientLevel world, int cx, int cz, int tier, GrassConfig cfg, boolean pack, float whiteU, float whiteV) {
      LevelChunk chunk = world.hasChunk(cx, cz) ? world.getChunk(cx, cz) : null;
      if (chunk == null) {
         return null;
      } else {
         GrassMeshBuilder builder = new GrassMeshBuilder(world, cfg, tier, cx, cz, whiteU, whiteV, pack);
         builder.out = acquire();

         try {
            builder.buildColumn(chunk, cx, cz);
         } catch (Throwable var11) {
            release(builder.out);
            throw var11;
         }

         if (builder.vertexCount == 0) {
            release(builder.out);
            return null;
         } else {
            builder.out.flip();
            if (pack) {
               ByteBuffer packed = PackConvert.toPack(builder.out, builder.vertexCount, whiteU, whiteV);
               if (tier <= 1) {
                  return new GrassMeshBuilder.Result(packed, builder.minYSeen, builder.maxYSeen, builder.vertexCount, builder.out);
               } else {
                  release(builder.out);
                  return new GrassMeshBuilder.Result(packed, builder.minYSeen, builder.maxYSeen, builder.vertexCount);
               }
            } else {
               return new GrassMeshBuilder.Result(builder.out, builder.minYSeen, builder.maxYSeen, builder.vertexCount);
            }
         }
      }
   }

   private void buildColumn(LevelChunk chunk, int cx, int cz) {
      int minX = cx << 4;
      int minZ = cz << 4;
      int tb = 6;
      int ts = 28;
      int[] top = new int[784];
      boolean[] wet = new boolean[784];
      boolean anyWet = false;
      byte[] ground = this.tier <= 2 ? new byte[784] : null;
      boolean anyBare = false;
      byte[] man = this.tier <= 2 ? new byte[784] : null;
      boolean anyMan = false;
      lookupLayer();
      Block gl0 = grassLayer;
      MutableBlockPos wetPos = new MutableBlockPos();

      for (int dz = 0; dz < 28; dz++) {
         for (int dx = 0; dx < 28; dx++) {
            int ty = this.world.getHeight(Types.MOTION_BLOCKING, minX + dx - 6, minZ + dz - 6);
            top[dz * 28 + dx] = ty;
            if (ty > this.world.getMinY() + 1) {
               wetPos.set(minX + dx - 6, ty - 1, minZ + dz - 6);
               BlockState surf = this.world.getBlockState(wetPos);
               if (!surf.getFluidState().isEmpty()) {
                  wet[dz * 28 + dx] = true;
                  anyWet = true;
                  if (ground != null) {
                     ground[dz * 28 + dx] = 2;
                  }
               } else if (ground != null
                  && !surf.isAir()
                  && !GrassBlocks.is(surf)
                  && (gl0 == null || !surf.is(gl0))
                  && !surf.is(BlockTags.LEAVES)
                  && !surf.is(BlockTags.LOGS)) {
                  ground[dz * 28 + dx] = 1;
                  anyBare = true;
               }

               if (man != null && surf.getFluidState().isEmpty()) {
                  byte mk = (byte)(BuiltBlocks.kind(surf) != 0 ? 1 : 0);
                  wetPos.set(minX + dx - 6, ty, minZ + dz - 6);
                  byte tk = BuiltBlocks.kind(this.world.getBlockState(wetPos));
                  if (tk == 2) {
                     mk = 2;
                  } else if (tk != 0) {
                     mk = 1;
                  }

                  if (mk != 0) {
                     man[dz * 28 + dx] = mk;
                     anyMan = true;
                  }
               }
            }
         }
      }

      float[] builtD = null;
      if (man != null && anyMan) {
         builtD = new float[256];

         for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
               int best = 999;

               for (int mz = -6; mz <= 6; mz++) {
                  int row = (lz + 6 + mz) * 28 + lx + 6;

                  for (int mx = -6; mx <= 6; mx++) {
                     if (man[row + mx] != 0) {
                        int d2 = mx * mx + mz * mz;
                        if (d2 < best) {
                           best = d2;
                        }
                     }
                  }
               }

               builtD[lz * 16 + lx] = best == 999 ? 99.0F : (float)Math.sqrt(best);
            }
         }
      }

      this.planPlants(minX, minZ, top, wet, anyWet, 28, 6);
      LevelChunkSection[] sections = chunk.getSections();
      MutableBlockPos pos = new MutableBlockPos();
      MutableBlockPos above = new MutableBlockPos();
      boolean[] nOk = new boolean[9];

      for (int si = 0; si < sections.length; si++) {
         LevelChunkSection section = sections[si];
         lookupLayer();
         Block gl = grassLayer;
         if (section != null && !section.hasOnlyAir() && section.maybeHas(s -> GrassBlocks.is(s) || gl != null && s.is(gl))) {
            int baseY = chunk.getSectionYFromSectionIndex(si) << 4;

            for (int ly = 0; ly < 16; ly++) {
               for (int lz = 0; lz < 16; lz++) {
                  for (int lx = 0; lx < 16; lx++) {
                     BlockState gst = section.getBlockState(lx, ly, lz);
                     float gtop = grassTop(gst);
                     if (!(gtop <= 0.0F)) {
                        this.curTop = gtop;
                        this.curSlab = gtop < 1.0F && GrassBlocks.isSlabGrass(gst);
                        int x = minX + lx;
                        int y = baseY + ly;
                        int z = minZ + lz;
                        this.blkImp = false;
                        this.blkTufts = true;
                        if (this.tier >= 3) {
                           float patch0 = vnoise(x * 0.11F, z * 0.11F, 11);
                           this.blkImp = (this.tier == 5 || this.tier == 4 && !this.packMode) && hash(x, z, 5151) < this.impChance(patch0);
                           this.blkTufts = this.tier != 5 && this.anyKept(x, y, z, patch0);
                           if (!this.blkImp && !this.blkTufts) {
                              continue;
                           }
                        }

                        pos.set(x, y, z);
                        above.set(x, y + 1, z);
                        BlockState up = this.world.getBlockState(above);
                        this.curShelter = false;
                        this.curRoom = 99.0F;
                        if (up.getFluidState().isEmpty()) {
                           VoxelShape upShape = up.getCollisionShape(this.world, above);
                           if (!upShape.isEmpty()) {
                              float room = shelterRoom(upShape);
                              if (room < 0.0F) {
                                 continue;
                              }

                              this.curShelter = true;
                              this.curRoom = room >= 90.0F ? 99.0F : room + (1.0F - gtop);
                           }

                           this.curFlat = BuiltBlocks.kind(up) == 2;
                           this.curBuilt = 0.0F;
                           if (builtD != null) {
                              float bdv = builtD[lz * 16 + lx];
                              if (bdv < 6.5F) {
                                 float bt = Math.min(1.0F, (6.5F - bdv) / 4.5F);
                                 this.curBuilt = bt * bt * (3.0F - 2.0F * bt);
                              }
                           }

                           if (this.curFlat) {
                              this.curBuilt = 1.0F;
                           }

                           if (!up.is(Blocks.SNOW) && !up.is(Blocks.POWDER_SNOW)) {
                              int covered = 0;

                              for (int ddz = -3; ddz <= 3; ddz++) {
                                 for (int ddx = -3; ddx <= 3; ddx++) {
                                    int w = (4 - Math.abs(ddx)) * (4 - Math.abs(ddz));
                                    if (top[(lz + 6 + ddz) * 28 + lx + 6 + ddx] > y + 1) {
                                       covered += w;
                                    }
                                 }
                              }

                              float open = 1.0F - covered / 256.0F;
                              open = open * open * (3.0F - 2.0F * open);
                              this.curMoist = 0.0F;
                              if (anyWet) {
                                 int best = 99;

                                 for (int ddz = -4; ddz <= 4; ddz++) {
                                    for (int ddxx = -4; ddxx <= 4; ddxx++) {
                                       if (wet[(lz + 6 + ddz) * 28 + lx + 6 + ddxx]) {
                                          best = Math.min(best, ddxx * ddxx + ddz * ddz);
                                       }
                                    }
                                 }

                                 if (best <= 25) {
                                    this.curMoist = 1.0F - (float)Math.sqrt(best) / 5.0F;
                                 }
                              }

                              this.curConv = this.convexity(top, lx, lz, y + 1);
                              this.curEdge = ground == null || !anyBare && !anyWet ? 1.0F : this.edgeOf(ground, lx, lz, x, z);
                              this.curFrost = this.frostOf(pos);
                              if (this.curShelter) {
                                 this.curEdge = 1.0F;
                              }

                              this.curEdge = this.curEdge + (Math.max(this.curEdge, 0.8F) - this.curEdge) * this.curBuilt;
                              this.light = LightTexture.getLightCoords(this.world, above);
                              int grassRaw = GrassBlocks.color(this.world, pos);
                              int rgb = PackTint.apply(grassRaw, true);
                              boolean crossEdges = this.tier <= 2;
                              this.nOkKnown = 0;
                              this.gKnown = 0;
                              this.frN = 0;
                              if (ground != null && anyBare && !this.curShelter) {
                                 this.gatherFringe(ground, lx, lz);
                              }

                              this.curGround = null;
                              if (this.tier <= 2) {
                                 if (this.groundFace == null) {
                                    this.groundFace = new GroundBlend.Face();
                                 }

                                 if (GroundBlend.faceOf(gst, pos, this.groundFace)) {
                                    this.curGround = this.groundFace;
                                    GroundBlend.level(
                                       this.groundFace,
                                       grassRaw >> 16 & 0xFF,
                                       grassRaw >> 8 & 0xFF,
                                       grassRaw & 0xFF,
                                       PackTint.fr,
                                       PackTint.fg,
                                       PackTint.fb,
                                       this.groundLvl
                                    );
                                    this.curGx = x;
                                    this.curGz = z;
                                    this.blendK = this.tier == 2 ? 0.6F : 1.0F;
                                 }
                              }

                              this.addBlock(x, y, z, rgb, open, crossEdges ? nOk : null);
                              this.curGround = null;
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      if (this.decorOn && this.tier <= 2) {
         this.addDirtDecor(chunk, minX, minZ, top, 28, 6);
         this.addCeilingClover(chunk, minX, minZ);
      }

      if (this.decorOn && this.tier <= 2 && PlantSet.fernsReplaced()) {
         this.addReplacedFerns(chunk, minX, minZ);
      }

      if (this.plN > 0) {
         this.emitPlanned();
      }
   }

   private static boolean isDecorGround(BlockState s) {
      return s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.ROOTED_DIRT) || s.is(Blocks.PODZOL) || s.is(Blocks.MOSS_BLOCK);
   }

   private void addDirtDecor(LevelChunk chunk, int minX, int minZ, int[] top, int ts, int tb) {
      LevelChunkSection[] sections = chunk.getSections();
      MutableBlockPos pos = new MutableBlockPos();
      MutableBlockPos above = new MutableBlockPos();

      for (int si = 0; si < sections.length; si++) {
         LevelChunkSection section = sections[si];
         if (section != null && !section.hasOnlyAir() && section.maybeHas(GrassMeshBuilder::isDecorGround)) {
            int baseY = chunk.getSectionYFromSectionIndex(si) << 4;

            for (int ly = 0; ly < 16; ly++) {
               for (int lz = 0; lz < 16; lz++) {
                  for (int lx = 0; lx < 16; lx++) {
                     BlockState st = section.getBlockState(lx, ly, lz);
                     if (isDecorGround(st)) {
                        int x = minX + lx;
                        int y = baseY + ly;
                        int z = minZ + lz;
                        above.set(x, y + 1, z);
                        BlockState up = this.world.getBlockState(above);
                        if (up.getFluidState().isEmpty()
                           && up.getCollisionShape(this.world, above).isEmpty()
                           && !up.is(Blocks.SNOW)
                           && !up.is(Blocks.POWDER_SNOW)
                           && (st.is(Blocks.MOSS_BLOCK) || this.world.getBrightness(LightLayer.SKY, above) >= 7)) {
                           pos.set(x, y, z);
                           this.curTop = 1.0F;
                           this.curSlab = false;
                           this.curSteps = 0;
                           this.curEdge = 1.0F;
                           this.curBuilt = 0.0F;
                           this.curFrost = this.frostOf(pos);
                           this.curMoist = st.is(Blocks.MOSS_BLOCK) ? 0.9F : (st.is(Blocks.PODZOL) ? 0.75F : 0.3F);
                           int covered = 0;

                           for (int ddz = -3; ddz <= 3; ddz++) {
                              for (int ddx = -3; ddx <= 3; ddx++) {
                                 int w = (4 - Math.abs(ddx)) * (4 - Math.abs(ddz));
                                 if (top[(lz + tb + ddz) * ts + lx + tb + ddx] > y + 1) {
                                    covered += w;
                                 }
                              }
                           }

                           float open = 1.0F - covered / 256.0F;
                           open = open * open * (3.0F - 2.0F * open);
                           this.light = LightTexture.getLightCoords(this.world, above);
                           int rgb = PackTint.apply(GrassBlocks.plantColor(this.world, pos), true);
                           this.decorThick = st.is(Blocks.MOSS_BLOCK) ? mossThick(x, z, 4801) : 1.0F;
                           this.addDecor(x, y, z, rgb, open, vnoise(x * 0.07F, z * 0.07F, 23), true);
                           this.decorThick = 1.0F;
                           if (!st.is(Blocks.MOSS_BLOCK)) {
                              this.addGroundBlades(x, y, z, rgb);
                              this.addMossOnDirt(x, y, z, rgb);
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void addGroundBlades(int x, int y, int z, int rgb) {
   }

   private void addMossOnDirt(int x, int y, int z, int rgb) {
      if (this.tex && this.tier <= 1 && !this.plantClaimed(x, z)) {
         if (hardSteps(this.curSteps) == 0 && !(this.curFrost > 0.35F) && !(this.curEdge < 0.25F)) {
            int bs = blockSeedOf(x, y, z) * 739982445 + 528734635;
            float patch = smooth((vnoise(x * 0.12F + 3.1F, z * 0.12F + 8.9F, 5471) - 0.3F) / 0.4F);
            if (!(hash(bs, 1, 8861) >= 0.22F + 0.6F * patch)) {
               float want = (this.tier == 0 ? 3.0F : 1.3F) * (0.55F + 0.9F * patch) * (0.7F + 0.6F * hash(bs, 2, 8862));
               this.drawMossClumps(x, y, z, rgb, bs, want, false);
            }
         }
      }
   }

   private void addMossCover(int x, int y, int z, int rgb) {
      float k = this.cfg.groundMoss;
      if (!(k <= 0.01F)
         && this.tex
         && this.tier <= 1
         && !this.curFlat
         && !(this.curFrost > 0.35F)
         && !(this.curEdge < 0.15F)
         && hardSteps(this.curSteps) == 0
         && !this.plantClaimed(x, z)) {
         int bs = blockSeedOf(x, y, z) * 739982445 + 1013904242;
         float want = (this.tier == 0 ? 4.0F : 1.6F) * k * (1.0F - 0.85F * this.curCc) * Math.min(1.0F, this.curEdge) * (0.85F + 0.3F * hash(bs, 2, 8962));
         this.drawMossClumps(x, y, z, rgb, bs, want, true);
      }
   }

   private void drawMossClumps(int x, int y, int z, int rgb, int bs, float want, boolean spread) {
      int br = rgb >> 16 & 0xFF;
      int bg = rgb >> 8 & 0xFF;
      int bbl = rgb & 0xFF;
      boolean smoothTex = !this.cfg.pixelStyle;
      this.cvNow = this.cfg.colorVariation * 0.9F * 0.8F;
      this.setAge(0.8F * (vnoise(x * 0.13F, z * 0.13F, 77) - 0.5F) * 2.0F, 0.0F, warmPatch(x, z), 0.0F);
      this.frostNow = 0.0F;
      this.flowerAmt = 0.0F;
      this.blendNow = spread && this.curGround != null;
      this.lvlNow = false;
      this.gradOn = true;
      this.gradSoft = true;
      int ns = (int)want;
      if (hash(bs, 3, 8863) < want - ns) {
         ns++;
      }

      int rowsTex = Math.min(15, 15);
      float rootY = y + this.curTop - 0.03F;
      float r2u = hash(bs, 11, 8880);
      float r2v = hash(bs, 12, 8881);

      for (int c = 0; c < ns; c++) {
         this.curRank = 10 + Math.min(5, (int)(hash(bs, c, 8864) * 6.0F));
         if (this.curRank < KEEP[this.tier]) {
            float cpx = 0.08F + 0.84F * hash(bs, c, 8865);
            float cpz = 0.08F + 0.84F * hash(bs, c, 8866);
            if (spread) {
               float qu = r2u + c * 0.7548777F;
               float qv = r2v + c * 0.5698403F;
               cpx = 0.06F + 0.88F * (qu - (float)Math.floor(qu));
               cpz = 0.06F + 0.88F * (qv - (float)Math.floor(qv));
            }

            float yaw0 = hash(bs, c, 8867) * (float) (Math.PI * 2);
            float h = (spread ? 0.12F : 0.1F) + 0.16F * hash(bs, c, 8868);
            if (!spread || this.clrN <= 0 || !this.onDecor(x + cpx, z + cpz, h, hash(bs, c, 8882))) {
               int variant = Math.min(7, (int)(hash(bs, c, 8869) * 8.0F));
               int planes = this.tier == 0 ? 2 : 1;

               for (int k = 0; k < planes; k++) {
                  float yaw = yaw0 + k * (float) (Math.PI / 3) + (hash(bs, c * 4 + k, 8870) - 0.5F) * 0.35F;
                  float ax = (float)Math.cos(yaw);
                  float az = (float)Math.sin(yaw);
                  float off = (hash(bs, c * 4 + k, 8871) - 0.5F) * 0.08F;
                  float cx = x + cpx - az * off;
                  float cz = z + cpz + ax * off;
                  float ph = h * (0.88F + 0.24F * hash(bs, c * 4 + k, 8872)) * 1.0F;
                  if (spread && this.curShelter) {
                     ph = Math.min(ph, Math.max(0.05F, this.curRoom - 0.03F));
                  }

                  float width0 = Math.max(
                        0.12F, (0.9F + 0.4F * hash(bs, c, 8873)) * (0.85F + 0.4F * hash(bs, c, 8874)) * (0.78F + 0.22F * Math.min(1.0F, 0.6F))
                     )
                     * this.cfg.clumpSize
                     * (spread ? 1.25F : 1.0F);
                  float width = Math.min(width0 * WMUL[this.tier], Math.max(width0, 2.6F));
                  int region;
                  int bands;
                  if (this.tier == 0) {
                     region = TuftData.region(variant, smoothTex ? 17 + smoothCrop(rowsTex) : 1 + rowsTex - 5);
                     bands = 3;
                  } else {
                     region = TuftData.region(variant, smoothTex ? 22 : 15);
                     bands = 2;
                  }

                  float lean = ((k & 1) == 0 ? 1.0F : -1.0F) * (0.9F + 0.9F * hash(bs, c * 4 + k, 8875));
                  this.planeSeedF = hash(bs, c * 4 + k, 8876);
                  this.addTexturedSheet(region, bands, cx, cz, ax, az, width, rootY, ph, yawSeed(yaw), br, bg, bbl, lean);
                  this.minYSeen = Math.min(this.minYSeen, y);
                  this.maxYSeen = Math.max(this.maxYSeen, (int)Math.ceil(rootY + ph) + 1);
               }
            }
         }
      }

      this.gradOn = false;
      this.gradSoft = false;
      this.blendNow = false;
   }

   private static float mossThick(int x, int z, int seed) {
      return 0.62F + 0.5F * vnoise(x * 0.45F + 3.1F, z * 0.45F + 7.7F, seed);
   }

   private void addCeilingClover(LevelChunk chunk, int minX, int minZ) {
      LevelChunkSection[] sections = chunk.getSections();
      MutableBlockPos pos = new MutableBlockPos();
      MutableBlockPos below = new MutableBlockPos();
      boolean smoothTex = !this.cfg.plantsPixel();
      float dens = Math.max(0.05F, this.cfg.density / 1.05F);

      for (int si = 0; si < sections.length; si++) {
         LevelChunkSection section = sections[si];
         if (section != null && !section.hasOnlyAir() && section.maybeHas(st -> st.is(Blocks.MOSS_BLOCK))) {
            int baseY = chunk.getSectionYFromSectionIndex(si) << 4;

            for (int ly = 0; ly < 16; ly++) {
               for (int lz = 0; lz < 16; lz++) {
                  for (int lx = 0; lx < 16; lx++) {
                     if (section.getBlockState(lx, ly, lz).is(Blocks.MOSS_BLOCK)) {
                        int x = minX + lx;
                        int y = baseY + ly;
                        int z = minZ + lz;
                        below.set(x, y - 1, z);
                        if (this.world.getBlockState(below).isAir()) {
                           pos.set(x, y, z);
                           this.curTop = 1.0F;
                           this.curSlab = false;
                           this.curSteps = 0;
                           this.curEdge = 1.0F;
                           this.curBuilt = 0.0F;
                           this.curFrost = 0.0F;
                           this.curCool = 0.0F;
                           this.curMoist = 0.9F;
                           this.curGround = null;
                           this.lvlNow = false;
                           this.light = LightTexture.getLightCoords(this.world, below);
                           int rgb = PackTint.apply(GrassBlocks.plantColor(this.world, pos), true);
                           this.decorFlip = true;
                           this.decorThick = mossThick(x, z, 4802);
                           this.addCloverPatches(x, y, z, rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, true, 0.0F, 0.5F, dens, smoothTex);
                           this.decorFlip = false;
                           this.decorThick = 1.0F;
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private float frostOf(BlockPos p) {
      float t = ((Biome)this.world.getBiome(p).value()).getBaseTemperature();
      float frost = Math.max(0.0F, Math.min(1.0F, (0.28F - t) / 0.3F));
      this.curCool = frost > 0.35F ? 0.0F : Math.max(0.0F, Math.min(1.0F, (0.45F - t) / 0.25F));
      return frost;
   }

   private float convexity(int[] top, int lx, int lz, int ownTop) {
      int n = 0;
      int bottom = this.world.getMinY() + 1;

      for (int i = 0; i < 8; i++) {
         int t = top[(lz + 6 + RING_DZ[i]) * 28 + lx + 6 + RING_DX[i]];
         if (t > bottom) {
            int j;
            for (j = n++; j > 0 && this.ringBuf[j - 1] > t; j--) {
               this.ringBuf[j] = this.ringBuf[j - 1];
            }

            this.ringBuf[j] = t;
         }
      }

      if (n < 4) {
         return 0.0F;
      } else {
         float median = 0.5F * (this.ringBuf[n / 2] + this.ringBuf[(n - 1) / 2]);
         return Math.max(-4.0F, Math.min(4.0F, ownTop - median));
      }
   }

   private float edgeOf(byte[] ground, int lx, int lz, int x, int z) {
      int ts = 28;
      int bare2 = 99;
      int water2 = 99;

      for (int dz = -3; dz <= 3; dz++) {
         for (int dx = -3; dx <= 3; dx++) {
            int k = ground[(lz + 6 + dz) * 28 + lx + 6 + dx];
            if (k != 0) {
               int d2 = dx * dx + dz * dz;
               if (d2 <= 10) {
                  if (k == 1) {
                     bare2 = Math.min(bare2, d2);
                  } else {
                     water2 = Math.min(water2, d2);
                  }
               }
            }
         }
      }

      if (bare2 == 99 && water2 == 99) {
         return 1.0F;
      } else {
         float n = (vnoise(x * 0.37F, z * 0.37F, 41) - 0.5F) * 1.8F;
         float e = 1.0F;
         if (bare2 != 99) {
            float d = (float)Math.sqrt(bare2) + n;
            e = Math.min(e, 0.3F + 0.7F * smooth((d - 1.0F) / 2.5F));
         }

         if (water2 != 99) {
            float d = (float)Math.sqrt(water2) + n;
            e = Math.min(e, 0.55F + 0.45F * smooth((d - 1.0F) / 2.0F));
         }

         return e;
      }
   }

   private void gatherFringe(byte[] ground, int lx, int lz) {
      this.frN = 0;
      int ts = 28;

      for (int dz = -2; dz <= 2; dz++) {
         for (int dx = -2; dx <= 2; dx++) {
            if (ground[(lz + 6 + dz) * 28 + lx + 6 + dx] == 1) {
               this.frX[this.frN] = dx;
               this.frZ[this.frN] = dz;
               this.frN++;
            }
         }
      }
   }

   private float fringeAt(float fx, float fz) {
      float best = 2.89F;

      for (int i = 0; i < this.frN; i++) {
         float ddx = Math.max(Math.max(this.frX[i] - fx, fx - (this.frX[i] + 1)), 0.0F);
         float ddz = Math.max(Math.max(this.frZ[i] - fz, fz - (this.frZ[i] + 1)), 0.0F);
         best = Math.min(best, ddx * ddx + ddz * ddz);
      }

      return smooth((float)Math.sqrt(best) / 1.7F);
   }

   private int stepBits(int x, int y, int z) {
      int bits = 0;

      for (int i = 0; i < 4; i++) {
         int nx = x + SIDE_DX[i];
         int nz = z + SIDE_DZ[i];
         this.sMp.set(nx, y + 1, nz);
         VoxelShape wallShape = this.world.getBlockState(this.sMp).getCollisionShape(this.world, this.sMp);
         if (!wallShape.isEmpty()) {
            bits |= 1 << i;
            if (1.0F + (float)wallShape.max(Axis.Y) - this.curTop < 0.99F) {
               bits |= 16 << i;
            }
         } else {
            this.sMp.set(nx, y, nz);
            BlockState same = this.world.getBlockState(this.sMp);
            if (this.curSlab) {
               if (!same.isAir() && same.getFluidState().isEmpty()) {
                  VoxelShape ns = same.getCollisionShape(this.world, this.sMp);
                  double nt = ns.isEmpty() ? -1.0 : ns.max(Axis.Y);
                  if (nt > 0.52 || nt < 0.48) {
                     bits |= 1 << i;
                     if (nt >= 0.0 || Math.abs(this.curTop - this.groundBelow(nx, y, nz)) < 0.99F) {
                        bits |= 16 << i;
                     }
                  }
               } else {
                  bits |= 1 << i;
                  if (same.getFluidState().isEmpty() && Math.abs(this.curTop - this.groundBelow(nx, y, nz)) < 0.99F) {
                     bits |= 16 << i;
                  }
               }
            } else {
               boolean sturdy = same.isFaceSturdy(this.world, this.sMp, Direction.UP);
               if (same.isAir() || !same.getFluidState().isEmpty() || !sturdy) {
                  bits |= 1 << i;
                  if (same.getFluidState().isEmpty()) {
                     float pf = partialFrac(same);
                     float nTop;
                     if (pf > 0.0F) {
                        nTop = pf;
                     } else {
                        VoxelShape ns = same.getCollisionShape(this.world, this.sMp);
                        nTop = ns.isEmpty() ? this.groundBelow(nx, y, nz) : (float)ns.max(Axis.Y);
                     }

                     if (Math.abs(this.curTop - nTop) < 0.99F) {
                        bits |= 16 << i;
                     }
                  }
               }
            }
         }
      }

      return bits;
   }

   private float groundBelow(int x, int y, int z) {
      this.sMp.set(x, y - 1, z);
      BlockState b = this.world.getBlockState(this.sMp);
      if (!b.getFluidState().isEmpty()) {
         return -9.0F;
      } else {
         VoxelShape sh = b.getCollisionShape(this.world, this.sMp);
         return sh.isEmpty() ? -9.0F : -1.0F + (float)sh.max(Axis.Y);
      }
   }

   private static int hardSteps(int steps) {
      return steps & 15 & ~(steps >> 4);
   }

   private static float[] fitToSteps(int x, int z, int steps, float cx, float cz, float ax, float az, float width, float ph, float taper) {
      if (taper <= 0.001F) {
         return new float[]{cx, cz, width};
      } else {
         float margin = 0.04F + 0.1F * Math.min(ph, 1.0F);
         float loX = (steps & 1) != 0 ? x + margin : x - 8.0F;
         float hiX = (steps & 2) != 0 ? x + 1.0F - margin : x + 9.0F;
         float loZ = (steps & 4) != 0 ? z + margin : z - 8.0F;
         float hiZ = (steps & 8) != 0 ? z + 1.0F - margin : z + 9.0F;
         float aax = Math.abs(ax);
         float aaz = Math.abs(az);
         float hw = 0.5F * width;
         if (aax > 0.02F) {
            hw = Math.min(hw, 0.5F * (hiX - loX) / aax);
         }

         if (aaz > 0.02F) {
            hw = Math.min(hw, 0.5F * (hiZ - loZ) / aaz);
         }

         hw = Math.max(0.06F, hw);
         float nx = Math.max(loX + aax * hw, Math.min(hiX - aax * hw, cx));
         float nz = Math.max(loZ + aaz * hw, Math.min(hiZ - aaz * hw, cz));
         return taper < 0.999F
            ? new float[]{cx + (nx - cx) * taper, cz + (nz - cz) * taper, width + (2.0F * hw - width) * taper}
            : new float[]{nx, nz, 2.0F * hw};
      }
   }

   private void growthOf(float open, float patch, int stepCount) {
      float steps = stepCount * this.cfg.wallTaper;
      float hs = this.cfg.heightSpread();
      this.curGrowth = spread(1.0F + 0.45F * this.curMoist, hs)
         * spread(Math.max(0.7F, Math.min(1.3F, 1.0F - 0.15F * this.curConv)), hs)
         * spread(steps <= 0.0F ? 1.0F : Math.max(0.8F, 1.0F - 0.1F * steps), hs)
         * spread(0.88F + 0.24F * patch, hs)
         * spread(0.62F + 0.38F * this.curEdge, hs)
         * spread(1.0F - 0.45F * this.curFrost, hs);
      float hollow = Math.max(0.0F, Math.min(1.0F, 0.5F - 0.25F * this.curConv));
      this.curTallCond = 1.5F
         * open
         * open
         * (0.55F + 1.6F * this.curMoist)
         * (0.75F + 0.5F * hollow)
         * (steps <= 0.0F ? 1.0F : Math.max(0.3F, 1.0F - 0.25F * steps))
         * this.curEdge
         * this.curEdge
         * (1.0F - 0.95F * this.curFrost);
   }

   private float groundAt(float wx, float wz, int bx, int by, int bz) {
      int dx = Math.max(-1, Math.min(1, (int)Math.floor(wx) - bx));
      int dz = Math.max(-1, Math.min(1, (int)Math.floor(wz) - bz));
      if (dx == 0 && dz == 0) {
         return by + this.curTop;
      } else {
         int idx = dx + 1 + (dz + 1) * 3;
         if ((this.gKnown & 1 << idx) == 0) {
            this.gKnown |= 1 << idx;
            this.gnd[idx] = this.neighbourSurface(bx + dx, by, bz + dz);
         }

         return this.gnd[idx];
      }
   }

   private float neighbourSurface(int x, int y, int z) {
      this.gMp.set(x, y + 1, z);
      BlockState s = this.world.getBlockState(this.gMp);
      float t = partialFrac(s);
      if (t > 0.0F) {
         return y + 1 + t;
      } else if (!s.isAir() && !s.getCollisionShape(this.world, this.gMp).isEmpty()) {
         return y + 1;
      } else {
         this.gMp.set(x, y, z);
         s = this.world.getBlockState(this.gMp);
         t = partialFrac(s);
         if (t > 0.0F) {
            return y + t;
         } else if (!s.isAir() && !s.getCollisionShape(this.world, this.gMp).isEmpty()) {
            return y + 1;
         } else {
            this.gMp.set(x, y - 1, z);
            s = this.world.getBlockState(this.gMp);
            t = partialFrac(s);
            if (t > 0.0F) {
               return y - 1 + t;
            } else {
               return !s.isAir() && !s.getCollisionShape(this.world, this.gMp).isEmpty() ? y : y - 1;
            }
         }
      }
   }

   private float sinkFor(int x, int y, int z, float cx, float cz, float ax, float az, float width) {
      float hw = width * 0.5F;
      float e1x = cx - ax * hw;
      float e1z = cz - az * hw;
      float e2x = cx + ax * hw;
      float e2z = cz + az * hw;
      if ((int)Math.floor(e1x) == x && (int)Math.floor(e1z) == z && (int)Math.floor(e2x) == x && (int)Math.floor(e2z) == z) {
         return 0.0F;
      } else {
         float low = Math.min(this.groundAt(cx, cz, x, y, z), Math.min(this.groundAt(e1x, e1z, x, y, z), this.groundAt(e2x, e2z, x, y, z)));
         return Math.max(0.0F, Math.min(0.32F, y + this.curTop - low));
      }
   }

   private boolean neighbourOk(boolean[] nOk, int x, int y, int z, int dx, int dz) {
      int idx = dx + 1 + (dz + 1) * 3;
      if ((this.nOkKnown & 1 << idx) != 0) {
         return nOk[idx];
      } else {
         this.nOkKnown |= 1 << idx;
         MutableBlockPos mp = new MutableBlockPos(x + dx, y, z + dz);
         BlockState n = this.world.getBlockState(mp);
         boolean ok = false;
         if (!n.isAir() && !GrassBlocks.is(n) && n.isFaceSturdy(this.world, mp, Direction.UP)) {
            mp.set(x + dx, y + 1, z + dz);
            BlockState a = this.world.getBlockState(mp);
            ok = a.getCollisionShape(this.world, mp).isEmpty() && a.getFluidState().isEmpty();
         }

         nOk[idx] = ok;
         return ok;
      }
   }

   private void addBlock(int x, int y, int z, int rgb, float open, boolean[] nOk) {
      GrassMeshBuilder.Rng rng = new GrassMeshBuilder.Rng(x * 73856093 ^ y * 19349663 ^ z * 83492791 ^ 1540483477);
      float patch = vnoise(x * 0.11F, z * 0.11F, 11);
      float heightVar = vnoise(x * 0.07F, z * 0.07F, 23);
      this.curSteps = this.tier <= 2 ? this.stepBits(x, y, z) : 0;
      this.growthOf(open, patch, Integer.bitCount(hardSteps(this.curSteps)));
      this.curCc = this.blkTufts && this.decorOn && this.tier <= 2 ? this.cloverCoverAt(x, z, open) : 0.0F;
      if (this.blkTufts && this.curCc < 0.8F && this.carpetClaimed(x, z)) {
         this.curCc = 0.8F;
      }

      this.gatherClear(x, z, open);
      if (this.blkImp) {
         this.addImposter(x, y, z, rgb, open, heightVar);
      }

      if (this.blkTufts) {
         if (!this.curFlat) {
            this.addTufts(x, y, z, rgb, open, nOk, rng, patch, heightVar);
            this.addMossCover(x, y, z, rgb);
         }

         if (this.tier <= 2 && this.decorOn) {
            this.addLawnCover(x, y, z, rgb, open);
            if (!this.curShelter && !this.curFlat) {
               this.addDecor(x, y, z, rgb, open, heightVar, false);
            }
         }
      }
   }

   private void gatherClear(int x, int z, float open) {
      this.clrN = 0;
      if (this.blkTufts
         && this.decorOn
         && this.tier <= 2
         && hardSteps(this.curSteps) == 0
         && !(this.curFrost > 0.35F)
         && !(this.curEdge < 0.25F)
         && !this.curShelter
         && !this.curFlat) {
         float forest = smooth((0.6F - open) / 0.4F);
         float cq = this.classAt(x, z);
         float builtK = this.curBuilt * smooth(open / 0.15F);
         float habShort = 1.0F - smooth((cq - 0.25F) / 0.35F);
         int cix = Math.floorDiv(x, 3);
         int ciz = Math.floorDiv(z, 3);

         for (int jz = -1; jz <= 1; jz++) {
            for (int jx = -1; jx <= 1; jx++) {
               if (this.clrN < 20 && this.cloverPatchOf(cix + jx, ciz + jz, x, z, forest)) {
                  float cover = Math.max(0.95F * forest, builtK);
                  if (!this.cpBuiltOnly && !this.cpForestOnly || !(cover * this.curEdge < 0.05F)) {
                     this.clrX[this.clrN] = this.cpX;
                     this.clrZ[this.clrN] = this.cpZ;
                     this.clrRX[this.clrN] = this.cpRX;
                     this.clrRZ[this.clrN] = this.cpRZ;
                     this.clrC[this.clrN] = 1.0F;
                     this.clrS[this.clrN] = 0.0F;
                     this.clrStr[this.clrN] = Math.min(
                        0.95F, (0.12F + (!this.cpBuiltOnly && !this.cpForestOnly ? 0.5F * habShort : 0.0F) + 0.8F * cover) * this.curEdge
                     );
                     this.clrBush[this.clrN] = false;
                     this.clrN++;
                  }
               }
            }
         }

         float habC = smooth((cq - 0.04F) / 0.16F) * (1.0F - smooth((cq - 0.62F) / 0.2F));
         float suitField = (0.65F + 0.35F * habC) * this.curEdge * (1.0F - smooth((cq - 0.2F) / 0.12F));
         float suitForest = forest * this.curEdge * (1.0F - smooth((cq - 0.45F) / 0.12F));
         if (!(Math.max(suitField, suitForest) < 0.03F)) {
            int bix = Math.floorDiv(x, 3);
            int biz = Math.floorDiv(z, 3);

            for (int jz = -1; jz <= 1; jz++) {
               for (int jxx = -1; jxx <= 1; jxx++) {
                  if (this.clrN < 20 && this.bushPatchOf(bix + jxx, biz + jz, x, z)) {
                     GrassMeshBuilder.BushP bp = this.bushRawOf(bix + jxx, biz + jz);
                     float suitB = bp.forestOnly ? suitForest : suitField;
                     if (!(suitB < 0.03F)) {
                        this.clrX[this.clrN] = bp.cx;
                        this.clrZ[this.clrN] = bp.cz;
                        this.clrRX[this.clrN] = bp.rx;
                        this.clrRZ[this.clrN] = bp.rz;
                        this.clrC[this.clrN] = bp.cth;
                        this.clrS[this.clrN] = bp.sth;
                        this.clrStr[this.clrN] = Math.min(1.0F, 0.2F + 1.5F * suitB);
                        this.clrBush[this.clrN] = true;
                        this.clrN++;
                     }
                  }
               }
            }
         }
      }
   }

   private float cloverSkirt(float tx, float tz) {
      float keep = 1.0F;

      for (int n = 0; n < this.clrN; n++) {
         if (!this.clrBush[n]) {
            float ex = (tx - this.clrX[n]) / this.clrRX[n];
            float ez = (tz - this.clrZ[n]) / this.clrRZ[n];
            float out = ((float)Math.sqrt(ex * ex + ez * ez) - 1.0F) * Math.min(this.clrRX[n], this.clrRZ[n]);
            float k = lerp(0.28F, 1.0F, smooth(out / 1.7F));
            keep = Math.min(keep, lerp(1.0F, k, Math.min(1.0F, 1.25F * this.clrStr[n])));
         }
      }

      return keep;
   }

   private boolean onDecor(float tx, float tz, float h, float rnd) {
      float mc = 0.1F * Math.min(1.0F, h);
      float mb = 0.15F * Math.min(1.0F, h);
      float tall = smooth((h - 0.15F) / 0.4F);
      float pClear = 0.0F;

      for (int n = 0; n < this.clrN; n++) {
         float dx = tx - this.clrX[n];
         float dz = tz - this.clrZ[n];
         float lx = dx * this.clrC[n] + dz * this.clrS[n];
         float lz = -dx * this.clrS[n] + dz * this.clrC[n];
         float len = (float)Math.sqrt(lx * lx + lz * lz);
         float ex = lx / this.clrRX[n];
         float ez = lz / this.clrRZ[n];
         float dd0 = (float)Math.sqrt(ex * ex + ez * ez);
         float m = this.clrBush[n] ? mb : mc;
         float dd = len > m ? dd0 * (1.0F - m / len) : 0.0F;
         float core = this.clrBush[n] ? smooth((1.0F - dd) / 0.35F) : smooth((0.9F - dd) / 0.6F);
         pClear = Math.max(pClear, core * this.clrStr[n] * (this.clrBush[n] ? 0.6F + 0.4F * tall : 0.3F + 0.7F * tall));
      }

      return rnd < pClear;
   }

   private int tuftTotal(GrassMeshBuilder.Rng rng, float patch) {
      float full = 6.5F * this.cfg.density * (0.6F + 0.8F * patch);
      int total = (int)full;
      if (rng.next() < full - total) {
         total++;
      }

      return total;
   }

   private static int rankOf(int blockSeed, int i) {
      return Math.min(15, (int)(16.0F * hash(blockSeed, i + 1, 977)));
   }

   private static int blockSeedOf(int x, int y, int z) {
      return x * 73856093 ^ y * 19349663 ^ z * 83492791 ^ 625341585;
   }

   private boolean anyKept(int x, int y, int z, float patch) {
      int total = this.tuftTotal(new GrassMeshBuilder.Rng(x * 73856093 ^ y * 19349663 ^ z * 83492791 ^ 1540483477), patch);
      int bs = blockSeedOf(x, y, z);
      int keep = KEEP[this.tier];

      for (int i = 0; i < total; i++) {
         if (rankOf(bs, i) < keep) {
            return true;
         }
      }

      return false;
   }

   private float impChance(float patch) {
      return Math.min(0.9F, 0.3F * this.cfg.density * (0.6F + 0.8F * patch));
   }

   private void addImposter(int x, int y, int z, int rgb, float open, float heightVar) {
      GrassMeshBuilder.Rng r = new GrassMeshBuilder.Rng(x * 73856093 ^ y * 19349663 ^ z * 83492791 ^ 2050694237);
      float px = x + 0.1F + 0.8F * r.next();
      float pz = z + 0.1F + 0.8F * r.next();
      float cq = this.classAt(x, z) * this.biomeK(x, y, z);
      float sv = this.cfg.heightRandom * 0.88F;
      float hc = classHeight(cq, open);
      hc = hc >= 0.62F ? 0.62F * (float)Math.pow(hc / 0.62F, sv) : 0.62F * (float)Math.pow(hc / 0.62F, Math.min(sv, 1.0F));
      float wHigh = smooth((hc - 0.15F) / 0.3F);
      hc *= lerp(1.0F, lerp(0.3F, 0.58F, open) / 0.58F, wHigh);
      hc *= lerp(1.0F, this.cfg.height, wHigh);
      hc *= lerp(1.0F, this.curGrowth, smooth((cq - 0.1F) / 0.25F));
      float ph = Math.max(0.14F, Math.min(1.6F, hc * (0.85F + 0.3F * r.next())));
      if (this.curShelter) {
         ph = Math.min(ph, Math.max(0.08F, this.curRoom - 0.03F));
      }

      float width = Math.min(2.6F, (1.4F + 1.0F * r.next()) * this.cfg.clumpSize);
      float yaw = r.next() * (float) Math.PI;
      float ax = (float)Math.cos(yaw);
      float az = (float)Math.sin(yaw);
      float seed = yawSeed(yaw);
      float rootY = y + this.curTop - 0.03F;
      int br = rgb >> 16 & 0xFF;
      int bg = rgb >> 8 & 0xFF;
      int bbl = rgb & 0xFF;
      this.cvNow = this.cfg.colorVariation * 0.9F * 0.8F;
      this.setAge(0.8F * (vnoise(x * 0.13F, z * 0.13F, 77) - 0.5F) * 2.0F, 0.0F, warmPatch(x, z), 0.0F);
      this.flowerAmt = 0.0F;
      this.frostNow = this.curFrost * 0.5F;
      this.planeSeedF = r.next();
      this.curRank = 16;
      if (this.curSteps != 0) {
         float[] fit = fitToSteps(x, z, this.curSteps, px, pz, ax, az, width, ph, this.cfg.wallTaper);
         px = fit[0];
         pz = fit[1];
         width = fit[2];
      }

      float topHalf = width * 0.22F;
      float botHalf = width * 0.5F;
      this.packCol(br, bg, bbl, 0.5F, 0.0F, 0.58F);
      int r0 = this.packR;
      int g0 = this.packG;
      int b0 = this.packB;
      this.packCol(br, bg, bbl, 0.5F, 1.0F, 1.02F);
      int r1 = this.packR;
      int g1 = this.packG;
      int b1 = this.packB;
      this.vert(px - ax * botHalf, rootY, pz - az * botHalf, r0, g0, b0, 0.0F, ph, seed, px, pz);
      this.vert(px + ax * botHalf, rootY, pz + az * botHalf, r0, g0, b0, 0.0F, ph, seed, px, pz);
      this.vert(px + ax * topHalf, rootY + ph, pz + az * topHalf, r1, g1, b1, 1.0F, ph, seed, px, pz);
      this.vert(px - ax * topHalf, rootY + ph, pz - az * topHalf, r1, g1, b1, 1.0F, ph, seed, px, pz);
      this.minYSeen = Math.min(this.minYSeen, y);
      this.maxYSeen = Math.max(this.maxYSeen, (int)Math.ceil(rootY + ph) + 1);
   }

   private void addTufts(int x, int y, int z, int rgb, float open, boolean[] nOk, GrassMeshBuilder.Rng rng, float patch, float heightVar) {
      int total = this.tuftTotal(rng, patch);
      if (total > 0) {
         if (this.curBuilt > 0.0F) {
            float dn = Math.max(0.0F, Math.min(1.0F, (vnoise(x * 0.21F - 7.7F, z * 0.21F + 2.9F, 4650) - 0.5F) * 2.0F + 0.5F));
            float mult = 0.55F + 1.15F * dn;
            total = Math.max(3, Math.round(total * (1.0F + (mult - 1.0F) * this.curBuilt)));
         }

         float aspect = 1.5F;
         int keep = KEEP[this.tier];
         int br = rgb >> 16 & 0xFF;
         int bg = rgb >> 8 & 0xFF;
         int bbl = rgb & 0xFF;
         this.cvNow = this.cfg.colorVariation * 0.9F * 0.8F;
         boolean smoothTex = !this.cfg.pixelStyle && this.tex;
         boolean pixel = !smoothTex;
         int blockSeed = blockSeedOf(x, y, z);
         float areaN = (vnoise(x * 0.05F, z * 0.05F, 51) - 0.5F) * 2.0F;
         float ageN = (vnoise(x * 0.13F, z * 0.13F, 77) - 0.5F) * 2.0F;
         float warmW = warmPatch(x, z);
         float flowerW = flowerPatch(x, z);
         this.curSeedAge = vnoise(x * 0.1F + 9.1F, z * 0.1F - 4.4F, 6301);
         float cq = this.classAt(x, z) * this.biomeK(x, y, z);
         float sv = this.cfg.heightRandom * 0.88F;
         float hc = classHeight(cq, open);
         hc = hc >= 0.62F ? 0.62F * (float)Math.pow(hc / 0.62F, sv) : 0.62F * (float)Math.pow(hc / 0.62F, Math.min(sv, 1.0F));
         float wHigh = smooth((hc - 0.15F) / 0.3F);
         hc *= lerp(1.0F, lerp(0.3F, 0.58F, open) / 0.58F, wHigh);
         hc *= lerp(1.0F, this.cfg.height, wHigh);
         hc *= lerp(1.0F, this.curGrowth, smooth((cq - 0.1F) / 0.25F));
         float jit = 0.2F * Math.min(sv, 2.0F);
         float popChance = Math.min(0.5F, 0.06F * sv * smooth((cq - 0.45F) / 0.2F) * (this.curTallCond / 0.825F));
         float densK = pointsAt(DENS_Q, DENS_K, cq);
         densK += (1.0F - densK) * openLift(open) * smooth((cq - 0.1F) / 0.15F);
         float leafK = lerp(lerp(0.6F, 0.8F, smooth((cq - 0.05F) / 0.15F)), 1.0F, smooth((cq - 0.25F) / 0.2F));
         total = Math.max(1, Math.round(total * densK * leafK));
         int mainTotal = total;
         if (this.curFrost <= 0.35F) {
            float underF = total * 0.4F * smooth((cq - 0.35F) / 0.3F);
            int underN = (int)underF;
            if (hash(blockSeed, 0, 7801) < underF - underN) {
               underN++;
            }

            total += underN;
         }

         float mossFl = 0.05F * smooth((vnoise(x * 0.33F + 5.5F, z * 0.33F + 8.1F, 4709) - 0.7F) / 0.08F);
         int mossGroup = Math.floorDiv(x * 5 + 2, 15) * 7919 + Math.floorDiv(z * 5 + 2, 15) * 104729;
         this.mossFn = 0;
         this.gradOn = true;
         this.blendNow = this.curGround != null;

         for (int i = 0; i < total; i++) {
            boolean under = i >= mainTotal;
            this.curRank = rankOf(blockSeed, i);
            if (this.curRank < keep
               && (!(this.curEdge < 0.999F) || !(hash(blockSeed, i, 7301) >= this.curEdge))
               && (!(this.curFrost > 0.0F) || !(hash(blockSeed, i, 7311) < 0.5F * this.curFrost))) {
               int planes = this.tier < 1 && this.curRank < 8 ? 2 : 1;
               GrassMeshBuilder.Rng tr0 = new GrassMeshBuilder.Rng(blockSeed + (i + 1) * -1640531535);
               float pu = tr0.next();
               float pv = tr0.next();
               float qa = hash(blockSeed, 0, 4413) + (i + 1) * 0.7548777F + 0.25F * (pu - 0.5F);
               float qb = hash(blockSeed, 0, 4414) + (i + 1) * 0.5698403F + 0.25F * (pv - 0.5F);
               pu = qa - (float)Math.floor(qa);
               pv = qb - (float)Math.floor(qb);
               qa = hc;
               qb = 0.22F * Math.min(sv, 1.6F) * (1.0F - 0.45F * smooth((cq - 0.7F) / 0.3F));
               if (qb > 0.001F) {
                  float qj = hash(blockSeed, i, 4801) + hash(blockSeed, i, 4802) - 1.0F;
                  float qFloor = lerp(0.0F, 0.22F, smooth((cq - 0.16F) / 0.1F));
                  float qT = Math.max(qFloor, Math.min(1.0F, cq + qj * qb));
                  qa = this.tuftClassHeight(qT, open, sv);
               }

               float h = qa * (1.0F - jit + 2.0F * jit * tr0.next());
               float tallRoll = tr0.next();
               float tallAmount = tr0.next();
               if (tallRoll < popChance) {
                  h *= 1.25F + 0.4F * tallAmount;
               }

               float widthJitter = 0.85F + 0.3F * tr0.next();
               float tuftJ = tr0.next() * 2.0F - 1.0F;
               float age = Math.max(-1.0F, Math.min(1.0F, 1.5F * (0.8F * ageN + 0.2F * (tr0.next() * 2.0F - 1.0F))));
               this.setAge(age, 0.08F * areaN + 0.07F * tuftJ, warmW, hash(blockSeed, i, 6104) * 2.0F - 1.0F);
               h *= Math.max(0.3F, 1.0F + 0.35F * age * sv * wHigh);
               h = Math.max(0.09F, Math.min(h, 1.65F));
               if (under) {
                  float uBase = Math.max(0.31F, Math.min(0.46F, hc * 0.45F));
                  h = Math.max(0.31F, Math.min(0.48F, uBase * (0.85F + 0.3F * hash(blockSeed, i, 7802))));
               }

               if (this.frN > 0) {
                  float fz;
                  float fx;
                  if (h < 0.5F) {
                     float qax = hash(blockSeed, 0, 4411) + i * 0.7548777F;
                     float qbx = hash(blockSeed, 0, 4412) + i * 0.5698403F;
                     fx = 0.06F + 0.88F * (qax - (float)Math.floor(qax));
                     fz = 0.06F + 0.88F * (qbx - (float)Math.floor(qbx));
                  } else {
                     fx = -0.1F + 1.2F * pu;
                     fz = -0.1F + 1.2F * pv;
                  }

                  h = Math.max(0.09F, h * lerp(0.14F, 1.0F, this.fringeAt(fx, fz)));
               }

               if (this.clrN > 0) {
                  float sx;
                  float sz;
                  if (h < 0.5F) {
                     float qax = hash(blockSeed, 0, 4411) + i * 0.7548777F;
                     float qbx = hash(blockSeed, 0, 4412) + i * 0.5698403F;
                     sx = 0.06F + 0.88F * (qax - (float)Math.floor(qax));
                     sz = 0.06F + 0.88F * (qbx - (float)Math.floor(qbx));
                  } else {
                     sx = -0.1F + 1.2F * pu;
                     sz = -0.1F + 1.2F * pv;
                  }

                  h = Math.max(0.09F, h * this.cloverSkirt(x + sx, z + sz));
               }

               if (this.curShelter) {
                  h = Math.min(h, Math.max(0.1F, this.curRoom - 0.06F));
               }

               if (this.curBuilt > 0.0F) {
                  h = Math.min(h, lerp(1.65F, 0.46F, this.curBuilt));
               }

               boolean mossT = this.tex && this.tier <= 1 && this.curFrost <= 0.35F && h < 0.3F;
               if (!(this.curCc > 0.0F) || !(h < 0.5F) || !(hash(blockSeed, i, 7451) < (mossT ? 0.3F : 0.85F) * this.curCc)) {
                  this.pickFlower(blockSeed, i, h, flowerW);
                  this.frostNow = this.curFrost > 0.0F ? this.curFrost * (0.45F + 0.55F * hash(blockSeed, i, 6201)) : 0.0F;
                  boolean small = h < 0.5F;
                  if (mossT && this.tier == 0 && hash(blockSeed, i, 4724) < 1.0F) {
                     boolean var139 = true;
                  } else {
                     boolean var10000 = false;
                  }

                  boolean grd = false;
                  this.gradSoft = small || grd;
                  int copies = mossT ? (this.tier == 0 ? (grd ? 1 : 3) : 1) : 1;
                  float hv = hash(blockSeed, i, 4431);
                  int planesUse = grd
                     ? (this.tier == 0 ? 2 : 1)
                     : (
                        mossT
                           ? (this.tier == 0 ? 2 : 1)
                           : (
                              small && this.tex
                                 ? (this.tier == 0 ? (this.curRank < 8 && !under ? 3 : 2) : (this.tier == 1 && this.curRank < 8 ? 2 : 1))
                                 : (grd ? (this.tier == 0 ? 3 : (this.tier == 1 ? 2 : 1)) : planes)
                           )
                     );
                  float px = 0.5F;
                  float pz = 0.5F;
                  if (!small) {
                     px = -0.1F + 1.2F * pu;
                     pz = -0.1F + 1.2F * pv;
                     if (px < 0.0F || px >= 1.0F || pz < 0.0F || pz >= 1.0F) {
                        int nx = px < 0.0F ? -1 : (px >= 1.0F ? 1 : 0);
                        int nz = pz < 0.0F ? -1 : (pz >= 1.0F ? 1 : 0);
                        if (nOk == null || !this.neighbourOk(nOk, x, y, z, nx, nz)) {
                           px = Math.max(0.05F, Math.min(0.95F, px));
                           pz = Math.max(0.05F, Math.min(0.95F, pz));
                        }
                     }
                  }

                  if (this.clrN <= 0 || small || !this.onDecor(x + px, z + pz, h, hash(blockSeed, i, 7477))) {
                     float blockRoot = y + this.curTop - 0.03F;
                     float baseYaw = tr0.next() * (float) Math.PI;
                     float r2u = hash(blockSeed, 0, 4411);
                     float r2v = hash(blockSeed, 0, 4412);

                     for (int cp = 0; cp < copies; cp++) {
                        float cpx = px;
                        float cpz = pz;
                        if (!small && cp > 0) {
                           cpx = Math.max(0.05F, Math.min(0.95F, px + (hash(blockSeed, i * 8 + cp, 4731) - 0.5F) * 0.8F));
                           cpz = Math.max(0.05F, Math.min(0.95F, pz + (hash(blockSeed, i * 8 + cp, 4732) - 0.5F) * 0.8F));
                        }

                        if (small) {
                           int q = i + cp * 512;
                           float qu = r2u + q * 0.7548777F;
                           float qv = r2v + q * 0.5698403F;
                           cpx = 0.06F + 0.88F * (qu - (float)Math.floor(qu)) + (hash(blockSeed, q, 4413) - 0.5F) * 0.08F;
                           cpz = 0.06F + 0.88F * (qv - (float)Math.floor(qv)) + (hash(blockSeed, q, 4414) - 0.5F) * 0.08F;
                        }

                        if (this.clrN <= 0 || !small || !this.onDecor(x + cpx, z + cpz, h, hash(blockSeed, i * 4 + cp, 7478))) {
                           float cpYaw = baseYaw + cp * 2.399963F;

                           for (int k = 0; k < planesUse; k++) {
                              GrassMeshBuilder.Rng pr = new GrassMeshBuilder.Rng(blockSeed * 31 + (i + 1) * 2135587861 + (k + 1 + 8 * cp) * -2048144789);
                              float yaw = cpYaw + k * (float) (Math.PI / 3) + (pr.next() - 0.5F) * 0.35F;
                              float ax = (float)Math.cos(yaw);
                              float az = (float)Math.sin(yaw);
                              float off = (pr.next() - 0.5F) * ((!small || !this.tex) && !grd ? 0.2F : 0.08F);
                              float cx = x + cpx - az * off;
                              float cz = z + cpz + ax * off;
                              float ph = Math.min(1.7F, h * (0.82F + 0.3F * pr.next()));
                              if (this.curShelter) {
                                 ph = Math.min(ph, Math.max(0.08F, this.curRoom - 0.03F));
                              }

                              int rowsKept = 0;
                              if (small && mossT) {
                                 ph = h * (0.88F + 0.24F * hash(blockSeed, i * 4 + k, 4703)) * 1.0F;
                                 if (this.curShelter) {
                                    ph = Math.min(ph, Math.max(0.05F, this.curRoom - 0.03F));
                                 }

                                 rowsKept = 9;
                              } else if (small) {
                                 rowsKept = smallRows(Math.min(1.7F, h * (0.85F + 0.3F * hv)));
                                 if (this.curShelter) {
                                    rowsKept = Math.max(5, Math.min(rowsKept, (int)((this.curRoom - 0.03F) / 0.04F)));
                                 }

                                 ph = rowsKept * 0.04F * 1.0F;
                              } else if (!pixel) {
                                 ph = Math.max(ph, 0.2F);
                                 if (this.curShelter) {
                                    ph = Math.min(ph, Math.max(0.08F, this.curRoom - 0.03F));
                                 }
                              }

                              int rowsTex = small && mossT ? Math.min(15, 15) : (small ? Math.min(15, rowsKept + 3) : rowsKept);
                              float seed = yawSeed(yaw);
                              this.planeSeedF = pr.next();
                              float variantRnd = pr.next();
                              int variant0 = Math.min(7, (int)(variantRnd * 8.0F));
                              int variant = this.tex && smoothTex ? DrawArt.pickVariant(ph, variantRnd, variant0) : variant0;
                              float aspectUse = this.tex && smoothTex ? DrawArt.aspectOf(variant, aspect) : aspect;
                              float wph = pixel ? ph : (this.tex && smoothTex && DrawArt.ownProportions() ? ph : Math.max(ph, 0.6F));
                              float width0 = small
                                 ? Math.max(
                                       0.12F,
                                       (mossT ? 0.9F + 0.4F * hash(blockSeed, i, 4706) : 1.0752F * widthJitter)
                                          * (small ? (0.85F + 0.4F * hash(blockSeed, i, 4430)) * (0.78F + 0.22F * Math.min(1.0F, (rowsKept - 6) / 5.0F)) : 1.0F)
                                    )
                                    * this.cfg.clumpSize
                                 : Math.max(0.16F, Math.min(1.5F, wph * aspectUse * widthJitter)) * this.cfg.clumpSize;
                              if (!mossT) {
                                 width0 *= 1.0F;
                              }

                              float width = Math.min(width0 * WMUL[this.tier], Math.max(width0, 2.6F));
                              if (grd) {
                                 float tg = Math.max(0.0F, Math.min(1.0F, (h - 0.15F) / 0.75F));
                                 ph = (0.34F + 0.34F * tg) * (0.88F + 0.24F * hash(blockSeed, i * 4 + k, 4721));
                                 if (this.curShelter) {
                                    ph = Math.min(ph, Math.max(0.05F, this.curRoom - 0.03F));
                                 }

                                 width0 = ph * 2.4F * (0.9F + 0.25F * hash(blockSeed, i * 4 + k, 4723)) * this.cfg.clumpSize;
                                 width = Math.min(width0 * WMUL[this.tier], Math.max(width0, 2.6F));
                              }

                              float rootY = blockRoot;
                              if (nOk != null) {
                                 float sink = this.sinkFor(x, y, z, cx, cz, ax, az, width);
                                 if (sink > 0.0F) {
                                    rootY = blockRoot - sink;
                                    this.minYSeen = Math.min(this.minYSeen, y - 1);
                                 }
                              }

                              if (this.curSteps != 0) {
                                 float[] fit = fitToSteps(x, z, this.curSteps, cx, cz, ax, az, width, ph, this.cfg.wallTaper);
                                 cx = fit[0];
                                 cz = fit[1];
                                 width = fit[2];
                                 rootY = blockRoot;
                              }

                              if (this.tex) {
                                 int region;
                                 int bands;
                                 if (grd) {
                                    region = TuftData.region(variant, this.tier == 0 ? (smoothTex ? 19 : 6) : (smoothTex ? 22 : 15));
                                    bands = this.tier == 0 ? 3 : (this.tier == 1 ? 2 : 1);
                                 } else if (this.tier == 0) {
                                    if (small) {
                                       region = TuftData.region(variant, smoothTex ? 17 + smoothCrop(rowsTex) : 1 + rowsTex - 5);
                                       bands = mossT ? 3 : 4;
                                    } else if (Math.round(ph / 0.62F) >= 2) {
                                       region = TuftData.region(variant, smoothTex ? 16 : 12);
                                       bands = 5;
                                    } else {
                                       region = TuftData.region(variant, smoothTex ? 16 : 0);
                                       bands = 4;
                                    }
                                 } else if (this.tier == 1) {
                                    region = TuftData.region(variant, smoothTex ? (small ? 22 : 21) : (small ? 15 : 13));
                                    bands = 2;
                                 } else {
                                    region = TuftData.region(variant, smoothTex ? 23 : 14);
                                    bands = 1;
                                 }

                                 float lean = (small || grd) && this.tex && this.tier <= 1
                                    ? ((k & 1) == 0 ? 1.0F : -1.0F)
                                       * ((mossT && !grd ? 0.9F : 0.25F) + (mossT && !grd ? 0.9F : 0.45F) * hash(blockSeed, (i * 4 + cp) * 4 + k, 4477))
                                    : 0.0F;
                                 this.addTexturedSheet(region, bands, cx, cz, ax, az, width, rootY, ph, seed, br, bg, bbl, lean);
                              } else {
                                 float[][] sheet = this.tier == 0 && small ? RUNS_CROP[variant][rowsKept - 5] : this.runsFor(ph, variant);

                                 for (float[] run : sheet) {
                                    float shade = run[5];
                                    this.packCol(br, bg, bbl, (run[0] + run[1]) * 0.5F, (run[2] + run[3]) * 0.5F, shade);
                                    int ri = this.packR;
                                    int gi = this.packG;
                                    int bi = this.packB;
                                    float xa = (run[0] - 0.5F) * width;
                                    float xb = (run[1] - 0.5F) * width;
                                    float ya = rootY + run[2] * ph;
                                    float yb = rootY + run[3] * ph;
                                    this.vert(cx + ax * xa, ya, cz + az * xa, ri, gi, bi, run[2], ph, seed, cx, cz);
                                    this.vert(cx + ax * xb, ya, cz + az * xb, ri, gi, bi, run[2], ph, seed, cx, cz);
                                    this.vert(cx + ax * xb, yb, cz + az * xb, ri, gi, bi, run[3], ph, seed, cx, cz);
                                    this.vert(cx + ax * xa, yb, cz + az * xa, ri, gi, bi, run[3], ph, seed, cx, cz);
                                 }
                              }

                              this.minYSeen = Math.min(this.minYSeen, y);
                              this.maxYSeen = Math.max(this.maxYSeen, (int)Math.ceil(rootY + ph) + 1);
                           }

                           if (mossT && this.tier <= 1 && this.mossFn < this.mossFx.length && hash(blockSeed, i * 4 + cp, 4710) < mossFl) {
                              this.mossFx[this.mossFn] = x + cpx;
                              this.mossFz[this.mossFn] = z + cpz;
                              this.mossFs[this.mossFn] = blockSeed * 31 + i * 7 + cp;
                              this.mossFn++;
                           }
                        }
                     }
                  }
               }
            }
         }

         this.gradOn = false;
         this.blendNow = false;
         this.gradSoft = false;

         for (int f = 0; f < this.mossFn; f++) {
            this.addTinyFlower(
               this.mossFx[f],
               this.mossFz[f],
               y + this.curTop + 0.02F,
               br,
               bg,
               bbl,
               this.mossFs[f],
               TINY_COL[Math.min(TINY_COL.length - 1, (int)(hash(mossGroup, 3, 4712) * TINY_COL.length))]
            );
         }

         this.mossFn = 0;
      }
   }

   private static float shelterRoom(VoxelShape shape) {
      double ground = 0.0;
      double hang = 99.0;

      for (AABB b : shape.toAabbs()) {
         if (b.minY < 0.08) {
            ground += (b.maxX - b.minX) * (b.maxZ - b.minZ);
         } else {
            hang = Math.min(hang, b.minY);
         }
      }

      return !(ground >= 0.8) && !(hang < 0.22) ? (float)hang : -1.0F;
   }

   private static float lawnPatch(int x, int z) {
      float v = 0.65F * vnoise(x * 0.05F, z * 0.05F, 947) + 0.35F * vnoise(x * 0.13F + 17.3F, z * 0.13F - 9.1F, 951);
      return smooth((1.4F * (v - 0.5F) - 0.02F) / 0.22F);
   }

   private float tuftClassHeight(float q, float open, float sv) {
      float hq = classHeight(q, open);
      hq = hq >= 0.62F ? 0.62F * (float)Math.pow(hq / 0.62F, sv) : 0.62F * (float)Math.pow(hq / 0.62F, Math.min(sv, 1.0F));
      float wq = smooth((hq - 0.15F) / 0.3F);
      hq *= lerp(1.0F, lerp(0.3F, 0.58F, open) / 0.58F, wq);
      hq *= lerp(1.0F, this.cfg.height, wq);
      return hq * lerp(1.0F, this.curGrowth, smooth((q - 0.1F) / 0.25F));
   }

   private static float pointsAt(float[] qs, float[] vs, float q) {
      if (q <= qs[0]) {
         return vs[0];
      } else {
         for (int i = 1; i < qs.length; i++) {
            if (q <= qs[i]) {
               return lerp(vs[i - 1], vs[i], (q - qs[i - 1]) / (qs[i] - qs[i - 1]));
            }
         }

         return vs[vs.length - 1];
      }
   }

   private static float classQ(int x, int z) {
      float v = 0.65F * vnoise(x * 0.05F, z * 0.05F, 947)
         + 0.35F * vnoise(x * 0.13F + 17.3F, z * 0.13F - 9.1F, 951)
         + 0.12F * (vnoise(x * 0.17F + 3.1F, z * 0.17F - 5.7F, 4601) - 0.5F);
      int n = V_Q.length - 1;
      float r;
      if (v <= V_Q[0]) {
         r = 0.0F;
      } else if (v >= V_Q[n]) {
         r = 1.0F;
      } else {
         int j = 0;

         while (j < n - 1 && v >= V_Q[j + 1]) {
            j++;
         }

         r = (j + (v - V_Q[j]) / Math.max(1.0E-6F, V_Q[j + 1] - V_Q[j])) / n;
      }

      return 1.0F - r;
   }

   private static float bushField(float x, float z) {
      float bn = 0.65F * vnoise(x * 0.085F + 31.7F, z * 0.085F - 12.3F, 811) + 0.35F * vnoise(x * 0.21F - 7.7F, z * 0.21F + 19.1F, 817);
      return smooth((bn - 0.64F) / 0.14F);
   }

   private static float classBase(int x, int z) {
      return classQ(x, z) * (1.0F - Math.max(0.8F * bushField(x + 0.5F, z + 0.5F), 0.15F * flowerPatch(x, z)));
   }

   private float classAt(int x, int z) {
      float q = classBase(x, z);
      if (this.curBuilt > 0.0F) {
         q = lerp(q, q * 0.7F, this.curBuilt);
      }

      if (this.curShelter) {
         q = Math.min(q, 0.2F);
      }

      return q;
   }

   private static float openLift(float open) {
      return 1.0F * smooth((open - 0.35F) / 0.55F);
   }

   private static float classHeight(float q, float open) {
      float lo = pointsAt(CLASS_Q, CLASS_H, q);
      float lift = openLift(open);
      return lift <= 0.0F ? lo : lerp(lo, pointsAt(CLASS_Q, CLASS_H_OPEN, q), lift);
   }

   private float mossWide(int x, int z) {
      return this.tex && !(this.curFrost > 0.35F) ? smooth((0.3F - this.classAt(x, z)) / 0.22F) : 0.0F;
   }

   private static float shortOf(float open, float heightVar) {
      float hRel = lerp(0.3F, 0.58F, open) * (0.4F + 1.2F * heightVar);
      return smooth((0.6F - hRel) / 0.28F);
   }

   private void addLawnCover(int x, int y, int z, int rgb, float open) {
      if (!(this.curFrost > 0.35F) && !this.curFlat) {
         float forest = smooth((0.6F - open) / 0.45F);
         float lw = Math.max(forest * this.curEdge, this.mossWide(x, z) * this.curEdge);
         if (!(lw < 0.04F)) {
            boolean smoothTex = !this.cfg.plantsPixel();
            int bs = blockSeedOf(x, y, z) * 739982445 + 1374496523;
            int br = rgb >> 16 & 0xFF;
            int bg = rgb >> 8 & 0xFF;
            int bbl = rgb & 0xFF;
            this.cvNow = this.cfg.colorVariation * 0.9F * 0.8F;
            this.setAge(0.8F * (vnoise(x * 0.13F, z * 0.13F, 77) - 0.5F) * 2.0F, 0.0F, warmPatch(x, z), 0.0F);
            this.frostNow = 0.0F;
            this.flowerAmt = 0.0F;
            float shade = this.packMode ? 1.45F : 1.0F;
            float deep = smooth((lw - 0.03F) / 0.8F);
            float levelF = (1.0F - deep) * 5.0F + 4.4F * this.curCc;
            int level = (int)levelF;
            if (hash(bs, 9, 7509) < levelF - level) {
               level++;
            }

            if (Integer.bitCount(hardSteps(this.curSteps)) >= 3) {
               level = Math.max(level + 1, 3);
               if (hash(bs, 10, 7510) < 0.5F) {
                  level++;
               }
            }

            if (level < 5) {
               this.curRank = 10 + Math.min(5, (int)(hash(bs, 1, 7501) * 6.0F));
               this.planeSeedF = hash(bs, 2, 7502);
               int cv = Math.min(2, (int)(hash(bs, 3, 7503) * 3.0F));
               int rot = (int)(hash(bs, 4, 7504) * 4.0F) & 3;
               float yc = y + this.curTop + 0.045F;
               float[] qx = new float[]{x, x + 1, x + 1, x};
               float[] qz = new float[]{z, z, z + 1, z + 1};
               int[] ue = new int[]{0, 1, 1, 0};
               float[] uf = new float[]{0.0F, 0.0F, 1.0F, 1.0F};
               this.blendNow = this.curGround != null;

               for (int k = 0; k < 4; k++) {
                  int j = k + rot & 3;
                  this.packCol(br, bg, bbl, 0.5F, 0.45F, shade);
                  this.vert(
                     qx[k],
                     yc,
                     qz[k],
                     this.packR,
                     this.packG,
                     this.packB,
                     TuftData.code((smoothTex ? 244 : 229) + level * 3 + cv, ue[j], uf[j]),
                     0.04F,
                     this.planeSeedF,
                     x + 0.5F,
                     z + 0.5F
                  );
               }

               this.blendNow = false;
               this.minYSeen = Math.min(this.minYSeen, y);
               this.maxYSeen = Math.max(this.maxYSeen, y + 2);
            }

            if (Integer.bitCount(hardSteps(this.curSteps)) < 3) {
               if (!this.curShelter || !(this.curRoom < 0.35F)) {
                  float want = (this.tier == 0 ? 6.0F : (this.tier == 1 ? 3.0F : 1.5F)) * lw * lw * (1.0F - 0.9F * this.curCc);
                  int ns = (int)want;
                  if (hash(bs, 5, 7505) < want - ns) {
                     ns++;
                  }

                  float rootY = y + this.curTop - 0.03F;

                  for (int k = 0; k < ns; k++) {
                     int rows = 3 + Math.min(2, (int)(hash(bs, k, 7511) * 3.0F));
                     int v = Math.min(3, (int)(hash(bs, k, 7512) * 4.0F));
                     int rg = (smoothTex ? 217 : 205) + (rows - 3) * 4 + v;
                     float cx = x + 0.08F + 0.84F * hash(bs, k, 7513);
                     float cz = z + 0.08F + 0.84F * hash(bs, k, 7514);
                     float yaw = hash(bs, k, 7515) * (float) Math.PI;
                     float ax = (float)Math.cos(yaw);
                     float az = (float)Math.sin(yaw);
                     float width = 1.0752F * (0.85F + 0.3F * hash(bs, k, 7516));
                     this.curRank = 10 + Math.min(5, (int)(hash(bs, k, 7517) * 6.0F));
                     this.planeSeedF = hash(bs, k, 7518);
                     float lean = 0.1F + 0.55F * hash(bs, k, 7519);
                     float side = hash(bs, k, 7520) < 0.5F ? 1.0F : -1.0F;
                     float ph = rows * 0.04F;
                     int hm = hardSteps(this.curSteps);
                     if (hm != 0) {
                        float[] fit = fitToSteps(x, z, hm, cx, cz, ax, az, width, ph, this.cfg.wallTaper);
                        cx = fit[0];
                        cz = fit[1];
                        width = fit[2];
                     }

                     this.decorLeaf(
                        rg,
                        br,
                        bg,
                        bbl,
                        cx,
                        cz,
                        ax,
                        az,
                        -az * side,
                        ax * side,
                        ph * (float)Math.sin(lean),
                        width,
                        rootY,
                        ph * (float)Math.cos(lean),
                        ph,
                        yawSeed(yaw)
                     );
                  }
               }
            }
         }
      }
   }

   private void bushColourState(int hs, float wx, float wz) {
      this.cvNow = this.cfg.colorVariation * 0.9F * 0.8F;
      this.setAge(
         -0.12F + 0.16F * (hash(hs, 11, 9301) * 2.0F - 1.0F),
         0.04F * (hash(hs, 12, 9302) * 2.0F - 1.0F),
         0.25F * warmPatch((int)Math.floor(wx), (int)Math.floor(wz)),
         hash(hs, 13, 9303) * 2.0F - 1.0F
      );
      this.frostNow = 0.0F;
      this.flowerAmt = 0.0F;
      this.planeSeedF = hash(hs, 14, 9304);
   }

   private void decorColourState(int hs, float wx, float wz, float ageAmp) {
      this.cvNow = this.cfg.colorVariation * 0.9F * 0.8F;
      float age = (hash(hs, 11, 9301) * 2.0F - 1.0F) * ageAmp;
      this.setAge(age, 0.06F * (hash(hs, 12, 9302) * 2.0F - 1.0F), warmPatch((int)Math.floor(wx), (int)Math.floor(wz)), hash(hs, 13, 9303) * 2.0F - 1.0F);
      this.frostNow = 0.0F;
      this.flowerAmt = 0.0F;
      this.planeSeedF = hash(hs, 14, 9304);
   }

   private int packedCol() {
      return this.packR << 16 | this.packG << 8 | this.packB;
   }

   private void decorLeaf(
      int region,
      int br,
      int bg,
      int bbl,
      float cx,
      float cz,
      float ax,
      float az,
      float nx,
      float nz,
      float reach,
      float width,
      float rootY,
      float rise,
      float hWind,
      float seed
   ) {
      float xl = -0.5F * width;
      float xr = 0.5F * width;
      float shade = this.packMode ? 1.45F : 1.0F;
      float yb = rootY + rise;
      this.packCol(br, bg, bbl, 0.0F, 0.0F, shade);
      this.vert(cx + ax * xl, rootY, cz + az * xl, this.packR, this.packG, this.packB, TuftData.code(region, 0, 0.0F), hWind, seed, cx, cz);
      this.packCol(br, bg, bbl, 1.0F, 0.0F, shade);
      this.vert(cx + ax * xr, rootY, cz + az * xr, this.packR, this.packG, this.packB, TuftData.code(region, 1, 0.0F), hWind, seed, cx, cz);
      this.packCol(br, bg, bbl, 1.0F, 1.0F, shade);
      this.vert(
         cx + ax * xr + nx * reach, yb, cz + az * xr + nz * reach, this.packR, this.packG, this.packB, TuftData.code(region, 1, 1.0F), hWind, seed, cx, cz
      );
      this.packCol(br, bg, bbl, 0.0F, 1.0F, shade);
      this.vert(
         cx + ax * xl + nx * reach, yb, cz + az * xl + nz * reach, this.packR, this.packG, this.packB, TuftData.code(region, 0, 1.0F), hWind, seed, cx, cz
      );
      this.minYSeen = Math.min(this.minYSeen, (int)Math.floor(Math.min(rootY, yb)));
      this.maxYSeen = Math.max(this.maxYSeen, (int)Math.ceil(Math.max(rootY, yb)) + 1);
   }

   private void emitFern(float cx, float cz, float rootF, int rgb, float sc, float vStretch, int hs) {
      boolean smoothTex = !this.cfg.plantsPixel();
      int br = rgb >> 16 & 0xFF;
      int bg = rgb >> 8 & 0xFF;
      int bbl = rgb & 0xFF;
      cx = Math.max(this.originX - 0.4F, Math.min(this.originX + 16.4F, cx));
      cz = Math.max(this.originZ - 0.4F, Math.min(this.originZ + 16.4F, cz));
      float yawF = hash(hs, 1, 9104) * (float) (Math.PI * 2);
      float cs = (float)Math.cos(yawF);
      float sn = (float)Math.sin(yawF);
      float sy = sc * vStretch;
      boolean big = sc > 0.85F;
      int[] rows;
      int nF;
      if (this.tier == 0) {
         rows = big ? FERN_ROWS_NEAR : FERN_ROWS_SMALL;
         nF = sc > 1.0F ? 12 : (sc > 0.72F ? 10 : 8);
      } else if (this.tier == 1) {
         rows = FERN_ROWS_LITE;
         nF = big ? 8 : 6;
      } else {
         rows = FERN_ROWS_MID;
         nF = big ? 5 : 4;
      }

      this.decorColourState(hs, cx, cz, 0.7F);
      float shade = this.packMode ? 1.45F : 1.0F;
      float vr = hash(hs, 201, 9210);
      float[] vt = vr < 0.28F
         ? FERN_VARIETY[0]
         : (vr < 0.54F ? FERN_VARIETY[1] : (vr < 0.74F ? FERN_VARIETY[2] : (vr < 0.86F ? FERN_VARIETY[3] : FERN_VARIETY[4])));
      float vJ = 0.96F + 0.08F * hash(hs, 202, 9211);

      for (int r = 0; r < 6; r++) {
         for (int c = 0; c < 3; c++) {
            float ft = Math.max(0.0F, Math.min(1.0F, FernModel.ROW_V[r]));
            this.packCol(br, bg, bbl, c * 0.5F, ft, shade);
            float g = (0.94F + 0.08F * smooth(ft / 0.9F)) * vJ;
            this.packR = clamp255(this.packR * vt[0] * g * (1.0F + 0.03F * ft));
            this.packG = clamp255(this.packG * vt[1] * g);
            this.packB = clamp255(this.packB * vt[2] * g * (1.0F - 0.05F * ft));
            this.fernCol[r * 3 + c] = this.packedCol();
         }
      }

      int rl = smoothTex ? 203 : 201;
      int rr = smoothTex ? 204 : 202;
      this.curRank = 10 + Math.min(5, (int)(hash(hs, 4, 9108) * 6.0F));

      for (int f = 0; f < nF; f++) {
         int base = f * 54;
         float ex = FernModel.POS[base + 27 + 6] - FernModel.POS[base + 27];
         float ey = FernModel.POS[base + 27 + 7] - FernModel.POS[base + 27 + 1];
         float ez = FernModel.POS[base + 27 + 8] - FernModel.POS[base + 27 + 2];
         float lx = FernModel.POS[base + 36 + 3] - FernModel.POS[base + 9 + 3];
         float ly = FernModel.POS[base + 36 + 4] - FernModel.POS[base + 9 + 4];
         float lz = FernModel.POS[base + 36 + 5] - FernModel.POS[base + 9 + 5];
         float fnx = ey * lz - ez * ly;
         float fny = ez * lx - ex * lz;
         float fnz = ex * ly - ey * lx;
         float fnl = (float)Math.sqrt(fnx * fnx + fny * fny + fnz * fnz);
         float lam = 0.5F;
         if (fnl > 1.0E-6F) {
            if (fny < 0.0F) {
               fnx = -fnx;
               fny = -fny;
               fnz = -fnz;
            }

            float wx = (fnx * cs - fnz * sn) / fnl;
            float wz = (fnx * sn + fnz * cs) / fnl;
            float wy = fny / fnl;
            lam = Math.max(0.0F, Math.min(1.0F, wx * -0.5F + wy * 0.78F + wz * 0.38F));
         }

         float warm = smooth((lam - 0.4F) / 0.45F);
         float lite = (0.88F + 0.18F * lam) * (0.95F + 0.1F * hash(hs, 200 + f, 9201));
         float hj = hash(hs, 300 + f, 9212) - 0.5F;
         float fR = lite * (0.98F + 0.04F * warm) * (1.0F + 0.05F * hj);
         float fG = lite * (0.99F + 0.02F * warm);
         float fB = lite * (1.03F - 0.08F * warm) * (1.0F - 0.07F * hj);
         float rx = FernModel.POS[base + 45 + 3] - FernModel.POS[base + 3];
         float rz = FernModel.POS[base + 45 + 5] - FernModel.POS[base + 5];
         float seed = yawSeed((float)Math.atan2(rz * cs + rx * sn, rx * cs - rz * sn) + 1.5707963F);
         float hW = 0.55F * FernModel.RIB[f] * sc;

         for (int bnd = 0; bnd + 1 < rows.length; bnd++) {
            int ra = rows[bnd];
            int rb = rows[bnd + 1];

            for (int half = 0; half < 2; half++) {
               int region = half == 0 ? rl : rr;
               int c0 = half == 0 ? 0 : 1;
               int c1 = half == 0 ? 1 : 2;

               for (int q = 0; q < 4; q++) {
                  int row = q < 2 ? ra : rb;
                  int col = q != 0 && q != 3 ? c1 : c0;
                  int o = base + row * 9 + col * 3;
                  float mx = FernModel.POS[o];
                  float my = FernModel.POS[o + 1];
                  float mz = FernModel.POS[o + 2];
                  float vx = cx + (mx * cs - mz * sn) * sc;
                  float vz = cz + (mx * sn + mz * cs) * sc;
                  float vy = rootF + my * sy;
                  int c = this.fernCol[row * 3 + col];
                  int cr = clamp255((c >> 16 & 0xFF) * fR);
                  int cg = clamp255((c >> 8 & 0xFF) * fG);
                  int cb = clamp255((c & 0xFF) * fB);
                  this.vert(vx, vy, vz, cr, cg, cb, TuftData.code(region, q != 0 && q != 3 ? 1 : 0, FernModel.ROW_V[row]), hW, seed, cx, cz);
               }
            }
         }
      }

      this.minYSeen = Math.min(this.minYSeen, (int)Math.floor(rootF));
      this.maxYSeen = Math.max(this.maxYSeen, (int)Math.ceil(rootF + 0.7388F * sy) + 1);
   }

   private void addReplacedFerns(LevelChunk chunk, int minX, int minZ) {
      this.lvlReset();
      LevelChunkSection[] sections = chunk.getSections();
      MutableBlockPos pos = new MutableBlockPos();

      for (int si = 0; si < sections.length; si++) {
         LevelChunkSection section = sections[si];
         if (section != null && !section.hasOnlyAir() && section.maybeHas(s -> s.is(Blocks.FERN) || s.is(Blocks.LARGE_FERN) || PlantSet.coverFern(s))) {
            int baseY = chunk.getSectionYFromSectionIndex(si) << 4;

            for (int ly = 0; ly < 16; ly++) {
               for (int lz = 0; lz < 16; lz++) {
                  for (int lx = 0; lx < 16; lx++) {
                     BlockState st = section.getBlockState(lx, ly, lz);
                     boolean cover = PlantSet.coverFern(st);
                     boolean large = st.is(Blocks.LARGE_FERN);
                     if ((cover || large || st.is(Blocks.FERN)) && (!large || st.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER)) {
                        int x = minX + lx;
                        int y = baseY + ly;
                        int z = minZ + lz;
                        pos.set(x, y, z);
                        this.light = LightTexture.getLightCoords(this.world, pos);
                        int rgb = PackTint.apply(cover ? GrassBlocks.plantColor(this.world, pos) : GrassBlocks.color(this.world, pos), true);
                        int hs = blockSeedOf(x, y, z) * 739982445 + 1867152405;
                        float u = hash(hs, 5, 9201);
                        float sc = large ? 1.0F + 0.45F * u : 0.62F + 0.34F * u;
                        float cx = x + 0.5F + (hash(hs, 6, 9202) - 0.5F) * 0.5F;
                        float cz = z + 0.5F + (hash(hs, 7, 9203) - 0.5F) * 0.5F;
                        if (cover) {
                           float lf = layerFrac(st);
                           this.emitFern(cx, cz, y + (lf > 0.0F ? lf : 0.125F) - 0.02F, rgb, sc, 1.25F, hs);
                        } else {
                           this.gMp.set(x, y - 1, z);
                           float bf = partialFrac(this.world.getBlockState(this.gMp));
                           this.plantLevelAt(this.gMp);
                           this.emitFern(cx, cz, y - 0.02F - (bf > 0.0F ? 1.0F - bf : 0.0F), rgb, sc, large ? 1.4F : 1.25F, hs);
                           this.lvlNow = false;
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private int bioCell(int cx, int cy, int cz) {
      long key = cx & 67108863L | (cz & 67108863L) << 26 | (cy & 4095L) << 52;
      Integer k = this.bioCellKind.get(key);
      if (k == null) {
         if (this.bioCellKind.size() > 2048) {
            this.bioCellKind.clear();
         }

         k = this.bioOf(new BlockPos(cx * 4 + 2, cy * 4 + 2, cz * 4 + 2));
         this.bioCellKind.put(key, k);
      }

      return k;
   }

   private float bioBlend(int x, int y, int z, float[] table) {
      float fx = (x + 0.5F) * 0.25F - 0.5F;
      float fz = (z + 0.5F) * 0.25F - 0.5F;
      int cx = (int)Math.floor(fx);
      int cz = (int)Math.floor(fz);
      float tx = fx - cx;
      float tz = fz - cz;
      int cy = y >> 2;
      float a = lerp(table[this.bioCell(cx, cy, cz)], table[this.bioCell(cx + 1, cy, cz)], tx);
      float b = lerp(table[this.bioCell(cx, cy, cz + 1)], table[this.bioCell(cx + 1, cy, cz + 1)], tx);
      return lerp(a, b, tz);
   }

   private float biomeK(int x, int y, int z) {
      return this.bioBlend(x, y, z, BIO_CLASS_K);
   }

   private int bioOf(BlockPos p) {
      Holder<Biome> h = this.world.getBiome(p);
      String path = h.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
      Biome b = (Biome)h.value();
      if (h.is(BiomeTags.IS_OCEAN) || h.is(BiomeTags.IS_DEEP_OCEAN) || h.is(BiomeTags.IS_BEACH) || h.is(BiomeTags.IS_NETHER) || h.is(BiomeTags.IS_END)) {
         return 11;
      } else if (!path.contains("mushroom")
         && !path.contains("peaks")
         && !path.contains("frozen")
         && !path.contains("snowy")
         && !path.contains("ice_")
         && !path.contains("stony")
         && !path.contains("deep_dark")
         && !path.contains("lush_caves")
         && !path.contains("dripstone")
         && !path.contains("void")) {
         if (b.getBaseTemperature() < 0.15F) {
            return 11;
         } else if (h.is(TAG_SWAMP) || path.contains("swamp") || path.contains("mangrove")) {
            return 9;
         } else if (h.is(BiomeTags.IS_RIVER) || path.contains("river")) {
            return 10;
         } else if (h.is(TAG_DESERT) || path.contains("desert")) {
            return 1;
         } else if (h.is(BiomeTags.IS_BADLANDS) || path.contains("badlands") || path.contains("mesa")) {
            return 2;
         } else if (h.is(BiomeTags.IS_SAVANNA) || path.contains("savanna")) {
            return 3;
         } else if (path.contains("bamboo") || path.contains("sparse_jungle")) {
            return 8;
         } else if (h.is(BiomeTags.IS_JUNGLE) || h.is(TAG_JUNGLE) || path.contains("jungle")) {
            return 7;
         } else if (path.contains("dark_forest") || path.contains("old_growth")) {
            return 5;
         } else if (h.is(BiomeTags.IS_TAIGA) || path.contains("taiga")) {
            return 6;
         } else if (!h.is(BiomeTags.IS_FOREST) && !path.contains("forest")) {
            return !b.hasPrecipitation() && b.getBaseTemperature() >= 1.5F ? 1 : 0;
         } else {
            return 4;
         }
      } else {
         return 11;
      }
   }

   private static boolean isPlantGround(BlockState s) {
      return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || isTerracotta(s) || GrassBlocks.is(s);
   }

   private static boolean isTerracotta(BlockState s) {
      Block b = s.getBlock();
      return b == Blocks.TERRACOTTA
         || b == Blocks.DYED_TERRACOTTA.pick(DyeColor.RED)
         || b == Blocks.DYED_TERRACOTTA.pick(DyeColor.ORANGE)
         || b == Blocks.DYED_TERRACOTTA.pick(DyeColor.YELLOW)
         || b == Blocks.DYED_TERRACOTTA.pick(DyeColor.BROWN)
         || b == Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE)
         || b == Blocks.DYED_TERRACOTTA.pick(DyeColor.LIGHT_GRAY);
   }

   static boolean isShoreGround(BlockState s) {
      return isPlantGround(s) || s.is(Blocks.CLAY) || s.is(Blocks.GRAVEL);
   }

   static String plantStat() {
      StringBuilder sb = new StringBuilder("plants patches/points/noGround/notLevel/planned/drawn:");
      String[] nm = new String[]{"purslane", "ginger", "yucca", "jungle", "alocasia", "reed", "mushroom"};

      for (int k = 0; k < 7; k++) {
         sb.append(' ').append(nm[k]).append('=');

         for (int j = 0; j < 6; j++) {
            sb.append(j == 0 ? "" : "/").append(PLANT_STAT.get(k * 6 + j));
         }
      }

      return sb.toString();
   }

   private boolean carpetClaimed(int x, int z) {
      if (!this.claimOn) {
         return false;
      } else {
         int lx = x - this.claimX0;
         int lz = z - this.claimZ0;
         return lx >= 0 && lx < 16 && lz >= 0 && lz < 16 && this.plantClaim[lz * 16 + lx] == 2;
      }
   }

   private boolean plantClaimed(int x, int z) {
      if (!this.claimOn) {
         return false;
      } else {
         int lx = x - this.claimX0;
         int lz = z - this.claimZ0;
         return lx >= 0 && lx < 16 && lz >= 0 && lz < 16 && this.plantClaim[lz * 16 + lx] != 0;
      }
   }

   private void claimDisc(float x, float z, float rc, byte v) {
      int x0 = Math.max(this.claimX0, (int)Math.floor(x - rc));
      int x1 = Math.min(this.claimX0 + 15, (int)Math.floor(x + rc));
      int z0 = Math.max(this.claimZ0, (int)Math.floor(z - rc));
      int z1 = Math.min(this.claimZ0 + 15, (int)Math.floor(z + rc));

      for (int bz = z0; bz <= z1; bz++) {
         for (int bx = x0; bx <= x1; bx++) {
            float ddx = Math.max(Math.max(bx - x, x - (bx + 1)), 0.0F);
            float ddz = Math.max(Math.max(bz - z, z - (bz + 1)), 0.0F);
            if (ddx * ddx + ddz * ddz < rc * rc) {
               if (this.plantClaim[(bz - this.claimZ0) * 16 + (bx - this.claimX0)] < v) {
                  this.plantClaim[(bz - this.claimZ0) * 16 + (bx - this.claimX0)] = v;
               }

               this.claimOn = true;
            }
         }
      }
   }

   private void addPlanned(float x, float z, int gy, int ly, int kind, int mi, float root, float sy) {
      this.addPlannedYaw(x, z, gy, ly, kind, mi, root, sy, Float.NaN);
   }

   private void addPlannedYaw(float x, float z, int gy, int ly, int kind, int mi, float root, float sy, float yaw) {
      if (this.plN == this.plX.length) {
         int n = this.plN * 2;
         this.plX = Arrays.copyOf(this.plX, n);
         this.plZ = Arrays.copyOf(this.plZ, n);
         this.plRoot = Arrays.copyOf(this.plRoot, n);
         this.plSy = Arrays.copyOf(this.plSy, n);
         this.plGy = Arrays.copyOf(this.plGy, n);
         this.plLy = Arrays.copyOf(this.plLy, n);
         this.plKind = Arrays.copyOf(this.plKind, n);
         this.plMi = Arrays.copyOf(this.plMi, n);
         this.plHs = Arrays.copyOf(this.plHs, n);
         this.plYaw = Arrays.copyOf(this.plYaw, n);
      }

      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      this.plX[this.plN] = x;
      this.plZ[this.plN] = z;
      this.plRoot[this.plN] = root;
      this.plSy[this.plN] = sy;
      this.plGy[this.plN] = gy;
      this.plLy[this.plN] = ly;
      this.plKind[this.plN] = kind;
      this.plMi[this.plN] = mi;
      this.plYaw[this.plN] = yaw;
      this.plHs[this.plN] = blockSeedOf(bx, gy, bz) * 739982445 + 495865639 + Float.floatToIntBits(x) * 1028477387 + Float.floatToIntBits(z) * 461845907;
      this.plN++;
   }

   private int bioAtSurface(float x, float z, MutableBlockPos mp) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int py = this.world.getHeight(Types.MOTION_BLOCKING, bx, bz);
      if (py <= this.world.getMinY() + 1) {
         py = this.world.getSeaLevel();
      }

      return this.bioOf(mp.set(bx, py - 1, bz));
   }

   private boolean taigaAtSurface(float x, float z, MutableBlockPos mp) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int py = this.world.getHeight(Types.MOTION_BLOCKING, bx, bz);
      if (py <= this.world.getMinY() + 1) {
         py = this.world.getSeaLevel();
      }

      Holder<Biome> h = this.world.getBiome(mp.set(bx, py - 1, bz));
      String path = h.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
      return h.is(BiomeTags.IS_TAIGA) || path.contains("taiga");
   }

   private int treeZoneAt(float x, float z, MutableBlockPos mp) {
      int cx = (int)Math.floor(x);
      int cz = (int)Math.floor(z);
      int conifer = 0;
      int lush = 0;
      int jungle = 0;
      int other = 0;

      for (int i = 0; i < TREE_DX.length; i++) {
         int bx = cx + TREE_DX[i];
         int bz = cz + TREE_DZ[i];
         int py = this.world.getHeight(Types.MOTION_BLOCKING, bx, bz) - 1;
         if (py > this.world.getMinY() + 1) {
            BlockState st = this.world.getBlockState(mp.set(bx, py, bz));
            if (st.is(BlockTags.LEAVES)) {
               String n = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
               if (n.contains("spruce") || n.contains("fir") || n.contains("pine") || n.contains("larch") || n.contains("cedar")) {
                  conifer++;
               } else if (n.contains("dark_oak")) {
                  lush++;
               } else if (n.contains("jungle") || n.contains("mangrove")) {
                  jungle++;
               } else if (!n.contains("acacia")) {
                  other++;
               }
            }
         }
      }

      int total = conifer + lush + jungle + other;
      if (total < 3) {
         return 0;
      } else if (conifer * 2 >= total) {
         return 1;
      } else if (jungle * 4 >= total) {
         return 4;
      } else {
         return lush * 3 >= total ? 3 : 2;
      }
   }

   private boolean birchAtSurface(float x, float z, MutableBlockPos mp) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int py = this.world.getHeight(Types.MOTION_BLOCKING, bx, bz);
      if (py <= this.world.getMinY() + 1) {
         py = this.world.getSeaLevel();
      }

      Holder<Biome> h = this.world.getBiome(mp.set(bx, py - 1, bz));
      return h.unwrapKey().map(k -> k.identifier().getPath()).orElse("").contains("birch");
   }

   private void planPlants(int minX, int minZ, int[] top, boolean[] wet, boolean anyWet, int ts, int tb) {
      this.plN = 0;
      this.claimOn = false;
      if (this.decorOn && this.tier <= 2 && this.cfg.biomePlants) {
         if (this.world.dimensionType().hasSkyLight() && !this.world.dimensionType().hasCeiling()) {
            this.claimX0 = minX;
            this.claimZ0 = minZ;
            Arrays.fill(this.plantClaim, (byte)0);
            MutableBlockPos mp = new MutableBlockPos();
            if (this.tier <= 1) {
               for (int cz = Math.floorDiv(minZ - 3, 12); cz <= Math.floorDiv(minZ + 18, 12); cz++) {
                  for (int cx = Math.floorDiv(minX - 3, 12); cx <= Math.floorDiv(minX + 18, 12); cx++) {
                     this.planLandCell(cx, cz, minX, minZ, top, wet, ts, tb, mp);
                  }
               }
            }

            if (anyWet) {
               for (int cz = Math.floorDiv(minZ - 3, 10); cz <= Math.floorDiv(minZ + 18, 10); cz++) {
                  for (int cx = Math.floorDiv(minX - 3, 10); cx <= Math.floorDiv(minX + 18, 10); cx++) {
                     this.planReedCell(cx, cz, minX, minZ, top, wet, ts, tb, mp);
                  }
               }
            }

            if (this.tier == 0) {
               this.planMushrooms(minX, minZ, top, ts, tb);
               this.planForestFloor(minX, minZ, top, ts, tb);
            }
         }
      }
   }

   private float mushBiome(BlockPos p) {
      Holder<Biome> h = this.world.getBiome(p);
      String path = h.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
      if (h.is(BiomeTags.IS_OCEAN)
         || h.is(BiomeTags.IS_DEEP_OCEAN)
         || h.is(BiomeTags.IS_NETHER)
         || h.is(BiomeTags.IS_END)
         || path.contains("desert")
         || path.contains("badlands")
         || path.contains("mesa")
         || path.contains("void")
         || path.contains("deep_dark")) {
         return 0.0F;
      } else if (path.contains("dark_forest")) {
         return 1.0F;
      } else if (path.contains("swamp") || path.contains("mangrove")) {
         return 0.9F;
      } else if (path.contains("old_growth")) {
         return 0.95F;
      } else if (path.contains("jungle")) {
         return 0.8F;
      } else if (path.contains("taiga") || path.contains("pale_garden")) {
         return 0.85F;
      } else if (path.contains("forest") || path.contains("birch") || path.contains("grove") || path.contains("cherry")) {
         return 0.75F;
      } else {
         return !path.contains("snowy") && !path.contains("frozen") ? 0.12F : 0.2F;
      }
   }

   private boolean mushFree(MutableBlockPos q) {
      BlockState st = this.world.getBlockState(q);
      return st.getFluidState().isEmpty() && st.getCollisionShape(this.world, q).isEmpty();
   }

   private void planMushrooms(int minX, int minZ, int[] top, int ts, int tb) {
      MutableBlockPos mp = new MutableBlockPos();
      MutableBlockPos np = new MutableBlockPos();
      int minBY = this.world.getMinY();

      for (int lz = 0; lz < 16; lz++) {
         for (int lx = 0; lx < 16; lx++) {
            int bx = minX + lx;
            int bz = minZ + lz;
            if (!(hash(bx, bz, 9601) > 0.9F)) {
               int ty = top[(lz + tb) * ts + lx + tb];
               if (ty > minBY + 3) {
                  int gy = Integer.MIN_VALUE;
                  boolean sawLog = false;

                  for (int y = ty - 1; y >= ty - 26 && y > minBY; y--) {
                     BlockState st = this.world.getBlockState(mp.set(bx, y, bz));
                     if (isPlantGround(st)) {
                        gy = y;
                        break;
                     }

                     if (st.is(BlockTags.LOGS)) {
                        sawLog = true;
                     } else if (!st.isAir() && !st.is(BlockTags.LEAVES) && !st.getCollisionShape(this.world, mp).isEmpty()) {
                        break;
                     }
                  }

                  if (gy != Integer.MIN_VALUE && sawLog) {
                     float bw = this.mushBiome(mp.set(bx, gy + 1, bz));
                     if (!(bw <= 0.0F)) {
                        BlockState base = this.world.getBlockState(mp.set(bx, gy + 1, bz));
                        if (base.is(BlockTags.LOGS) && (!base.hasProperty(BlockStateProperties.AXIS) || base.getValue(BlockStateProperties.AXIS) == Axis.Y)) {
                           float big = 1.0F;

                           for (int d = 0; d < 4; d++) {
                              if (this.world.getBlockState(np.set(bx + MDX[d], gy + 1, bz + MDZ[d])).is(BlockTags.LOGS)) {
                                 big = 0.7F;
                                 break;
                              }
                           }

                           if (hash(bx, bz, 9640) < Math.min(0.95F, 0.85F * bw * big * 1.8F)) {
                              float tk = hash(bx, bz, 9650);
                              int type = tk < 0.4F ? 0 : (tk < 0.7F ? 1 : 2);
                              float wk = hash(bx, bz, 9641);
                              int want = wk < 0.4F ? 5 : (wk < 0.8F ? 6 : 8);

                              for (int i = 0; i < want; i++) {
                                 float ang = (hash(bx + i * 5, bz, 9660) + i * 0.31F) * (float) (Math.PI * 2);
                                 float dd = 0.58F + 0.58F * hash(bx, bz + i * 7, 9661);
                                 float rx = bx + 0.5F + (float)Math.cos(ang) * dd;
                                 float rz = bz + 0.5F + (float)Math.sin(ang) * dd;
                                 if (rx >= minX && rx < minX + 16 && rz >= minZ && rz < minZ + 16) {
                                    np.set((int)Math.floor(rx), gy, (int)Math.floor(rz));
                                    BlockState gs = this.world.getBlockState(np);
                                    np.set((int)Math.floor(rx), gy + 1, (int)Math.floor(rz));
                                    if (isPlantGround(gs) && !gs.is(BlockTags.SAND) && this.mushFree(np)) {
                                       int rsi = hash(bx + i * 3, bz, 9662) < 0.78F ? 0 : 1;
                                       int var = type == 0 ? 0 : (type == 1 ? 1 : (hash(bx + i * 13, bz, 9663) < 0.5F ? 0 : 1));
                                       this.addPlannedYaw(
                                          rx, rz, gy, gy + 1, 6, rsi * 2 + var, gy + 1 - 0.02F, 0.72F + 0.26F * hash(bx + i * 9, bz, 9665), Float.NaN
                                       );
                                    }
                                 }
                              }
                           }
                        }

                        for (int k = 0; k < 10; k++) {
                           int y = gy + 1 + k;
                           BlockState log = this.world.getBlockState(mp.set(bx, y, bz));
                           if (!log.is(BlockTags.LOGS)) {
                              break;
                           }

                           Axis axis = log.hasProperty(BlockStateProperties.AXIS) ? (Axis)log.getValue(BlockStateProperties.AXIS) : Axis.Y;

                           for (int dx = 0; dx < 4; dx++) {
                              int dxx = MDX[dx];
                              int dz = MDZ[dx];
                              if ((axis != Axis.X || dxx == 0) && (axis != Axis.Z || dz == 0)) {
                                 int seed = bx * 4 + dx + (y - gy) * 977;
                                 if (k == 0 && hash(seed, bz, 9620) < Math.min(0.8F, 0.3F * bw * 1.8F)) {
                                    float dd = 0.62F + 0.4F * hash(seed, bz, 9621);
                                    float tang = (hash(seed, bz, 9622) - 0.5F) * 0.8F;
                                    float x = bx + 0.5F + dxx * dd - dz * tang;
                                    float z = bz + 0.5F + dz * dd + dxx * tang;
                                    if (x >= minX && x < minX + 16 && z >= minZ && z < minZ + 16) {
                                       np.set((int)Math.floor(x), gy, (int)Math.floor(z));
                                       BlockState gs = this.world.getBlockState(np);
                                       np.set((int)Math.floor(x), gy + 1, (int)Math.floor(z));
                                       if (isPlantGround(gs) && !gs.is(BlockTags.SAND) && this.mushFree(np)) {
                                          int si = hash(seed, bz, 9623) < 0.78F ? 0 : 1;
                                          int var = hash(seed, bz, 9624) < 0.5F ? 0 : 1;
                                          this.addPlannedYaw(x, z, gy, gy + 1, 6, si * 2 + var, gy + 1 - 0.02F, 0.72F + 0.26F * hash(seed, bz, 9625), Float.NaN);
                                       }
                                    }
                                 }
                              }
                           }

                           if (axis != Axis.Y && hash(bx, bz + y * 31, 9630) < Math.min(0.85F, 0.34F * bw * 1.8F)) {
                              np.set(bx, y + 1, bz);
                              if (this.mushFree(np)) {
                                 int nTop = 2 + (hash(bx, bz + y * 31, 9635) < 0.45F ? 1 : 0);
                                 int varTop = hash(bx, bz + y * 31, 9634) < 0.5F ? 0 : 1;

                                 for (int j = 0; j < nTop; j++) {
                                    int hj = y * 31 + j * 17;
                                    float x = bx + 0.5F + (hash(bx, bz + hj, 9631) - 0.5F) * (axis == Axis.X ? 0.8F : 0.4F);
                                    float z = bz + 0.5F + (hash(bx, bz + hj, 9632) - 0.5F) * (axis == Axis.Z ? 0.8F : 0.4F);
                                    int si = hash(bx, bz + hj, 9633) < 0.78F ? 0 : 1;
                                    this.addPlannedYaw(x, z, y, y + 1, 6, si * 2 + varTop, y + 1 - 0.02F, 0.72F + 0.26F * hash(bx, bz + hj, 9636), Float.NaN);
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void planForestFloor(int minX, int minZ, int[] top, int ts, int tb) {
      MutableBlockPos mp = new MutableBlockPos();
      MutableBlockPos np = new MutableBlockPos();
      int minBY = this.world.getMinY();
      float[] bwq = new float[16];
      Arrays.fill(bwq, Float.NaN);

      for (int lz = 0; lz < 16; lz++) {
         for (int lx = 0; lx < 16; lx++) {
            int bx = minX + lx;
            int bz = minZ + lz;
            float roll = hash(bx, bz, 9701);
            if (!(roll >= 0.6F)) {
               int ty = top[(lz + tb) * ts + lx + tb];
               if (ty > minBY + 3) {
                  int gy = Integer.MIN_VALUE;
                  boolean leaf = false;
                  boolean log = false;

                  for (int y = ty - 1; y >= ty - 26 && y > minBY; y--) {
                     BlockState st = this.world.getBlockState(mp.set(bx, y, bz));
                     if (isPlantGround(st)) {
                        gy = y;
                        break;
                     }

                     if (st.is(BlockTags.LOGS)) {
                        log = true;
                     } else if (st.is(BlockTags.LEAVES)) {
                        leaf = true;
                     } else if (!st.isAir() && !st.getCollisionShape(this.world, mp).isEmpty()) {
                        break;
                     }
                  }

                  if (gy != Integer.MIN_VALUE && !log) {
                     int qi = (lz >> 2) * 4 + (lx >> 2);
                     if (Float.isNaN(bwq[qi])) {
                        bwq[qi] = this.mushBiome(mp.set(bx, gy + 1, bz));
                     }

                     float bw = bwq[qi];
                     if (!(bw <= 0.0F) && !(roll >= Math.min(0.6F, 0.12F * bw * 3.8F))) {
                        BlockState gs0 = this.world.getBlockState(mp.set(bx, gy, bz));
                        if (!gs0.is(BlockTags.SAND) && this.mushFree(mp.set(bx, gy + 1, bz))) {
                           float mult = leaf ? 1.0F : 0.0F;
                           boolean foot = false;

                           for (int dz = -1; dz <= 1 && !foot; dz++) {
                              for (int dx = -1; dx <= 1; dx++) {
                                 if ((dx != 0 || dz != 0) && this.world.getBlockState(np.set(bx + dx, gy + 1, bz + dz)).is(BlockTags.LOGS)) {
                                    foot = true;
                                    break;
                                 }
                              }
                           }

                           if (foot) {
                              mult += 2.2F;
                           }

                           int cix = Math.floorDiv(bx, 3);
                           int ciz = Math.floorDiv(bz, 3);
                           boolean clover = false;

                           for (int jz = -1; jz <= 1 && !clover; jz++) {
                              for (int jx = -1; jx <= 1; jx++) {
                                 if (this.cloverPatchOf(cix + jx, ciz + jz, bx, bz, leaf ? 1.0F : 0.0F) && !this.cpBuiltOnly) {
                                    float ex = (bx + 0.5F - this.cpX) / this.cpRX;
                                    float ez = (bz + 0.5F - this.cpZ) / this.cpRZ;
                                    if (ex * ex + ez * ez < 2.9F) {
                                       clover = true;
                                       break;
                                    }
                                 }
                              }
                           }

                           if (clover) {
                              mult++;
                           }

                           if (!(mult <= 0.0F) && !(roll >= Math.min(0.6F, 0.12F * bw * mult))) {
                              int n = 1 + (hash(bx, bz, 9702) < 0.4F ? 1 : 0);
                              boolean red = hash(bx, bz, 9704) < 0.38F;

                              for (int i = 0; i < n; i++) {
                                 float ang = hash(bx, bz, 9710 + i) * (float) (Math.PI * 2);
                                 float dd = i == 0 ? 0.0F : 0.22F + 0.3F * hash(bx, bz, 9720 + i);
                                 float rx = bx + 0.5F + (hash(bx, bz, 9730) - 0.5F) * 0.5F + (float)Math.cos(ang) * dd;
                                 float rz = bz + 0.5F + (hash(bx, bz, 9731) - 0.5F) * 0.5F + (float)Math.sin(ang) * dd;
                                 if (!(rx < minX) && !(rx >= minX + 16) && !(rz < minZ) && !(rz >= minZ + 16)) {
                                    int fx = (int)Math.floor(rx);
                                    int fz = (int)Math.floor(rz);
                                    BlockState gs = this.world.getBlockState(np.set(fx, gy, fz));
                                    if (isPlantGround(gs) && !gs.is(BlockTags.SAND) && this.mushFree(np.set(fx, gy + 1, fz))) {
                                       float sz = hash(bx, bz, 9740 + i);
                                       int si = i == 0 ? (sz < 0.5F ? 0 : (sz < 0.9F ? 1 : 2)) : (sz < 0.65F ? 0 : 1);
                                       if (red && si == 2) {
                                          si = 1;
                                       }

                                       this.addPlannedYaw(
                                          rx, rz, gy, gy + 1, 6, si * 2 + (red ? 0 : 1), gy + 1 - 0.02F, 0.82F + 0.18F * hash(bx, bz, 9750 + i), Float.NaN
                                       );
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private boolean nearMoisture(float px, float pz, MutableBlockPos mp) {
      int minBY = this.world.getMinY();
      int cx = (int)Math.floor(px);
      int cz = (int)Math.floor(pz);

      for (int dz = -7; dz <= 7; dz++) {
         for (int dx = -7; dx <= 7; dx++) {
            if (dx * dx + dz * dz <= 49) {
               int y = this.world.getHeight(Types.MOTION_BLOCKING, cx + dx, cz + dz) - 1;
               if (y > minBY) {
                  BlockState st = this.world.getBlockState(mp.set(cx + dx, y, cz + dz));
                  if (st.is(Blocks.CACTUS) || st.getFluidState().is(FluidTags.WATER)) {
                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   private void planLandCell(int cellX, int cellZ, int minX, int minZ, int[] top, boolean[] wet, int ts, int tb, MutableBlockPos mp) {
      float aX = 0.0F;
      float aZ = 0.0F;
      float aR = 0.0F;

      for (int t = 0; t < 2; t++) {
         int sd = t * 37;
         float r = t == 0 ? 2.6F + 1.8F * hash(cellX, cellZ, 9101) : 1.5F + 1.1F * hash(cellX, cellZ, 9138);
         float span = 12.0F - 2.0F * r - 0.6F;
         float px = cellX * 12 + r + 0.3F + span * hash(cellX, cellZ, 9102 + sd);
         float pz = cellZ * 12 + r + 0.3F + span * hash(cellX, cellZ, 9103 + sd);
         if (t == 0) {
            aX = px;
            aZ = pz;
            aR = r;
         } else if (Math.hypot(px - aX, pz - aZ) < r + aR + 0.6F) {
            continue;
         }

         if (!(px + r + 1.5F < minX) && !(px - r - 1.5F > minX + 16) && !(pz + r + 1.5F < minZ) && !(pz - r - 1.5F > minZ + 16)) {
            int bk = this.bioAtSurface(px, pz, mp);
            float[] w = (float[])BIO_PATCH[bk].clone();
            boolean waterNear = this.nearMoisture(px, pz, mp);
            boolean forestLike = bk == 4 || bk == 5 || bk == 6 || bk == 7 || bk == 8;
            int zone = forestLike ? this.treeZoneAt(px, pz, mp) : 0;
            if (zone == 0 && forestLike && this.taigaAtSurface(px, pz, mp)) {
               zone = 1;
            }

            if (zone == 1) {
               w[1] = 0.0F;
               w[3] = 0.0F;
               w[4] = 0.0F;
            } else if (zone == 2) {
               w[1] = waterNear ? 0.6F : 0.22F;
               w[3] = 0.0F;
               w[4] = waterNear ? 0.3F : 0.0F;
            } else if (zone == 3) {
               w[1] = waterNear ? 0.8F : 0.6F;
               w[3] = 0.3F;
               w[4] = waterNear ? 0.52F : 0.18F;
            } else if (zone == 4) {
               w[1] = waterNear ? 0.6F : 0.4F;
               w[3] = 0.85F;
               w[4] = waterNear ? 0.45F : 0.0F;
            } else {
               w[1] *= !waterNear && bk != 9 && bk != 10 ? 0.4F : 1.0F;
               w[4] *= waterNear ? 1.0F : (bk != 9 && bk != 10 ? 0.0F : 0.35F);
            }

            if (w[4] > 0.0F && this.birchAtSurface(px, pz, mp)) {
               w[4] = 0.0F;
            }

            float tot = w[0] + w[1] + w[2] + w[3] + w[4];
            if (!(tot <= 0.0F)) {
               float pm = 0.4F + 1.2F * smooth((vnoise(px * 0.035F, pz * 0.035F, 5200) - 0.3F) / 0.4F);
               float roll = hash(cellX, cellZ, 9104 + sd);
               float gate = 1.0F;
               if (bk == 1 || bk == 2 || bk == 3) {
                  if (roll >= Math.min(0.95F, tot * pm * 2.4F)) {
                     continue;
                  }

                  gate = this.nearMoisture(px, pz, mp) ? 2.4F : (bk == 3 ? 0.45F : 0.06F);
               }

               if (!(roll >= Math.min(0.95F, tot * pm * gate))) {
                  float pick = hash(cellX, cellZ, 9105 + sd) * tot;
                  int ka = 0;

                  for (int k = 0; k < 5; k++) {
                     if (!(w[k] <= 0.0F)) {
                        ka = k;
                        if (pick < w[k]) {
                           break;
                        }

                        pick -= w[k];
                     }
                  }

                  int kb = -1;
                  float fb = 0.0F;
                  float rest = tot - w[ka];
                  boolean pair = ka == 4 && w[1] > 0.0F || ka == 1 && w[4] > 0.0F;
                  if (rest > 0.0F && hash(cellX, cellZ, 9106 + sd) < (pair ? 0.92F : 0.7F)) {
                     float pk = hash(cellX, cellZ, 9107 + sd) * rest;

                     for (int kx = 0; kx < 5; kx++) {
                        if (kx != ka && !(w[kx] <= 0.0F)) {
                           kb = kx;
                           if (pk < w[kx]) {
                              break;
                           }

                           pk -= w[kx];
                        }
                     }

                     fb = 0.16F + 0.18F * hash(cellX, cellZ, 9108 + sd);
                     if (pair && (kb == 4 || kb == 1) && (ka == 4 || ka == 1)) {
                        fb = 0.34F + 0.22F * hash(cellX, cellZ, 9108 + sd);
                     }
                  }

                  if (ka == 1 && kb < 0 && hash(cellX, cellZ, 9110 + sd) < 0.8F && w[4] > 0.0F) {
                     kb = 4;
                     fb = 0.3F + 0.22F * hash(cellX, cellZ, 9112 + sd);
                  }

                  this.genPatchPoints(cellX * 7919 + cellZ * 104729 + t * 1299709 + 4242, px, pz, r, r, 0.0F, ka, kb, fb);
                  PLANT_STAT.incrementAndGet(ka * 6);

                  for (int i = 0; i < this.ptN; i++) {
                     float x = this.ptX[i];
                     float z = this.ptZ[i];
                     float rc = this.ptR[i] + 0.5F;
                     if (!(x + rc < minX) && !(x - rc > minX + 16) && !(z + rc < minZ) && !(z - rc > minZ + 16)) {
                        int bx = (int)Math.floor(x);
                        int bz = (int)Math.floor(z);
                        if ((this.tier == 0 || this.ptKind[i] != 0 && this.ptKind[i] != 1)
                           && (
                              this.tier == 0
                                 || this.ptKind[i] != 3 && this.ptKind[i] != 4
                                 || this.ptMi[i] >= 3 && (this.ptMi[i] >= 6 || !(hash((int)Math.floor(x * 4.0F), (int)Math.floor(z * 4.0F), 9731) < 0.5F))
                           )) {
                           if (bx >= minX && bx < minX + 16 && bz >= minZ && bz < minZ + 16) {
                              PLANT_STAT.incrementAndGet(this.ptKind[i] * 6 + 1);
                           }

                           int gy = this.landGround(bx, bz, this.ptKind[i], top, wet, ts, tb, minX, minZ, mp);
                           if (gy == Integer.MIN_VALUE) {
                              if (bx >= minX && bx < minX + 16 && bz >= minZ && bz < minZ + 16) {
                                 PLANT_STAT.incrementAndGet(this.ptKind[i] * 6 + 2);
                              }
                           } else if (!this.levelAround(x, z, Math.min(this.ptR[i], 0.95F), gy, mp)) {
                              if (bx >= minX && bx < minX + 16 && bz >= minZ && bz < minZ + 16) {
                                 PLANT_STAT.incrementAndGet(this.ptKind[i] * 6 + 3);
                              }
                           } else {
                              this.claimDisc(x, z, rc, (byte)1);
                              if (this.ptKind[i] == 0 || this.ptKind[i] == 1) {
                                 this.claimDisc(x, z, this.ptR[i] * 0.75F, (byte)2);
                              }

                              if (bx >= minX && bx < minX + 16 && bz >= minZ && bz < minZ + 16) {
                                 this.addPlanned(x, z, gy, gy + 1, this.ptKind[i], this.ptMi[i], gy + 1 - 0.02F, 1.0F);
                                 PLANT_STAT.incrementAndGet(this.ptKind[i] * 6 + 4);
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void genPatchPoints(int sd, float px, float pz, float ra, float rb, float ang, int ka, int kb, float fb) {
      this.ptN = 0;
      float area = 3.14159F * ra * rb;
      int want = Math.min(this.ptX.length - 1, Math.max(2, (int)(area * PATCH_DENS[ka])));
      int bigN = 0;
      int bigMax = 1 + (hash(sd, 1, 9208) < 0.5F ? 1 : 0);
      float ca = (float)Math.cos(ang);
      float sa = (float)Math.sin(ang);

      for (int i = 0; i < want * 5 && this.ptN < want; i++) {
         float th = hash(sd, i, 9201) * (float) (Math.PI * 2);
         float d = (float)Math.sqrt(hash(sd, i, 9202));
         if (!(hash(sd, i, 9203) > 1.0F - 0.6F * d * d)) {
            float lx = d * (float)Math.cos(th) * ra;
            float lz = d * (float)Math.sin(th) * rb;
            float x = px + lx * ca - lz * sa;
            float z = pz + lx * sa + lz * ca;
            int k = kb >= 0 && hash(sd, i, 9204) < fb ? kb : ka;
            float us = hash(sd, i, 9205);
            us += 0.2F * (1.0F - d) - 0.1F + (k == 3 ? 0.2F : 0.0F) - (k == 0 ? 0.22F : 0.0F);
            int size = us < 0.38F ? 0 : (us < 0.82F ? 1 : 2);
            boolean leafKind = k == 3 || k == 4;
            if (leafKind) {
               float r = hash(sd, i, 9207) - 0.1F * (1.0F - d);
               size = r < 0.56F ? 0 : (r < 0.9F ? 1 : 2);
               if (size != 2 || bigN < bigMax && !(d > 0.75F)) {
                  if (size < 2 && bigN == 0 && d < 0.5F && hash(sd, i, 9209) < 0.35F) {
                     size = 2;
                  }
               } else {
                  size = 1;
               }
            }

            int variant = Math.min(2, (int)(hash(sd, i, 9206) * 3.0F));
            int mi = size * 3 + variant;
            float pr = PlantModels.of(k)[mi].radius;
            boolean ok = true;

            for (int j = 0; j < this.ptN; j++) {
               float ddx = x - this.ptX[j];
               float ddz = z - this.ptZ[j];
               float m = (pr + this.ptR[j]) * 0.5F * (KIND_GAP[k] + KIND_GAP[this.ptKind[j]]);
               if (ddx * ddx + ddz * ddz < m * m) {
                  ok = false;
                  break;
               }
            }

            if (ok) {
               this.ptX[this.ptN] = x;
               this.ptZ[this.ptN] = z;
               this.ptR[this.ptN] = pr;
               this.ptKind[this.ptN] = k;
               this.ptMi[this.ptN] = mi;
               this.ptN++;
               if (leafKind && size == 2) {
                  bigN++;
               }
            }
         }
      }
   }

   private void genReedPoints(int sd, float px, float pz, float ra, float rb, float ang) {
      this.ptN = 0;
      float area = 3.14159F * ra * rb;
      int want = Math.min(this.ptX.length - 1, Math.max(4, (int)(area * 2.2F)));
      float ca = (float)Math.cos(ang);
      float sa = (float)Math.sin(ang);

      for (int i = 0; i < want * 8 && this.ptN < want; i++) {
         float th = hash(sd, i, 9201) * (float) (Math.PI * 2);
         float d = (float)Math.sqrt(hash(sd, i, 9202));
         if (!(hash(sd, i, 9203) > 1.0F - 0.4F * d * d)) {
            float lx = d * (float)Math.cos(th) * ra;
            float lz = d * (float)Math.sin(th) * rb;
            float x = px + lx * ca - lz * sa;
            float z = pz + lx * sa + lz * ca;
            int gx0 = (int)Math.floor(x / 2.8F);
            int gz0 = (int)Math.floor(z / 2.8F);
            float dn = 99.0F;
            int hc = 1;

            for (int gz = gz0 - 1; gz <= gz0 + 1; gz++) {
               for (int gx = gx0 - 1; gx <= gx0 + 1; gx++) {
                  if (!(hash(gx, gz, 9614) >= 0.8F)) {
                     float cx = (gx + 0.15F + 0.7F * hash(gx, gz, 9611)) * 2.8F;
                     float cz = (gz + 0.15F + 0.7F * hash(gx, gz, 9612)) * 2.8F;
                     float rc = 2.8F * (0.3F + 0.24F * hash(gx, gz, 9613));
                     float dd = (float)Math.hypot(x - cx, z - cz) / rc;
                     if (dd < dn) {
                        dn = dd;
                        float hh = hash(gx, gz, 9615);
                        hc = hh < 0.3F ? 0 : (hh < 0.65F ? 1 : 2);
                     }
                  }
               }
            }

            float keep = dn <= 0.8F ? 0.97F : (dn >= 1.2F ? 0.05F : 0.05F + 0.92F * (1.2F - dn) / 0.4F);
            if (!(hash(sd, i, 9207) >= keep)) {
               float us = hash(sd, i, 9205);
               int size;
               if (hc == 0) {
                  size = us < 0.7F ? 0 : 1;
               } else if (hc == 1) {
                  size = us < 0.2F ? 0 : (us < 0.85F ? 1 : 2);
               } else {
                  size = us < 0.35F ? 1 : 2;
               }

               int variant = Math.min(2, (int)(hash(sd, i, 9206) * 3.0F));
               int mi = size * 3 + variant;
               float pr = PlantModels.of(5)[mi].radius;
               boolean ok = true;

               for (int j = 0; j < this.ptN; j++) {
                  float ddx = x - this.ptX[j];
                  float ddz = z - this.ptZ[j];
                  float m = (pr + this.ptR[j]) * 0.4F;
                  if (ddx * ddx + ddz * ddz < m * m) {
                     ok = false;
                     break;
                  }
               }

               if (ok) {
                  this.ptX[this.ptN] = x;
                  this.ptZ[this.ptN] = z;
                  this.ptR[this.ptN] = pr;
                  this.ptKind[this.ptN] = 5;
                  this.ptMi[this.ptN] = mi;
                  this.ptHc[this.ptN] = hc;
                  this.ptN++;
               }
            }
         }
      }
   }

   private boolean levelAround(float x, float z, float radius, int gy, MutableBlockPos mp) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      float rr = radius * 0.8F;
      int lastX = bx;
      int lastZ = bz;

      for (int k = 0; k < 8; k++) {
         int nx = (int)Math.floor(x + LVL_DX[k] * rr);
         int nz = (int)Math.floor(z + LVL_DZ[k] * rr);
         if ((nx != bx || nz != bz) && (nx != lastX || nz != lastZ)) {
            lastX = nx;
            lastZ = nz;
            if (this.world.getBlockState(mp.set(nx, gy, nz)).getCollisionShape(this.world, mp).isEmpty()) {
               return false;
            }

            if (!this.world.getBlockState(mp.set(nx, gy + 1, nz)).getCollisionShape(this.world, mp).isEmpty()) {
               return false;
            }
         }
      }

      return true;
   }

   private int landGround(int bx, int bz, int kind, int[] top, boolean[] wet, int ts, int tb, int minX, int minZ, MutableBlockPos mp) {
      int idx = (bz - minZ + tb) * ts + bx - minX + tb;

      for (int dz = -1; dz <= 1; dz++) {
         for (int dx = -1; dx <= 1; dx++) {
            if (wet[idx + dz * ts + dx]) {
               return Integer.MIN_VALUE;
            }
         }
      }

      int minBY = this.world.getMinY();
      int ty = top[idx];
      if (ty <= minBY + 3) {
         return Integer.MIN_VALUE;
      } else {
         boolean shade = kind == 1 || kind == 3 || kind == 4;

         for (int y = ty - 1; y >= ty - 24 && y > minBY; y--) {
            mp.set(bx, y, bz);
            BlockState st = this.world.getBlockState(mp);
            if (isPlantGround(st)) {
               if (!st.is(Blocks.MUD) && (!shade || !st.is(BlockTags.SAND) && !isTerracotta(st))) {
                  mp.set(bx, y + 1, bz);
                  BlockState up = this.world.getBlockState(mp);
                  if (up.getFluidState().isEmpty() && up.getCollisionShape(this.world, mp).isEmpty() && !up.is(Blocks.SNOW) && !up.is(Blocks.POWDER_SNOW)) {
                     if (kind == 0 || kind == 2) {
                        for (int k = 0; k < 4; k++) {
                           mp.set(bx + (k == 0 ? 1 : (k == 1 ? -1 : 0)), y + 1, bz + (k == 2 ? 1 : (k == 3 ? -1 : 0)));
                           if (this.world.getBlockState(mp).is(Blocks.CACTUS)) {
                              return Integer.MIN_VALUE;
                           }
                        }

                        mp.set(bx, y + 1, bz);
                     }

                     if (this.world.getBrightness(LightLayer.SKY, mp) < (shade ? 3 : 8)) {
                        return Integer.MIN_VALUE;
                     }

                     return y;
                  }

                  return Integer.MIN_VALUE;
               }

               return Integer.MIN_VALUE;
            }

            if (!st.isAir() && !st.is(BlockTags.LEAVES) && !st.is(BlockTags.LOGS) && !st.getCollisionShape(this.world, mp).isEmpty()) {
               return Integer.MIN_VALUE;
            }
         }

         return Integer.MIN_VALUE;
      }
   }

   private void planReedCell(int cellX, int cellZ, int minX, int minZ, int[] top, boolean[] wet, int ts, int tb, MutableBlockPos mp) {
      float aX = 0.0F;
      float aZ = 0.0F;
      float aR = 0.0F;

      for (int t = 0; t < 2; t++) {
         int sd = t * 41;
         float ra = t == 0 ? 3.0F + 1.6F * hash(cellX, cellZ, 9301) : 1.8F + 1.0F * hash(cellX, cellZ, 9342);
         float rb = ra / (1.0F + 0.9F * hash(cellX, cellZ, 9302 + sd));
         float span = 10.0F - 2.0F * ra - 0.6F;
         float px = cellX * 10 + ra + 0.3F + span * hash(cellX, cellZ, 9303 + sd);
         float pz = cellZ * 10 + ra + 0.3F + span * hash(cellX, cellZ, 9304 + sd);
         if (t == 0) {
            aX = px;
            aZ = pz;
            aR = ra;
         } else if (Math.hypot(px - aX, pz - aZ) < ra + aR + 0.6F) {
            continue;
         }

         if (!(px + ra + 1.0F < minX) && !(px - ra - 1.0F > minX + 16) && !(pz + ra + 1.0F < minZ) && !(pz - ra - 1.0F > minZ + 16)) {
            float chance = BIO_REED[this.bioAtSurface(px, pz, mp)] * 1.9F;
            if (!(chance <= 0.0F)) {
               float pm = 0.55F + 0.9F * smooth((vnoise(px * 0.04F, pz * 0.04F, 5300) - 0.3F) / 0.4F);
               if (!(hash(cellX, cellZ, 9305 + sd) >= Math.min(0.95F, chance * pm))) {
                  float ang = hash(cellX, cellZ, 9306 + sd) * 3.14159F;
                  this.genReedPoints(cellX * 6151 + cellZ * 30011 + t * 99991 + 77, px, pz, ra, rb, ang);

                  for (int i = 0; i < this.ptN; i++) {
                     int bx = (int)Math.floor(this.ptX[i]);
                     int bz = (int)Math.floor(this.ptZ[i]);
                     if (bx >= minX && bx < minX + 16 && bz >= minZ && bz < minZ + 16) {
                        int gy = this.reedBed(bx, bz, top, wet, ts, tb, minX, minZ, mp);
                        if (gy != Integer.MIN_VALUE) {
                           float bd = this.bankDistance(bx, bz, wet, ts, tb, minX, minZ);
                           float keepBank = bd <= 1.45F ? 1.0F : (bd <= 2.25F ? 0.8F : (bd <= 3.05F ? 0.3F : 0.0F));
                           if (!(hash(bx, bz, 9509 + i) >= keepBank)) {
                              int ty = top[(bz - minZ + tb) * ts + bx - minX + tb];
                              float root = gy + 1 - 0.02F;
                              float waterLen = ty - 1 + 0.889F - root;
                              float hgt = PlantModels.of(5)[this.ptMi[i]].height;
                              int hc = this.ptHc[i];
                              float maxUp = Math.min(2.05F, 3.2F * hgt - waterLen);
                              if (!(maxUp < 0.12F)) {
                                 float uLo = hc == 0 ? 0.1F : (hc == 1 ? 0.45F : 1.05F);
                                 float uHi = hc == 0 ? 0.45F : (hc == 1 ? 1.05F : 2.05F);
                                 float up = Math.min(maxUp, uLo + (uHi - uLo) * hash(bx, bz, 9503 + i));
                                 float sy = Math.max(0.6F, (waterLen + up) / hgt);
                                 this.addPlanned(this.ptX[i], this.ptZ[i], gy, ty, 5, this.ptMi[i], root, sy);
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private float bankDistance(int bx, int bz, boolean[] wet, int ts, int tb, int minX, int minZ) {
      int idx = (bz - minZ + tb) * ts + bx - minX + tb;
      float best = 99.0F;

      for (int dz = -3; dz <= 3; dz++) {
         for (int dx = -3; dx <= 3; dx++) {
            int d2 = dx * dx + dz * dz;
            if (d2 != 0 && d2 <= 10 && !(d2 >= best * best) && !wet[idx + dz * ts + dx]) {
               best = (float)Math.sqrt(d2);
            }
         }
      }

      return best;
   }

   private int reedBed(int bx, int bz, int[] top, boolean[] wet, int ts, int tb, int minX, int minZ, MutableBlockPos mp) {
      int idx = (bz - minZ + tb) * ts + bx - minX + tb;
      if (!wet[idx]) {
         return Integer.MIN_VALUE;
      } else {
         int ty = top[idx];
         mp.set(bx, ty - 1, bz);
         FluidState f0 = this.world.getFluidState(mp);
         if (f0.isSource() && f0.is(FluidTags.WATER)) {
            mp.set(bx, ty, bz);
            BlockState over = this.world.getBlockState(mp);
            if (over.getFluidState().isEmpty() && over.getCollisionShape(this.world, mp).isEmpty()) {
               mp.set(bx, ty - 2, bz);
               BlockState bed = this.world.getBlockState(mp);
               FluidState f1 = bed.getFluidState();
               if (f1.isEmpty()) {
                  return isShoreGround(bed) ? ty - 2 : Integer.MIN_VALUE;
               } else if (f1.isSource() && f1.is(FluidTags.WATER)) {
                  mp.set(bx, ty - 3, bz);
                  bed = this.world.getBlockState(mp);
                  return bed.getFluidState().isEmpty() && isShoreGround(bed) ? ty - 3 : Integer.MIN_VALUE;
               } else {
                  return Integer.MIN_VALUE;
               }
            } else {
               return Integer.MIN_VALUE;
            }
         } else {
            return Integer.MIN_VALUE;
         }
      }
   }

   private void emitPlanned() {
      MutableBlockPos mp = new MutableBlockPos();
      this.lvlReset();

      for (int i = 0; i < this.plN; i++) {
         float x = this.plX[i];
         float z = this.plZ[i];
         int bx = (int)Math.floor(x);
         int bz = (int)Math.floor(z);
         mp.set(bx, this.plGy[i], bz);
         this.curFrost = this.frostOf(mp);
         int rgb;
         if (this.plKind[i] == 6) {
            rgb = this.plMi[i] >= 6 && this.plMi[i] < 18
               ? SHELF_TINT[Math.min(SHELF_TINT.length - 1, (int)(hash(this.plHs[i], 7, 9620) * SHELF_TINT.length))]
               : 16777215;
         } else if (this.plKind[i] == 5) {
            rgb = PackTint.apply(9551193, true);
         } else {
            rgb = PackTint.apply(GrassBlocks.plantColor(this.world, mp), true);
         }

         this.lvlNow = false;
         if (this.plKind[i] != 6) {
            this.plantLevelAt(mp);
         }

         mp.set(bx, this.plLy[i], bz);
         this.light = LightTexture.getLightCoords(this.world, mp);
         this.emitPlant(this.plKind[i], this.plMi[i], x, z, this.plRoot[i], rgb, this.plSy[i], this.plHs[i], this.plYaw[i]);
         this.lvlNow = false;
      }
   }

   private void emitPlant(int kind, int mi, float cx, float cz, float rootY, int rgb, float sy, int hs, float yaw) {
      PlantModels.Model m = PlantModels.of(kind)[mi];
      PLANT_STAT.incrementAndGet(kind * 6 + 5);
      boolean smoothTex = !this.cfg.plantsPixel();
      int br = rgb >> 16 & 0xFF;
      int bg = rgb >> 8 & 0xFF;
      int bbl = rgb & 0xFF;
      cx = Math.max(this.originX - 0.4F, Math.min(this.originX + 16.4F, cx));
      cz = Math.max(this.originZ - 0.4F, Math.min(this.originZ + 16.4F, cz));
      float yawF = Float.isNaN(yaw) ? hash(hs, 1, 9404) * (float) (Math.PI * 2) : yaw;
      float cs = (float)Math.cos(yawF);
      float sn = (float)Math.sin(yawF);
      this.decorColourState(hs, cx, cz, 0.6F);
      this.gradOn = false;
      this.gradSoft = false;
      float shade = this.packMode ? 1.45F : 1.0F;
      boolean isReed = kind == 5;
      boolean carpet = kind == 0 || kind == 1;
      float vJ = isReed ? 0.95F + 0.1F * hash(hs, 202, 9411) : 0.95F + 0.1F * hash(hs, 202, 9411);
      float vh = hash(hs, 203, 9412) - 0.5F;
      float tr = 1.0F + 0.05F * vh;
      float tbl = 1.0F - 0.06F * vh;
      this.curRank = 10 + Math.min(5, (int)(hash(hs, 4, 9408) * 6.0F));
      int n = m.pieces.length;
      int keep = this.tier == 0 ? n : (this.tier == 1 ? Math.max(1, (n * 7 + 5) / 10) : Math.max(1, (n * 4 + 5) / 10));
      float wk = PLANT_WIND[kind] * sy;
      float sxz = kind == 6 ? sy : 1.0F;

      for (int pi = 0; pi < keep; pi++) {
         PlantModels.Piece p = m.pieces[pi];
         int ns = 0;
         if (this.tier != 0 && p.rows > 3) {
            if (this.tier == 1) {
               this.plantRowSel[ns++] = 0;
               if (p.rows >= 5) {
                  this.plantRowSel[ns++] = p.rows / 2;
               }

               this.plantRowSel[ns++] = p.rows - 1;
            } else {
               this.plantRowSel[ns++] = 0;
               this.plantRowSel[ns++] = p.rows - 1;
            }
         } else {
            int r = 0;

            while (r < p.rows) {
               this.plantRowSel[ns++] = r++;
            }
         }

         float wx = p.nx * cs - p.nz * sn;
         float wz = p.nx * sn + p.nz * cs;
         float lam = Math.max(0.0F, Math.min(1.0F, wx * -0.5F + p.ny * 0.78F + wz * 0.38F));
         float warm = smooth((lam - 0.4F) / 0.45F);
         float ym = 0.0F;

         for (int r = 0; r < p.rows; r++) {
            ym += p.pos[r * 9 + 4];
         }

         ym /= p.rows;
         float ao = kind == 1
            ? 0.92F + 0.08F * Math.max(0.0F, Math.min(1.0F, ym / 0.1F))
            : (carpet ? 0.78F + 0.22F * Math.max(0.0F, Math.min(1.0F, ym / 0.16F)) : 1.0F);
         float pj = (
               isReed
                  ? 0.93F + 0.14F * hash(hs, 200 + pi, 9401)
                  : (carpet ? 0.82F + 0.32F * hash(hs, 200 + pi, 9401) : 0.95F + 0.1F * hash(hs, 200 + pi, 9401))
            )
            * ao;
         float hp = (isReed ? 0.35F : (carpet ? 0.6F : 0.0F)) * (hash(hs, 230 + pi, 9421) - 0.5F);
         float lite = (0.88F + 0.18F * lam) * pj * vJ * PLANT_TONE[kind];
         float fR = lite * (0.98F + 0.04F * warm) * tr * (1.0F + 0.12F * hp);
         float fG = lite * (0.99F + 0.02F * warm);
         float fB = lite * (1.03F - 0.08F * warm) * tbl * (1.0F - 0.2F * hp);

         for (int i = 0; i < ns; i++) {
            float rf = Math.max(0.0F, Math.min(1.0F, p.f[this.plantRowSel[i]]));
            this.packCol(br, bg, bbl, 0.5F, rf, shade);
            float rowK = kind == 1 ? 0.94F + 0.06F * rf : (carpet ? 0.8F + 0.2F * rf : 1.0F);
            this.plantRowCol[i] = clamp255(this.packR * fR * rowK) << 16 | clamp255(this.packG * fG * rowK) << 8 | clamp255(this.packB * fB * rowK);
         }

         int rl = PlantAtlas.region(p.sprite, smoothTex, false);
         int rr = PlantAtlas.region(p.sprite, smoothTex, true);
         float seed = yawSeed((float)Math.atan2(p.acrossX * sn + p.acrossZ * cs, p.acrossX * cs - p.acrossZ * sn));
         float hW = Math.max(0.06F, Math.min(3.9F, p.h * wk));

         for (int bnd = 0; bnd + 1 < ns; bnd++) {
            for (int half = 0; half < 2; half++) {
               int region = half == 0 ? rl : rr;
               int c0 = half == 0 ? 0 : 1;
               int c1 = half == 0 ? 1 : 2;

               for (int q = 0; q < 4; q++) {
                  int sel = q < 2 ? bnd : bnd + 1;
                  int row = this.plantRowSel[sel];
                  int col = q != 0 && q != 3 ? c1 : c0;
                  int o = row * 9 + col * 3;
                  float mx = p.pos[o];
                  float my = p.pos[o + 1];
                  float mz = p.pos[o + 2];
                  int c = this.plantRowCol[sel];
                  this.vert(
                     cx + (mx * cs - mz * sn) * sxz,
                     rootY + my * sy,
                     cz + (mx * sn + mz * cs) * sxz,
                     c >> 16 & 0xFF,
                     c >> 8 & 0xFF,
                     c & 0xFF,
                     TuftData.code(region, q != 0 && q != 3 ? 1 : 0, p.f[row]),
                     hW,
                     seed,
                     cx,
                     cz
                  );
               }
            }
         }
      }

      this.minYSeen = Math.min(this.minYSeen, (int)Math.floor(rootY));
      this.maxYSeen = Math.max(this.maxYSeen, (int)Math.ceil(rootY + m.height * sy) + 1);
   }

   private void addTinyFlower(float cx, float cz, float rootY, int br, int bg, int bbl, int hs, int[] fc) {
      this.emitFlower(cx, cz, rootY, br, bg, bbl, hs, 0.4F + 0.18F * hash(hs, 2, 9602), fc, 0.0F);
   }

   private void emitFlower(float cx, float cz, float rootY0, int br, int bg, int bbl, int hs, float sz, int[] fc, float sink) {
      boolean smoothTex = !this.cfg.plantsPixel();
      float[] fw = smoothTex ? DecorData.FLOWER_S_W : DecorData.FLOWER_P_W;
      float[] fh = smoothTex ? DecorData.FLOWER_S_H : DecorData.FLOWER_P_H;
      float[] fst = smoothTex ? DecorData.FLOWER_S_STEM : DecorData.FLOWER_P_STEM;
      int v = Math.min(fw.length - 1, (int)(hash(hs, 1, 9601) * fw.length));
      float w = fw[v] * (sz <= 1.0F ? sz : 1.0F + (sz - 1.0F) * 0.45F);
      float hgt = fh[v] * sz;
      float stem = fst[v];
      float rootY = rootY0 - sink * stem * hgt;
      if (debugDecor) {
         fc = DEBUG_FLOWER;
      }

      cx = Math.max(this.originX - 0.4F, Math.min(this.originX + 16.4F, cx));
      cz = Math.max(this.originZ - 0.4F, Math.min(this.originZ + 16.4F, cz));
      this.decorColourState(hs, cx, cz, 0.5F);
      float shade = this.packMode ? 1.45F : 1.0F;
      float lum = (this.packMode ? 0.684F : 0.684F) * this.cfg.brightness * shade * (0.94F + 0.12F * hash(hs, 4, 9604));
      int hr = clamp255(fc[0] * lum);
      int hg = clamp255(fc[1] * lum);
      int hb = clamp255(fc[2] * lum);
      int region = (smoothTex ? 262 : 259) + v;
      this.curRank = 10 + Math.min(5, (int)(hash(hs, 5, 9605) * 6.0F));
      float[] fb = this.tier == 0 ? new float[]{0.0F, stem * 0.5F, stem, 1.0F} : new float[]{0.0F, stem, 1.0F};
      int sheets = this.tier == 0 ? 2 : 1;
      float yaw0 = hash(hs, 6, 9606) * (float) Math.PI;
      this.planeSeedF = hash(hs, 7, 9607);

      for (int k = 0; k < sheets; k++) {
         float yaw = yaw0 + k * 1.5707963F;
         float ax = (float)Math.cos(yaw);
         float az = (float)Math.sin(yaw);
         float xl = -0.5F * w;
         float xr = 0.5F * w;
         float sd = yawSeed(yaw);

         for (int b = 0; b + 1 < fb.length; b++) {
            float fa = fb[b];
            float fbb = fb[b + 1];
            boolean head = b == fb.length - 2;
            float ya = rootY + fa * hgt;
            float yb = rootY + fbb * hgt;

            for (int q = 0; q < 4; q++) {
               boolean right = q == 1 || q == 2;
               boolean upper = q >= 2;
               float ff = upper ? fbb : fa;
               float xx = right ? xr : xl;
               int cr;
               int cg;
               int cb;
               if (head) {
                  cr = hr;
                  cg = hg;
                  cb = hb;
               } else {
                  this.packCol(br, bg, bbl, right ? 1.0F : 0.0F, ff, shade);
                  cr = this.packR;
                  cg = this.packG;
                  cb = this.packB;
               }

               this.vert(cx + ax * xx, upper ? yb : ya, cz + az * xx, cr, cg, cb, TuftData.code(region, right ? 1 : 0, ff), hgt, sd, cx, cz);
            }
         }
      }

      this.minYSeen = Math.min(this.minYSeen, (int)Math.floor(rootY));
      this.maxYSeen = Math.max(this.maxYSeen, (int)Math.ceil(rootY + hgt) + 1);
   }

   private boolean cloverPatchOf(int ix, int iz, int bx, int bz, float forest) {
      int ps = ix * 73856093 ^ iz * 19349663 ^ 1831565813;
      float cx = ix * 3 + 0.35F + 2.3F * hash(ps, 0, 8502);
      float cz = iz * 3 + 0.35F + 2.3F * hash(ps, 1, 8503);
      float r = 1.0F + 1.15F * hash(ps, 2, 8504) * hash(ps, 3, 8505) + 0.35F * hash(ps, 4, 8506);
      float oval = 0.8F + 0.4F * hash(ps, 5, 8507);
      float rx = r * oval;
      float rz = r / oval;
      float reach = Math.max(rx, rz) + 0.25F;
      if (!(cx < bx - reach) && !(cx > bx + 1 + reach) && !(cz < bz - reach) && !(cz > bz + 1 + reach)) {
         float cv0 = 0.7F * vnoise(cx * 0.11F, cz * 0.11F, 517) + 0.3F * vnoise(cx * 0.27F - 4.1F, cz * 0.27F + 8.7F, 523);
         float colony = smooth((cv0 - 0.28F) / 0.18F);
         colony *= 1.0F - 0.9F * flowerPatch((int)Math.floor(cx), (int)Math.floor(cz));
         float lawnC = lawnPatch((int)Math.floor(cx), (int)Math.floor(cz));
         this.cpBuiltOnly = false;
         this.cpForestOnly = false;
         float rc = hash(ps, 6, 8508);
         if (rc >= colony * (0.72F + 0.27999997F * lawnC) * 3.0F * (1.0F + 0.6F * this.curCool)) {
            if (rc < 0.85F * forest) {
               this.cpForestOnly = true;
            } else {
               if (hash(ps, 7, 8509) >= 0.75F) {
                  return false;
               }

               this.cpBuiltOnly = true;
            }
         }

         this.cpX = cx;
         this.cpZ = cz;
         this.cpRX = rx;
         this.cpRZ = rz;
         this.cpSeed = ps;
         return true;
      } else {
         return false;
      }
   }

   private float cloverCoverAt(int x, int z, float open) {
      float lw = lawnPatch(x, z) * this.curEdge;
      float forest = smooth((0.6F - open) / 0.4F);
      float suitL = !(lw < 0.04F) && !(this.curFrost > 0.35F) ? smooth((lw - 0.1F) / 0.45F) : 0.0F;
      float suitF = this.curFrost > 0.35F ? 0.0F : 0.9F * forest * this.curEdge;
      float suitB = this.curFrost > 0.35F ? 0.0F : this.curBuilt * this.curEdge;
      if (suitL < 0.03F && suitB < 0.03F && suitF < 0.03F) {
         return 0.0F;
      } else {
         int cix = Math.floorDiv(x, 3);
         int ciz = Math.floorDiv(z, 3);
         float cover = 0.0F;

         for (int jz = -1; jz <= 1; jz++) {
            for (int jx = -1; jx <= 1; jx++) {
               if (this.cloverPatchOf(cix + jx, ciz + jz, x, z, forest)) {
                  float ex = (x + 0.5F - this.cpX) / this.cpRX;
                  float ez = (z + 0.5F - this.cpZ) / this.cpRZ;
                  float dd = (float)Math.sqrt(ex * ex + ez * ez);
                  float suit = this.cpBuiltOnly ? suitB : (this.cpForestOnly ? Math.max(suitF, suitB) : Math.max(Math.max(suitL, suitF), suitB));
                  cover = Math.max(cover, smooth((1.25F - dd) / 0.9F) * suit);
               }
            }
         }

         float lodK = this.tier == 0 ? 1.0F : (this.tier == 1 ? 0.8F : 0.6F);
         return cover * lodK;
      }
   }

   private void addCloverPatches(int x, int y, int z, int br, int bg, int bbl, boolean dirt, float open, float shortAny, float dens, boolean smoothTex) {
      float forest = smooth((0.6F - open) / 0.4F);
      float habN = Math.max(Math.max(dirt ? 0.9F : smooth((shortAny - 0.02F) / 0.3F), 0.38F), 0.95F * forest);
      float suitN = habN * this.curEdge;
      float suitFo = 0.95F * forest * this.curEdge;
      float suitB = this.curFrost > 0.35F ? 0.0F : this.curBuilt * smooth(open / 0.15F) * this.curEdge;
      if (!(suitN < 0.03F) || !(suitB < 0.03F) || !(suitFo < 0.03F)) {
         float keepLod = this.tier == 0 ? 1.0F : (this.tier == 1 ? 0.5F : 0.28F);
         float aspect = smoothTex ? 0.85714287F : 0.9F;
         int cix = Math.floorDiv(x, 3);
         int ciz = Math.floorDiv(z, 3);

         for (int jz = -1; jz <= 1; jz++) {
            for (int jx = -1; jx <= 1; jx++) {
               if (this.cloverPatchOf(cix + jx, ciz + jz, x, z, forest)) {
                  float pcx = this.cpX;
                  float pcz = this.cpZ;
                  float rx = this.cpRX;
                  float rz = this.cpRZ;
                  int ps = this.cpSeed;
                  float suit = this.cpBuiltOnly ? suitB : (this.cpForestOnly ? Math.max(suitFo, suitB) : Math.max(suitN, suitB));
                  float fl = hash(ps, 9, 8540);
                  float fshare = (fl < 0.6F ? 0.0F : 0.03F + 0.07F * (fl - 0.6F) / 0.4F) * this.curBuilt;
                  int[] pcol = TINY_COL[Math.min(TINY_COL.length - 1, (int)(hash(ps, 16, 8541) * TINY_COL.length))];
                  int np = Math.max(6, Math.min(200, Math.round(40.0F * rx * rz * Math.max(0.5F, dens) * (1.0F + 0.45F * forest))));

                  for (int i = 0; i < np; i++) {
                     float rr = (float)Math.pow(hash(ps, i, 8510), 0.75);
                     float ang = hash(ps, i, 8511) * (float) (Math.PI * 2);
                     float px = pcx + (float)Math.cos(ang) * rr * rx;
                     float pz = pcz + (float)Math.sin(ang) * rr * rz;
                     if (!(px < x)
                        && !(px >= x + 1)
                        && !(pz < z)
                        && !(pz >= z + 1)
                        && !(hash(ps, i, 8512) >= suit * this.decorThick)
                        && !(hash(ps, i, 8513) >= keepLod)) {
                        float d = 1.0F - rr * rr;
                        float rootC = this.decorFlip ? y - 0.062F : y + this.curTop + 0.062F;
                        int nFull = hash(ps, i, 8514) < 0.8F ? 3 : 4;
                        int nDraw = this.tier == 0 ? nFull : 3;
                        float L0 = lerp(0.15F, 0.24F, hash(ps, i, 8515)) * (0.8F + 0.2F * d);
                        float yaw0 = hash(ps, i, 8516) * (float) (Math.PI * 2);
                        this.curRank = 10 + Math.min(5, (int)(hash(ps, i, 8517) * 6.0F));

                        for (int k = 0; k < nDraw; k++) {
                           int hk = i * 8 + k;
                           float yaw = yaw0 + k * ((float) (Math.PI * 2) / nFull) + (hash(ps, hk, 8518) - 0.5F) * 0.5F;
                           float pitch = Math.max(
                              0.17F, Math.min(0.78F, 0.24F + 0.58F * d * (0.4F + 0.6F * hash(ps, hk, 8519)) + 0.16F * (hash(ps, hk, 8520) - 0.5F))
                           );
                           float Lk = L0 * (0.85F + 0.3F * hash(ps, hk, 8521));
                           float nx = (float)Math.cos(yaw);
                           float nz = (float)Math.sin(yaw);
                           float reach = Lk * (float)Math.cos(pitch);
                           float rise = Lk * (float)Math.sin(pitch);
                           if (this.decorFlip) {
                              rise = -rise;
                           }

                           int v = Math.min(3, (int)(hash(ps, hk, 8522) * 4.0F));
                           int region = (smoothTex ? 197 : 193) + v;
                           float cx = px + nx * 0.01F;
                           float cz = pz + nz * 0.01F;
                           this.decorColourState(ps * 31 + hk, cx, cz, 1.1F);
                           float lite = (0.97F + 0.08F * hash(ps, hk, 8523)) * (0.98F + 0.04F * d);
                           if (debugDecor) {
                              this.decorLeaf(
                                 region,
                                 Math.min(255, (int)(30.0F * lite)),
                                 Math.min(255, (int)(110.0F * lite)),
                                 Math.min(255, (int)(255.0F * lite)),
                                 cx,
                                 cz,
                                 -nz,
                                 nx,
                                 nx,
                                 nz,
                                 reach,
                                 Lk * aspect * 1.05F,
                                 rootC,
                                 rise,
                                 0.5F * Lk,
                                 yawSeed(yaw + 1.5707963F)
                              );
                           } else {
                              this.decorLeaf(
                                 region,
                                 Math.min(255, (int)(br * lite)),
                                 Math.min(255, (int)(bg * lite)),
                                 Math.min(255, (int)(bbl * lite)),
                                 cx,
                                 cz,
                                 -nz,
                                 nx,
                                 nx,
                                 nz,
                                 reach,
                                 Lk * aspect * 1.05F,
                                 rootC,
                                 rise,
                                 0.5F * Lk,
                                 yawSeed(yaw + 1.5707963F)
                              );
                           }
                        }

                        if (!this.decorFlip && fshare > 0.0F && this.tier <= 1 && hash(ps, i, 8531) < fshare) {
                           this.addTinyFlower(px, pz, y + this.curTop + 0.03F, br, bg, bbl, ps * 29 + i * 7 + 3, pcol);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private GrassMeshBuilder.BushP bushRawOf(int ix, int iz) {
      if (this.bpCache == null) {
         this.bpCache = new HashMap<>();
      }

      long key = (long)ix << 32 ^ iz & 4294967295L;
      GrassMeshBuilder.BushP p = this.bpCache.get(key);
      if (p != null) {
         return p;
      } else {
         p = new GrassMeshBuilder.BushP();
         this.bpCache.put(key, p);
         p.ix = ix;
         p.iz = iz;
         int ps = ix * 668265263 ^ iz * 374761393 ^ 625341585;
         float cx = ix * 3 + 0.6F + 1.8F * hash(ps, 0, 8601);
         float cz = iz * 3 + 0.6F + 1.8F * hash(ps, 1, 8602);
         float bn = 0.65F * vnoise(cx * 0.085F + 31.7F, cz * 0.085F - 12.3F, 811) + 0.35F * vnoise(cx * 0.21F - 7.7F, cz * 0.21F + 19.1F, 817);
         float core = smooth((bn - 0.46F) / 0.2F);
         float own = smooth((bn - 0.64F) / 0.14F);
         float fl = flowerPatch((int)Math.floor(cx), (int)Math.floor(cz));
         float pres = Math.max(own * 0.75F, fl * 0.25F);
         boolean fOnly = false;
         if (hash(ps, 6, 8607) >= pres) {
            if (hash(ps, 9, 8660) >= 0.45F) {
               return p;
            }

            fOnly = true;
         }

         if (classBase((int)Math.floor(cx), (int)Math.floor(cz)) >= (fOnly ? 0.45F : 0.2F)) {
            return p;
         } else {
            float u = hash(ps, 2, 8603);
            float h = hash(ps, 3, 8604);
            float rx0 = u < 0.35F ? 0.65F + 0.4F * h : (u < 0.75F ? 1.05F + 0.6F * h : 1.65F + 0.85F * h);
            float rx = Math.min(rx0 * (0.93F + 0.14F * core), 2.5F);
            float asp = 1.0F + 0.9F * (float)Math.pow(hash(ps, 5, 8606), 1.4);
            float rz = rx / asp;
            int fx = (int)Math.floor(cx);
            int fz = (int)Math.floor(cz);
            int cix = Math.floorDiv(fx, 3);
            int ciz = Math.floorDiv(fz, 3);

            for (int jz = -1; jz <= 1; jz++) {
               for (int jx = -1; jx <= 1; jx++) {
                  if (this.cloverPatchOf(cix + jx, ciz + jz, fx, fz, 0.0F) && !this.cpBuiltOnly) {
                     float ex = (cx - this.cpX) / this.cpRX;
                     float ez = (cz - this.cpZ) / this.cpRZ;
                     if (ex * ex + ez * ez < 0.8F && hash(ps, 8, 8609) >= 0.65F) {
                        return p;
                     }
                  }
               }
            }

            float rot = (float) Math.PI * hash(ps, 47, 8647);
            p.cx = cx;
            p.cz = cz;
            p.rx = rx;
            p.rz = rz;
            p.cth = (float)Math.cos(rot);
            p.sth = (float)Math.sin(rot);
            p.prio = 0.5F * hash(ps, 55, 8655) + (fOnly ? 0.0F : 0.5F);
            p.forestOnly = fOnly;
            p.ps = ps;
            p.none = false;
            return p;
         }
      }
   }

   private static float bushRadiusToward(GrassMeshBuilder.BushP p, float dx, float dz) {
      float lx = dx * p.cth + dz * p.sth;
      float lz = -dx * p.sth + dz * p.cth;
      float len = (float)Math.sqrt(lx * lx + lz * lz);
      float q = lx / p.rx * (lx / p.rx) + lz / p.rz * (lz / p.rz);
      return q < 1.0E-9F ? p.rx : len / (float)Math.sqrt(q);
   }

   private static boolean bushStronger(GrassMeshBuilder.BushP q, GrassMeshBuilder.BushP p) {
      return q.prio > p.prio || q.prio == p.prio && (q.ix > p.ix || q.ix == p.ix && q.iz > p.iz);
   }

   private boolean bushLives(GrassMeshBuilder.BushP p) {
      if (p.fin != 0) {
         return p.fin == 1;
      } else {
         boolean lives = true;

         label51:
         for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
               if (dx != 0 || dz != 0) {
                  GrassMeshBuilder.BushP q = this.bushRawOf(p.ix + dx, p.iz + dz);
                  if (!q.none && bushStronger(q, p)) {
                     float ddx = q.cx - p.cx;
                     float ddz = q.cz - p.cz;
                     float lim = 1.08F * (bushRadiusToward(p, ddx, ddz) + bushRadiusToward(q, -ddx, -ddz));
                     if (ddx * ddx + ddz * ddz < lim * lim && this.bushLives(q)) {
                        lives = false;
                        break label51;
                     }
                  }
               }
            }
         }

         p.fin = (byte)(lives ? 1 : 2);
         return lives;
      }
   }

   private boolean bushPatchOf(int ix, int iz, int bx, int bz) {
      GrassMeshBuilder.BushP p = this.bushRawOf(ix, iz);
      if (p.none) {
         return false;
      } else {
         float reach = p.rx * 1.15F * 1.22F + 0.35F;
         if (p.cx < bx - reach || p.cx > bx + 1 + reach || p.cz < bz - reach || p.cz > bz + 1 + reach) {
            return false;
         } else if (!this.bushLives(p)) {
            return false;
         } else {
            this.bpX = p.cx;
            this.bpZ = p.cz;
            this.bpRX = p.rx;
            this.bpRZ = p.rz;
            this.bpSeed = p.ps;
            this.bpForestOnly = p.forestOnly;
            return true;
         }
      }
   }

   private void addBushPatches(int x, int y, int z, int br, int bg, int bbl, boolean dirt, float open, float dens, boolean smoothTex) {
      if (!dirt && !(this.curFrost > 0.35F)) {
         float cq = this.classAt(x, z);
         float forest = smooth((0.6F - open) / 0.4F);
         float habC = smooth((cq - 0.04F) / 0.16F) * (1.0F - smooth((cq - 0.62F) / 0.2F));
         float suitField = (0.65F + 0.35F * habC) * this.curEdge * (1.0F - smooth((cq - 0.2F) / 0.12F));
         float suitForest = forest * this.curEdge * (1.0F - smooth((cq - 0.45F) / 0.12F));
         if (!(Math.max(suitField, suitForest) < 0.03F)) {
            float keepLod = this.tier == 0 ? 1.0F : (this.tier == 1 ? 0.5F : 0.22F);
            float lodK = Math.min(1.7F, 1.0F / (float)Math.sqrt(keepLod));
            int nVar = smoothTex ? 6 : 7;
            float[] asp = smoothTex ? DecorData.BUSH_S_ASPECT : DecorData.BUSH_P_ASPECT;
            int cix = Math.floorDiv(x, 3);
            int ciz = Math.floorDiv(z, 3);

            for (int jz = -1; jz <= 1; jz++) {
               for (int jx = -1; jx <= 1; jx++) {
                  if (this.bushPatchOf(cix + jx, ciz + jz, x, z)) {
                     float pcx = this.bpX;
                     float pcz = this.bpZ;
                     float rx = this.bpRX;
                     float rz = this.bpRZ;
                     int ps = this.bpSeed;
                     float suit = this.bpForestOnly ? suitForest : suitField;
                     if (!(suit < 0.03F)) {
                        int np = Math.max(8, Math.min(600, Math.round(120.0F * rx * rz * Math.max(0.5F, dens))));
                        float rot = (float) Math.PI * hash(ps, 47, 8647);
                        float cth = (float)Math.cos(rot);
                        float sth = (float)Math.sin(rot);
                        boolean flowered = hash(ps, 49, 8649) < 0.35F && this.tier <= 1;
                        int fsp = BP_FL_SPECIES[Math.min(BP_FL_SPECIES.length - 1, (int)(hash(ps, 50, 8650) * BP_FL_SPECIES.length))];
                        float la2 = 0.1F * (float)Math.sqrt(hash(ps, 41, 8641));
                        float lp2 = (float) (Math.PI * 2) * hash(ps, 42, 8642);
                        float la3 = 0.08F * (float)Math.sqrt(hash(ps, 43, 8643));
                        float lp3 = (float) (Math.PI * 2) * hash(ps, 44, 8644);
                        float la5 = 0.04F * hash(ps, 45, 8645);
                        float lp5 = (float) (Math.PI * 2) * hash(ps, 46, 8646);
                        float ty = hash(ps, 31, 8631);
                        float tr = lerp(0.91F, 1.0F, ty);
                        float tg = lerp(0.99F, 1.06F, ty);
                        float tb = lerp(1.02F, 0.93F, ty);
                        float kSize = lerp(0.78F, 1.32F, hash(ps, 61, 8661));
                        float kPitch = lerp(0.55F, 1.75F, hash(ps, 62, 8662));
                        float kDome = lerp(0.7F, 1.6F, hash(ps, 63, 8663));
                        float thickAmp = 0.45F + 0.65F * hash(ps, 64, 8664);
                        int vBase = Math.min(nVar - 1, (int)(hash(ps, 65, 8665) * nVar));
                        int vSpan = hash(ps, 66, 8666) < 0.5F ? 2 : 3;

                        for (int i = 0; i < np; i++) {
                           boolean stray = hash(ps, i, 8624) < 0.1F;
                           float rr = stray ? 1.0F + 0.14999998F * hash(ps, i, 8625) : (float)Math.pow(hash(ps, i, 8610), 0.8);
                           float ang = hash(ps, i, 8611) * (float) (Math.PI * 2);
                           float lobe = 1.0F
                              + la2 * (float)Math.sin(2.0F * ang + lp2)
                              + la3 * (float)Math.sin(3.0F * ang + lp3)
                              + la5 * (float)Math.sin(5.0F * ang + lp5);
                           float ex = (float)Math.cos(ang) * rr * rx * lobe;
                           float ez = (float)Math.sin(ang) * rr * rz * lobe;
                           float px = pcx + ex * cth - ez * sth;
                           float pz = pcz + ex * sth + ez * cth;
                           if (!(px < x) && !(px >= x + 1) && !(pz < z) && !(pz >= z + 1)) {
                              float d = Math.max(0.0F, 1.0F - rr * rr);
                              float keep = stray ? 0.45F : 0.3F + 0.7F * (float)Math.sqrt(d);
                              float thick = 1.0F - 0.5F * thickAmp + thickAmp * vnoise(px * 1.1F + 3.7F, pz * 1.1F - 8.1F, 8651);
                              if (!(hash(ps, i, 8612) >= suit * keep * thick) && !(hash(ps, i, 8613) >= keepLod)) {
                                 float domeH = 0.15F * kDome * (float)Math.pow(d, 0.7);
                                 float layer = hash(ps, i, 8626);
                                 float yv = stray ? 0.0F : domeH * (0.3F + 0.7F * layer);
                                 float rootB = y + this.curTop + 0.035F + yv;
                                 float Lk = lerp(0.26F, 0.4F, hash(ps, i, 8614)) * (stray ? 0.8F : 0.8F + 0.2F * d) * lodK * kSize;
                                 float yaw = hash(ps, i, 8615) * (float) (Math.PI * 2);
                                 float pitch = stray
                                    ? 0.08F + 0.1F * hash(ps, i, 8618)
                                    : Math.min(0.8F, (0.05F + 0.36F * hash(ps, i, 8618) * (0.55F + 0.45F * d)) * kPitch);
                                 float nx = (float)Math.cos(yaw);
                                 float nz = (float)Math.sin(yaw);
                                 float reach = Lk * (float)Math.cos(pitch);
                                 float rise = Lk * (float)Math.sin(pitch);
                                 int v = (vBase + Math.min(vSpan - 1, (int)(hash(ps, i, 8621) * vSpan))) % nVar;
                                 int region = (smoothTex ? 274 : 267) + v;
                                 float cx = px + nx * 0.01F;
                                 float cz = pz + nz * 0.01F;
                                 this.curRank = 10 + Math.min(5, (int)(hash(ps, i, 8616) * 6.0F));
                                 this.bushColourState(ps * 31 + i, cx, cz);
                                 float lite = (0.9F + 0.12F * hash(ps, i, 8622)) * (stray ? 0.98F : 0.86F + 0.22F * layer);
                                 if (debugDecor) {
                                    this.decorLeaf(
                                       region,
                                       Math.min(255, (int)(250.0F * lite)),
                                       Math.min(255, (int)(110.0F * lite)),
                                       Math.min(255, (int)(20.0F * lite)),
                                       cx,
                                       cz,
                                       -nz,
                                       nx,
                                       nx,
                                       nz,
                                       reach,
                                       Lk * asp[v] * 1.15F,
                                       rootB,
                                       rise,
                                       0.5F * Lk,
                                       yawSeed(yaw + 1.5707963F)
                                    );
                                 } else {
                                    this.decorLeaf(
                                       region,
                                       Math.min(255, (int)(br * lite * tr)),
                                       Math.min(255, (int)(bg * lite * tg)),
                                       Math.min(255, (int)(bbl * lite * tb)),
                                       cx,
                                       cz,
                                       -nz,
                                       nx,
                                       nx,
                                       nz,
                                       reach,
                                       Lk * asp[v] * 1.15F,
                                       rootB,
                                       rise,
                                       0.5F * Lk,
                                       yawSeed(yaw + 1.5707963F)
                                    );
                                    if (flowered && !stray && d > 0.2F && hash(ps, i, 8652) < 0.05F) {
                                       int[] fcb = SP_COL[fsp][Math.min(2, (int)(hash(ps, i, 8653) * 3.0F))];
                                       this.emitFlower(
                                          px, pz, rootB + rise * 0.5F, br, bg, bbl, ps * 29 + i * 7 + 5, 0.4F + 0.18F * hash(ps, i, 8654), fcb, 0.45F
                                       );
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static int speciesOf(float u) {
      float t = u * 8.3F;

      for (int k = 0; k < SP_W.length; k++) {
         t -= SP_W[k];
         if (t < 0.0F) {
            return k;
         }
      }

      return SP_W.length - 1;
   }

   private void addFlowers(int x, int y, int z, int br, int bg, int bbl, boolean dirt, float open, float shortAny, float dens, int bs) {
      float forest = smooth((0.6F - open) / 0.4F);
      float hab = dirt ? 0.35F : 0.9F;
      if (!dirt) {
         hab *= 1.0F - 0.6F * smooth((0.18F - this.classAt(x, z)) / 0.12F);
      }

      hab *= 1.0F - 0.6F * forest;
      float suit = Math.min(1.0F, hab * this.curEdge * (1.0F - 0.55F * this.curBuilt) * Math.min(1.3F, dens));
      if (!(suit < 0.03F)) {
         float keepLod = this.tier == 0 ? 1.0F : (this.tier == 1 ? 0.6F : 0.35F);
         float rootF = y + this.curTop + 0.02F;
         int cix = Math.floorDiv(x, 5);
         int ciz = Math.floorDiv(z, 5);

         for (int jz = -1; jz <= 1; jz++) {
            for (int jx = -1; jx <= 1; jx++) {
               int ix = cix + jx;
               int iz = ciz + jz;
               int ps = ix * 1274126177 ^ iz * 668265263 ^ 1013904242;
               int sp = speciesOf(hash(ps, 0, 9701));
               float r0 = lerp(SP_R0[sp], SP_R1[sp], hash(ps, 1, 9702));
               float oval = 0.8F + 0.4F * hash(ps, 2, 9703);
               float cx = ix * 5 + 0.5F + 4.0F * hash(ps, 3, 9704);
               float cz = iz * 5 + 0.5F + 4.0F * hash(ps, 4, 9705);
               float reach0 = r0 * Math.max(oval, 1.0F / oval) * 1.55F + 0.15F;
               if (!(cx < x - reach0) && !(cx > x + 1 + reach0) && !(cz < z - reach0) && !(cz > z + 1 + reach0)) {
                  float field = flowerPatch((int)Math.floor(cx), (int)Math.floor(cz));
                  float r = r0 * (1.0F + 0.55F * field);
                  float rx = r * oval;
                  float rz = r / oval;
                  float reach = Math.max(rx, rz) + 0.15F;
                  if (!(cx < x - reach)
                     && !(cx > x + 1 + reach)
                     && !(cz < z - reach)
                     && !(cz > z + 1 + reach)
                     && !(hash(ps, 5, 9706) >= 0.04F + 0.86F * field)
                     && !this.clusterInClover((int)Math.floor(cx), (int)Math.floor(cz), cx, cz, ps)) {
                     int np = Math.max(2, Math.round(SP_DENS[sp] * (float) Math.PI * rx * rz * (0.7F + 0.7F * field)));
                     int[][] cols = SP_COL[sp];

                     for (int i = 0; i < np; i++) {
                        float u = (float)Math.pow(hash(ps, i, 9710), 0.85);
                        float ang = hash(ps, i, 9711) * (float) (Math.PI * 2);
                        float px = cx + (float)Math.cos(ang) * u * rx;
                        float pz = cz + (float)Math.sin(ang) * u * rz;
                        if (!(px < x) && !(px >= x + 1) && !(pz < z) && !(pz >= z + 1) && !(hash(ps, i, 9712) >= suit) && !(hash(ps, i, 9713) >= keepLod)) {
                           float sz = lerp(SP_SZ0[sp], SP_SZ1[sp], hash(ps, i, 9714));
                           float sink = lerp(SP_SINK0[sp], SP_SINK1[sp], hash(ps, i, 9715));
                           int[] fc = cols[Math.min(cols.length - 1, (int)(hash(ps, i, 9716) * cols.length))];
                           int hs = ps * 29 + i * 7 + 5;
                           this.decorColourState(hs, px, pz, 0.5F);
                           this.emitFlower(px, pz, rootF, br, bg, bbl, hs, sz, fc, sink);
                        }
                     }
                  }
               }
            }
         }

         if (hash(bs, 8, 9531) < (0.0012F + 0.06F * (float)Math.pow(flowerPatch(x, z), 2.0)) * suit) {
            int sp = speciesOf(hash(bs, 9, 9532));
            int[][] cols = SP_COL[sp];
            float px = x + 0.1F + 0.8F * hash(bs, 10, 9533);
            float pz = z + 0.1F + 0.8F * hash(bs, 11, 9534);
            float sz = lerp(SP_SZ0[sp], SP_SZ1[sp], hash(bs, 12, 9535));
            float sink = lerp(SP_SINK0[sp], SP_SINK1[sp], hash(bs, 13, 9536));
            int[] fc = cols[Math.min(cols.length - 1, (int)(hash(bs, 14, 9537) * cols.length))];
            this.emitFlower(px, pz, rootF, br, bg, bbl, bs * 13 + 6151, sz, fc, sink);
         }
      }
   }

   private boolean clusterInClover(int fx, int fz, float cx, float cz, int ps) {
      if (hash(ps, 15, 9707) >= 0.85F) {
         return false;
      } else {
         int cix = Math.floorDiv(fx, 3);
         int ciz = Math.floorDiv(fz, 3);

         for (int jz = -1; jz <= 1; jz++) {
            for (int jx = -1; jx <= 1; jx++) {
               if (this.cloverPatchOf(cix + jx, ciz + jz, fx, fz, 0.0F) && !this.cpBuiltOnly) {
                  float ex = (cx - this.cpX) / this.cpRX;
                  float ez = (cz - this.cpZ) / this.cpRZ;
                  if (ex * ex + ez * ez < 0.8F) {
                     return true;
                  }
               }
            }
         }

         return false;
      }
   }

   private void addDecor(int x, int y, int z, int rgb, float open, float heightVar, boolean dirt) {
      if (!this.plantClaimed(x, z)) {
         if (hardSteps(this.curSteps) == 0 && !(this.curFrost > 0.35F) && !(this.curEdge < 0.25F)) {
            boolean smoothTex = !this.cfg.plantsPixel();
            float dens = Math.max(0.05F, this.cfg.density / 1.05F);
            int bs = blockSeedOf(x, y, z) * 739982445 + 461845907;
            int br = rgb >> 16 & 0xFF;
            int bg = rgb >> 8 & 0xFF;
            int bbl = rgb & 0xFF;
            float lawnW = dirt ? 0.0F : lawnPatch(x, z) * this.curEdge;
            float bk = 1.0F - 0.55F * this.curBuilt;
            float shortAny = dirt ? 0.5F : Math.max(Math.max(shortOf(open, heightVar), lawnW), 1.0F - smooth((this.classAt(x, z) - 0.3F) / 0.3F));
            this.lvlNow = !dirt && this.curGround != null;
            this.addCloverPatches(x, y, z, br, bg, bbl, dirt, open, shortAny, dens, smoothTex);
            float fernW = smooth((vnoise(x * 0.07F, z * 0.07F, 733) - 0.52F) / 0.22F);
            if (fernW > 0.02F) {
               float shade = 1.0F - open;
               float chance = Math.min(
                  0.5F,
                  0.12F
                     * fernW
                     * (0.25F + 0.9F * shade)
                     * (0.65F + 0.7F * this.curMoist)
                     * (0.7F + 0.9F * shortAny)
                     * dens
                     * this.curEdge
                     * bk
                     * (1.0F + 0.9F * this.curCool)
               );
               float fernH = hash(bs, 3, 9001);
               if (fernH < chance && fernH < chance * this.bioBlend(x, y, z, BIO_FERN_K)) {
                  int n = 1 + (hash(bs, 3, 9021) < 0.55F ? 1 : 0) + (hash(bs, 3, 9022) < 0.25F ? 1 : 0);
                  float gx = x + 0.5F + (hash(bs, 3, 9002) - 0.5F) * 0.8F;
                  float gz = z + 0.5F + (hash(bs, 3, 9003) - 0.5F) * 0.8F;
                  float rootF = y + this.curTop - 0.02F;

                  for (int k = 0; k < n; k++) {
                     float ox = k == 0 ? 0.0F : (hash(bs, k, 9023) - 0.5F) * 1.7F;
                     float oz = k == 0 ? 0.0F : (hash(bs, k, 9024) - 0.5F) * 1.7F;
                     float u = hash(bs, k, 9025);
                     float sc = 0.5F + 0.79999995F * (float)Math.pow(u, 1.4);
                     this.emitFern(gx + ox, gz + oz, rootF, rgb, sc, 1.25F, bs * 31 + k * 7919);
                  }
               }
            }

            this.addBushPatches(x, y, z, br, bg, bbl, dirt, open, dens, smoothTex);
            this.lvlNow = false;
            this.addFlowers(x, y, z, br, bg, bbl, dirt, open, shortAny, dens, bs);
         }
      }
   }

   private static float spread(float v, float s) {
      return Math.max(0.15F, 1.0F + (v - 1.0F) * s);
   }

   private static float warmPatch(int x, int z) {
      return smooth((vnoise(x * 0.06F, z * 0.06F, 91) - 0.56F) / 0.26F);
   }

   private void setAge(float age, float lumVar, float warmW, float hueJ) {
      float t = age * this.cvNow;
      if (t >= 0.0F) {
         this.tintR = 1.0F + 0.05F * t;
         this.tintG = 1.0F - 0.03F * t;
         this.tintB = 1.0F - 0.09F * t;
      } else {
         this.tintR = 1.0F - 0.01F * t;
         this.tintG = 1.0F - 0.04F * t;
         this.tintB = 1.0F + 0.05F * t;
      }

      this.tuftBias = (1.0F + this.cvNow * lumVar) * (1.0F - 0.09F * t);
      float wm = this.cfg.colorVariation * 0.9F;
      if (wm > 0.0F) {
         float gw = wm * warmW;
         this.tintR *= 1.0F + 0.01F * wm + 0.04F * gw + 0.012F * wm * hueJ;
         this.tintG *= 1.0F - 0.004F * wm - 0.045F * gw - 0.01F * wm * hueJ;
         this.tintB *= 1.0F - 0.02F * wm - 0.09F * gw - 0.02F * wm * hueJ;
         this.tuftBias *= 1.0F - 0.03F * gw;
      }
   }

   private void pickFlower(int blockSeed, int i, float h, float flowerW) {
      this.flowerAmt = 0.0F;
      float fp = Math.max(0.0F, Math.min(1.0F, (h - 0.6F) / 0.5F));
      if (!(fp <= 0.0F) && !(hash(blockSeed, i, 6101) >= 0.95F * fp * (0.35F + 0.65F * flowerW))) {
         this.flowerAmt = 0.65F + 0.35F * hash(blockSeed, i, 6103);
         float t = Math.max(0.0F, Math.min(1.0F, 1.25F * (0.6F * this.curSeedAge + 0.4F * hash(blockSeed, i, 6102)) - 0.1F));
         int k = 0;

         while (k < SEED_RAMP.length - 2 && t > SEED_RAMP[k + 1][0]) {
            k++;
         }

         float u = (t - SEED_RAMP[k][0]) / (SEED_RAMP[k + 1][0] - SEED_RAMP[k][0]);
         float j = 0.97F + 0.03F * hash(blockSeed, i, 6105);
         this.flowerR = lerp(SEED_RAMP[k][1], SEED_RAMP[k + 1][1], u) * j;
         this.flowerG = lerp(SEED_RAMP[k][2], SEED_RAMP[k + 1][2], u) * j;
         this.flowerB = lerp(SEED_RAMP[k][3], SEED_RAMP[k + 1][3], u) * j;
      }
   }

   private void addTexturedSheet(
      int region, int bands, float cx, float cz, float ax, float az, float width, float rootY, float ph, float seed, int br, int bg, int bbl, float lean
   ) {
      float xl = -0.5F * width;
      float xr = 0.5F * width;
      float lx = cx + ax * xl;
      float lz = cz + az * xl;
      float rx = cx + ax * xr;
      float rz = cz + az * xr;
      float shade = this.packMode ? 1.45F : 1.0F;
      this.flowerBand = bands >= 4 ? 1.0F : (bands >= 2 ? 0.7F : 0.4F);
      float nx = -az * lean * ph;
      float nz = ax * lean * ph;

      for (int b = 0; b < bands; b++) {
         float fa = (float)b / bands;
         float fb = (float)(b + 1) / bands;
         float ya = rootY + fa * ph;
         float yb = rootY + fb * ph;
         float oa = fa * (float)Math.sqrt(fa);
         float ob = fb * (float)Math.sqrt(fb);
         this.packCol(br, bg, bbl, 0.0F, fa, shade);
         this.vert(lx + nx * oa, ya, lz + nz * oa, this.packR, this.packG, this.packB, TuftData.code(region, 0, fa), ph, seed, cx, cz);
         this.packCol(br, bg, bbl, 1.0F, fa, shade);
         this.vert(rx + nx * oa, ya, rz + nz * oa, this.packR, this.packG, this.packB, TuftData.code(region, 1, fa), ph, seed, cx, cz);
         this.packCol(br, bg, bbl, 1.0F, fb, shade);
         this.vert(rx + nx * ob, yb, rz + nz * ob, this.packR, this.packG, this.packB, TuftData.code(region, 1, fb), ph, seed, cx, cz);
         this.packCol(br, bg, bbl, 0.0F, fb, shade);
         this.vert(lx + nx * ob, yb, lz + nz * ob, this.packR, this.packG, this.packB, TuftData.code(region, 0, fb), ph, seed, cx, cz);
      }
   }

   private void packCol(int br, int bg, int bbl, float u, float f, float shade) {
      this.blendF = f;
      float leaf = lnoise(u * 5.0F + this.planeSeedF * 11.0F, 71) * 2.0F - 1.0F;
      float leaf2 = lnoise(u * 2.3F + this.planeSeedF * 7.0F, 83) * 2.0F - 1.0F;
      float w = smooth((f - 0.06F) / 0.5F);
      float lum = (this.packMode ? 0.684F : 0.684F) * this.cfg.brightness * this.tuftBias * (1.0F + this.cvNow * 0.08F * leaf * w) * shade;
      float hue = leaf2 * this.cvNow * 0.6F * w;
      float gUp = 0.5F;
      if (this.gradOn) {
         float gLin = (float)Math.pow(Math.max(0.0F, Math.min(1.0F, f / 0.92F)), 0.65F);
         gUp = this.gradSoft ? lerp(smooth(gLin), gLin, 0.7F) : smooth(gLin);
         lum *= lerp(this.gradSoft ? 0.6F : 0.74F, this.gradSoft ? 1.1F : 1.06F, gUp);
      }

      float gr = 1.0F;
      float gg = 1.0F;
      float gb = 1.0F;
      float ft = Math.max(0.0F, Math.min(1.0F, f));
      gr = PackTint.gradR(ft);
      gg = PackTint.gradG(ft);
      gb = PackTint.gradB(ft);
      ft = this.cfg.colorVariation * 0.9F * smooth((f - 0.35F) / 0.65F);
      float fr = br * lum * gr * this.tintR * (1.0F + 0.1F * hue) * (1.0F + 0.02F * ft);
      float fg = bg * lum * gg * this.tintG * (1.0F + 0.01F * hue) * (1.0F + 0.01F * ft);
      float fb = bbl * lum * gb * this.tintB * (1.0F - 0.14F * hue) * (1.0F - 0.03F * ft);
      if (this.gradOn) {
         fr *= 1.0F + 0.0F * (2.0F * gUp - 1.0F);
         fb *= 1.0F - 0.0F * (2.0F * gUp - 1.0F);
      }

      if (this.curFrost > 0.0F) {
         fr *= 1.0F + 0.12F * this.curFrost;
         fb *= 1.0F - 0.16F * this.curFrost;
         float pale = this.curFrost * (0.3F + 0.3F * w);
         float kp = (this.packMode ? 0.684F : 0.684F) * this.cfg.brightness * shade * 1.1F;
         kp = Math.min(kp, 1.1813953F);
         fr += (205.0F * kp - fr) * pale;
         fg += (215.0F * kp - fg) * pale;
         fb += (203.0F * kp - fb) * pale;
      }

      if (this.frostNow > 0.0F) {
         float fw = this.frostNow * smooth((f - 0.3F) / 0.7F) * 0.9F;
         if (fw > 0.0F) {
            float k = (this.packMode ? 0.684F : 0.684F) * this.cfg.brightness * shade * 1.1F;
            k = Math.min(k, 1.0583333F);
            fr += (236.0F * k - fr) * fw;
            fg += (240.0F * k - fg) * fw;
            fb += (238.0F * k - fb) * fw;
         }
      }

      if (this.flowerAmt > 0.0F) {
         float fw = this.flowerAmt * this.flowerBand * smooth((f - 0.6F) / 0.4F);
         if (fw > 0.0F) {
            float k = (this.packMode ? 0.684F : 0.684F) * this.cfg.brightness * shade * 1.15F;
            k = Math.min(k, 254.0F / Math.max(this.flowerR, Math.max(this.flowerG, this.flowerB)));
            fr += (this.flowerR * k - fr) * fw;
            fg += (this.flowerG * k - fg) * fw;
            fb += (this.flowerB * k - fb) * fw;
         }
      }

      float mx = Math.max(fr, Math.max(fg, fb));
      if (mx > 254.5F) {
         float sc = 254.5F / mx;
         fr *= sc;
         fg *= sc;
         fb *= sc;
      }

      this.packR = clamp255(fr);
      this.packG = clamp255(fg);
      this.packB = clamp255(fb);
   }

   static float flowerPatch(int x, int z) {
      return smooth((vnoise(x * 0.05F, z * 0.05F, 123) - 0.52F) / 0.22F);
   }

   private static float smooth(float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      return t * t * (3.0F - 2.0F * t);
   }

   private static float yawSeed(float yaw) {
      float t = yaw / (float) Math.PI;
      return t - (float)Math.floor(t);
   }

   private void lvlReset() {
      Arrays.fill(this.lvlOk, (byte)0);
      this.lvlNow = false;
   }

   private void plantLevelAt(BlockPos gp) {
      this.lvlNow = false;
      if (this.tier <= 2) {
         long key = gp.asLong();
         int slot = (int)(key * -7046029254386353131L >>> 58);
         if (this.lvlOk[slot] != 0 && this.lvlKey[slot] == key) {
            if (this.lvlOk[slot] == 2) {
               this.groundLvl[0] = this.lvlVal[slot * 3];
               this.groundLvl[1] = this.lvlVal[slot * 3 + 1];
               this.groundLvl[2] = this.lvlVal[slot * 3 + 2];
               this.lvlNow = true;
            }
         } else {
            this.lvlKey[slot] = key;
            this.lvlOk[slot] = 1;
            BlockState gst = this.world.getBlockState(gp);
            if (GrassBlocks.is(gst)) {
               if (this.groundFace == null) {
                  this.groundFace = new GroundBlend.Face();
               }

               if (GroundBlend.faceOf(gst, gp, this.groundFace)) {
                  int raw = GrassBlocks.color(this.world, gp);
                  GroundBlend.level(this.groundFace, raw >> 16 & 0xFF, raw >> 8 & 0xFF, raw & 0xFF, PackTint.fr, PackTint.fg, PackTint.fb, this.groundLvl);
                  this.lvlVal[slot * 3] = this.groundLvl[0];
                  this.lvlVal[slot * 3 + 1] = this.groundLvl[1];
                  this.lvlVal[slot * 3 + 2] = this.groundLvl[2];
                  this.lvlOk[slot] = 2;
                  this.lvlNow = true;
               }
            }
         }
      }
   }

   private void vert(float x, float y, float z, int r, int g, int b, float f, float h, float seed, float ccx, float ccz) {
      if (this.blendNow && this.curGround != null) {
         GroundBlend.ratio(this.curGround, x - this.curGx, z - this.curGz, this.groundRat);
         float kb = this.blendK * (1.0F - 0.45F * smooth(this.blendF));
         float gr = r * this.groundLvl[0] * (1.0F + (this.groundRat[0] - 1.0F) * kb);
         float gg = g * this.groundLvl[1] * (1.0F + (this.groundRat[1] - 1.0F) * kb);
         float gb = b * this.groundLvl[2] * (1.0F + (this.groundRat[2] - 1.0F) * kb);
         float gm = Math.max(gr, Math.max(gg, gb));
         if (gm > 254.5F) {
            float sc = 254.5F / gm;
            gr *= sc;
            gg *= sc;
            gb *= sc;
         }

         r = clamp255(gr);
         g = clamp255(gg);
         b = clamp255(gb);
      } else if (this.lvlNow) {
         float gr = r * this.groundLvl[0];
         float gg = g * this.groundLvl[1];
         float gb = b * this.groundLvl[2];
         float gm = Math.max(gr, Math.max(gg, gb));
         if (gm > 254.5F) {
            float sc = 254.5F / gm;
            gr *= sc;
            gg *= sc;
            gb *= sc;
         }

         r = clamp255(gr);
         g = clamp255(gg);
         b = clamp255(gb);
      }

      int qx = Math.max(0, Math.min(127, Math.round((ccx - this.originX + 0.5F) * 7.470588F)));
      int qz = Math.max(0, Math.min(127, Math.round((ccz - this.originZ + 0.5F) * 7.470588F)));
      int lightWord = this.light | qx << 8 | qz << 24;
      if (this.out.remaining() < 28) {
         ByteBuffer bigger = ByteBuffer.allocateDirect(this.out.capacity() * 2).order(ByteOrder.nativeOrder());
         this.out.flip();
         bigger.put(this.out);
         this.out = bigger;
      }

      this.out
         .putFloat(x - this.originX)
         .putFloat(y)
         .putFloat(z - this.originZ)
         .put((byte)r)
         .put((byte)g)
         .put((byte)b)
         .put((byte)clamp255(seed * 255.0F))
         .putFloat(f)
         .putFloat(h + 4.0F * this.curRank)
         .putShort((short)(lightWord & 65535))
         .putShort((short)(lightWord >>> 16));
      this.vertexCount++;
   }

   private static float lerp(float a, float b, float t) {
      return a + (b - a) * t;
   }

   private static int clamp255(float v) {
      return v < 0.0F ? 0 : (v > 255.0F ? 255 : (int)v);
   }

   private static float hash(int x, int z, int seed) {
      int h = x * 374761393 + z * 668265263 + seed * 1274126177;
      h = (h ^ h >>> 13) * 1274126177;
      h ^= h >>> 16;
      return (h & 16777215) / 1.6777216E7F;
   }

   private static float lnoise(float x, int seed) {
      int xi = (int)Math.floor(x);
      float fx = x - xi;
      fx = fx * fx * (3.0F - 2.0F * fx);
      return lerp(hash(xi, seed * 7 + 1, seed), hash(xi + 1, seed * 7 + 1, seed), fx);
   }

   private static float vnoise(float x, float z, int seed) {
      int xi = (int)Math.floor(x);
      int zi = (int)Math.floor(z);
      float fx = x - xi;
      float fz = z - zi;
      fx = fx * fx * (3.0F - 2.0F * fx);
      fz = fz * fz * (3.0F - 2.0F * fz);
      float a = hash(xi, zi, seed);
      float b = hash(xi + 1, zi, seed);
      float c = hash(xi, zi + 1, seed);
      float d = hash(xi + 1, zi + 1, seed);
      return lerp(lerp(a, b, fx), lerp(c, d, fx), fz);
   }

   private static final class BushP {
      float cx;
      float cz;
      float rx;
      float rz;
      float prio;
      float cth;
      float sth;
      int ps;
      int ix;
      int iz;
      byte fin;
      boolean forestOnly;
      boolean none = true;
   }

   public record Result(ByteBuffer data, int minY, int maxY, int vertices, ByteBuffer rest) {
      Result(ByteBuffer data, int minY, int maxY, int vertices) {
         this(data, minY, maxY, vertices, null);
      }
   }

   private static final class Rng {
      int s;

      Rng(int seed) {
         this.s = seed == 0 ? -1640531527 : seed;
         this.next();
         this.next();
      }

      float next() {
         this.s = this.s ^ this.s << 13;
         this.s = this.s ^ this.s >>> 17;
         this.s = this.s ^ this.s << 5;
         return (this.s >>> 8) * 5.9604645E-8F;
      }
   }
}
