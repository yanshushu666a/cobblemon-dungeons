package dev.proceduraldungeons.mixin;

import dev.proceduraldungeons.DungeonGym;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.johnn.realtimecobblemon.moves.Kits", priority = 1100, remap = false)
abstract class GymRealtimeMovesMixin {
    @Inject(method = "moves(Lcom/cobblemon/mod/common/pokemon/Pokemon;Z)Ljava/util/List;",
        at = @At("HEAD"), cancellable = true, require = 0)
    private static void proceduralDungeons$usePartyMoves(@Coerce Object pokemon, boolean mode,
        CallbackInfoReturnable<List<?>> callback) {
        List<?> moves = DungeonGym.realtimeMoves(pokemon);
        if (moves != null) {
            callback.setReturnValue(moves);
        }
    }
}
