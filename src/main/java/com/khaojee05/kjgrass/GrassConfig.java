package com.khaojee05.kjgrass;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

public final class GrassConfig {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   public int configVersion = 5;
   static final float DENSITY_BASE = 1.05F;
   static final float LEAN_BASE = 3.016F;
   static final float LEAN_SCATTER_REF = 3.77F;
   static final float TWIST_BASE = 0.75F;
   static final float WIND_BASE = 2.145F;
   static final float SPEED_BASE = 1.58F;
   public boolean enabled = true;
   public boolean pixelStyle = true;
   public boolean drawStyle = true;
   public boolean drawDense = true;
   public boolean drawPixel = false;
   public int drawPreset = 1;
   public float groundMoss = 1.0F;
   public boolean packGrass = false;
   public boolean windOn = true;
   public boolean wetGrass = true;
   public boolean modPlantWind = true;
   public boolean biomePlants = true;
   public boolean texMesh = true;
   public float density = 1.05F;
   public float clumpSize = 1.0F;
   public float colorVariation = 1.0F;
   public float brightness = 1.0F;
   public float height = 1.0F;
   public float heightRandom = 1.0F;
   public float lean = 3.016F;
   public float leafCurl = 0.75F;
   public float wallTaper = 1.0F;
   public float windStrength = 2.145F;
   public float windSpeed = 1.58F;
   public boolean weatherWind = true;
   public int windDirection = 90;
   public boolean livingWindSync = true;
   public boolean ambient = true;
   public boolean trample = true;
   public float recoverSeconds = 6.0F;
   public int renderChunks = 32;
   public float nearDetail = 1.0F;
   public transient int viewChunks = 32;
   public int renderDistance = 128;
   public int nearDistance = 32;
   private static final float[] BOUND_FRAC = new float[]{0.125F, 0.21875F, 0.34375F, 0.5F, 0.6875F};
   static final float WIND_LOD = 52.0F;
   private transient float[] boundCache;
   private transient int boundFor = -1;
   private transient float boundNear = -1.0F;
   public boolean shaderPackFallback = true;
   public static final List<GrassConfig.Opt> OPTIONS = List.of(
      new GrassConfig.Opt("density", "Density", 0.2F, 2.4F, c -> c.density / 1.05F, (c, v) -> c.density = v * 1.05F),
      new GrassConfig.Opt("grasssize", "Grass size", 0.5F, 2.0F, c -> c.clumpSize, (c, v) -> c.clumpSize = v),
      new GrassConfig.Opt("colorvar", "Color variation", 0.0F, 2.0F, c -> c.colorVariation, (c, v) -> c.colorVariation = v),
      new GrassConfig.Opt("brightness", "Brightness", 0.5F, 1.5F, c -> c.brightness, (c, v) -> c.brightness = v),
      new GrassConfig.Opt("height", "Height", 0.4F, 2.5F, c -> c.height, (c, v) -> c.height = v),
      new GrassConfig.Opt("heightvar", "Height variation", 0.0F, 2.0F, c -> c.heightRandom, (c, v) -> c.heightRandom = v),
      new GrassConfig.Opt("lean", "Lean", 0.0F, 2.5F, c -> c.lean / 3.016F, (c, v) -> c.lean = v * 3.016F),
      new GrassConfig.Opt("curl", "Grass twist", 0.0F, 2.67F, c -> c.leafCurl / 0.75F, (c, v) -> c.leafCurl = v * 0.75F),
      new GrassConfig.Opt("walltaper", "Wall tapering", 0.0F, 1.0F, c -> c.wallTaper, (c, v) -> c.wallTaper = v),
      new GrassConfig.Opt("wind", "Wind strength", 0.0F, 2.0F, c -> c.windStrength / 2.145F, (c, v) -> c.windStrength = v * 2.145F),
      new GrassConfig.Opt("windspeed", "Wind speed", 0.0F, 2.0F, c -> c.windSpeed / 1.58F, (c, v) -> c.windSpeed = v * 1.58F),
      new GrassConfig.Opt("renderdist", "Grass distance (chunks)", 4.0F, 48.0F, c -> (float)c.renderChunks, (c, v) -> c.renderChunks = Math.round(v)),
      new GrassConfig.Opt("neardetail", "Close-up detail", 0.3F, 1.5F, c -> c.nearDetail, (c, v) -> c.nearDetail = v),
      new GrassConfig.Opt("groundmoss", "Ground moss", 0.0F, 1.5F, c -> c.groundMoss, (c, v) -> c.groundMoss = v),
      new GrassConfig.Opt("recover", "Grass recovery (s)", 1.0F, 30.0F, c -> c.recoverSeconds, (c, v) -> c.recoverSeconds = v)
   );

   public boolean plantsPixel() {
      return this.drawStyle && !this.pixelStyle ? this.drawPixel : this.pixelStyle;
   }

   public float heightSpread() {
      return 2.0F * this.heightRandom;
   }

   public float rangeBlocks() {
      return Math.max(2, Math.min(this.renderChunks, this.viewChunks)) * 16.0F;
   }

