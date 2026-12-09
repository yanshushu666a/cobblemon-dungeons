package dev.proceduraldungeons;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

final class RealtimeDungeonCombat {
    private static final String PREFIX = "com.johnn.realtimecobblemon.";
    private static Api api;
    private static boolean checked;

    private static void initialize() {
        if (!checked) {
            checked = true;
            if (ModList.get().isLoaded("realtimecobblemon") || RumbleDungeonTrainers.installed()) {
                try {
                    Class<?> smash = Class.forName(PREFIX + "Smash");
                    Class<?> session = Class.forName(PREFIX + "Smash$Session");
                    Class<?> brawl = Class.forName(PREFIX + "moves.Brawl");
                    api = new Api(smash.getMethod("session", Player.class), session.getField("pokemon"),
                        brawl.getMethod("fighting", LivingEntity.class),
                        brawl.getMethod("provoke", session, LivingEntity.class),
                        smash.getMethod("end", ServerPlayer.class, Component.class, boolean.class));
                } catch (ReflectiveOperationException | LinkageError error) {
                    disable(error);
                }
            }
        }
    }

    static Engagement engagement(ServerPlayer player) {
        initialize();
        if (api == null) {
            return null;
        }
        try {
            Object session = api.session.invoke(null, player);
            if (session != null && api.pokemon.get(session) instanceof Mob controlled
                && controlled.isAlive() && controlled.level() == player.level()) {
                return new Engagement(session, controlled);
            }
        } catch (ReflectiveOperationException | LinkageError error) {
            disable(error);
        }
        return null;
    }

    static void engage(Engagement engagement, Mob wild) {
        if (api == null) {
            return;
        }
        try {
            if (!Boolean.TRUE.equals(api.fighting.invoke(null, wild))) {
                api.provoke.invoke(null, engagement.session, wild);
            }
        } catch (ReflectiveOperationException | LinkageError error) {
            disable(error);
        }
    }

    static void leave(ServerPlayer player) {
        initialize();
        if (api != null) {
            try {
                if (api.session.invoke(null, player) != null) {
                    api.end.invoke(null, player, null, false);
                }
            } catch (ReflectiveOperationException | LinkageError error) {
                ProceduralDungeons.LOGGER.warn("Could not end Real Time Cobblemon combat while leaving the dungeon", error);
            }
        }
    }

    private static void disable(Throwable error) {
        api = null;
        ProceduralDungeons.LOGGER.warn("Could not use Real Time Cobblemon combat for dungeon wild Pokemon", error);
    }

    record Engagement(Object session, Mob controlled) {}

    private record Api(Method session, Field pokemon, Method fighting, Method provoke, Method end) {}
}
