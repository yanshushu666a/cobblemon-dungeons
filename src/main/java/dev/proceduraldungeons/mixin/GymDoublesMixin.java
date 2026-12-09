package dev.proceduraldungeons.mixin;

import dev.proceduraldungeons.DungeonGym;
import dev.proceduraldungeons.DungeonGymDoubles;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.nore.cobblebash.integration.RctApiProbe", priority = 1200, remap = false)
abstract class GymDoublesMixin {
    @Inject(method = "resolveBattleFormat(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;Ljava/lang/String;)Lcom/nore/cobblebash/integration/GymBattleFormat;",
        at = @At("HEAD"), cancellable = true, require = 0)
    private static void proceduralDungeons$selectFormat(ServerPlayer player, String gym, String trainer,
        CallbackInfoReturnable<Object> callback) {
        Object format = DungeonGymDoubles.selectFormat(player);
        if (format != null) {
            callback.setReturnValue(format);
        }
    }

    @Inject(method = "startGymBattle(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;ILjava/lang/String;Lcom/nore/cobblebash/integration/GymBattleFormat;)Z",
        at = @At("HEAD"), cancellable = true, require = 0)
    private static void proceduralDungeons$openDoubles(ServerPlayer player, String gym, int slot, String trainer,
        @Coerce Object format, CallbackInfoReturnable<Boolean> callback) {
        if (format instanceof Enum<?> mode && mode.name().equals("DOUBLES") && DungeonGym.offersRealtimeDoubles(player)) {
            callback.setReturnValue(DungeonGymDoubles.start(player, gym, slot, trainer));
        }
    }
}
