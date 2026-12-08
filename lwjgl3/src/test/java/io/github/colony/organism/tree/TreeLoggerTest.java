package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;

import static org.assertj.core.api.Assertions.assertThat;

class TreeLoggerTest {

    /** Перехватить System.out, выполнить Runnable, вернуть вывод. */
    private String captureOutput(Runnable r) {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        PrintStream original = System.out;
        boolean debugBefore = TreeLogger.DEBUG_TREE;
        System.setOut(new PrintStream(buf));
        TreeLogger.DEBUG_TREE = true;
        try {
            r.run();
        } finally {
            TreeLogger.DEBUG_TREE = debugBefore;
            System.setOut(original);
        }
        return buf.toString();
    }

    @Test
    void logTreeTick_printsLineWithKeys() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        String output = captureOutput(() -> tw.tree.logger.logTreeTick());

        // Не проверяем точные числа — устойчиво к локали и форматированию
        assertThat(output).contains("d000");  // age = 0 (update не вызывался)
        assertThat(output).contains("n=");
        assertThat(output).contains("s=N");
        assertThat(output).contains("E=");
        assertThat(output).contains("W=");
        assertThat(output).contains("M=");
        assertThat(output).contains("fBa=");
        assertThat(output).contains("fBr=");
        assertThat(output).contains("dBa=");
        assertThat(output).contains("dBr=");
        assertThat(output).contains("LeS=");
        assertThat(output).contains("LeP=");
    }

    @Test
    void logTreeTick_deltaReflectsGrowth() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        // Первый тик — delta от нуля
        String out1 = captureOutput(() -> tw.tree.logger.logTreeTick());
        assertThat(out1).contains("a+1");  // root посчитан как +1
        assertThat(out1).contains("r+0");

        // Второй тик — delta 0 (ничего не менялось)
        String out2 = captureOutput(() -> tw.tree.logger.logTreeTick());
        assertThat(out2).contains("a+0");
        assertThat(out2).contains("r+0");
    }

    @Test
    void stressChar_energyShowsE() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.tree.pool.energy = 0;
        tw.tree.metabolism.updateStress();

        String output = captureOutput(() -> tw.tree.logger.logTreeTick());
        assertThat(output).contains("s=E");
    }

    @Test
    void tree_hasLogger() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        assertThat(tw.tree.logger).isNotNull();
    }
}
