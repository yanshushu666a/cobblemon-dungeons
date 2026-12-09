package dev.proceduraldungeons;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

record DungeonLayout(List<Room> rooms, int palette) {
    static final int GRID = 5;
    static final int MIN_ROOMS = 2;
    static final int MAX_ROOMS = 17;

    record Room(int x, int z, List<Cover> cover) {}

    record Cover(int x, int z, int width, int depth, int height, int shape) {
        boolean covers(int localX, int localZ) {
            return localX >= x && localX < x + width && localZ >= z && localZ < z + depth;
        }

        int columnHeight(int dx, int dz) {
            return Math.max(1, height - ((dx * 3 + dz + shape) % 4 == 0 ? 1 : 0)
                - ((dx + 2 * dz + shape) % 5 == 0 ? 1 : 0));
        }
    }

    static DungeonLayout generate(long seed, int roomCount) {
        if (roomCount < MIN_ROOMS || roomCount > MAX_ROOMS) {
            throw new IllegalArgumentException("Invalid room count: " + roomCount);
        }
        Random random = new Random(seed);
        List<Room> path = new ArrayList<>();
        path.add(new Room(GRID / 2, GRID / 2, List.of()));
        boolean[][] visited = new boolean[GRID][GRID];
        visited[GRID / 2][GRID / 2] = true;
        if (!extend(path, visited, roomCount, random)) {
            throw new IllegalStateException("Could not generate dungeon path");
        }
        for (int i = 1; i < path.size(); i++) {
            Room room = path.get(i);
            path.set(i, new Room(room.x(), room.z(), randomCover(random)));
        }
        return new DungeonLayout(List.copyOf(path), random.nextInt(3));
    }

    private static List<Cover> randomCover(Random random) {
        List<Integer> quadrants = new ArrayList<>(List.of(0, 1, 2, 3));
        Collections.shuffle(quadrants, random);
        int extras = random.nextInt(1, 3);
        List<Cover> cover = new ArrayList<>(4 + extras);
        for (int i = 0; i < quadrants.size(); i++) {
            int quadrant = quadrants.get(i);
            int signX = (quadrant & 1) == 0 ? -1 : 1;
            int signZ = (quadrant & 2) == 0 ? -1 : 1;
            int width = random.nextInt(2, 4);
            int depth = random.nextInt(2, 4);
            boolean extra = i < extras;
            boolean alongZ = random.nextBoolean();
            // Leave a lane between the main rock and the extra rock in this quadrant.
            int x = random.nextInt(3, (extra && alongZ ? 7 : 9) - width);
            int z = random.nextInt(3, (extra && !alongZ ? 7 : 9) - depth);
            cover.add(rock(signX, signZ, x, z, width, depth, random.nextInt(3, 5), random));
            if (extra) {
                cover.add(rock(signX, signZ, alongZ ? 7 : 6, alongZ ? 6 : 7, alongZ ? 1 : 2,
                    alongZ ? 2 : 1, random.nextInt(2, 4), random));
            }
        }
        return List.copyOf(cover);
    }

    private static Cover rock(int signX, int signZ, int x, int z, int width, int depth, int height, Random random) {
        return new Cover(signX > 0 ? x : -x - width + 1, signZ > 0 ? z : -z - depth + 1,
            width, depth, height, random.nextInt(5));
    }

    private static boolean extend(List<Room> path, boolean[][] visited, int size, Random random) {
        if (path.size() == size) {
            return true;
        }
        Room last = path.getLast();
        List<Room> steps = new ArrayList<>(List.of(
            new Room(last.x() - 1, last.z(), List.of()), new Room(last.x() + 1, last.z(), List.of()),
            new Room(last.x(), last.z() - 1, List.of()), new Room(last.x(), last.z() + 1, List.of())
        ));
        Collections.shuffle(steps, random);
        for (Room step : steps) {
            int x = step.x();
            int z = step.z();
            if (x < 0 || x >= GRID || z < 0 || z >= GRID || visited[x][z]) {
                continue;
            }
            visited[x][z] = true;
            path.add(step);
            if (extend(path, visited, size, random)) {
                return true;
            }
            path.removeLast();
            visited[x][z] = false;
        }
        return false;
    }
}
