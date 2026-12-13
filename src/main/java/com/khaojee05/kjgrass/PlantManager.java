package com.khaojee05.kjgrass;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

final class PlantManager {
   private static final double ANIM_MID = 112.0;
   private final Map<Long, PlantManager.Col> columns = new HashMap<>();
   private final ConcurrentLinkedQueue<PlantManager.Done> done = new ConcurrentLinkedQueue<>();
   private final Set<Long> dirtyQueue = ConcurrentHashMap.newKeySet();
   private final ExecutorService pool = Executors.newFixedThreadPool(GrassManager.WORKERS, r -> {
      Thread t = new Thread(r, "KJGrass-plants");
      t.setDaemon(true);
      t.setPriority(2);
      return t;
   });
   private final List<PlantManager.Col> visibleScratch = new ArrayList<>();
   private List<PlantManager.Col> frameCols = new ArrayList<>();
   private ClientLevel lastWorld;
   private int inFlight = 0;
   private long tick = 0L;
   private long pendingDirtyAt = -1L;
   private long lastReloadTick = -1000L;
   private boolean blocked = false;
   private String state = "off";
   private boolean packMode = false;
   private static volatile int chunkReloads = 0;
   private static volatile String lastReloadWhy = "";
   private static final double PACK_NEAR = 28.0;
   private static final double PACK_MID = 44.0;
   private static final double PACK_RANGE = 56.0;
   private static final long UPLOAD_NEAR = 1048576L;
   private static final long UPLOAD_FAR = 524288L;
   private List<PlantManager.Col> packCols = new ArrayList<>();
   private final List<GpuBufferSlice> packSlices = new ArrayList<>();
   private int packWindUploads = 0;
   private final List<PlantManager.Col> windCand = new ArrayList<>();
   int gpuColumns = 0;

   private static long key(int cx, int cz) {
      return (long)cx << 32 ^ cz & 4294967295L;
   }

   void markDirtyAt(BlockPos pos) {
      this.dirtyQueue.add(key(pos.getX() >> 4, pos.getZ() >> 4));
   }

   void markAllDirty() {
      for (PlantManager.Col c : this.columns.values()) {
         c.dirty = true;
      }

      this.pendingDirtyAt = this.tick + 60L;
   }

   void clearAll(String why) {
      if (!this.columns.isEmpty()) {
         KJGrassClient.LOGGER.info("KJ Foliage: all {} plant columns are dropped: {}", this.columns.size(), why);
      }

      for (PlantManager.Col c : this.columns.values()) {
         c.removed = true;
         c.freeMesh();
      }

      this.columns.clear();
      this.dirtyQueue.clear();

      while (this.done.poll() != null) {
      }

      this.inFlight = 0;
   }

