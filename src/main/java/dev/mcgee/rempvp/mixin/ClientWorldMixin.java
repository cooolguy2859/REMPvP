package dev.mcgee.rempvp.mixin;

import dev.mcgee.rempvp.RemPvPClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientWorld.class)
public abstract class ClientWorldMixin {
    @Inject(
            method = "playSoundClient(DDDLnet/minecraft/sound/SoundEvent;Lnet/minecraft/sound/SoundCategory;FFZ)V",
            at = @At("HEAD")
    )
    private void rempvp$trackSound(double x, double y, double z, SoundEvent sound,
                                   SoundCategory category, float volume, float pitch,
                                   boolean useDistance, CallbackInfo ci) {
        RemPvPClient.onSound(x, y, z, sound.id().getPath(), volume);
    }
}
