package com.khaojee05.kjgrass;

import java.util.Base64;
import java.util.zip.Inflater;

final class DrawPresets {
   static final int COUNT = 2;
   private static final String[] P1 = new String[]{
      "000000000000000000000000",
      "000000000000000000000000",
      "000000000000000000000000",
      "000000000000000000000000",
      "000000000000000000000000",
      "000000000000000000000000",
      "000000000000000000000000",
      "00000000000c000000000000",
      "00000000000f000000000000",
      "00000000000fc00000000000",
      "000000000007e00000000000",
      "000000000003e00000000000",
      "000000000003f80000000000",
      "000000000003fc0000000000",
      "000000000003fe0000000000",
      "000000000001fe0000000000",
      "000000000001ff0000000000",
      "000000000001ff8000000000",
      "0000001c0001ffc000000000",
      "0000001f0000ffc000000000",
      "0000001f8000ffe000000000",
      "0000000fc000ffe000000000",
      "0000000fe000ffe000000000",
      "00000007f0007fe000000000",
      "00000007f8007fe000000000",
      "00000007f8007fe000000000",
      "00000003f8007fe000000000",
      "00000003fc007fe000000000",
      "00000001fc007fe000000000",
      "00000001fe007ff000000000",
      "00000000ff007ff030000000",
      "00000000ff007ff030000000",
      "00000000ff007ff030000000",
      "00000000ff007fe070000000",
      "00000000ff007fe070000000",
      "00000000ff807fe070180000",
      "00000080ff807fe070380000",
      "000001c0ff807fe0f0380000",
      "000001e07f807fe0f0380000",
      "000001e07f807fc0f03c0000",
      "000001e07f807fc0f03c0000",
      "000001f87f807fc1f03c0000",
      "000001f87f807f81f03c0000",
      "000001fc3f807f83e03c0000",
      "000001fc3f807f03e03c0000",
      "000001fc3f807f03e03c0000",
      "000001fe3fc07f07e03c0000",
      "000001fe1fe0ff0fe07c0000",
      "000001fe1fe0ff0fc07c0000",
      "000001fe1fe0ff0fc07e0000",
      "000001ff1ff0ff1f807e0000",
      "000041ff1ff1ff1f807e0000",
      "0000c0ff1ff1ff3f807e0000",
      "0000c0ff0ff3fe7f807e0000",
      "0000e07f0ff3feff80ff0000",
      "0000e03f0ff3feff01ff0000",
      "0000e03f8ff3ffff03ff0000",
      "0000e03fcff3ffff07ff0000",
      "0000f83feff3ffff7fff0000",
      "00007c7ffff7ffffffff0000",
      "00007c7ffff7ffffffff0000",
      "00007e7fffffffffffff0000",
      "00007fffffffffffffff0000",
      "00006fffffffffffffff0000"
   };
   private static final String[] P2 = new String[]{
      "000000000000000000000000",
      "000000000000000000000000",
      "000000000000000000000000",
      "000000040000104080000000",
      "00000004000010c080000000",
      "00000004000010c080000000",
      "00000006000030c0c0000000",
      "00000002000021c0c0000004",
      "00000002000021c0c0000008",
      "00000003000061c1c0000018",
      "0200200300006381c0000030",
      "030020030000e381c0000060",
      "011010038001c381e00000e0",
      "089018018001c381e00001c0",
      "0cd818018003c381e0000380",
      "0c6c0c058003c781e0400700",
      "0c7c0c05c007c781e0400f00",
      "0e3e0e0dc007c7c1e0801e00",
      "063e071dc007c7c1e1801c00",
      "061f071dc00f87c1e1003800",
      "175f07bdc00f8741e3007800",
      "0f2f83bdc00f8761e3007000",
      "0f3f83bce21f8761e602e000",
      "079f83fce31f8761ce05e000",
      "038fc1fce39f8f61cc0dc000",
      "038fc1fce29f8f61cc3bc004",
      "03c7e1fce6ff8f71dc738008",
      "01c3e0fce67f8f71f8778018",
      "01e3e0fce67f8f71f8e70030",
      "01f1e0fce67b8f31f9ef0070",
      "00f9f07ef63b8f31f3ee0060",
      "02fcf07ef67b8f33f3fe00e0",
      "03fc707ef67fcf33f77c00c0",
      "03fe707efe7fcf33ee7c01c0",
      "01fe787efe7fce33ec7c0380",
      "01ff383efe7fce73fcf80380",
      "10ff383ffe7fcf77f8f80700",
      "38ffb83ffeffcf77f8f04700",
      "1cfffc3ffcffcf7ff0f08600",
      "0e7ffc3fdee7cf7ff0f18e00",
      "0f7ffe1fdee7cf7fe0f30c00",
      "07fffe1fdee7cf7fe1e61c4c",
      "23fffe1fdfe7ef7fc1ee3cd8",
      "33fffe1fdfe7ef7fc1ec39b8",
      "39ffff1fdfe3ef7fc1fc79f0",
      "1dffff1fffe3ef7fc1f8fbe0",
      "0fffff1fffe3efffc3f8ffc0",
      "07ffff0fffe3efffc3f1ffc0",
      "07ffff8ff7e3efffc3f1ff80",
      "03ffff8ff7e3ffffc3e3ff80",
      "03ffff8ff7f3ffffc7e3ff80",
      "01ffff8fe7fbffffc7c7ff84",
      "00ffff8fe7fbffffc7c7ff1c",
      "00ffffcfe7fbffffc7cfff38",
      "007fffcfe7ffffffcf8fff70",
      "003fffcff7ffffffcf8fffe0",
      "003fffcff7ffffff4f9fffc0",
      "001fffcff7ffffff4f9fffc0",
      "001fffcff7ffffff7f9fff80",
      "000fffcfffffffff7f9fff00",
      "000fffefffffffff7fbffe00",
      "0007ffeffffffffe7fbffe00",
      "0007ffeffffffffe7fbffc00",
      "0007ffeffffffffe7ffffc00"
   };
   static final int HI_K = 6;
   private static final String[] HI2 = new String[]{
      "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"
   };
   private static float[] hi2;

