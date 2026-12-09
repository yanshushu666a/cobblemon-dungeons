package dev.proceduraldungeons;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.HandlerThread;

public final class DungeonSmartphone {
    public static final String MOD_ID = "cobblemon_smartphone";
    private static final Map<ServerPlayer, Boolean> LAST_SENT = new WeakHashMap<>();

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().executesOn(HandlerThread.MAIN)
            .playToClient(State.TYPE, State.CODEC, (payload, context) -> DungeonSmartphoneClient.update(payload.blocked()));
    }

    static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && ModList.get().isLoaded(MOD_ID)
            && player.connection.hasChannel(State.TYPE)) {
            boolean blocked = blocked(player);
            Boolean last = LAST_SENT.put(player, blocked);
            if (last == null || last != blocked) {
                PacketDistributor.sendToPlayer(player, new State(blocked));
            }
        }
    }

    public static boolean blocked(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            return DungeonConfig.disableSmartphones() && (inDungeon(player)
                || ProceduralDungeons.inDungeonTrainerArena(serverPlayer));
        }
        return player.level().isClientSide() && DungeonSmartphoneClient.blocked(player);
    }

    static boolean inDungeon(Player player) {
        return player.level().dimension().equals(ProceduralDungeons.DIMENSION);
    }

    public static boolean denyUse(Player player) {
        if (player == null || !blocked(player)) {
            return false;
        }
        player.displayClientMessage(Component.translatable("procedural_dungeons.smartphone_disabled"), true);
        return true;
    }

    private record State(boolean blocked) implements CustomPacketPayload {
        static final Type<State> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ProceduralDungeons.ID, "smartphone_state"));
        static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, State::blocked, State::new);

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }
}

