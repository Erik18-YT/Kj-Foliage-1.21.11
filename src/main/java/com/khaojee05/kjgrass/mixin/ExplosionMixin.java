package com.khaojee05.kjgrass.mixin;

import com.khaojee05.kjgrass.KJGrassClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ClientPacketListener.class})
public abstract class ExplosionMixin {
   @Inject(
      method = {"handleExplosion(Lnet/minecraft/network/protocol/game/ClientboundExplodePacket;)V"},
      at = {@At("HEAD")}
   )
   private void kjgrass$explosion(ClientboundExplodePacket packet, CallbackInfo ci) {
      if (Minecraft.getInstance().isSameThread()) {
         KJGrassClient.onExplosion(packet.center().x, packet.center().y, packet.center().z, packet.radius());
      }
   }
}
