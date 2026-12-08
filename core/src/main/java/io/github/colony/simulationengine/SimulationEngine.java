package io.github.colony.simulationengine;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.SoilHorizon;
import io.github.colony.environment.TileAuthority;
import io.github.colony.environment.OceanLevel;
import io.github.colony.environment.WaterCycle;
import io.github.colony.environment.WorldGrid;
import io.github.colony.environment.WorldSettings;
import io.github.colony.environment.WorldTerrain;
import io.github.colony.organism.genome.Genome;
import io.github.colony.organism.tree.ResourcePool;
import io.github.colony.organism.tree.Seed;
import io.github.colony.organism.tree.Tree;
import io.github.colony.organism.tree.TreeNode;
import io.github.colony.random.RandomSource;
import io.github.colony.simulationengine.analytics.AnalyticsLogger;
import io.github.colony.simulationengine.analytics.StructureMutationLogger;
import io.github.colony.simulationengine.systems.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Движок мира: владеет рельефом, тайлами, деревьями и семенами.
 * <p>
 * Один тик ({@link #updateStep()}):
 * <ol>
 *   <li>климат (сезоны, дождь);</li>
 *   <li>почва (вода, минералы, дождь, сток);</li>
 *   <li>уровень океана по его массе;</li>
 *   <li>свет и затенение;</li>
 *   <li>деревья и семена.</li>
 * </ol>
 * Движок — единственный владелец {@code trees} и {@code seeds}; подсистемы
 * получают их в конструкторе и не создают собственных копий.
 * <p>
 * Рендер сюда не входит: {@code Colony} читает состояние и рисует его
 * через {@code WorldRenderer}.
 */
public class SimulationEngine implements WorldGrid {

    private final WorldSettings settings;
    private OceanLevel oceanLevel;
    private final EnvironmentTile[][] environmentGrid;
    private final ClimateSystem climate;
    private final LightSystem light;
    private final SoilSystem soil;
    private final WaterCycle waterCycle;
    private final SeedManager seedManager;
    private final TreeManager treeManager;

    /** Профиль рельефа: высота поверхности по колонкам. */
    private final WorldTerrain terrain;

    private final TileAuthority tileAuthority;

    /** Левая граница растительной зоны (первая суша правее океана). */
    private int plantZoneMinX;

    private final AnalyticsLogger analyticsLogger;

    private final List<Tree> trees = new ArrayList<>();
    private final List<Seed> seeds = new ArrayList<>();

    /** Живые деревья мира (для HUD и аналитики). */
    public List<Tree> getTrees() {
        return trees;
    }

    /** Семена в банке: падают, ждут, разлагаются (для HUD и аналитики). */
    public List<Seed> getSeeds() {
        return seeds;
    }

    public SimulationEngine(WorldSettings settings, RandomSource rng) {
        this(settings, rng, "analytics");
    }

    public SimulationEngine(WorldSettings settings, RandomSource rng, String outputDir) {
        this.settings = settings;
        this.environmentGrid = new EnvironmentTile[WorldSettings.WORLD_WIDTH][WorldSettings.WORLD_HEIGHT];
        this.tileAuthority = new TileAuthority(this::getTile);
        this.climate = new ClimateSystem(settings, rng.world);
        this.light = new LightSystem(environmentGrid, trees, settings);
        this.waterCycle = new WaterCycle(settings.initialRainTank, 0f, 1f);
        this.soil = new SoilSystem(environmentGrid, settings, waterCycle);
        this.terrain = new WorldTerrain(settings, rng.terrain);
        this.analyticsLogger = new AnalyticsLogger(this, settings, outputDir, 10_000);
        initStaticWorldStructure();

        // Уровень океана теперь следует за его массой: профиль дна известен
        // только после генерации, поэтому связываем их здесь
        this.oceanLevel = new OceanLevel(beachProfile(), WorldSettings.WORLD_HEIGHT,
            settings.oceanUnitPerTile, WorldSettings.OCEAN_LEVEL_MIN, WorldSettings.OCEAN_LEVEL_MAX);
        this.waterCycle.setOceanCapacity(oceanLevel.massFor(WorldSettings.OCEAN_LEVEL_MAX));
        this.waterCycle.setOceanFloor(oceanLevel.massFor(WorldSettings.OCEAN_LEVEL_MIN));
        this.waterCycle.setOcean(initialOceanMass());
        this.plantZoneMinX = computePlantZoneMinX();
        this.soil.setPlantZoneMinX(this.plantZoneMinX);

        this.seedManager = new SeedManager(this, trees, seeds, settings, rng);
        this.treeManager = new TreeManager(this, trees, seedManager, settings, rng);
        spawnTestTree();
    }

    @Override
    public int soilFloor() {
        return settings.soilFloorY();
    }

    @Override
    public int plantZoneMinX() {
        return plantZoneMinX;
    }

    /**
     * Первая суша правее самого правого верхнего тайла океана.
     * <p>
     * Смотрим ряд на уровне воды справа налево: первый не-почвенный тайл —
     * это океан, а растительная зона начинается со следующей колонки.
     * Если океана на этом уровне нет, граница — 0 (весь ряд доступен).
     * <p>
     * {@link WorldTerrain} гарантирует, что вода и суша разделены одной
     * границей (без внутренних водоёмов), поэтому одного x достаточно.
     */
    private int computePlantZoneMinX() {
        int level = settings.currentWaterHeight;
        if (level < 0 || level >= WorldSettings.WORLD_HEIGHT) return 0;
        for (int x = WorldSettings.WORLD_WIDTH - 1; x >= 0; x--) {
            EnvironmentTile tile = environmentGrid[x][level];
            if (tile != null && !tile.isSoil) return x + 1;
        }
        return 0;
    }

    /** Настройки мира (для HUD и отладочных оверлеев). */
    public WorldSettings settings() {
        return settings;
    }

    @Override
    public WaterCycle waterCycle() {
        return waterCycle;
    }

    /** Профиль дна: верхний почвенный тайл каждой колонки. */
    private int[] beachProfile() {
        return terrain.heights();
    }

    /**
     * Стартовая масса океана — середина полосы его уровня, а не нижняя граница.
     * <p>
     * {@code massFor(level)} — это ровно та масса, при которой уровень ещё
     * держится, но малейшее испарение (0.63 за тик) уже выбрасывает его на
     * ступень ниже. Поэтому береговую линию на старте дёргало на ровном месте.
     */
    private float initialOceanMass() {
        int level = Math.max(WorldSettings.OCEAN_LEVEL_MIN,
            Math.min(settings.currentWaterHeight, WorldSettings.OCEAN_LEVEL_MAX));
        float low = oceanLevel.massFor(level);
        float high = oceanLevel.massFor(Math.min(level + 1, WorldSettings.OCEAN_LEVEL_MAX));
        return high > low ? low + (high - low) * 0.5f : low;
    }

    @Override
    public EnvironmentTile getTile(int gridX, int gridY) {
        if (gridX < 0 || gridX >= WorldSettings.WORLD_WIDTH) return null;
        if (gridY < 0 || gridY >= WorldSettings.WORLD_HEIGHT) return null;
        return environmentGrid[gridX][gridY];
    }

    @Override
    public int getWidth() {
        return WorldSettings.WORLD_WIDTH;
    }

    @Override
    public int getHeight() {
        return WorldSettings.WORLD_HEIGHT;
    }

    @Override
    public TileAuthority authority() {
        return tileAuthority;
    }

    private void initStaticWorldStructure() {
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            int currentBeachLine = terrain.heightAt(x);
            for (int y = 0; y < WorldSettings.WORLD_HEIGHT; y++) {
                EnvironmentTile tile = new EnvironmentTile();
                if (y <= currentBeachLine) {
                    tile.isSoil = true;
                    tile.hasWater = false;
                    int depth = currentBeachLine - y;
                    tile.baseDepth = depth;

                    // Горизонт и ёмкости — от глубины поверхности
                    tile.horizon = SoilHorizon.fromDepth(depth);
                    tile.maxWater = tile.horizon.maxWater;
                    soil.updateSoilMaxMinerals(tile);

                    // Стартовые минералы: верх богаче (75/45/13/5 % от ёмкости)
                    tile.availableMinerals = tile.horizon.startFraction * tile.maxMinerals;

                    // Вода: подводная почва — граница (насыщена), сухая — 0.3 ёмкости
                    tile.water = (y <= settings.currentWaterHeight)
                        ? tile.maxWater
                        : 0.3f * tile.maxWater;
                } else {
                    tile.isSoil = false;
                    tile.water = 0f;
                    tile.horizon = null;
                    if (y <= settings.currentWaterHeight) {
                        tile.hasWater = true;
                        tile.availableMinerals = settings.maxOceanMinerals;
                    } else {
                        tile.hasWater = false;
                        tile.availableMinerals = 0.0f;
                    }
                    tile.maxMinerals = settings.maxOceanMinerals;
                }
                environmentGrid[x][y] = tile;
            }
        }
    }

    private void spawnTestTree() {
        int rootX = 139;
        int rootY = -1;
        for (int y = WorldSettings.WORLD_HEIGHT - 1; y >= 0; y--) {
            EnvironmentTile t = environmentGrid[rootX][y];
            if (t.isSoil && !t.hasWater) {
                rootY = y;
                break;
            }
        }
        if (rootY < 0) {
            System.err.println("Не нашёл почву для тестового дерева!");
            return;
        }
        Genome g = Genome.defaultGenome();
        ResourcePool pool = new ResourcePool(150f, 150f, 150f);
        Tree tree = treeManager.spawnTree(rootX, rootY, g, pool);
        if (tree != null) {
            System.out.println("The tree was spawned on " + rootX + ", " + rootY);
        }
    }

    public void updateStep() {
        climate.update();
        // Почва работает с уровнем, выставленным в конце прошлого тика.
        // Порядок важен: насыщение подводной полосы забирает воду из океана,
        // поэтому новый уровень считается уже после этого расхода. Иначе
        // уровень поднимался на массе, которую тут же отбирали обратно, и
        // береговая линия дребезжала 56↔57↔56.
        this.plantZoneMinX = computePlantZoneMinX();
        soil.setPlantZoneMinX(plantZoneMinX);
        soil.update();
        if (oceanLevel != null) {
            settings.currentWaterHeight = nextWaterLevel(waterCycle.ocean());
        }
        this.plantZoneMinX = computePlantZoneMinX();
        soil.setPlantZoneMinX(plantZoneMinX);
        light.update();
        treeManager.update();
        seedManager.update();
    }

    /**
     * Новый уровень океана по его массе. Уровень поднимается только если
     * океан может оплатить затопление новой полосы почвы и всё ещё остаться
     * на выбранном уровне: иначе следующий тик отберёт эту воду, и уровень
     * откатится назад — это и есть дребезг на пороге.
     * <p>
     * Понижение уровня воду не тратит, поэтому применяется сразу.
     */
    private int nextWaterLevel(float oceanMass) {
        int current = settings.currentWaterHeight;
        int target = oceanLevel.levelFor(oceanMass);
        if (target <= current) return target;

        float fillCost = soil.floodCost(current, target);
        while (target > current) {
            if (oceanMass - fillCost >= oceanLevel.massFor(target)) break;
            target--;
            fillCost = soil.floodCost(current, target);
        }
        return target;
    }

    public EnvironmentTile[][] getEnvGrid() {
        return environmentGrid;
    }

    public void maybeLogAnalytics(long totalTicks) {
        analyticsLogger.maybeLog(totalTicks);
    }

    // ===== ПУБЛИЧНЫЙ МЕТОД ДЛЯ СПАВНА СЕМЕНИ (для теста) =====
    public void spawnTestSeed() {
        if (trees.isEmpty()) return;
        Tree parent = trees.get(0);
        TreeNode root = parent.root;
        Seed seed = new Seed(root.gridX + 0.5f, root.gridY + 5 + 0.5f, parent.genome.copy(), parent);
        seedManager.addSeed(seed);
    }

    // в конце класса
    public void dispose() {
        StructureMutationLogger.close();
    }
}


