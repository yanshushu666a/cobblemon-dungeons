package dev.proceduraldungeons;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

enum DungeonRoomTheme {
    NORMAL(Blocks.GRASS_BLOCK, Blocks.STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE, Blocks.GRAVEL),
    FIRE(Blocks.NETHERRACK, Blocks.RED_NETHER_BRICKS, Blocks.BASALT, Blocks.BLACKSTONE, Blocks.NETHER_BRICKS),
    WATER(Blocks.PRISMARINE, Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE, Blocks.PRISMARINE, Blocks.CLAY),
    ELECTRIC(Blocks.DEEPSLATE, Blocks.POLISHED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.YELLOW_TERRACOTTA,
        Blocks.TUFF, "ultraspace_crystal_block"),
    GRASS(Blocks.GRASS_BLOCK, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSS_BLOCK, Blocks.MOSSY_COBBLESTONE, Blocks.COARSE_DIRT,
        Blocks.LIME_WOOL),
    ICE(Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.SNOW_BLOCK, Blocks.BLUE_ICE, Blocks.PACKED_ICE),
    FIGHTING(Blocks.SANDSTONE, Blocks.SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.SMOOTH_SANDSTONE),
    POISON(Blocks.GRASS_BLOCK, Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.CRACKED_STONE_BRICKS, Blocks.MUD,
        Blocks.PURPLE_WOOL),
    GROUND(Blocks.PODZOL, Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.BROWN_TERRACOTTA, Blocks.COARSE_DIRT),
    FLYING(Blocks.STONE, Blocks.SMOOTH_STONE, Blocks.ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.SNOW_BLOCK),
    PSYCHIC(Blocks.PURPLE_TERRACOTTA, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.MAGENTA_TERRACOTTA,
        Blocks.POLISHED_BLACKSTONE, "distortion_rock_block", "distortion_stone_bricks_rune"),
    BUG(Blocks.GRASS_BLOCK, Blocks.MOSSY_COBBLESTONE, Blocks.OAK_WOOD, Blocks.MOSS_BLOCK, Blocks.ROOTED_DIRT,
        Blocks.GREEN_WOOL),
    ROCK(Blocks.STONE, Blocks.DEEPSLATE_BRICKS, Blocks.COBBLED_DEEPSLATE, Blocks.TUFF, Blocks.COBBLESTONE,
        "underground_smooth_stone", "underground_stone"),
    GHOST(Blocks.MYCELIUM, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.CHISELED_POLISHED_BLACKSTONE,
        Blocks.SOUL_SOIL),
    DRAGON(Blocks.BASALT, Blocks.POLISHED_BASALT, Blocks.SMOOTH_BASALT, Blocks.POLISHED_BLACKSTONE, Blocks.CRYING_OBSIDIAN),
    DARK(Blocks.SOUL_SOIL, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.BONE_BLOCK, Blocks.BLACK_TERRACOTTA),
    STEEL(Blocks.ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.COBBLED_DEEPSLATE, Blocks.IRON_BLOCK, Blocks.WAXED_EXPOSED_CUT_COPPER),
    FAIRY(Blocks.GRASS_BLOCK, Blocks.QUARTZ_BRICKS, Blocks.CHERRY_WOOD, Blocks.PINK_TERRACOTTA, Blocks.PINK_TERRACOTTA,
        Blocks.PINK_WOOL);

    private final Block floor;
    private final Block wall;
    private final Block cover;
    private final Block accent;
    private final Block patch;
    private final Block wool;
    private final String optionalFloor;
    private final String optionalAccent;

    DungeonRoomTheme(Block floor, Block wall, Block cover, Block accent, Block patch) {
        this(floor, wall, cover, accent, patch, null, null, null);
    }

    DungeonRoomTheme(Block floor, Block wall, Block cover, Block accent, Block patch, Block wool) {
        this(floor, wall, cover, accent, patch, wool, null, null);
    }

    DungeonRoomTheme(Block floor, Block wall, Block cover, Block accent, Block patch, String optionalAccent) {
        this(floor, wall, cover, accent, patch, null, null, optionalAccent);
    }

    DungeonRoomTheme(Block floor, Block wall, Block cover, Block accent, Block patch, String optionalFloor, String optionalAccent) {
        this(floor, wall, cover, accent, patch, null, optionalFloor, optionalAccent);
    }

    DungeonRoomTheme(Block floor, Block wall, Block cover, Block accent, Block patch, Block wool, String optionalFloor, String optionalAccent) {
        this.floor = floor;
        this.wall = wall;
        this.cover = cover;
        this.accent = accent;
        this.patch = patch;
        this.wool = wool;
        this.optionalFloor = optionalFloor;
        this.optionalAccent = optionalAccent;
    }

    static List<DungeonRoomTheme> shuffled(long seed) {
        var themes = new ArrayList<>(List.of(values()));
        Collections.shuffle(themes, new Random(seed));
        return themes;
    }

    ResourceLocation biomeId() {
        return ResourceLocation.fromNamespaceAndPath("cobblesafari", name().toLowerCase(java.util.Locale.ROOT));
    }

