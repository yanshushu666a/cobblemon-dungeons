package dev.proceduraldungeons;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class DungeonMovePayloads {
    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("4");
        registrar.playToClient(OfferMenu.TYPE, OfferMenu.CODEC, (menu, context) -> DungeonMoveScreen.receive(menu));
        registrar.playToServer(Pick.TYPE, Pick.CODEC, (pick, context) -> {
            if (context.player() instanceof ServerPlayer player && player.getServer() != null) {
                ProceduralDungeons.runs(player.getServer()).pickMove(player, pick.token(), pick.index());
            }
        });
    }

    record Card(UUID learner, String moveId, Component pokemon, Component move, Component description, Component type,
                Component category, int power, int pp) {}

    record OfferMenu(UUID token, int rounds, int picks, int options, int roundPicks, boolean bonus,
                     boolean refresh, List<Card> cards) implements CustomPacketPayload {
        static final Type<OfferMenu> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ProceduralDungeons.ID, "move_offers"));
        static final StreamCodec<RegistryFriendlyByteBuf, OfferMenu> CODEC = StreamCodec.of(OfferMenu::write, OfferMenu::read);

        private static void write(RegistryFriendlyByteBuf buffer, OfferMenu menu) {
            buffer.writeUUID(menu.token);
            buffer.writeVarInt(menu.rounds);
            buffer.writeVarInt(menu.picks);
            buffer.writeVarInt(menu.options);
            buffer.writeVarInt(menu.roundPicks);
            buffer.writeBoolean(menu.bonus);
            buffer.writeBoolean(menu.refresh);
            buffer.writeVarInt(menu.cards.size());
            for (Card card : menu.cards) {
                buffer.writeUUID(card.learner);
                buffer.writeUtf(card.moveId, 256);
                ComponentSerialization.STREAM_CODEC.encode(buffer, card.pokemon);
                ComponentSerialization.STREAM_CODEC.encode(buffer, card.move);
                ComponentSerialization.STREAM_CODEC.encode(buffer, card.description);
                ComponentSerialization.STREAM_CODEC.encode(buffer, card.type);
                ComponentSerialization.STREAM_CODEC.encode(buffer, card.category);
                buffer.writeVarInt(card.power);
                buffer.writeVarInt(card.pp);
            }
        }

        private static OfferMenu read(RegistryFriendlyByteBuf buffer) {
            UUID token = buffer.readUUID();
            int rounds = buffer.readVarInt();
            int picks = buffer.readVarInt();
            int options = buffer.readVarInt();
            int roundPicks = buffer.readVarInt();
            boolean bonus = buffer.readBoolean();
            boolean refresh = buffer.readBoolean();
            int size = buffer.readVarInt();
            if (size < 0 || size > 12) {
                throw new IllegalArgumentException("Invalid dungeon move offer count: " + size);
            }
            List<Card> cards = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                cards.add(new Card(buffer.readUUID(), buffer.readUtf(256), ComponentSerialization.STREAM_CODEC.decode(buffer),
                    ComponentSerialization.STREAM_CODEC.decode(buffer), ComponentSerialization.STREAM_CODEC.decode(buffer),
                    ComponentSerialization.STREAM_CODEC.decode(buffer), ComponentSerialization.STREAM_CODEC.decode(buffer),
                    buffer.readVarInt(), buffer.readVarInt()));
            }
            return new OfferMenu(token, rounds, picks, options, roundPicks, bonus, refresh, List.copyOf(cards));
        }

        @Override
        public Type<OfferMenu> type() {
            return TYPE;
        }
    }

    record Pick(UUID token, int index) implements CustomPacketPayload {
        static final Type<Pick> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ProceduralDungeons.ID, "pick_move"));
        static final StreamCodec<RegistryFriendlyByteBuf, Pick> CODEC = StreamCodec.of(
            (buffer, pick) -> {
                buffer.writeUUID(pick.token);
                buffer.writeVarInt(pick.index);
            }, buffer -> new Pick(buffer.readUUID(), buffer.readVarInt()));

        @Override
        public Type<Pick> type() {
            return TYPE;
        }
    }
}
