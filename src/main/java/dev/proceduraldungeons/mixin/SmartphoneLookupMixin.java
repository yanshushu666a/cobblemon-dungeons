package dev.proceduraldungeons.mixin;

import dev.proceduraldungeons.DungeonSmartphone;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {
    "com.nbp.cobblemon_smartphone.util.SmartphoneHelper",
    "com.nbp.neoforge.compat.SmartphoneCompatManager"
}, remap = false)
abstract class SmartphoneLookupMixin {
    @Inject(method = {"getSmartphone", "getEquippedRotomPhone", "getEquippedSmartphone", "getEquippedOrangeSmartphone"},
        at = @At("HEAD"), cancellable = true, require = 0)
    private void proceduralDungeons$hidePhone(Player player, CallbackInfoReturnable<ItemStack> callback) {
        if (DungeonSmartphone.blocked(player)) {
            callback.setReturnValue(null);
        }
    }
}
