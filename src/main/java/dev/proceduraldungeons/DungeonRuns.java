package dev.proceduraldungeons;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.PacketDistributor;

final class DungeonRuns {
    static final String MOB_TAG = "procedural_dungeons.mob";
    private static final String RETURN_TAG = "procedural_dungeons.return";
    private static final String PROGRESS_TAG = "procedural_dungeons.progress";
    private static final int SLOTS = 32;
    private static final TagKey<Item> HEALING_LOOT = TagKey.create(Registries.ITEM,
        ResourceLocation.fromNamespaceAndPath(ProceduralDungeons.ID, "rewards/health_consumables"));
    private static final TicketType<UUID> TRAINER_TICKET = TicketType.create("procedural_dungeons_trainer", Comparator.<UUID>naturalOrder());

    private final MinecraftServer server;
    private final Map<UUID, Run> active = new HashMap<>();

    DungeonRuns(MinecraftServer server) {
        this.server = server;
    }

    void close() {
        active.values().forEach(run -> CobblemonEncounters.release(run.opponent));
        active.clear();
    }

    boolean start(ServerPlayer player, InteractionHand hand) {
        if (active.containsKey(player.getUUID()) || player.level().dimension().equals(ProceduralDungeons.DIMENSION)) {
            tell(player, "busy");
            return false;
        }
        ServerLevel level = server.getLevel(ProceduralDungeons.DIMENSION);
        int slot = availableSlot();
        if (level == null || slot < 0 || player.isPassenger() || player.isSpectator()) {
            tell(player, "unavailable");
            return false;
        }
        DungeonConfig.Rules rules = DungeonConfig.rules();
        if (!rules.pokemon() && level.getDifficulty() == Difficulty.PEACEFUL) {
            tell(player, "peaceful");
            return false;
        }
        if (rules.pokemon() && !CobblemonEncounters.available()) {
            tell(player, "pokemon_unavailable");
            return false;
        }
        List<String> species = rules.pokemon() ? CobblemonEncounters.species(rules.allSpecies(), rules.species()) : List.of();
        if (rules.pokemon() && species.isEmpty()) {
            tell(player, "pokemon_unavailable");
            return false;
        }
        FloorDifficulty difficulty = difficultyFor(player, rules);
        if (difficulty == null) {
            tell(player, "party_empty");
            return false;
        }
        boolean rumbleTrainers = rules.pokemon() && !rules.trainerRooms().isEmpty()
            && RumbleDungeonTrainers.installed();
        if (rumbleTrainers && !RumbleDungeonTrainers.available()) {
            tell(player, "trainer_unavailable");
            return false;
        }
        if ((!rules.pokemon() && rules.pool().isEmpty()) || rules.reward() == Items.AIR) {
            tell(player, "invalid_config");
            return false;
        }

        CompoundTag progress = player.getPersistentData().getCompound(PROGRESS_TAG).copy();
        long floor = Math.clamp(progress.getLong("cleared"), 0L, Long.MAX_VALUE - 2) + 1;
        if (rules.pokemon() && floor > 1 && progress.getInt("lastLevel") > 0) {
            difficulty = difficulty.startingAt(progress.getInt("lastLevel") + 1);
        }
        difficulty = difficulty.forFloor(floor, rules.roomGrowth());
        DungeonArena arena = buildFloor(level, slot, 0, difficulty.rooms(), rules);
        if (arena == null) {
            tell(player, "unavailable");
            return false;
        }

        boolean consumesKey = !player.isCreative();
        rememberReturnPosition(player);
        if (!enterFloor(player, arena)) {
            player.getPersistentData().remove(RETURN_TAG);
            arena.clear();
            tell(player, "unavailable");
            return false;
        }
        player.setGameMode(GameType.ADVENTURE);
        Run run = new Run(slot, arena, rules, server.getTickCount(), consumesKey, species, rumbleTrainers, difficulty, progress);
        run.floor = floor;
        run.moveRewards.load(progress.getCompound("moves"));
        active.put(player.getUUID(), run);
        if (consumesKey) {
            ItemStack key = player.getItemInHand(hand);
            ItemStack returnKey = ProceduralDungeons.returnKey(run.id);
            key.shrink(1);
            if (key.isEmpty()) {
                player.setItemInHand(hand, returnKey);
            } else {
                give(player, returnKey);
            }
        }
        tell(player, "start");
        if (floor > 1) {
            tell(player, "resume_floor", floor);
        }
        player.heal(player.getMaxHealth());
        tell(player, "entry_player_heal");
        announceDifficulty(player, rules, difficulty);
        return true;
    }

