package com.khaojee05.kjgrass.mixin;

import com.khaojee05.kjgrass.KjPlantState;
import com.khaojee05.kjgrass.PlantSet;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({BlockStateBase.class})
public abstract class AbstractBlockStateMixin implements KjPlantState {
   @Unique
   private boolean kj$flag;
   @Unique
   private boolean kj$cover;

   @Override
   public boolean kj$flagged() {
      return this.kj$flag;
   }

   @Override
   public void kj$setFlagged(boolean flagged) {
      this.kj$flag = flagged;
   }

   @Override
   public boolean kj$coverFern() {
      return this.kj$cover;
   }

   @Override
   public void kj$setCoverFern(boolean on) {
      this.kj$cover = on;
   }

   @Inject(
      method = {"getRenderShape"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private void kj$hidePlant(CallbackInfoReturnable<RenderShape> cir) {
      if (this.kj$flag && !PlantSet.BYPASS.get()) {
         cir.setReturnValue(RenderShape.INVISIBLE);
      }
   }
}
