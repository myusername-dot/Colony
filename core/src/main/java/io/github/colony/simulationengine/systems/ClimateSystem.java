package io.github.colony.simulationengine.systems;

import io.github.colony.environment.WorldSettings;

import java.util.Random;

/**
 * Система климата: приливы, сезоны, дождь.
 *
 * Отвечает только за глобальные погодные условия.
 * НЕ трогает тайлы (это SoilSystem).
 * НЕ трогает деревья (это TreeManager).
 *
 * Поля и константы вынесены из SimulationEngine.
 */
public class ClimateSystem {

    private final WorldSettings settings;

    private final Random rnd;

    private int globalWeatherTimer = 0;

    public ClimateSystem(WorldSettings settings, Random rnd) {
        this.settings = settings;
        this.rnd = rnd;
    }

    /**
     * Один тик климата: приливы, сезоны, дождь.
     * Вызывается в начале SimulationEngine.updateStep().
     */
    public void update() {
        updateTides();
        updateSeasons();
        updateRain();
    }

    // ================= ПРИЛИВЫ =================

    /**
     * Приливы убраны: уровень воды статичен.
     * <p>
     * В замкнутой модели воды качание уровня создавало/уничтожало воду
     * (при затоплении тайл насыщался до 1.0, при отливе влага возвращалась
     * не в тот резервуар). Если понадобится визуальное качание — это должен
     * быть render-only сдвиг, без изменения массы.
     */
    private void updateTides() {
        // no-op: уровень воды определяется массой резервуаров, а не приливами
    }

    // ================= СЕЗОНЫ =================

    private void updateSeasons() {
        int season = Math.max(1, settings.seasonDurationTicks);
        globalWeatherTimer++;
        if (globalWeatherTimer < season) {
            settings.isWetSeason = false;
            settings.isDrought = false;
        } else if (globalWeatherTimer < season * 2) {
            settings.isWetSeason = true;
            settings.isDrought = false;
        } else if (globalWeatherTimer < season * 3) {
            settings.isWetSeason = false;
            settings.isDrought = true;
        } else {
            globalWeatherTimer = 0;
        }
    }

    // ================= ДОЖДЬ =================

    private void updateRain() {
        if (settings.rainRemainingTicks > 0) {
            settings.rainRemainingTicks--;
            if (settings.rainRemainingTicks <= 0) {
                settings.rainIntensity = 0f;
            }
        } else {
            if (rnd.nextFloat() < settings.getRainChance()) {
                settings.rainIntensity = 0.5f + rnd.nextFloat() * 0.5f;  // 0.5..1.0
                settings.rainRemainingTicks = 1 + rnd.nextInt(5);        // 1..5 тиков
            }
        }
    }
}
