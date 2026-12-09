package dev.proceduraldungeons.mixin;

import dev.proceduraldungeons.ProceduralDungeons;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.p1nero.cobblemon.rumblecore.combat.arena.ArenaMatch$Fighter", remap = false)
abstract class RumbleTrainerPpMixin {
    @Shadow @Final ServerPlayer player;
    @Shadow @Final Map<UUID, ?> personalCopies;

    @Inject(method = "<init>(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/phys/Vec3;F)V",
        at = @At("RETURN"), require = 0)
    private void proceduralDungeons$loadGymPp(ServerPlayer owner, Vec3 spawn, float yaw, CallbackInfo callback) {
        ProceduralDungeons.loadGymRealtimePp(owner, personalCopies);
    }

    @Inject(method = "writeBackHealth", at = @At("HEAD"), require = 0)
    private void proceduralDungeons$writeTrainerPp(CallbackInfo callback) {
        ProceduralDungeons.writeTrainerPp(player, personalCopies);
    }
}
