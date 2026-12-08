// src/test/java/io/github/colony/organism/EndBudTest.java
package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EndBudTest {

    private TestWorld air() {
        return new TestWorld(new int[]{5, 5});
    }

    // ================= Не-клон =================

    @Test
    void endBud_nonCloneBud_becomesWood() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "F");

        LSystemInterpreter.endBud(bud, tw.tree);

        assertThat(bud.type()).isEqualTo(CellType.WOOD);
        assertThat(tw.tree.allNodes).contains(bud);
    }

    @Test
    void endBud_nonCloneBudInSoil_becomesRoot() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 4});
        // spawnBud передаёт tile.isSoil → isInSoilContext = true, ручное присваивание не нужно
        TreeNode bud = tw.spawnBud(5, 4, Direction.down(), "F");

        LSystemInterpreter.endBud(bud, tw.tree);

        assertThat(bud.type()).isEqualTo(CellType.ROOT);
    }

    @Test
    void endBud_nonCloneDormantBud_becomesWood() {
        TestWorld tw = air();
        TreeNode dormant = tw.spawnDormantBud(5, 6, Direction.up(), 0, "F");

        LSystemInterpreter.endBud(dormant, tw.tree);

        assertThat(dormant.type()).isEqualTo(CellType.WOOD);
    }

    // ================= Клон без детей =================

    @Test
    void endBud_cloneWithoutChildren_removed() {
        TestWorld tw = air();
        TreeNode clone = new TreeNode(tw.tree, null, tw.tree.root, new BudState(0),
            5, 6, Direction.up(), true, false, "F");
        tw.tree.allNodes.add(clone);

        LSystemInterpreter.endBud(clone, tw.tree);

        assertThat(tw.tree.allNodes).doesNotContain(clone);
        assertThat(tw.tree.root.children).doesNotContain(clone);
    }

    // ================= Клон с детьми-клонами =================

    @Test
    void endBud_cloneWithCloneChildren_reparentsAndRemoves() {
        TestWorld tw = air();
        TreeNode parent = new TreeNode(tw.tree, tw.world.getTile(5, 5), tw.tree.root,
            WoodState.INSTANCE, 5, 5, Direction.up(), false, false, "F");
        tw.tree.allNodes.add(parent);

        TreeNode clone = new TreeNode(tw.tree, null, parent, new BudState(0),
            5, 6, Direction.up(), true, false, "F");
        tw.tree.allNodes.add(clone);

        TreeNode child = new TreeNode(tw.tree, null, clone, new BudState(0),
            5, 6, Direction.up(), true, false, "F");
        tw.tree.allNodes.add(child);

        LSystemInterpreter.endBud(clone, tw.tree);

        // Клон удалён
        assertThat(tw.tree.allNodes).doesNotContain(clone);
        // Ребёнок переподвешен к parent клона
        assertThat(child.parent).isEqualTo(parent);
        assertThat(parent.children).contains(child);
    }

    // ================= Клон с физическим ребёнком =================

    /**
     * Клон с физическим ребёнком: tile == null гарантирован конструктором,
     * поэтому ветки «стать WOOD» для клона больше нет — узел удаляется,
     * ребёнок переподвешивается к родителю клона.
     */
    @Test
    void endBud_cloneWithPhysicalChild_removed_childReparented() {
        TestWorld tw = air();
        TreeNode clone = new TreeNode(tw.tree, null, tw.tree.root, new BudState(0),
            5, 6, Direction.up(), true, false, "F");
        tw.tree.allNodes.add(clone);

        // Физический ребёнок клона
        TreeNode physicalChild = new TreeNode(tw.tree, tw.world.getTile(5, 7), clone,
            WoodState.INSTANCE, 5, 7, Direction.up(), false, false, "F");
        tw.tree.allNodes.add(physicalChild);

        LSystemInterpreter.endBud(clone, tw.tree);

        assertThat(tw.tree.allNodes).doesNotContain(clone);
        assertThat(tw.tree.allNodes).contains(physicalChild);
        assertThat(physicalChild.parent).isEqualTo(tw.tree.root);
    }

    // ================= Виртуальный клон с виртуальным ребёнком =================

    @Test
    void endBud_virtualCloneWithVirtualChild_reparentsAndRemoves() {
        TestWorld tw = air();
        TreeNode clone = new TreeNode(tw.tree, null, tw.tree.root, new BudState(0),
            5, 6, Direction.up(), true, false, "F");
        tw.tree.allNodes.add(clone);

        // Виртуальный ребёнок (клон) — hasPhysicalChildren вернёт false
        TreeNode virtualChild = new TreeNode(tw.tree, null, clone, new BudState(0),
            5, 6, Direction.up(), true, false, "F");
        tw.tree.allNodes.add(virtualChild);

        LSystemInterpreter.endBud(clone, tw.tree);

        assertThat(tw.tree.allNodes).doesNotContain(clone);
        assertThat(virtualChild.parent).isEqualTo(tw.tree.root);
    }

    // ================= Инвариант: clone без parent невозможен =================

    /**
     * Раньше тест проверял, что endBud не падает на «сироте».
     * Теперь такого узла нельзя создать — guard в конструкторе TreeNode.
     */
    @Test
    void endBud_cloneWithoutParent_throwsOnCreation() {
        TestWorld tw = air();

        assertThatThrownBy(() ->
            new TreeNode(tw.tree, null, null, new BudState(0),
                5, 6, Direction.up(), true, false, "F"))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("clone without parent");
    }
}
