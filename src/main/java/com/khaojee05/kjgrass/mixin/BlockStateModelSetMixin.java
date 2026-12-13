package com.khaojee05.kjgrass.mixin;

import com.khaojee05.kjgrass.PlantSet;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({BlockStateModelSet.class})
public abstract class BlockStateModelSetMixin {
   @ModifyVariable(
      method = {"get"},
      at = {@At("HEAD")},
      argsOnly = true,
      require = 0
   )
   private BlockState kj$noCover(BlockState state) {
      return PlantSet.stripCover(state);
   }
}
