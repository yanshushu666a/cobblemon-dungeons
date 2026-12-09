package dev.proceduraldungeons.mixin;

import dev.proceduraldungeons.DungeonGym;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.cobblemon.mod.common.battles.BattleRegistry", remap = false)
abstract class GymShowdownPpMixin {
    @Inject(method = "startShowdown", at = @At("HEAD"), require = 0)
    private void proceduralDungeons$loadGymPp(@Coerce Object battle, CallbackInfo callback) {
        DungeonGym.loadBattlePp(battle);
    }
}
