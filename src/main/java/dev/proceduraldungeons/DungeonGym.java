package dev.proceduraldungeons;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

public final class DungeonGym {
    private static Api api;
    private static boolean checked;

    final int room;
    final String type;
    BlockPos entrance;
    Vec3 returnPosition;
    boolean active;
    boolean attempted;
    boolean won;
    int doubleWins;
    PartyPp pendingPp;

    private DungeonGym(int room, String type) {
        this.room = room;
        this.type = type;
    }

    static DungeonGym roll(ServerLevel level, int rooms, List<Integer> trainerRooms) {
        int chance = DungeonConfig.gymEventChance();
        if (chance == 0 || !available() || level.random.nextInt(100) >= chance) {
            return null;
        }
        List<Integer> eligible = ordinaryRooms(rooms, trainerRooms);
        if (eligible.isEmpty()) {
            return null;
        }
        return new DungeonGym(eligible.get(level.random.nextInt(eligible.size())),
            api.types().get(level.random.nextInt(api.types().size())));
    }

    static List<Integer> ordinaryRooms(int rooms, List<Integer> trainerRooms) {
        List<Integer> eligible = new ArrayList<>();
        for (int room = 1; room <= rooms; room++) {
            if (!trainerRooms.contains(room)) {
                eligible.add(room);
            }
        }
        return eligible;
    }

    private static boolean available() {
        if (!checked) {
            checked = true;
            if (ModList.get().isLoaded("cobblebash")) {
                try {
                    Class<?> command = Class.forName("com.nore.cobblebash.command.GymCommand");
                    Class<?> types = Class.forName("com.nore.cobblebash.gym.GymType");
                    Method id = types.getMethod("getId");
                    List<String> ids = new ArrayList<>();
                    for (Object type : types.getEnumConstants()) {
                        ids.add((String) id.invoke(type));
                    }
                    Class<?> manager = Class.forName("com.nore.cobblebash.instance.GymInstanceManager");
                    if (!ids.isEmpty()) {
                        api = new Api(command.getMethod("enterGym", ServerPlayer.class, String.class),
                            command.getMethod("clearActiveGym", ServerPlayer.class, boolean.class, boolean.class),
                            manager.getMethod("getActive", java.util.UUID.class), List.copyOf(ids));
                    }
                } catch (ReflectiveOperationException | LinkageError error) {
                    ProceduralDungeons.LOGGER.warn("Could not enable dungeon gym events", error);
                }
            }
        }
        return api != null;
    }

    int[] levels(FloorDifficulty difficulty) {
        int level = difficulty.level(room);
        return new int[]{Math.max(1, level - 1), level, Math.min(100, level + 1)};
    }

    boolean enter(ServerPlayer player) {
        try {
            return Boolean.TRUE.equals(api.enter().invoke(null, player, type));
        } catch (ReflectiveOperationException | LinkageError error) {
            ProceduralDungeons.LOGGER.warn("Could not enter the dungeon gym", error);
            close(player, true);
            return false;
        }
    }

    static boolean hasInstance(ServerPlayer player) {
        try {
            return api.instance().invoke(null, player.getUUID()) != null;
        } catch (ReflectiveOperationException | LinkageError error) {
            ProceduralDungeons.LOGGER.warn("Could not check the dungeon gym instance", error);
            return false;
        }
    }

    static boolean close(ServerPlayer player, boolean returnToDungeon) {
        try {
            api.close().invoke(null, player, returnToDungeon, true);
            return true;
        } catch (ReflectiveOperationException | LinkageError error) {
            ProceduralDungeons.LOGGER.warn("Could not close the dungeon gym", error);
            return false;
        }
    }

    public static int[] encounterLevels(ServerPlayer player) {
        var runs = ProceduralDungeons.existingRuns(player);
        return runs == null ? null : runs.gymLevels(player);
    }

    public static boolean finish(ServerPlayer player, String type) {
        var runs = ProceduralDungeons.existingRuns(player);
        return runs != null && runs.completeGym(player, type);
    }

    static boolean preservesPp(ServerPlayer player) {
        var runs = ProceduralDungeons.existingRuns(player);
        return runs != null && runs.inGym(player) && DungeonConfig.gymPreservePp();
    }

    public static boolean offersRealtimeDoubles(ServerPlayer player) {
        var runs = ProceduralDungeons.existingRuns(player);
        return runs != null && runs.inGym(player) && RumbleDungeonTrainers.installed() && RumbleDungeonTrainers.available();
    }

    static Object battleFormat(Class<?> formatType, boolean doubles) {
        String name = doubles ? "DOUBLES" : "SINGLES";
        for (Object member : formatType.getEnumConstants()) {
            if (((Enum<?>) member).name().equals(name)) {
                return member;
            }
        }
        return null;
    }

    public static void loadBattlePp(Object battle) {
        CobblemonEncounters.loadGymBattlePp(battle);
    }

    public static boolean recordBattlePp(Object battle, Object instruction) {
        return CobblemonEncounters.recordGymBattlePp(battle, instruction);
    }

    public static List<?> realtimeMoves(Object pokemon) {
        return CobblemonEncounters.gymRealtimeMoves(pokemon);
    }

    public static List<PartyPp> captureBattlePp(Object battle) {
        return CobblemonEncounters.captureGymBattlePp(battle);
    }

    public static void saveBattlePp(List<PartyPp> remaining) {
        if (remaining == null || remaining.isEmpty()) {
            return;
        }
        CobblemonEncounters.saveGymBattlePp(remaining);
        for (PartyPp entry : remaining) {
            var runs = ProceduralDungeons.existingRuns(entry.player());
            if (runs != null) {
                runs.deferGymPp(entry);
            }
        }
    }

    void flushPp() {
        if (pendingPp != null) {
            CobblemonEncounters.saveGymBattlePp(List.of(pendingPp));
            pendingPp = null;
        }
    }

    public record PartyPp(ServerPlayer player, Map<UUID, Map<String, Integer>> moves) {}

    private record Api(Method enter, Method close, Method instance, List<String> types) {}
}
