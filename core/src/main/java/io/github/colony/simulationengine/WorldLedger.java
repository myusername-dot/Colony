package io.github.colony.simulationengine;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.tree.Fruit;
import io.github.colony.organism.tree.Leaf;
import io.github.colony.organism.tree.Seed;
import io.github.colony.organism.tree.Tree;

/**
 * Снимок мирового баланса ресурсов: сколько воды и минералов где лежит.
 * <p>
 * Нужен, чтобы глазами проверять замкнутость: {@link #totalWater} и
 * {@link #totalMinerals} должны оставаться постоянными (энергия — исключение,
 * её даёт солнце).
 * <p>
 * Вода растений пересчитывается в единицы среды через
 * {@code genome.epigenetics.waterUnitScale} — иначе сумма «поедет» на курсе.
 * Подводная почва считается границей и в баланс не входит.
 */
public final class WorldLedger {

    /** Вода в активной почве (единицы среды). */
    public final float soilWater;
    /** Вода в дождевом баке (атмосфера). */
    public final float tankWater;
    /** Вода в океане. */
    public final float oceanWater;
    /** Вода в растениях, пересчитанная в единицы среды. */
    public final float plantWater;
    /** Вся вода мира. */
    public final float totalWater;

    /** Минералы в активной почве. */
    public final float soilMinerals;
    /** Минералы в растениях (пул + тело + листья + плоды) и в семенах. */
    public final float plantMinerals;
    /** Все минералы мира. */
    public final float totalMinerals;

    private WorldLedger(float soilWater, float tankWater, float oceanWater, float plantWater,
                        float soilMinerals, float plantMinerals) {
        this.soilWater = soilWater;
        this.tankWater = tankWater;
        this.oceanWater = oceanWater;
        this.plantWater = plantWater;
        this.totalWater = soilWater + tankWater + oceanWater + plantWater;
        this.soilMinerals = soilMinerals;
        this.plantMinerals = plantMinerals;
        this.totalMinerals = soilMinerals + plantMinerals;
    }

    /** Снять текущий баланс с симуляции. */
    public static WorldLedger snapshot(SimulationEngine engine) {
        // Суммируем в double: 15 000 float-слагаемых дают заметную
        // систематическую ошибку, из-за которой «плывёт» итог
        double soilWater = 0d;
        double soilMinerals = 0d;
        int waterTable = engine.soilFloor();

        for (int x = 0; x < engine.getWidth(); x++) {
            for (int y = 0; y < engine.getHeight(); y++) {
                EnvironmentTile tile = engine.getTile(x, y);
                if (!tile.isSoil) continue;
                // Вода: подводная почва — граница (насыщена, вне баланса)
                if (y > waterTable) soilWater += tile.water;
                // Минералы: подводная почва не участвует в обмене, но и не
                // теряется — семя может упасть на дно, и его вклад надо видеть
                soilMinerals += tile.availableMinerals;
            }
        }

        double plantWater = 0d;
        double plantMinerals = 0d;
        for (Tree tree : engine.getTrees()) {
            float scale = tree.genome.epigenetics.waterUnitScale;
            plantWater += tree.pool.water / scale;
            plantMinerals += tree.pool.minerals + tree.bodyMinerals + tree.wasteMinerals;
            for (Leaf leaf : tree.leaves) plantMinerals += leaf.mineralContent;
            for (Fruit fruit : tree.fruits) {
                plantWater += fruit.storedWater / scale;
                plantMinerals += fruit.storedMinerals;
            }
        }
        for (Seed seed : engine.getSeeds()) {
            plantWater += seed.pool.water / seed.genome.epigenetics.waterUnitScale;
            plantMinerals += seed.pool.minerals;
        }

        return new WorldLedger((float) soilWater, engine.waterCycle().tank(),
            engine.waterCycle().ocean(), (float) plantWater,
            (float) soilMinerals, (float) plantMinerals);
    }

    /** Человекочитаемая сводка для HUD. */
    public String format() {
        return String.format(java.util.Locale.ROOT,
            "water  soil %.0f + tank %.0f + ocean %.0f + plants %.0f = %.0f%n"
                + "miner. soil %.0f + plants %.0f = %.0f",
            soilWater, tankWater, oceanWater, plantWater, totalWater,
            soilMinerals, plantMinerals, totalMinerals);
    }

    /** Та же сводка, но по строкам — удобнее рисовать в HUD. */
    public String[] lines() {
        return new String[]{
            String.format(java.util.Locale.ROOT, "Total water:    %.1f", totalWater),
            String.format(java.util.Locale.ROOT,
                "  soil %.0f | tank %.0f | ocean %.0f | plants %.0f",
                soilWater, tankWater, oceanWater, plantWater),
            String.format(java.util.Locale.ROOT, "Total minerals: %.1f", totalMinerals),
            String.format(java.util.Locale.ROOT, "  soil %.0f | plants %.0f",
                soilMinerals, plantMinerals)
        };
    }

    @Override
    public String toString() {
        return "WorldLedger{water=" + totalWater + ", minerals=" + totalMinerals + '}';
    }
}
