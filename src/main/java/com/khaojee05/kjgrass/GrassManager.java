package com.khaojee05.kjgrass;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class GrassManager {
   volatile GrassManager.PackSnap packSnap = null;
   static volatile boolean workerFirstFrame = true;
   private final Map<Long, GrassManager.Column> columns = new HashMap<>();
   private final ConcurrentLinkedQueue<GrassManager.Done> done = new ConcurrentLinkedQueue<>();
   private final Set<Long> dirtyQueue = ConcurrentHashMap.newKeySet();
   static final AtomicInteger buildFails = new AtomicInteger();
   static volatile String lastBuildError = "none";
   static volatile boolean forceFail = false;
   static volatile boolean safeMode = false;
   private long worldTick0 = 0L;
   private static final long SAFE_MAJORITY_TICKS = 200L;
   private static final long SAFE_NOTHING_TICKS = 600L;
   static final int WORKERS = Math.max(1, Math.min(2, Runtime.getRuntime().availableProcessors() / 4));
   static final int MAX_IN_FLIGHT = WORKERS * 3;
   static final long UPLOAD_BUDGET_NANOS = 2500000L;
   static final int UPLOAD_MAX = 8;
   private final ExecutorService pool = Executors.newFixedThreadPool(WORKERS, r -> {
      Thread t = new Thread(r, "KJGrass-mesh");
      t.setDaemon(true);
      t.setPriority(2);
      return t;
   });
   final PlantManager plants = new PlantManager();
   final KjGpu.Ubo ubo = new KjGpu.Ubo();
   private final List<GrassManager.Column> visibleScratch = new ArrayList<>();
   static final int WIND_THREADS = Math.max(2, Math.min(6, Runtime.getRuntime().availableProcessors() - 3));
   final ExecutorService windPool = Executors.newFixedThreadPool(WIND_THREADS, r -> {
      Thread t = new Thread(r, "KJGrass-packwind");
      t.setDaemon(true);
      return t;
   });
   float windScale = 1.0F;
   private double latencyEma = 0.05;
   private float windRateNow = 1.0F;
   int plantBacklog = 0;
   private final List<GrassManager.Column> finishedScratch = new ArrayList<>();
   final AtomicInteger windJobs = new AtomicInteger();
   private volatile long lastWindJobMicros = 0L;
   private final List<GrassManager.Column> windCand = new ArrayList<>();
   private int windWaiting = 0;
   private int windColumns = 0;
   private int windUploadCount = 0;
   private int windUpdatesPerSec = 0;
   private int frameUnbent = 0;
   private int winUnbentMax = 0;
   private int winUnbentFrames = 0;
   private int unbentMaxPerSec = 0;
   private int unbentFramesPerSec = 0;
   private long winUploadNanos = 0L;
   private long winUploadMax = 0L;
   private int winFrames = 0;
   private float uploadAvgMs = 0.0F;
   private float uploadMaxMs = 0.0F;
   private long lastPrepareNanos = 0L;
   private long winGapMax = 0L;
   private float gapMaxMs = 0.0F;
   private long statNanos = 0L;
   private static final int FR_N = 900;
   private static final int FR_COLS = 17;
   private final float[] frRing = new float[15300];
   private int frPos = 0;
   private int frCount = 0;
   private final long frT0 = System.nanoTime();
   private int swapsSinceFrame = 0;
   private int uploadsThisFrame = 0;
   private float uploadMsThisFrame = 0.0F;
   private int visThisFrame = 0;
   private float lastGapMs = 0.0F;
   private double prevRecPhase = 0.0;
   private long windUploadWindow = 0L;
   private static final double PACK_WIND_RANGE = 48.0;
   private ClientLevel lastWorld;
   private int inFlight = 0;
   private long tickCounter = 0L;
   private boolean suspended = false;
   private boolean packActive = false;
   private float whiteU = 0.5F;
   private float whiteV = 0.5F;
   private boolean packFrameReady = false;
   private long statWindow = 0L;
   private int prepareCount = 0;
   private int drawCount = 0;
   private int preparesPerSec = 0;
   private int drawsPerSec = 0;
   private int drawsSincePrepare = 0;
   private int maxDrawsPerPrepare = 0;
   private long skipWarm = 0L;
   private long skipMode = 0L;
   private long skipEmpty = 0L;
   private long drawWithoutFrame = 0L;
   private List<GrassManager.Column> packDraw = new ArrayList<>();
   private final List<GpuBufferSlice> packSlices = new ArrayList<>();
   private boolean frameReady = false;
   private List<GrassManager.Column> drawGrass = new ArrayList<>();
   private GpuBuffer indexBuffer;
   private IndexType indexType;
   private int indexCount = 6;
   private GpuTextureView atlasView;
   private GpuTextureView trailView;
   private GpuTextureView lightView;
   private int plantEntryBase = 0;
   private boolean plantsReady = false;
   private int tuftMisses = 0;
   static final int FRAME_ENTRIES = 2;
   static final int FRAME_BYTES = 416;
   private static volatile int fullRebuilds = 0;
   private static volatile String lastFullRebuildWhy = "";
   private boolean tuftChecked = false;
   private String lastDrawInfo = "n/a";
   private static boolean irisApiTried = false;
   private static Method irisGetInstance;
   private static Method irisInUse;
   private final GrassManager.Frame frame = new GrassManager.Frame();
   private Object warmedTransforms = null;
   private int warmFramesLeft = 0;
   private static final int WARM_ENTRIES = 2100;
   private static final int WARM_FRAMES = 3;
   int gpuColumns = 0;
   private boolean gpuFailureHandled = false;
   private GpuTextureView gpuTrailView = null;
   private static final double WIND_NEAR = 28.0;
   private static final double WIND_MID = 44.0;
   private static final long UPLOAD_NEAR = 3145728L;
   private static final long UPLOAD_FAR = 1572864L;
   private Vec3 lastPackCam = null;
   private float lastPackSeconds = 0.0F;
   private volatile String renderError = "";
   private static final AtomicInteger PLANT_ERRORS = new AtomicInteger();
   private static final double EFF_MARGIN = 2.5;
   static final double GAZE_K = 0.5;
   static final double GAZE_FAR = 64.0;
   private float lookX = 0.0F;
   private float lookZ = 1.0F;
   private int lastVisible = 0;
   private int dipLogs = 0;
   private double windPhase = 0.0;
   private double windDt = 0.0;
   private long lastWindNanos = 0L;
   private float envStrength = 1.0F;
   private float envSpeed = 1.0F;
   private static final float WIND_BOOST = 1.25F;
   private static final double WIND_SPEED_GAIN = 1.7249999999999999;
   float windStrengthNow = 1.0F;
   private float wetNow = 0.0F;
   private String climateState = "off";
   private static final float[] DAY_T = new float[]{0.0F, 3000.0F, 6000.0F, 9500.0F, 12500.0F, 14500.0F, 18000.0F, 24000.0F};
   private static final float[] DAY_F = new float[]{0.82F, 0.88F, 1.0F, 1.22F, 1.1F, 0.95F, 0.85F, 0.82F};

   PackWind.Params snapParams(int cx, int cz, boolean grass) {
      GrassManager.PackSnap s = this.packSnap;
      if (s != null && workerFirstFrame) {
         float late = Math.max(0.0F, Math.min(0.25F, (float)(System.nanoTime() - s.nanos()) * 1.0E-9F));
         return new PackWind.Params(
            s.seconds() + late,
            s.strength(),
            s.lean(),
            s.wdx(),
            s.wdz(),
            s.dirGiven(),
            s.kAlong(),
            s.kAcross(),
            WindfallBridge.wrapNearX(cx * 16.0),
            WindfallBridge.wrapNearZ(cz * 16.0),
            (float)(cx * 16.0 - s.camX()),
            (float)(cz * 16.0 - s.camZ()),
            52.0F,
            s.trail(),
            grass ? s.curl() : 0.0F,
            grass ? s.scatter() : 0.0F,
            ImpactField.aged(s.imp(), late)
         );
      } else {
         return null;
      }
   }

   float[] impactForJob() {
      return ImpactField.snapshot((float)this.latencyEma);
   }

   static void recordFailure(String what, Throwable t) {
      int n = buildFails.incrementAndGet();
      String why = (t instanceof OutOfMemoryError ? "out of memory (give the game more RAM) - " : "") + t.getClass().getSimpleName() + ": " + t.getMessage();
      lastBuildError = what + " - " + why;
      if (n <= 3) {
         KJGrassClient.LOGGER.warn("KJ Foliage: a {} column failed to build ({} so far)", new Object[]{what, n, t});
      } else if (n % 100 == 0) {
         KJGrassClient.LOGGER.warn("KJ Foliage: {} column builds have failed so far; the last: {}", n, lastBuildError);
      }
   }

   public void retry() {
      safeMode = false;
      this.worldTick0 = this.tickCounter;
      this.markAllDirty();
   }

   float jobSeconds(float seconds) {
      return seconds + (float)(this.latencyEma * this.windRateNow);
   }

   void noteLatency(long startNanos, long now) {
      if (startNanos != 0L) {
         double lat = Math.max(0.005, Math.min(0.4, (now - startNanos) * 1.0E-9));
         this.latencyEma = this.latencyEma + (lat - this.latencyEma) * 0.05;
      }
   }

   long windGap(int cls) {
      float sc = this.windScale;
      switch (cls) {
         case 0:
            return (long)(1.4E7F * Math.min(sc, 4.0F));
         case 1:
            return (long)Math.min(4.0E7F * sc, 1.0E8F);
         default:
            return (long)Math.min(9.0E7F * sc, 1.6E8F);
      }
   }

   void addUnbent(int n) {
      this.frameUnbent += n;
   }

   void addUploadNanos(long n) {
      this.winUploadNanos += n;
      this.uploadMsThisFrame += (float)n / 1000000.0F;
   }

   void countUpload() {
      this.uploadsThisFrame++;
   }

   private void recordFrame(int code, int grassDrawn, int plantDrawn) {
      int o = this.frPos % 900 * 17;
      long now = System.nanoTime();
      long since = KJGrassClient.lastBlockChangeNanos == 0L ? -1L : (now - KJGrassClient.lastBlockChangeNanos) / 1000000L;
      this.frRing[o] = (float)(now - this.frT0) / 1000000.0F;
      this.frRing[o + 1] = code;
      this.frRing[o + 2] = this.visThisFrame;
      this.frRing[o + 3] = grassDrawn;
      this.frRing[o + 4] = plantDrawn;
      this.frRing[o + 5] = this.frameUnbent;
      this.frRing[o + 6] = this.uploadsThisFrame;
      this.frRing[o + 7] = this.uploadMsThisFrame;
      this.frRing[o + 8] = this.lastGapMs;
      this.frRing[o + 9] = this.swapsSinceFrame;
      this.frRing[o + 10] = this.windJobs.get();
      this.frRing[o + 11] = since > 99999L ? 99999.0F : (float)since;
      this.frRing[o + 12] = this.windWaiting;
      this.frRing[o + 13] = this.columns.size();
      this.frRing[o + 14] = this.windStrengthNow;
      this.frRing[o + 16] = this.windScale;
      this.frRing[o + 15] = (float)(this.windPhase - this.prevRecPhase);
      this.prevRecPhase = this.windPhase;
      this.frPos++;
      this.frCount = Math.min(900, this.frCount + 1);
      this.swapsSinceFrame = 0;
      this.uploadsThisFrame = 0;
      this.uploadMsThisFrame = 0.0F;
   }

   String dumpFrames() {
      try {
         Path dir = KJGrassClient.platform.configDir().toAbsolutePath().getParent().resolve("logs");
         Files.createDirectories(dir);
         Path file = dir.resolve("kjgrass-frames.csv");
         StringBuilder sb = new StringBuilder(this.frCount * 90 + 400);
         sb.append(
            "# KJ Foliage frame recorder. code: 0 drawn, 1 skipped warm-up, 2 skipped nothing visible, 3 skipped other. msSinceBlockChange: -1 = none yet. gapMs: time since the frame before.\n"
         );
         sb.append(
            "timeMs,code,visibleColumns,grassDrawn,plantDrawn,restPoseInRange,windWritesThisFrame,windWriteMs,gapMs,columnsSwappedSinceLastFrame,windJobsRunning,msSinceBlockChange,windWaiting,columnsTotal,windStrength,windClockStep,windPace\n"
         );
         int start = this.frCount < 900 ? 0 : this.frPos % 900;

         for (int i = 0; i < this.frCount; i++) {
            int o = (start + i) % 900 * 17;
            sb.append(
               String.format(
                  Locale.ROOT,
                  "%.1f,%d,%d,%d,%d,%d,%d,%.2f,%.1f,%d,%d,%d,%d,%d,%.3f,%.5f,%.2f\n",
                  this.frRing[o],
                  (int)this.frRing[o + 1],
                  (int)this.frRing[o + 2],
                  (int)this.frRing[o + 3],
                  (int)this.frRing[o + 4],
                  (int)this.frRing[o + 5],
                  (int)this.frRing[o + 6],
                  this.frRing[o + 7],
                  this.frRing[o + 8],
                  (int)this.frRing[o + 9],
                  (int)this.frRing[o + 10],
                  (int)this.frRing[o + 11],
                  (int)this.frRing[o + 12],
                  (int)this.frRing[o + 13],
                  this.frRing[o + 14],
                  this.frRing[o + 15],
                  this.frRing[o + 16]
               )
            );
         }

         Files.writeString(file, sb.toString());
         return file.toString() + " (" + this.frCount + " frames)";
      } catch (Throwable var7) {
         return "failed: " + var7;
      }
   }

   private static long key(int cx, int cz) {
      return (long)cx << 32 ^ cz & 4294967295L;
   }

   public void markDirtyAt(BlockPos pos) {
      int cx = pos.getX() >> 4;
      int cz = pos.getZ() >> 4;
      int lx = pos.getX() & 15;
      int lz = pos.getZ() & 15;
      this.dirtyQueue.add(key(cx, cz));
      if (lx == 0) {
         this.dirtyQueue.add(key(cx - 1, cz));
      }

      if (lx == 15) {
         this.dirtyQueue.add(key(cx + 1, cz));
      }

      if (lz == 0) {
         this.dirtyQueue.add(key(cx, cz - 1));
      }

      if (lz == 15) {
         this.dirtyQueue.add(key(cx, cz + 1));
      }

      if (lx == 0 && lz == 0) {
         this.dirtyQueue.add(key(cx - 1, cz - 1));
      }

      if (lx == 15 && lz == 0) {
         this.dirtyQueue.add(key(cx + 1, cz - 1));
      }

      if (lx == 0 && lz == 15) {
         this.dirtyQueue.add(key(cx - 1, cz + 1));
      }

      if (lx == 15 && lz == 15) {
         this.dirtyQueue.add(key(cx + 1, cz + 1));
      }
   }

   public void markAllDirty() {
      this.markAll("settings / resource reload", false);
   }

   public void markAllDirty(String why) {
      this.markAll(why, true);
   }

   private void markAll(String why, boolean log) {
      for (GrassManager.Column c : this.columns.values()) {
         c.dirty = true;
      }

      fullRebuilds++;
      lastFullRebuildWhy = why + " (tick " + this.tickCounter + ")";
      if (log) {
         KJGrassClient.LOGGER.info("KJ Foliage: every grass column is rebuilt: {}", why);
      }
   }

   private void clearAll(String why) {
      this.packSnap = null;
      this.worldTick0 = this.tickCounter;
      if (!this.columns.isEmpty()) {
         KJGrassClient.LOGGER.info("KJ Foliage: all {} grass columns are dropped: {}", this.columns.size(), why);
      }

      for (GrassManager.Column c : this.columns.values()) {
         c.removed = true;
         c.freeMesh();
      }

      this.columns.clear();
      this.dirtyQueue.clear();

      GrassManager.Done d;
      while ((d = this.done.poll()) != null) {
         closeResult(d.result);
      }

      this.inFlight = 0;
      if (KJGrassClient.trail != null) {
         KJGrassClient.trail.clear();
      }

      if (KJGrassClient.impact != null) {
         KJGrassClient.impact.clear();
      }

      this.plants.clearAll(why);
   }

   private static void closeResult(GrassMeshBuilder.Result r) {
      if (r != null) {
         GrassMeshBuilder.release(r.data());
         GrassMeshBuilder.release(r.rest());
      }
   }

   public void tick(Minecraft mc, GrassConfig cfg) {
      ClientLevel world = mc.level;
      if (world != this.lastWorld) {
         this.clearAll("the world changed");
         this.lastWorld = world;
         safeMode = false;
         this.worldTick0 = this.tickCounter;
      }

      if (world != null && mc.player != null && cfg.enabled) {
         if (safeMode) {
            if (!this.columns.isEmpty()) {
               this.clearAll("the fail-safe is on");
            }
         } else {
            this.tickCounter++;
            if (this.tickCounter % 20L == 0L) {
               this.checkFailSafe(mc);
            }

            boolean shader = irisShaderPackInUse();
            boolean wantPack = shader && cfg.shaderPackFallback && PackBridge.available();
            boolean wantSuspend = shader && !wantPack;
            if (wantSuspend != this.suspended || wantPack != this.packActive) {
               this.clearAll("the shader pack mode changed (pack mode " + wantPack + ", resting " + wantSuspend + ")");
               this.suspended = wantSuspend;
               this.packActive = wantPack;
            }

            if (!this.suspended) {
               if ((this.tickCounter & 7L) == 1L || !this.tuftChecked) {
                  this.updateTuftSprite(mc);
                  DrawArt.tick();
               }

               Iterator<Long> it = this.dirtyQueue.iterator();

               while (it.hasNext()) {
                  GrassManager.Column c = this.columns.get(it.next());
                  it.remove();
                  if (c != null) {
                     c.dirty = true;
                  }
               }

               if ((this.tickCounter & 3L) == 0L) {
                  double px = mc.player.getX();
                  double pz = mc.player.getZ();
                  int pcx = (int)Math.floor(px) >> 4;
                  int pcz = (int)Math.floor(pz) >> 4;

                  try {
                     cfg.viewChunks = Math.max(2, (Integer)mc.options.renderDistance().get());
                  } catch (Throwable var29) {
                     cfg.viewChunks = 32;
                  }

                  double range = cfg.rangeBlocks();
                  int radius = ((int)range >> 4) + 2;
                  List<GrassManager.Column> wanted = new ArrayList<>();

                  for (int dz = -radius; dz <= radius; dz++) {
                     for (int dx = -radius; dx <= radius; dx++) {
                        int cx = pcx + dx;
                        int cz = pcz + dz;
                        double dist = distanceToColumn(px, pz, cx, cz);
                        if (!(dist > range) && world.hasChunk(cx, cz)) {
                           long k = key(cx, cz);
                           GrassManager.Column c = this.columns.get(k);
                           int tier = tierFor(dist, c == null ? -1 : c.tier, cfg);
                           if (c == null) {
                              c = new GrassManager.Column(cx, cz);
                              c.bornTick = this.tickCounter;
                              this.columns.put(k, c);
                              c.dirty = true;
                           }

                           if (!c.building) {
                              int mask = neighbourMask(world, cx, cz);
                              if (c.gaveUp) {
                                 if (!c.dirty && c.gaveKey == ((long)tier << 32 | mask & 4294967295L)) {
                                    continue;
                                 }

                                 c.gaveUp = false;
                                 c.fails = 0;
                              }

                              boolean need = c.dirty || c.tier != tier || c.neighbourMask != mask;
                              if (!need && !c.settled && this.tickCounter - c.builtAtTick > 30L) {
                                 need = true;
                              }

                              if (!need && c.tier <= 1 && this.tickCounter - c.builtAtTick > 1200L) {
                                 need = true;
                              }

                              if (need) {
                                 wanted.add(c);
                              }
                           }
                        }
                     }
                  }

                  int dropped = 0;
                  Iterator<GrassManager.Column> itx = this.columns.values().iterator();

                  while (itx.hasNext()) {
                     GrassManager.Column cx = itx.next();
                     if (distanceToColumn(px, pz, cx.cx, cx.cz) > range + 48.0 || !world.hasChunk(cx.cx, cx.cz)) {
                        cx.removed = true;
                        cx.freeMesh();
                        itx.remove();
                        dropped++;
                     }
                  }

                  if (dropped >= 8) {
                     KJGrassClient.LOGGER.info("KJ Foliage: {} grass columns were dropped at once (out of range, or the game says the chunk is gone)", dropped);
                  }

                  wanted.sort((a, b) -> Double.compare(distanceToColumn(px, pz, a.cx, a.cz), distanceToColumn(px, pz, b.cx, b.cz)));
                  GrassConfig snapshot = wanted.isEmpty() ? null : cfg.copy();

                  for (GrassManager.Column cx : wanted) {
                     if (this.inFlight >= FrameLoad.cap(MAX_IN_FLIGHT)) {
                        break;
                     }

                     double dist = distanceToColumn(px, pz, cx.cx, cx.cz);
                     int tierx = tierFor(dist, cx.tier, cfg);
                     int maskx = neighbourMask(world, cx.cx, cx.cz);
                     cx.building = true;
                     cx.dirty = false;
                     this.inFlight++;
                     boolean pack = this.packActive;
                     float wu = this.whiteU;
                     float wv = this.whiteV;
                     this.pool
                        .execute(
                           () -> {
                              GrassMeshBuilder.Result res = null;
                              boolean failed = false;
                              boolean bentx = false;

                              try {
                                 if (forceFail) {
                                    throw new IllegalStateException("forced by /kjgrass debugfail");
                                 }

                                 if (!pack || tier < 5) {
                                    res = GrassMeshBuilder.build(world, c.cx, c.cz, tier, snapshot, pack, wu, wv);
                                 }
                              } catch (Throwable var14x) {
                                 failed = true;
                                 recordFailure("grass LOD" + tier, var14x);
                              }

                              if (pack && res != null && res.rest() != null && !PackGpu.active()) {
                                 try {
                                    PackWind.Params wp = this.snapParams(c.cx, c.cz, true);
                                    if (wp != null) {
                                       PackWind.animate(res.rest(), res.data(), res.vertices(), wp);
                                       bentx = true;
                                    }
                                 } catch (Throwable var13x) {
                                    KJGrassClient.LOGGER
                                       .warn(
                                          "KJ Foliage: the first wind frame of a column failed ({}), it is shown straight until its next one",
                                          var13x.toString()
                                       );
                                 }
                              }

                              this.done.add(new GrassManager.Done(c, tier, mask, res, failed, pack, bentx));
                           }
                        );
                  }
               }

               int uploads = 0;
               long uploadT0 = System.nanoTime();

               GrassManager.Done d;
               while ((uploads == 0 || uploads < 8 && System.nanoTime() - uploadT0 < 2500000L) && (d = this.done.poll()) != null) {
                  this.inFlight = Math.max(0, this.inFlight - 1);
                  GrassManager.Column cx = d.column;
                  cx.building = false;
                  if (cx.removed || this.lastWorld == null) {
                     closeResult(d.result);
                  } else if (d.pack != this.packActive) {
                     cx.dirty = true;
                     closeResult(d.result);
                  } else if (d.failed) {
                     closeResult(d.result);
                     cx.fails++;
                     if (cx.fails >= 3) {
                        cx.gaveUp = true;
                        cx.gaveKey = (long)d.tier << 32 | d.mask & 4294967295L;
                        cx.dirty = false;
                     } else {
                        cx.dirty = true;
                     }
                  } else {
                     cx.fails = 0;
                     cx.gaveUp = false;
                     cx.tier = d.tier;
                     cx.neighbourMask = d.mask;
                     boolean firstBuild = cx.builtAtTick == 0L;
                     cx.builtAtTick = this.tickCounter;
                     if (!firstBuild) {
                        cx.settled = true;
                     }

                     if (d.result == null) {
                        cx.freeMesh();
                     } else {
                        cx.freeMesh();
                        ByteBuffer data = d.result.data();
                        boolean bent = d.bent;
                        cx.vb = KjGpu.vertexBuffer("KJ Foliage grass " + cx.cx + "," + cx.cz, data.duplicate());
                        PackGpu.Src gpuSrc = null;
                        if (d.pack && d.result.rest() != null && PackGpu.ensure()) {
                           int handle = PackGpu.handleOf(cx.vb);
                           if (handle != 0) {
                              gpuSrc = PackGpu.sourceGrass(d.result.rest(), d.result.vertices());
                              cx.outHandle = gpuSrc != null ? handle : 0;
                           }
                        }

                        if (gpuSrc != null) {
                           cx.src = gpuSrc;
                           GrassMeshBuilder.release(d.result.rest());
                           GrassMeshBuilder.release(data);
                        } else if (d.pack && d.result.rest() != null) {
                           cx.rest = d.result.rest();
                           cx.anim = data;
                        } else {
                           GrassMeshBuilder.release(data);
                        }

                        cx.vertices = d.result.vertices();
                        cx.minY = d.result.minY();
                        cx.maxY = d.result.maxY();
                        cx.lastAnimNanos = bent ? System.nanoTime() : 0L;
                        uploads++;
                        this.swapsSinceFrame++;
                     }
                  }
               }
            }
         }
      } else {
         if (!this.columns.isEmpty() && !cfg.enabled) {
            this.clearAll("the mod was switched off");
         }
      }
   }

   static int tierFor(double dist, int current, GrassConfig cfg) {
      for (int i = 0; i < 5; i++) {
         double th = cfg.tierBoundary(i);
         if (current >= 0) {
            th += current <= i ? 6.0 : -2.0;
         }

         if (dist <= th) {
            return i;
         }
      }

      return 5;
   }

   private static double distanceToColumn(double px, double pz, int cx, int cz) {
      double minX = cx * 16.0;
      double minZ = cz * 16.0;
      double dx = Math.max(Math.max(minX - px, 0.0), px - (minX + 16.0));
      double dz = Math.max(Math.max(minZ - pz, 0.0), pz - (minZ + 16.0));
      return Math.sqrt(dx * dx + dz * dz);
   }

   private static int neighbourMask(ClientLevel world, int cx, int cz) {
      int mask = 0;
      int bit = 0;

      for (int dz = -1; dz <= 1; dz++) {
         for (int dx = -1; dx <= 1; dx++) {
            if (dx != 0 || dz != 0) {
               if (world.hasChunk(cx + dx, cz + dz)) {
                  mask |= 1 << bit;
               }

               bit++;
            }
         }
      }

      return mask;
   }

   private void updateTuftSprite(Minecraft mc) {
      boolean ok = false;
      float u0 = 0.0F;
      float v0 = 0.0F;
      float du = 1.0F;
      float dv = 1.0F;

      try {
         Identifier id = Identifier.fromNamespaceAndPath("kjgrass", "tuft_atlas");
         TextureAtlasSprite sprite = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(id);
         if (sprite != null && id.equals(sprite.contents().name()) && sprite.contents().width() == 1024 && sprite.contents().height() == 3696) {
            ok = true;
            u0 = sprite.getU0();
            v0 = sprite.getV0();
            du = sprite.getU1() - u0;
            dv = sprite.getV1() - v0;
         }
      } catch (Throwable var10) {
         ok = false;
      }

      try {
         TextureAtlasSprite white = mc.getAtlasManager()
            .getAtlasOrThrow(AtlasIds.BLOCKS)
            .getSprite(Identifier.fromNamespaceAndPath("minecraft", "block/white_concrete"));
         if (white != null) {
            float wu = (white.getU0() + white.getU1()) * 0.5F;
            float wv = (white.getV0() + white.getV1()) * 0.5F;
            if (wu != this.whiteU || wv != this.whiteV) {
               this.whiteU = wu;
               this.whiteV = wv;
               if (this.packActive) {
                  this.markAllDirty("the white concrete sprite moved in the block atlas (shader pack mode)");
               }
            }
         }
      } catch (Throwable var11) {
      }

      if (ok) {
         this.tuftMisses = 0;
      } else if (TuftData.ready && this.tuftMisses < 3) {
         this.tuftMisses++;
         return;
      }

      this.tuftChecked = true;
      if (ok != TuftData.ready || ok && (u0 != TuftData.atlasU || v0 != TuftData.atlasV || du != TuftData.atlasDU || dv != TuftData.atlasDV)) {
         TuftData.atlasU = u0;
         TuftData.atlasV = v0;
         TuftData.atlasDU = du;
         TuftData.atlasDV = dv;
         TuftData.ready = ok;
         KJGrassClient.LOGGER.info("Tuft texture {}", ok ? "found in the block atlas" : "not found: pixel tufts use one quad per pixel");
         this.markAllDirty(ok ? "the tuft texture was found / moved in the block atlas" : "the tuft texture was not found in the block atlas");
      }
   }

   private int gaveUpCount() {
      int n = 0;

      for (GrassManager.Column c : this.columns.values()) {
         if (c.gaveUp) {
            n++;
         }
      }

      return n;
   }

   private void checkFailSafe(Minecraft mc) {
      long since = this.tickCounter - this.worldTick0;
      if (!safeMode && since >= 200L) {
         int total = 0;
         int ok = 0;
         int gave = 0;
         long oldest = this.tickCounter;

         for (GrassManager.Column c : this.columns.values()) {
            total++;
            if (c.bornTick < oldest) {
               oldest = c.bornTick;
            }

            if (c.gaveUp) {
               gave++;
            } else if (c.builtAtTick != 0L) {
               ok++;
            }
         }

         boolean majorityFailed = gave >= 4 && gave * 2 > total;
         boolean nothingBuilt = total >= 4 && ok == 0 && this.tickCounter - oldest >= 600L;
         if (majorityFailed || nothingBuilt) {
            safeMode = true;
            this.clearAll("the fail-safe switched the mod's grass off");
            KJGrassClient.LOGGER
               .warn(
                  "KJ Foliage fail-safe: the grass could not be built here (columns {}, built {}, given up {}, failures {}, last: {}). The game's own grass is shown again.",
                  new Object[]{total, ok, gave, buildFails.get(), lastBuildError}
               );
            if (mc.player != null) {
               mc.player
                  .sendSystemMessage(
                     Component.literal(
                        "KJ Foliage: the grass could not be built here, so the game's own grass is shown again. See logs/latest.log or /kjgrass status. /kjgrass retry tries again."
                     )
                  );
            }
         }
      }
   }

   public String status() {
      int withMesh = 0;
      long verts = 0L;
      int building = 0;
      int[] tierCols = new int[6];
      long[] tierVerts = new long[6];

      for (GrassManager.Column c : this.columns.values()) {
         if (c.hasMesh()) {
            withMesh++;
            verts += c.vertices;
            if (c.tier >= 0 && c.tier < tierCols.length) {
               tierCols[c.tier]++;
               tierVerts[c.tier] = tierVerts[c.tier] + c.vertices;
            }
         }

         if (c.building) {
            building++;
         }
      }

      StringBuilder lod = new StringBuilder();
      String[] names = new String[]{"LOD0", "LOD1", "LOD2", "LOD3", "LOD4", "imposter"};

      for (int i = 0; i < tierCols.length; i++) {
         lod.append(i == 0 ? "" : " ")
            .append(names[i])
            .append('=')
            .append(tierCols[i])
            .append('/')
            .append(String.format(Locale.ROOT, "%.0fMB", tierVerts[i] * 28.0 / 1048576.0));
      }

      return "tuftTexture="
         + (TuftData.ready ? (KJGrassClient.config.texMesh ? "on" : "found, switched off") : "missing (quads per pixel)")
         + " columns="
         + this.columns.size()
         + " withMesh="
         + withMesh
         + " building="
         + building
         + " vertices="
         + verts
         + " ~"
         + (verts * 28L >> 20)
         + "MB (columns/vertex MB per LOD: "
         + lod
         + ") | "
         + this.plants.status()
         + " | "
         + GrassMeshBuilder.plantStat()
         + " | buildFailed="
         + buildFails.get()
         + " gaveUp="
         + this.gaveUpCount()
         + " last="
         + lastBuildError
         + " failSafe="
         + (safeMode ? "ON (the game's own grass is shown; /kjgrass retry)" : "off")
         + " | shockWaves="
         + (KJGrassClient.impact != null ? KJGrassClient.impact.liveCount() : 0)
         + " | wind="
         + (
            KJGrassClient.config.windOn
               ? (PlantSet.moving() ? "on" : "on (not active)")
               : (PlantSet.staticGrass() ? "off (the pack's grass is drawn without wind, with levels of detail)" : "off")
         )
         + " | packGrass="
         + (
            KJGrassClient.config.packGrass
               ? "shown"
               : (PlantSet.grassHidden() ? (PlantSet.grassHideWorks() ? "hidden" : "hide NOT working (mixin not active)") : "not hidden (mod off)")
         )
         + " coverFern="
         + PlantSet.coverStates()
         + "/hits "
         + PlantSet.coverHits()
         + " windfall="
         + WindfallBridge.state
         + " livingWind="
         + LivingWindBridge.state
         + " packTint="
         + PackTint.state()
         + " irisShaderPack="
         + irisShaderPackInUse()
         + (this.suspended ? " (the mod rests while a shader pack is on: " + PackBridge.state + ")" : "")
         + (
            this.packActive
               ? " mode=shaderpack(wind + trample on the "
                  + (
                     PackGpu.active()
                        ? "GPU: gpuColumns="
                           + this.gpuColumns
                           + " plantGpuColumns="
                           + this.plants.gpuColumns
                           + " passes="
                           + PackGpu.passes
                           + " glErrors="
                           + PackGpu.glErrors
                        : "CPU"
                  )
                  + ") gpuWind="
                  + (PackGpu.wanted ? "wanted" : "off")
                  + " ("
                  + PackGpu.state
                  + ") windColumns="
                  + this.windColumns
                  + " windUpdates/s="
                  + this.windUpdatesPerSec
                  + " windWaiting="
                  + this.windWaiting
                  + " windJob="
                  + this.lastWindJobMicros
                  + "us windThreads="
                  + WIND_THREADS
                  + " bridge="
                  + PackBridge.state
                  + String.format(
                     Locale.ROOT,
                     " | blink check (last second): columnsInRestPoseDrawn max/frame=%d frames=%d, windUpload ms/frame avg=%.2f max=%.2f, longest gap between frames=%.1fms, windPace x%.2f (1 = as fast as asked), wind frame delay %.0fms",
                     this.unbentMaxPerSec,
                     this.unbentFramesPerSec,
                     this.uploadAvgMs,
                     this.uploadMaxMs,
                     this.gapMaxMs,
                     this.windScale,
                     this.latencyEma * 1000.0
                  )
               : ""
         )
         + " rebuildAll="
         + fullRebuilds
         + (lastFullRebuildWhy.isEmpty() ? "" : " (last: " + lastFullRebuildWhy + ")")
         + " hooks: prepares/s="
         + this.preparesPerSec
         + " draws/s="
         + this.drawsPerSec
         + " maxDrawsPerPrepare="
         + this.maxDrawsPerPrepare
         + " skipped(warmup="
         + this.skipWarm
         + " modeSwitch="
         + this.skipMode
         + " nothingVisible="
         + this.skipEmpty
         + ") drawWithoutFrame="
         + this.drawWithoutFrame
         + " drawIn="
         + (KJGrassClient.mainHookActive() ? "main-pass(after opaque terrain)" : "own-pass(after main pass; mixin or event not active)")
         + " lastDraw="
         + this.lastDrawInfo
         + (this.renderError.isEmpty() ? "" : " | LAST RENDER ERROR: " + this.renderError);
   }

   public static boolean irisShaderPackInUse() {
      try {
         if (!irisApiTried) {
            irisApiTried = true;
            Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            irisGetInstance = c.getMethod("getInstance");
            irisInUse = c.getMethod("isShaderPackInUse");
         }

         return irisGetInstance != null && irisInUse != null ? (Boolean)irisInUse.invoke(irisGetInstance.invoke(null)) : false;
      } catch (Throwable var1) {
         irisGetInstance = null;
         return false;
      }
   }

   public void prepare(CameraRenderState camState) {
      FrameLoad.frame();
      this.frameReady = false;
      this.plantsReady = false;
      this.packFrameReady = false;
      long statNow = System.nanoTime();
      if (statNow - this.statWindow >= 1000000000L) {
         this.preparesPerSec = this.prepareCount;
         this.drawsPerSec = this.drawCount;
         this.prepareCount = 0;
         this.drawCount = 0;
         this.statWindow = statNow;
      }

      this.prepareCount++;
      this.maxDrawsPerPrepare = Math.max(this.maxDrawsPerPrepare, this.drawsSincePrepare);
      this.drawsSincePrepare = 0;
      GrassConfig cfg = KJGrassClient.config;
      Minecraft mc = Minecraft.getInstance();
      if (cfg.enabled && mc.level != null && !this.suspended && !safeMode && camState != null) {
         KJGrassClient.impact.update(mc, camState.pos);
         if (this.packActive != irisShaderPackInUse()) {
            this.skipMode++;
         } else if (this.packActive) {
            this.preparePack(mc, cfg, camState);
         } else {
            boolean grassDraw = !this.columns.isEmpty();
            boolean plantDraw = this.plants.wantsDraw();
            if (grassDraw || plantDraw) {
               Vec3 cam = camState.pos;
               this.frame.cam = cam;
               this.frame.frustum = camState.cullFrustum;
               this.frame.view.set(camState.viewRotationMatrix);
               this.frame.proj.set(camState.projectionMatrix);
               this.updateLook(camState);
               float tickDelta = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               float seconds = this.updateWind(mc, cfg, tickDelta);
               WindfallBridge.update(mc, cfg, tickDelta);
               this.frame.seconds = seconds;
               this.frame.windStrength = this.windStrengthNow;
               this.frame.wet = this.wetNow;
               this.frame.lookX = this.lookX;
               this.frame.lookZ = this.lookZ;
               List<GrassManager.Column> visible = (List<GrassManager.Column>)(grassDraw
                  ? this.collectVisible(cam, this.frame.frustum, cfg)
                  : new ArrayList<>());
               this.noteVisible(visible.size(), "own shader");
               int plantColumns = 0;
               if (plantDraw) {
                  try {
                     plantColumns = this.plants.prepareColumns(this.frame, cfg);
                  } catch (Throwable var24) {
                     this.notePlantError("plants prepare", var24);
                     plantColumns = 0;
                  }
               }

               int entries = 2 + visible.size() + plantColumns;
               this.ubo.begin(entries);
               ByteBuffer b = this.ubo.data();
               this.frame.view.get(0, b);
               this.frame.proj.get(64, b);
               putVec4(b, 128, seconds, Bench.windOff() ? 0.0F : this.windStrengthNow, cfg.windFlag(), 1.0F);
               putVec4(b, 144, TuftData.atlasU, TuftData.atlasV, TuftData.atlasDU, TuftData.atlasDV);
               putVec4(b, 160, this.wetNow, cfg.lean, this.lookX, this.lookZ);
               putVec4(b, 176, cfg.tierBoundary(0), cfg.tierBoundary(1), cfg.tierBoundary(2), cfg.tierBoundary(3));
               putVec4(b, 192, cfg.tierBoundary(4), cfg.fadeStart(), cfg.fadeEnd(), cfg.lodFlag());

               for (int i = 0; i < WindfallBridge.NAMES.length; i++) {
                  float[] w = WindfallBridge.U;
                  putVec4(b, 208 + i * 16, w[i * 4], w[i * 4 + 1], w[i * 4 + 2], w[i * 4 + 3]);
               }

               for (int i = 0; i < 6; i++) {
                  float[] w = ImpactField.U;
                  putVec4(b, 320 + i * 16, w[i * 4], w[i * 4 + 1], w[i * 4 + 2], w[i * 4 + 3]);
               }

               int maxIndices = 0;

               for (int i = 0; i < visible.size(); i++) {
                  GrassManager.Column c = visible.get(i);
                  double ox = c.cx * 16.0;
                  double oz = c.cz * 16.0;
                  int at = (2 + i) * 256;
                  putVec4(b, at, WindfallBridge.wrapNearX(ox), 0.0F, WindfallBridge.wrapNearZ(oz), 0.0F);
                  putVec4(b, at + 16, (float)(ox - cam.x), (float)(0.0 - cam.y), (float)(oz - cam.z), 0.0F);
                  maxIndices = Math.max(maxIndices, c.vertices / 4 * 6);
               }

               this.plantEntryBase = 2 + visible.size();
               if (plantColumns > 0) {
                  try {
                     maxIndices = Math.max(maxIndices, this.plants.writeColumns(b, this.plantEntryBase, this.frame, cfg));
                  } catch (Throwable var23) {
                     this.notePlantError("plants write", var23);
                     plantColumns = 0;
                  }
               }

               this.ubo.commit();
               this.trailView = KJGrassClient.trail.prepare();
               this.atlasView = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getTextureView();
               this.lightView = mc.gameRenderer.lightmap();
               this.plants.prepareGpu(mc, cfg);
               AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
               this.indexCount = Math.max(6, maxIndices);
               this.indexBuffer = indices.getBuffer(this.indexCount);
               this.indexType = indices.type();
               this.drawGrass = new ArrayList<>(visible);
               this.plantsReady = plantColumns > 0;
               this.frameReady = true;
            }
         }
      }
   }

   public boolean hasFrame() {
      return this.frameReady || this.packFrameReady;
   }

   private boolean warmUpTransforms() {
      Object ubo = RenderSystem.getDynamicUniforms();
      if (ubo != this.warmedTransforms) {
         this.warmedTransforms = ubo;
         this.warmFramesLeft = 3;
      }

      if (this.warmFramesLeft <= 0) {
         return false;
      } else {
         Matrix4f m = new Matrix4f();
         Vector4f white = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);

         for (int i = 0; i < 2100; i++) {
            RenderSystem.getDynamicUniforms().writeTransform(m, white, new Vector3f(i, 0.0F, 0.0F), m);
         }

         if (--this.warmFramesLeft == 0) {
            KJGrassClient.LOGGER.info("KJ Foliage: the Dynamic Transforms buffer of the game was grown in {} frames (the shader pack mode starts now)", 3);
         }

         return true;
      }
   }

   private void preparePack(Minecraft mc, GrassConfig cfg, CameraRenderState camState) {
      if (this.warmUpTransforms()) {
         this.skipWarm++;
         this.recordFrame(1, 0, 0);
      } else {
         long t = System.nanoTime();
         if (this.lastPrepareNanos != 0L) {
            this.winGapMax = Math.max(this.winGapMax, t - this.lastPrepareNanos);
            this.lastGapMs = (float)(t - this.lastPrepareNanos) / 1000000.0F;
         }

         this.lastPrepareNanos = t;
         this.frameUnbent = 0;
         boolean plantDraw = this.plants.wantsDraw();
         if (!this.columns.isEmpty() || plantDraw) {
            Vec3 cam = camState.pos;
            List<GrassManager.Column> visible = (List<GrassManager.Column>)(this.columns.isEmpty()
               ? new ArrayList<>()
               : this.collectVisible(cam, camState.cullFrustum, cfg));
            this.noteVisible(visible.size(), "shader pack");
            this.visThisFrame = visible.size();
            if (visible.isEmpty() && !plantDraw) {
               this.skipEmpty++;
               this.recordFrame(2, 0, 0);
            } else {
               float tickDelta = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               float seconds = this.updateWind(mc, cfg, tickDelta);
               WindfallBridge.update(mc, cfg, tickDelta);
               this.lastPackCam = cam;
               this.lastPackSeconds = seconds;
               this.gpuColumns = 0;
               if (PackGpu.ensure()) {
                  this.updateLook(camState);
                  this.gpuWind(visible, cfg, cam, seconds);
               }

               this.checkGpuFailure();
               this.animatePack(visible, cfg, cam, seconds);
               this.packSlices.clear();
               Matrix4f view = new Matrix4f(camState.viewRotationMatrix);
               Vector4f white = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
               int maxIndices = 0;

               for (GrassManager.Column c : visible) {
                  Vector3f off = new Vector3f((float)(c.cx * 16.0 - cam.x), (float)(0.0 - cam.y), (float)(c.cz * 16.0 - cam.z));
                  this.packSlices.add(RenderSystem.getDynamicUniforms().writeTransform(view, white, off, new Matrix4f()));
                  maxIndices = Math.max(maxIndices, c.vertices / 4 * 6);
               }

               if (plantDraw) {
                  maxIndices = Math.max(maxIndices, this.plants.preparePack(cam, camState.cullFrustum, view, cfg, this, seconds));
               }

               if (visible.isEmpty() && this.plants.packColumns() == 0) {
                  this.recordFrame(2, 0, 0);
               } else {
                  this.atlasView = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getTextureView();
                  this.lightView = mc.gameRenderer.lightmap();
                  AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
                  this.indexCount = Math.max(6, maxIndices);
                  this.indexBuffer = indices.getBuffer(this.indexCount);
                  this.indexType = indices.type();
                  this.packDraw = new ArrayList<>(visible);
                  this.packFrameReady = true;
                  this.recordFrame(0, this.packDraw.size(), this.plants.packColumns());
                  this.winFrames++;
                  this.winUnbentMax = Math.max(this.winUnbentMax, this.frameUnbent);
                  if (this.frameUnbent > 0) {
                     this.winUnbentFrames++;
                  }

                  long nowStat = System.nanoTime();
                  if (nowStat - this.statNanos >= 1000000000L) {
                     this.statNanos = nowStat;
                     this.unbentMaxPerSec = this.winUnbentMax;
                     this.unbentFramesPerSec = this.winUnbentFrames;
                     this.uploadAvgMs = this.winFrames > 0 ? (float)this.winUploadNanos / 1000000.0F / this.winFrames : 0.0F;
                     this.uploadMaxMs = (float)this.winUploadMax / 1000000.0F;
                     this.gapMaxMs = (float)this.winGapMax / 1000000.0F;
                     this.winUnbentMax = 0;
                     this.winUnbentFrames = 0;
                     this.winUploadNanos = 0L;
                     this.winUploadMax = 0L;
                     this.winFrames = 0;
                     this.winGapMax = 0L;
                  }
               }
            }
         }
      }
   }

   private void gpuWind(List<GrassManager.Column> visible, GrassConfig cfg, Vec3 cam, float seconds) {
      this.gpuTrailView = null;
      if (PackGpu.active() && KJGrassClient.trail != null) {
         this.gpuTrailView = KJGrassClient.trail.prepare();
         int ready = 0;

         for (GrassManager.Column c : visible) {
            if (c.src != null) {
               ready++;
            }
         }

         if (ready > 0
            && PackGpu.begin(false, cfg, seconds, this.windStrengthNow, this.wetNow, this.lookX, this.lookZ, this.whiteU, this.whiteV, this.gpuTrailView)) {
            try {
               double reach = 3136.0;

               for (GrassManager.Column cx : visible) {
                  if (cx.src != null) {
                     double dx = cx.cx * 16.0 + 8.0 - cam.x;
                     double dz = cx.cz * 16.0 + 8.0 - cam.z;
                     if (!cx.gpuBent || !(dx * dx + dz * dz > 3136.0)) {
                        PackGpu.run(
                           cx.src,
                           cx.outHandle,
                           WindfallBridge.wrapNearX(cx.cx * 16.0),
                           WindfallBridge.wrapNearZ(cx.cz * 16.0),
                           (float)(cx.cx * 16.0 - cam.x),
                           (float)(0.0 - cam.y),
                           (float)(cx.cz * 16.0 - cam.z)
                        );
                        cx.gpuBent = true;
                        cx.lastAnimNanos = System.nanoTime();
                        this.gpuColumns++;
                     }
                  }
               }
            } finally {
               PackGpu.end();
            }
         }
      }
   }

   GpuTextureView gpuTrailView() {
      return this.gpuTrailView;
   }

   float wetNow() {
      return this.wetNow;
   }

   float lookX() {
      return this.lookX;
   }

   float lookZ() {
      return this.lookZ;
   }

   private void checkGpuFailure() {
      if (PackGpu.failed && !this.gpuFailureHandled) {
         this.gpuFailureHandled = true;
         this.clearAll("the GPU wind switched itself off: " + PackGpu.state);
      } else if (!PackGpu.failed) {
         this.gpuFailureHandled = false;
      }
   }

   void setGpuWind(boolean on) {
      PackGpu.wanted = on;
      PackGpu.failed = false;
      this.gpuFailureHandled = false;
      if (this.packActive) {
         this.clearAll("the wind of the shader pack mode was switched to " + (on ? "the GPU" : "the CPU"));
      }
   }

   private PackWind.Params windParams(GrassManager.Column c, GrassConfig cfg, Vec3 cam, float seconds, byte[] trail, float[] imp) {
      float[] w = WindfallBridge.U;
      return new PackWind.Params(
         seconds,
         this.windStrengthNow,
         cfg.lean,
         w[0],
         w[1],
         w[2] > 0.1F,
         w[24],
         w[25],
         WindfallBridge.wrapNearX(c.cx * 16.0),
         WindfallBridge.wrapNearZ(c.cz * 16.0),
         (float)(c.cx * 16.0 - cam.x),
         (float)(c.cz * 16.0 - cam.z),
         52.0F,
         trail,
         cfg.curlAmount(),
         cfg.leanScatter(),
         imp
      );
   }

   private void animatePack(List<GrassManager.Column> visible, GrassConfig cfg, Vec3 cam, float seconds) {
      long now = System.nanoTime();
      if (now - this.windUploadWindow >= 1000000000L) {
         this.windUpdatesPerSec = this.windUploadCount;
         this.windUploadCount = 0;
         this.windUploadWindow = now;
      }

      this.windCand.clear();
      this.finishedScratch.clear();
      int active = 0;
      byte[] trail = null;
      boolean trailRead = false;
      GrassManager.PackSnap prevSnap = this.packSnap;
      long uploadNanos = 0L;
      int deferred = 0;

      for (GrassManager.Column c : visible) {
         if (c.vb != null && c.rest != null) {
            double dx = c.cx * 16.0 + 8.0 - cam.x;
            double dz = c.cz * 16.0 + 8.0 - cam.z;
            double d2 = dx * dx + dz * dz;
            if (c.animJob != null) {
               if (!c.animJob.isDone()) {
                  continue;
               }

               if (c.animJobBuf == c.anim) {
                  this.finishedScratch.add(c);
                  continue;
               }

               c.animJob = null;
               c.animJobBuf = null;
               c.lastAnimNanos = now;
            }

            if (!(d2 > 3136.0)) {
               active++;
               if (c.lastAnimNanos == 0L) {
                  this.frameUnbent++;
               }

               long minGap = this.windGap(d2 < 784.0 ? 0 : (d2 < 1936.0 ? 1 : 2));
               long idle = now - c.lastAnimNanos;
               if (idle >= minGap) {
                  c.windPri = (float)((double)idle / minGap);
                  this.windCand.add(c);
               }
            }
         }
      }

      if (!this.finishedScratch.isEmpty()) {
         this.finishedScratch.sort((x, y) -> Long.compare(x.lastAnimNanos, y.lastAnimNanos));
         long budgetNear = 3145728L;
         long budgetFar = 1572864L;
         long timeCap = 2500000L;
         int written = 0;

         for (GrassManager.Column cx : this.finishedScratch) {
            double dxx = cx.cx * 16.0 + 8.0 - cam.x;
            double dzx = cx.cz * 16.0 + 8.0 - cam.z;
            boolean near = dxx * dxx + dzx * dzx < 784.0;
            long bytes = (long)cx.vertices * KjGpu.PACK_STRIDE;
            if ((near ? budgetNear > 0L : budgetFar > 0L) && (written <= 0 || uploadNanos <= 2500000L)) {
               long u0 = System.nanoTime();

               try {
                  ByteBuffer v = cx.anim.duplicate();
                  v.clear().limit(cx.vertices * KjGpu.PACK_STRIDE);
                  RenderSystem.getDevice().createCommandEncoder().writeToBuffer(cx.vb.slice(0L, bytes), v);
               } catch (Throwable var34) {
                  this.noteRenderError("pack wind upload: " + var34);
               }

               long u1 = System.nanoTime();
               uploadNanos += u1 - u0;
               written++;
               this.uploadsThisFrame++;
               this.windUploadCount++;
               if (near) {
                  budgetNear -= bytes;
               } else {
                  budgetFar -= bytes;
               }

               this.noteLatency(cx.jobStart, u1);
               cx.animJob = null;
               cx.animJobBuf = null;
               cx.lastAnimNanos = now;
            } else {
               deferred++;
            }
         }
      }

      this.windColumns = active;
      int waiting = 0;
      if (!this.windCand.isEmpty()) {
         this.windCand.sort((a, b) -> Float.compare(b.windPri, a.windPri));
         float jobSecs = this.jobSeconds(seconds);
         float[] impJob = this.impactForJob();

         for (GrassManager.Column cxx : this.windCand) {
            if (this.windJobs.get() > WIND_THREADS) {
               waiting++;
            } else {
               if (!trailRead) {
                  trailRead = true;
                  trail = cfg.trample && KJGrassClient.trail != null ? KJGrassClient.trail.copyPixels() : null;
               }

               PackWind.Params params = this.windParams(cxx, cfg, cam, jobSecs, trail, impJob);
               ByteBuffer rest = cxx.rest;
               ByteBuffer anim = cxx.anim;
               int n = cxx.vertices;
               cxx.animJobBuf = anim;
               cxx.jobStart = now;
               this.windJobs.incrementAndGet();
               cxx.animJob = this.windPool.submit(() -> {
                  long t0 = System.nanoTime();

                  try {
                     PackWind.animate(rest, anim, n, params);
                  } finally {
                     this.windJobs.decrementAndGet();
                  }

                  this.lastWindJobMicros = (System.nanoTime() - t0) / 1000L;
               });
            }
         }

         this.windCand.clear();
      }

      this.windWaiting = waiting;
      if (waiting + deferred + this.plantBacklog > 0) {
         this.windScale = Math.min(4.0F, this.windScale * 1.004F);
      } else {
         this.windScale = Math.max(1.0F, this.windScale * 0.9985F);
      }

      this.winUploadNanos += uploadNanos;
      this.winUploadMax = Math.max(this.winUploadMax, uploadNanos);
      this.uploadMsThisFrame += (float)uploadNanos / 1000000.0F;
      float[] sw = WindfallBridge.U;
      this.packSnap = new GrassManager.PackSnap(
         cam.x,
         cam.z,
         seconds,
         this.windStrengthNow,
         cfg.lean,
         sw[0],
         sw[1],
         sw[2] > 0.1F,
         sw[24],
         sw[25],
         cfg.curlAmount(),
         cfg.leanScatter(),
         trailRead ? trail : (prevSnap != null ? prevSnap.trail() : null),
         ImpactField.snapshot(0.0F),
         now
      );
   }

   private void bindIndices(RenderPass pass) {
      AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
      this.indexBuffer = indices.getBuffer(this.indexCount);
      this.indexType = indices.type();
      pass.setIndexBuffer(this.indexBuffer, this.indexType);
   }

   private void drawPack(RenderPass pass) {
      RenderSystem.bindDefaultUniforms(pass);
      GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
      GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
      pass.setUniform("Sampler0", this.atlasView, nearest);
      pass.setUniform("Sampler2", this.lightView, linear);
      this.bindIndices(pass);
      pass.setPipeline(RenderSystem.getCompiledPipeline(KjGpu.packGrass()));
      int drawn = 0;

      for (int i = 0; i < this.packDraw.size(); i++) {
         GrassManager.Column c = this.packDraw.get(i);
         if (c.vb != null) {
            pass.setUniform("DynamicTransforms", this.packSlices.get(i));
            pass.setVertexBuffer(0, c.vb.slice());
            pass.drawIndexed(c.vertices / 4 * 6, 1, 0, 0, 0);
            drawn++;
         }
      }

      int plantsDrawn = this.plants.drawPack(pass);
      this.lastDrawInfo = "packGrassColumns=" + drawn + " packPlantColumns=" + plantsDrawn;
   }

   private void notePlantError(String what, Throwable t) {
      this.renderError = what + ": " + t;
      if (PLANT_ERRORS.incrementAndGet() <= 5) {
         KJGrassClient.LOGGER.error("KJ Foliage: {} failed (the plants are skipped this frame, the grass is drawn)", what, t);
      }
   }

   void noteRenderError(String what) {
      this.renderError = what;
      this.frameReady = false;
      this.packFrameReady = false;
   }

   private static void putVec4(ByteBuffer b, int at, float x, float y, float z, float w) {
      b.putFloat(at, x).putFloat(at + 4, y).putFloat(at + 8, z).putFloat(at + 12, w);
   }

   public void draw(RenderPass pass) {
      this.drawCount++;
      this.drawsSincePrepare++;
      if (this.packFrameReady) {
         this.drawPack(pass);
      } else if (!this.frameReady) {
         this.drawWithoutFrame++;
      } else {
         RenderSystem.bindDefaultUniforms(pass);
         GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
         GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
         pass.setUniform("Sampler0", this.atlasView, nearest);
         pass.setUniform("Sampler1", this.trailView, linear);
         pass.setUniform("Sampler2", this.lightView, linear);
         pass.setUniform("KjFrame", this.ubo.slice(0, 416));
         this.bindIndices(pass);
         int drawn = 0;
         long drawnVerts = 0L;
         if (!this.drawGrass.isEmpty()) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(KjGpu.grass()));

            for (int i = 0; i < this.drawGrass.size(); i++) {
               GrassManager.Column c = this.drawGrass.get(i);
               if (c.vb != null && (!Bench.running() || !Bench.skip(c.tier))) {
                  pass.setUniform("KjColumn", this.ubo.slice(2 + i, 32));
                  pass.setVertexBuffer(0, c.vb.slice());
                  pass.drawIndexed(c.vertices / 4 * 6, 1, 0, 0, 0);
                  drawn++;
                  drawnVerts += c.vertices;
               }
            }
         }

         int plantDrawn = 0;
         if (this.plantsReady) {
            try {
               plantDrawn = this.plants.draw(pass, this.ubo, this.plantEntryBase);
            } catch (Throwable var9) {
               this.notePlantError("plants draw", var9);
            }
         }

         this.lastDrawInfo = "grassColumns=" + drawn + " grassVertices=" + drawnVerts + " plantColumns=" + plantDrawn;
         Bench.noteDraw(drawn, drawnVerts);
      }
   }

   private void updateLook(CameraRenderState camera) {
      double yaw = Math.toRadians(camera.yRot);
      double pitch = Math.toRadians(camera.xRot);
      this.lookX = (float)(-Math.sin(yaw) * Math.cos(pitch));
      this.lookZ = (float)(Math.cos(yaw) * Math.cos(pitch));
   }

   private double effDist(double dx, double dz) {
      double d = Math.sqrt(dx * dx + dz * dz);
      double ll = Math.sqrt((double)this.lookX * this.lookX + (double)this.lookZ * this.lookZ);
      if (!(d <= 3.0) && !(ll <= 0.05)) {
         double cos = (dx * this.lookX + dz * this.lookZ) / (d * ll);
         double g = Math.max(0.0, Math.min(1.0, (0.47 - cos) / 0.64));
         g *= Math.max(0.0, Math.min(1.0, (64.0 - d) / 32.0));
         return d * (1.0 + 0.5 * ll * g);
      } else {
         return d;
      }
   }

   private double minEffDist(double ox, double oz, Vec3 cam) {
      double x0 = ox - cam.x;
      double z0 = oz - cam.z;
      double px = x0 > 0.0 ? x0 : (x0 + 16.0 < 0.0 ? x0 + 16.0 : 0.0);
      double pz = z0 > 0.0 ? z0 : (z0 + 16.0 < 0.0 ? z0 + 16.0 : 0.0);
      double best = this.effDist(px, pz);
      best = Math.min(best, this.effDist(x0, z0));
      best = Math.min(best, this.effDist(x0 + 16.0, z0));
      best = Math.min(best, this.effDist(x0, z0 + 16.0));
      return Math.min(best, this.effDist(x0 + 16.0, z0 + 16.0));
   }

   private void noteVisible(int n, String mode) {
      if (this.lastVisible >= 24 && n * 3 < this.lastVisible && this.dipLogs < 30) {
         this.dipLogs++;
         int withMesh = 0;
         int building = 0;

         for (GrassManager.Column c : this.columns.values()) {
            if (c.vb != null) {
               withMesh++;
            }

            if (c.building) {
               building++;
            }
         }

         KJGrassClient.LOGGER
            .info(
               "KJ Foliage: the visible grass columns fell from {} to {} in one frame ({}; columns={}, with a mesh={}, being built={}, tick {})",
               new Object[]{this.lastVisible, n, mode, this.columns.size(), withMesh, building, this.tickCounter}
            );
      }

      this.lastVisible = n;
   }

   private List<GrassManager.Column> collectVisible(Vec3 cam, Frustum frustum, GrassConfig cfg) {
      List<GrassManager.Column> out = this.visibleScratch;
      out.clear();
      double farEff = cfg.fadeEnd() + 2.5;

      for (GrassManager.Column c : this.columns.values()) {
         if (c.vb != null) {
            double ox = c.cx * 16.0;
            double oz = c.cz * 16.0;
            c.minEff = this.minEffDist(ox, oz, cam);
            if (!(c.minEff > farEff) && (frustum == null || frustum.isVisible(new AABB(ox - 2.5, c.minY - 1, oz - 2.5, ox + 18.5, c.maxY + 2, oz + 18.5)))) {
               double dx = ox + 8.0 - cam.x;
               double dz = oz + 8.0 - cam.z;
               c.camDist2 = dx * dx + dz * dz;
               out.add(c);
            }
         }
      }

      out.sort((a, b) -> Double.compare(a.camDist2, b.camDist2));
      return out;
   }

   boolean windRunning() {
      return this.lastWindNanos != 0L;
   }

   double[] windAt(double x, double z) {
      double t = this.windPhase * 0.28;
      double hd = Math.toRadians(WindfallBridge.headingDeg(KJGrassClient.config));
      double wx = Math.sin(hd);
      double wz = -Math.cos(hd);
      double xw = WindfallBridge.nearX(x);
      double zw = WindfallBridge.nearZ(z);
      double across = xw * -wz + zw * wx + WindfallBridge.U[25];
      double along = xw * wx + zw * wz + WindfallBridge.U[24];
      double rr = along + 12.0 * Math.sin(across * 0.014 + 0.9) + 4.0 * Math.sin(across * 0.031 - 1.3);
      double wp = 1.1 * Math.sin(across * 0.05 + along * 0.022 + t * 0.22 + 1.2 * Math.sin(along * 0.035 - across * 0.018 + t * 0.15))
         + 0.45 * Math.sin(across * 0.08 - along * 0.04 - t * 0.33);
      double g1 = Math.sin(rr * 0.43 - t * 10.8 + wp);
      double g3 = Math.sin(rr * 0.29 - t * 6.6 - 0.6 * wp);
      double gust = 0.5 + 0.5 * Math.sin((0.65 * g1 + 0.35 * g3) * 1.7);
      double env = 0.5 + 0.5 * Math.sin(t * 0.37 + along * 0.018 + 2.0 * Math.sin(t * 0.11 + across * 0.012));
      double env2 = 0.5 + 0.5 * Math.sin(t * 0.83 - along * 0.04 + 1.3 * Math.sin(across * 0.03 + t * 0.29));
      double pat = 0.5 + 0.5 * Math.sin(across * 0.075 + along * 0.034 - t * 0.45 + 1.3 * Math.sin(across * 0.031 - along * 0.02 + t * 0.17));
      double zA = Math.sin(across * 0.046 + 1.5 * Math.sin(along * 0.011 + t * 0.07 + across * 0.009) + t * 0.11 + 0.6);
      double zB = Math.sin(across * 0.081 + along * 0.019 - t * 0.14 + 1.2 * Math.sin(along * 0.027 - across * 0.021 + t * 0.09) + 2.3);
      double zC = Math.sin(across * 0.021 - along * 0.012 + t * 0.05 + 1.0 * Math.sin(across * 0.034 + along * 0.016 + 4.0));
      double zk = Math.min(1.0, Math.max(0.0, (0.5 + 0.5 * (0.45 * zA + 0.3 * zB + 0.25 * zC) - 0.12) / 0.76));
      double zone = 0.3 + 1.45 * zk * zk * (3.0 - 2.0 * zk);
      gust = gust * (0.55 + 0.75 * env * (0.55 + 0.45 * env2)) * (0.85 + 0.3 * pat) * zone;
      gust = 0.16 + 0.84 * gust;
      double stU = across + 3.5 * Math.sin(along * 0.22 + t * 0.9) + 1.8 * Math.sin(along * 0.47 - t * 1.7 + across * 0.05);
      double stV = along * 0.055 - t * 0.8;
      double stK = 0.46 * Math.sin(stU * 0.62 + 1.7 * Math.sin(stV * 0.9 + 1.3))
         + 0.32 * Math.sin(stU * 1.07 + 2.3 + 1.9 * Math.sin(stV * 0.6 + 4.0))
         + 0.22 * Math.sin(stU * 1.83 + 5.1 + 1.2 * Math.sin(stV * 1.3 + 0.7));
      gust = Math.min(1.3, Math.max(0.0, gust * (1.0 + 0.26 * stK)));
      gust = Math.min(1.0, gust);
      return new double[]{wx, wz, gust, this.windStrengthNow};
   }

   private static float dayFactor(long dayTime) {
      float t = (float)(dayTime % 24000L);

      for (int i = 0; i < DAY_T.length - 1; i++) {
         if (t <= DAY_T[i + 1]) {
            float k = (t - DAY_T[i]) / (DAY_T[i + 1] - DAY_T[i]);
            k = k * k * (3.0F - 2.0F * k);
            return DAY_F[i] + (DAY_F[i + 1] - DAY_F[i]) * k;
         }
      }

      return DAY_F[DAY_F.length - 1];
   }

   private float updateWind(Minecraft mc, GrassConfig cfg, float tickDelta) {
      long now = System.nanoTime();
      double dt = this.lastWindNanos == 0L ? 0.0 : Math.min(0.1, (now - this.lastWindNanos) * 1.0E-9);
      this.lastWindNanos = now;
      if (mc.isPaused()) {
         dt = 0.0;
      }

      float targetStrength = 1.0F;
      float targetSpeed = 1.0F;
      if (cfg.weatherWind && mc.level != null && mc.level.dimensionType().hasSkyLight()) {
         float rain = mc.level.getRainLevel(tickDelta);
         float thunder = mc.level.getThunderLevel(tickDelta);
         float time = dayFactor(mc.level.getOverworldClockTime());
         targetStrength = time * (0.9F + 0.8F * rain) * (1.0F + 0.4F * thunder);
         targetSpeed = (0.95F + 0.45F * rain) * (1.0F + 0.25F * thunder);
         this.climateState = String.format("time x%.2f rain %.2f storm %.2f", time, rain, thunder);
      } else {
         this.climateState = "off";
      }

      float rainNow = 0.0F;
      if (mc.level != null && mc.level.dimensionType().hasSkyLight()) {
         rainNow = mc.level.getRainLevel(tickDelta);
      }

      this.wetNow = this.wetNow + (rainNow - this.wetNow) * (float)Math.min(1.0, dt * (rainNow > this.wetNow ? 0.35 : 0.014));
      if (!cfg.wetGrass) {
         this.wetNow = 0.0F;
      }

      float k = (float)Math.min(1.0, dt * 0.6);
      this.envStrength = this.envStrength + (targetStrength - this.envStrength) * k;
      this.envSpeed = this.envSpeed + (targetSpeed - this.envSpeed) * k;
      this.windStrengthNow = cfg.windOn ? cfg.windStrength * 1.25F * this.envStrength : 0.0F;
      if (dt <= 0.0) {
         this.windDt = 0.0;
      } else {
         this.windDt = this.windDt <= 0.0 ? dt : this.windDt + (dt - this.windDt) * 0.12;
      }

      this.windRateNow = (float)(cfg.windSpeed * this.envSpeed * 1.7249999999999999);
      this.windPhase = this.windPhase + this.windDt * cfg.windSpeed * this.envSpeed * 1.7249999999999999;
      return (float)this.windPhase;
   }

   public void close() {
      this.clearAll("closing");
      this.ubo.close();
      this.plants.close();
   }

   private static final class Column {
      final int cx;
      final int cz;
      int tier = -1;
      int neighbourMask = 0;
      boolean building = false;
      int fails = 0;
      boolean gaveUp = false;
      long gaveKey = 0L;
      boolean dirty = false;
      boolean settled = false;
      boolean removed = false;
      long builtAtTick = 0L;
      long bornTick = 0L;
      GpuBuffer vb;
      int minY;
      int maxY;
      int vertices;
      double camDist2;
      double minEff;
      ByteBuffer rest;
      ByteBuffer anim;
      Future<?> animJob;
      ByteBuffer animJobBuf;
      long lastAnimNanos;
      long jobStart;
      float windPri;
      PackGpu.Src src;
      int outHandle;
      boolean gpuBent;

      Column(int cx, int cz) {
         this.cx = cx;
         this.cz = cz;
      }

      boolean hasMesh() {
         return this.vb != null;
      }

      void freeMesh() {
         if (this.vb != null) {
            this.vb.close();
            this.vb = null;
         }

         this.animJob = null;
         this.animJobBuf = null;
         this.rest = null;
         this.anim = null;
         if (this.src != null) {
            this.src.close();
            this.src = null;
         }

         this.outHandle = 0;
         this.gpuBent = false;
      }
   }

   private record Done(GrassManager.Column column, int tier, int mask, GrassMeshBuilder.Result result, boolean failed, boolean pack, boolean bent) {
   }

   static final class Frame {
      final Matrix4f view = new Matrix4f();
      final Matrix4f proj = new Matrix4f();
      Vec3 cam = Vec3.ZERO;
      Frustum frustum;
      float seconds;
      float windStrength;
      float wet;
      float lookX;
      float lookZ;
   }

   record PackSnap(
      double camX,
      double camZ,
      float seconds,
      float strength,
      float lean,
      float wdx,
      float wdz,
      boolean dirGiven,
      float kAlong,
      float kAcross,
      float curl,
      float scatter,
      byte[] trail,
      float[] imp,
      long nanos
   ) {
   }
}