   void tick(Minecraft mc, GrassConfig cfg) {
      boolean shader = GrassManager.irisShaderPackInUse();
      boolean pack = shader && cfg.shaderPackFallback && PackBridge.available();
      boolean want = cfg.enabled && (!shader || pack);
      if (!want) {
         this.blocked = false;
      }

      boolean safe = GrassManager.safeMode;
      boolean replace = want && cfg.texMesh && TuftData.ready && !safe;
      if (pack != this.packMode) {
         this.packMode = pack;
         this.clearAll("the shader pack mode changed (pack mode " + pack + ")");
      }

      PlantSet.setWishes(want && !cfg.packGrass && !safe, want && cfg.windOn && !safe);
      PlantSet.setModPlantsWish(cfg.modPlantWind);
      PlantSet.setStaticGrassWish(want && cfg.packGrass && !cfg.windOn && !safe && !GrassManager.irisShaderPackInUse());
      if (want == PlantSet.applied() || want && this.blocked) {
         if (want && PlantSet.applied() && replace != PlantSet.replacingFerns()) {
            this.switchTo(mc, true, replace);
         } else if (!PlantSet.wishesApplied()) {
            this.regrass(mc);
         }
      } else {
         this.switchTo(mc, want, replace);
      }

      ClientLevel world = mc.level;
      if (world != this.lastWorld) {
         this.clearAll("the world changed");
         this.lastWorld = world;
      }

      if (PlantSet.applied() && world != null && mc.player != null) {
         if (!PlantSet.drawing()) {
            if (!this.columns.isEmpty()) {
               this.clearAll("the wind of the plants is off");
            }
         } else {
            this.tick++;
            if (this.tick - this.lastReloadTick > 100L && PlantSet.takeReload()) {
               reloadChunks(mc, "a plant model gave nothing: " + PlantSet.lastFailure());
               this.lastReloadTick = this.tick;
            }

            if (this.pendingDirtyAt > 0L && this.tick >= this.pendingDirtyAt) {
               this.pendingDirtyAt = -1L;

               for (PlantManager.Col c : this.columns.values()) {
                  c.dirty = true;
               }
            }

            List<PlantManager.Col> hot = new ArrayList<>();
            Iterator<Long> it = this.dirtyQueue.iterator();

            while (it.hasNext()) {
               PlantManager.Col c = this.columns.get(it.next());
               it.remove();
               if (c != null) {
                  c.dirty = true;
                  hot.add(c);
               }
            }

            for (PlantManager.Col c : hot) {
               if (this.inFlight >= FrameLoad.cap(GrassManager.MAX_IN_FLIGHT)) {
                  break;
               }

               if (!c.building) {
                  this.submit(world, c, Math.max(0, c.tier));
               }
            }

            if ((this.tick & 3L) == 0L) {
               double px = mc.player.getX();
               double pz = mc.player.getZ();
               int pcx = (int)Math.floor(px) >> 4;
               int pcz = (int)Math.floor(pz) >> 4;

               try {
                  cfg.viewChunks = Math.max(2, (Integer)mc.options.renderDistance().get());
               } catch (Throwable var30) {
                  cfg.viewChunks = 32;
               }

               double range = cfg.rangeBlocks();
               int radius = ((int)range >> 4) + 2;
               List<PlantManager.Col> wanted = new ArrayList<>();

               for (int dz = -radius; dz <= radius; dz++) {
                  for (int dx = -radius; dx <= radius; dx++) {
                     int cx = pcx + dx;
                     int cz = pcz + dz;
                     double dist = distanceToColumn(px, pz, cx, cz);
                     if (!(dist > range) && world.hasChunk(cx, cz)) {
                        long k = key(cx, cz);
                        PlantManager.Col c = this.columns.get(k);
                        if (c == null) {
                           c = new PlantManager.Col(cx, cz);
                           this.columns.put(k, c);
                           c.dirty = true;
                        }

                        if (!c.building) {
                           c.wantTier = GrassManager.tierFor(dist, c.tier, cfg);
                           boolean need = c.dirty || c.tier != c.wantTier;
                           if (!need && !c.settled && this.tick - c.builtAtTick > 30L) {
                              need = true;
                           }

                           if (!need && dist < 64.0 && this.tick - c.builtAtTick > 600L) {
                              need = true;
                           }

                           if (need) {
                              wanted.add(c);
                           }
                        }
                     }
                  }
               }

               Iterator<PlantManager.Col> itx = this.columns.values().iterator();

               while (itx.hasNext()) {
                  PlantManager.Col cx = itx.next();
                  if (distanceToColumn(px, pz, cx.cx, cx.cz) > range + 48.0 || !world.hasChunk(cx.cx, cx.cz)) {
                     cx.removed = true;
                     cx.freeMesh();
                     itx.remove();
                  }
               }

               wanted.sort((a, b) -> Double.compare(distanceToColumn(px, pz, a.cx, a.cz), distanceToColumn(px, pz, b.cx, b.cz)));

               for (PlantManager.Col cx : wanted) {
                  if (this.inFlight >= FrameLoad.cap(GrassManager.MAX_IN_FLIGHT)) {
                     break;
                  }

                  this.submit(world, cx, cx.wantTier);
               }
            }

            int uploads = 0;
            long uploadT0 = System.nanoTime();

            PlantManager.Done d;
            while ((uploads == 0 || uploads < 8 && System.nanoTime() - uploadT0 < 2500000L) && (d = this.done.poll()) != null) {
               this.inFlight = Math.max(0, this.inFlight - 1);
               PlantManager.Col cx = d.col;
               cx.building = false;
               if (!cx.removed && this.lastWorld != null) {
                  if (!d.failed && d.pack == this.packMode) {
                     boolean firstBuild = cx.builtAtTick == 0L;
                     cx.builtAtTick = this.tick;
                     cx.tier = d.tier;
                     if (!firstBuild) {
                        cx.settled = true;
                     }

                     if (d.result == null) {
                        cx.freeMesh();
                     } else {
                        PlantMesh old = cx.mesh;
                        cx.cancelAnim();
                        if (cx.src != null) {
                           cx.src.close();
                           cx.src = null;
                           cx.outHandle = 0;
                        }

                        cx.gpuBent = false;
                        if (d.result.pack() != null) {
                           cx.mesh = PlantMesh.create(d.result.pack().duplicate(), d.result.vertices());
                           PackGpu.Src gpuSrc = null;
                           if (PackGpu.ensure()) {
                              int handle = PackGpu.handleOf(cx.mesh.vbo);
                              if (handle != 0) {
                                 gpuSrc = PackGpu.sourcePlants(d.result.data(), d.result.vertices());
                                 cx.outHandle = gpuSrc != null ? handle : 0;
                              }
                           }

                           if (gpuSrc != null) {
                              cx.src = gpuSrc;
                              cx.rest = null;
                              cx.anim = null;
                           } else {
                              cx.rest = d.result.data();
                              cx.anim = d.result.pack();
                           }
                        } else {
                           cx.mesh = PlantMesh.create(d.result.data(), d.result.vertices());
                           cx.rest = null;
                           cx.anim = null;
                        }

                        if (old != null) {
                           old.close();
                        }

                        cx.vertices = d.result.vertices();
                        cx.minY = d.result.minY();
                        cx.maxY = d.result.maxY();
                        cx.lastAnimNanos = d.bent ? System.nanoTime() : 0L;
                        uploads++;
                     }
                  } else {
                     cx.dirty = true;
                  }
               }
            }
         }
      }
   }

