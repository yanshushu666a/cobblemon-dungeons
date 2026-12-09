package dev.proceduraldungeons.mixin;

import dev.proceduraldungeons.DungeonSmartphone;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "com.cobblemon.mod.neoforge.net.NeoForgePacketInfo", remap = false)
abstract class SmartphonePacketMixin {
    @Redirect(method = "registerToServer", at = @At(value = "INVOKE", target =
        "Lnet/neoforged/neoforge/network/registration/PayloadRegistrar;playToServer(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$Type;Lnet/minecraft/network/codec/StreamCodec;Lnet/neoforged/neoforge/network/handling/IPayloadHandler;)Lnet/neoforged/neoforge/network/registration/PayloadRegistrar;"),
        require = 0)
    private <T extends CustomPacketPayload> PayloadRegistrar proceduralDungeons$guardPhonePackets(
        PayloadRegistrar registrar, CustomPacketPayload.Type<T> type,
        StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> handler) {
        if (!type.id().getNamespace().equals(DungeonSmartphone.MOD_ID)) {
            return registrar.playToServer(type, codec, handler);
        }
        return registrar.playToServer(type, codec, (packet, context) -> context.enqueueWork(() -> {
            if (!DungeonSmartphone.blocked(context.player())) {
                handler.handle(packet, context);
            }
        }));
    }
}