    boolean next(ServerPlayer player) {
        Run run = active.get(player.getUUID());
        if (run == null || !run.floorCleared || !player.isAlive() || player.level() != run.arena.level) {
            tell(player, "next_unavailable");
            return false;
        }
        FloorDifficulty difficulty = difficultyFor(player, run.rules);
        if (difficulty == null) {
            tell(player, "party_empty");
            return false;
        }
        if (run.rules.pokemon()) {
            difficulty = difficulty.startingAt(run.difficulty.level(run.difficulty.rooms()) + 1);
        }
        int bank = 1 - run.bank;
        difficulty = difficulty.forFloor(run.floor + 1, run.rules.roomGrowth());
        DungeonArena next = buildFloor(run.arena.level, run.slot, bank, difficulty.rooms(), run.rules);
        if (next == null) {
            tell(player, "unavailable");
            return false;
        }
        if (!enterFloor(player, next)) {
            next.clear();
            tell(player, "unavailable");
            return false;
        }
        DungeonArena previous = run.arena;
        run.arena = next;
        run.difficulty = difficulty;
        run.bank = bank;
        run.floor++;
        run.room = 1;
        run.startTick = server.getTickCount();
        run.floorCleared = false;
        run.waitingForPlayer = true;
        run.pendingRewards.clear();
        previous.clear();
        tell(player, "next_floor", run.floor);
        announceDifficulty(player, run.rules, difficulty);
        return true;
    }

    private static void grantFloorMoves(ServerPlayer player, Run run) {
        if (run.rules.pokemon() && run.floor >= run.progress.getLong("rewardedFloor")
            && run.floor > run.progress.getLong("finishRewardedFloor")) {
            run.progress.putLong("finishRewardedFloor", run.floor);
            run.moveRewards.earnFloor();
            saveProgress(player, run);
            if (run.rules.moveRewards().rounds() > 0 && prepareMoveRewards(player, run)) {
                player.displayClientMessage(Component.translatable("procedural_dungeons.moves_hud", run.moveRewards.picks()), true);
                tell(player, "moves_open");
            } else if (run.rules.moveRewards().rounds() > 0) {
                tell(player, "move_pool_empty");
            }
        }
    }

    boolean openMoves(ServerPlayer player) {
        Run run = active.get(player.getUUID());
        if (!canUseMoveRewards(player, run) || !prepareMoveRewards(player, run)) {
            tell(player, "moves_unavailable");
            return false;
        }
        PacketDistributor.sendToPlayer(player, run.moveRewards.menu(false));
        return true;
    }

    boolean useStation(ServerPlayer player, BlockPos clicked) {
        Run run = active.get(player.getUUID());
        if (run == null || player.level() != run.arena.level) {
            return false;
        }
        DungeonGym gym = run.arena.gym;
        if (gym != null && clicked.equals(gym.entrance) && !gym.attempted && run.room >= gym.room) {
            enterGym(player, run);
            return true;
        }
        var station = run.arena.stationAt(clicked);
        if (station == null) {
            return false;
        }
        switch (station) {
            case NEXT -> next(player);
            case MOVES -> openMoves(player);
            case HEAL -> healAtStation(player, run);
            case HEAL_SPENT -> tell(player, "heal_spent");
        }
        return true;
    }

    private static void enterGym(ServerPlayer player, Run run) {
        DungeonGym gym = run.arena.gym;
        if (run.trainerBattle || run.opponent != null || !CobblemonEncounters.hasReadyPokemon(player)
            || RealtimeDungeonCombat.engagement(player) != null || DungeonGym.hasInstance(player)) {
            tell(player, "gym_unavailable");
            return;
        }
        gym.active = true;
        gym.returnPosition = player.position();
        if (!gym.enter(player) || player.level() == run.arena.level) {
            if (DungeonGym.hasInstance(player)) {
                DungeonGym.close(player, false);
            }
            gym.active = false;
            tell(player, "gym_unavailable");
            return;
        }
        gym.attempted = true;
        run.arena.consumeGymEntrance(gym.entrance);
        if (DungeonGym.offersRealtimeDoubles(player)) {
            tell(player, "trainer_choice");
        }
    }

    boolean inGym(ServerPlayer player) {
        Run run = active.get(player.getUUID());
        return run != null && run.arena.gym != null && run.arena.gym.active;
    }

    void recordGymDoubleWin(ServerPlayer player) {
        Run run = active.get(player.getUUID());
        if (run != null && run.arena.gym != null && run.arena.gym.active && run.arena.gym.doubleWins < 3) {
            run.arena.gym.doubleWins++;
        }
    }

    int[] gymLevels(ServerPlayer player) {
        if (!inGym(player)) {
            return null;
        }
        Run run = active.get(player.getUUID());
        return run.arena.gym.levels(run.difficulty);
    }

    void deferGymPp(DungeonGym.PartyPp entry) {
        Run run = active.get(entry.player().getUUID());
        if (run != null && run.arena.gym != null && run.arena.gym.active) {
            run.arena.gym.pendingPp = entry;
        }
    }

    void flushGymPp(ServerPlayer player) {
        Run run = active.get(player.getUUID());
        if (run != null && run.arena.gym != null) {
            run.arena.gym.flushPp();
        }
    }

    boolean completeGym(ServerPlayer player, String type) {
        if (!inGym(player)) {
            return false;
        }
        Run run = active.get(player.getUUID());
        if (run.arena.gym.type.equals(type)) {
            run.arena.gym.won = true;
            DungeonGym.close(player, true);
        }
        return true;
    }