   private void submit(ClientLevel world, PlantManager.Col c, int tier) {
      c.building = true;
      c.dirty = false;
      this.inFlight++;
      PlantMeshBuilder.Opts opts = new PlantMeshBuilder.Opts(PlantSet.applied(), this.packMode, tier);
      this.pool
         .execute(
            () -> {
               PlantMeshBuilder.Result res = null;
               boolean failed = false;
               boolean bent = false;

               try {
                  res = PlantMeshBuilder.build(world, c.cx, c.cz, opts);
               } catch (Throwable var11) {
                  failed = true;
                  GrassManager.recordFailure("plant", var11);
               }

               if (opts.pack() && res != null && res.pack() != null && !PackGpu.active()) {
                  try {
                     GrassManager gm = KJGrassClient.manager;
                     PackWind.Params wp = gm != null ? gm.snapParams(c.cx, c.cz, false) : null;
                     if (wp != null) {
                        PackWind.animatePlants(res.data(), res.pack(), res.vertices(), wp);
                        bent = true;
                     }
                  } catch (Throwable var10) {
                     KJGrassClient.LOGGER
                        .warn("KJ Foliage: the first wind frame of a plant column failed ({}), it is shown straight until its next one", var10.toString());
                  }
               }

               this.done.add(new PlantManager.Done(c, res, failed, opts.pack(), tier, bent));
            }
         );
   }

   private void regrass(Minecraft mc) {
      PlantSet.apply(PlantSet.applied(), PlantSet.replacingFerns());
      if (!PlantSet.drawing()) {
         this.clearAll("the plant settings changed and no plants are drawn any more");
      }

      if (PlantSet.grassHidden() && !PlantSet.grassHideWorks()) {
         KJGrassClient.LOGGER.warn("KJ Grass: the grass plants of the game cannot be hidden here (mixin not active): they are drawn with the tufts");
      }

      reloadChunks(mc, "the plant settings changed (resource pack grass / wind / other mods' plants)");
      this.markAllDirty();
   }

   private void switchTo(Minecraft mc, boolean on, boolean replace) {
      if (on) {
         PlantSet.apply(true, replace);
         if (!PlantSet.takeoverWorks()) {
            PlantSet.apply(false, false);
            this.blocked = true;
            this.state = "off: the game's plants cannot be hidden here (mixin not active)";
            KJGrassClient.LOGGER.warn("KJ Grass plants: {}", this.state);
            return;
         }

         this.state = "on";
      } else {
         PlantSet.apply(false, false);
         this.clearAll("the plants were given back to the game");
         this.state = "off";
      }

      reloadChunks(mc, on ? "the plants were taken over by the mod (replace ferns: " + replace + ")" : "the plants were given back to the game");
      this.markAllDirty();
      if (KJGrassClient.manager != null) {
         KJGrassClient.manager.markAllDirty("the replaced ferns changed");
      }
   }

