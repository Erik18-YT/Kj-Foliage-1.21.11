package com.khaojee05.kjgrass;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

public final class KjGpu {
   public static final int GRASS_STRIDE = 28;
   public static final int PLANT_STRIDE = 44;
   public static final VertexFormat GRASS_FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("Color", GpuFormat.RGBA8_UNORM)
      .addAttribute("UV0", GpuFormat.RG32_FLOAT)
      .addAttribute("UV2", GpuFormat.RG16_SINT)
      .build();
   public static final VertexFormat PLANT_FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("Color", GpuFormat.RGBA8_UNORM)
      .addAttribute("UV0", GpuFormat.RG32_FLOAT)
      .addAttribute("UV2", GpuFormat.RG16_SINT)
      .addAttribute("Info0", GpuFormat.RG32_FLOAT)
      .addAttribute("Info1", GpuFormat.RG32_FLOAT)
      .build();
   public static volatile int PACK_STRIDE = 32;
   public static volatile boolean PACK_IRIS_LAYOUT = false;
   private static VertexFormat packFormatInUse;
   public static final VertexFormat PACK_FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("Color", GpuFormat.RGBA8_UNORM)
      .addAttribute("UV0", GpuFormat.RG32_FLOAT)
      .addAttribute("UV2", GpuFormat.RG16_SINT)
      .addAttribute("Normal", GpuFormat.RGBA8_SNORM)
      .build();
   private static RenderPipeline packPipeline;
   private static RenderPipeline packPlantPipeline;
   private static RenderPipeline grassPipeline;
   private static RenderPipeline plantPipeline;

   private KjGpu() {
   }

   private static RenderPipeline build(String name, String shader, VertexFormat format, boolean cull) {
      BindGroupLayout mine = BindGroupLayout.builder()
         .withUniform("KjFrame", UniformType.UNIFORM_BUFFER)
         .withUniform("KjColumn", UniformType.UNIFORM_BUFFER)
         .withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER)
         .withUniform("Sampler1", UniformType.COMBINED_IMAGE_SAMPLER)
         .withUniform("Sampler2", UniformType.COMBINED_IMAGE_SAMPLER)
         .build();
      return RenderPipeline.builder(new Snippet[0])
         .withLocation(Identifier.fromNamespaceAndPath("kjgrass", "pipeline/" + name))
         .withVertexShader(Identifier.fromNamespaceAndPath("kjgrass", "core/" + shader))
         .withFragmentShader(Identifier.fromNamespaceAndPath("kjgrass", "core/" + shader))
         .withVertexBinding(0, format)
         .withPrimitiveTopology(PrimitiveTopology.QUADS)
         .withBindGroupLayout(BindGroupLayouts.PROJECTION)
         .withBindGroupLayout(BindGroupLayouts.FOG)
         .withBindGroupLayout(mine)
         .withColorTargetState(ColorTargetState.DEFAULT)
         .withDepthStencilState(DepthStencilState.DEFAULT)
         .withCull(cull)
         .build();
   }

   public static RenderPipeline grass() {
      if (grassPipeline == null) {
         grassPipeline = build("grass", "kj_grass", GRASS_FORMAT, false);
      }

      return grassPipeline;
   }

   public static RenderPipeline packGrass() {
      if (packPipeline == null) {
         packPipeline = RenderPipeline.builder(new Snippet[0])
            .withLocation(Identifier.fromNamespaceAndPath("kjgrass", "pipeline/grass_pack"))
            .withVertexShader(Identifier.fromNamespaceAndPath("kjgrass", "core/kj_pack"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("kjgrass", "core/kj_pack"))
            .withVertexBinding(0, packFormat())
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.FOG)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2)
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withCull(false)
            .build();
      }

      return packPipeline;
   }

   public static RenderPipeline packPlant() {
      if (packPlantPipeline == null) {
         packPlantPipeline = RenderPipeline.builder(new Snippet[0])
            .withLocation(Identifier.fromNamespaceAndPath("kjgrass", "pipeline/plant_pack"))
            .withVertexShader(Identifier.fromNamespaceAndPath("kjgrass", "core/kj_pack"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("kjgrass", "core/kj_pack"))
            .withVertexBinding(0, packFormat())
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.FOG)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2)
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withCull(true)
            .build();
      }

      return packPlantPipeline;
   }

   public static synchronized VertexFormat packFormat() {
      if (packFormatInUse == null) {
         VertexFormat chosen = PACK_FORMAT;
         int stride = 32;
         boolean iris = false;

         try {
            Object f = Class.forName("net.irisshaders.iris.vertices.IrisVertexFormats").getField("TERRAIN").get(null);
            VertexFormat vf = (VertexFormat)f;
            if (vf.getVertexSize() == 52) {
               chosen = vf;
               stride = 52;
               iris = true;
            } else {
               KJGrassClient.LOGGER
                  .warn("KJ Foliage: the terrain vertex format of Iris has {} bytes (52 expected): using the plain block format", vf.getVertexSize());
            }
         } catch (Throwable var5) {
            KJGrassClient.LOGGER.warn("KJ Foliage: the terrain vertex format of Iris was not found ({}): using the plain block format", var5.toString());
         }

         PACK_STRIDE = stride;
         PACK_IRIS_LAYOUT = iris;
         packFormatInUse = chosen;
      }

      return packFormatInUse;
   }

   public static RenderPipeline plant() {
      if (plantPipeline == null) {
         plantPipeline = build("plant", "kj_plant", PLANT_FORMAT, true);
      }

      return plantPipeline;
   }

   public static GpuBuffer vertexBuffer(String label, ByteBuffer data) {
      return RenderSystem.getDevice().createBuffer(() -> label, 40, data);
   }

   public static final class Ubo {
      public static final int ALIGN = 256;
      private final GpuBuffer[] ring = new GpuBuffer[3];
      private final long[] cap = new long[3];
      private int at = 0;
      private ByteBuffer staging;
      private int entries;

      public void begin(int count) {
         this.entries = Math.max(1, count);
         long need = this.entries * 256L;
         if (this.staging == null || this.staging.capacity() < need) {
            this.staging = ByteBuffer.allocateDirect((int)Math.max(need, 16384L)).order(ByteOrder.nativeOrder());
         }

         this.staging.clear();

         for (int i = 0; i < need; i += 4) {
            this.staging.putInt(i, 0);
         }
      }

      public ByteBuffer data() {
         return this.staging;
      }

      public void commit() {
         this.at = (this.at + 1) % this.ring.length;
         long need = this.entries * 256L;
         if (this.ring[this.at] == null || this.cap[this.at] < need) {
            if (this.ring[this.at] != null) {
               this.ring[this.at].close();
            }

            long size = Math.max(need, 65536L);
            this.ring[this.at] = RenderSystem.getDevice().createBuffer(() -> "KJ Foliage uniforms", 136, size);
            this.cap[this.at] = size;
         }

         this.staging.position(0);
         this.staging.limit((int)need);
         RenderSystem.getDevice().createCommandEncoder().writeToBuffer(this.ring[this.at].slice(0L, need), this.staging);
         this.staging.clear();
      }

      public GpuBufferSlice slice(int entry, int length) {
         return this.ring[this.at].slice(entry * 256L, length);
      }

      public void close() {
         for (int i = 0; i < this.ring.length; i++) {
            if (this.ring[i] != null) {
               this.ring[i].close();
               this.ring[i] = null;
            }
         }
      }
   }
}
