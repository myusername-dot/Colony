// src/test/java/io/github/colony/organism/RegressionTest.java
package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Регрессионные тесты на баги, найденные вручную.
 * <p>
 * Каждый тест — минимальный сценарий, воспроизводящий баг.
 */
class RegressionTest {

    // ================= Баг #1: placeX на клоне / с null-хостом =================
    //
    // Оба старых теста проверяли поле currentXHost. Поля больше нет:
    // currentXHost() вычисляется как ближайший физический предок по цепочке parent,
    // поэтому «хост-клон» и «null-хост» структурно невозможны.
    // Защита переехала в конструктор TreeNode — это и проверяем.

    @Test
    void bug1_cloneCannotCarryStaleHostState() {
        TestWorld tw = new TestWorld(new int[]{5, 5});

        // Бывший «currentXHost = clone»: клон с tile невозможен
        assertThatThrownBy(() ->
            new TreeNode(tw.tree, tw.world.getTile(5, 6), tw.tree.root, new BudState(0),
                5, 6, Direction.up(), true, false, "F"))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("clone with tile");

        // Бывший «currentXHost = null»: клон без parent невозможен
        assertThatThrownBy(() ->
            new TreeNode(tw.tree, null, null, new BudState(0),
                5, 6, Direction.up(), true, false, "F"))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("clone without parent");
    }

    // ================= Баг #2: X на BUD-хосте =================

    @Test
    void bug2_placeX_onBudHost_doesNotThrow() {
        // Ранее падало с "currentXHost type=BUD". Теперь — разрешено:
        // X откладывается, ждёт, пока BUD станет WOOD.
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "X");
        // currentXHost() для физического BUD — он сам, присваивание не нужно

        assertThatCode(() -> LSystemInterpreter.placeX(bud, tw.tree))
            .doesNotThrowAnyException();

        assertThat(bud.pendingXDirections).containsExactly(Direction.up());
    }

    // ================= Баг #3: endBud клон без tile =================

    @Test
    void bug3_endBud_virtualCloneWithChildren_reparentsAndRemoves() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode parent = tw.tree.root;
        TreeNode clone = new TreeNode(tw.tree, null, parent, new BudState(0),
            5, 6, Direction.up(), true, false, "F");
        tw.tree.allNodes.add(clone);

        TreeNode child = new TreeNode(tw.tree, null, clone, new BudState(0),
            5, 6, Direction.up(), true, false, "F");
        tw.tree.allNodes.add(child);

        // Должно переподвесить и удалить, не падать
        assertThatCode(() -> LSystemInterpreter.endBud(clone, tw.tree))
            .doesNotThrowAnyException();

        assertThat(tw.tree.allNodes).doesNotContain(clone);
        assertThat(child.parent).isEqualTo(parent);
    }

    // ================= Баг #4: orphan после removeNode =================

    @Test
    void bug4_removeNode_noOrphans() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode clone = new TreeNode(tw.tree, null, tw.tree.root, new BudState(0),
            5, 6, Direction.up(), true, false, "F");
        tw.tree.allNodes.add(clone);

        TreeNode virtualChild = new TreeNode(tw.tree, null, clone, new BudState(0),
            5, 6, Direction.up(), true, false, "F");
        tw.tree.allNodes.add(virtualChild);

        tw.tree.removeNode(clone);

        // Все parent должны быть в allNodes
        for (TreeNode n : tw.tree.allNodes) {
            if (n.parent != null) {
                assertThat(tw.tree.allNodes).contains(n.parent);
            }
        }
    }

    // ================= Баг #5: growForward с невалидным parent =================
    //
    // Тест удалён: клон без parent больше нельзя создать (guard в конструкторе),
    // а «сломать» parent вручную — значит проверять не инвариант, а поведение
    // намеренно испорченного объекта, которое контрактом не покрыто.

    // ================= Баг #6: DORMANT_BUD tile mismatch =================

    @Test
    void bug6_placeNodeOnOccupiedTile_fails() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.spawnDormantBud(5, 6, Direction.up(), 0, "F");
        assertFalse(tw.world.authority().tryPlaceNode(5, 6, tw.tree.root)); // испортили
    }
}