   static boolean isPreset(byte[] m, int n) {
      if (m == null) {
         return false;
      } else {
         byte[] cells = mask(n);
         if (cells != null && cells.length == m.length) {
            for (int i = 0; i < cells.length; i++) {
               if (cells[i] != 0 != (m[i] != 0)) {
                  return false;
               }
            }

            return true;
         } else {
            return false;
         }
      }
   }

   static synchronized float[] hiAlphaFor(byte[] m, int n) {
      if (n != 2 || !isPreset(m, 2)) {
         return null;
      } else {
         if (hi2 == null) {
            try {
               StringBuilder sb = new StringBuilder();

               for (String c : HI2) {
                  sb.append(c);
               }

               byte[] z = Base64.getDecoder().decode(sb.toString());
               int w = 576;
               int h = 384;
               byte[] raw = new byte[221184];
               Inflater inf = new Inflater();
               inf.setInput(z);
               int got = 0;

               while (got < raw.length && !inf.finished()) {
                  int k = inf.inflate(raw, got, raw.length - got);
                  if (k <= 0 && (inf.needsInput() || inf.needsDictionary())) {
                     break;
                  }

                  got += k;
               }

               inf.end();
               if (got != raw.length) {
                  return null;
               }

               float[] a = new float[221184];

               for (int i = 0; i < a.length; i++) {
                  a[i] = (raw[i] & 255) / 255.0F;
               }

               hi2 = a;
            } catch (Throwable var11) {
               return null;
            }
         }

         return hi2;
      }
   }

   private DrawPresets() {
   }

   static byte[] mask(int n) {
      String[] rows = n == 1 ? P1 : (n == 2 ? P2 : null);
      if (rows != null && rows.length == 64) {
         byte[] m = new byte[6144];

         for (int y = 0; y < 64; y++) {
            String r = rows[y];

            for (int i = 0; i < 24; i++) {
               int d = Character.digit(r.charAt(i), 16);

               for (int b = 0; b < 4; b++) {
                  if ((d & 8 >> b) != 0) {
                     m[y * 96 + i * 4 + b] = -1;
                  }
               }
            }
         }

         return m;
      } else {
         return null;
      }
   }
}
