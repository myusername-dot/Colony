package io.github.colony.annotation;

import java.lang.annotation.*;

/**
 * Помечает поле, значение которого попадает в CSV-аналитику
 * (см. {@link io.github.colony.simulationengine.analytics.AnalyticsLogger}).
 * <p>
 * Читается через рефлексию — только при старте симуляции, не в тике.
 * <p>
 * Применимо <b>только</b> к:
 * <ul>
 *   <li>не {@code static}, не {@code final};</li>
 *   <li>типа {@code float} или {@code int}.</li>
 * </ul>
 * Соблюдение проверяется {@code TrackedFieldsTest} в двух направлениях:
 * <ol>
 *   <li>любое мутируемое float/int-поле в
 *       {@link io.github.colony.organism.genome.EpigeneticChromosome} /
 *       {@link io.github.colony.organism.genome.StructuralChromosome}
 *       обязано быть {@code @Tracked} (иначе молча выпадет из CSV);</li>
 *   <li>каждое {@code @Tracked}-поле обязано быть валидным
 *       (иначе аналитика его проигнорирует).</li>
 * </ol>
 * <p>
 * Правило: если поле мутируемое (не {@code final}) — оно должно попадать
 * в аналитику. Если нет — сделай его {@code final}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
@Documented
public @interface Tracked {}
