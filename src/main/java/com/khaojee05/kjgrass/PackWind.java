package com.khaojee05.kjgrass;

import java.nio.ByteBuffer;
import java.util.Arrays;

final class PackWind {
   private static final int CACHE = 8192;
   private static final int FE_CACHE = 1024;
   private static final ThreadLocal<PackWind.State> STATE = ThreadLocal.withInitial(PackWind.State::new);
   private static final int TS = 4096;
   private static final float[] SIN_TABLE = new float[4098];
   private static final float TS_PER_RAD = 651.8986F;
   private static final int TN = 256;

   private PackWind() {
   }

   private static float fsin(float x) {
      float p = x * 651.8986F;
      int i = (int)p;
      if (p < i) {
         i--;
      }

      float f = p - i;
      int k = i & 4095;
      float a = SIN_TABLE[k];
      return a + (SIN_TABLE[k + 1] - a) * f;
   }

   private static float fcos(float x) {
      return fsin(x + (float) (Math.PI / 2));
   }

   static void animate(ByteBuffer rest, ByteBuffer out, int count, PackWind.Params pr) {
      PackWind.State st = STATE.get();
      PackWind.Tuft[] cache = st.cache;
      int epoch = ++st.epoch;
      long[] feKey = st.feKey;
      float[] feVal = st.feVal;
      float[] feF = st.feF;
      float[] feH = st.feH;
      long lastKey = -1L;
      PackWind.Tuft lastTuft = null;
      float t = pr.seconds * 1.0F * 0.28F;

      for (int i = 0; i < count; i++) {
         int b = i * 28;
         float px = rest.getFloat(b);
         float py = rest.getFloat(b + 4);
         float pz = rest.getFloat(b + 8);
         int seedByte = rest.get(b + 15) & 255;
         float uvx = rest.getFloat(b + 16);
         float uvy = rest.getFloat(b + 20);
         int lo = rest.getShort(b + 24) & '\uffff';
         int hi = rest.getShort(b + 26) & '\uffff';
         int qx = lo >> 8 & 127;
         int qz = hi >> 8 & 127;
         long fk = (long)Float.floatToRawIntBits(uvx) << 32 | Float.floatToRawIntBits(uvy) & 4294967295L;
         int fs = (int)(fk * -7046029254386353131L >>> 54);
         float f;
         float H;
         float fe;
         if (feKey[fs] == fk) {
            f = feF[fs];
            H = feH[fs];
            fe = feVal[fs];
         } else {
            float tuftRegion = (float)Math.floor(uvx * 0.25F);
            float tuftRem = uvx - tuftRegion * 4.0F;
            float tuftEdge = (float)Math.floor(tuftRem * 0.5F);
            f = tuftRem - tuftEdge * 2.0F;
            float rankQ = (float)Math.floor(uvy * 0.25F);
            H = uvy - rankQ * 4.0F;
            fe = !(f <= 0.0F) && !(H <= 0.0F) ? (float)Math.pow(f, mix(0.55F, 1.2F, smoothstep(0.4F, 0.7F, H))) : 0.0F;
            feKey[fs] = fk;
            feF[fs] = f;
            feH[fs] = H;
            feVal[fs] = fe;
         }

         if (!(f <= 0.0F) && !(H <= 0.0F)) {
            long key = qx | (long)qz << 7 | (long)seedByte << 14;
            PackWind.Tuft tf;
            if (key == lastKey && lastTuft != null) {
               tf = lastTuft;
            } else {
               int slot = (int)(key * -7046029254386353131L >>> 51) & 8191;
               tf = cache[slot];
               if (tf == null) {
                  tf = new PackWind.Tuft();
                  cache[slot] = tf;
               }

               if (tf.epoch != epoch || tf.key != key) {
                  tuft(tf, key, seedByte / 255.0F, qx, qz, t, pr);
                  tf.epoch = epoch;
               }

               lastKey = key;
               lastTuft = tf;
            }

            float u = f * H;
            float rootY = py - u;
            if (tf.cutH < 1.995F && (int)(uvx * 0.25F) <= 192 && (int)(uvy * 0.25F) < 16) {
               float ck = clamp(tf.cutH / Math.max(H, 0.02F), 0.0F, 1.0F);
               f *= ck;
               u *= ck;
               float wk = mix(1.0F, ck, 0.55F);
               float ccx0 = qx * 0.13385826F - 0.5F;
               float ccz0 = qz * 0.13385826F - 0.5F;
               px = ccx0 + (px - ccx0) * wk;
               pz = ccz0 + (pz - ccz0) * wk;
               fe = (float)Math.pow(f, mix(0.55F, 1.2F, smoothstep(0.4F, 0.7F, H)));
            }

            int plRegion = (int)(uvx * 0.25F);
            boolean mush = plRegion >= 336 && plRegion <= 371;
            boolean reed = plRegion >= 396;
            if (reed) {
               fe = (float)Math.pow(f, 2.4F);
            }

            float bx = tf.m * fe * 0.5F;
            float r = bx * tf.invCap;
            float r2 = r * r;
            float bend = bx * (float)(1.0 / Math.sqrt(Math.sqrt(1.0 + r2 * r2)));
            bend = clamp(bend + tf.breathe * fe, 0.0F, 1.5F);
            if (mush) {
               bend = 0.0F;
            } else if (reed) {
               bend = Math.min(bend, 0.42F);
            }

            float swC = fcos(tf.swayA * fe);
            float swS = fsin(tf.swayA * fe);
            float dx = tf.ldx * swC - tf.ldy * swS;
            float dz = tf.ldx * swS + tf.ldy * swC;
            if (tf.lie > 0.0F && !mush) {
               float lieD = 0.45F * (1.0F - clamp(f, 0.0F, 1.0F));
               float lieX = clamp((tf.lie - lieD) / (1.0F - lieD), 0.0F, 1.0F);
               bend = mix(bend, Math.max(bend, 1.52F), lieX * lieX * (3.0F - 2.0F * lieX));
               float side = clamp((tf.pnrx * (tf.wdx * 0.5F + tf.pdx * 0.5F) + tf.pnry * (tf.wdz * 0.5F + tf.pdz * 0.5F)) * 9.0F, -1.0F, 1.0F);
               float sq = (float)Math.sqrt(Math.max(0.0F, 1.0F - side * side));
               float aV = (float)Math.atan2(tf.pnry * side + tf.pnrx * sq, tf.pnrx * side - tf.pnry * sq);
               float aW = (float)Math.atan2(tf.wdz, tf.wdx);
               float dRef = aW - aV;
               dRef -= (float) (Math.PI * 2) * (float)Math.floor((dRef + (float) Math.PI) / (float) (Math.PI * 2));
               float dLd = (float)Math.atan2(dz, dx) - aW;
               dLd -= (float) (Math.PI * 2) * (float)Math.floor((dLd + (float) Math.PI) / (float) (Math.PI * 2));
               float aD = aV + (dRef + dLd) * (1.0F - tf.lieK);
               dx = fcos(aD);
               dz = fsin(aD);
            }

            float dl = (float)Math.sqrt(dx * dx + dz * dz);
            if (dl > 0.001F) {
               dx /= dl;
               dz /= dl;
            } else {
               dx = tf.pnrx;
               dz = tf.pnry;
            }

            float sa = fsin(bend);
            float ca = fcos(bend);
            float tx = px;
            float tz = pz;
            if (pr.curl > 0.01F) {
               int region = (int)(uvx * 0.25F);
               if (region >= 1 && region <= 192 && (int)(uvy * 0.25F) < 16) {
                  float cseed = seedByte / 255.0F;
                  float cMag = 0.55F + 0.45F * fract(cseed * 23.9F + 0.43F);
                  float cDir = fract(cseed * 61.7F + 0.17F) < 0.5F ? -1.0F : 1.0F;
                  float cA = cDir * cMag * 0.5F * pr.curl * f * (float)Math.sqrt(Math.sqrt(f)) * (1.0F - smoothstep(40.0F, 90.0F, tf.dist));
                  float cC = fcos(cA);
                  float cS = fsin(cA);
                  float ccx = qx * 0.13385826F - 0.5F;
                  float ccz = qz * 0.13385826F - 0.5F;
                  float cox = px - ccx;
                  float coz = pz - ccz;
                  tx = ccx + cox * cC - coz * cS;
                  tz = ccz + cox * cS + coz * cC;
               }
            }

            int o = i * KjGpu.PACK_STRIDE;
            out.putFloat(o, tx + dx * (u * sa));
            out.putFloat(o + 4, rootY + u * ca);
            out.putFloat(o + 8, tz + dz * (u * sa));
         } else {
            int o0 = i * KjGpu.PACK_STRIDE;
            out.putFloat(o0, px).putFloat(o0 + 4, py).putFloat(o0 + 8, pz);
         }
      }
   }

