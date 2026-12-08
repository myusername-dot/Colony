package io.github.colony.organism.genome;

import io.github.colony.simulationengine.analytics.StructureMutationLogger;

import java.util.Random;
import java.util.UUID;

/**
 * Геном организма. Две хромосомы:
 *  - структура (правила L-system);
 *  - эпигенетика (числовые параметры).
 *
 * UUID — для аналитики (отслеживание генеалогии).
 * parentUuid — UUID родителя (null для корневого сида).
 */
public class Genome {

    public final StructuralChromosome structure;
    public final EpigeneticChromosome epigenetics;

    /** Уникальный ID генома (для аналитики). */
    public final String uuid;

    /** UUID родителя (null для первого генома). */
    public final String parentUuid;

    public Genome(StructuralChromosome structure, EpigeneticChromosome epigenetics) {
        this(structure, epigenetics, UUID.randomUUID().toString(), null);
    }

    public Genome(StructuralChromosome structure, EpigeneticChromosome epigenetics,
                  String uuid, String parentUuid) {
        this.structure = structure;
        this.epigenetics = epigenetics;
        this.uuid = uuid;
        this.parentUuid = parentUuid;
    }

    // ================= ФАБРИКА ДЕФОЛТНОГО ГЕНОМА =================
    public static Genome defaultGenome() {
        StructuralChromosome s = new StructuralChromosome();
        // X — отложенный побег: всегда присутствует в геноме.
        // Тело содержит F (терминальный рост) и X (следующий отложенный побег).
        s.aerialRules.put('X', "F[+XL][-XL]");
        s.subterraneanRules.put('X', "F[+X][-X]");

        EpigeneticChromosome e = new EpigeneticChromosome();
        return new Genome(s, e);
    }

    // ================= МУТАЦИИ =================

    public Genome mutate(Random rnd) {
        EpigeneticChromosome newEpi = epigenetics.copy();
        boolean epiMutated = epigenetics.mutate(newEpi, rnd);

        StructuralChromosome newStruct = structure.copy();
        StructuralChromosome.Outcome structOutcome = structure.mutate(newStruct, rnd);

        // Log rule mutations with parent's uuid (source of the event)
        if (structOutcome.ruleResult != null) {
            StructureMutationLogger.log(this.uuid, structOutcome.ruleResult);
        }

        if (!epiMutated && !structOutcome.mutated) {
            return new Genome(structure.copy(), newEpi, this.uuid, this.parentUuid);
        }
        return new Genome(newStruct, newEpi, UUID.randomUUID().toString(), this.uuid);
    }

    public Genome copy() {
        return new Genome(structure.copy(), epigenetics.copy(), this.uuid, this.parentUuid);
    }
}
