package dev.proceduraldungeons;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

public final class DungeonGymDoubles {
    private static final String BASH = "com.nore.cobblebash.";

    public static Object selectFormat(ServerPlayer player) {
        if (!DungeonGym.offersRealtimeDoubles(player)) {
            return null;
        }
        try {
            return DungeonGym.battleFormat(Class.forName(BASH + "integration.GymBattleFormat"), false);
        } catch (ReflectiveOperationException | LinkageError error) {
            return null;
        }
    }

    public static void addDialogueChoices(ServerPlayer player, Object trainerRef, Object unit, Object dialogue) {
        if (DungeonGym.offersRealtimeDoubles(player)) {
            DungeonTrainerDialogue.replaceOptions(dialogue, doubles -> startFromDialogue(player, trainerRef, unit, doubles));
        }
    }

    private static void startFromDialogue(ServerPlayer player, Object trainerRef, Object unit, boolean doubles) {
        if (!DungeonGym.offersRealtimeDoubles(player)) {
            return;
        }
        try {
            Api api = Api.INSTANCE;
            String gym = (String) api.refGymType().invoke(trainerRef);
            int slot = (int) api.refSlot().invoke(trainerRef);
            if (doubles) {
                // Rumble Core's CobbleBash bridge opens a single opponent regardless of the requested format.
                String trainerId = (String) api.trainerId().invoke(unit);
                if (!start(player, gym, slot, trainerId)) {
                    player.displayClientMessage(Component.translatable("procedural_dungeons.trainer_start_failed"), true);
                }
                return;
            }
            Object format = DungeonGym.battleFormat(api.format(), false);
            api.startTrainerBattle().invoke(null, player, gym, slot, unit, format);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            ProceduralDungeons.LOGGER.warn("Could not start the selected gym battle format", error);
            player.displayClientMessage(Component.translatable("procedural_dungeons.trainer_start_failed"), true);
        }
    }

    public static boolean start(ServerPlayer player, String gymType, int slot, String trainerId) {
        try {
            Api api = Api.INSTANCE;
            UUID id = player.getUUID();
            Object instance = api.active().invoke(null, id);
            Object unit = api.unit().invoke(null, trainerId);
            var runs = ProceduralDungeons.existingRuns(player);
            if (instance == null || unit == null || runs == null
                || !gymType.equals(api.gymType().invoke(instance)) || (int) api.slot().invoke(instance) != slot
                || !api.stage().invoke(instance).equals(api.requiredStage().invoke(unit))) {
                return false;
            }
            Object trainer = api.trainer().invoke(null, gymType, slot, trainerId);
            if (trainer == null || !(api.entity().invoke(trainer) instanceof LivingEntity npc) || !npc.isAlive()) {
                return false;
            }
            List<Object> roster = Arrays.stream((Object[]) api.team().invoke(trainer))
                .filter(java.util.Objects::nonNull).toList();
            if (roster.isEmpty()) {
                return false;
            }
            var originalLevel = player.level();
            BlockPos pos = npc.blockPosition();
            List<Object> actors = List.of(
                RumbleDungeonTrainers.actor("dungeon_gym_trainer", pos, () -> copyPair(player, roster, 0), npc.getDisplayName()),
                RumbleDungeonTrainers.actor("dungeon_gym_partner", pos.east(2), () -> copyPair(player, roster, 2),
                    Component.translatable("procedural_dungeons.double_partner")));

            return RumbleDungeonTrainers.startStory(player, actors,
                visitor -> visitor.getUUID().equals(id) && stillCurrent(player, runs, instance, unit),
                won -> {
                    if (player.level() != originalLevel || !stillCurrent(player, runs, instance, unit)) {
                        return;
                    }
                    if (!won) {
                        DungeonGym.close(player, true);
                        return;
                    }
                    try {
                        api.victory().invoke(null, player, gymType, slot, unit);
                        if (!api.stage().invoke(instance).equals(api.requiredStage().invoke(unit))) {
                            runs.recordGymDoubleWin(player);
                        }
                    } catch (ReflectiveOperationException | RuntimeException error) {
                        ProceduralDungeons.LOGGER.warn("Could not settle a dungeon gym doubles battle", error);
                    }
                }, () -> {}, false);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            ProceduralDungeons.LOGGER.warn("Could not start a dungeon gym doubles battle", error);
            return false;
        }
    }

    private static boolean stillCurrent(ServerPlayer player, DungeonRuns runs, Object instance, Object unit) {
        try {
            Api api = Api.INSTANCE;
            return runs.inGym(player) && api.active().invoke(null, player.getUUID()) == instance
                && api.stage().invoke(instance).equals(api.requiredStage().invoke(unit));
        } catch (ReflectiveOperationException error) {
            return false;
        }
    }

    private static List<Object> copyPair(ServerPlayer player, List<Object> roster, int offset) {
        try {
            List<Object> pair = new ArrayList<>(2);
            for (int index = offset; index < offset + 2; index++) {
                pair.add(Api.INSTANCE.clonePokemon().invoke(roster.get(index % roster.size()), true, player.registryAccess()));
            }
            return pair;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not copy a gym trainer team", error);
        }
    }

    private record Api(Method active, Method gymType, Method slot, Method stage, Method unit, Method requiredStage,
                       Method trainer, Method entity, Method team, Method victory, Method clonePokemon,
                       Class<?> format, Method refGymType, Method refSlot, Method trainerId, Method startTrainerBattle) {
        private static final Api INSTANCE = resolve();

        private static Api resolve() {
            try {
                var manager = Class.forName(BASH + "instance.GymInstanceManager");
                Method active = manager.getMethod("getActive", UUID.class);
                Class<?> instance = active.getReturnType();
                Class<?> unit = Class.forName(BASH + "gym.GymTrainerUnit");
                Class<?> format = Class.forName(BASH + "integration.GymBattleFormat");
                Class<?> ref = Class.forName(BASH + "integration.RctApiProbe$GymTrainerRef");
                Class<?> command = Class.forName(BASH + "command.GymCommand");
                Method trainer = Class.forName(BASH + "integration.RctApiProbe")
                    .getMethod("getGymTrainer", String.class, int.class, String.class);
                return new Api(active, instance.getMethod("getGymType"), instance.getMethod("getSlotId"),
                    instance.getMethod("getTrainerStage"), unit.getMethod("fromTrainerIdPart", String.class),
                    unit.getMethod("getRequiredStage"), trainer, trainer.getReturnType().getMethod("getEntity"),
                    trainer.getReturnType().getMethod("getTeam"),
                    command.getMethod("handleTrainerVictory", ServerPlayer.class, String.class, int.class, unit),
                    Class.forName("com.cobblemon.mod.common.pokemon.Pokemon")
                        .getMethod("clone", boolean.class, RegistryAccess.class), format, ref.getMethod("gymType"),
                    ref.getMethod("slotId"), unit.getMethod("getTrainerIdPart"),
                    command.getMethod("startTrainerBattle", ServerPlayer.class, String.class,
                        int.class, unit, format));
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Could not resolve gym doubles integration", error);
            }
        }
    }
}
