// src/test/java/io/github/colony/organism/InterpreterTest.java
package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InterpreterTest {

    // (5,5) — корень в почве, (5,6) — воздух над ним, (5,7) — выше, ...
    private TestWorld air() {
        return new TestWorld(new int[]{5, 5, 5, 4, 5, 3});
    }

    // ================= F =================

    @Test
    void stepBud_F_growsOneWoodNode() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "F");

        boolean result = LSystemInterpreter.stepBud(bud);

        assertThat(result).isTrue();
        // BUD в (5,6) стал WOOD
        assertThat(bud.type()).isEqualTo(CellType.WOOD);
        // Новый BUD создан на (5,7)
        TreeNode newBud = tw.nodeAt(5, 7);
        assertThat(newBud).isNotNull();
        assertThat(newBud.type()).isEqualTo(CellType.BUD);
        assertThat(newBud.ruleString).isEqualTo("F");
        assertThat(newBud.ruleIndex()).isEqualTo(1);
        // Ресурсы потрачены
        assertThat(tw.pool.energy).isEqualTo(1000 - tw.genome.epigenetics.growCostEnergy);
    }

    @Test
    void stepBud_FF_growsTwoNodes() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "FF");

        LSystemInterpreter.stepBud(bud);
        TreeNode b2 = tw.nodeAt(5, 7);
        LSystemInterpreter.stepBud(b2);

        // root + 2 новых WOOD = 3
        assertThat(tw.count(CellType.WOOD)).isEqualTo(3);
        assertThat(tw.nodeAt(5, 8)).isNotNull();
    }

    // ================= + / - =================

    @Test
    void stepBud_plus_rotatesClockwise() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "+");

        LSystemInterpreter.stepBud(bud);

        assertThat(bud.direction).isEqualTo(Direction.rotate(Direction.up(), 1));
        assertThat(bud.ruleIndex()).isEqualTo(1);
        // BUD остался BUD, узел не создан
        assertThat(bud.type()).isEqualTo(CellType.BUD);
    }

    @Test
    void stepBud_minus_rotatesCounterClockwise() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "-");

        LSystemInterpreter.stepBud(bud);

        assertThat(bud.direction).isEqualTo(Direction.rotate(Direction.up(), -1));
    }

    // ================= [ / ] =================

    @Test
    void stepBud_openBracket_createsClone() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "[+X]");

        LSystemInterpreter.stepBud(bud);

        // Основной BUD перепрыгнул на ruleIndex=4 (после ])
        assertThat(bud.ruleIndex()).isEqualTo(4);
        // Создан клон на том же тайле
        int clones = 0;
        for (TreeNode n : tw.tree.allNodes) {
            if (n != bud && n.isClone) clones++;
        }
        assertThat(clones).isEqualTo(1);
    }

    @Test
    void stepBud_closeBracket_withoutOpen_isSafe() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "]");

        // Не должно падать, просто endBud
        LSystemInterpreter.stepBud(bud);

        assertThat(bud.type()).isEqualTo(CellType.WOOD);
    }

    // ================= X =================

    @Test
    void stepBud_X_addsPendingXOnNewBud() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "FX");

        // F
        LSystemInterpreter.stepBud(bud);
        TreeNode newBud = tw.nodeAt(5, 7);
        assertThat(newBud).isNotNull();

        // X на новом BUD
        LSystemInterpreter.stepBud(newBud);

        // pendingX на newBud (он сам — currentXHost после growForward)
        assertThat(newBud.pendingXDirections).containsExactly(Direction.up());
        // А tree.root НЕ затронут
        assertThat(tw.tree.root.pendingXDirections).isEmpty();
    }

    @Test
    void stepBud_X_onBUDHost_doesNotThrow() {
        // Проверяем что X на BUD-хосте НЕ падает (это баг, который мы исправили)
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "X");
        // currentXHost() для физического BUD — он сам, отдельного присваивания больше нет

        // Не должно падать: X просто добавится в pendingX на bud
        LSystemInterpreter.stepBud(bud);

        assertThat(bud.pendingXDirections).containsExactly(Direction.up());
    }

    // ================= L =================

    @Test
    void stepBud_L_createsLeaf() {
        TestWorld tw = air();
        tw.world.getTile(5, 7).availableLight = 1.0f;
        tw.world.getTile(5, 5).availableLight = 1.0f;
        // Лист создаётся в направлении rotate(bud.direction, ±1)
        tw.genome.epigenetics.fruitChance = 0f;  // ← ДЕТЕРМИНИРОВАННО
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "L");
        LSystemInterpreter.stepBud(bud);
        assertThat(tw.tree.leaves).isNotEmpty();
        assertThat(tw.tree.fruits).isEmpty();
    }

    @Test
    void stepBud_L_createsFruit_whenMature() {
        TestWorld tw = air();
        tw.tree.genome.epigenetics.maxOrganismAge = 100;
        tw.tree.genome.epigenetics.maturityFraction = 0.2f;  // 25 >= 0.2 * 100
        tw.tree.age = 25;
        tw.tree.isMature = tw.genome.epigenetics.isMature(tw.tree.age, tw.tree.allNodes.size());
        tw.genome.epigenetics.fruitChance = 1f;

        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "L");
        LSystemInterpreter.stepBud(bud);

        assertThat(tw.tree.fruits).isNotEmpty();
        assertThat(tw.tree.leaves).isEmpty();
    }

    @Test
    void stepBud_L_createsFruit_whenMatureByNodes() {
        TestWorld tw = air();
        tw.tree.age = 5;  // молодое по возрасту
        tw.genome.epigenetics.maturityMinNodes = 1;  // зрелое по узлам (1 узел = корень)
        tw.tree.isMature = tw.genome.epigenetics.isMature(tw.tree.age, tw.tree.allNodes.size());
        tw.genome.epigenetics.fruitChance = 1f;

        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "L");
        LSystemInterpreter.stepBud(bud);

        assertThat(tw.tree.fruits).isNotEmpty();
    }

    @Test
    void stepBud_L_noFruit_whenYoung() {
        TestWorld tw = air();
        tw.tree.age = 5;
        tw.tree.isMature = false;  // ← добавить
        tw.genome.epigenetics.fruitChance = 1f;

        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "L");
        LSystemInterpreter.stepBud(bud);

        assertThat(tw.tree.fruits).isEmpty();
        assertThat(tw.tree.leaves).isNotEmpty();
    }

    @Test
    void stepBud_L_matureWithZeroFruitChance_createsLeaf() {
        TestWorld tw = air();
        tw.tree.isMature = true;
        tw.genome.epigenetics.fruitChance = 0f;
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "L");
        LSystemInterpreter.stepBud(bud);

        assertThat(tw.tree.fruits).isEmpty();
        assertThat(tw.tree.leaves).isNotEmpty();  // RND >= 0 → else → лист
    }

    // ================= stepBud contract =================

    @Test
    void stepBud_onNonBud_throws() {
        TestWorld tw = air();
        TreeNode wood = new TreeNode(tw.tree, tw.world.getTile(5, 6), tw.tree.root,
            WoodState.INSTANCE, 5, 6, Direction.up(), false, false, "F");

        assertThatThrownBy(() -> LSystemInterpreter.stepBud(wood))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("expected BUD state, got WOOD");
    }

    @Test
    void stepBud_ruleExhausted_callsEndBud() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "F");
        bud.budState().setRuleIndex(1); // правило исчерпано

        LSystemInterpreter.stepBud(bud);

        assertThat(bud.type()).isEqualTo(CellType.WOOD);
    }
}