   static void animatePlants(ByteBuffer rest, ByteBuffer out, int count, PackWind.Params pr) {
      PackWind.State st = STATE.get();
      PackWind.Tuft[] cache = st.cache;
      int epoch = ++st.epoch;
      long[] plKey = st.plKey;
      float[] plVal = st.plVal;
      long lastKey = -1L;
      PackWind.Tuft lastTuft = null;
      float t = pr.seconds * 0.28F;

      for (int i = 0; i < count; i++) {
         int b = i * 44;
         float px = rest.getFloat(b);
         float py = rest.getFloat(b + 4);
         float pz = rest.getFloat(b + 8);
         int lo = rest.getShort(b + 24) & '\uffff';
         int hi = rest.getShort(b + 26) & '\uffff';
         float f = rest.getFloat(b + 28);
         float H = rest.getFloat(b + 32);
         float seed = rest.getFloat(b + 36);
         float amp = rest.getFloat(b + 40);
         int o = i * KjGpu.PACK_STRIDE;
         if (!(f <= 0.0F) && !(H <= 0.0F) && !(amp <= 0.0F)) {
            int qx = lo >> 8 & 127;
            int qz = hi >> 8 & 127;
            long fk = (long)Float.floatToRawIntBits(f) << 32 | Float.floatToRawIntBits(H) & 4294967295L;
            int fs = (int)(fk * -7046029254386353131L >>> 54);
            float fe;
            if (plKey[fs] == fk) {
               fe = plVal[fs];
            } else {
               fe = (float)Math.pow(f, mix(0.55F, 1.2F, smoothstep(0.4F, 0.7F, H)));
               plKey[fs] = fk;
               plVal[fs] = fe;
            }

            int seedByte = Math.max(0, Math.min(255, (int)(seed * 255.0F + 0.5F)));
            long key = qx | (long)qz << 7 | (long)seedByte << 14;
            PackWind.Tuft tf;
            if (key == lastKey && lastTuft != null) {
               tf = lastTuft;
            } else {
               int slot = (int)(key * -7046029254386353131L >>> 51) & 8191;
               tf = cache[slot];
               if (tf == null) {
                  tf = new PackWind.Tuft();
                  cache[slot] = tf;
               }

               if (tf.epoch != epoch || tf.key != key) {
                  tuft(tf, key, seedByte / 255.0F, qx, qz, t, pr);
                  tf.epoch = epoch;
               }

               lastKey = key;
               lastTuft = tf;
            }

            float u = f * H;
            float rootY = py - u;
            float bx = tf.m * fe * 0.5F;
            float r = bx * tf.invCap;
            float r2 = r * r;
            float bend = bx * (float)(1.0 / Math.sqrt(Math.sqrt(1.0 + r2 * r2)));
            bend = clamp(bend + tf.breathe * fe, 0.0F, 1.5F);
            float swC = fcos(tf.swayA * fe);
            float swS = fsin(tf.swayA * fe);
            float dx = tf.ldx * swC - tf.ldy * swS;
            float dz = tf.ldx * swS + tf.ldy * swC;
            if (tf.lie > 0.0F) {
               float lieD = 0.45F * (1.0F - clamp(f, 0.0F, 1.0F));
               float lieX = clamp((tf.lie - lieD) / (1.0F - lieD), 0.0F, 1.0F);
               bend = mix(bend, Math.max(bend, 1.52F), lieX * lieX * (3.0F - 2.0F * lieX));
               float side = clamp((tf.pnrx * (tf.wdx * 0.5F + tf.pdx * 0.5F) + tf.pnry * (tf.wdz * 0.5F + tf.pdz * 0.5F)) * 9.0F, -1.0F, 1.0F);
               float sq = (float)Math.sqrt(Math.max(0.0F, 1.0F - side * side));
               float aV = (float)Math.atan2(tf.pnry * side + tf.pnrx * sq, tf.pnrx * side - tf.pnry * sq);
               float aW = (float)Math.atan2(tf.wdz, tf.wdx);
               float dRef = aW - aV;
               dRef -= (float) (Math.PI * 2) * (float)Math.floor((dRef + (float) Math.PI) / (float) (Math.PI * 2));
               float dLd = (float)Math.atan2(dz, dx) - aW;
               dLd -= (float) (Math.PI * 2) * (float)Math.floor((dLd + (float) Math.PI) / (float) (Math.PI * 2));
               float aD = aV + (dRef + dLd) * (1.0F - tf.lieK);
               dx = fcos(aD);
               dz = fsin(aD);
            }

            float dl = (float)Math.sqrt(dx * dx + dz * dz);
            if (dl > 0.001F) {
               dx /= dl;
               dz /= dl;
            } else {
               dx = tf.pnrx;
               dz = tf.pnry;
            }

            float sa = fsin(bend);
            float ca = fcos(bend);
            out.putFloat(o, px + dx * (u * sa) * amp);
            out.putFloat(o + 4, py + (rootY + u * ca - py) * amp);
            out.putFloat(o + 8, pz + dz * (u * sa) * amp);
         } else {
            out.putFloat(o, px).putFloat(o + 4, py).putFloat(o + 8, pz);
         }
      }
   }