    Materials materials(boolean hasBiome) {
        Block ground = wool != null && !hasBiome ? wool : safariBlock(optionalFloor, floor);
        return new Materials(ground, wall, cover, safariBlock(optionalAccent, accent), patch);
    }

    Feature feature(int index) {
        boolean first = index == 0;
        return switch (this) {
            case NORMAL -> new Feature(Blocks.MOSS_BLOCK, first ? Blocks.AZALEA : Blocks.FLOWERING_AZALEA);
            case FIRE -> new Feature(first ? Blocks.BASALT : Blocks.POLISHED_BLACKSTONE, Blocks.SHROOMLIGHT);
            case WATER -> new Feature(first ? Blocks.PRISMARINE : Blocks.DARK_PRISMARINE,
                safariBlock(first ? "air_brain_coral" : "air_tube_coral", first ? Blocks.PINK_TERRACOTTA : Blocks.BLUE_TERRACOTTA));
            case ELECTRIC -> new Feature(Blocks.DEEPSLATE,
                safariBlock(first ? "magnetic_crystal" : "magnetic_cluster", Blocks.YELLOW_STAINED_GLASS));
            case GRASS -> new Feature(first ? Blocks.MOSS_BLOCK : Blocks.ROOTED_DIRT,
                first ? Blocks.FLOWERING_AZALEA : Blocks.OAK_LEAVES);
            case ICE -> new Feature(first ? Blocks.BLUE_ICE : Blocks.PACKED_ICE,
                safariBlock("icicle", Blocks.PACKED_ICE));
            case FIGHTING -> new Feature(Blocks.CUT_SANDSTONE, first
                ? safariBlock("karate_mannequin", Blocks.STRIPPED_OAK_LOG)
                : safariBlock("punchingbag", Blocks.RED_WOOL));
            case POISON -> new Feature(Blocks.MUD_BRICKS, first ? Blocks.PURPLE_STAINED_GLASS : Blocks.LIME_STAINED_GLASS);
            case GROUND -> new Feature(Blocks.PACKED_MUD, first ? Blocks.TERRACOTTA : Blocks.MUD_BRICK_WALL);
            case FLYING -> new Feature(Blocks.POLISHED_ANDESITE, first ? Blocks.WHITE_STAINED_GLASS : Blocks.LIGHT_BLUE_STAINED_GLASS);
            case PSYCHIC -> new Feature(safariBlock("distortion_rock_block", Blocks.PURPLE_TERRACOTTA),
                safariBlock(first ? "distortion_stone_bricks_rune" : "distortion_stonebricks_rubble", Blocks.AMETHYST_BLOCK));
            case BUG -> new Feature(Blocks.MOSS_BLOCK, first ? Blocks.OAK_LEAVES : Blocks.DARK_OAK_LEAVES);
            case ROCK -> new Feature(Blocks.TUFF, safariBlock("underground_hardstone", Blocks.COBBLED_DEEPSLATE));
            case GHOST -> new Feature(Blocks.POLISHED_BLACKSTONE,
                safariBlock(first ? "tombstone" : "tombstone_small", Blocks.CHISELED_POLISHED_BLACKSTONE));
            case DRAGON -> new Feature(Blocks.SMOOTH_BASALT, first ? Blocks.BASALT : Blocks.CRYING_OBSIDIAN);
            case DARK -> new Feature(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BONE_BLOCK);
            case STEEL -> new Feature(Blocks.POLISHED_ANDESITE,
                safariBlock(first ? "compacted_trash_block" : "rusted_iron_block", Blocks.WAXED_EXPOSED_CUT_COPPER));
            case FAIRY -> new Feature(first ? Blocks.CHERRY_LOG : Blocks.MOSS_BLOCK,
                first ? Blocks.CHERRY_LEAVES : Blocks.PINK_TULIP);
        };
    }

    static Block tatami() {
        return optionalBlock("cobblemon", "tatami_mat", Blocks.YELLOW_CARPET);
    }

    Hazard hazard(DungeonConfig.TerrainChances chances) {
        return switch (this) {
            case GROUND -> new Hazard("mud_pile", chances.mudPile());
            case POISON -> new Hazard("sludge_pile", chances.sludgePile());
            case FIRE -> new Hazard("volcanic_crater", chances.lavaCrater());
            case DRAGON -> new Hazard("draconic_crater", chances.meteorCrater());
            case WATER -> new Hazard("hot_geyser", chances.hotGeyser());
            default -> null;
        };
    }

    static Block safariBlock(String name, Block fallback) {
        return optionalBlock("cobblesafari", name, fallback);
    }

    private static Block optionalBlock(String namespace, String name, Block fallback) {
        return name == null ? fallback : BuiltInRegistries.BLOCK.getOptional(
            ResourceLocation.fromNamespaceAndPath(namespace, name)).orElse(fallback);
    }

    record Materials(Block floor, Block wall, Block cover, Block accent, Block patch) {}

    record Feature(Block base, Block top) {}

    record Hazard(String id, int chance) {
        boolean appearsAt(int roll) {
            return roll < chance;
        }
    }
}
