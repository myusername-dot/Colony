package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldGrid;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.genome.Genome;

/**
 * Семя. Живёт в {@code SimulationEngine}, не в дереве.
 * <p>
 * Состояния: {@code FALLING → WAITING → GERMINATED} (семя становится
 * деревом) либо {@code FALLING/WAITING → DECOMPOSING → DEAD}; утонувшее
 * или улетевшее за карту семя сразу становится {@code DEAD}.
 */
public class Seed {

    public enum State {
        FALLING,
        WAITING,
        GERMINATED,
        DECOMPOSING,
        DEAD
    }

    public float x;            // позиция в тайлах (для плавности можно float)
    public float y;
    public final Genome genome;
    public final ResourcePool pool;
    public final Tree parent;  // для статистики
    public State state = State.FALLING;

    public int waitingTicks = 0;
    public int decomposingTicksLeft = 0;
    public static final int DECOMPOSE_TICKS = 50;
    /**
     * Дыхание семени в банке. Было 0.5 %/тик: за типичное ожидание
     * 130–320 тиков терялось 50–80 % запаса, и проросший сеянец уже
     * не мог оплатить даже первый рост. 0.2 %/тик оставляет семени
     * шанс дождаться просвета в пологе.
     */
    public static final float WAITING_LOSS_PER_TICK = 0.002f;

    /** Скорость горизонтального сноса семени (тайлов за тик). */
    private static final float DRIFT_PER_TICK = 0.2f;

    /**
     * Направление сноса, выбранное при создании. Раньше снос всегда шёл
     * «от ствола», поэтому распределение наследовало перекос кроны
     * (семена чаще уходили влево). Теперь направление независимо и
     * симметрично: в среднем ровно половина семян влево, половина вправо.
     */
    private final float driftDirection;

    /** Ресурсы на момент создания — порог жизнеспособности считается от них. */
    private final float startEnergy;
    private final float startWater;
    private final float startMinerals;

    public Seed(float x, float y, Genome genome, Tree parent) {
        this(x, y, genome, parent, ResourcePool.seedStartingPool(genome));
    }

    /**
     * Семя с готовым пулом — так плод передаёт накопленное, не создавая
     * и не уничтожая воду на пересчёте единиц.
     */
    public Seed(float x, float y, Genome genome, Tree parent, ResourcePool pool) {
        this.x = x;
        this.y = y;
        this.genome = genome;
        this.parent = parent;
        this.pool = pool;
        this.startEnergy = pool.energy;
        this.startWater = pool.water;
        this.startMinerals = pool.minerals;
        this.driftDirection = parent == null
            ? 0f
            : (parent.rng.world.nextBoolean() ? 1f : -1f);
    }

    /**
     * @return true, если семя готово превратиться в дерево (герминация).
     */
    public boolean update(WorldGrid world) {
        switch (state) {
            case FALLING:
                updateFalling(world);
                break;
            case WAITING:
                updateWaiting(world);
                break;
            case DECOMPOSING:
                updateDecomposing(world);
                break;
            default:
        }
        return state == State.GERMINATED;
    }

    /**
     * Сносит семя по ветру. Направление фиксируется при создании и
     * симметрично (50/50), поэтому нет систематического «ветра влево».
     * Без сноса все семена падают в корневую площадку родителя, где тайл
     * занят корнем: они ждут сотни тиков и теряют запас.
     */
    private void applyDrift() {
        if (driftDirection == 0f) return;
        x += driftDirection * DRIFT_PER_TICK;
        if (x < 0.5f) x = 0.5f;
        float maxX = WorldSettings.WORLD_WIDTH - 0.5f;
        if (x > maxX) x = maxX;
    }

    private void updateFalling(WorldGrid world) {
        applyDrift();
        int gx = (int) Math.floor(x);
        int gy = (int) Math.floor(y);

        // Проверяем тайл ниже
        int belowY = gy - 1;
        if (belowY < 0 || gx < 0 || gx >= WorldSettings.WORLD_WIDTH) {
            // Упало за пределы карты — ресурсы возвращаем в мир, а не теряем
            releaseToWorld(world);
            state = State.DEAD;
            return;
        }

        EnvironmentTile below = world.getTile(gx, belowY);

        if (below.hasWater) {
            // Утонуло — тоже возвращаем ресурсы в ближайшую почву/бак
            releaseToWorld(world);
            state = State.DEAD;
            return;
        }

        if (below.isSoil) {
            // Приземлилось. На склоне семя могло снести вбок внутрь холма:
            // тогда below — не поверхность, а внутренний тайл. Прижимаем
            // к верхнему почвенному тайлу колонки, иначе семя прорастёт
            // под землёй.
            int surfaceY = columnSurfaceY(world, gx);
            y = Math.max(belowY, surfaceY);
            state = State.WAITING;
            return;
        }

        // Падаем дальше
        y -= 1f;
    }

    /** Верхний почвенный тайл колонки; -1, если почвы нет. */
    private int columnSurfaceY(WorldGrid world, int gx) {
        for (int yy = WorldSettings.WORLD_HEIGHT - 1; yy >= 0; yy--) {
            EnvironmentTile tile = world.getTile(gx, yy);
            if (tile != null && tile.isSoil) return yy;
        }
        return -1;
    }

