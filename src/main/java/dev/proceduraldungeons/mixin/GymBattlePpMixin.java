package dev.proceduraldungeons.mixin;

import dev.proceduraldungeons.DungeonGym;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.cobblemon.mod.common.api.battles.model.PokemonBattle", remap = false)
abstract class GymBattlePpMixin {
    @Unique
    private List<DungeonGym.PartyPp> proceduralDungeons$remainingPp;

    @Inject(method = "end", at = @At("HEAD"), require = 0)
    private void proceduralDungeons$captureGymPp(CallbackInfo callback) {
        proceduralDungeons$remainingPp = DungeonGym.captureBattlePp(this);
    }

    @Inject(method = "end", at = @At("RETURN"), require = 0)
    private void proceduralDungeons$saveGymPp(CallbackInfo callback) {
        DungeonGym.saveBattlePp(proceduralDungeons$remainingPp);
        proceduralDungeons$remainingPp = null;
    }
}
