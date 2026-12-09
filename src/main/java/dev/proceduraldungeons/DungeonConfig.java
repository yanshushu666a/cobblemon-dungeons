package dev.proceduraldungeons;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;

final class DungeonConfig {
    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> MONSTERS;
    private static final ModConfigSpec.IntValue ROOMS;
    private static final ModConfigSpec.IntValue MOBS;
    private static final ModConfigSpec.IntValue BONUS;
    private static final ModConfigSpec.IntValue TIME_LIMIT;
    private static final ModConfigSpec.BooleanValue DISABLE_SMARTPHONES;
    private static final ModConfigSpec.IntValue GYM_EVENT_CHANCE;
    private static final ModConfigSpec.BooleanValue GYM_PRESERVE_PP;
    private static final ModConfigSpec.BooleanValue MOVES_AT_START;
    private static final ModConfigSpec.ConfigValue<String> REWARD;
    private static final ModConfigSpec.IntValue REWARD_COUNT;
    private static final ModConfigSpec.EnumValue<Encounters> ENCOUNTERS;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> POKEMON;
    private static final ModConfigSpec.EnumValue<SpeciesPool> SPECIES_POOL;
    private static final ModConfigSpec.ConfigValue<List<? extends Integer>> TRAINER_ROOMS;
    private static final List<Integer> DEFAULT_TRAINER_ROOMS = List.of(4, 8, 12, 16);
    private static final ModConfigSpec.BooleanValue TRAINER_ROOMS_MIGRATED;
    private static final ModConfigSpec.IntValue TRAINER_TEAM;
    private static final ModConfigSpec.IntValue MIN_PARTY_ROOMS, MAX_PARTY_ROOMS, LEVELS_PER_EXTRA_ROOM, HOSTILE_RANGE;
    private static final ModConfigSpec.BooleanValue HOSTILE_POKEMON;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> REWARD_TABLES;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> REWARD_BONUSES;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> REWARD_EXTRA_ITEMS;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> REWARD_SUPPLEMENT_TABLES;
    private static final ModConfigSpec.IntValue REWARD_TIER_FLOORS;
    private static final ModConfigSpec.IntValue ROOM_GROWTH_INTERVAL, MAX_COMBAT_ROOMS, CHEST_CHANCE, HELD_ITEM_ROLLS;
    private static final ModConfigSpec.BooleanValue ALLOW_HEALING_REWARDS;
    private static final ModConfigSpec.BooleanValue LOOT_MIGRATED, SHOW_TRAP_MARKERS;
    private static final ModConfigSpec.IntValue VANILLA_TREASURE_CHANCE;
    private static final Map<DungeonRewardPools.Pool, ModConfigSpec.IntValue> POOL_CHANCES = new EnumMap<>(DungeonRewardPools.Pool.class);
    private static final List<String> OLD_REWARD_BONUSES = List.of("cobblemon:choice_specs|15|1");
    private static final List<String> OLD_REWARD_EXTRAS = List.of(
        "cobblemon:choice_band|8|1", "cobblemon:choice_scarf|8|1", "cobblemon:focus_sash|10|1",
        "cobblemon:life_orb|7|1", "cobblemon:assault_vest|8|1", "cobblemon:leftovers|10|1",
        "cobblemon:shell_bell|12|1", "cobblemon:ability_capsule|10|1", "cobblemon:rare_candy|15|1",
        "cobblesafari:megashard|8|1", "cobblesafari:donut_mix|10|1");
    private static final ModConfigSpec.ConfigValue<String> HELD_ITEM_TAG;
    private static final ModConfigSpec.IntValue MOVE_ROUNDS, MOVE_PICKS, MOVE_OPTIONS;
    private static final ModConfigSpec.BooleanValue MOVE_LEARNSET;
    private static final ModConfigSpec.IntValue METEOR_CRATER, MUD_PILE, SLUDGE_PILE, LAVA_CRATER, HOT_GEYSER, THEMED_TRAP;
    private static final ModConfigSpec.IntValue DECORATIONS_PER_ROOM;
    private static final ModConfigSpec.IntValue HAZARDS_PER_ROOM;
    private static final ModConfigSpec.IntValue TRAP_ROOM_COUNT, MANY_TRAPS_CHANCE, MANY_TRAPS_COUNT;
    private static final ModConfigSpec.IntValue MASS_TRAPS_CHANCE, MASS_TRAPS_COUNT;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("dungeon");
        ROOMS = builder.comment("Combat rooms per floor. The entrance is an extra room.")
            .defineInRange("rooms", 5, DungeonLayout.MIN_ROOMS - 1, DungeonLayout.MAX_ROOMS - 1);
        ROOM_GROWTH_INTERVAL = builder.comment("Add one combat room after this many floors. Zero disables growth.")
            .defineInRange("combatRoomGrowthEveryFloors", 2, 0, 1000);
        MAX_COMBAT_ROOMS = builder.comment("Total combat room limit, including floor growth. The entrance is extra.")
            .defineInRange("maxCombatRoomsPerFloor", DungeonLayout.MAX_ROOMS - 1, 1, DungeonLayout.MAX_ROOMS - 1);
        MOBS = builder.defineInRange("baseMonstersPerRoom", 3, 1, 16);
        BONUS = builder.defineInRange("extraMonstersPerRoom", 1, 0, 8);
        TIME_LIMIT = builder.comment("Seconds per floor. Zero disables the timer.").defineInRange("timeLimitSeconds", 0, 0, 3600);
        DISABLE_SMARTPHONES = builder.comment("Disable Cobblemon Smartphone use inside the dungeon and its trainer arenas.")
            .define("disableSmartphones", true);
        GYM_EVENT_CHANCE = builder.comment("Chance per Pokemon floor for an optional CobbleBash gym. Zero disables it.")
            .defineInRange("gymEventChance", 50, 0, 100);
        GYM_PRESERVE_PP = builder.comment("Carry the player's remaining move PP between dungeon gym battles and back to the dungeon.")
            .define("gymPreservePp", true);
        MOVES_AT_START = builder.comment("Allow unclaimed move rewards at the entrance station as well as the finish.")
            .define("moveRewardsAtStart", false);
        MONSTERS = builder.comment("Entries are namespace:entity_id or namespace:entity_id|weight.",
                "Supports vanilla and installed mod mobs. Weight range: 1 to 1000.")
            .defineListAllowEmpty("monsters", List.of("minecraft:zombie|6", "minecraft:skeleton|3",
                "minecraft:spider|2", "minecraft:husk|2"), () -> "minecraft:zombie|1",
                value -> value instanceof String entry && parseMonster(entry) != null);
        REWARD = builder.define("rewardItem", "minecraft:emerald");
        REWARD_COUNT = builder.defineInRange("rewardCount", 6, 1, 64);
        ENCOUNTERS = builder.comment("AUTO uses Pokemon when Cobblemon is loaded. MOBS forces the normal mob list.")
            .defineEnum("encounters", Encounters.AUTO);
        POKEMON = builder.comment("Cobblemon species names. One opponent per combat room.")
            .defineListAllowEmpty("pokemonSpecies", List.of("rattata", "pidgey", "sandshrew", "shinx", "machop",
                "haunter", "growlithe", "riolu", "eevee"), () -> "rattata",
                value -> value instanceof String species && validId(species));
        SPECIES_POOL = builder.comment("ALL_IMPLEMENTED uses the loaded Cobblemon registry; CONFIGURED uses pokemonSpecies.")
            .defineEnum("pokemonPool", SpeciesPool.ALL_IMPLEMENTED);
        TRAINER_ROOMS = builder.comment("1-based combat room numbers. Empty disables trainers.")
            .defineListAllowEmpty("trainerRooms", DEFAULT_TRAINER_ROOMS, () -> 4,
                value -> value instanceof Integer room && room >= 1 && room < DungeonLayout.MAX_ROOMS);
        TRAINER_ROOMS_MIGRATED = builder.comment("Tracks the one-time update to the 16-room defaults.")
            .define("sixteenRoomDefaultsMigrated", false);
        TRAINER_TEAM = builder.defineInRange("trainerTeamSize", 3, 1, 6);
        MIN_PARTY_ROOMS = builder.defineInRange("pokemonMinRooms", 3, 2, DungeonLayout.MAX_ROOMS - 1);
        MAX_PARTY_ROOMS = builder.comment("Maximum base combat room count before floor growth.")
            .defineInRange("pokemonMaxRooms", 8, 2, DungeonLayout.MAX_ROOMS - 1);
        LEVELS_PER_EXTRA_ROOM = builder.comment("Add one room for each completed step in the midpoint of the lowest and highest party levels.")
            .defineInRange("pokemonLevelsPerExtraRoom", 20, 1, 100);
        HOSTILE_POKEMON = builder.comment("Wild room Pokemon pursue and attack the dungeon player on sight.")
            .define("hostilePokemon", true);
        HOSTILE_RANGE = builder.defineInRange("hostilePokemonRange", 6, 1, 12);
        MOVE_ROUNDS = builder.comment("Move reward rounds earned on entering the next floor. Zero disables move rewards.")
            .defineInRange("moveRewardRounds", 1, 0, 8);
        MOVE_PICKS = builder.comment("Moves the player can pick each round.")
            .defineInRange("moveRewardPicks", 3, 1, 12);
        MOVE_OPTIONS = builder.comment("Pokemon and move pairs offered each round.")
            .defineInRange("moveRewardOptions", 6, 1, 12);
        MOVE_LEARNSET = builder.comment("Limit dungeon move rewards to each Pokemon's form learnset.")
            .define("moveRewardRestrictLearnset", false);
        REWARD_TABLES = builder.comment("Ordered reward chest loot-table IDs. If empty, supported modpack tables are chosen automatically.",
                "Use [\"procedural_dungeons:item_reward\"] to use rewardItem and rewardCount instead.")
            .defineListAllowEmpty("rewardLootTables", List.<String>of(), () -> "cobbleloots:loot_ball/great",
                value -> value instanceof String id && validId(id));
        REWARD_TIER_FLOORS = builder.defineInRange("rewardTierFloors", 5, 1, 1000);
        CHEST_CHANCE = builder.comment("Independent reward-chest chance, in percent, when a combat room is cleared.")
            .defineInRange("roomRewardChance", 20, 0, 100);
        LOOT_MIGRATED = builder.comment("One-time migration of the previous default chest settings.")
            .define("rewardPoolsMigrated", false);
        ALLOW_HEALING_REWARDS = builder.comment("Allow direct HP restoration and revival consumables in reward chests.")
            .define("allowHealingRewards", false);
        HELD_ITEM_ROLLS = builder.comment("Number of extra held-item draws in each reward chest. Zero disables this pool.")
            .defineInRange("rewardHeldItemRolls", 1, 0, 16);
        HELD_ITEM_TAG = builder.comment("Item tag used for the held-item reward pool. Enter an ID without a leading #.")
            .define("rewardHeldItemTag", "procedural_dungeons:rewards/cobblemon_held_items",
                value -> value instanceof String id && validId(id));
        REWARD_BONUSES = builder.comment("Extra chest loot: item ID|chance percent|count. Rolls once per generated reward chest.")
            .defineListAllowEmpty("rewardBonusItems", List.<String>of(),
                () -> "cobblemon:choice_specs|15|1", value -> value instanceof String entry && parseBonus(entry) != null);
        REWARD_EXTRA_ITEMS = builder.comment("Additional chest rolls: item ID|chance percent|count.",
                "If an item also appears in rewardBonusItems, that entry takes precedence.")
            .defineListAllowEmpty("rewardExtraItems", List.<String>of(),
                () -> "cobblemon:shell_bell|12|1", value -> value instanceof String entry && parseBonus(entry) != null);
        REWARD_SUPPLEMENT_TABLES = builder.comment("Extra loot tables rolled alongside each reward chest's base loot. Empty disables these rolls.")
            .defineListAllowEmpty("rewardSupplementTables", List.<String>of(),
                () -> "procedural_dungeons:floor_supplements", value -> value instanceof String id && validId(id));
        builder.comment("Independent percent chances per generated chest. Zero disables the pool.").push("rewardPools");
        VANILLA_TREASURE_CHANCE = builder.defineInRange("vanillaTreasureChance", 75, 0, 100);
        for (var pool : DungeonRewardPools.Pool.values()) {
            POOL_CHANCES.put(pool, builder.defineInRange(pool.configKey(), pool.defaultChance(), 0, 100));
        }
        builder.pop();
        builder.comment("Percent chance per matching normal battle room. Zero disables that feature.",
            "These features use the native CobbleSafari blocks.").push("terrainFeatures");
        METEOR_CRATER = builder.comment("Independent percent chance for a meteor crater in Dragon rooms.")
            .defineInRange("meteorCrater", 40, 0, 100);
        MUD_PILE = builder.defineInRange("mudPile", 60, 0, 100);
        SLUDGE_PILE = builder.defineInRange("sludgePile", 60, 0, 100);
        LAVA_CRATER = builder.defineInRange("lavaCrater", 40, 0, 100);
        HOT_GEYSER = builder.comment("Independent percent chance for a hot geyser in Water rooms.")
            .defineInRange("hotGeyser", 40, 0, 100);
        HAZARDS_PER_ROOM = builder.comment("Number of visible hazards when a matching room rolls its hazard feature.")
            .defineInRange("hazardsPerRoom", 8, 0, 32);
        SHOW_TRAP_MARKERS = builder.define("showTrapMarkers", false);
        THEMED_TRAP = builder.comment("Percent chance for the regular trap tier in any ordinary combat room.",
            "One roll per room. The mass tier takes priority, then many, then regular if the percentages exceed 100.",
            "Set a tier's chance to zero to disable it.")
            .defineInRange("themedTrap", 30, 0, 100);
        TRAP_ROOM_COUNT = builder.defineInRange("trapRoomCount", 10, 1, 100);
        MANY_TRAPS_CHANCE = builder.defineInRange("manyTrapsChance", 10, 0, 100);
        MANY_TRAPS_COUNT = builder.defineInRange("manyTrapsCount", 20, 1, 100);
        MASS_TRAPS_CHANCE = builder.defineInRange("massTrapsChance", 1, 0, 100);
        MASS_TRAPS_COUNT = builder.defineInRange("massTrapsCount", 50, 1, 100);
        DECORATIONS_PER_ROOM = builder.comment("Number of decorative features in each ordinary combat room.")
            .defineInRange("decorationsPerRoom", DungeonRoomTerrain.MAX_DECORATIONS, 0, DungeonRoomTerrain.MAX_DECORATIONS);
        builder.pop();
        builder.pop();
        SPEC = builder.build();
    }

    record Monster(EntityType<?> type, int weight) {}
    record RewardBonus(Item item, int chance, int count) {}
    record RoomGrowth(int everyFloors, int maxRooms) {}
    record ChestRewards(int chance, boolean allowHealing, int heldItemRolls, ResourceLocation heldItemTag,
                        int vanillaTreasureChance, Map<DungeonRewardPools.Pool, Integer> poolChances) {}
    record TerrainChances(int meteorCrater, int mudPile, int sludgePile, int lavaCrater, int hotGeyser,
                          int decorationsPerRoom, int hazardsPerRoom, boolean showTrapMarkers, TrapRooms trapRooms) {}
    record TrapRooms(int regularChance, int regularCount, int manyChance, int manyCount, int massChance, int massCount) {
        int trapCount(int roll) {
            if (roll < massChance) {
                return massCount;
            }
            if (roll < massChance + manyChance) {
                return manyCount;
            }
            return roll < massChance + manyChance + regularChance ? regularCount : 0;
        }
    }
    record MoveRewards(int rounds, int picks, int options, boolean restrictLearnset) {}
    private enum Encounters { AUTO, MOBS, POKEMON }
    private enum SpeciesPool { ALL_IMPLEMENTED, CONFIGURED }
    record Rules(int rooms, int mobs, int bonus, int timeLimitTicks, List<Monster> pool, Item reward,
                 int rewardCount, boolean pokemon, List<String> species, boolean allSpecies,
                 List<Integer> trainerRooms, int trainerTeam, int minPartyRooms, int maxPartyRooms, int levelsPerExtraRoom,
                 boolean hostilePokemon, int hostileRange, List<ResourceLocation> lootTables,
                 int rewardTierFloors, List<RewardBonus> rewardBonuses, List<ResourceLocation> rewardSupplementTables,
                 MoveRewards moveRewards, RoomGrowth roomGrowth, ChestRewards chestRewards, TerrainChances terrainChances) {}
    private record Entry(ResourceLocation id, int weight) {}
    private record BonusEntry(ResourceLocation id, int chance, int count) {}

    static boolean disableSmartphones() {
        return SPEC.isLoaded() && DISABLE_SMARTPHONES.get();
    }

    static int gymEventChance() {
        return GYM_EVENT_CHANCE.get();
    }

    static boolean gymPreservePp() {
        return SPEC.isLoaded() && GYM_PRESERVE_PP.get();
    }

    static boolean movesAtStart() {
        return SPEC.isLoaded() && MOVES_AT_START.get();
    }

    static Rules rules() {
        migrateRewards();
        Map<DungeonRewardPools.Pool, Integer> chances = new EnumMap<>(DungeonRewardPools.Pool.class);
        POOL_CHANCES.forEach((pool, chance) -> chances.put(pool, chance.get()));
        List<Monster> pool = new ArrayList<>();
        for (String entry : MONSTERS.get()) {
            Entry parsed = parseMonster(entry);
            if (parsed == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(parsed.id())) {
                ProceduralDungeons.LOGGER.warn("Skipping unavailable dungeon monster {}", entry);
                continue;
            }
            pool.add(new Monster(BuiltInRegistries.ENTITY_TYPE.get(parsed.id()), parsed.weight()));
        }
        ResourceLocation rewardId = ResourceLocation.tryParse(REWARD.get().trim());
        Item reward = rewardId == null ? Items.AIR : BuiltInRegistries.ITEM.get(rewardId);
        boolean pokemon = ENCOUNTERS.get() != Encounters.MOBS
            && (ENCOUNTERS.get() == Encounters.POKEMON || ModList.get().isLoaded("cobblemon"));
        Map<ResourceLocation, RewardBonus> bonuses = new LinkedHashMap<>();
        List<String> entries = new ArrayList<>(REWARD_BONUSES.get());
        entries.addAll(REWARD_EXTRA_ITEMS.get());
        for (String entry : entries) {
            BonusEntry bonus = parseBonus(entry);
            if (bonus != null && BuiltInRegistries.ITEM.containsKey(bonus.id())) {
                Item item = BuiltInRegistries.ITEM.get(bonus.id());
                if (item != Items.AIR) {
                    bonuses.putIfAbsent(bonus.id(), new RewardBonus(item, bonus.chance(), bonus.count()));
                }
            }
        }
        return new Rules(ROOMS.get(), MOBS.get(), BONUS.get(), TIME_LIMIT.get() * 20, List.copyOf(pool), reward,
            REWARD_COUNT.get(), pokemon, List.copyOf(POKEMON.get()), SPECIES_POOL.get() == SpeciesPool.ALL_IMPLEMENTED,
            trainerRooms(), TRAINER_TEAM.get(),
            MIN_PARTY_ROOMS.get(), Math.max(MIN_PARTY_ROOMS.get(), MAX_PARTY_ROOMS.get()), LEVELS_PER_EXTRA_ROOM.get(),
            HOSTILE_POKEMON.get(), HOSTILE_RANGE.get(), REWARD_TABLES.get().stream().map(ResourceLocation::parse).toList(),
            REWARD_TIER_FLOORS.get(), List.copyOf(bonuses.values()),
            REWARD_SUPPLEMENT_TABLES.get().stream().map(ResourceLocation::parse).distinct().toList(),
            new MoveRewards(MOVE_ROUNDS.get(), Math.min(MOVE_PICKS.get(), MOVE_OPTIONS.get()),
                MOVE_OPTIONS.get(), MOVE_LEARNSET.get()),
            new RoomGrowth(ROOM_GROWTH_INTERVAL.get(), MAX_COMBAT_ROOMS.get()),
            new ChestRewards(CHEST_CHANCE.get(), ALLOW_HEALING_REWARDS.get(), HELD_ITEM_ROLLS.get(),
                ResourceLocation.parse(HELD_ITEM_TAG.get()), VANILLA_TREASURE_CHANCE.get(), Map.copyOf(chances)),
            new TerrainChances(METEOR_CRATER.get(), MUD_PILE.get(), SLUDGE_PILE.get(), LAVA_CRATER.get(),
                HOT_GEYSER.get(), DECORATIONS_PER_ROOM.get(), HAZARDS_PER_ROOM.get(), SHOW_TRAP_MARKERS.get(),
                new TrapRooms(THEMED_TRAP.get(), TRAP_ROOM_COUNT.get(),
                    MANY_TRAPS_CHANCE.get(), MANY_TRAPS_COUNT.get(), MASS_TRAPS_CHANCE.get(), MASS_TRAPS_COUNT.get())));
    }

    private static void migrateRewards() {
        if (!LOOT_MIGRATED.get()) {
            if (CHEST_CHANCE.get() == 10) {
                CHEST_CHANCE.set(20);
            }
            if (REWARD_BONUSES.get().equals(OLD_REWARD_BONUSES)) {
                REWARD_BONUSES.set(List.of());
            }
            if (REWARD_EXTRA_ITEMS.get().equals(OLD_REWARD_EXTRAS)) {
                REWARD_EXTRA_ITEMS.set(List.of());
            }
            if (REWARD_SUPPLEMENT_TABLES.get().equals(List.of("procedural_dungeons:floor_supplements"))) {
                REWARD_SUPPLEMENT_TABLES.set(List.of());
            }
            LOOT_MIGRATED.set(true);
            try {
                SPEC.save();
            } catch (RuntimeException error) {
                ProceduralDungeons.LOGGER.warn("Could not save the reward pool configuration update", error);
            }
        }
    }

    private static List<Integer> trainerRooms() {
        if (!TRAINER_ROOMS_MIGRATED.get()) {
            List<? extends Integer> previous = TRAINER_ROOMS.get();
            if (previous.equals(List.of(3, 5)) || previous.equals(List.of(4, 7)) || previous.equals(List.of(4, 8, 12))) {
                TRAINER_ROOMS.set(DEFAULT_TRAINER_ROOMS);
            }
            if (MAX_COMBAT_ROOMS.get() == 15) {
                MAX_COMBAT_ROOMS.set(16);
            }
            TRAINER_ROOMS_MIGRATED.set(true);
            try {
                SPEC.save();
            } catch (RuntimeException error) {
                ProceduralDungeons.LOGGER.warn("Could not save the trainer room configuration update", error);
            }
        }
        return List.copyOf(TRAINER_ROOMS.get());
    }

    private static BonusEntry parseBonus(String raw) {
        String[] parts = raw.split("\\|", -1);
        if (parts.length != 3 || !validId(parts[0].trim())) {
            return null;
        }
        try {
            int chance = Integer.parseInt(parts[1].trim());
            int count = Integer.parseInt(parts[2].trim());
            return chance >= 0 && chance <= 100 && count >= 1 && count <= 64
                ? new BonusEntry(ResourceLocation.parse(parts[0].trim()), chance, count) : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static boolean validId(String id) {
        return !id.isEmpty() && ResourceLocation.tryParse(id) != null;
    }

    private static Entry parseMonster(String raw) {
        String[] parts = raw.split("\\|", -1);
        if (parts.length > 2) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(parts[0].trim());
        try {
            int weight = parts.length == 2 ? Integer.parseInt(parts[1].trim()) : 1;
            return id != null && weight >= 1 && weight <= 1000 ? new Entry(id, weight) : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
