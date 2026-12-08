package io.github.colony.simulationengine.systems;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.tree.Tree;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class LightSystemTest {

    private static final int W = WorldSettings.WORLD_WIDTH;
    private static final int H = WorldSettings.WORLD_HEIGHT;

    private EnvironmentTile[][] emptyGrid() {
        EnvironmentTile[][] grid = new EnvironmentTile[W][H];
        for (int x = 0; x < W; x++) {
            for (int y = 0; y < H; y++) {
                grid[x][y] = new EnvironmentTile();
            }
        }
        return grid;
    }

    // ================= naturalShading =================

    @Test
    void naturalShading_airIsFullLight() {
        EnvironmentTile[][] grid = emptyGrid();
        List<Tree> trees = new ArrayList<>();
        WorldSettings s = new WorldSettings();
        LightSystem light = new LightSystem(grid, trees, s);

        light.update();

        // Воздух без воды — 1.0
        assertThat(grid[0][0].availableLight).isEqualTo(1.0f);
        assertThat(grid[W - 1][H - 1].availableLight).isEqualTo(1.0f);
    }

    @Test
    void naturalShading_waterAbsorbsLight() {
        EnvironmentTile[][] grid = emptyGrid();
        // Столбец 0: y=100..99 — вода, ниже — воздух
        grid[0][100].hasWater = true;
        grid[0][99].hasWater = true;

        List<Tree> trees = new ArrayList<>();
        WorldSettings s = new WorldSettings();
        LightSystem light = new LightSystem(grid, trees, s);

        light.update();

        // Свет в воде: 1.0 - 0.04 = 0.96, потом 0.92
        assertThat(grid[0][100].availableLight).isCloseTo(0.96f, within(0.01f));
        assertThat(grid[0][99].availableLight).isCloseTo(0.92f, within(0.01f));
    }

    @Test
    void naturalShading_soilBlocksLight() {
        EnvironmentTile[][] grid = emptyGrid();
        // Столбец 0: y=50 — почва, ниже — тоже (не важно)
        grid[0][50].isSoil = true;

        List<Tree> trees = new ArrayList<>();
        WorldSettings s = new WorldSettings();
        LightSystem light = new LightSystem(grid, trees, s);

        light.update();

        // В почве и ниже — 0
        assertThat(grid[0][50].availableLight).isEqualTo(0f);
        assertThat(grid[0][40].availableLight).isEqualTo(0f);
    }

    // ================= biologicalShading =================

    @Test
    void biologicalShading_noTrees_noChange() {
        EnvironmentTile[][] grid = emptyGrid();
        List<Tree> trees = new ArrayList<>();
        WorldSettings s = new WorldSettings();
        LightSystem light = new LightSystem(grid, trees, s);

        light.update();

        // Пустые деревья — только naturalShading, никаких теней
        assertThat(grid[5][5].availableLight).isEqualTo(1.0f);
    }
}
