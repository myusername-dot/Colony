// src/test/java/io/github/colony/organism/genome/TrackedFieldsTest.java
package io.github.colony.organism.genome;

import io.github.colony.annotation.Tracked;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Мета-тест контракта {@link Tracked}.
 * <p>
 * Ловит два класса регрессий:
 * <ol>
 *   <li><b>Забыл пометить</b> новое мутируемое поле → оно молча выпадет
 *       из CSV {@code AnalyticsLogger}, но никто не заметит;</li>
 *   <li><b>Пометил неправильное</b> поле (static / final / не float-int) →
 *       аналитика его проигнорирует, а разработчик будет думать,
 *       что колонка есть.</li>
 * </ol>
 */
class TrackedFieldsTest {

    private static final Class<?>[] CHROMOSOMES = {
        EpigeneticChromosome.class,
        StructuralChromosome.class
    };

    @Test
    void everyMutatingFloatOrIntField_isTracked() {
        List<String> violations = new ArrayList<>();
        for (Class<?> c : CHROMOSOMES) {
            for (Field f : c.getDeclaredFields()) {
                if (f.isSynthetic()) continue;
                if (Modifier.isStatic(f.getModifiers())) continue;
                if (Modifier.isFinal(f.getModifiers())) continue;
                if (f.getType() != float.class && f.getType() != int.class) continue;
                if (!f.isAnnotationPresent(Tracked.class)) {
                    violations.add(c.getSimpleName() + "." + f.getName());
                }
            }
        }
        assertThat(violations)
            .as("Мутируемые float/int поля обязаны быть @Tracked — иначе они "
                + "молча выпадут из CSV. Если поле НЕ должно попадать в аналитику — "
                + "сделай его final.")
            .isEmpty();
    }

    @Test
    void everyTrackedField_isValid() {
        List<String> violations = new ArrayList<>();
        for (Class<?> c : CHROMOSOMES) {
            for (Field f : c.getDeclaredFields()) {
                if (!f.isAnnotationPresent(Tracked.class)) continue;
                String id = c.getSimpleName() + "." + f.getName();

                if (Modifier.isStatic(f.getModifiers())) {
                    violations.add(id + " — static (аннотация бессмысленна)");
                }
                if (Modifier.isFinal(f.getModifiers())) {
                    violations.add(id + " — final (значение не меняется, нечего логировать)");
                }
                if (f.getType() != float.class && f.getType() != int.class) {
                    violations.add(id + " — тип " + f.getType().getSimpleName()
                        + " (поддерживается только float/int)");
                }
            }
        }
        assertThat(violations)
            .as("@Tracked применим только к non-static, non-final float/int полям")
            .isEmpty();
    }
}
