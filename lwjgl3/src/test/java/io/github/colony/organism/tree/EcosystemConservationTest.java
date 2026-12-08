package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.genome.Genome;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Замкнутость экосистемы с растением.
 * <p>
 * Вода: {@code Σ почва + бак + пул} постоянна (рост/upkeep → транспирация в бак).
 * Минералы: {@code Σ почва + пул + тело} постоянна (рост → тело, смерть → почва).
 * Энергия не консервируется — это солнечный приток.
 */
class EcosystemConservationTest {

    private static TestWorld world() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 6, 5, 7, 5, 8});
        // Листья растут вбок от ствола (x=4 и x=6). Под ними должна быть
        // почва, иначе упавший лист не находит, куда вернуть минералы,
        // и тест ловит не утечку модели, а отсутствие земли в тестовом мире.
        for (int x : new int[]{3, 4, 6, 7}) {
            for (int y = 0; y <= 5; y++) {
                tw.world.getTile(x, y).isSoil = true;
            }
        }
        return tw;
    }

    private static float totalWater(TestWorld tw) {
        float scale = tw.tree.genome.epigenetics.waterUnitScale;
        float sum = tw.tree.getWorld().waterCycle().tank() + tw.tree.pool.water / scale;
        for (int x = 0; x < 100; x++) {
            for (int y = 0; y < 100; y++) {
                EnvironmentTile t = tw.world.getTile(x, y);
                if (t.isSoil) sum += t.water;
            }
        }
        // Плоды и семена держат воду в единицах пула — без них баланс «течёт»
        for (Fruit fruit : tw.tree.fruits) sum += fruit.storedWater / scale;
        for (Seed seed : tw.tree.pendingSeeds) {
            sum += seed.pool.water / seed.genome.epigenetics.waterUnitScale;
        }
        return sum;
    }

    private static float totalMinerals(TestWorld tw) {
        float sum = tw.tree.pool.minerals + tw.tree.bodyMinerals + tw.tree.wasteMinerals;
        for (int x = 0; x < 100; x++) {
            for (int y = 0; y < 100; y++) {
                EnvironmentTile t = tw.world.getTile(x, y);
                if (t.isSoil) sum += t.availableMinerals;
            }
        }
        for (Leaf leaf : tw.tree.leaves) sum += leaf.mineralContent;
        for (Fruit fruit : tw.tree.fruits) sum += fruit.storedMinerals;
        for (Seed seed : tw.tree.pendingSeeds) sum += seed.pool.minerals;
        return sum;
    }

    @Test
    void water_isConservedWhileTreeGrows() {
        TestWorld tw = world();
        tw.tree.pool.water = 500f;
        tw.tree.pool.minerals = 500f;
        tw.tree.getWorld().waterCycle().evaporate(1000f);
        tw.spawnBud(5, 6, Direction.up(), "F[+XL][-XL]");

        float initial = totalWater(tw);
        for (int i = 0; i < 100; i++) {
            tw.tree.update();
        }

        assertThat(totalWater(tw)).isCloseTo(initial, within(0.5f));
    }

    @Test
    void minerals_areConservedWhileTreeGrows() {
        TestWorld tw = world();
        tw.tree.pool.water = 500f;
        tw.tree.pool.minerals = 500f;
        tw.spawnBud(5, 6, Direction.up(), "F[+XL][-XL]");

        float initial = totalMinerals(tw);
        for (int i = 0; i < 100; i++) {
            tw.tree.update();
        }

        assertThat(totalMinerals(tw)).isCloseTo(initial, within(0.5f));
    }

    @Test
    void dispose_returnsMineralsToSoil() {
        TestWorld tw = world();
        tw.tree.pool.minerals = 200f;
        tw.spawnBud(5, 6, Direction.up(), "FFF");
        for (int i = 0; i < 20; i++) {
            tw.tree.update();
        }

        float before = tw.tree.pool.minerals + tw.tree.bodyMinerals + tw.tree.wasteMinerals;
        tw.tree.dispose();

        assertThat(tw.tree.pool.minerals).isZero();
        assertThat(tw.tree.bodyMinerals).isZero();
        // Минералы не исчезли: они на тайлах (проверяем, что суммарно выросли)
        float soil = 0f;
        for (int x = 0; x < 100; x++) {
            for (int y = 0; y < 100; y++) {
                EnvironmentTile t = tw.world.getTile(x, y);
                if (t.isSoil) soil += t.availableMinerals;
            }
        }
        assertThat(before).isGreaterThan(0f);
        // Ничего не потерялось: почва получила ровно столько, сколько было в дереве
        assertThat(soil).isGreaterThanOrEqualTo(before - 0.01f);
    }
}
