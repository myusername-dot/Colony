package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Стресс как «давление по ресурсам»: доминирует худший ресурс, сила
 * сглаживается, продуктивность падает плавно.
 */
class TreeStressTest {

    private static TestWorld world() {
        return new TestWorld(new int[]{5, 5});
    }

    @Test
    void lowEnergy_isEnergyStress() {
        TestWorld tw = world();
        tw.tree.pool.energy = 0f;
        tw.tree.pool.water = 1000f;

        tw.tree.metabolism.updateStress();

        assertThat(tw.tree.metabolism.getCurrentStress()).isEqualTo(Tree.StressType.ENERGY);
        assertThat(tw.tree.metabolism.getStressSeverity()).isGreaterThan(0f);
    }

    @Test
    void lowWater_isWaterStress() {
        TestWorld tw = world();
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 0f;

        tw.tree.metabolism.updateStress();

        assertThat(tw.tree.metabolism.getCurrentStress()).isEqualTo(Tree.StressType.WATER);
    }

    @Test
    void bothResourcesLow_energyWins() {
        TestWorld tw = world();
        tw.tree.pool.energy = 0f;
        tw.tree.pool.water = 0f;

        tw.tree.metabolism.updateStress();

        // давления равны (оба 1.0) — побеждает энергия как первый в списке
        assertThat(tw.tree.metabolism.getCurrentStress()).isEqualTo(Tree.StressType.ENERGY);
    }

    @Test
    void noStress_severityZeroAndVigorOne() {
        TestWorld tw = world();
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 1000f;

        for (int i = 0; i < 20; i++) tw.tree.metabolism.updateStress();

        assertThat(tw.tree.metabolism.getCurrentStress()).isEqualTo(Tree.StressType.NONE);
        assertThat(tw.tree.metabolism.getStressSeverity()).isZero();
        assertThat(tw.tree.metabolism.vigor()).isEqualTo(1f);
    }

    @Test
    void severitySmoothsAndVigorFallsToWiltFactor() {
        TestWorld tw = world();
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 0f;

        tw.tree.metabolism.updateStress();
        float first = tw.tree.metabolism.getStressSeverity();
        assertThat(first).isGreaterThan(0f).isLessThan(1f);   // за один тик не прыгает

        for (int i = 0; i < 100; i++) tw.tree.metabolism.updateStress();

        assertThat(tw.tree.metabolism.getStressSeverity()).isCloseTo(1f, within(0.01f));
        assertThat(tw.tree.metabolism.vigor())
            .isCloseTo(tw.genome.epigenetics.waterStressWiltFactor, within(0.01f));
    }

    /**
     * Смена доминирующего стресса не должна распрямлять листья за один тик:
     * условие current != WATER даёт цель 1, но выход сглажен.
     */
    @Test
    void vigor_changesSmoothlyAcrossStressTypeSwitch() {
        TestWorld tw = world();
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 0f;
        for (int i = 0; i < 100; i++) tw.tree.metabolism.updateStress();
        float wilted = tw.tree.metabolism.vigor();
        assertThat(wilted)
            .isCloseTo(tw.genome.epigenetics.waterStressWiltFactor, within(0.01f));

        // Вода вернулась, но теперь доминирует энергия (current = ENERGY)
        tw.tree.pool.water = 1000f;
        tw.tree.pool.energy = 0f;
        tw.tree.metabolism.updateStress();

        float afterOneTick = tw.tree.metabolism.vigor();
        assertThat(afterOneTick)
            .as("за один тик лист не должен распрямиться полностью")
            .isGreaterThan(wilted)
            .isLessThan(0.9f);

        for (int i = 0; i < 100; i++) tw.tree.metabolism.updateStress();
        assertThat(tw.tree.metabolism.vigor()).isCloseTo(1f, within(0.01f));
    }

    @Test
    void afterStressRemoved_vigorRecovers() {
        TestWorld tw = world();
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 0f;
        for (int i = 0; i < 100; i++) tw.tree.metabolism.updateStress();

        tw.tree.pool.water = 1000f;
        for (int i = 0; i < 100; i++) tw.tree.metabolism.updateStress();

        // сглаживание экспоненциальное — «почти ноль», а не ровно ноль
        assertThat(tw.tree.metabolism.getStressSeverity()).isLessThan(0.001f);
        assertThat(tw.tree.metabolism.vigor()).isCloseTo(1f, within(0.001f));
    }
}