    private static void healAtStation(ServerPlayer player, Run run) {
        if (!run.rules.pokemon() || !player.isAlive() || player.isSpectator() || run.opponent != null || run.trainerBattle) {
            tell(player, "heal_unavailable");
            return;
        }
        switch (CobblemonEncounters.healParty(player)) {
            case HEALED -> {
                run.arena.consumeHealingStation();
                tell(player, "heal_success");
            }
            case UNNEEDED -> tell(player, "heal_unneeded");
            case FAILED -> tell(player, "heal_unavailable");
        }
    }

    void pickMove(ServerPlayer player, UUID token, int index) {
        Run run = active.get(player.getUUID());
        if (!canUseMoveRewards(player, run)) {
            PacketDistributor.sendToPlayer(player, new DungeonMovePayloads.OfferMenu(token, 0, 0, 0, 0, false, true, List.of()));
            return;
        }
        var offer = run.moveRewards.pick(token, index,
            choice -> CobblemonEncounters.claimMove(player, choice, run.rules.moveRewards().restrictLearnset()));
        if (offer != null) {
            tell(player, "move_unlocked", offer.pokemonName(), offer.moveName());
        } else {
            tell(player, "move_unlock_unavailable");
        }
        prepareMoveRewards(player, run);
        PacketDistributor.sendToPlayer(player, run.moveRewards.menu(true));
    }

    private static boolean canUseMoveRewards(ServerPlayer player, Run run) {
        if (run == null || !run.rules.pokemon() || !player.isAlive() || player.level() != run.arena.level
            || run.trainerBattle || (run.arena.gym != null && run.arena.gym.active)) {
            return false;
        }
        return (run.floorCleared && atRewardRoom(player, run.arena, run.difficulty.rooms()))
            || (DungeonConfig.movesAtStart() && atRewardRoom(player, run.arena, 0));
    }

    private static boolean atRewardRoom(ServerPlayer player, DungeonArena arena, int room) {
        BlockPos center = arena.center(room);
        return Math.abs(player.getX() - center.getX() - 0.5) <= DungeonArena.RADIUS
            && Math.abs(player.getZ() - center.getZ() - 0.5) <= DungeonArena.RADIUS
            && player.getY() >= DungeonArena.FLOOR && player.getY() <= DungeonArena.FLOOR + 9;
    }

    private static boolean prepareMoveRewards(ServerPlayer player, Run run) {
        boolean prepared = run.moveRewards.prepare(rules -> CobblemonEncounters.offerMoves(player, rules));
        saveProgress(player, run);
        return prepared;
    }

    private static void saveProgress(ServerPlayer player, Run run) {
        run.progress.put("moves", run.moveRewards.save());
        player.getPersistentData().put(PROGRESS_TAG, run.progress);
    }

    private static void earnDoubleReward(ServerPlayer player, Run run) {
        int roomBit = 1 << (run.room - 1);
        int claimedRooms = run.progress.getInt("doubleRewardRooms");
        if ((claimedRooms & roomBit) == 0) {
            run.progress.putInt("doubleRewardRooms", claimedRooms | roomBit);
            run.moveRewards.earnDoubleBattle();
            saveProgress(player, run);
            tell(player, "double_reward");
        }
    }

    boolean resetProgress(ServerPlayer player) {
        if (active.containsKey(player.getUUID()) || player.getPersistentData().contains(RETURN_TAG, Tag.TAG_COMPOUND)
            || player.level().dimension().equals(ProceduralDungeons.DIMENSION)) {
            tell(player, "reset_outside");
            return false;
        }
        player.getPersistentData().remove(PROGRESS_TAG);
        tell(player, "progress_reset");
        return true;
    }

    private static FloorDifficulty difficultyFor(ServerPlayer player, DungeonConfig.Rules rules) {
        if (!rules.pokemon()) {
            return new FloorDifficulty(rules.rooms(), 0, 0, 0);
        }
        return FloorDifficulty.forParty(CobblemonEncounters.partyLevels(player), rules.minPartyRooms(),
            rules.maxPartyRooms(), rules.levelsPerExtraRoom());
    }

    private static void announceDifficulty(ServerPlayer player, DungeonConfig.Rules rules, FloorDifficulty difficulty) {
        if (rules.pokemon()) {
            tell(player, "party_difficulty", difficulty.rooms(), difficulty.firstLevel(),
                difficulty.level(difficulty.rooms()), difficulty.maxLevel());
            tell(player, "heal_available");
        }
    }

    private static DungeonArena buildFloor(ServerLevel level, int slot, int bank, int rooms, DungeonConfig.Rules rules) {
        long seed = level.random.nextLong();
        DungeonGym gym = rules.pokemon() ? DungeonGym.roll(level, rooms, rules.trainerRooms()) : null;
        DungeonArena arena = new DungeonArena(level, slot, bank, DungeonLayout.generate(seed, rooms + 1), gym);
        try {
            arena.build(rules.pokemon(), rules.trainerRooms(), rules.terrainChances(), seed);
            return arena;
        } catch (RuntimeException exception) {
            ProceduralDungeons.LOGGER.error("Could not generate dungeon with seed {}", seed, exception);
            arena.clear();
            return null;
        }
    }

