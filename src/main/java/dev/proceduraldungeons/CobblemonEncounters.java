package dev.proceduraldungeons;

import java.lang.reflect.Method;
import java.util.List;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

final class CobblemonEncounters {
    private static final String PREFIX = "com.cobblemon.mod.common.";
    private static final Map<UUID, Opponent> OPPONENTS = new ConcurrentHashMap<>();
    private static final Map<Object, Map<UUID, Map<String, Integer>>> GYM_BATTLE_PP =
        java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final Set<Object> GYM_REALTIME_COPIES =
        java.util.Collections.newSetFromMap(java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>()));
    private static final int[][] SPAWN_OFFSETS = {{3, 0}, {-3, 0}, {0, 3}, {0, -3}, {0, 0}};
    private static Api api;
    private static boolean attempted;

    static boolean available() {
        if (!attempted && ModList.get().isLoaded("cobblemon")) {
            attempted = true;
            try {
                api = new Api();
            } catch (ReflectiveOperationException | LinkageError error) {
                ProceduralDungeons.LOGGER.error("The installed Cobblemon battle API could not be loaded", error);
            }
        }
        return api != null;
    }

    static Opponent spawn(ServerLevel level, ServerPlayer player, BlockPos center, String species, int rank) {
        try {
            Object props = api.properties(species, rank);
            Object entity = api.createEntity.invoke(props, level);
            if (!(entity instanceof Mob mob) || !Boolean.TRUE.equals(api.uncatchable.invoke(mob))) {
                ProceduralDungeons.LOGGER.warn("Cobblemon did not create an uncatchable dungeon opponent for {}", species);
                return null;
            }
            Object pokemon = api.getPokemon.invoke(mob);
            UUID id = (UUID) api.pokemonUuid.invoke(pokemon);
            if (place(level, player, center, mob)) {
                Opponent opponent = new Opponent(id, player.getUUID(), mob, pokemon);
                OPPONENTS.put(id, opponent);
                return opponent;
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            ProceduralDungeons.LOGGER.warn("Could not create dungeon Pokemon {}", species, error);
        }
        return null;
    }

    static List<String> species(boolean all, List<String> configured) {
        try {
            if (!all) {
                List<String> valid = new ArrayList<>();
                for (String name : configured) {
                    ResourceLocation id = ResourceLocation.tryParse(name.indexOf(':') < 0 ? "cobblemon:" + name : name);
                    if (id != null && api.speciesById.invoke(null, id) != null) {
                        valid.add(id.toString());
                    } else {
                        ProceduralDungeons.LOGGER.warn("Ignoring unknown dungeon Pokemon {}", name);
                    }
                }
                return valid.stream().distinct().toList();
            }
            List<String> names = new ArrayList<>();
            for (Object species : (Collection<?>) api.implemented.invoke(null)) {
                names.add(api.speciesId.invoke(species).toString());
            }
            return names.stream().distinct().sorted().toList();
        } catch (ReflectiveOperationException exception) {
            ProceduralDungeons.LOGGER.error("Could not read the Cobblemon species registry", exception);
            return List.of();
        }
    }

    static List<Object> team(List<String> names, int rank) throws ReflectiveOperationException {
        List<Object> team = new ArrayList<>();
        for (String name : names) {
            team.add(api.createPokemon.invoke(api.properties(name, rank)));
        }
        return team;
    }

    static List<Integer> partyLevels(ServerPlayer player) {
        try {
            List<Integer> levels = new ArrayList<>();
            for (Object pokemon : api.party(player)) {
                levels.add((Integer) api.pokemonLevel.invoke(pokemon));
            }
            return levels;
        } catch (ReflectiveOperationException error) {
            ProceduralDungeons.LOGGER.warn("Could not read dungeon player party levels", error);
            return List.of();
        }
    }

    static boolean hasReadyPokemon(ServerPlayer player) {
        try {
            for (Object pokemon : api.party(player)) {
                if ((Integer) api.pokemonHealth.invoke(pokemon) > 0) {
                    return true;
                }
            }
        } catch (ReflectiveOperationException error) {
            ProceduralDungeons.LOGGER.warn("Could not read dungeon player party HP", error);
        }
        return false;
    }

    enum HealingResult { HEALED, UNNEEDED, FAILED }

    static HealingResult healParty(ServerPlayer player) {
        try {
            Iterable<?> party = api.party(player);
            for (Object pokemon : party) {
                if (Boolean.TRUE.equals(api.canBeHealed.invoke(pokemon))) {
                    api.healParty.invoke(party);
                    return HealingResult.HEALED;
                }
            }
            return HealingResult.UNNEEDED;
        } catch (ReflectiveOperationException error) {
            ProceduralDungeons.LOGGER.warn("Could not heal the dungeon player party", error);
            return HealingResult.FAILED;
        }
    }

    static List<MoveOffer> offerMoves(ServerPlayer player, DungeonConfig.MoveRewards rules) {
        try {
            Collection<?> allMoves = rules.restrictLearnset() ? List.of() : (Collection<?>) api.allMoves.invoke(null);
            List<MoveCandidates> eligible = new ArrayList<>();
            for (Object pokemon : api.party(player)) {
                Collection<?> source = rules.restrictLearnset() ? learnset(pokemon) : allMoves;
                Set<Object> known = knownMoves(pokemon);
                List<Object> moves = new ArrayList<>();
                for (Object move : source) {
                    if (!known.contains(move) && usableRewardMove(move)) {
                        moves.add(move);
                    }
                }
                if (!moves.isEmpty()) {
                    eligible.add(new MoveCandidates((UUID) api.pokemonUuid.invoke(pokemon),
                        (Component) api.pokemonName.invoke(pokemon, false), moves));
                }
            }
            var random = player.getRandom();
            List<MoveOffer> offers = new ArrayList<>(rules.options());
            while (!eligible.isEmpty() && offers.size() < rules.options()) {
                List<MoveCandidates> pass = new ArrayList<>(eligible);
                while (!pass.isEmpty() && offers.size() < rules.options()) {
                    MoveCandidates candidate = pass.remove(random.nextInt(pass.size()));
                    Object move = candidate.moves().remove(random.nextInt(candidate.moves().size()));
                    offers.add(new MoveOffer(candidate.pokemon(), (String) api.moveId.invoke(move),
                        candidate.name(), (Component) api.moveName.invoke(move)));
                    if (candidate.moves().isEmpty()) {
                        eligible.remove(candidate);
                    }
                }
            }
            return offers;
        } catch (ReflectiveOperationException error) {
            ProceduralDungeons.LOGGER.warn("Could not prepare dungeon party move rewards", error);
            return List.of();
        }
    }

    static boolean claimMove(ServerPlayer player, MoveOffer offer, boolean restrictLearnset) {
        try {
            Object move = api.moveByName.invoke(null, offer.move());
            if (move == null || !usableRewardMove(move)) {
                return false;
            }
            for (Object pokemon : api.party(player)) {
                if (offer.pokemon().equals(api.pokemonUuid.invoke(pokemon))) {
                    if (knownMoves(pokemon).contains(move) || restrictLearnset && !learnset(pokemon).contains(move)) {
                        return false;
                    }
                    Object bench = api.benchedMoves.invoke(pokemon);
                    return Boolean.TRUE.equals(api.addBenchedMove.invoke(bench, api.benchedMoveConstructor.newInstance(move, 0)));
                }
            }
        } catch (ReflectiveOperationException error) {
            ProceduralDungeons.LOGGER.warn("Could not unlock a dungeon party move", error);
        }
        return false;
    }

    private static Set<?> learnset(Object pokemon) throws ReflectiveOperationException {
        return (Set<?>) api.legalMoves.invoke(api.formMoves.invoke(api.pokemonForm.invoke(pokemon)));
    }

    private static Set<Object> knownMoves(Object pokemon) throws ReflectiveOperationException {
        Set<Object> known = new java.util.HashSet<>((Set<?>) api.accessibleMoves.invoke(pokemon));
        for (Object move : (Iterable<?>) api.moveSet.invoke(pokemon)) {
            known.add(api.activeMoveTemplate.invoke(move));
        }
        return known;
    }

    private static boolean usableRewardMove(Object move) throws ReflectiveOperationException {
        return (int) api.movePp.invoke(move) > 0 && !"struggle".equals(api.moveId.invoke(move));
    }

    record MoveOffer(UUID pokemon, String move, Component pokemonName, Component moveName) {}

    static DungeonMovePayloads.Card moveCard(MoveOffer offer) {
        Component unknown = Component.literal("—");
        if (api != null) {
            try {
                Object move = api.moveByName.invoke(null, offer.move());
                if (move != null) {
                    return new DungeonMovePayloads.Card(offer.pokemon(), offer.move(), offer.pokemonName(), (Component) api.moveName.invoke(move),
                        (Component) api.moveDescription.invoke(move),
                        (Component) api.typeName.invoke(api.moveType.invoke(move)),
                        (Component) api.categoryName.invoke(api.moveCategory.invoke(move)),
                        (int) Math.round((double) api.movePower.invoke(move)), (int) api.movePp.invoke(move));
                }
            } catch (ReflectiveOperationException error) {
                ProceduralDungeons.LOGGER.warn("Could not display dungeon move details for {}", offer.move(), error);
            }
        }
        return new DungeonMovePayloads.Card(offer.pokemon(), offer.move(), offer.pokemonName(), offer.moveName(),
            Component.translatable("procedural_dungeons.moves_description_unavailable"), unknown, unknown, 0, 0);
    }

    private record MoveCandidates(UUID pokemon, Component name, List<Object> moves) {}

    @SuppressWarnings("unchecked")
    static void applyOriginalRumbleSkin(Object trainer) throws ReflectiveOperationException {
        ((Set<String>) api.appliedAspects.invoke(trainer)).add("rumble-gym-may");
        api.updateAspects.invoke(trainer);
    }

    static Opponent spawnTrainer(ServerLevel level, ServerPlayer player, BlockPos center, List<String> names, int rank,
                                 boolean rumble) {
        try {
            Object npc = api.npcConstructor.newInstance(level);
            Mob mob = (Mob) npc;
            Object template = api.npcById.invoke(null, ResourceLocation.parse(rumble
                ? "cobblemon_rumble_core:gym_trainer" : "cobblemon:standard"));
            if (template == null) {
                return null;
            }
            api.setNpc.invoke(npc, template);
            api.initializeNpc.invoke(npc, rank);
            if (rumble) {
                applyOriginalRumbleSkin(npc);
            }
            api.npcMovable.invoke(npc, false);
            api.npcInvulnerable.invoke(npc, true);
            mob.setCustomName(Component.translatable("procedural_dungeons.trainer_name"));
            mob.setCustomNameVisible(true);
            if (!rumble) {
                Object party = api.partyConstructor.newInstance(npc);
                List<Object> team = team(names, rank);
                for (int slot = 0; slot < team.size(); slot++) {
                    api.partySet.invoke(party, slot, team.get(slot));
                }
                api.setParty.invoke(npc, party);
                api.healAfterwards.invoke(api.npcBattle.invoke(npc), false);
            }
            if (place(level, player, center, mob)) {
                Opponent trainer = new Opponent(mob.getUUID(), player.getUUID(), mob, null);
                OPPONENTS.put(trainer.id, trainer);
                return trainer;
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            ProceduralDungeons.LOGGER.warn("Could not create dungeon trainer", exception);
        }
        return null;
    }

    private static boolean place(ServerLevel level, ServerPlayer player, BlockPos center, Mob mob) {
        for (int[] offset : SPAWN_OFFSETS) {
            double x = center.getX() + offset[0] + 0.5;
            double z = center.getZ() + offset[1] + 0.5;
            if (player.distanceToSqr(x, center.getY(), z) < 4.0) {
                continue;
            }
            mob.moveTo(x, center.getY(), z, 0, 0);
            if (!level.noCollision(mob)) {
                continue;
            }
            mob.setPersistenceRequired();
            mob.addTag(DungeonRuns.MOB_TAG);
            return level.addFreshEntity(mob);
        }
        return false;
    }

    static boolean defeated(Opponent opponent) {
        if (opponent.pokemon == null) {
            return opponent.won;
        }
        if (opponent.won || opponent.mob.isDeadOrDying()) {
            return true;
        }
        try {
            return ((Number) api.pokemonHealth.invoke(opponent.pokemon)).intValue() <= 0;
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    static void trainerWon(Opponent trainer) {
        trainer.won = true;
    }

    static void writeTrainerPp(ServerPlayer player, Map<UUID, ?> copies) {
        if (api == null || copies.isEmpty()) {
            return;
        }
        try {
            for (Object pokemon : api.party(player)) {
                Object copy = copies.get(api.pokemonUuid.invoke(pokemon));
                if (copy == null) {
                    continue;
                }
                var remaining = new java.util.HashMap<Object, Integer>();
                for (Object move : (Iterable<?>) api.moveSet.invoke(copy)) {
                    remaining.put(api.activeMoveTemplate.invoke(move), (Integer) api.moveCurrentPp.invoke(move));
                }
                Object originalMoves = api.moveSet.invoke(pokemon);
                for (Object move : (Iterable<?>) originalMoves) {
                    Integer pp = remaining.get(api.activeMoveTemplate.invoke(move));
                    if (pp != null && pp < (Integer) api.moveCurrentPp.invoke(move)) {
                        api.setMoveCurrentPp.invoke(move, Math.max(0, pp));
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            ProceduralDungeons.LOGGER.warn("Could not transfer spent PP from the dungeon trainer battle", error);
        }
    }

    static void release(Opponent opponent) {
        if (opponent != null) {
            OPPONENTS.remove(opponent.id, opponent);
        }
    }

    static void loadGymBattlePp(Object battle) {
        if (api == null || !DungeonConfig.gymPreservePp()) {
            return;
        }
        try {
            List<ServerPlayer> players = gymBattlePlayers(battle);
            if (players.isEmpty()) {
                return;
            }
            GYM_BATTLE_PP.put(battle, new ConcurrentHashMap<>());
            for (ServerPlayer player : players) {
                ProceduralDungeons.existingRuns(player).flushGymPp(player);
                var party = new java.util.HashMap<UUID, Map<String, Integer>>();
                for (Object pokemon : api.party(player)) {
                    party.put((UUID) api.pokemonUuid.invoke(pokemon), remainingPp(pokemon));
                }
                for (Object entry : battleParty(battle, player)) {
                    updatePp(api.effectPokemon.invoke(entry), party.get(originalUuid(entry)));
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            ProceduralDungeons.LOGGER.warn("Could not load party PP into a dungeon gym battle", error);
        }
    }

    static void loadGymRealtimePp(ServerPlayer player, Map<UUID, ?> copies) {
        if (api == null || copies.isEmpty()) {
            return;
        }
        try {
            for (Object pokemon : api.party(player)) {
                Object copy = copies.get(api.pokemonUuid.invoke(pokemon));
                if (copy != null) {
                    updatePp(copy, remainingPp(pokemon));
                    GYM_REALTIME_COPIES.add(copy);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            ProceduralDungeons.LOGGER.warn("Could not load party PP into a realtime dungeon gym battle", error);
        }
    }

    static List<?> gymRealtimeMoves(Object pokemon) {
        if (!GYM_REALTIME_COPIES.contains(pokemon) || !DungeonConfig.gymPreservePp()) {
            return null;
        }
        try {
            List<?> moves = (List<?>) api.equippedMoves.invoke(api.moveSet.invoke(pokemon));
            return moves.isEmpty() ? null : moves;
        } catch (ReflectiveOperationException | RuntimeException error) {
            ProceduralDungeons.LOGGER.warn("Could not resolve moves for a realtime dungeon gym battle", error);
            return null;
        }
    }

    static void saveGymRealtimePp(ServerPlayer player, Map<UUID, ?> copies) {
        if (api == null || copies.isEmpty()) {
            return;
        }
        try {
            var pp = new java.util.HashMap<UUID, Map<String, Integer>>();
            for (var entry : copies.entrySet()) {
                if (GYM_REALTIME_COPIES.contains(entry.getValue())) {
                    pp.put(entry.getKey(), remainingPp(entry.getValue()));
                }
            }
            if (!pp.isEmpty()) {
                DungeonGym.saveBattlePp(List.of(new DungeonGym.PartyPp(player, pp)));
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            ProceduralDungeons.LOGGER.warn("Could not save PP from a realtime dungeon gym battle", error);
        }
    }

    static boolean recordGymBattlePp(Object battle, Object instruction) {
        var reported = GYM_BATTLE_PP.get(battle);
        if (reported == null || api.ppMessage == null || api.messageArgument == null) {
            return false;
        }
        try {
            Object message = api.ppMessage.invoke(instruction);
            String target = (String) api.messageArgument.invoke(message, 0);
            if (target == null || target.indexOf(':') < 0) {
                return true;
            }
            int colon = target.indexOf(':');
            Object entry = api.findBattlePokemon.invoke(battle, target.substring(0, colon).strip(),
                target.substring(colon + 1).strip());
            if (entry != null) {
                Map<String, Integer> remaining = parseGymPp((String) api.messageArgument.invoke(message, 1));
                if (!remaining.isEmpty()) {
                    UUID id = (UUID) api.battlePokemonUuid.invoke(entry);
                    reported.computeIfAbsent(id, ignored -> new ConcurrentHashMap<>()).putAll(remaining);
                    updatePp(api.effectPokemon.invoke(entry), remaining);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            ProceduralDungeons.LOGGER.warn("Could not read a dungeon gym Showdown PP update", error);
        }
        return true;
    }

    static Map<String, Integer> parseGymPp(String data) {
        var values = new java.util.HashMap<String, Integer>();
        if (data == null || data.isBlank()) {
            return values;
        }
        for (String part : data.split(",")) {
            int colon = part.indexOf(':');
            if (colon < 1) {
                continue;
            }
            String move = part.substring(0, colon).strip();
            try {
                int pp = Integer.parseInt(part.substring(colon + 1).strip());
                if (!move.isEmpty() && pp >= 0) {
                    values.put(move.toLowerCase(java.util.Locale.ROOT), pp);
                }
            } catch (NumberFormatException ignored) {
                // Ignore malformed entries without discarding PP for the other moves.
            }
        }
        return values;
    }

    static List<DungeonGym.PartyPp> captureGymBattlePp(Object battle) {
        if (api == null || !DungeonConfig.gymPreservePp()) {
            return List.of();
        }
        try {
            if (Boolean.TRUE.equals(api.battleEnded.invoke(battle))) {
                return List.of();
            }
            var reported = GYM_BATTLE_PP.remove(battle);
            List<DungeonGym.PartyPp> snapshot = new ArrayList<>();
            for (ServerPlayer player : gymBattlePlayers(battle)) {
                var moves = new java.util.HashMap<UUID, Map<String, Integer>>();
                for (Object entry : battleParty(battle, player)) {
                    var finalPp = remainingPp(api.effectPokemon.invoke(entry));
                    if (reported != null) {
                        var simulatorPp = reported.get(api.battlePokemonUuid.invoke(entry));
                        if (simulatorPp != null) {
                            finalPp.putAll(simulatorPp);
                        }
                    }
                    moves.put(originalUuid(entry), finalPp);
                }
                snapshot.add(new DungeonGym.PartyPp(player, moves));
            }
            return snapshot;
        } catch (ReflectiveOperationException | RuntimeException error) {
            ProceduralDungeons.LOGGER.warn("Could not capture PP from a dungeon gym battle", error);
            return List.of();
        }
    }

    static void saveGymBattlePp(List<DungeonGym.PartyPp> snapshot) {
        if (snapshot == null || snapshot.isEmpty()) {
            return;
        }
        for (var entry : snapshot) {
            try {
                for (Object pokemon : api.party(entry.player())) {
                    updatePp(pokemon, entry.moves().get(api.pokemonUuid.invoke(pokemon)));
                }
            } catch (ReflectiveOperationException | RuntimeException error) {
                ProceduralDungeons.LOGGER.warn("Could not write back PP from a dungeon gym battle", error);
            }
        }
    }

    private static List<ServerPlayer> gymBattlePlayers(Object battle) throws ReflectiveOperationException {
        List<ServerPlayer> players = new ArrayList<>();
        for (Object participant : (List<?>) api.battlePlayers.invoke(battle)) {
            if (participant instanceof ServerPlayer player && DungeonGym.preservesPp(player)) {
                players.add(player);
            }
        }
        return players;
    }

    private static List<?> battleParty(Object battle, ServerPlayer player) throws ReflectiveOperationException {
        for (Object actor : (Iterable<?>) api.battleActors.invoke(battle)) {
            if (player.getUUID().equals(api.actorUuid.invoke(actor))) {
                return (List<?>) api.actorPokemon.invoke(actor);
            }
        }
        return List.of();
    }

    private static UUID originalUuid(Object battlePokemon) throws ReflectiveOperationException {
        return (UUID) api.pokemonUuid.invoke(api.originalPokemon.invoke(battlePokemon));
    }

    private static Map<String, Integer> remainingPp(Object pokemon) throws ReflectiveOperationException {
        var remaining = new java.util.HashMap<String, Integer>();
        for (Object move : (Iterable<?>) api.moveSet.invoke(pokemon)) {
            remaining.put(moveKey(move), (Integer) api.moveCurrentPp.invoke(move));
        }
        return remaining;
    }

    private static void updatePp(Object pokemon, Map<String, Integer> remaining) throws ReflectiveOperationException {
        if (remaining == null) {
            return;
        }
        for (Object move : (Iterable<?>) api.moveSet.invoke(pokemon)) {
            Integer pp = remaining.get(moveKey(move));
            if (pp != null) {
                int bounded = Math.clamp(pp, 0, (Integer) api.moveMaxPp.invoke(move));
                if (bounded != (Integer) api.moveCurrentPp.invoke(move)) {
                    api.setMoveCurrentPp.invoke(move, bounded);
                }
            }
        }
    }

    private static String moveKey(Object move) throws ReflectiveOperationException {
        return ((String) api.moveId.invoke(api.activeMoveTemplate.invoke(move))).toLowerCase(java.util.Locale.ROOT);
    }

    static void leaveBattle(ServerPlayer player) {
        if (api != null) {
            try {
                var registry = Api.type("battles.BattleRegistry");
                Object battle = registry.getMethod("getBattleByParticipatingPlayer", ServerPlayer.class).invoke(null, player);
                if (battle != null) {
                    Api.type("api.battles.model.PokemonBattle").getMethod("stop").invoke(battle);
                }
            } catch (ReflectiveOperationException | LinkageError error) {
                ProceduralDungeons.LOGGER.warn("Could not stop a Cobblemon battle while leaving the dungeon", error);
            }
        }
    }

    static final class Opponent {
        private final UUID id;
        private final UUID owner;
        final Mob mob;
        private final Object pokemon;
        private volatile boolean won;
        private boolean pursuing;
        private int nextAttackTick;
        private int nextPursuitTick;
        private int nextRealtimeCheck;
        private WalkTarget walkTarget;

        private Opponent(UUID id, UUID owner, Mob mob, Object pokemon) {
            this.id = id;
            this.owner = owner;
            this.mob = mob;
            this.pokemon = pokemon;
        }

        void attackPlayer(ServerPlayer player, BlockPos center, int range, int now) {
            if (now < nextPursuitTick) {
                return;
            }
            nextPursuitTick = now + 5;
            if (player.isSpectator() || player.isCreative() || inBattle()) {
                stopPursuit(player);
                return;
            }
            RealtimeDungeonCombat.Engagement engagement = RealtimeDungeonCombat.engagement(player);
            if (engagement != null) {
                stopPursuit(player);
                Mob controlled = engagement.controlled();
                if (now >= nextRealtimeCheck && insideRoom(controlled, center)
                    && mob.distanceToSqr(controlled) <= range * range && mob.hasLineOfSight(controlled)) {
                    nextRealtimeCheck = now + 20;
                    RealtimeDungeonCombat.engage(engagement, mob);
                }
                return;
            }

            double distance = mob.distanceToSqr(player);
            int leash = pursuing ? range + 4 : range;
            if (distance > leash * leash || !insideRoom(player, center)) {
                stopPursuit(player);
                return;
            }

            boolean visible = mob.hasLineOfSight(player);
            if (!pursuing) {
                if (!visible) {
                    return;
                }
                pursuing = true;
                nextAttackTick = now + 20;
            }
            if (mob.getTarget() != player) {
                mob.setTarget(player);
            }
            if (visible && mob.getBoundingBox().inflate(0.85, 0.45, 0.85).intersects(player.getBoundingBox())) {
                mob.getLookControl().setLookAt(player);
                if (now >= nextAttackTick) {
                    nextAttackTick = now + 20;
                    player.hurt(mob.damageSources().mobAttack(mob), 2.0F);
                }
            } else if (mob.getBrain().checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)) {
                walkTarget = new WalkTarget(player, 1.2F, 1);
                mob.getBrain().setMemoryWithExpiry(MemoryModuleType.WALK_TARGET, walkTarget, 12);
            } else {
                mob.getNavigation().moveTo(player, 1.2);
            }
        }

        private static boolean insideRoom(Entity entity, BlockPos center) {
            return Math.abs(entity.getX() - center.getX() - 0.5) < DungeonArena.RADIUS
                && Math.abs(entity.getZ() - center.getZ() - 0.5) < DungeonArena.RADIUS;
        }

        private void stopPursuit(ServerPlayer player) {
            if (!pursuing) {
                return;
            }
            pursuing = false;
            if (mob.getTarget() == player) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
            if (walkTarget != null && mob.getBrain().checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.VALUE_PRESENT)
                && mob.getBrain().getMemory(MemoryModuleType.WALK_TARGET).orElse(null) == walkTarget) {
                mob.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
            }
            walkTarget = null;
        }

        private boolean inBattle() {
            try {
                return api.battleId.invoke(mob) != null;
            } catch (ReflectiveOperationException error) {
                ProceduralDungeons.LOGGER.warn("Could not check dungeon Pokemon battle state", error);
                return true;
            }
        }
    }

    private static final class Api {
        final Object companion;
        final Method parse;
        final Method createEntity;
        final Method getPokemon;
        final Method uncatchable;
        final Method pokemonUuid;
        final Method pokemonHealth;
        final Method winners;
        final Method losers;
        final Method actorPokemon;
        final Method actorUuid;
        final Method battlePokemonUuid;
        final Method captured, implemented, speciesById, speciesId, createPokemon, setNpc, initializeNpc;
        final Method npcById, npcMovable, npcInvulnerable, npcBattle, healAfterwards, setParty, partySet;
        final Object storage;
        final Method getParty, pokemonLevel, battleId, appliedAspects, updateAspects;
        final Method healParty, canBeHealed, pokemonForm, formMoves, legalMoves, accessibleMoves, moveSet, activeMoveTemplate;
        final Method moveCurrentPp, moveMaxPp, setMoveCurrentPp, equippedMoves;
        final Method battlePlayers, battleActors, battleEnded, effectPokemon, originalPokemon;
        final Method ppMessage, messageArgument, findBattlePokemon;
        final Method pokemonName, moveName, moveId, movePp, allMoves, moveByName, benchedMoves, addBenchedMove;
        final Method moveDescription, moveType, moveCategory, movePower, typeName, categoryName;
        final java.lang.reflect.Constructor<?> benchedMoveConstructor;
        final java.lang.reflect.Constructor<?> npcConstructor, partyConstructor;

        Api() throws ReflectiveOperationException {
            Class<?> properties = type("api.pokemon.PokemonProperties");
            Class<?> pokemon = type("pokemon.Pokemon");
            Class<?> entity = type("entity.pokemon.PokemonEntity");
            companion = properties.getField("Companion").get(null);
            parse = companion.getClass().getMethod("parse", String.class);
            createPokemon = properties.getMethod("create");
            createEntity = properties.getMethod("createEntity", Level.class);
            getPokemon = entity.getMethod("getPokemon");
            battleId = entity.getMethod("getBattleId");
            uncatchable = entity.getMethod("isUncatchable");
            pokemonUuid = pokemon.getMethod("getUuid");
            pokemonHealth = pokemon.getMethod("getCurrentHealth");
            pokemonLevel = pokemon.getMethod("getLevel");
            Class<?> core = type("Cobblemon");
            storage = core.getMethod("getStorage").invoke(core.getField("INSTANCE").get(null));
            getParty = type("api.storage.PokemonStoreManager").getMethod("getParty", ServerPlayer.class);
            healParty = type("api.storage.party.PartyStore").getMethod("heal");
            canBeHealed = pokemon.getMethod("canBeHealed");
            pokemonForm = pokemon.getMethod("getForm");
            formMoves = type("pokemon.FormData").getMethod("getMoves");
            legalMoves = type("api.pokemon.moves.Learnset").getMethod("getAllLegalMoves");
            accessibleMoves = pokemon.getMethod("getAllAccessibleMoves");
            moveSet = pokemon.getMethod("getMoveSet");
            equippedMoves = moveSet.getReturnType().getMethod("getMoves");
            Class<?> move = type("api.moves.Move");
            activeMoveTemplate = move.getMethod("getTemplate");
            moveCurrentPp = move.getMethod("getCurrentPp");
            moveMaxPp = move.getMethod("getMaxPp");
            setMoveCurrentPp = move.getMethod("setCurrentPp", int.class);
            Class<?> gymBattle = type("api.battles.model.PokemonBattle");
            battlePlayers = gymBattle.getMethod("getPlayers");
            battleActors = gymBattle.getMethod("getActors");
            battleEnded = gymBattle.getMethod("getEnded");
            findBattlePokemon = gymBattle.getMethod("getBattlePokemon", String.class, String.class);
            Method ppUpdateMessage = null;
            Method ppMessageArgument = null;
            try {
                ppUpdateMessage = type("battles.interpreter.instructions.PpUpdateInstruction").getMethod("getMessage");
                ppMessageArgument = ppUpdateMessage.getReturnType().getMethod("argumentAt", int.class);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Older Cobblemon versions can still use their battle move state for PP.
            }
            ppMessage = ppUpdateMessage;
            messageArgument = ppMessageArgument;
            Class<?> battlePokemon = type("battles.pokemon.BattlePokemon");
            effectPokemon = battlePokemon.getMethod("getEffectedPokemon");
            originalPokemon = battlePokemon.getMethod("getOriginalPokemon");
            pokemonName = pokemon.getMethod("getDisplayName", boolean.class);
            Class<?> moveTemplate = type("api.moves.MoveTemplate");
            moveName = moveTemplate.getMethod("getDisplayName");
            moveId = moveTemplate.getMethod("getName");
            movePp = moveTemplate.getMethod("getPp");
            moveDescription = moveTemplate.getMethod("getDescription");
            moveType = moveTemplate.getMethod("getElementalType");
            moveCategory = moveTemplate.getMethod("getDamageCategory");
            movePower = moveTemplate.getMethod("getPower");
            typeName = moveType.getReturnType().getMethod("getDisplayName");
            categoryName = moveCategory.getReturnType().getMethod("getDisplayName");
            Class<?> moves = type("api.moves.Moves");
            allMoves = moves.getMethod("all");
            moveByName = moves.getMethod("getByName", String.class);
            benchedMoves = pokemon.getMethod("getBenchedMoves");
            Class<?> benchedMove = type("api.moves.BenchedMove");
            benchedMoveConstructor = benchedMove.getConstructor(moveTemplate, int.class);
            addBenchedMove = type("api.moves.BenchedMoves").getMethod("add", benchedMove);
            Class<?> victory = type("api.events.battles.BattleVictoryEvent");
            winners = victory.getMethod("getWinners");
            losers = victory.getMethod("getLosers");
            captured = victory.getMethod("getWasWildCapture");
            Class<?> actor = type("api.battles.model.actor.BattleActor");
            actorPokemon = actor.getMethod("getPokemonList");
            actorUuid = actor.getMethod("getUuid");
            battlePokemonUuid = type("battles.pokemon.BattlePokemon").getMethod("getUuid");
            Class<?> registry = type("api.pokemon.PokemonSpecies");
            implemented = registry.getMethod("getImplemented");
            speciesById = registry.getMethod("getByIdentifier", ResourceLocation.class);
            speciesId = type("pokemon.Species").getMethod("getResourceIdentifier");
            Class<?> npc = type("entity.npc.NPCEntity");
            Class<?> party = type("api.storage.party.NPCPartyStore");
            npcConstructor = npc.getConstructor(Level.class);
            partyConstructor = party.getConstructor(npc);
            npcById = type("api.npc.NPCClasses").getMethod("getByIdentifier", ResourceLocation.class);
            setNpc = npc.getMethod("setNpc", type("api.npc.NPCClass"));
            initializeNpc = npc.getMethod("initialize", int.class);
            appliedAspects = npc.getMethod("getAppliedAspects");
            updateAspects = npc.getMethod("updateAspects");
            npcMovable = npc.getMethod("setMovable", Boolean.class);
            npcInvulnerable = npc.getMethod("setInvulnerable", Boolean.class);
            npcBattle = npc.getMethod("getBattle");
            healAfterwards = type("api.npc.configuration.NPCBattleConfiguration").getMethod("setHealAfterwards", boolean.class);
            setParty = npc.getMethod("setParty", party);
            partySet = party.getMethod("set", int.class, pokemon);
            Object observable = type("api.events.CobblemonEvents").getField("BATTLE_VICTORY").get(null);
            type("api.reactive.Observable").getMethod("subscribe", Consumer.class)
                .invoke(observable, (Consumer<Object>) this::victory);
        }

        Iterable<?> party(ServerPlayer player) throws ReflectiveOperationException {
            return (Iterable<?>) getParty.invoke(storage, player);
        }

        Object properties(String species, int rank) throws ReflectiveOperationException {
            return parse.invoke(companion, "species=" + species + " level=" + rank + " uncatchable");
        }

        private void victory(Object event) {
            try {
                if (Boolean.TRUE.equals(captured.invoke(event))) {
                    return;
                }
                List<?> winningActors = (List<?>) winners.invoke(event);
                for (Object actor : (List<?>) losers.invoke(event)) {
                    settle(OPPONENTS.get(actorUuid.invoke(actor)), winningActors);
                    for (Object pokemon : (List<?>) actorPokemon.invoke(actor)) {
                        settle(OPPONENTS.get(battlePokemonUuid.invoke(pokemon)), winningActors);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException error) {
                ProceduralDungeons.LOGGER.warn("Could not read a Cobblemon battle result", error);
            }
        }

        private void settle(Opponent opponent, List<?> winningActors) throws ReflectiveOperationException {
            if (opponent != null) {
                for (Object winner : winningActors) {
                    if (opponent.owner.equals(actorUuid.invoke(winner))) {
                        opponent.won = true;
                        return;
                    }
                }
            }
        }

        private static Class<?> type(String name) throws ClassNotFoundException {
            return Class.forName(PREFIX + name);
        }
    }
}