   public float tierBoundary(int i) {
      int rc = Math.max(4, this.renderChunks);
      float[] b = this.boundCache;
      if (b == null || this.boundFor != rc || this.boundNear != this.nearDetail) {
         b = new float[BOUND_FRAC.length];
         float prev = 0.0F;

         for (int k = 0; k < b.length; k++) {
            prev = Math.max(k == 0 ? 20.0F : prev + 16.0F, BOUND_FRAC[k] * rc * 16.0F * (k == 0 ? this.nearDetail : 1.0F));
            b[k] = prev;
         }

         this.boundCache = b;
         this.boundFor = rc;
         this.boundNear = this.nearDetail;
      }

      return b[Math.max(0, Math.min(b.length - 1, i))];
   }

   public float fadeEnd() {
      return Math.max(24.0F, this.rangeBlocks() - 4.0F);
   }

   public float fadeStart() {
      return Math.max(this.fadeEnd() * 0.85F, this.fadeEnd() - 40.0F);
   }

   public float curlAmount() {
      float c = clamp(this.leafCurl, 0.0F, 2.0F);
      return c <= 1.0F ? c : 1.0F + (c - 1.0F) * 1.8F;
   }

   public float windFlag() {
      return (this.trample ? 1.0F : 0.0F) + 0.1F * this.curlAmount();
   }

   public float leanScatter() {
      return clamp(this.lean / 3.77F, 0.0F, 2.0F);
   }

   public float lodFlag() {
      return 52.0F + 0.2F * this.leanScatter();
   }

   public GrassConfig copy() {
      return (GrassConfig)GSON.fromJson(GSON.toJson(this), GrassConfig.class);
   }

   public void sanitize() {
      this.density = clamp(this.density, 0.1F, 4.0F);
      this.clumpSize = clamp(this.clumpSize, 0.3F, 3.0F);
      this.lean = clamp(this.lean, 0.0F, 7.6F);
      this.leafCurl = clamp(this.leafCurl, 0.0F, 2.0F);
      this.wallTaper = clamp(this.wallTaper, 0.0F, 1.0F);
      this.colorVariation = clamp(this.colorVariation, 0.0F, 2.0F);
      this.groundMoss = clamp(this.groundMoss, 0.0F, 1.5F);
      this.drawPreset = Math.max(0, Math.min(2, this.drawPreset));
      this.height = clamp(this.height, 0.2F, 3.0F);
      this.heightRandom = clamp(this.heightRandom, 0.0F, 3.0F);
      this.brightness = clamp(this.brightness, 0.3F, 1.6F);
      this.windStrength = clamp(this.windStrength, 0.0F, 7.0F);
      this.windSpeed = clamp(this.windSpeed, 0.0F, 4.0F);
      this.renderChunks = Math.max(4, Math.min(48, this.renderChunks));
      this.nearDetail = clamp(this.nearDetail, 0.3F, 1.5F);
      this.recoverSeconds = clamp(this.recoverSeconds, 0.5F, 60.0F);
   }

   private static float clamp(float v, float lo, float hi) {
      return Math.max(lo, Math.min(hi, v));
   }

   private static Path path() {
      return KJGrassClient.platform.configDir().resolve("kjgrass.json");
   }

   public static GrassConfig load() {
      GrassConfig cfg = new GrassConfig();

      try {
         Path p = path();
         if (Files.exists(p)) {
            GrassConfig read = (GrassConfig)GSON.fromJson(Files.readString(p), GrassConfig.class);
            if (read != null) {
               if (read.configVersion < 3) {
                  cfg.enabled = read.enabled;
                  cfg.trample = read.trample;
                  cfg.recoverSeconds = read.recoverSeconds;
                  cfg.renderDistance = read.renderDistance;
                  cfg.nearDistance = read.nearDistance;
                  cfg.shaderPackFallback = read.shaderPackFallback;
               } else {
                  cfg = read;
                  if (read.configVersion < 5 && read.nearDistance == 12) {
                     read.nearDistance = 24;
                  }

                  if (read.configVersion < 6 && read.nearDistance == 24) {
                     read.nearDistance = 32;
                  }

                  if (read.configVersion < 10) {
                     read.heightRandom /= 2.0F;
                  }

                  if (read.configVersion < 9) {
                     read.colorVariation /= 0.8F;
                  }

                  if (read.configVersion < 11) {
                     read.livingWindSync = true;
                  }

                  if (read.configVersion < 12) {
                     read.pixelStyle = true;
                  }
               }
            }
         }
      } catch (Exception var3) {
         KJGrassClient.LOGGER.warn("Could not read kjgrass.json, using defaults", var3);
      }

      cfg.configVersion = 12;
      cfg.sanitize();
      cfg.save();
      return cfg;
   }

   public void save() {
      try {
         Files.writeString(path(), GSON.toJson(this));
      } catch (IOException var2) {
         KJGrassClient.LOGGER.warn("Could not write kjgrass.json", var2);
      }
   }

   public record Opt(String key, String label, float min, float max, Function<GrassConfig, Float> get, BiConsumer<GrassConfig, Float> set) {
   }
}
