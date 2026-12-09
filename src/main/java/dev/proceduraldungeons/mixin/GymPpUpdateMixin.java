package dev.proceduraldungeons.mixin;

import dev.proceduraldungeons.DungeonGym;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.cobblemon.mod.common.battles.interpreter.instructions.PpUpdateInstruction", remap = false)
abstract class GymPpUpdateMixin {
    @Inject(method = "invoke", at = @At("HEAD"), cancellable = true, require = 0)
    private void proceduralDungeons$recordGymPp(@Coerce Object battle, CallbackInfo callback) {
        if (DungeonGym.recordBattlePp(battle, this)) {
            callback.cancel();
        }
    }
}