   private static void tuft(PackWind.Tuft tf, long key, float seed, int qx, int qz, float t, PackWind.Params pr) {
      tf.key = key;
      float cx = qx * 0.13385826F - 0.5F;
      float cz = qz * 0.13385826F - 0.5F;
      float ax = pr.originX + cx;
      float az = pr.originZ + cz;
      float strength = pr.strength;
      float wdx = pr.dirGiven ? pr.wdx : 1.0F;
      float wdz = pr.dirGiven ? pr.wdz : 0.0F;
      float sdx = -wdz;
      float along = ax * wdx + az * wdz + pr.kAlong;
      float across = ax * sdx + az * wdx + pr.kAcross;
      float rr = along + 12.0F * sin(across * 0.014F + 0.9F) + 4.0F * sin(across * 0.031F - 1.3F);
      float wn = sin(ax * 0.093F + az * 0.071F + t * 0.19F + 1.1F * sin(az * 0.047F - t * 0.12F))
         * sin(ax * -0.057F + az * 0.088F - t * 0.13F + 0.9F * sin(ax * 0.039F + t * 0.1F));
      float wp = 1.1F * sin(across * 0.05F + along * 0.022F + t * 0.22F + 1.2F * sin(along * 0.035F - across * 0.018F + t * 0.15F))
         + 0.45F * sin(across * 0.08F - along * 0.04F - t * 0.33F);
      float axT = along - t * 3.0F;
      float cw1 = sin(across * 0.16F + axT * 0.07F + t * 0.35F + 1.4F * sin(axT * 0.1F - across * 0.09F + t * 0.21F));
      float cw2 = sin(across * -0.11F + axT * 0.13F - t * 0.28F + 1.1F * sin(across * 0.15F + axT * 0.08F + 1.7F));
      float cw = 0.7F * (cw1 + 0.7F * cw2);
      float cm1 = sin(across * 0.13F + axT * 0.05F + t * 0.3F + 1.5F * sin(across * 0.07F - axT * 0.11F - t * 0.17F));
      float cm2 = sin(across * -0.09F + axT * 0.11F - t * 0.23F + 1.2F * sin(across * 0.12F + axT * 0.06F + 2.0F));
      float cmask = smoothstep(-0.55F, 0.75F, 0.6F * cm1 + 0.4F * cm2);
      float g1 = sin(rr * 0.36F - t * 8.0F + wp + 1.5F * wn + cw);
      float g2 = sin(rr * 0.6F - t * 8.0F + across * 0.08F);
      float g3 = sin(rr * 0.25F - t * 5.6F - 0.6F * wp - 1.2F * wn + 0.7F * cw);
      float gmix = 0.65F * g1 + 0.35F * g3;
      float g4 = sin(rr * 0.11F - t * 3.4F + 0.7F * wp + 0.9F * wn);
      float g5 = sin(rr * 0.95F - t * 10.5F + 2.4F * wn + 2.2F * cw + across * 0.12F);
      float sa = 0.5F + 0.5F * sin(across * 0.045F - axT * 0.035F + t * 0.09F + 1.3F * sin(across * 0.03F + axT * 0.05F - t * 0.07F + 0.6F));
      float sb = 0.5F + 0.5F * sin(across * -0.052F + axT * 0.041F - t * 0.11F + 1.2F * sin(axT * 0.036F + across * 0.022F + 2.1F));
      float sizeW = 0.85F * smoothstep(0.4F, 0.85F, sa);
      float sizeF = 0.6F * smoothstep(0.5F, 0.92F, sb);
      float sizeB = Math.max(0.2F, 1.0F - sizeW - sizeF);
      gmix = (sizeB * gmix + sizeW * g4 + sizeF * g5) / (sizeB + sizeW + sizeF);
      float gust = (0.5F + 0.4F * sin(gmix * 1.35F)) * (0.7F + 0.6F * cmask);
      float env = 0.5F + 0.5F * sin(t * 0.37F + along * 0.018F + 2.0F * sin(t * 0.11F + across * 0.012F));
      float env2 = 0.5F + 0.5F * sin(t * 0.83F - along * 0.04F + 1.3F * sin(across * 0.03F + t * 0.29F));
      float gAmp = 0.55F + 0.75F * env * (0.55F + 0.45F * env2);
      float pat = 0.5F + 0.5F * sin(across * 0.075F + along * 0.034F - t * 0.45F + 1.3F * sin(across * 0.031F - along * 0.02F + t * 0.17F));
      float zA = sin(across * 0.046F + 1.5F * sin(along * 0.011F + t * 0.07F + across * 0.009F) + t * 0.11F + 0.6F);
      float zB = sin(across * 0.081F + along * 0.019F - t * 0.14F + 1.2F * sin(along * 0.027F - across * 0.021F + t * 0.09F) + 2.3F);
      float zC = sin(across * 0.021F - along * 0.012F + t * 0.05F + 1.0F * sin(across * 0.034F + along * 0.016F + 4.0F));
      float zone = mix(0.3F, 1.75F, smoothstep(0.12F, 0.88F, 0.5F + 0.5F * (0.45F * zA + 0.3F * zB + 0.25F * zC)));
      gust = gust * gAmp * (0.85F + 0.3F * pat) * zone * (0.88F + 0.24F * (0.5F + 0.5F * wn));
      gust = 0.16F + 0.84F * gust;
      float dLod = (float)Math.sqrt((pr.relX + cx) * (pr.relX + cx) + (pr.relZ + cz) * (pr.relZ + cz));
      tf.dist = dLod;
      float lod0 = Math.max(pr.lodWind, 16.0F);
      float stK = 0.0F;
      if (dLod < 150.0F) {
         float stU = across + 3.5F * sin(along * 0.22F + t * 0.9F) + 1.8F * sin(along * 0.47F - t * 1.7F + across * 0.05F);
         float stV = along * 0.055F - t * 0.8F;
         stK = (
               0.46F * sin(stU * 0.62F + 1.7F * sin(stV * 0.9F + 1.3F))
                  + 0.32F * sin(stU * 1.07F + 2.3F + 1.9F * sin(stV * 0.6F + 4.0F))
                  + 0.22F * sin(stU * 1.83F + 5.1F + 1.2F * sin(stV * 1.3F + 0.7F))
            )
            * (1.0F - smoothstep(90.0F, 150.0F, dLod));
      }

      gust = clamp(gust * (1.0F + 0.26F * stK), 0.0F, 1.3F);
      float wl = 1.0F - 0.9F * smoothstep(lod0, lod0 * 2.2F, dLod);
      float turb = 0.5F + 0.5F * g2;
      float breeze = 0.22F + 0.07F * sin(t * 2.2F + along * 0.4F);
      float push = (breeze + 0.95F * gust * (0.8F + 0.2F * turb)) * strength * 1.25F * (1.0F - 0.3F * smoothstep(lod0 * 3.0F, lod0 * 9.0F, dLod));
      float wi = clamp((zone * (0.55F + 0.45F * env) - 0.35F) / 0.9F, 0.0F, 1.0F);
      float ph = seed * (float) (Math.PI * 2);
      float swayA = 0.0F;
      float breathe = 0.0F;
      if (wl > 0.101F && strength > 0.001F) {
         float s1 = sin(t * (2.0F + 1.5F * fract(seed * 7.31F)) + ph + along * 0.45F);
         float s2 = sin(t * (0.9F + 0.6F * fract(seed * 3.7F)) + ph * 1.7F + along * 0.2F);
         float s3 = sin(t * (1.5F + 1.1F * fract(seed * 5.1F)) + ph * 0.7F + along * 0.35F);
         float sq = clamp(strength * 0.3F, 0.2F, 1.6F);
         float wv = wl * sq * (0.85F + 0.3F * env2) * (0.75F + 0.55F * wi) * 0.85F;
         float wa = 0.85F + 0.25F * env;
         swayA = (0.55F * s1 + 0.45F * s2) * 0.36F * wa * wv;
         breathe = (0.55F * s3 + 0.45F * s2) * 0.28F * wa * wv;
         float rmask = 0.65F
            + 0.7F
               * smoothstep(
                  -0.6F,
                  0.6F,
                  0.55F * sin(across * 0.17F - along * 0.06F - t * 0.27F + 1.3F * sin(across * 0.09F + along * 0.13F + t * 0.14F))
                     + 0.45F * sin(across * -0.1F + along * 0.12F + t * 0.22F + 1.1F * sin(along * 0.08F - across * 0.11F + 0.9F))
               );
         float roll = (
               0.6F * sin(t * 5.2F - along * 0.55F + 0.8F * wp + 1.3F * wn + 0.8F * cw)
                  + 0.4F * sin(t * 3.3F - along * 0.33F + 1.7F - 0.6F * wp - 1.0F * wn - 0.6F * cw)
            )
            * rmask;
         float rq = wl * (sq / 0.64F);
         swayA += 0.38F * roll * rq * (0.75F + 0.55F * wi) * 0.7F;
         breathe += 0.12F * roll * rq;
      }

      float scat = clamp(pr.scatter, 0.0F, 2.0F);
      swayA += (fract(seed * 53.7F) - 0.5F)
         * 2.0F
         * (1.3F + 0.5F * scat)
         * (1.0F - 0.35F * env)
         * (0.4F + 0.6F * wl)
         * (1.0F - clamp(0.6F - 0.45F * scat, 0.0F, 0.6F) * wi);
      float yawS = seed * (float) Math.PI;
      float paxx = fcos(yawS);
      float paxy = fsin(yawS);
      float pnrx = -paxy;
      float Wx = wdx * push;
      float Wy = wdz * push;
      float dn = Wx * pnrx + Wy * paxx;
      float da = Wx * paxx + Wy * paxy;
      Wx = pnrx * dn + paxx * (da * 0.35F);
      Wy = paxx * dn + paxy * (da * 0.35F);
      float wresp = Math.max(mix(1.0F, 0.4F + 1.2F * fract(seed * 43.7F + 0.61F), scat), 0.2F);
      Wx *= wresp;
      Wy *= wresp;
      float restSide = clamp((wdx * pnrx + wdz * paxx) * 4.0F, -1.0F, 1.0F);
      float rest = (0.45F + 0.65F * fract(seed * 91.7F)) * pr.lean * (0.6F + 0.4F * wi);
      float leanA = fract(seed * 37.13F + 0.31F) * (float) (Math.PI * 2);
      float rx = fcos(leanA);
      float ry = fsin(leanA);
      float rdw = Math.min(rx * wdx + ry * wdz, 0.0F);
      float rsup = clamp(0.7F - 0.55F * scat, 0.0F, 0.7F);
      rx -= wdx * rdw * rsup;
      ry -= wdz * rdw * rsup;
      float fall = fract(seed * 29.3F + 0.11F) >= 0.88F ? 1.0F : 0.0F;
      float ownM = (0.55F + 0.3F * scat) * rest * (1.0F - 0.5F * wi) + fall * scat * 0.9F * rest;
      float stiff = Math.max(mix(1.0F, 0.12F + 2.15F * (float)Math.pow(fract(seed * 71.9F + 0.27F), 1.5), scat), 0.04F);
      float Lx = (Wx + pnrx * (restSide * rest * 0.22F) + rx * ownM) * stiff;
      float Ly = (Wy + paxx * (restSide * rest * 0.22F) + ry * ownM) * stiff;
      float leanX = Math.max(pr.lean - 2.0F, 0.0F);
      float m = (float)Math.sqrt(Lx * Lx + Ly * Ly);
      tf.m = m;
      tf.ldx = m > 1.0E-4F ? Lx / m : pnrx;
      tf.ldy = m > 1.0E-4F ? Ly / m : paxx;
      tf.swayA = swayA;
      tf.breathe = breathe;
      tf.bCap = Math.min(0.95F + 0.25F * leanX, 1.5F);
      tf.invCap = 1.0F / tf.bCap;
      tf.pnrx = pnrx;
      tf.pnry = paxx;
      tf.wdx = wdx;
      tf.wdz = wdz;
      tf.lie = 0.0F;
      tf.lieK = 0.0F;
      tf.cutH = 2.0F;
      if (pr.trail != null) {
         float dist = (float)Math.sqrt((pr.relX + cx) * (pr.relX + cx) + (pr.relZ + cz) * (pr.relZ + cz));
         float win = 1.0F - smoothstep(22.0F, 28.0F, dist);
         float cwin = 1.0F - smoothstep(50.0F, 58.0F, dist);
         if (cwin > 0.0F) {
            float u = fract(ax / 128.0F) * 256.0F - 0.5F;
            float v = fract(az / 128.0F) * 256.0F - 0.5F;
            float r = sample(pr.trail, u, v, 0);
            float h1 = fract(ax * 0.1031F);
            float h2 = fract(az * 0.1031F);
            float hd = h1 * (h2 + 33.33F) + h2 * (h1 + 33.33F) + h1 * (h1 + 33.33F);
            float var125 = h1 + hd;
            h2 += hd;
            float var130 = h1 + hd;
            float thr = 0.32F + 0.46F * fract((var125 + h2) * var130);
            tf.lie = smoothstep(0.05F, thr, r) * win;
            tf.lieK = smoothstep(0.0F, 0.5F, tf.lie);
            float gx = sample(pr.trail, u, v, 1) * 2.0F - 1.0F;
            float gz = sample(pr.trail, u, v, 2) * 2.0F - 1.0F;
            float gl = (float)Math.sqrt(gx * gx + gz * gz);
            tf.pdx = gl > 0.001F ? gx / gl : 0.0F;
            tf.pdz = gl > 0.001F ? gz / gl : 0.0F;
            tf.cutH = mix(2.0F, sample(pr.trail, u, v, 3) * 2.0F, cwin);
         }

         if (pr.imp != null) {
            float[] acc = tf.impAcc;
            acc[0] = 0.0F;
            acc[1] = 0.0F;
            float relx = pr.relX + cx;
            float relz = pr.relZ + cz;

            for (int i = 0; i < 6; i++) {
               impactPush(pr.imp, i, relx, relz, seed, acc);
            }

            float impL = (float)Math.sqrt(acc[0] * acc[0] + acc[1] * acc[1]);
            if (impL > 0.001F) {
               float impLie = 1.0F - (float)Math.exp(-1.5F * impL);
               float sx = tf.pdx * tf.lie + acc[0] / impL * impLie;
               float sz = tf.pdz * tf.lie + acc[1] / impL * impLie;
               float sl = (float)Math.sqrt(sx * sx + sz * sz);
               if (sl > 0.001F) {
                  tf.pdx = sx / sl;
                  tf.pdz = sz / sl;
               }

               tf.lie = 1.0F - (1.0F - tf.lie) * (1.0F - impLie);
               tf.lieK = smoothstep(0.0F, 0.5F, tf.lie);
            }
         }
      }
   }

