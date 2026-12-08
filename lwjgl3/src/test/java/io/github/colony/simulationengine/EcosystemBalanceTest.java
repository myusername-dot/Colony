package io.github.colony.simulationengine;

import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.tree.Seed;
import io.github.colony.organism.tree.Tree;
import io.github.colony.random.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Главный тест замкнутости экосистемы — через тот же {@link WorldLedger},
 * который показывает HUD, чтобы цифры на экране и в тесте были одним целым.
 * <p>
 * 1000 тиков полноценной симуляции (климат, почва, деревья, семена), затем
 * всё живое «умирает» и возвращает ресурсы в почву/бак. Сумма до и после
 * должна совпасть.
 * <p>
 * Энергия не проверяется — это единственный ресурс, который берётся от солнца.
 */
class EcosystemBalanceTest {

    @Test
    void resources_areConservedOver1000Ticks() {
        WorldSettings settings = new WorldSettings();
        SimulationEngine engine = new SimulationEngine(
            settings, new RandomSource(42L), "build/test-analytics");

        WorldLedger before = WorldLedger.snapshot(engine);

        for (int i = 0; i < 1000; i++) {
            engine.updateStep();
        }

        // Всё живое возвращаем в почву — так проще считать
        for (Tree tree : new ArrayList<>(engine.getTrees())) {
            tree.dispose();
        }
        for (Seed seed : new ArrayList<>(engine.getSeeds())) {
            seed.kill(engine);
        }

        WorldLedger after = WorldLedger.snapshot(engine);

        assertThat(after.totalWater)
            .as("вода: почва+бак+океан+растения должна вернуться к стартовой")
            .isCloseTo(before.totalWater, within(5f));

        assertThat(after.totalMinerals)
            .as("минералы: почва+растения+семена должны вернуться к стартовой")
            .isCloseTo(before.totalMinerals, within(5f));
    }
}
