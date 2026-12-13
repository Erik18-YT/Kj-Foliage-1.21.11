package com.khaojee05.kjgrass;

import com.mojang.blaze3d.buffers.GpuBuffer;
import java.nio.ByteBuffer;

final class PlantMesh {
   GpuBuffer vbo;
   int vertexCount;

   static PlantMesh create(ByteBuffer rest, int count) {
      PlantMesh m = new PlantMesh();
      m.vertexCount = count;
      m.vbo = KjGpu.vertexBuffer("KJ Foliage plants", rest);
      return m;
   }

   void close() {
      if (this.vbo != null) {
         this.vbo.close();
         this.vbo = null;
      }
   }
}
