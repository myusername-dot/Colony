package io.github.colony.environment;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Дно океанского бассейна: ниже него вода не отдаётся, иначе уровень
 * упирается в {@code OCEAN_LEVEL_MIN}, а масса продолжает падать — и уровень
 * перестаёт соответствовать тому, сколько воды реально в мире.
 */
class WaterCycleTest {

    @Test
    void takeOcean_stopsAtFloor() {
        WaterCycle cycle = new WaterCycle(0f, 1000f, 10000f);
        cycle.setOceanFloor(400f);

        assertThat(cycle.takeOcean(5000f)).isEqualTo(600f);
        assertThat(cycle.ocean()).isEqualTo(400f);
        assertThat(cycle.takeOcean(1f)).isZero();
        assertThat(cycle.ocean()).isEqualTo(400f);
    }

    @Test
    void evaporateOcean_stopsAtFloor() {
        WaterCycle cycle = new WaterCycle(50f, 500f, 10000f);
        cycle.setOceanFloor(400f);

        assertThat(cycle.evaporateOcean(500f)).isEqualTo(100f);
        assertThat(cycle.ocean()).isEqualTo(400f);
        assertThat(cycle.tank()).isEqualTo(150f);
        assertThat(cycle.evaporateOcean(1f)).isZero();
    }

    @Test
    void setOcean_neverGoesBelowFloor() {
        WaterCycle cycle = new WaterCycle(0f, 1000f, 10000f);
        cycle.setOceanFloor(400f);

        cycle.setOcean(100f);

        assertThat(cycle.ocean()).isEqualTo(400f);
    }

    @Test
    void floorIsZeroByDefault_soSimpleScenariosKeepDraining() {
        WaterCycle cycle = new WaterCycle(0f, 100f, 1000f);

        assertThat(cycle.takeOcean(100f)).isEqualTo(100f);
        assertThat(cycle.ocean()).isZero();
    }
}
