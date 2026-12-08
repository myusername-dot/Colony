// src/test/java/io/github/colony/organism/CurrentXHostTest.java
package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Семантика currentXHost:
 *  - "сам себя" — для нового BUD (стартовый, после F, из X);
 *  - "наследование" — для клона (branch);
 *  - "сам себя" — для нового клона после growForward (клон-ветка);
 *  - "newNode" — НЕ должно быть (это багуля, которую мы поймали).
 */
class CurrentXHostTest {

    private TestWorld air() {
        return new TestWorld(new int[]{5, 5});
    }

    // ================= spawnInitialBud =================

    @Test
    void spawnInitialBud_currentXHostIsSelf() {
        TestWorld tw = air();
        TreeNode bud = tw.tree.spawnInitialBud(
            tw.world.getTile(5, 6), 5, 6, Direction.up(), "F");

        assertThat(bud.currentXHost()).isSameAs(bud);
    }

    // ================= growForward: не-клон =================

    @Test
    void growForward_nonClone_newBudCurrentXHostIsSelf() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "FF");

        LSystemInterpreter.growForward(bud, tw.genome, tw.tree);

        TreeNode newBud = tw.nodeAt(5, 7);
        assertThat(newBud).isNotNull();
        // Новый BUD — «сам себя», а НЕ бывший bud (WOOD)
        assertThat(newBud.currentXHost()).isSameAs(newBud);
        assertThat(newBud.currentXHost()).isNotSameAs(bud);
    }

    @Test
    void growForward_nonClone_oldBudCurrentXHostIsSelfAfterF() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "FF");

        LSystemInterpreter.growForward(bud, tw.genome, tw.tree);

        // Бывший bud стал WOOD, и его currentXHost = он сам (правило для X сразу после F)
        assertThat(bud.type()).isEqualTo(CellType.WOOD);
        assertThat(bud.currentXHost()).isSameAs(bud);
    }

    // ================= growForward: клон =================

    @Test
    void growForward_clone_newNodeCurrentXHostIsSelf() {
        TestWorld tw = air();
        TreeNode clone = TreeNode.createBud(tw.tree, tw.tree.root, null, 5, 6,
        Direction.up(), "F", 0, true, false);
        tw.tree.allNodes.add(clone);

        LSystemInterpreter.growForward(clone, tw.genome, tw.tree);

        // Физический newNode (WOOD) на (5,7) — его currentXHost = он сам
        TreeNode newNode = tw.nodeAt(5, 7);
        assertThat(newNode).isNotNull();
        assertThat(newNode.type()).isEqualTo(CellType.WOOD);
        assertThat(newNode.currentXHost()).isSameAs(newNode);
    }

    // ================= branch: наследование =================

    @Test
    void branch_cloneInheritsCurrentXHost() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "[+X]");
        // У bud есть currentXHost = bud (после spawnBud фабрика ставит "сам себя")
        TreeNode hostBefore = bud.currentXHost();

        LSystemInterpreter.branch(bud, tw.tree);

        // Клон унаследовал host от bud
        TreeNode clone = null;
        for (TreeNode n : tw.tree.allNodes) {
            if (n.isClone) { clone = n; break; }
        }
        assertThat(clone).isNotNull();
        assertThat(clone.currentXHost()).isSameAs(hostBefore);
    }

    @Test
    void branch_cloneFromWoodLineage_inheritsWoodHost() {
        TestWorld tw = air();
        // Физический WOOD — «хозяин» ветки
        TreeNode wood = new TreeNode(tw.tree, tw.world.getTile(5, 6), tw.tree.root,
            WoodState.INSTANCE, 5, 6, Direction.up(), false, false, "[+X]");
        assertTrue(tw.world.authority().tryPlaceNode(5, 6, wood));
        tw.tree.allNodes.add(wood);

        // BUD-клон висит на этом WOOD (tile == null — структурно)
        TreeNode budClone = TreeNode.createBud(tw.tree, wood, null, 5, 6,
            Direction.up(), "[+X]", 0, true, false);
        tw.tree.allNodes.add(budClone);

        LSystemInterpreter.branch(budClone, tw.tree);

        TreeNode nestedClone = null;
        for (TreeNode n : tw.tree.allNodes) {
            if (n.isClone && n != budClone) { nestedClone = n; break; }
        }
        assertThat(nestedClone).isNotNull();
        // Цепочка clone → clone → WOOD: ближайший физический предок — wood
        assertThat(nestedClone.currentXHost()).isSameAs(wood);
    }

    // ================= pendingX: сам себя =================

    @Test
    void pendingX_newBudCurrentXHostIsSelf() {
        TestWorld tw = air();
        // X-побег от физического WOOD (Phase C2: через pipeline, не activatePendingX)
        TreeNode host = TestNodes.attach(tw.tree, CellType.WOOD, 5, 6);
        host.pendingXDirections.add(Direction.up());

        tw.tree.update();

        TreeNode newBud = tw.nodeAt(5, 7);
        assertThat(newBud).isNotNull();
        assertThat(newBud.type()).isEqualTo(CellType.BUD);
        assertThat(newBud.currentXHost()).isSameAs(newBud);
    }
}
