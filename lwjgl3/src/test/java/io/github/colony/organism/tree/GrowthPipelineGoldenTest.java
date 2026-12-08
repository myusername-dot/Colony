package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Golden-тест формы дерева.
 * <p>
 * 100 тиков с фиксированным seed'ом (TestWorld.DEFAULT_SEED) и правилом "FFX".
 * Форма — отсортированный список "TYPE@x,y" по всем узлам. Сравнение идёт по
 * устойчивому хешу строки, потому что весь список в коде держать неудобно.
 * <p>
 * <b>Если тест упал:</b> либо изменилась физика роста (тогда надо осознанно
 * принять новое поведение и обновить константу), либо появилась регрессия.
 * Фактическая форма печатается в сообщении об ошибке — можно сравнить глазами.
 */
class GrowthPipelineGoldenTest {

    /**
     * Эталон формы после Phase C2 (X и B проходят через бюджет).
     * Пересчитывается так: запустить тест, скопировать digest из сообщения.
     */
    private static final int GOLDEN_SHAPE_DIGEST = -2116999171;

    @Test
    void pipeline_producesStableTreeOverTime() {
        // Только корень в почве: остальное — воздух, чтобы дерево реально росло
        // кроной (F, ветвление через [ ], листья L и X-побеги).
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.spawnBud(5, 6, Direction.up(), "F[+XL][-XL]");

        // Запускаем 100 тиков, на каждом verify. Если pipeline сломан — упадёт.
        for (int i = 0; i < 100; i++) {
            tw.tree.update();
            tw.verify();
        }

        List<String> shape = snapshotShape(tw.tree);
        assertThat(shape).isNotEmpty();

        int digest = String.join("\n", shape).hashCode();
        assertThat(digest)
            .as("golden shape digest. Фактическая форма (%d узлов):%n%s",
                shape.size(), String.join("\n", shape))
            .isEqualTo(GOLDEN_SHAPE_DIGEST);
    }

    private List<String> snapshotShape(Tree tree) {
        List<String> out = new ArrayList<>();
        for (TreeNode n : tree.allNodes) {
            out.add(n.type() + "@" + n.gridX + "," + n.gridY);
        }
        out.sort(String::compareTo);
        return out;
    }
}
