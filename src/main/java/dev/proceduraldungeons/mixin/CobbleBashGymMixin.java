package dev.proceduraldungeons.mixin;

import dev.proceduraldungeons.DungeonGym;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.nore.cobblebash.command.GymCommand", remap = false)
abstract class CobbleBashGymMixin {
    @ModifyVariable(method = "enterGym(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/commands/CommandSourceStack;Ljava/lang/String;)I",
        at = @At("STORE"), ordinal = 0, require = 0)
    private static int[] proceduralDungeons$scaleGym(int[] nativeLevels, ServerPlayer player, CommandSourceStack source,
        String gym) {
        int[] levels = DungeonGym.encounterLevels(player);
        return levels == null ? nativeLevels : levels;
    }

    @Inject(method = "completeGym(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;Lnet/minecraft/commands/CommandSourceStack;)I",
        at = @At("HEAD"), cancellable = true, require = 0)
    private static void proceduralDungeons$finishGym(ServerPlayer player, String gym, CommandSourceStack source,
        CallbackInfoReturnable<Integer> callback) {
        if (DungeonGym.finish(player, gym)) {
            callback.setReturnValue(1);
        }
    }
}