   private static float shapeReach(int kind) {
      switch (kind) {
         case 0:
            return 4.0F;
         case 1:
            return 8.0F;
         case 2:
            return 12.0F;
         case 3:
            return 12.0F;
         case 4:
            return 28.0F;
         case 5:
            return 42.0F;
         case 6:
            return 60.0F;
         default:
            return 3.0F;
      }
   }

   private static float shapeSpeed(int kind) {
      switch (kind) {
         case 0:
            return 3.2F;
         case 1:
            return 4.5F;
         case 2:
            return 6.0F;
         case 3:
            return 8.0F;
         case 4:
            return 10.0F;
         case 5:
            return 12.0F;
         case 6:
            return 14.0F;
         default:
            return 2.4F;
      }
   }

   private static float shapeStay(int kind) {
      switch (kind) {
         case 0:
            return 0.2F;
         case 1:
            return 0.25F;
         case 2:
            return 0.35F;
         case 3:
            return 0.15F;
         case 4:
            return 0.25F;
         case 5:
            return 0.35F;
         case 6:
            return 0.45F;
         default:
            return 0.15F;
      }
   }

   private static void impactPush(float[] u, int i, float relx, float relz, float seed, float[] acc) {
      float evx = u[i * 4];
      float evz = u[i * 4 + 1];
      float age = u[i * 4 + 2];
      if (!(age < 0.0F)) {
         float evw = u[i * 4 + 3];
         int kind = (int)Math.floor(evw);
         float amp = evw - kind;
         float reach = shapeReach(kind);
         float speed = shapeSpeed(kind);
         float dx = relx - evx;
         float dz = relz - evz;
         float r = (float)Math.sqrt(dx * dx + dz * dz);
         if (!(r >= reach * 1.2F)) {
            float ang = r > 0.05F ? (float)Math.atan2(dz, dx) : 0.0F;
            float p1 = 6.2832F * fract(amp * 91.7F + kind * 0.37F);
            float p2 = 6.2832F * fract(amp * 53.3F + kind * 0.61F);
            float p3 = 6.2832F * fract(amp * 17.9F + kind * 0.13F);
            float lobes = 0.05F * sin(2.0F * ang + p1) + 0.03F * sin(3.0F * ang + p2) + 0.02F * sin(5.0F * ang + p3);
            float rWob = 0.03F * sin(dx * 0.45F + p2) * sin(dz * 0.38F + p3);
            float rrad = r * (1.0F + lobes + rWob);
            if (!(rrad >= reach)) {
               float tau = age - Math.max(rrad - 0.14F * reach, 0.0F) / speed;
               if (!(tau <= 0.0F)) {
                  float easeIn = smoothstep(0.0F, 0.04F, tau);
                  float rate = 7.0F + 3.0F * fract(seed * 17.3F);
                  float whip = (float)Math.exp(-5.0F * tau) * sin(rate * tau) * 2.2F;
                  float stay = shapeStay(kind) * (float)Math.exp(-0.9F * tau);
                  float fr = 1.0F - smoothstep(0.0F, reach, rrad);
                  float nearK = fr * (0.4F + 0.6F * fr);
                  float endA = Math.max(2.6F, reach / speed + 0.8F);
                  float endK = 1.0F - smoothstep(endA, endA + 1.6F, age);
                  float dirK = 1.0F + 0.08F * sin(3.0F * ang + p3 + 0.9F);
                  float push = amp * 1.5F * dirK * nearK * easeIn * endK * (0.8F * whip + stay);
                  if (r > 0.05F) {
                     acc[0] += dx / r * push;
                     acc[1] += dz / r * push;
                  } else {
                     acc[0] += push;
                  }
               }
            }
         }
      }
   }

