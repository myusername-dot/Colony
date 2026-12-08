package io.github.colony.organism.genome;

import io.github.colony.annotation.Tracked;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Структурная хромосома: правила L-system + мутируемые гены структуры.
 * <p>
 * Мутируемые гены контролируют <b>как</b> мутирует правило:
 * веса символов, вероятность скобок, «жадность» скобок.
 * Лежат здесь (а не в EpigeneticChromosome), потому что это структурные
 * параметры — они эволюционируют вместе с правилами.
 */
public class StructuralChromosome {

    public final Map<Character, String> aerialRules = new HashMap<>();
    public final Map<Character, String> subterraneanRules = new HashMap<>();

    // ================= MUTATING =================

    // @formatter:off

    /**
     * Текущая вероятность структурной мутации (эволюционирует).
     * Инициализируется базовым значением из {@link MutationConfig}.
     * Ролл {@link #mutate} использует значение РОДИТЕЛЯ ({@code this}),
     * а сдвиг — записывается в {@code target} (потомка).
     */
    @Tracked public float structuralMutationChance = MutationConfig.STRUCTURAL_MUTATION_CHANCE;

    /** Вес F при выборе цели замены/удаления и при вставке. */
    @Tracked public float weightF = 7f;
    /** Вес символа X. Историческое имя: до удаления SUB-правил X был первым SUB. */
    @Tracked public float weightSUB = 3f;
    /** Вес L. */
    @Tracked public float weightL = 7f;
    /** Вес +/- (категория, символы равновероятны внутри). */
    @Tracked public float weightPM = 5f;

    /** Вероятность «остановиться» на каждом ориентире при росте скобки. */
    @Tracked public float bracketSizeDecay = 0.5f;

    /** Доля INSERT/DELETE, приходящаяся на скобки (а не на символы). */
    @Tracked public float bracketMutationChance = 0.3f;
    // @formatter:on

    public StructuralChromosome copy() {
        StructuralChromosome c = new StructuralChromosome();
        c.aerialRules.putAll(this.aerialRules);
        c.subterraneanRules.putAll(this.subterraneanRules);
        c.weightF = this.weightF;
        c.weightSUB = this.weightSUB;
        c.weightL = this.weightL;
        c.weightPM = this.weightPM;
        c.bracketSizeDecay = this.bracketSizeDecay;
        c.bracketMutationChance = this.bracketMutationChance;
        c.structuralMutationChance = this.structuralMutationChance;
        return c;
    }

    // ================= MUTATION =================

    /**
     * Результат одного события структурной мутации.
     * Ровно одно из полей {@code ruleResult} / {@code geneName} != null,
     * если {@code mutated == true}.
     */
    public static class Outcome {
        public final boolean mutated;
        /** Не null, если мутировало правило. */
        public final RuleMutator.MutationResult ruleResult;
        /** Не null, если мутировал ген (имя поля). */
        public final String geneName;
        public final float oldGeneValue;
        public final float newGeneValue;

        private Outcome(boolean mutated, RuleMutator.MutationResult ruleResult,
                        String geneName, float oldGeneValue, float newGeneValue) {
            this.mutated = mutated;
            this.ruleResult = ruleResult;
            this.geneName = geneName;
            this.oldGeneValue = oldGeneValue;
            this.newGeneValue = newGeneValue;
        }

        static Outcome none() {
            return new Outcome(false, null, null, 0f, 0f);
        }
        static Outcome rule(RuleMutator.MutationResult r) {
            return new Outcome(true, r, null, 0f, 0f);
        }
        static Outcome gene(String name, float oldV, float newV) {
            return new Outcome(true, null, name, oldV, newV);
        }
    }

