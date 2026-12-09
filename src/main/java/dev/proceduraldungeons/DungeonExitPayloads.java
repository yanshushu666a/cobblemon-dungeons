package dev.proceduraldungeons;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class DungeonExitPayloads {
    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(Prompt.TYPE, Prompt.CODEC, (payload, context) -> Client.show(payload.run()));
        registrar.playToServer(Confirm.TYPE, Confirm.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player && player.getServer() != null) {
                ProceduralDungeons.runs(player.getServer()).confirmKeyExit(player, payload.run());
            }
        });
    }

    record Prompt(UUID run) implements CustomPacketPayload {
        static final Type<Prompt> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ProceduralDungeons.ID, "exit_prompt"));
        static final StreamCodec<RegistryFriendlyByteBuf, Prompt> CODEC =
            StreamCodec.of((buf, value) -> buf.writeUUID(value.run()), buf -> new Prompt(buf.readUUID()));

        @Override
        public Type<Prompt> type() {
            return TYPE;
        }
    }

    record Confirm(UUID run) implements CustomPacketPayload {
        static final Type<Confirm> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ProceduralDungeons.ID, "exit_confirm"));
        static final StreamCodec<RegistryFriendlyByteBuf, Confirm> CODEC =
            StreamCodec.of((buf, value) -> buf.writeUUID(value.run()), buf -> new Confirm(buf.readUUID()));

        @Override
        public Type<Confirm> type() {
            return TYPE;
        }
    }

    private static final class Client {
        static void show(UUID run) {
            var minecraft = net.minecraft.client.Minecraft.getInstance();
            minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(confirmed -> {
                minecraft.setScreen(null);
                if (confirmed) {
                    net.neoforged.neoforge.network.PacketDistributor.sendToServer(new Confirm(run));
                }
            }, net.minecraft.network.chat.Component.translatable("procedural_dungeons.exit_title"),
                net.minecraft.network.chat.Component.translatable("procedural_dungeons.exit_message")));
        }
    }
}
