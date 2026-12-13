package com.khaojee05.kjgrass;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.BakedQuad.MaterialInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

final class PlantMeshBuilder {
   static final int STRIDE = 44;
   private static final float[] KEEP_GRASSY = new float[]{1.0F, 0.8F, 0.4F, 0.15F, 0.05F, 0.0F};
   private static final float[] KEEP_OTHER = new float[]{1.0F, 1.0F, 1.0F, 0.6F, 0.3F, 0.12F};
   static final AtomicInteger OK_DIRECT = new AtomicInteger();
   static final AtomicInteger BAD = new AtomicInteger();
   static volatile String lastWhy = "";
   private static final AtomicInteger STACKS = new AtomicInteger();

   static float keepShare(int tier, boolean grassy) {
      float[] k = grassy ? KEEP_GRASSY : KEEP_OTHER;
      return k[Math.max(0, Math.min(k.length - 1, tier))];
   }

   private PlantMeshBuilder() {
   }

   static PlantMeshBuilder.Result build(ClientLevel world, int cx, int cz, PlantMeshBuilder.Opts opts) {
      LevelChunk chunk = world.hasChunk(cx, cz) ? world.getChunk(cx, cz) : null;
      if (chunk == null) {
         return null;
      } else {
         PlantMeshBuilder.Sink sink = new PlantMeshBuilder.Sink();
         if (opts.plants()) {
            buildPlants(world, chunk, cx, cz, sink, opts.tier());
         }

         if (sink.vertices == 0) {
            return null;
         } else {
            sink.buf.flip();
            ByteBuffer pack = opts.pack() ? PackConvert.toPackPlants(sink.buf, sink.vertices) : null;
            return new PlantMeshBuilder.Result(sink.buf, sink.vertices, sink.minY, sink.maxY, pack);
         }
      }
   }

