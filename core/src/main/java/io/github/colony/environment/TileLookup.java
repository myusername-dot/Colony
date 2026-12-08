package io.github.colony.environment;

@FunctionalInterface
public interface TileLookup {
    /** Тайл или null, если вне карты. */
    EnvironmentTile get(int x, int y);
}
