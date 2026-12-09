package dev.proceduraldungeons.mixin;

import dev.proceduraldungeons.DungeonSmartphone;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.nbp.cobblemon_smartphone.item.SmartphoneItem", remap = false)
abstract class SmartphoneItemMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true, require = 0)
    private void proceduralDungeons$use(Level level, Player player, InteractionHand hand,
                                        CallbackInfoReturnable<InteractionResultHolder<ItemStack>> callback) {
        if (DungeonSmartphone.denyUse(player)) {
            callback.setReturnValue(InteractionResultHolder.fail(player.getItemInHand(hand)));
        }
    }

    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true, require = 0)
    private void proceduralDungeons$useOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> callback) {
        if (DungeonSmartphone.denyUse(context.getPlayer())) {
            callback.setReturnValue(InteractionResult.FAIL);
        }
    }

    @Inject(method = "interactLivingEntity", at = @At("HEAD"), cancellable = true, require = 0)
    private void proceduralDungeons$interact(ItemStack stack, Player player, LivingEntity target, InteractionHand hand,
                                             CallbackInfoReturnable<InteractionResult> callback) {
        if (DungeonSmartphone.denyUse(player)) {
            callback.setReturnValue(InteractionResult.FAIL);
        }
    }
}
