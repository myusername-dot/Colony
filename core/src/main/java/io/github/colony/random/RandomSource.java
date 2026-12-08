package io.github.colony.random;

import java.util.Random;

/**
 * Единственный источник случайности для симуляции.
 * <p>
 * Три потока:
 * - world    — климат, рост, мерцание, выбор BUD'ов и т.п.;
 * - genetics — мутации генома (Genome.mutate);
 * - terrain  — генерация рельефа на старте.
 * <p>
 * Разделение гарантирует, что количество/момент мутаций не сдвигает
 * поведение мира (и наоборот), — это важно для воспроизводимости
 * и для аналитики (AnalyticsLogger). Рельеф тоже отдельный: иначе
 * генерация холмов сдвигала бы поток world и все прежние прогоны
 * с тем же seed становились бы несравнимыми.
 * <p>
 * Создаётся один раз в SimulationEngine и инжектится в системы/деревья.
 * НЕ синглтон: каждый SimulationEngine имеет свой экземпляр.
 */
public final class RandomSource {

    public final Random world;
    public final Random genetics;
    /** Генерация рельефа: отдельный поток, чтобы не трогать world. */
    public final Random terrain;

    /**
     * Продакшн-конструктор: три потока из одного seed.
     */
    public RandomSource(long seed) {
        this.world = new Random(seed);
        this.genetics = new Random(seed ^ 0x9E3779B97F4A7C15L);
        this.terrain = new Random(seed ^ 0xD1B54A32D192ED03L);
    }

    /**
     * Тестовый конструктор: полный контроль над world/genetics.
     * Рельеф фиксирован — тестовые миры задают его сами.
     */
    public RandomSource(Random world, Random genetics) {
        this.world = world;
        this.genetics = genetics;
        this.terrain = new Random(0L);
    }

    /**
     * Удобно для тестов, где нужен только один поток.
     */
    public static RandomSource single(Random rnd) {
        return new RandomSource(rnd, rnd);
    }
}
