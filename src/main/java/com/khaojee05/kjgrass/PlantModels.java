package com.khaojee05.kjgrass;

import java.nio.ByteBuffer;
import java.util.Base64;

final class PlantModels {
   static final int PURSLANE = 0;
   static final int GINGER = 1;
   static final int YUCCA = 2;
   static final int JUNGLE = 3;
   static final int ALOCASIA = 4;
   static final int REED = 5;
   static final int MUSHROOM = 6;
   static final int KINDS = 7;
   static final int MUSH_PLATE0 = 6;
   static final int MUSH_BOXCAP0 = 18;
   static final int PER_KIND = 9;
   private static PlantModels.Model[][] models;

   static synchronized PlantModels.Model[] of(int kind) {
      if (models == null) {
         models = decode();
      }

      return models[kind];
   }

   private static PlantModels.Model[][] decode() {
      StringBuilder sb = new StringBuilder();

      for (String c : PlantBlob.CHUNKS) {
         sb.append(c);
      }

      ByteBuffer b = ByteBuffer.wrap(Base64.getDecoder().decode(sb.toString()));
      if (b.getInt() != 1263161421) {
         throw new IllegalStateException("plant models: bad magic");
      } else {
         b.getInt();
         int np = b.getInt();
         PlantModels.Model[][] out = new PlantModels.Model[np][];

         for (int p = 0; p < np; p++) {
            int nm = b.getInt();
            out[p] = new PlantModels.Model[nm];

            for (int m = 0; m < nm; m++) {
               PlantModels.Model md = new PlantModels.Model();
               md.height = b.getFloat();
               md.radius = b.getFloat();
               int pc = b.getInt();
               md.pieces = new PlantModels.Piece[pc];

               for (int i = 0; i < pc; i++) {
                  PlantModels.Piece pi = new PlantModels.Piece();
                  pi.sprite = b.getShort();
                  pi.rows = b.get();
                  pi.h = b.getFloat();
                  pi.f = new float[pi.rows];
                  pi.pos = new float[pi.rows * 9];

                  for (int r = 0; r < pi.rows; r++) {
                     pi.f[r] = (b.getShort() & '\uffff') / 65535.0F;

                     for (int k = 0; k < 9; k++) {
                        pi.pos[r * 9 + k] = b.getShort() / 16384.0F;
                     }
                  }

                  derive(pi);
                  md.pieces[i] = pi;
               }

               out[p][m] = md;
            }
         }

         return out;
      }
   }

   private static void derive(PlantModels.Piece p) {
      int r = p.rows / 2;
      int a = Math.max(0, r - 1);
      int c = Math.min(p.rows - 1, r + 1);
      float ax = p.pos[r * 9 + 6] - p.pos[r * 9];
      float ay = p.pos[r * 9 + 7] - p.pos[r * 9 + 1];
      float az = p.pos[r * 9 + 8] - p.pos[r * 9 + 2];
      float tx = p.pos[c * 9 + 3] - p.pos[a * 9 + 3];
      float ty = p.pos[c * 9 + 4] - p.pos[a * 9 + 4];
      float tz = p.pos[c * 9 + 5] - p.pos[a * 9 + 5];
      float hl = (float)Math.sqrt(ax * ax + az * az);
      if (hl > 0.02F) {
         p.acrossX = ax / hl;
         p.acrossZ = az / hl;
      } else {
         float tl = (float)Math.sqrt(tx * tx + tz * tz);
         if (tl > 1.0E-4F) {
            p.acrossX = -tz / tl;
            p.acrossZ = tx / tl;
         } else {
            p.acrossX = 1.0F;
            p.acrossZ = 0.0F;
         }
      }

      float nx = ay * tz - az * ty;
      float ny = az * tx - ax * tz;
      float nz = ax * ty - ay * tx;
      float nl = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
      if (nl < 1.0E-9F) {
         nx = 0.0F;
         ny = 1.0F;
         nz = 0.0F;
      } else {
         nx /= nl;
         ny /= nl;
         nz /= nl;
         if (ny < 0.0F) {
            nx = -nx;
            ny = -ny;
            nz = -nz;
         }
      }

      p.nx = nx;
      p.ny = ny;
      p.nz = nz;
   }

   private PlantModels() {
   }

   static final class Model {
      float height;
      float radius;
      PlantModels.Piece[] pieces;
   }

   static final class Piece {
      int sprite;
      int rows;
      float h;
      float[] f;
      float[] pos;
      float acrossX;
      float acrossZ;
      float nx;
      float ny;
      float nz;
   }
}