   private static void buildPlants(ClientLevel world, LevelChunk chunk, int cx, int cz, PlantMeshBuilder.Sink sink, int tier) {
      RandomSource rnd = RandomSource.create();
      MutableBlockPos pos = new MutableBlockPos();
      MutableBlockPos under = new MutableBlockPos();
      int minX = cx << 4;
      int minZ = cz << 4;
      LevelChunkSection[] sections = chunk.getSections();

      for (int si = 0; si < sections.length; si++) {
         LevelChunkSection section = sections[si];
         if (section != null && !section.hasOnlyAir() && section.maybeHas(PlantSet::flagged)) {
            int baseY = chunk.getSectionYFromSectionIndex(si) << 4;

            for (int ly = 0; ly < 16; ly++) {
               for (int lz = 0; lz < 16; lz++) {
                  for (int lx = 0; lx < 16; lx++) {
                     BlockState st = section.getBlockState(lx, ly, lz);
                     if (PlantSet.flagged(st)) {
                        PlantSet.Info info = PlantSet.info(st);
                        if (info != null && !info.replaced()) {
                           int x = minX + lx;
                           int y = baseY + ly;
                           int z = minZ + lz;
                           if (tier <= 0 || !(hash(x * 7 + 31, z * 13 + 17) >= keepShare(tier, info.grassy()))) {
                              pos.set(x, y, z);
                              boolean upper = info.tall() && st.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
                              float plantH = info.tall() ? 2.0F : 1.0F;
                              float lift = upper ? 1.0F : 0.0F;
                              under.set(x, upper ? y - 2 : y - 1, z);
                              float bf = GrassMeshBuilder.partialFrac(world.getBlockState(under));
                              float drop = bf > 0.0F ? 1.0F - bf : 0.0F;
                              sink.yShift = -drop;
                              float seed = hash(x, z);
                              int qx = Math.max(0, Math.min(127, Math.round((lx + 0.5F + 0.5F) * 7.470588F)));
                              int qz = Math.max(0, Math.min(127, Math.round((lz + 0.5F + 0.5F) * 7.470588F)));
                              StringBuilder why = new StringBuilder();
                              int got = capture(sink, st, pos, world, rnd, lx, y, lz, lift, plantH, seed, info.amp(), qx, qz, tier, why);
                              sink.yShift = 0.0F;
                              if (got > 0) {
                                 OK_DIRECT.incrementAndGet();
                                 sink.span(drop > 0.0F ? y - 1 : y);
                              } else {
                                 BAD.incrementAndGet();
                                 lastWhy = why.toString();
                                 PlantSet.fail(st, lastWhy);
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

   private static int capture(
      PlantMeshBuilder.Sink sink,
      BlockState st,
      BlockPos pos,
      ClientLevel world,
      RandomSource rnd,
      int lx,
      int y,
      int lz,
      float lift,
      float plantH,
      float seed,
      float amp,
      int qx,
      int qz,
      int tier,
      StringBuilder why
   ) {
      int startPos = sink.buf.position();
      int startVerts = sink.vertices;

      try {
         BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(st);
         if (model == null) {
            why.append("no model; ");
            return 0;
         } else {
            double ox = 0.0;
            double oy = 0.0;
            double oz = 0.0;
            if (st.hasOffsetFunction()) {
               Vec3 off = st.getOffset(pos);
               ox = off.x;
               oy = off.y;
               oz = off.z;
            }

            BlockColors colors = Minecraft.getInstance().getBlockColors();
            List<BlockTintSource> tints = colors.getTintSources(st);
            int lm = LightTexture.getLightCoords(world, pos);
            int light = lm & 16711935 | qx << 8 | qz << 24;
            rnd.setSeed(st.getSeed(pos));
            List<BlockStateModelPart> parts = new ArrayList<>();
            model.collectParts(rnd, parts);
            Direction[] dirs = Direction.values();
            PlantMeshBuilder.Quad4 quad = new PlantMeshBuilder.Quad4();

            for (BlockStateModelPart part : parts) {
               for (int di = 0; di <= dirs.length; di++) {
                  Direction d = di < dirs.length ? dirs[di] : null;
                  List<BakedQuad> quads = part.getQuads(d);
                  if (quads != null && !quads.isEmpty()) {
                     for (BakedQuad q : quads) {
                        MaterialInfo mi = q.materialInfo();
                        int ti = mi.tintIndex();
                        int tint = 16777215;
                        if (ti >= 0 && ti < tints.size() && tints.get(ti) != null) {
                           tint = tints.get(ti).colorInWorld(st, world, pos) & 16777215;
                        }

                        Direction shadeDir = mi.shadeDirectionOverride() != null ? mi.shadeDirectionOverride() : q.direction();
                        float shade = world.cardinalLighting().byFace(shadeDir);
                        int cr = clamp255((tint >> 16 & 0xFF) * shade);
                        int cg = clamp255((tint >> 8 & 0xFF) * shade);
                        int cb = clamp255((tint & 0xFF) * shade);
                        int col = cr | cg << 8 | cb << 16 | 0xFF000000;

                        for (int v = 0; v < 4; v++) {
                           Vector3fc p = q.position(v);
                           float vx = (float)(p.x() + ox);
                           float vy = (float)(p.y() + oy);
                           float vz = (float)(p.z() + oz);
                           if (!inRange(vx, vy, vz)) {
                              sink.buf.position(startPos);
                              sink.vertices = startVerts;
                              why.append("vertex out of range; ");
                              return 0;
                           }

                           long uv = q.packedUV(v);
                           quad.x[v] = vx;
                           quad.y[v] = vy;
                           quad.z[v] = vz;
                           quad.u[v] = UVPair.unpackU(uv);
                           quad.v[v] = UVPair.unpackV(uv);
                           quad.c[v] = col;
                        }

                        emitQuad(sink, quad, lx, y, lz, light, lift, plantH, seed, amp, tier);
                     }
                  }
               }
            }

            int got = sink.vertices - startVerts;
            if (got == 0) {
               why.append("the model has no quads; ");
            }

            return got;
         }
      } catch (Throwable var55) {
         sink.buf.position(startPos);
         sink.vertices = startVerts;
         why.append(var55).append("; ");
         logOnce(var55, "capture");
         return 0;
      }
   }

   private static void logOnce(Throwable t, String where) {
      if (STACKS.getAndIncrement() < 3) {
         KJGrassClient.LOGGER.warn("KJ Grass plants: capturing a model failed (" + where + ")", t);
      }
   }

   static boolean inRange(float x, float y, float z) {
      return x >= -3.0F && x <= 4.0F && y >= -3.0F && y <= 4.5F && z >= -3.0F && z <= 4.0F;
   }

   private static void emitQuad(
      PlantMeshBuilder.Sink sink, PlantMeshBuilder.Quad4 q, int lx, int y, int lz, int light, float lift, float plantH, float seed, float amp, int tier
   ) {
      int rows = 1;
      float hA = Math.abs(q.y[1] - q.y[0]) + Math.abs(q.y[2] - q.y[3]);
      float hB = Math.abs(q.y[2] - q.y[1]) + Math.abs(q.y[3] - q.y[0]);
      boolean useA = hA >= hB;
      float h = 0.5F * Math.max(hA, hB);
      int maxRows = tier <= 0 ? 3 : (tier == 1 ? 2 : 1);
      if (maxRows > 1 && h > 0.3F && q.c[0] == q.c[1] && q.c[0] == q.c[2] && q.c[0] == q.c[3]) {
         rows = Math.min(maxRows, (int)Math.ceil(h / (tier <= 0 ? 0.35F : 0.6F)));
      }

      if (rows <= 1) {
         for (int k = 0; k < 4; k++) {
            putVertex(sink, q.x[k], q.y[k], q.z[k], q.c[k], q.u[k], q.v[k], lx, y, lz, light, lift, plantH, seed, amp);
         }
      } else {
         int i0 = useA ? 0 : 1;
         int i1 = i0 + 1 & 3;
         int i2 = i0 + 2 & 3;
         int i3 = i0 + 3 & 3;

         for (int r = 0; r < rows; r++) {
            float t0 = (float)r / rows;
            float t1 = (float)(r + 1) / rows;
            putVertex(
               sink,
               lerp(q.x[i0], q.x[i1], t0),
               lerp(q.y[i0], q.y[i1], t0),
               lerp(q.z[i0], q.z[i1], t0),
               q.c[i0],
               lerp(q.u[i0], q.u[i1], t0),
               lerp(q.v[i0], q.v[i1], t0),
               lx,
               y,
               lz,
               light,
               lift,
               plantH,
               seed,
               amp
            );
            putVertex(
               sink,
               lerp(q.x[i0], q.x[i1], t1),
               lerp(q.y[i0], q.y[i1], t1),
               lerp(q.z[i0], q.z[i1], t1),
               q.c[i0],
               lerp(q.u[i0], q.u[i1], t1),
               lerp(q.v[i0], q.v[i1], t1),
               lx,
               y,
               lz,
               light,
               lift,
               plantH,
               seed,
               amp
            );
            putVertex(
               sink,
               lerp(q.x[i3], q.x[i2], t1),
               lerp(q.y[i3], q.y[i2], t1),
               lerp(q.z[i3], q.z[i2], t1),
               q.c[i0],
               lerp(q.u[i3], q.u[i2], t1),
               lerp(q.v[i3], q.v[i2], t1),
               lx,
               y,
               lz,
               light,
               lift,
               plantH,
               seed,
               amp
            );
            putVertex(
               sink,
               lerp(q.x[i3], q.x[i2], t0),
               lerp(q.y[i3], q.y[i2], t0),
               lerp(q.z[i3], q.z[i2], t0),
               q.c[i0],
               lerp(q.u[i3], q.u[i2], t0),
               lerp(q.v[i3], q.v[i2], t0),
               lx,
               y,
               lz,
               light,
               lift,
               plantH,
               seed,
               amp
            );
         }
      }
   }

   private static void putVertex(
      PlantMeshBuilder.Sink sink,
      float vx,
      float vy,
      float vz,
      int col,
      float u,
      float v,
      int lx,
      int y,
      int lz,
      int light,
      float lift,
      float plantH,
      float seed,
      float amp
   ) {
      float f = Math.max(0.0F, Math.min(1.0F, (vy + lift) / plantH));
      sink.put(lx + vx, y + vy, lz + vz, col, u, v, light, f, plantH, seed, amp);
   }

   private static float lerp(float a, float b, float t) {
      return a + (b - a) * t;
   }

   private static int clamp255(float v) {
      return v < 0.0F ? 0 : (v > 255.0F ? 255 : (int)v);
   }

   private static float hash(int x, int z) {
      int h = x * 374761393 + z * 668265263 + 625341585;
      h = (h ^ h >>> 13) * 1274126177;
      h ^= h >>> 16;
      return (h & 16777215) / 1.6777216E7F;
   }

   record Opts(boolean plants, boolean pack, int tier) {
   }

   private static final class Quad4 {
      final float[] x = new float[4];
      final float[] y = new float[4];
      final float[] z = new float[4];
      final float[] u = new float[4];
      final float[] v = new float[4];
      final int[] c = new int[4];
   }

   record Result(ByteBuffer data, int vertices, int minY, int maxY, ByteBuffer pack) {
   }

   static final class Sink {
      ByteBuffer buf = ByteBuffer.allocateDirect(32768).order(ByteOrder.nativeOrder());
      int vertices = 0;
      int minY = Integer.MAX_VALUE;
      int maxY = Integer.MIN_VALUE;
      float yShift = 0.0F;

      void ensure(int bytes) {
         if (this.buf.remaining() < bytes) {
            ByteBuffer bigger = ByteBuffer.allocateDirect(Math.max(this.buf.capacity() * 2, this.buf.position() + bytes + 4096)).order(ByteOrder.nativeOrder());
            this.buf.flip();
            bigger.put(this.buf);
            this.buf = bigger;
         }
      }

      void put(float x, float y, float z, int abgr, float u, float v, int light, float f, float h, float seed, float amp) {
         this.ensure(44);
         this.buf
            .putFloat(x)
            .putFloat(y + this.yShift)
            .putFloat(z)
            .putInt(abgr)
            .putFloat(u)
            .putFloat(v)
            .putInt(light)
            .putFloat(f)
            .putFloat(h)
            .putFloat(seed)
            .putFloat(amp);
         this.vertices++;
      }

      void span(int y) {
         this.minY = Math.min(this.minY, y);
         this.maxY = Math.max(this.maxY, y);
      }
   }
}
