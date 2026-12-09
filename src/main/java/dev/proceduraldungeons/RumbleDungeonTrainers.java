package dev.proceduraldungeons;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.fml.ModList;

final class RumbleDungeonTrainers {
    private static final String ARENA = "com.p1nero.cobblemon.rumblecore.combat.arena.ArenaMatch";
    private static final String ACTOR = "com.p1nero.cobblemon.rumblecore.gym.GymCatalog$Actor";
    private static final String INSTANCES = "com.p1nero.misc.custom_instances.";
    private static Api api;
    private static boolean checked;

    static boolean installed() {
        return ModList.get().isLoaded("cobblemon_rumble_core");
    }

    static boolean available() {
        if (!checked) {
            checked = true;
            try {
                Class<?> match = Class.forName(ARENA);
                Class<?> story = Class.forName(ARENA + "$StoryChallenge");
                Constructor<?> actor = Class.forName(ACTOR)
                    .getConstructor(String.class, BlockPos.class, Supplier.class, Component.class);
                api = new Api(story, actor, match.getMethod("challengeStory", ServerPlayer.class, story));
            } catch (ReflectiveOperationException | LinkageError failure) {
                ProceduralDungeons.LOGGER.error("Could not resolve Rumble Core trainer battle API", failure);
            }
        }
        return api != null;
    }

    static boolean start(ServerPlayer player, Mob trainer, List<String> species, int rank, boolean doubles,
                         Consumer<Boolean> result, Runnable closed) {
        try {
            List<Object> actors = new ArrayList<>(2);
            int split = doubles ? (species.size() + 1) / 2 : species.size();
            actors.add(actor("dungeon_trainer", trainer.blockPosition(), species.subList(0, split), rank, trainer.getDisplayName()));
            if (doubles) {
                actors.add(actor("dungeon_trainer_partner", trainer.blockPosition().east(2), species.subList(split, species.size()),
                    rank, Component.translatable("procedural_dungeons.double_partner")));
            }
            return startStory(player, actors, visitor -> visitor.getUUID().equals(player.getUUID()), result, closed, true);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            ProceduralDungeons.LOGGER.error("Could not start dungeon trainer in the Rumble arena", failure);
            return false;
        }
    }

    static boolean startStory(ServerPlayer player, List<Object> actors, Predicate<ServerPlayer> eligible,
        Consumer<Boolean> result, Runnable closed, boolean originalSkin) throws ReflectiveOperationException {
            Object story = Proxy.newProxyInstance(api.story.getClassLoader(), new Class<?>[]{api.story}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "actors": return actors;
                    case "eligible": return args[0] instanceof ServerPlayer visitor && eligible.test(visitor);
                    case "result":
                        result.accept((Boolean) args[1]);
                        return null;
                    case "closed":
                        closed.run();
                        return null;
                    case "configureTrainer":
                        if (originalSkin) {
                            CobblemonEncounters.applyOriginalRumbleSkin(args[0]);
                        }
                        return null;
                    case "canSkip": return false;
                    case "toString": return "Dungeon trainer battle";
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == args[0];
                    default: return InvocationHandler.invokeDefault(proxy, method, args);
                }
            });
            return Boolean.TRUE.equals(api.start.invoke(null, player, story));
    }

    private static Object actor(String id, BlockPos position, List<String> species, int rank, Component name)
        throws ReflectiveOperationException {
        Supplier<List<Object>> team = () -> {
            try {
                return CobblemonEncounters.team(species, rank);
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Could not create Rumble trainer team", failure);
            }
        };
        return actor(id, position, team, name);
    }

    static Object actor(String id, BlockPos position, Supplier<List<Object>> roster, Component name)
        throws ReflectiveOperationException {
        return api.actor.newInstance(id, position, roster, name);
    }

    enum LeaveResult { READY, RETURNING, FAILED }

    static LeaveResult leave(ServerPlayer player) {
        try {
            var instances = Class.forName(INSTANCES + "api.InstanceApi");
            Method find = instances.getMethod("find", ServerPlayer.class);
            var session = (Optional<?>) find.invoke(null, player);
            if (session.isEmpty()) {
                return LeaveResult.READY;
            }
            if (!Class.forName(ARENA).isInstance(session.get())) {
                return LeaveResult.FAILED;
            }
            Class<?> reason = Class.forName(INSTANCES + "api.ExitReason");
            Class<?> manager = Class.forName(INSTANCES + "instance.InstanceManager");
            Object current = manager.getMethod("get", MinecraftServer.class).invoke(null, player.getServer());
            var previousLevel = player.serverLevel();
            manager.getMethod("leave", ServerPlayer.class, reason, boolean.class)
                .invoke(current, player, reason.getField("VOLUNTARY").get(null), true);
            return player.serverLevel() != previousLevel || ((Optional<?>) find.invoke(null, player)).isEmpty()
                ? LeaveResult.READY : LeaveResult.RETURNING;
        } catch (ReflectiveOperationException | LinkageError failure) {
            ProceduralDungeons.LOGGER.warn("Could not leave the Rumble trainer arena", failure);
            return LeaveResult.FAILED;
        }
    }

    private record Api(Class<?> story, Constructor<?> actor, Method start) {}
}
