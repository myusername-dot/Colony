package io.github.colony.organism.genome;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

public class GenomeTest {

    @Test
    void genomeCopy_copiesEpigenetics() throws IllegalAccessException {
        Genome original = Genome.defaultGenome();
        original.epigenetics.maxOrganismAge = 42;
        original.epigenetics.fruitChance = 0.77f;
        original.epigenetics.leafMaxAge = 77;

        Genome copy = original.copy();

        for (Field f : EpigeneticChromosome.class.getDeclaredFields()) {
            if (f.isSynthetic() || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            assertThat(f.get(copy.epigenetics))
                .as("epigenetics." + f.getName())
                .isEqualTo(f.get(original.epigenetics));
        }
    }

    @Test
    void genomeCopy_copiesStructure() {
        Genome original = Genome.defaultGenome();
        original.structure.aerialRules.put('Z', "ZZZ");

        Genome copy = original.copy();

        assertThat(copy.structure.aerialRules).isEqualTo(original.structure.aerialRules);
        assertThat(copy.structure.subterraneanRules).isEqualTo(original.structure.subterraneanRules);
        // НЕ тот же объект
        assertThat(copy.structure.aerialRules).isNotSameAs(original.structure.aerialRules);
    }

    @Test
    void genomeMutate_returnsNewObject() {
        Genome original = Genome.defaultGenome();
        Genome mutated = original.mutate(new Random(42));
        assertThat(mutated).isNotSameAs(original);
        assertThat(mutated.structure).isNotSameAs(original.structure);
        assertThat(mutated.epigenetics).isNotSameAs(original.epigenetics);
    }

    @Test
    void genomeMutate_withSameSeed_isDeterministic() {
        Genome a = Genome.defaultGenome().mutate(new Random(42));
        Genome b = Genome.defaultGenome().mutate(new Random(42));
        assertThat(a.epigenetics.leafMaxAge).isEqualTo(b.epigenetics.leafMaxAge);
        assertThat(a.epigenetics.maxOrganismAge).isEqualTo(b.epigenetics.maxOrganismAge);
    }
}
