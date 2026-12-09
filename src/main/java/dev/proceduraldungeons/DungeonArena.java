package dev.proceduraldungeons;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.AABB;

final class DungeonArena {
    static final int FLOOR = 80;
    static final int SPACING = 32;
    static final int RADIUS = 12;
    private static final int HEIGHT = 9;
    private static final int SLOT_SPACING = 160;
    // Keep the larger arenas separate from structures left by older versions.
    private static final int ARENA_START_Z = 512;
    private static final int END = (DungeonLayout.GRID - 1) * SPACING + RADIUS;
    private static final int UPDATE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final List<String> TRAP_IDS = List.of("trap_fire", "trap_fart", "trap_wind", "trap_darkness", "trap_slow");

    final ServerLevel level;
    final int originX;
    private final int originZ;
    final DungeonLayout layout;
    final DungeonGym gym;
    private final Set<BlockPos> placed = new HashSet<>();
    private final Map<Long, Holder<Biome>> roomBiomes = new HashMap<>();

    DungeonArena(ServerLevel level, int slot, int bank, DungeonLayout layout, DungeonGym gym) {
        this.level = level;
        this.originX = 1024 + slot * SLOT_SPACING;
        this.originZ = ARENA_START_Z + bank * SLOT_SPACING;
        this.layout = layout;
        this.gym = gym;
    }

    BlockPos center(int room) {
        DungeonLayout.Room cell = layout.rooms().get(room);
        return new BlockPos(originX + cell.x() * SPACING, FLOOR + 1, originZ + cell.z() * SPACING);
    }

    Direction exitDirection(int room) {
        BlockPos step = center(room + 1).subtract(center(room));
        return Direction.fromDelta(Integer.signum(step.getX()), 0, Integer.signum(step.getZ()));
    }

    void build(boolean hasParty, List<Integer> trainerRooms, DungeonConfig.TerrainChances chances, long seed) {
        clearStaleBlocks();
        Block wall = switch (layout.palette()) {
            case 1 -> Blocks.DEEPSLATE_BRICKS;
            case 2 -> Blocks.POLISHED_BLACKSTONE_BRICKS;
            default -> Blocks.STONE_BRICKS;
        };
        Block accent = switch (layout.palette()) {
            case 1 -> Blocks.COBBLED_DEEPSLATE;
            case 2 -> Blocks.BASALT;
            default -> Blocks.TUFF;
        };
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var emptyBiome = biomes.getHolderOrThrow(Biomes.THE_VOID);
        var themes = DungeonRoomTheme.shuffled(seed);
        var nativeTraps = TRAP_IDS.stream().map(id -> DungeonRoomTheme.safariBlock(id, Blocks.AIR))
            .filter(block -> block != Blocks.AIR).toList();
        for (int i = 0; i < layout.rooms().size(); i++) {
            BlockPos center = center(i);
            boolean gymRoom = gym != null && gym.room == i;
            boolean themed = i > 0 && !gymRoom && !(hasParty && trainerRooms.contains(i));
            DungeonRoomTheme theme = themes.get(i % themes.size());
            var biome = themed ? biomes.getHolder(theme.biomeId()) : java.util.Optional.<Holder.Reference<Biome>>empty();
            var materials = themed ? theme.materials(biome.isPresent()) : null;
            var terrain = themed ? DungeonRoomTerrain.generate(theme, materials, seed + 31L * i) : null;
            recordBiome(center, biome.<Holder<Biome>>map(holder -> holder).orElse(emptyBiome));
            for (int x = -RADIUS; x <= RADIUS; x++) {
                for (int z = -RADIUS; z <= RADIUS; z++) {
                    boolean edge = Math.abs(x) == RADIUS || Math.abs(z) == RADIUS;
                    for (int y = 0; y <= HEIGHT; y++) {
                        if (y == 0 || y == HEIGHT || edge) {
                            boolean lamp = y == 0 && x % 4 == 0 && z % 4 == 0
                                || y == HEIGHT && x % 6 == 0 && z % 6 == 0;
                            Block block = terrain == null ? wall : themeBlock(terrain, x, y, z, edge);
                            BlockPos position = center.offset(x, y - 1, z);
                            if (!lamp && y == 0 && block instanceof FallingBlock) {
                                put(position.below(), block == Blocks.SAND ? Blocks.SANDSTONE : Blocks.STONE);
                            }
                            put(position, lamp ? Blocks.SEA_LANTERN : block);
                        }
                    }
                }
            }
            var covers = layout.rooms().get(i).cover();
            if (!gymRoom) {
                for (DungeonLayout.Cover cover : covers) {
                    placeCover(center, cover, materials == null ? accent : materials.cover());
                }
            }
            if (terrain != null) {
                placeTerrainFeatures(center, theme, terrain, covers, seed + 31L * i, chances.decorationsPerRoom());
                var random = RandomSource.create(seed + 7919L * i);
                placeHazards(center, theme.hazard(chances), chances.hazardsPerRoom(), random);
                int trapCount = chances.trapRooms().trapCount(random.nextInt(100));
                if (trapCount > 0 && !nativeTraps.isEmpty()) {
                    placeTraps(center, nativeTraps, trapCount, chances.showTrapMarkers(), random);
                }
            }
            if (i > 0) {
                connect(i - 1, wall);
            }
        }
        applyRoomBiomes(false);
        if (hasParty && DungeonConfig.movesAtStart()) {
            placeStation(0, Station.MOVES, exitDirection(0));
        }
        if (hasParty) {
            placeStation(0, Station.HEAL, exitDirection(0));
        }
        if (gym != null) {
            gym.entrance = placeGymEntrance(gym.room);
        }
        openGate(0);
    }