    /**
     * Применить структурную мутацию к {@code target} (на месте).
     *
     * С вероятностью {@code this.structuralMutationChance} (ген, мутируемый):
     * - 75% — мутируем правило (используя гены {@code this}, т.е. родителя);
     * - 25% — мутируем один случайный ген в {@code target}.
     *
     * Порог 0.25 — FIXME: возможно, ген должен мутировать ТОЛЬКО вместе с правилом.
     *
     * Логирование rule-мутаций — снаружи (в {@code Genome.mutate}).
     *
     * @return результат; {@code Outcome.none()} если мутации не было
     *         или она оказалась нейтральной
     */
    public Outcome mutate(StructuralChromosome target, Random rnd) {
        if (rnd.nextFloat() >= structuralMutationChance) {
            return Outcome.none();
        }

        if (rnd.nextFloat() >= 0.25f) {
            return mutateRule(target, rnd);
        }
        return mutateOneGene(target, rnd);
    }

    private Outcome mutateRule(StructuralChromosome target, Random rnd) {
        boolean isRoot = rnd.nextBoolean();
        Map<Character, String> rules = isRoot ? target.subterraneanRules : target.aerialRules;
        // X — единственный отложенный побег: всегда присутствует в генах
        // и мутирует как обычное правило.
        String before = rules.get('X');
        if (before == null) return Outcome.none();

        RuleMutator.MutationResult result = RuleMutator.mutate(before, this, rnd, isRoot);
        if (result == null) return Outcome.none();

        rules.put('X', result.after);
        return Outcome.rule(result);
    }

    private Outcome mutateOneGene(StructuralChromosome target, Random rnd) {
        int choice = rnd.nextInt(MutationConfig.STRUCTURAL_MUTATION_CHANCE_SPREAD > 0f ? 7 : 6);
        String name;
        float oldValue, newValue;
        switch (choice) {
            case 0:
                name = "weightF"; oldValue = target.weightF;
                newValue = GeneRanges.WEIGHT_F.mutateFloat(oldValue, 1f, rnd);
                target.weightF = newValue; break;
            case 1:
                name = "weightSUB"; oldValue = target.weightSUB;
                newValue = GeneRanges.WEIGHT_SUB.mutateFloat(oldValue, 1f, rnd);
                target.weightSUB = newValue; break;
            case 2:
                name = "weightL"; oldValue = target.weightL;
                newValue = GeneRanges.WEIGHT_L.mutateFloat(oldValue, 1f, rnd);
                target.weightL = newValue; break;
            case 3:
                name = "weightPM"; oldValue = target.weightPM;
                newValue = GeneRanges.WEIGHT_PM.mutateFloat(oldValue, 1f, rnd);
                target.weightPM = newValue; break;
            case 4:
                name = "bracketSizeDecay"; oldValue = target.bracketSizeDecay;
                newValue = GeneRanges.BRACKET_SIZE_DECAY.mutateFloat(oldValue, 0.1f, rnd);
                target.bracketSizeDecay = newValue; break;
            case 5:
                name = "bracketMutationChance"; oldValue = target.bracketMutationChance;
                newValue = GeneRanges.BRACKET_MUTATION_CHANCE.mutateFloat(oldValue, 0.1f, rnd);
                target.bracketMutationChance = newValue; break;
            default:
                name = "structuralMutationChance";
                oldValue = target.structuralMutationChance;

                // Дельта — четверть ширины диапазона: при текущих
                // base=0.3 / spread=0.3 это 0.045 (как было раньше:
                // base * spread * 0.5), но теперь не дублирует константы.
                float spread = GeneRanges.STRUCTURAL_MUTATION_CHANCE.max
                    - GeneRanges.STRUCTURAL_MUTATION_CHANCE.min;
                float delta = spread * 0.25f;
                newValue = GeneRanges.STRUCTURAL_MUTATION_CHANCE.mutateFloat(oldValue, delta, rnd);
                target.structuralMutationChance = newValue;
                break;
        }
        if (newValue == oldValue) return Outcome.none();
        return Outcome.gene(name, oldValue, newValue);
    }
}
