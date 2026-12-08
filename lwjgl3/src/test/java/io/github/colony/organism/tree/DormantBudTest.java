package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DormantBudTest {

    private TestWorld air() {
        return new TestWorld(new int[]{5, 5});
    }

    // ================= Пробуждение (wake-only) =================

    @Test
    void tryWakeDormantBuds_freeTile_wakes() {
        TestWorld tw = air();
        TreeNode dormant = tw.spawnDormantBud(5, 6, Direction.up(), 0, "F");

        tw.tree.growth.tryWakeDormantBuds();

        // Просыпание → BUD (advancement — отдельная фаза pipeline)
        assertThat(dormant.type()).isEqualTo(CellType.BUD);
        assertThat(tw.nodeAt(5, 7)).isNull();
    }

    @Test
    void tryWakeDormantBuds_freeTile_thenPipeline_growsBud() {
        TestWorld tw = air();
        TreeNode dormant = tw.spawnDormantBud(5, 6, Direction.up(), 0, "F");

        tw.tree.growth.tryWakeDormantBuds();
        LSystemInterpreter.stepBud(dormant);

        assertThat(dormant.type()).isEqualTo(CellType.WOOD);
        assertThat(tw.nodeAt(5, 7)).isNotNull();
    }

    @Test
    void tryWakeDormantBuds_cooldownNotExpired_doesNotWake() {
        TestWorld tw = air();
        TreeNode dormant = tw.spawnDormantBud(5, 6, Direction.up(), 3, "F");

        tw.tree.growth.tryWakeDormantBuds();

        assertThat(dormant.type()).isEqualTo(CellType.DORMANT_BUD);
        // Кулдаун теперь живёт только внутри DormantBudState
        assertThat(dormant.getWakeCooldown()).isEqualTo(2);
    }

    @Test
    void tryWakeDormantBuds_cooldownExpires_wakesNextTick() {
        TestWorld tw = air();
        TreeNode dormant = tw.spawnDormantBud(5, 6, Direction.up(), 1, "F");

        tw.tree.growth.tryWakeDormantBuds();
        assertThat(dormant.type()).isEqualTo(CellType.DORMANT_BUD);
        assertThat(dormant.getWakeCooldown()).isZero();

        tw.tree.growth.tryWakeDormantBuds();
        assertThat(dormant.type()).isEqualTo(CellType.BUD);

        LSystemInterpreter.stepBud(dormant);
        assertThat(dormant.type()).isEqualTo(CellType.WOOD);
    }

    // ================= Занят чужим =================

    @Test
    void tryWakeDormantBuds_foreignOccupant_goesBackToSleep() {
        TestWorld tw = air();
        TestWorld otherTree = new TestWorld(new int[]{5, 5, 5, 7});
        assertTrue(tw.world.authority().tryPlaceNode(5, 7, otherTree.tree.root));

        TreeNode dormant = tw.spawnDormantBud(5, 6, Direction.up(), 0, "F");

        tw.tree.growth.tryWakeDormantBuds();

        assertThat(dormant.type()).isEqualTo(CellType.DORMANT_BUD);
        assertThat(dormant.getWakeCooldown()).isBetween(5, 9);
    }

    // ================= Занят своим =================

    @Test
    void tryWakeDormantBuds_ownOccupant_endsBud() {
        TestWorld tw = air();
        EnvironmentTile target = tw.world.getTile(5, 7);
        TreeNode ownNode = new TreeNode(tw.tree, target, tw.tree.root,
            WoodState.INSTANCE, 5, 7, Direction.up(), false, false, "F");
        assertTrue(tw.world.authority().tryPlaceNode(5, 7, ownNode));
        tw.tree.allNodes.add(ownNode);

        TreeNode dormant = tw.spawnDormantBud(5, 6, Direction.up(), 0, "F");

        tw.tree.growth.tryWakeDormantBuds();

        // endBud для не-клона → WOOD (структурный тупик, не advancement)
        assertThat(dormant.type()).isEqualTo(CellType.WOOD);
    }

    // ================= Граница почва/воздух =================

    @Test
    void tryWakeDormantBuds_soilAirBoundary_endsBud() {
        TestWorld tw = air();
        // DORMANT_BUD в воздухе (5,6), смотрит вниз → (5,5) — почва (граница)
        TreeNode dormant = tw.spawnDormantBud(5, 6, Direction.down(), 0, "F");

        tw.tree.growth.tryWakeDormantBuds();

        assertThat(dormant.type()).isEqualTo(CellType.WOOD);
    }

    // ================= Край карты =================

    @Test
    void tryWakeDormantBuds_outOfWorld_endsBud() {
        // MockWorldGrid(100, 100) — край карты это (99, 99)
        TestWorld tw = air();
        TreeNode dormant = tw.spawnDormantBud(99, 99, Direction.up(), 0, "F");

        tw.tree.growth.tryWakeDormantBuds();

        assertThat(dormant.type()).isEqualTo(CellType.WOOD);
    }

    // ================= Инвариант 6 =================

    @Test
    void tryWakeDormantBuds_tileMismatch_returnsFalse() {
        TestWorld tw = air();
        tw.spawnDormantBud(5, 6, Direction.up(), 0, "F");
        assertFalse(tw.world.authority().tryPlaceNode(5, 6, tw.tree.root));
    }

    /**
     * Отрицательный кулдаун больше нельзя «влить» в живой узел:
     * guard переехал в конструктор {@link DormantBudState}.
     */
    @Test
    void tryWakeDormantBuds_negativeCooldown_throws() {
        TestWorld tw = air();

        assertThatThrownBy(() -> tw.spawnDormantBud(5, 6, Direction.up(), -1, "F"))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("cooldown < 0");
    }
}
