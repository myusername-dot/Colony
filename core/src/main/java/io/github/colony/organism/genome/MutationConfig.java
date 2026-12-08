package io.github.colony.organism.genome;

/**
 * Глобальные настройки механизма мутаций.
 *
 * Эпигенетика:
 *  - ORGANISM_MUTATION_CHANCE — шанс, что организм мутирует эпигенетически;
 *  - FIELDS_PER_MUTATION — сколько полей мутирует внутри эпи-мутанта.
 *
 * Структура (правило L-system и его гены):
 *  - STRUCTURAL_MUTATION_CHANCE — независимый шанс структурной мутации;
 *    внутри неё 75% приходится на правило и 25% — на один ген
 *    (см. {@link StructuralChromosome#mutate}).
 */
public final class MutationConfig {

    public static final float ORGANISM_MUTATION_CHANCE = 0.4f;
    public static final int FIELDS_PER_MUTATION = 2;

    /** Независимый шанс структурной мутации (правило 75% / ген 25%). */
    public static final float STRUCTURAL_MUTATION_CHANCE = 0.3f;

    /**
     * Разброс для мутации {@link StructuralChromosome#structuralMutationChance}:
     * текущее значение остаётся в пределах [base × (1-spread), base × (1+spread)].
     * При base=0.3 и spread=0.3 диапазон будет [0.21, 0.39].
     */
    public static final float STRUCTURAL_MUTATION_CHANCE_SPREAD = 0.3f;

    private MutationConfig() {}
}
