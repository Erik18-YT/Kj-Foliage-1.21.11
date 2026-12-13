package com.khaojee05.kjgrass;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class PackConvert {
   private PackConvert() {
   }

   static ByteBuffer toPackPlants(ByteBuffer rest, int count) {
      int stride = KjGpu.PACK_STRIDE;
      boolean iris = KjGpu.PACK_IRIS_LAYOUT;
      ByteBuffer out = ByteBuffer.allocateDirect(count * stride).order(ByteOrder.nativeOrder());
      ByteBuffer in = rest.duplicate().order(ByteOrder.nativeOrder());
      int base = in.position();

      for (int q = 0; q + 3 < count; q += 4) {
         float mu = 0.0F;
         float mv = 0.0F;

         for (int k = 0; k < 4; k++) {
            int b = base + (q + k) * 44;
            mu += in.getFloat(b + 16);
            mv += in.getFloat(b + 20);
         }

         mu *= 0.25F;
         mv *= 0.25F;

         for (int k = 0; k < 4; k++) {
            int b = base + (q + k) * 44;
            out.putFloat(in.getFloat(b)).putFloat(in.getFloat(b + 4)).putFloat(in.getFloat(b + 8));
            out.putInt(in.getInt(b + 12) | 0xFF000000);
            out.putFloat(in.getFloat(b + 16)).putFloat(in.getFloat(b + 20));
            out.putInt(in.getInt(b + 24) & 16711935);
            out.putInt(32512);
            if (iris) {
               out.putShort((short)-1).putShort((short)0);
               out.putFloat(mu).putFloat(mv);
               out.putInt(2130706559);
               out.putInt(0);
            }
         }
      }

      out.position(count * stride);
      out.flip();
      return out;
   }

   static ByteBuffer toPack(ByteBuffer rest, int count, float whiteU, float whiteV) {
      int stride = KjGpu.PACK_STRIDE;
      boolean iris = KjGpu.PACK_IRIS_LAYOUT;
      ByteBuffer out = ByteBuffer.allocateDirect(count * stride).order(ByteOrder.nativeOrder());
      ByteBuffer in = rest.duplicate().order(ByteOrder.nativeOrder());
      int base = in.position();
      float[] uv = new float[2];

      for (int i = 0; i < count; i++) {
         int b = base + i * 28;
         out.putFloat(in.getFloat(b)).putFloat(in.getFloat(b + 4)).putFloat(in.getFloat(b + 8));
         out.putInt(in.getInt(b + 12) | 0xFF000000);
         float tu;
         float tv;
         if (TuftData.uvOfCode(in.getFloat(b + 16), uv)) {
            tu = uv[0];
            tv = uv[1];
         } else {
            tu = whiteU;
            tv = whiteV;
         }

         out.putFloat(tu).putFloat(tv);
         out.putInt(in.getInt(b + 24) & 16711935);
         out.putInt(32512);
         if (iris) {
            out.putShort((short)-1).putShort((short)0);
            out.putFloat(tu).putFloat(tv);
            out.putInt(2130706559);
            out.putInt(0);
         }
      }

      out.flip();
      return out;
   }
}