    private static boolean enterFloor(ServerPlayer player, DungeonArena arena) {
        BlockPos entry = arena.center(0);
        return player.teleportTo(arena.level, entry.getX() + 0.5, entry.getY(), entry.getZ() + 0.5,
            Set.of(), arena.exitDirection(0).toYRot(), 0);
    }

    private int availableSlot() {
        boolean[] used = new boolean[SLOTS];
        active.values().forEach(run -> used[run.slot] = true);
        for (int slot = 0; slot < used.length; slot++) {
            if (!used[slot]) {
                return slot;
            }
        }
        return -1;
    }

    boolean leave(ServerPlayer player) {
        if (!player.getPersistentData().contains(RETURN_TAG, Tag.TAG_COMPOUND) || !player.isAlive()) {
            tell(player, "none");
            return false;
        }
        Run current = active.get(player.getUUID());
        if (inGym(player)) {
            CobblemonEncounters.leaveBattle(player);
            current.arena.gym.flushPp();
            if (!DungeonGym.close(player, true)) {
                tell(player, "exit_failed");
                return false;
            }
            current.arena.gym.active = false;
        }
        if (current != null && current.trainerBattle) {
            current.leaving = true;
            switch (RumbleDungeonTrainers.leave(player)) {
                case FAILED -> {
                    current.leaving = false;
                    tell(player, "exit_failed");
                    return false;
                }
                case RETURNING -> {
                    tell(player, "returning");
                    return true;
                }
                case READY -> { }
            }
        }
        if (!finishLeave(player, current)) {
            return false;
        }
        Run run = active.remove(player.getUUID());
        if (run != null) {
            clearRun(run);
        }
        return true;
    }

    private boolean finishLeave(ServerPlayer player, Run run) {
        if (run != null && run.rules.pokemon()) {
            RealtimeDungeonCombat.leave(player);
            CobblemonEncounters.leaveBattle(player);
        }
        if (!restoreReturnPosition(player)) {
            return false;
        }
        tell(player, "returned");
        return true;
    }

    boolean requestKeyExit(ServerPlayer player, UUID bound) {
        Run run = active.get(player.getUUID());
        if (run == null || (bound != null && !bound.equals(run.id))) {
            tell(player, "return_key_expired");
            return false;
        }
        PacketDistributor.sendToPlayer(player, new DungeonExitPayloads.Prompt(run.id));
        return true;
    }

    boolean inTrainerArena(ServerPlayer player) {
        Run run = active.get(player.getUUID());
        return run != null && run.trainerBattle;
    }

    void confirmKeyExit(ServerPlayer player, UUID runId) {
        Run run = active.get(player.getUUID());
        if (run == null || !run.id.equals(runId)
            || (player.level() != run.arena.level && !run.trainerBattle && !inGym(player))) {
            return;
        }
        leave(player);
    }

    boolean challengeTrainer(ServerPlayer player, Entity target) {
        Run run = active.get(player.getUUID());
        if (run == null || !run.rumbleTrainers || run.opponent == null || run.opponent.mob != target
            || !run.rules.trainerRooms().contains(run.room)) {
            return false;
        }
        if (run.trainerBattle || CobblemonEncounters.defeated(run.opponent)) {
            return true;
        }
        if (!DungeonTrainerDialogue.open(player, target.getDisplayName(),
            doubles -> startTrainerBattle(player, run, target, doubles))) {
            tell(player, "trainer_start_failed");
        }
        return true;
    }

    private void startTrainerBattle(ServerPlayer player, Run run, Entity target, boolean doubles) {
        if (active.get(player.getUUID()) != run || run.trainerBattle || run.leaving || run.opponent == null
            || run.opponent.mob != target || target.isRemoved() || !player.isAlive()
            || player.level() != run.arena.level || player.distanceToSqr(target) > 64
            || CobblemonEncounters.defeated(run.opponent)) {
            return;
        }
        List<String> team = run.selectedSpecies;
        if (doubles) {
            var expanded = new ArrayList<>(team.subList(0, Math.min(team.size(), 4)));
            while (expanded.size() < 4) {
                String species = run.deck.draw(run.arena.level.random::nextInt);
                if (expanded.size() >= run.species.size() || !expanded.contains(species)) {
                    expanded.add(species);
                }
            }
            team = expanded;
        }
        run.trainerBattle = true;
        run.trainerReturnTick = server.getTickCount();
        CobblemonEncounters.Opponent opponent = run.opponent;
        ChunkPos chunk = opponent.mob.chunkPosition();
        UUID trainerId = opponent.mob.getUUID();
        ServerLevel origin = run.arena.level;
        origin.getChunkSource().addRegionTicket(TRAINER_TICKET, chunk, 2, trainerId);
        boolean started = RumbleDungeonTrainers.start(player, opponent.mob, team,
            run.difficulty.level(run.room), doubles, won -> server.execute(() -> {
                if (active.get(player.getUUID()) == run && !run.leaving) {
                    if (won) {
                        CobblemonEncounters.trainerWon(opponent);
                        if (doubles) {
                            earnDoubleReward(player, run);
                        }
                    } else {
                        tell(player, "trainer_retry");
                    }
                }
            }), () -> server.execute(() -> {
                origin.getChunkSource().removeRegionTicket(TRAINER_TICKET, chunk, 2, trainerId);
                run.trainerBattle = false;
                run.trainerReturnTick = server.getTickCount();
            }));
        if (!started) {
            origin.getChunkSource().removeRegionTicket(TRAINER_TICKET, chunk, 2, trainerId);
            run.trainerBattle = false;
            tell(player, "trainer_start_failed");
        }
    }

