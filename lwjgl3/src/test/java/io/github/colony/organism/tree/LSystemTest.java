// src/test/java/io/github/colony/organism/LSystemTest.java
package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.MockWorldGrid;
import io.github.colony.organism.genome.Genome;
import io.github.colony.organism.tree.*;
import io.github.colony.random.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LSystemTest {

    @Test
    void buildBracketPairs_emptyRule_returnsEmpty() {
        assertThat(Tree.buildBracketPairs("")).isEmpty();
    }

    @Test
    void buildBracketPairs_noBrackets_returnsEmpty() {
        assertThat(Tree.buildBracketPairs("FXFL")).isEmpty();
    }

    @Test
    void buildBracketPairs_simplePair() {
        // F[+X] → [ на индексе 1, ] на индексе 4
        Map<Integer, Integer> pairs = Tree.buildBracketPairs("F[+X]");
        // Создаем ожидаемую карту в стиле Java 8
        Map<Integer, Integer> expected = new HashMap<>();
        expected.put(1, 4);
        assertThat(pairs).containsExactlyEntriesOf(expected);
    }

    @Test
    void buildBracketPairs_twoNestedPairs() {
        // F[[+X]] → внешние [1..6], внутренние [2..5]
        Map<Integer, Integer> pairs = Tree.buildBracketPairs("F[[+X]]");
        Map<Integer, Integer> expected = new HashMap<>();
        expected.put(1, 6);
        expected.put(2, 5);
        assertThat(pairs).containsExactlyInAnyOrderEntriesOf(expected);
    }

    @Test
    void buildBracketPairs_twoSiblingPairs() {
        // F[+X][-X] → [1..4], [5..8]
        Map<Integer, Integer> pairs = Tree.buildBracketPairs("F[+X][-X]");
        Map<Integer, Integer> expected = new HashMap<>();
        expected.put(1, 4);
        expected.put(5, 8);
        assertThat(pairs).containsExactlyInAnyOrderEntriesOf(expected);
    }

    @Test
    void buildBracketPairs_unclosedOpen_isIgnored() {
        // F[[+X] → внешняя [ не закрыта, внутренняя [1..5] закрыта? Проверим:
        // "F[[+X]" → [ на 1, [ на 2, ] на 5 → пара (2,5). [ на 1 не закрыта.
        Map<Integer, Integer> pairs = Tree.buildBracketPairs("F[[+X]");
        Map<Integer, Integer> expected = new HashMap<>();
        expected.put(2, 5);
        assertThat(pairs).containsExactlyEntriesOf(expected);
    }

    @Test
    void buildBracketPairs_extraClose_isIgnored() {
        // F[+X]] → [1..4], лишняя ] на 5 — игнорируется.
        Map<Integer, Integer> pairs = Tree.buildBracketPairs("F[+X]]");
        Map<Integer, Integer> expected = new HashMap<>();
        expected.put(1, 4);
        assertThat(pairs).containsExactlyEntriesOf(expected);
    }

    @Test
    void buildBracketPairs_completelyBroken_returnsWhatItCan() {
        // "]]][" → пары нет (ни одна [ не закрыта, все ] до [).
        Map<Integer, Integer> pairs = Tree.buildBracketPairs("]]][");
        assertThat(pairs).isEmpty();
    }

    // ================= isForwardAt (F — Phase C2) =================

    private TreeNode bud(String rule, int ruleIndex) {
        MockWorldGrid world = new MockWorldGrid(10, 10);
        EnvironmentTile tile = world.getTile(0, 0);
        Tree tree = new Tree(Genome.defaultGenome(), 0, 0, tile, world,
            new ResourcePool(0, 0, 0), new RandomSource(42L));
        // parent == null → это «корнеподобный» узел: правило может быть null
        return new TreeNode(tree, tile, null, new BudState(ruleIndex),
            0, 0, Direction.up(), false, false, rule);
    }

    @Test
    void isForwardAt_currentCharF_returnsTrue() {
        TreeNode b = bud("FX", 0);
        assertThat(TreeGrowth.isForwardAt(b)).isTrue();
    }

    @Test
    void isForwardAt_currentCharX_returnsFalse() {
        TreeNode b = bud("FX", 1);
        assertThat(TreeGrowth.isForwardAt(b)).isFalse();
    }

    @Test
    void isForwardAt_ruleExhausted_returnsFalse() {
        TreeNode b = bud("FX", 2);
        assertThat(TreeGrowth.isForwardAt(b)).isFalse();
    }

    @Test
    void isForwardAt_nullRule_returnsFalse() {
        TreeNode b = bud(null, 0);
        assertThat(TreeGrowth.isForwardAt(b)).isFalse();
    }
}
