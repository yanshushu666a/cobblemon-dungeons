package dev.proceduraldungeons;

import java.util.IntSummaryStatistics;
import java.util.List;

record FloorDifficulty(int rooms, int minLevel, int maxLevel, int firstLevel) {
    static FloorDifficulty forParty(List<Integer> levels, int minRooms, int maxRooms, int levelsPerRoom) {
        IntSummaryStatistics stats = levels.stream().mapToInt(Integer::intValue).summaryStatistics();
        if (stats.getCount() == 0) {
            return null;
        }
        int lowest = Math.max(stats.getMin(), stats.getMax() - 20);
        int midpoint = (lowest + stats.getMax()) / 2;
        int rooms = Math.min(maxRooms, minRooms + midpoint / levelsPerRoom);
        return new FloorDifficulty(rooms, lowest, stats.getMax(), lowest);
    }

    FloorDifficulty startingAt(int nextLevel) {
        return new FloorDifficulty(rooms, minLevel, maxLevel, Math.clamp(nextLevel, minLevel, maxLevel));
    }

    FloorDifficulty forFloor(long floor, DungeonConfig.RoomGrowth growth) {
        long extra = growth.everyFloors() == 0 ? 0 : (floor - 1) / growth.everyFloors();
        int added = (int) Math.min(extra, growth.maxRooms());
        int extended = Math.min(growth.maxRooms(), rooms + added);
        return new FloorDifficulty(extended, minLevel, maxLevel, firstLevel);
    }

    int level(int room) {
        return Math.min(maxLevel, firstLevel + room - 1);
    }
}