    void tick() {
        int now = server.getTickCount();
        for (Iterator<Map.Entry<UUID, Run>> it = active.entrySet().iterator(); it.hasNext();) {
            Map.Entry<UUID, Run> entry = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Run run = entry.getValue();
            if (player == null || updateRun(player, run, now)) {
                clearRun(run);
                it.remove();
            }
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isAlive() && !active.containsKey(player.getUUID())
                && player.getPersistentData().contains(RETURN_TAG, Tag.TAG_COMPOUND)) {
                restoreReturnPosition(player);
            }
        }
    }

    private static void clearRun(Run run) {
        if (run.trainerBattle && run.opponent != null) {
            Mob trainer = run.opponent.mob;
            run.arena.level.getChunkSource().removeRegionTicket(TRAINER_TICKET, trainer.chunkPosition(), 2, trainer.getUUID());
        }
        CobblemonEncounters.release(run.opponent);
        run.arena.clear();
    }

    private boolean updateRun(ServerPlayer player, Run run, int now) {
        DungeonGym gym = run.arena.gym;
        if (gym != null) {
            gym.flushPp();
        }
        if (!player.isAlive()) {
            if (gym != null && gym.active) {
                DungeonGym.close(player, false);
            }
            return true;
        }
        if (gym != null && gym.active) {
            if (player.level() != run.arena.level) {
                if (gym.won && now % 20 == 0 && DungeonGym.hasInstance(player)) {
                    DungeonGym.close(player, true);
                }
                Vec3 position = gym.returnPosition;
                if (DungeonGym.hasInstance(player) || !player.teleportTo(run.arena.level,
                    position.x, position.y, position.z, Set.of(), player.getYRot(), player.getXRot())) {
                    run.startTick++;
                    return false;
                }
            }
            gym.active = false;
            if (gym.won) {
                prepareRoomReward(player, run, gym.room);
                prepareRoomReward(player, run, gym.room);
                int rounds = Math.max(1, gym.doubleWins);
                run.moveRewards.earnBonusRounds(rounds);
                saveProgress(player, run);
                tell(player, "gym_won", rounds);
            } else {
                tell(player, "gym_lost");
            }
        }
        if (run.leaving && (!run.trainerBattle || player.level() == run.arena.level)) {
            return finishLeave(player, run);
        }
        if (run.trainerBattle) {
            run.startTick++;
            return false;
        }
        if (player.level() != run.arena.level || player.getY() < DungeonArena.FLOOR - 8) {
            if (run.trainerReturnTick != -1 && now - run.trainerReturnTick < 100) {
                return false;
            }
            return restoreReturnPosition(player);
        }
        if (!run.pendingRewards.isEmpty() && now % 20 == 0) {
            run.pendingRewards.removeIf(reward -> storeRoomRewards(run.arena, reward));
        }
        if (run.floorCleared) {
            return false;
        }
        if (!run.rules.pokemon() && run.arena.level.getDifficulty() == Difficulty.PEACEFUL) {
            return restoreReturnPosition(player);
        }
        if (run.rules.timeLimitTicks() > 0 && now - run.startTick >= run.rules.timeLimitTicks()) {
            if (restoreReturnPosition(player)) {
                tell(player, "timeout");
                return true;
            }
            return false;
        }
        if (run.waitingForPlayer) {
            BlockPos center = run.arena.center(run.room);
            if (Math.abs(player.getX() - center.getX() - 0.5) > 4.0
                || Math.abs(player.getZ() - center.getZ() - 0.5) > 4.0) {
                return false;
            }
            if (gym != null && gym.room == run.room) {
                tell(player, "gym_found");
                advanceRoom(player, run);
                return false;
            }
            boolean spawned = run.rules.pokemon() ? spawnPokemon(run, center, player) : spawnRoom(run, center, player);
            if (!spawned) {
                if (!restoreReturnPosition(player)) {
                    return false;
                }
                if (run.consumesKey && run.floor == 1 && run.room == 1) {
                    give(player, new ItemStack(ProceduralDungeons.KEY.get()));
                    tell(player, "key_refunded");
                }
                tell(player, "spawn_failed");
                return true;
            }
            run.waitingForPlayer = false;
            tell(player, "enter_room", run.room, run.difficulty.rooms());
            if (run.rules.pokemon()) {
                boolean trainer = run.rules.trainerRooms().contains(run.room);
                tell(player, trainer ? (run.rumbleTrainers ? "trainer_choice" : "trainer_battle")
                    : run.rules.hostilePokemon() ? "hostile_pokemon" : "pokemon_battle");
            }
            return false;
        }
        if (run.rules.pokemon()) {
            if (!CobblemonEncounters.defeated(run.opponent)) {
                if (run.opponent.mob.isRemoved()) {
                    CobblemonEncounters.release(run.opponent);
                    run.opponent = null;
                    run.waitingForPlayer = true;
                } else if (run.rules.hostilePokemon() && !run.rules.trainerRooms().contains(run.room)) {
                    run.opponent.attackPlayer(player, run.arena.center(run.room), run.rules.hostileRange(), now);
                }
                return false;
            }
            CobblemonEncounters.release(run.opponent);
            if (!run.opponent.mob.isDeadOrDying() && !run.opponent.mob.isRemoved()) {
                run.opponent.mob.discard();
            }
            run.opponent = null;
            run.selectedSpecies = List.of();
            run.trainerReturnTick = -1;
        } else {
            run.mobs.removeIf(mob -> mob.isDeadOrDying() || mob.isRemoved());
            if (!run.mobs.isEmpty()) {
                return false;
            }
        }
        if (run.arena.level.random.nextInt(100) < run.rules.chestRewards().chance()) {
            prepareRoomReward(player, run, run.room);
        }
        advanceRoom(player, run);
        return false;
    }

    private void advanceRoom(ServerPlayer player, Run run) {
        if (run.room == run.difficulty.rooms()) {
            run.arena.revealFinish();
            run.floorCleared = true;
            run.progress.putLong("cleared", run.floor);
            run.progress.putInt("lastLevel", run.difficulty.level(run.room));
            run.progress.remove("doubleRewardRooms");
            saveProgress(player, run);
            tell(player, "floor_clear", run.floor);
            grantFloorMoves(player, run);
        } else {
            run.arena.openGate(run.room);
            run.room++;
            run.waitingForPlayer = true;
            tell(player, "room_clear");
        }
    }

    private void prepareRoomReward(ServerPlayer player, Run run, int room) {
        ServerLevel level = run.arena.level;
        List<ResourceLocation> tables = run.rules.lootTables();
        ResourceLocation baseId = null;
        LootTable base = LootTable.EMPTY;
        if (!tables.isEmpty()) {
            int tier = (int) Math.min(tables.size() - 1, (run.floor - 1) / run.rules.rewardTierFloors());
            baseId = tables.get(tier);
            if (!baseId.toString().equals("procedural_dungeons:item_reward")) {
                base = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, baseId));
                if (base == LootTable.EMPTY) {
                    ProceduralDungeons.LOGGER.warn("Dungeon loot table {} unavailable; using the configured item reward", baseId);
                }
            }
        }
        RoomReward reward = new RoomReward(room, new ArrayDeque<>());
        Deque<ItemStack> loot = reward.loot();
        LootParams params = new LootParams.Builder(level)
            .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(run.arena.center(room)))
            .withOptionalParameter(LootContextParams.THIS_ENTITY, player)
            .withLuck(player.getLuck())
            .create(LootContextParamSets.CHEST);
        var settings = run.rules.chestRewards();
        DungeonRewardPools.add(loot, settings, level.random);
        if (level.random.nextInt(100) < settings.vanillaTreasureChance()) {
            String table = run.floor > run.rules.rewardTierFloors() ? "deep_treasure" : "vanilla_treasure";
            var id = ResourceLocation.fromNamespaceAndPath(ProceduralDungeons.ID, table);
            server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id)).getRandomItems(params, loot::add);
        }
        if (base != LootTable.EMPTY) {
            base.getRandomItems(params, loot::add);
        } else if (baseId != null) {
            loot.add(new ItemStack(run.rules.reward(), run.rules.rewardCount()));
        }
        for (ResourceLocation id : run.rules.rewardSupplementTables()) {
            if (!id.equals(baseId)) {
                LootTable table = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
                table.getRandomItems(params, loot::add);
            }
        }
        for (DungeonConfig.RewardBonus bonus : run.rules.rewardBonuses()) {
            if (level.random.nextInt(100) < bonus.chance()) {
                loot.add(new ItemStack(bonus.item(), bonus.count()));
            }
        }
        loot.removeIf(stack -> stack.isEmpty() || DungeonRewardPools.excludedBall(stack)
            || (!settings.allowHealing() && isHealingConsumable(stack)));
        DungeonRewardPools.limitVitamins(loot);
        if (loot.isEmpty()) {
            loot.add(new ItemStack(Items.EMERALD, run.rules.rewardCount()));
        }
        if (!storeRoomRewards(run.arena, reward)) {
            run.pendingRewards.add(reward);
        }
        tell(player, "reward_chest");
    }

    private static boolean storeRoomRewards(DungeonArena arena, RoomReward reward) {
        var chest = arena.placeRewardChest(reward.room());
        if (chest == null) {
            return false;
        }
        fillRewardChest(chest, reward.loot(), arena.level.random);
        BlockPos position = chest.getBlockPos().above();
        while (!reward.loot().isEmpty()) {
            net.minecraft.world.Containers.dropItemStack(arena.level, position.getX() + 0.5, position.getY(),
                position.getZ() + 0.5, reward.loot().removeFirst());
        }
        return true;
    }

    static boolean isHealingConsumable(ItemStack stack) {
        if (stack.is(HEALING_LOOT)) {
            return true;
        }
        var potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion != null) {
            for (MobEffectInstance effect : potion.getAllEffects()) {
                if (restoresHealth(effect)) {
                    return true;
                }
            }
        }
        var food = stack.get(DataComponents.FOOD);
        return food != null && food.effects().stream().anyMatch(effect -> restoresHealth(effect.effect()));
    }

    private static boolean restoresHealth(MobEffectInstance effect) {
        return effect.getEffect().equals(MobEffects.HEAL) || effect.getEffect().equals(MobEffects.REGENERATION);
    }

    private record RoomReward(int room, Deque<ItemStack> loot) {}

    static void fillRewardChest(Container chest, Deque<ItemStack> loot, net.minecraft.util.RandomSource random) {
        var slots = new ArrayList<Integer>();
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            if (chest.getItem(slot).isEmpty()) {
                slots.add(slot);
            }
        }
        while (!slots.isEmpty() && !loot.isEmpty()) {
            ItemStack reward = loot.getFirst();
            int position = random.nextInt(slots.size());
            chest.setItem(slots.remove(position), reward.split(Math.min(chest.getMaxStackSize(), reward.getMaxStackSize())));
            if (reward.isEmpty()) {
                loot.removeFirst();
            }
        }
    }

    private static boolean spawnPokemon(Run run, BlockPos center, ServerPlayer player) {
        boolean trainer = run.rules.trainerRooms().contains(run.room);
        int rank = run.difficulty.level(run.room);
        if (trainer) {
            if (run.selectedSpecies.isEmpty()) {
                List<String> team = new ArrayList<>();
                int size = Math.min(run.rules.trainerTeam(), run.species.size());
                while (team.size() < size) {
                    String species = run.deck.draw(run.arena.level.random::nextInt);
                    if (!team.contains(species)) {
                        team.add(species);
                    }
                }
                run.selectedSpecies = List.copyOf(team);
            }
            run.opponent = CobblemonEncounters.spawnTrainer(run.arena.level, player, center, run.selectedSpecies, rank, run.rumbleTrainers);
            return run.opponent != null;
        }
        for (int tries = 0; tries < Math.min(16, run.species.size()); tries++) {
            String species = run.selectedSpecies.isEmpty() ? run.deck.draw(run.arena.level.random::nextInt) : run.selectedSpecies.getFirst();
            run.opponent = CobblemonEncounters.spawn(run.arena.level, player, center, species, rank);
            if (run.opponent != null) {
                run.selectedSpecies = List.of(species);
                return true;
            }
            run.selectedSpecies = List.of();
        }
        return false;
    }

    private boolean spawnRoom(Run run, BlockPos center, ServerPlayer player) {
        int target = Math.min(24, run.rules.mobs() + (run.room - 1) * run.rules.bonus());
        List<DungeonConfig.Monster> candidates = new ArrayList<>(run.rules.pool());
        ServerLevel level = run.arena.level;
        for (int i = 0; i < target && !candidates.isEmpty();) {
            DungeonConfig.Monster chosen = choose(candidates, level.random);
            Entity entity = chosen.type().create(level);
            if (!(entity instanceof Mob mob)) {
                candidates.remove(chosen);
                continue;
            }
            boolean spawned = false;
            for (int attempt = 0; attempt < 16; attempt++) {
                int dx = level.random.nextInt(13) - 6;
                int dz = level.random.nextInt(13) - 6;
                double x = center.getX() + dx + 0.5;
                double z = center.getZ() + dz + 0.5;
                double offsetX = x - player.getX();
                double offsetZ = z - player.getZ();
                if (offsetX * offsetX + offsetZ * offsetZ < 9) {
                    continue;
                }
                mob.moveTo(x, center.getY(), z, level.random.nextFloat() * 360.0F, 0);
                if (!level.noCollision(mob)) {
                    continue;
                }
                EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.STRUCTURE, null);
                mob.setPersistenceRequired();
                mob.addTag(MOB_TAG);
                if (level.addFreshEntity(mob)) {
                    run.mobs.add(mob);
                    spawned = true;
                }
                break;
            }
            if (!spawned) {
                candidates.remove(chosen);
            } else {
                i++;
            }
        }
        return !run.mobs.isEmpty();
    }

    private static DungeonConfig.Monster choose(List<DungeonConfig.Monster> monsters, RandomSource random) {
        long total = 0;
        for (DungeonConfig.Monster monster : monsters) {
            total += monster.weight();
        }
        long roll = (long) (random.nextDouble() * total);
        for (DungeonConfig.Monster monster : monsters) {
            roll -= monster.weight();
            if (roll < 0) {
                return monster;
            }
        }
        throw new IllegalStateException("Empty monster pool");
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack) && !stack.isEmpty()) {
            player.drop(stack, false);
        }
    }

    private static void rememberReturnPosition(ServerPlayer player) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dimension", player.level().dimension().location().toString());
        tag.putDouble("x", player.getX());
        tag.putDouble("y", player.getY());
        tag.putDouble("z", player.getZ());
        tag.putFloat("yaw", player.getYRot());
        tag.putFloat("pitch", player.getXRot());
        tag.putInt("mode", player.gameMode.getGameModeForPlayer().getId());
        player.getPersistentData().put(RETURN_TAG, tag);
    }

    static void copyReturnPosition(Player original, Player replacement) {
        if (original.getPersistentData().contains(RETURN_TAG, Tag.TAG_COMPOUND)) {
            replacement.getPersistentData().put(RETURN_TAG, original.getPersistentData().getCompound(RETURN_TAG).copy());
        }
        if (original.getPersistentData().contains(PROGRESS_TAG, Tag.TAG_COMPOUND)) {
            replacement.getPersistentData().put(PROGRESS_TAG, original.getPersistentData().getCompound(PROGRESS_TAG).copy());
        }
    }

    private boolean restoreReturnPosition(ServerPlayer player) {
        CompoundTag tag = player.getPersistentData().getCompound(RETURN_TAG);
        ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("dimension"));
        ServerLevel target = dimension == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        boolean moved;
        if (target == null || target.dimension().equals(ProceduralDungeons.DIMENSION)) {
            target = server.overworld();
            BlockPos spawn = target.getSharedSpawnPos();
            moved = player.teleportTo(target, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, Set.of(), 0, 0);
        } else {
            moved = player.teleportTo(target, tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"), Set.of(),
                tag.getFloat("yaw"), tag.getFloat("pitch"));
        }
        if (moved) {
            player.setGameMode(GameType.byId(tag.getInt("mode")));
            player.getPersistentData().remove(RETURN_TAG);
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                if (ProceduralDungeons.returnKeyRun(player.getInventory().getItem(slot)) != null) {
                    player.getInventory().setItem(slot, ItemStack.EMPTY);
                }
            }
            deliverLegacyReward(player, tag);
        }
        return moved;
    }

    // Older builds queued already-earned item rewards in the player's return data.
    private static void deliverLegacyReward(ServerPlayer player, CompoundTag tag) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("reward"));
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            return;
        }
        var item = BuiltInRegistries.ITEM.get(id);
        int remaining = tag.getInt("rewardCount");
        while (remaining > 0 && item != Items.AIR) {
            ItemStack reward = new ItemStack(item);
            int count = Math.min(remaining, reward.getMaxStackSize());
            reward.setCount(count);
            give(player, reward);
            remaining -= count;
        }
    }

    private static void tell(ServerPlayer player, String message, Object... args) {
        player.displayClientMessage(Component.translatable("procedural_dungeons." + message, args), false);
    }

    private static final class Run {
        final UUID id = UUID.randomUUID();
        final int slot;
        DungeonArena arena;
        final DungeonConfig.Rules rules;
        final DungeonMoveRewards moveRewards;
        final CompoundTag progress;
        int startTick;
        final boolean consumesKey;
        final List<String> species;
        final SpeciesDeck deck;
        final boolean rumbleTrainers;
        FloorDifficulty difficulty;
        final List<RoomReward> pendingRewards = new ArrayList<>();
        List<String> selectedSpecies = List.of();
        final List<Mob> mobs = new ArrayList<>();
        CobblemonEncounters.Opponent opponent;
        boolean trainerBattle;
        boolean leaving;
        int trainerReturnTick = -1;
        int room = 1;
        int bank;
        long floor = 1;
        boolean floorCleared;
        boolean waitingForPlayer = true;

        Run(int slot, DungeonArena arena, DungeonConfig.Rules rules, int startTick, boolean consumesKey,
            List<String> species, boolean rumbleTrainers, FloorDifficulty difficulty, CompoundTag progress) {
            this.slot = slot;
            this.arena = arena;
            this.rules = rules;
            this.moveRewards = new DungeonMoveRewards(rules.moveRewards());
            this.progress = progress;
            this.startTick = startTick;
            this.consumesKey = consumesKey;
            this.species = species;
            this.deck = new SpeciesDeck(species);
            this.rumbleTrainers = rumbleTrainers;
            this.difficulty = difficulty;
        }
    }
}
