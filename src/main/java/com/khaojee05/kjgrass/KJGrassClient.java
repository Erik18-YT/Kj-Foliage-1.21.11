package com.khaojee05.kjgrass;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.InputConstants.Type;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.blaze3d.systems.RenderPass;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.BiConsumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping.Category;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class KJGrassClient {
   public static final String MOD_ID = "kjgrass";
   public static final Logger LOGGER = LoggerFactory.getLogger("KJ Grass");
   public static Platform platform;
   public static GrassConfig config;
   public static GrassManager manager;
   public static TrailField trail;
   public static AmbientField ambient;
   public static ImpactField impact;
   public static KeyMapping openSettingsKey;
   private static volatile long mainPrepareNanos = 0L;
   private static volatile long mainDrawNanos = 0L;
   private static long lastFail = 0L;
   static volatile boolean rebuildOnBlock = true;
   static volatile long lastBlockChangeNanos = 0L;

   private KJGrassClient() {
   }

   public static Identifier keyCategoryId() {
      return Identifier.fromNamespaceAndPath("kjgrass", "main");
   }

   public static void init(Platform p, Category category) {
      platform = p;
      config = GrassConfig.load();
      trail = new TrailField();
      ambient = new AmbientField();
      impact = new ImpactField();
      manager = new GrassManager();
      openSettingsKey = new KeyMapping("key.kjgrass.config", Type.KEYBOARD, 10, category);
   }

   public static void onResourceReload(ResourceManager resourceManager) {
      PackTint.reload(resourceManager);
      GroundBlend.reload();
      if (manager != null) {
         manager.markAllDirty();
         manager.plants.markAllDirty();
      }
   }

   public static void onClientTick(Minecraft client) {
      while (openSettingsKey.consumeClick()) {
         if (client.gui.screen() == null) {
            client.gui.setScreen(new GrassConfigScreen(null));
         }
      }

      trail.init();
      trail.tick(client, config);
      manager.tick(client, config);
      manager.plants.tick(client, config);
      ambient.tick(client, config);
   }

   public static void onPrepare(CameraRenderState camera) {
      if (manager != null) {
         try {
            manager.prepare(camera);
         } catch (Throwable var2) {
            failed("prepare", var2);
         }
      }
   }

   public static void onDraw(RenderPass pass) {
      if (manager != null) {
         try {
            manager.draw(pass);
         } catch (Throwable var2) {
            failed("draw", var2);
         }
      }
   }

   public static void onMainPrepare(CameraRenderState camera) {
      if (manager != null && config != null && config.enabled) {
         mainPrepareNanos = System.nanoTime();
         onPrepare(camera);
      }
   }

   public static void onMainDraw(RenderPass pass) {
      long now = System.nanoTime();
      if (now - mainPrepareNanos <= 1000000000L) {
         mainDrawNanos = now;
         onDraw(pass);
      }
   }

   public static boolean mainHookActive() {
      return System.nanoTime() - mainDrawNanos < 1000000000L;
   }

   public static void renderInOwnPass(RenderTarget target, CameraRenderState camera) {
      if (manager != null && config != null && config.enabled && !mainHookActive()) {
         onPrepare(camera);
         if (manager.hasFrame()) {
            try {
               RenderPass pass = RenderSystem.getDevice()
                  .createCommandEncoder()
                  .createRenderPass(() -> "KJ Foliage", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty());

               try {
                  manager.draw(pass);
               } catch (Throwable var6) {
                  if (pass != null) {
                     try {
                        pass.close();
                     } catch (Throwable var5) {
                        var6.addSuppressed(var5);
                     }
                  }

                  throw var6;
               }

               if (pass != null) {
                  pass.close();
               }
            } catch (Throwable var7) {
               failed("render pass", var7);
            }
         }
      }
   }

   private static void failed(String what, Throwable t) {
      long now = System.nanoTime();
      if (now - lastFail > 10000000000L || lastFail == 0L) {
         lastFail = now;
         LOGGER.error("KJ Foliage: {} failed (the mod draws nothing this frame)", what, t);
      }

      if (manager != null) {
         manager.noteRenderError(what + ": " + t);
      }
   }

   public static <S> void registerCommands(CommandDispatcher<S> dispatcher, BiConsumer<CommandContext<S>, String> feedback) {
      LiteralArgumentBuilder<S> root = LiteralArgumentBuilder.literal("kjgrass");

      for (GrassConfig.Opt opt : GrassConfig.OPTIONS) {
         root.then(
            LiteralArgumentBuilder.literal(opt.key())
               .then(RequiredArgumentBuilder.argument("value", FloatArgumentType.floatArg(opt.min(), opt.max())).executes(c -> {
                  float v = FloatArgumentType.getFloat(c, "value");
                  opt.set().accept(config, v);
                  applyConfig();
                  feedback.accept(c, "KJ Grass: " + opt.label() + " = " + opt.get().apply(config));
                  return 1;
               }))
         );
      }

      root.then(LiteralArgumentBuilder.literal("enabled").then(RequiredArgumentBuilder.argument("on", BoolArgumentType.bool()).executes(c -> {
         config.enabled = BoolArgumentType.getBool(c, "on");
         applyConfig();
         feedback.accept(c, "KJ Grass: " + (config.enabled ? "on" : "off"));
         return 1;
      })));

      for (String trailName : new String[]{"trail", "trample"}) {
         root.then(LiteralArgumentBuilder.literal(trailName).then(RequiredArgumentBuilder.argument("on", BoolArgumentType.bool()).executes(c -> {
            config.trample = BoolArgumentType.getBool(c, "on");
            applyConfig();
            feedback.accept(c, "KJ Grass: trail " + (config.trample ? "on" : "off"));
            return 1;
         })));
      }

      root.then(LiteralArgumentBuilder.literal("ambient").then(RequiredArgumentBuilder.argument("on", BoolArgumentType.bool()).executes(c -> {
         config.ambient = BoolArgumentType.getBool(c, "on");
         config.sanitize();
         config.save();
         feedback.accept(c, "KJ Grass: grass bits / pollen / fireflies " + (config.ambient ? "on" : "off"));
         return 1;
      })));

      for (String packName : new String[]{"packgrass", "resourcepackgrass"}) {
         root.then(
            LiteralArgumentBuilder.literal(packName)
               .then(
                  RequiredArgumentBuilder.argument("on", BoolArgumentType.bool())
                     .executes(
                        c -> {
                           config.packGrass = BoolArgumentType.getBool(c, "on");
                           applyConfig();
                           feedback.accept(
                              c,
                              "KJ Grass: resource pack grass "
                                 + (config.packGrass ? "shown (the pack's grass plants are drawn on the tufts)" : "hidden (the tufts are the grass)")
                           );
                           return 1;
                        }
                     )
               )
         );
      }

      for (String windName : new String[]{"windon", "plantwind", "plantswind"}) {
         root.then(
            LiteralArgumentBuilder.literal(windName)
               .then(
                  RequiredArgumentBuilder.argument("on", BoolArgumentType.bool())
                     .executes(
                        c -> {
                           config.windOn = BoolArgumentType.getBool(c, "on");
                           applyConfig();
                           feedback.accept(
                              c,
                              "KJ Grass: wind "
                                 + (
                                    config.windOn
                                       ? "on (the mod's wind moves the grass and the plants, in place of the shader pack's)"
                                       : "off (the grass stands still, the game / the shader pack draws the plants)"
                                 )
                           );
                           return 1;
                        }
                     )
               )
         );
      }

      root.then(
         LiteralArgumentBuilder.literal("wetgrass")
            .then(
               RequiredArgumentBuilder.argument("on", BoolArgumentType.bool())
                  .executes(
                     c -> {
                        config.wetGrass = BoolArgumentType.getBool(c, "on");
                        applyConfig();
                        feedback.accept(
                           c,
                           "KJ Grass: wet grass "
                              + (
                                 config.wetGrass
                                    ? "on (in the rain: a little darker colour without a shader pack, a leaning normal in a shader pack)"
                                    : "off (the mod does nothing for the rain; what is still wet is the shader pack's own)"
                              )
                        );
                        return 1;
                     }
                  )
            )
      );

      for (String modName : new String[]{"modplants", "modplantwind", "othermods"}) {
         root.then(
            LiteralArgumentBuilder.literal(modName)
               .then(
                  RequiredArgumentBuilder.argument("on", BoolArgumentType.bool())
                     .executes(
                        c -> {
                           config.modPlantWind = BoolArgumentType.getBool(c, "on");
                           applyConfig();
                           feedback.accept(
                              c,
                              "KJ Grass: wind on other mods' plants "
                                 + (
                                    config.modPlantWind
                                       ? "on (the plants of other mods move with the wind of this mod)"
                                       : "off (only the plants of Minecraft get the wind of this mod)"
                                 )
                           );
                           return 1;
                        }
                     )
               )
         );
      }

      root.then(LiteralArgumentBuilder.literal("bench").executes(c -> {
         Bench.start();
         feedback.accept(c, "KJ Grass: bench started (about a minute): stand still where the frame rate is bad, grass in view");
         return 1;
      }));
      root.then(LiteralArgumentBuilder.literal("biomeplants").then(RequiredArgumentBuilder.argument("on", BoolArgumentType.bool()).executes(c -> {
         config.biomePlants = BoolArgumentType.getBool(c, "on");
         applyConfig();
         feedback.accept(c, "KJ Grass: biome plants " + (config.biomePlants ? "on (purslane, yucca, wild ginger, jungle leaf, alocasia, reeds)" : "off"));
         return 1;
      })));
      root.then(LiteralArgumentBuilder.literal("texture").then(RequiredArgumentBuilder.argument("on", BoolArgumentType.bool()).executes(c -> {
         config.texMesh = BoolArgumentType.getBool(c, "on");
         applyConfig();
         feedback.accept(c, "KJ Grass: textured tufts " + (config.texMesh ? "on (few quads)" : "off (one quad per pixel)"));
         return 1;
      })));
      root.then(LiteralArgumentBuilder.literal("trailinfo").executes(c -> {
         for (String line : trail.describe(Minecraft.getInstance())) {
            feedback.accept(c, line);
         }

         return 1;
      }));
      root.then(
         LiteralArgumentBuilder.literal("blockrebuild")
            .then(
               RequiredArgumentBuilder.argument("on", BoolArgumentType.bool())
                  .executes(
                     c -> {
                        rebuildOnBlock = BoolArgumentType.getBool(c, "on");
                        feedback.accept(
                           c,
                           "KJ Grass: test switch, rebuild on block changes "
                              + (rebuildOnBlock ? "on (normal)" : "off (the grass does not change when a block is broken or placed)")
                        );
                        return 1;
                     }
                  )
            )
      );
      root.then(LiteralArgumentBuilder.literal("gui").executes(c -> {
         Minecraft mc = Minecraft.getInstance();
         mc.execute(() -> mc.gui.setScreen(new GrassConfigScreen(null)));
         return 1;
      }));
      root.then(LiteralArgumentBuilder.literal("status").executes(c -> {
         feedback.accept(c, "KJ Grass: " + manager.status());
         return 1;
      }));
      root.then(LiteralArgumentBuilder.literal("colorinfo").executes(c -> {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && mc.player != null) {
            feedback.accept(c, "KJ Grass colour: " + GrassBlocks.describe(mc.level, mc.player.blockPosition()));
            return 1;
         } else {
            feedback.accept(c, "KJ Grass: join a world first");
            return 1;
         }
      }));
      root.then(
         LiteralArgumentBuilder.literal("debugdecor")
            .then(
               RequiredArgumentBuilder.argument("on", BoolArgumentType.bool())
                  .executes(
                     c -> {
                        GrassMeshBuilder.debugDecor = BoolArgumentType.getBool(c, "on");
                        manager.markAllDirty();
                        feedback.accept(
                           c,
                           "KJ Grass: debug colours "
                              + (GrassMeshBuilder.debugDecor ? "on (grass bush = orange, clover = blue, every flower = yellow; not saved)" : "off")
                        );
                        return 1;
                     }
                  )
            )
      );
      root.then(
         LiteralArgumentBuilder.literal("debugfail")
            .then(
               RequiredArgumentBuilder.argument("on", BoolArgumentType.bool())
                  .executes(
                     c -> {
                        GrassManager.forceFail = BoolArgumentType.getBool(c, "on");
                        manager.markAllDirty();
                        feedback.accept(
                           c,
                           "KJ Grass: forced build failure "
                              + (
                                 GrassManager.forceFail
                                    ? "ON (every grass column fails; the fail-safe should show the game's grass in about 10 s; not saved)"
                                    : "off (/kjgrass retry to build again)"
                              )
                        );
                        return 1;
                     }
                  )
            )
      );
      root.then(LiteralArgumentBuilder.literal("frames").executes(c -> {
         feedback.accept(c, "KJ Grass: frame recorder written to " + manager.dumpFrames());
         return 1;
      }));
      root.then(
         LiteralArgumentBuilder.literal("firstframe")
            .then(
               RequiredArgumentBuilder.argument("on", BoolArgumentType.bool())
                  .executes(
                     c -> {
                        GrassManager.workerFirstFrame = BoolArgumentType.getBool(c, "on");
                        feedback.accept(
                           c,
                           "KJ Grass: first wind frame made by the building worker: "
                              + (GrassManager.workerFirstFrame ? "ON (default)" : "off (a rebuilt column stands straight for a few frames; not saved)")
                        );
                        return 1;
                     }
                  )
            )
      );
      root.then(
         LiteralArgumentBuilder.literal("gpuwind")
            .then(
               RequiredArgumentBuilder.argument("on", BoolArgumentType.bool())
                  .executes(
                     c -> {
                        boolean on = BoolArgumentType.getBool(c, "on");
                        if (manager != null) {
                           manager.setGpuWind(on);
                        } else {
                           PackGpu.wanted = on;
                           PackGpu.failed = false;
                        }

                        feedback.accept(
                           c,
                           "KJ Grass: the wind of the shader pack mode on the GPU: "
                              + (on ? "ON (default), the columns are rebuilt" : "off (CPU wind), the columns are rebuilt")
                              + ". State: "
                              + PackGpu.state
                        );
                        return 1;
                     }
                  )
            )
      );
      root.then(
         LiteralArgumentBuilder.literal("wave")
            .then(((RequiredArgumentBuilder)RequiredArgumentBuilder.argument("kind", IntegerArgumentType.integer(0, 7)).executes(c -> {
               int kind = IntegerArgumentType.getInteger(c, "kind");
               testWave(kind, 0.7F);
               feedback.accept(c, "KJ Grass: shock wave, kind " + kind + ", strength 0.7 (6 blocks in front of you).");
               return 1;
            })).then(RequiredArgumentBuilder.argument("strength", FloatArgumentType.floatArg(0.05F, 0.97F)).executes(c -> {
               int kind = IntegerArgumentType.getInteger(c, "kind");
               float strength = FloatArgumentType.getFloat(c, "strength");
               testWave(kind, strength);
               feedback.accept(c, "KJ Grass: shock wave, kind " + kind + ", strength " + strength + " (6 blocks in front of you).");
               return 1;
            })))
      );
      root.then(LiteralArgumentBuilder.literal("retry").executes(c -> {
         manager.retry();
         feedback.accept(c, "KJ Grass: building the grass again");
         return 1;
      }));
      root.then(LiteralArgumentBuilder.literal("reload").executes(c -> {
         config = GrassConfig.load();
         manager.markAllDirty();
         manager.plants.markAllDirty();
         feedback.accept(c, "KJ Grass: config reloaded");
         return 1;
      }));
      root.executes(
         c -> {
            feedback.accept(
               c,
               "KJ Grass settings: press G or /kjgrass gui. Other: /kjgrass <option> <value>, trail|enabled|texture|ambient|packgrass|windon|modplants|wetgrass|biomeplants <true|false>, status, colorinfo, debugdecor <true|false>, reload"
            );
            return 1;
         }
      );
      dispatcher.register(root);
   }

   private static void applyConfig() {
      config.sanitize();
      config.save();
      manager.markAllDirty();
   }

   private static void testWave(int kind, float strength) {
      Minecraft mc = Minecraft.getInstance();
      if (impact != null && mc.player != null) {
         double yaw = Math.toRadians(mc.player.getYRot());
         impact.add(kind, mc.player.getX() - Math.sin(yaw) * 6.0, mc.player.getZ() + Math.cos(yaw) * 6.0, strength);
      }
   }

   public static void onExplosion(double x, double y, double z, float power) {
      Minecraft mc = Minecraft.getInstance();
      if (impact != null && config != null && config.enabled && config.trample && mc.level != null && mc.player != null) {
         double dx = x - mc.player.getX();
         double dz = z - mc.player.getZ();
         if (!(dx * dx + dz * dz > 14400.0)) {
            impact.explosion(mc.level, x, y, z, power);
         }
      }
   }

   public static void onBlockChanged(Level world, BlockPos pos) {
      lastBlockChangeNanos = System.nanoTime();
      if (manager != null && rebuildOnBlock) {
         manager.markDirtyAt(pos);
         manager.plants.markDirtyAt(pos);
      }
   }
}
