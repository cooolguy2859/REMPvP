package dev.mcgee.rempvp.mixin;

import dev.mcgee.rempvp.RemPvPClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(World.class)
public abstract class WorldMixin {
    @Inject(
            method = "addParticleClient(Lnet/minecraft/particle/ParticleEffect;DDDDDD)V",
            at = @At("HEAD")
    )
    private void rempvp$trackBlockParticles(ParticleEffect effect,
                                           double x, double y, double z,
                                           double velocityX, double velocityY, double velocityZ,
                                           CallbackInfo ci) {
        if (effect.getType() == ParticleTypes.BLOCK
                || effect.getType() == ParticleTypes.FALLING_DUST) {
            World world = (World) (Object) this;
            if (world instanceof ClientWorld) {
                RemPvPClient.onBlockParticle(world, x, y, z);
            }
        }
    }
}
