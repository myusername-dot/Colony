// src/test/java/io/github/colony/environment/MockWorldGrid.java
package io.github.colony.environment;

import java.util.HashMap;
import java.util.Map;

public class MockWorldGrid implements WorldGrid {

    private final int width;
    private final int height;
    private final EnvironmentTile[][] grid;   // ← единственное хранилище
    private final TileAuthority authority;
    private final WaterCycle waterCycle = new WaterCycle(0f);

    /** Левая граница растительной зоны; по умолчанию её нет. */
    public int plantZoneMinX = 0;

    public MockWorldGrid(int width, int height) {
        this.width = width;
        this.height = height;
        this.grid = new EnvironmentTile[width][height];
        for (int x = 0; x < width; x++)
            for (int y = 0; y < height; y++)
                grid[x][y] = new EnvironmentTile();
        this.authority = new TileAuthority(this::getTile);
    }

    @Override
    public EnvironmentTile getTile(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) return null;
        return grid[x][y];
    }

    /** Для bulk-систем (LightSystem, SoilSystem). */
    public EnvironmentTile[][] grid() { return grid; }

    @Override public int getWidth()  { return width; }
    @Override public int getHeight() { return height; }
    @Override public TileAuthority authority() { return authority; }
    @Override public WaterCycle waterCycle() { return waterCycle; }
    @Override public int soilFloor() { return -1; }   // в тестовом мире границы нет
    @Override public int plantZoneMinX() { return plantZoneMinX; }
}