    private static Block themeBlock(DungeonRoomTerrain terrain, int x, int y, int z, boolean edge) {
        if (y == 0 && !edge) {
            return terrain.floor(x, z);
        }
        if (edge && y == 5 && Math.max(Math.abs(x), Math.abs(z)) == RADIUS
            && Math.min(Math.abs(x), Math.abs(z)) == 5) {
            return terrain.materials().accent();
        }
        return terrain.materials().wall();
    }

    private void placeTerrainFeatures(BlockPos center, DungeonRoomTheme theme, DungeonRoomTerrain terrain,
                                      List<DungeonLayout.Cover> covers, long seed, int count) {
        int variant = 0;
        for (BlockPos at : DungeonRoomTerrain.featurePositions(center, covers, seed, count)) {
            int i = (variant + variant / 8) % 2;
            variant++;
            var feature = theme.feature(i);
            put(at, feature.base());
            Direction wall = Direction.getNearest(at.getX() - center.getX(), 0, at.getZ() - center.getZ());
            BlockState top = facingRoom(feature.top(), wall);
            BlockPos above = at.above();
            if (theme == DungeonRoomTheme.FAIRY && i == 0) {
                put(above, feature.base());
                above = above.above();
                put(above, feature.base());
                above = above.above();
            }
            if (top.hasProperty(BlockStateProperties.PERSISTENT)) {
                top = top.setValue(BlockStateProperties.PERSISTENT, true);
            }
            if (top.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                BlockState lower = top.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);
                if (lower.canSurvive(level, above)) {
                    put(above, lower);
                    put(above.above(), top.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
                }
            } else {
                put(above, top.canSurvive(level, above) ? top : terrain.materials().cover().defaultBlockState());
            }
            if (theme == DungeonRoomTheme.FAIRY && i == 0) {
                putIfClear(above.above(), top);
                putIfClear(above.relative(wall.getOpposite()), top);
                putIfClear(above.relative(wall.getClockWise()), top);
                putIfClear(above.relative(wall.getCounterClockWise()), top);
            } else if (theme == DungeonRoomTheme.FIGHTING && i == 1) {
                BlockPos mat = at.relative(wall.getClockWise());
                putIfClear(mat, facingRoom(DungeonRoomTheme.tatami(), wall));
            }
        }
    }

    private void placeHazards(BlockPos center, DungeonRoomTheme.Hazard hazard, int count, RandomSource random) {
        if (count == 0 || hazard == null || !hazard.appearsAt(random.nextInt(100))) {
            return;
        }
        Block block = DungeonRoomTheme.safariBlock(hazard.id(), Blocks.AIR);
        if (block == Blocks.AIR) {
            return;
        }
        for (BlockPos position : DungeonRoomTerrain.trapPositions(center, random.nextLong())) {
            Direction wall = Direction.getNearest(position.getX() - center.getX(), 0, position.getZ() - center.getZ());
            if (putIfClear(position, facingRoom(block, wall)) && --count == 0) {
                break;
            }
        }
    }

