package dev.proceduraldungeons;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

final class SpeciesDeck {
    private final List<String> pool;
    private final List<String> remaining = new ArrayList<>();
    private String previous;

    SpeciesDeck(List<String> pool) {
        this.pool = List.copyOf(pool);
    }

    String draw(IntUnaryOperator random) {
        if (remaining.isEmpty()) {
            remaining.addAll(pool);
            if (remaining.size() > 1 && remaining.remove(previous)) {
                String selected = remaining.remove(random.applyAsInt(remaining.size()));
                remaining.add(previous);
                previous = selected;
                return selected;
            }
        }
        previous = remaining.remove(random.applyAsInt(remaining.size()));
        return previous;
    }
}