   private static float sample(byte[] px, float u, float v, int ch) {
      int x0 = (int)Math.floor(u);
      int y0 = (int)Math.floor(v);
      float fx = u - x0;
      float fy = v - y0;
      int xa = Math.floorMod(x0, 256);
      int xb = Math.floorMod(x0 + 1, 256);
      int ya = Math.floorMod(y0, 256);
      int yb = Math.floorMod(y0 + 1, 256);
      float a = (px[(ya * 256 + xa) * 4 + ch] & 255) * 0.003921569F;
      float b = (px[(ya * 256 + xb) * 4 + ch] & 255) * 0.003921569F;
      float c = (px[(yb * 256 + xa) * 4 + ch] & 255) * 0.003921569F;
      float d = (px[(yb * 256 + xb) * 4 + ch] & 255) * 0.003921569F;
      return mix(mix(a, b, fx), mix(c, d, fx), fy);
   }

   private static float sin(float x) {
      return fsin(x);
   }

   private static float fract(float x) {
      return x - (float)Math.floor(x);
   }

   private static float mix(float a, float b, float t) {
      return a + (b - a) * t;
   }

   private static float clamp(float v, float lo, float hi) {
      return v < lo ? lo : (v > hi ? hi : v);
   }

   private static float smoothstep(float e0, float e1, float x) {
      float t = clamp((x - e0) / (e1 - e0), 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   static {
      for (int i = 0; i < SIN_TABLE.length; i++) {
         SIN_TABLE[i] = (float)Math.sin(i * 0.0015339807878856412);
      }
   }

   record Params(
      float seconds,
      float strength,
      float lean,
      float wdx,
      float wdz,
      boolean dirGiven,
      float kAlong,
      float kAcross,
      float originX,
      float originZ,
      float relX,
      float relZ,
      float lodWind,
      byte[] trail,
      float curl,
      float scatter,
      float[] imp
   ) {
   }

   private static final class State {
      final PackWind.Tuft[] cache = new PackWind.Tuft[8192];
      final long[] feKey = new long[1024];
      final float[] feVal = new float[1024];
      final float[] feF = new float[1024];
      final float[] feH = new float[1024];
      final long[] plKey = new long[1024];
      final float[] plVal = new float[1024];
      int epoch = 0;

      State() {
         Arrays.fill(this.feKey, -1L);
         Arrays.fill(this.plKey, -1L);
      }
   }

   private static final class Tuft {
      long key = -1L;
      int epoch = -1;
      float m;
      float ldx;
      float ldy;
      float swayA;
      float breathe;
      float bCap;
      float invCap;
      float pnrx;
      float pnry;
      float lie;
      float lieK;
      float pdx;
      float pdz;
      float wdx;
      float wdz;
      float dist;
      float cutH = 2.0F;
      final float[] impAcc = new float[2];
   }
}
