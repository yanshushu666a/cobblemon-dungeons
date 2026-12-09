package dev.proceduraldungeons.mixin;

import dev.proceduraldungeons.DungeonGymDoubles;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.nore.cobblebash.dialogue.GymTrainerDialogue", remap = false)
abstract class GymTrainerDialogueMixin {
    @Inject(method = "createDialogue", at = @At("RETURN"), require = 0)
    private static void proceduralDungeons$chooseBattleFormat(ServerPlayer player, @Coerce Object trainerRef,
        @Coerce Object unit, Component name, @Coerce Object dialogueData, @Coerce Object format,
        CallbackInfoReturnable<Object> callback) {
        DungeonGymDoubles.addDialogueChoices(player, trainerRef, unit, callback.getReturnValue());
    }
}
