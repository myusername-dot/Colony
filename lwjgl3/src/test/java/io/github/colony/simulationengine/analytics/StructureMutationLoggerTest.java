// src/test/java/io/github/colony/simulationengine/analytics/StructureMutationLoggerTest.java
package io.github.colony.simulationengine.analytics;

import io.github.colony.organism.genome.RuleMutator;
import io.github.colony.organism.genome.RuleMutator.MutationResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StructureMutationLoggerTest {

    @TempDir
    Path tmp;

    @BeforeEach
    void reset() {
        StructureMutationLogger.close();
    }

    @AfterEach
    void cleanup() {
        StructureMutationLogger.close();
    }

    private List<String> readLog() throws Exception {
        Path file = tmp.resolve("structure_mutations.log");
        return Files.readAllLines(file);
    }

    // ================= init =================

    @Test
    void init_createsLogFile() {
        StructureMutationLogger.init(tmp);
        assertThat(tmp.resolve("structure_mutations.log")).exists();
    }

    @Test
    void init_reinitTruncatesFile() throws Exception {
        StructureMutationLogger.init(tmp);
        StructureMutationLogger.log("uuid-1",
            new MutationResult(MutationResult.Type.SUBSTITUTE, null, 0, 'F', 'X',
                "F", "X", false));
        assertThat(readLog()).hasSize(1);

        StructureMutationLogger.init(tmp);  // повторный init
        assertThat(readLog()).isEmpty();
    }

    // ================= log без init =================

    @Test
    void log_withoutInit_noOp() {
        // Без init writer == null → тихо no-op
        StructureMutationLogger.log("uuid-1",
            new MutationResult(MutationResult.Type.SUBSTITUTE, null, 0, 'F', 'X',
                "F", "X", false));
        // Не бросает. Файл не создан.
        assertThat(tmp.resolve("structure_mutations.log")).doesNotExist();
    }

    // ================= формат строки =================

    @Test
    void log_substitute_formatCorrect() throws Exception {
        StructureMutationLogger.init(tmp);
        StructureMutationLogger.log("uuid-1",
            new MutationResult(MutationResult.Type.SUBSTITUTE, null, 5, 'F', 'X',
                "FXL", "XXL", false));

        assertThat(readLog()).containsExactly(
            "uuid-1 [aerial] SUBSTITUTE pos=5 'F' -> 'X' | before=\"FXL\" | after=\"XXL\""
        );
    }

    @Test
    void log_insertBracket_formatCorrect() throws Exception {
        StructureMutationLogger.init(tmp);
        StructureMutationLogger.log("uuid-2",
            new MutationResult(MutationResult.Type.INSERT, "bracket", 3, (char) 0, (char) 0,
                "FXL", "F[XL]", false));

        assertThat(readLog()).containsExactly(
            "uuid-2 [aerial] INSERT (bracket) pos=3 | before=\"FXL\" | after=\"F[XL]\""
        );
    }

    @Test
    void log_deleteSymbol_formatCorrect() throws Exception {
        StructureMutationLogger.init(tmp);
        StructureMutationLogger.log("uuid-3",
            new MutationResult(MutationResult.Type.DELETE, "symbol", 2, 'X', (char) 0,
                "FXL", "FL", false));

        assertThat(readLog()).containsExactly(
            "uuid-3 [aerial] DELETE (symbol) pos=2 'X' | before=\"FXL\" | after=\"FL\""
        );
    }

    @Test
    void log_rootPrefix() throws Exception {
        StructureMutationLogger.init(tmp);
        StructureMutationLogger.log("uuid-root",
            new MutationResult(MutationResult.Type.SUBSTITUTE, null, 0, 'F', 'X',
                "F", "X", true));

        assertThat(readLog().get(0)).contains("[root]");
    }

    @Test
    void log_aerialPrefix() throws Exception {
        StructureMutationLogger.init(tmp);
        StructureMutationLogger.log("uuid-aerial",
            new MutationResult(MutationResult.Type.SUBSTITUTE, null, 0, 'F', 'X',
                "F", "X", false));

        assertThat(readLog().get(0)).contains("[aerial]");
    }

    // ================= close =================

    @Test
    void close_idempotent() {
        StructureMutationLogger.init(tmp);
        StructureMutationLogger.close();
        StructureMutationLogger.close();  // не должно бросать
    }

    @Test
    void log_afterClose_noOp() {
        StructureMutationLogger.init(tmp);
        StructureMutationLogger.close();

        // writer == null → no-op
        StructureMutationLogger.log("uuid-x",
            new MutationResult(MutationResult.Type.SUBSTITUTE, null, 0, 'F', 'X',
                "F", "X", false));
        // Не бросает
    }
}
