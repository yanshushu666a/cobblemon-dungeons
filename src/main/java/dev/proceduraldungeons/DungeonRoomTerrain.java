package dev.proceduraldungeons;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

record DungeonRoomTerrain(DungeonRoomTheme.Materials materials, Block detail, int turn, int shiftX, int shiftZ) {
    static final int MAX_DECORATIONS = 16;
    static DungeonRoomTerrain generate(DungeonRoomTheme theme, DungeonRoomTheme.Materials materials, long seed) {
        var random = new Random(seed);
        Block detail = switch (theme) {
            case NORMAL -> Blocks.COARSE_DIRT;
            case FIRE -> Blocks.RED_TERRACOTTA;
            case WATER -> Blocks.GRAVEL;
            case ELECTRIC -> Blocks.COBBLED_DEEPSLATE;
            case GRASS -> Blocks.MOSS_BLOCK;
            case ICE -> Blocks.BLUE_ICE;
            case FIGHTING -> Blocks.CUT_SANDSTONE;
            case POISON -> Blocks.PACKED_MUD;
            case GROUND -> Blocks.MUD;
            case FLYING -> Blocks.ANDESITE;
            case PSYCHIC -> DungeonRoomTheme.safariBlock("distortion_stone_bricks", Blocks.MAGENTA_TERRACOTTA);
            case BUG -> Blocks.MOSS_BLOCK;
            case ROCK -> DungeonRoomTheme.safariBlock("underground_stone", Blocks.ANDESITE);
            case GHOST -> Blocks.COARSE_DIRT;
            case DRAGON -> Blocks.BLACKSTONE;
            case DARK -> Blocks.POLISHED_BLACKSTONE;
            case STEEL -> Blocks.TUFF;
            case FAIRY -> Blocks.CALCITE;
        };
        return new DungeonRoomTerrain(materials, detail, random.nextInt(4), random.nextInt(-1, 2), random.nextInt(-1, 2));
    }

    Block floor(int x, int z) {
        int u = (turn % 2 == 0 ? x : z) * (turn < 2 ? 1 : -1) + shiftX;
        int v = (turn % 2 == 0 ? z : -x) * (turn < 2 ? 1 : -1) + shiftZ;
        int fringe = Math.floorMod(u * 7 + v * 11, 5) - 2;
        if (square(u - 5) + 2 * square(v + 1) <= 23 + fringe
            || 2 * square(u + 2) + square(v - 7) <= 12 - fringe) {
            return detail;
        }
        if (square(u + 5) + 2 * square(v - 2) <= 29 - fringe
            || 2 * square(u - 1) + square(v + 8) <= 10 + fringe) {
            return materials.patch();
        }
        return materials.floor();
    }

    static List<BlockPos> featurePositions(BlockPos center, List<DungeonLayout.Cover> cover, long seed, int count) {
        var sectors = new ArrayList<List<BlockPos>>(4);
        var random = new Random(seed);
        for (int signX : new int[]{-1, 1}) {
            for (int signZ : new int[]{-1, 1}) {
                var inner = new ArrayList<BlockPos>();
                var outer = new ArrayList<BlockPos>();
                for (int x = 4; x < DungeonArena.RADIUS; x += 2) {
                    for (int z = 4; z < DungeonArena.RADIUS; z += 2) {
                        BlockPos offset = new BlockPos(x * signX, 0, z * signZ);
                        if (cover.stream().noneMatch(rock -> rock.covers(offset.getX(), offset.getZ()))) {
                            var candidates = Math.max(x, z) <= 8 ? inner : outer;
                            candidates.add(center.offset(offset));
                        }
                    }
                }
                Collections.shuffle(inner, random);
                Collections.shuffle(outer, random);
                sectors.add(List.of(inner.get(0), outer.get(0), inner.get(1), outer.get(1)));
            }
        }
        Collections.shuffle(sectors, random);
        var positions = new ArrayList<BlockPos>(count);
        for (int index = 0; index < count; index++) {
            positions.add(sectors.get(index % 4).get(index / 4));
        }
        return positions;
    }

    static List<BlockPos> trapPositions(BlockPos center, long seed) {
        var positions = new ArrayList<BlockPos>();
        for (int x = 1 - DungeonArena.RADIUS; x < DungeonArena.RADIUS; x++) {
            for (int z = 1 - DungeonArena.RADIUS; z < DungeonArena.RADIUS; z++) {
                if (Math.min(Math.abs(x), Math.abs(z)) >= 2 && Math.max(Math.abs(x), Math.abs(z)) >= 5) {
                    positions.add(center.offset(x, 0, z));
                }
            }
        }
        Collections.shuffle(positions, new Random(seed));
        return positions;
    }

    private static int square(int value) {
        return value * value;
    }
}
