package com.khaojee05.kjgrass.mixin;

import com.khaojee05.kjgrass.KJGrassClient;
import com.mojang.blaze3d.systems.RenderPass;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({LevelRenderer.class})
public abstract class LevelRendererMixin {
   @Shadow
   @Final
   private LevelRenderState levelRenderState;

   @Inject(
      method = {"lambda$addMainPass$0"},
      require = 0,
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"
      )}
   )
   private void kjgrass$beforeMainPass(CallbackInfo ci) {
      KJGrassClient.onMainPrepare(this.levelRenderState.cameraRenderState);
   }

   @ModifyArg(
      method = {"executeSolid"},
      index = 0,
      require = 0,
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeSolid(Lcom/mojang/renderpearl/api/commands/RenderPass;)V"
      )}
   )
   private RenderPass kjgrass$afterOpaqueTerrain(RenderPass pass) {
      KJGrassClient.onMainDraw(pass);
      return pass;
   }
}