   private static void reloadChunks(Minecraft mc, String why) {
      if (mc.level != null && mc.levelExtractor != null) {
         chunkReloads++;
         lastReloadWhy = why;
         KJGrassClient.LOGGER.info("KJ Foliage: every chunk mesh is rebuilt: {}", why);
         mc.levelExtractor.allChanged();
      }
   }

   private static double distanceToColumn(double px, double pz, int cx, int cz) {
      double minX = cx * 16.0;
      double minZ = cz * 16.0;
      double dx = Math.max(Math.max(minX - px, 0.0), px - (minX + 16.0));
      double dz = Math.max(Math.max(minZ - pz, 0.0), pz - (minZ + 16.0));
      return Math.sqrt(dx * dx + dz * dz);
   }

   boolean wantsDraw() {
      return PlantSet.drawing() && !this.columns.isEmpty();
   }

   void prepareGpu(Minecraft mc, GrassConfig cfg) {
   }

   int prepareColumns(GrassManager.Frame frame, GrassConfig cfg) {
      this.frameCols = new ArrayList<>(this.pickColumns(frame.cam, frame.frustum, cfg));
      return this.frameCols.size();
   }

   private List<PlantManager.Col> pickColumns(Vec3 cam, Frustum frustum, GrassConfig cfg) {
      List<PlantManager.Col> out = this.visibleScratch;
      out.clear();

      for (PlantManager.Col c : this.columns.values()) {
         if (c.mesh != null && !(distanceToColumn(cam.x, cam.z, c.cx, c.cz) > cfg.rangeBlocks())) {
            double ox = c.cx * 16.0;
            double oz = c.cz * 16.0;
            if (frustum == null || frustum.isVisible(new AABB(ox, c.minY - 1, oz, ox + 16.0, c.maxY + 3, oz + 16.0))) {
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

   int writeColumns(ByteBuffer b, int entryBase, GrassManager.Frame frame, GrassConfig cfg) {
      Vec3 cam = frame.cam;
      int maxIndices = 0;

      for (int i = 0; i < this.frameCols.size(); i++) {
         PlantManager.Col c = this.frameCols.get(i);
         double ox = c.cx * 16.0;
         double oz = c.cz * 16.0;
         double dist = distanceToColumn(cam.x, cam.z, c.cx, c.cz);
         float rest = dist <= 112.0 ? 0.0F : 1.0F;
         int at = (entryBase + i) * 256;
         b.putFloat(at, WindfallBridge.wrapNearX(ox)).putFloat(at + 4, 0.0F).putFloat(at + 8, WindfallBridge.wrapNearZ(oz)).putFloat(at + 12, rest);
         b.putFloat(at + 16, (float)(ox - cam.x)).putFloat(at + 20, (float)(0.0 - cam.y)).putFloat(at + 24, (float)(oz - cam.z)).putFloat(at + 28, 0.0F);
         maxIndices = Math.max(maxIndices, c.mesh.vertexCount / 4 * 6);
      }

      return maxIndices;
   }

   int draw(RenderPass pass, KjGpu.Ubo ubo, int entryBase) {
      if (this.frameCols.isEmpty()) {
         return 0;
      } else {
         pass.setPipeline(RenderSystem.getCompiledPipeline(KjGpu.plant()));
         int n = 0;

         for (int i = 0; i < this.frameCols.size(); i++) {
            PlantManager.Col c = this.frameCols.get(i);
            if (c.mesh != null && c.mesh.vbo != null) {
               pass.setUniform("KjColumn", ubo.slice(entryBase + i, 32));
               pass.setVertexBuffer(0, c.mesh.vbo.slice());
               pass.drawIndexed(c.mesh.vertexCount / 4 * 6, 1, 0, 0, 0);
               n++;
            }
         }

         return n;
      }
   }

   int packColumns() {
      return this.packCols.size();
   }

   int preparePack(Vec3 cam, Frustum frustum, Matrix4f view, GrassConfig cfg, GrassManager gm, float seconds) {
      this.packSlices.clear();
      this.packCols = new ArrayList<>();
      List<PlantManager.Col> cols = this.pickColumns(cam, frustum, cfg);
      if (!cols.isEmpty() && this.packMode) {
         this.gpuColumns = 0;
         if (PackGpu.active()) {
            this.gpuWind(gm, cols, cfg, cam, seconds);
         }

         this.animatePack(gm, cols, cfg, cam, seconds);
         Vector4f white = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
         int maxIndices = 0;

         for (PlantManager.Col c : cols) {
            Vector3f off = new Vector3f((float)(c.cx * 16.0 - cam.x), (float)(0.0 - cam.y), (float)(c.cz * 16.0 - cam.z));
            this.packSlices.add(RenderSystem.getDynamicUniforms().writeTransform(view, white, off, new Matrix4f()));
            maxIndices = Math.max(maxIndices, c.vertices / 4 * 6);
         }

         this.packCols = new ArrayList<>(cols);
         return maxIndices;
      } else {
         return 0;
      }
   }

   private void gpuWind(GrassManager gm, List<PlantManager.Col> cols, GrassConfig cfg, Vec3 cam, float seconds) {
      GpuTextureView trailTex = gm.gpuTrailView();
      if (trailTex != null) {
         boolean any = false;

         for (PlantManager.Col c : cols) {
            if (c.src != null) {
               any = true;
               break;
            }
         }

         if (any && PackGpu.begin(true, cfg, seconds, gm.windStrengthNow, gm.wetNow(), gm.lookX(), gm.lookZ(), 0.0F, 0.0F, trailTex)) {
            try {
               double reach = 4096.0;

               for (PlantManager.Col cx : cols) {
                  if (cx.src != null) {
                     double dx = cx.cx * 16.0 + 8.0 - cam.x;
                     double dz = cx.cz * 16.0 + 8.0 - cam.z;
                     if (!cx.gpuBent || !(dx * dx + dz * dz > 4096.0)) {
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

   private void animatePack(GrassManager gm, List<PlantManager.Col> cols, GrassConfig cfg, Vec3 cam, float seconds) {
      this.windCand.clear();
      long now = System.nanoTime();
      byte[] trail = null;
      boolean trailRead = false;
      long budgetNear = 1048576L;
      long budgetFar = 524288L;

      for (PlantManager.Col c : cols) {
         if (c.mesh != null && c.mesh.vbo != null && c.rest != null && c.anim != null) {
            double dx = c.cx * 16.0 + 8.0 - cam.x;
            double dz = c.cz * 16.0 + 8.0 - cam.z;
            double d2 = dx * dx + dz * dz;
            boolean near = d2 < 784.0;
            if (c.animJob != null) {
               if (!c.animJob.isDone()) {
                  continue;
               }

               if (c.animJobBuf == c.anim) {
                  long bytes = (long)c.vertices * KjGpu.PACK_STRIDE;
                  if (near ? budgetNear <= 0L : budgetFar <= 0L) {
                     continue;
                  }

                  long u0 = System.nanoTime();

                  try {
                     ByteBuffer v = c.anim.duplicate();
                     v.clear().limit((int)bytes);
                     RenderSystem.getDevice().createCommandEncoder().writeToBuffer(c.mesh.vbo.slice(0L, bytes), v);
                  } catch (Throwable var29) {
                     gm.noteRenderError("plant wind upload: " + var29);
                  }

                  long u1 = System.nanoTime();
                  gm.addUploadNanos(u1 - u0);
                  gm.noteLatency(c.jobStart, u1);
                  gm.countUpload();
                  this.packWindUploads++;
                  if (near) {
                     budgetNear -= bytes;
                  } else {
                     budgetFar -= bytes;
                  }
               }

               c.animJob = null;
               c.animJobBuf = null;
               c.lastAnimNanos = now;
            }

            if (!(d2 > 4096.0)) {
               if (c.lastAnimNanos == 0L) {
                  gm.addUnbent(1);
               }

               long minGap = gm.windGap(near ? 0 : (d2 < 1936.0 ? 1 : 2));
               long idle = now - c.lastAnimNanos;
               if (idle >= minGap) {
                  c.windPri = (float)((double)idle / minGap);
                  this.windCand.add(c);
               }
            }
         }
      }

      if (this.windCand.isEmpty()) {
         gm.plantBacklog = 0;
      } else {
         int unserved = 0;
         float jobSecs = gm.jobSeconds(seconds);
         float[] impJob = gm.impactForJob();
         this.windCand.sort((a, b) -> Float.compare(b.windPri, a.windPri));

         for (PlantManager.Col cx : this.windCand) {
            if (gm.windJobs.get() > GrassManager.WIND_THREADS + 1) {
               unserved++;
            } else {
               if (!trailRead) {
                  trailRead = true;
                  trail = cfg.trample && KJGrassClient.trail != null ? KJGrassClient.trail.copyPixels() : null;
               }

               float[] w = WindfallBridge.U;
               PackWind.Params params = new PackWind.Params(
                  jobSecs,
                  gm.windStrengthNow,
                  cfg.lean,
                  w[0],
                  w[1],
                  w[2] > 0.1F,
                  w[24],
                  w[25],
                  WindfallBridge.wrapNearX(cx.cx * 16.0),
                  WindfallBridge.wrapNearZ(cx.cz * 16.0),
                  (float)(cx.cx * 16.0 - cam.x),
                  (float)(cx.cz * 16.0 - cam.z),
                  52.0F,
                  trail,
                  0.0F,
                  0.0F,
                  impJob
               );
               ByteBuffer rest = cx.rest;
               ByteBuffer anim = cx.anim;
               int n = cx.vertices;
               cx.animJobBuf = anim;
               cx.jobStart = now;
               gm.windJobs.incrementAndGet();
               cx.animJob = gm.windPool.submit(() -> {
                  try {
                     PackWind.animatePlants(rest, anim, n, params);
                  } finally {
                     gm.windJobs.decrementAndGet();
                  }
               });
            }
         }

         this.windCand.clear();
         gm.plantBacklog = unserved;
      }
   }

   int drawPack(RenderPass pass) {
      int n = 0;
      if (!this.packCols.isEmpty()) {
         pass.setPipeline(RenderSystem.getCompiledPipeline(KjGpu.packPlant()));
      }

      for (int i = 0; i < this.packCols.size() && i < this.packSlices.size(); i++) {
         PlantManager.Col c = this.packCols.get(i);
         if (c.mesh != null && c.mesh.vbo != null) {
            pass.setUniform("DynamicTransforms", this.packSlices.get(i));
            pass.setVertexBuffer(0, c.mesh.vbo.slice());
            pass.drawIndexed(c.vertices / 4 * 6, 1, 0, 0, 0);
            n++;
         }
      }

      return n;
   }

   void close() {
      this.clearAll("closing");
      this.frameCols = new ArrayList<>();
      this.packCols = new ArrayList<>();
   }

   String status() {
      int withMesh = 0;
      long verts = 0L;
      int building = 0;

      for (PlantManager.Col c : this.columns.values()) {
         if (c.mesh != null) {
            withMesh++;
            verts += c.vertices;
         }

         if (c.building) {
            building++;
         }
      }

      String capture = " models(direct="
         + PlantMeshBuilder.OK_DIRECT.get()
         + " failed="
         + PlantMeshBuilder.BAD.get()
         + (PlantMeshBuilder.lastWhy.isEmpty() ? "" : " last: " + PlantMeshBuilder.lastWhy)
         + ")";
      return "plants="
         + this.state
         + " chunkReloads="
         + chunkReloads
         + (lastReloadWhy.isEmpty() ? "" : " (last: " + lastReloadWhy + ")")
         + (PlantSet.applied() ? " states=" + PlantSet.count + capture : "")
         + (
            PlantSet.applied()
               ? " columns="
                  + this.columns.size()
                  + " withMesh="
                  + withMesh
                  + " building="
                  + building
                  + " vertices="
                  + verts
                  + " ~"
                  + (verts * 44L >> 10)
                  + "KB"
               : ""
         )
         + (this.packMode ? " animator=CPU (shader pack mode, wind + trample) packWindUploads=" + this.packWindUploads : " animator=vertex shader");
   }

   private static final class Col {
      final int cx;
      final int cz;
      boolean building = false;
      boolean dirty = false;
      boolean settled = false;
      boolean removed = false;
      long builtAtTick = 0L;
      int tier = -1;
      int wantTier = 0;
      PlantMesh mesh;
      int minY;
      int maxY;
      int vertices;
      double camDist2;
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

      Col(int cx, int cz) {
         this.cx = cx;
         this.cz = cz;
      }

      void cancelAnim() {
         this.animJob = null;
         this.animJobBuf = null;
      }

      void freeMesh() {
         if (this.mesh != null) {
            this.mesh.close();
            this.mesh = null;
         }

         this.cancelAnim();
         this.rest = null;
         this.anim = null;
         if (this.src != null) {
            this.src.close();
            this.src = null;
         }

         this.outHandle = 0;
         this.gpuBent = false;
         this.vertices = 0;
      }
   }

   private record Done(PlantManager.Col col, PlantMeshBuilder.Result result, boolean failed, boolean pack, int tier, boolean bent) {
   }
}