    private void updateWaiting(WorldGrid world) {
        int gx = (int) Math.floor(x);
        int gy = (int) Math.floor(y);
        if (gx < 0 || gx >= WorldSettings.WORLD_WIDTH || gy < 0 || gy >= WorldSettings.WORLD_HEIGHT) {
            releaseToWorld(world);
            state = State.DEAD;
            return;
        }

        EnvironmentTile tile = world.getTile(gx, gy);

        waitingTicks++;

        // Единственное условие — свободный тайл и выдержанная пауза.
        // Свет проверять не нужно: теневыносливость решается на листе
        // (minLeafLight), а «нет соседей» — слишком грубый запрет: он
        // блокировал целые корневые площадки и заставлял семена ждать
        // сотни тиков, теряя запас.
        if (tile.getOccupantNode() == null
            && waitingTicks >= genome.epigenetics.seedMinWaitingTicks) {
            state = State.GERMINATED;
            return;
        }

        // Тайл занят, света недостаточно или есть соседи — тратим ресурсы
        pool.energy -= pool.energy * WAITING_LOSS_PER_TICK;
        // Семя тратит ресурсы, ожидая: вода уходит в бак, минералы — в почву
        // под ним (баланс замкнут, ресурсы не исчезают)
        float waterLoss = pool.water * WAITING_LOSS_PER_TICK;
        float mineralLoss = pool.minerals * WAITING_LOSS_PER_TICK;
        pool.water -= waterLoss;
        pool.minerals -= mineralLoss;
        if (waterLoss > 0f) world.waterCycle().evaporate(waterLoss / genome.epigenetics.waterUnitScale);
        if (mineralLoss > 0f) {
            EnvironmentTile under = depositTile(world);
            if (under != null) under.addMinerals(mineralLoss);
        }

        // Порог считается от СОБСТВЕННОГО стартового пула, а не от генов
        // ребёнка: пул собран родителем, и мутация seedCost у потомка
        // не должна «съедать» семя ещё до germination.
        if (pool.isEmpty()
            || pool.energy < startEnergy * 0.2f
            || pool.water < startWater * 0.2f
            || pool.minerals < startMinerals * 0.2f) {
            state = State.DECOMPOSING;
            decomposingTicksLeft = DECOMPOSE_TICKS;
        }
    }

    private void updateDecomposing(WorldGrid world) {
        int ticksLeft = Math.max(1, decomposingTicksLeft);

        // Возвращаем минералы и воду в тайл (1:1 — баланс замкнут).
        // Ёмкость мягкая: излишек не обрезаем, его разнесёт SoilSystem.
        int gx = (int) Math.floor(x);
        int gy = (int) Math.floor(y);
        if (gx >= 0 && gx < WorldSettings.WORLD_WIDTH && gy >= 0 && gy < WorldSettings.WORLD_HEIGHT) {
            EnvironmentTile tile = world.getTile(gx, gy);
            float decomposedMiner = pool.minerals / ticksLeft;
            float decomposedWater = pool.water / ticksLeft;
            pool.minerals -= decomposedMiner;
            pool.water -= decomposedWater;
            decomposedWater = decomposedWater / genome.epigenetics.waterUnitScale;
            tile.addMinerals(decomposedMiner);
            tile.water += decomposedWater;
        }

        if (--decomposingTicksLeft <= 0) {
            state = State.DEAD;
        }
    }

    public void kill() {
        this.state = State.DEAD;
    }

    /**
     * Умереть, вернув ресурсы в мир: вода → дождевой бак, минералы →
     * ближайший почвенный тайл. Нужно для случаев, когда семя не поместилось
     * на тайл, утонуло или ушло за карту — иначе потраченные на него
     * ресурсы исчезают из баланса.
     */
    public void kill(WorldGrid world) {
        if (state == State.DEAD) return;
        releaseToWorld(world);
        state = State.DEAD;
    }

    /** Вернуть ресурсы семени в мир (не теряем то, что было в него вложено). */
    private void releaseToWorld(WorldGrid world) {
        if (pool.water > 0f) {
            world.waterCycle().evaporate(pool.water / genome.epigenetics.waterUnitScale);
            pool.water = 0f;
        }
        if (pool.minerals > 0f) {
            EnvironmentTile tile = depositTile(world);
            if (tile != null) {
                tile.addMinerals(pool.minerals);
                pool.minerals = 0f;
            }
        }
    }

    /** Ближайший почвенный тайл под позицией семени (координаты зажимаются в карту). */
    private EnvironmentTile depositTile(WorldGrid world) {
        int gx = (int) Math.floor(x);
        if (gx < 0) gx = 0;
        if (gx >= WorldSettings.WORLD_WIDTH) gx = WorldSettings.WORLD_WIDTH - 1;

        int gy = (int) Math.floor(y);
        if (gy >= WorldSettings.WORLD_HEIGHT) gy = WorldSettings.WORLD_HEIGHT - 1;

        for (int yy = Math.max(0, gy); yy >= 0; yy--) {
            EnvironmentTile tile = world.getTile(gx, yy);
            if (tile != null && tile.isSoil) return tile;
        }
        for (int yy = 0; yy < WorldSettings.WORLD_HEIGHT; yy++) {
            EnvironmentTile tile = world.getTile(gx, yy);
            if (tile != null && tile.isSoil) return tile;
        }
        return null;
    }

    public boolean isDead() {
        return state == State.DEAD;
    }
}
