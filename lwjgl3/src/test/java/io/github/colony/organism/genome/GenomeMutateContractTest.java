// src/test/java/io/github/colony/organism/genome/GenomeMutateContractTest.java
package io.github.colony.organism.genome;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class GenomeMutateContractTest {

    @Test
    void mutate_alwaysReturnsValidGenome() {
        Genome parent = Genome.defaultGenome();
        Random rnd = new Random(42);
        for (int i = 0; i < 500; i++) {
            Genome child = parent.mutate(rnd);
            assertThat(child.uuid).isNotNull();
            // Либо клон (uuid == parent), либо новая линия (parentUuid == parent.uuid)
            if (child.uuid.equals(parent.uuid)) {
                assertThat(child.parentUuid).isEqualTo(parent.parentUuid);
            } else {
                assertThat(child.parentUuid).isEqualTo(parent.uuid);
            }
        }
    }

    @Test
    void mutate_doesNotShareReferences() {
        Genome parent = Genome.defaultGenome();
        Genome child = parent.mutate(new Random(42));
        assertThat(child.structure).isNotSameAs(parent.structure);
        assertThat(child.epigenetics).isNotSameAs(parent.epigenetics);
    }
}