    private void placeTraps(BlockPos center, List<Block> nativeTraps, int count, boolean showMarkers, RandomSource random) {
        for (BlockPos position : DungeonRoomTerrain.trapPositions(center, random.nextLong())) {
            if (!level.isEmptyBlock(position) || !level.isEmptyBlock(position.above())) {
                continue;
            }
            Direction wall = Direction.getNearest(position.getX() - center.getX(), 0, position.getZ() - center.getZ());
            BlockState state = facingRoom(nativeTraps.get(random.nextInt(nativeTraps.size())), wall);
            if (!state.canSurvive(level, position)) {
                continue;
            }
            if (showMarkers) {
                put(position.below(), Blocks.ORANGE_CONCRETE);
            }
            put(position, state);
            if (--count == 0) {
                break;
            }
        }
    }

    private boolean putIfClear(BlockPos position, BlockState state) {
        if (level.getBlockState(position).isAir() && state.canSurvive(level, position)) {
            put(position, state);
            return true;
        }
        return false;
    }

    private static BlockState facingRoom(Block block, Direction wall) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
            ? state.setValue(BlockStateProperties.HORIZONTAL_FACING, wall.getOpposite()) : state;
    }

    private void recordBiome(BlockPos center, Holder<Biome> biome) {
        for (int x = QuartPos.fromBlock(center.getX() - RADIUS); x <= QuartPos.fromBlock(center.getX() + RADIUS); x++) {
            for (int z = QuartPos.fromBlock(center.getZ() - RADIUS); z <= QuartPos.fromBlock(center.getZ() + RADIUS); z++) {
                roomBiomes.put(ChunkPos.asLong(x, z), biome);
            }
        }
    }

    private void applyRoomBiomes(boolean clearing) {
        if (roomBiomes.isEmpty()) {
            return;
        }
        var emptyBiome = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.THE_VOID);
        Set<ChunkPos> touched = new HashSet<>();
        for (long column : roomBiomes.keySet()) {
            touched.add(new ChunkPos(QuartPos.toSection(ChunkPos.getX(column)), QuartPos.toSection(ChunkPos.getZ(column))));
        }
        List<ChunkAccess> changed = new ArrayList<>();
        for (ChunkPos pos : touched) {
            var chunk = level.getChunk(pos.x, pos.z);
            chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
                Holder<Biome> biome = roomBiomes.get(ChunkPos.asLong(x, z));
                if (biome != null && y >= QuartPos.fromBlock(FLOOR - 4) && y <= QuartPos.fromBlock(FLOOR + HEIGHT + 4)) {
                    return clearing ? emptyBiome : biome;
                }
                return chunk.getNoiseBiome(x, y, z);
            }, Climate.empty());
            chunk.setUnsaved(true);
            changed.add(chunk);
        }
        level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
    }

    void revealFinish() {
        int finish = layout.rooms().size() - 1;
        Direction arrival = exitDirection(finish - 1);
        placeStation(finish, Station.NEXT, arrival);
        placeStation(finish, Station.MOVES, arrival);
    }

    private void placeCover(BlockPos center, DungeonLayout.Cover cover, Block rock) {
        for (int x = 0; x < cover.width(); x++) {
            for (int z = 0; z < cover.depth(); z++) {
                for (int y = 0; y < cover.columnHeight(x, z); y++) {
                    put(center.offset(cover.x() + x, y, cover.z() + z), rock);
                }
            }
        }
    }

    private void connect(int from, Block wall) {
        BlockPos source = center(from);
        BlockPos target = center(from + 1);
        int dx = Integer.signum(target.getX() - source.getX());
        int dz = Integer.signum(target.getZ() - source.getZ());
        for (int step = RADIUS; step <= SPACING - RADIUS; step++) {
            for (int side = -2; side <= 2; side++) {
                for (int y = 0; y <= HEIGHT; y++) {
                    BlockPos pos = source.offset(dx * step + dz * side, y - 1, dz * step + dx * side);
                    boolean border = Math.abs(side) == 2 || y == 0 || y == HEIGHT;
                    Block block = border ? wall : Blocks.AIR;
                    if (step == SPACING / 2 && !border) {
                        block = Blocks.IRON_BLOCK;
                    } else if (y == 0 && side == 0 && (step - RADIUS) % 2 == 0) {
                        block = Blocks.SEA_LANTERN;
                    }
                    put(pos, block);
                }
            }
        }
        Direction forward = exitDirection(from);
        markDoor(source, forward, Blocks.LIME_CONCRETE, "sign_exit", "sign_to_room", from + 1);
        markDoor(target, forward.getOpposite(), Blocks.BLUE_CONCRETE, "sign_entry", "sign_room", from + 1);
    }

    private void markDoor(BlockPos center, Direction outward, Block stripe, String label, String detail, int room) {
        Direction alongWall = outward.getClockWise();
        BlockPos threshold = center.relative(outward, RADIUS - 1);
        for (int side = -1; side <= 1; side++) {
            put(threshold.relative(alongWall, side).below(), stripe);
        }
        for (int side : new int[]{-2, 2}) {
            BlockPos pillar = center.relative(outward, RADIUS).relative(alongWall, side);
            put(pillar, stripe);
            put(pillar.above(), stripe);
            BlockPos sign = threshold.relative(alongWall, side).above(2);
            placeSign(sign, Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, outward.getOpposite()),
                Component.translatable("procedural_dungeons." + label),
                Component.translatable("procedural_dungeons." + detail, room));
        }
    }

    enum Station {
        NEXT(Blocks.LODESTONE, -2, "station_next", "station_collect"),
        MOVES(Blocks.AMETHYST_BLOCK, 2, "station_moves", "station_open"),
        HEAL(Blocks.EMERALD_BLOCK, -2, "station_heal", "station_heal_once"),
        HEAL_SPENT(Blocks.GRAY_CONCRETE, -2, "station_heal", "station_heal_spent");

        private final Block block;
        private final int side;
        private final String title;
        private final String hint;

        Station(Block block, int side, String title, String hint) {
            this.block = block;
            this.side = side;
            this.title = title;
            this.hint = hint;
        }
    }

    BlockPos stationPosition(int room, Station station) {
        Direction forward = room == 0 ? exitDirection(0) : exitDirection(room - 1);
        return center(room).relative(forward, 3).relative(forward.getClockWise(), station.side);
    }

    Station stationAt(BlockPos clicked) {
        int finish = layout.rooms().size() - 1;
        if (matchesStation(clicked, finish, Station.NEXT)) {
            return Station.NEXT;
        }
        if (matchesStation(clicked, 0, Station.MOVES) || matchesStation(clicked, finish, Station.MOVES)) {
            return Station.MOVES;
        }
        if (matchesStation(clicked, 0, Station.HEAL)) {
            return Station.HEAL;
        }
        if (matchesStation(clicked, 0, Station.HEAL_SPENT)) {
            return Station.HEAL_SPENT;
        }
        return null;
    }

    void consumeHealingStation() {
        placeStation(0, Station.HEAL_SPENT, exitDirection(0));
    }

    private BlockPos placeGymEntrance(int room) {
        Direction forward = exitDirection(room - 1);
        Direction side = forward.getClockWise();
        if (room + 1 < layout.rooms().size() && exitDirection(room) == side) {
            side = side.getOpposite();
        }
        BlockPos entry = center(room).relative(side, 4);
        put(entry, Blocks.LAPIS_BLOCK);
        put(entry.below(), Blocks.SEA_LANTERN);
        int rotation = ((int) (side.getOpposite().toYRot() * 16 / 360)) & 15;
        placeSign(entry.above(), Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotation),
            Component.translatable("procedural_dungeons.gym_entrance"),
            Component.translatable("procedural_dungeons.station_use"));
        return entry;
    }

    void consumeGymEntrance(BlockPos entry) {
        put(entry, Blocks.GRAY_CONCRETE);
        put(entry.above(), Blocks.AIR);
    }

    private boolean matchesStation(BlockPos clicked, int room, Station station) {
        BlockPos base = stationPosition(room, station);
        return (clicked.equals(base) || clicked.equals(base.above())) && level.getBlockState(base).is(station.block);
    }

    private void placeStation(int room, Station station, Direction forward) {
        BlockPos base = stationPosition(room, station);
        put(base.relative(forward.getOpposite()).below(), Blocks.SEA_LANTERN);
        put(base, station.block);
        int rotation = ((int) (forward.getOpposite().toYRot() * 16 / 360)) & 15;
        placeSign(base.above(), Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotation),
            Component.translatable("procedural_dungeons." + station.title),
            Component.translatable("procedural_dungeons." + station.hint),
            station == Station.HEAL_SPENT ? Component.empty() : Component.translatable("procedural_dungeons.station_use"));
    }

    private void placeSign(BlockPos position, BlockState state, Component... lines) {
        put(position, state);
        if (level.getBlockEntity(position) instanceof SignBlockEntity sign) {
            SignText text = new SignText().setHasGlowingText(true);
            for (int line = 0; line < lines.length; line++) {
                text = text.setMessage(line, lines[line]);
            }
            sign.setText(text, true);
            sign.setText(text, false);
            sign.setWaxed(true);
        }
    }

    void openGate(int from) {
        BlockPos source = center(from);
        BlockPos target = center(from + 1);
        int dx = Integer.signum(target.getX() - source.getX());
        int dz = Integer.signum(target.getZ() - source.getZ());
        for (int side = -1; side <= 1; side++) {
            for (int y = 0; y < HEIGHT - 1; y++) {
                put(source.offset(dx * (SPACING / 2) + dz * side, y, dz * (SPACING / 2) + dx * side), Blocks.AIR);
            }
        }
    }

    RandomizableContainerBlockEntity placeRewardChest(int room) {
        BlockPos center = center(room);
        RandomizableContainerBlockEntity chest = placeChest(center.offset(2, 0, 2));
        if (chest != null) {
            return chest;
        }
        for (int radius = 2; radius < RADIUS; radius += 2) {
            for (int x = -radius; x <= radius; x += 2) {
                for (int z = -radius; z <= radius; z += 2) {
                    if (x != 0 && z != 0 && Math.max(Math.abs(x), Math.abs(z)) == radius) {
                        chest = placeChest(center.offset(x, 0, z));
                        if (chest != null) {
                            return chest;
                        }
                    }
                }
            }
        }
        return null;
    }

    private RandomizableContainerBlockEntity placeChest(BlockPos position) {
        if (!level.isEmptyBlock(position) || !level.isEmptyBlock(position.above())) {
            return null;
        }
        put(position, Blocks.CHEST);
        return level.getBlockEntity(position) instanceof RandomizableContainerBlockEntity chest ? chest : null;
    }

    void clear() {
        clearEntities();
        for (BlockPos position : placed) {
            level.setBlock(position, Blocks.AIR.defaultBlockState(), UPDATE_FLAGS);
        }
        placed.clear();
        applyRoomBiomes(true);
        roomBiomes.clear();
    }

    private void clearStaleBlocks() {
        BlockPos low = new BlockPos(originX - RADIUS, FLOOR - 1, originZ - RADIUS);
        BlockPos high = new BlockPos(originX + END, FLOOR + HEIGHT, originZ + END);
        for (int x = low.getX() >> 4; x <= high.getX() >> 4; x++) {
            for (int z = low.getZ() >> 4; z <= high.getZ() >> 4; z++) {
                level.getChunk(x, z);
            }
        }
        clearEntities();
        for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
            if (!level.isEmptyBlock(pos)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), UPDATE_FLAGS);
            }
        }
    }

    private void clearEntities() {
        AABB bounds = new AABB(originX - RADIUS - 2, FLOOR - 20, originZ - RADIUS - 2,
            originX + END + 3, FLOOR + HEIGHT + 3, originZ + END + 3);
        level.getEntitiesOfClass(Entity.class, bounds, entity -> entity.getTags().contains(DungeonRuns.MOB_TAG)
            || entity instanceof Projectile || entity instanceof ItemEntity).forEach(Entity::discard);
        AABB hazardBounds = new AABB(bounds.minX, level.getMinBuildHeight(), bounds.minZ,
            bounds.maxX, level.getMaxBuildHeight(), bounds.maxZ);
        level.getEntitiesOfClass(Entity.class, hazardBounds, entity -> {
            var id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
            return id != null && id.getNamespace().equals("cobblesafari")
                && (id.getPath().equals("safari_shadow_hazard") || id.getPath().equals("safari_ballistic_meteor"));
        }).forEach(Entity::discard);
    }

    private void put(BlockPos pos, Block block) {
        put(pos, block.defaultBlockState());
    }

    private void put(BlockPos pos, BlockState state) {
        if (level.setBlock(pos, state, UPDATE_FLAGS) && !state.isAir()) {
            placed.add(pos);
        }
    }
}
