package io.github.colony.simulationengine.systems;

import io.github.colony.environment.WorldSettings;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class ClimateSystemTest {

    private WorldSettings newSettings() {
        WorldSettings s = new WorldSettings();
        s.currentWaterHeight = 60;
        s.rainIntensity = 0f;
        s.rainRemainingTicks = 0;
        s.isWetSeason = false;
        s.isDrought = false;
        return s;
    }

    // ================= СЕЗОНЫ =================

    @Test
    void updateSeasons_normalThenWetThenDrought() {
        WorldSettings s = newSettings();
        ClimateSystem climate = new ClimateSystem(s, new Random(42L));

        // 149 тиков — normal
        for (int i = 0; i < 149; i++) climate.update();
        assertThat(s.isWetSeason).isFalse();
        assertThat(s.isDrought).isFalse();

        // 150-й → wet
        climate.update();
        assertThat(s.isWetSeason).isTrue();
        assertThat(s.isDrought).isFalse();

        // +150 → drought
        for (int i = 0; i < 150; i++) climate.update();
        assertThat(s.isWetSeason).isFalse();
        assertThat(s.isDrought).isTrue();

        // +150 → сброс таймера (флаги остаются drought на этом тике)
        for (int i = 0; i < 150; i++) climate.update();
        assertThat(s.isDrought).isTrue();  // ← ещё drought

        // +1 → normal (globalWeatherTimer = 1)
        climate.update();
        assertThat(s.isWetSeason).isFalse();
        assertThat(s.isDrought).isFalse();
    }

    @Test
    void seasonLength_isDynamic() {
        WorldSettings s = newSettings();
        s.seasonDurationTicks = 5;
        ClimateSystem climate = new ClimateSystem(s, new Random(42L));

        for (int i = 0; i < 5; i++) climate.update();

        assertThat(s.isWetSeason)
            .as("новая длина сезона должна применяться без пересоздания климата")
            .isTrue();
    }

    @Test
    void rainChances_areDynamicAndClamped() {
        WorldSettings s = newSettings();
        s.rainChanceNormal = 0.25f;
        s.rainChanceWet = 0.75f;
        s.rainChanceDrought = 0.05f;

        assertThat(s.getRainChance()).isEqualTo(0.25f);
        s.isWetSeason = true;
        assertThat(s.getRainChance()).isEqualTo(0.75f);
        s.isWetSeason = false;
        s.isDrought = true;
        assertThat(s.getRainChance()).isEqualTo(0.05f);

        s.rainChanceDrought = 5f;
        assertThat(s.getRainChance()).isEqualTo(1f);
    }

    // ================= ПРИЛИВЫ =================

    // Приливы убраны: уровень воды статичен (иначе замкнутый баланс воды невозможен)

    // ================= ДОЖДЬ =================

    @Test
    void updateRain_rainStopsAfterTicks() {
        WorldSettings s = newSettings();
        s.rainIntensity = 1f;
        s.rainRemainingTicks = 3;
        ClimateSystem climate = new ClimateSystem(s, new Random(42L));

        climate.update(); // 3 → 2
        assertThat(s.rainRemainingTicks).isEqualTo(2);
        assertThat(s.rainIntensity).isEqualTo(1f);

        climate.update(); // 2 → 1
        climate.update(); // 1 → 0, intensity = 0
        assertThat(s.rainRemainingTicks).isEqualTo(0);
        assertThat(s.rainIntensity).isEqualTo(0f);
    }
}
