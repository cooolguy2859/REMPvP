package dev.mcgee.rempvp.mixin;

import dev.mcgee.rempvp.RemPvPClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.BlockBreakingProgressS2CPacket;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    @Inject(method = "onBlockBreakingProgress", at = @At("HEAD"))
    private void rempvp$trackBlockBreaking(BlockBreakingProgressS2CPacket packet, CallbackInfo ci) {
        RemPvPClient.onBlockBreak(packet.getPos(), packet.getProgress(), packet.getEntityId());
    }

    @Inject(method = "onBlockUpdate", at = @At("HEAD"))
    private void rempvp$trackMechanismUpdate(BlockUpdateS2CPacket packet, CallbackInfo ci) {
        RemPvPClient.onBlockUpdate(packet.getPos(), packet.getState());
    }

    @Inject(method = "onChunkDeltaUpdate", at = @At("HEAD"))
    private void rempvp$trackBulkMechanismUpdates(ChunkDeltaUpdateS2CPacket packet, CallbackInfo ci) {
        packet.visitUpdates(RemPvPClient::onBlockUpdate);
    }
}
