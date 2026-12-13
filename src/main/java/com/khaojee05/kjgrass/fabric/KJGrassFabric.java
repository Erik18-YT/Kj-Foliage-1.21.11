package com.khaojee05.kjgrass.fabric;

import com.khaojee05.kjgrass.GrassConfigScreen;
import com.khaojee05.kjgrass.KJGrassClient;
import com.khaojee05.kjgrass.Platform;
import java.nio.file.Path;
import java.util.Objects;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.AfterRenderPass;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping.Category;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;

public final class KJGrassFabric implements ClientModInitializer {
   public void onInitializeClient() {
      Category category = Category.register(KJGrassClient.keyCategoryId());
      KJGrassClient.init(new Platform() {
         {
            Objects.requireNonNull(KJGrassFabric.this);
         }

         @Override
         public Path configDir() {
            return FabricLoader.getInstance().getConfigDir();
         }

         @Override
         public boolean isModLoaded(String id) {
            return FabricLoader.getInstance().isModLoaded(id);
         }
      }, category);
      KeyBindingHelper.registerKeyBinding(KJGrassClient.openSettingsKey);
      ResourceLoader.get(PackType.CLIENT_RESOURCES)
         .registerReloadListener(Identifier.fromNamespaceAndPath("kjgrass", "pack_tint"), KJGrassClient::onResourceReload);
      ClientTickEvents.END_CLIENT_TICK.register(KJGrassClient::onClientTick);
      LevelRenderEvents.AFTER_RENDER_PASS
         .register((AfterRenderPass)context -> KJGrassClient.renderInOwnPass(context.gameRenderer().mainRenderTarget(), context.levelState().cameraRenderState));
      ScreenEvents.AFTER_INIT
         .register(
            (AfterInit)(client, screen, width, height) -> {
               if (screen instanceof PauseScreen || screen instanceof TitleScreen) {
                  try {
                     Screens.getWidgets(screen)
                        .add(
                           Button.builder(Component.literal("KJ Foliage"), b -> client.gui.setScreen(new GrassConfigScreen(screen)))
                              .bounds(6, 6, 88, 20)
                              .build()
                        );
                  } catch (Throwable var5) {
                     KJGrassClient.LOGGER.warn("KJ Foliage: could not add the settings button", var5);
                  }
               }
            }
         );
      ClientCommandRegistrationCallback.EVENT
         .register(
            (ClientCommandRegistrationCallback)(dispatcher, buildContext) -> KJGrassClient.registerCommands(
               dispatcher, (c, msg) -> ((FabricClientCommandSource)c.getSource()).sendFeedback(Component.literal(msg))
            )
         );
   }
}
