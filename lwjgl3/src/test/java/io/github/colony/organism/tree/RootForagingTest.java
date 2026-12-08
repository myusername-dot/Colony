package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Тропизм корней: курс в почве правится на шаг к более богатому тайлу,
 * но без систематического заворота в одну сторону.
 * <p>
 * Корневой узел дерева стоит в (5,5) (его создаёт {@link TestWorld}),
 * побег ставим в (5,4) и смотрим на тайл прямо под ним — (5,3).
 */
class RootForagingTest {

    private static final int BUD_X = 5;
    private static final int BUD_Y = 4;
    private static final int AHEAD_X = 5;
    private static final int AHEAD_Y = 3;
    private static final int LEFT_X = 4;
    private static final int RIGHT_X = 6;

    /** Прямо по курсу сухо, справа-снизу влажно — корень поворачивает. */
    @Test
    void rootTurnsTowardWetterTile() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 4, AHEAD_X, AHEAD_Y, RIGHT_X, AHEAD_Y});
        tw.world.getTile(AHEAD_X, AHEAD_Y).water = 0f;
        tw.world.getTile(RIGHT_X, AHEAD_Y).water = 1f;

        TreeNode bud = tw.spawnBud(BUD_X, BUD_Y, Direction.down(), "FFF");

        // индекс 3 — вправо-вниз, 5 — влево-вниз
        assertThat(RootForaging.choose(tw.tree, bud))
            .as("корень должен повернуть к влажному тайлу")
            .isEqualTo(Direction.rotate(Direction.down(), -1));
    }

    /** Прямо и справа сухо, слева-снизу богато минералами — поворот влево. */
    @Test
    void rootTurnsTowardRicherMinerals() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 4, AHEAD_X, AHEAD_Y, LEFT_X, AHEAD_Y});
        tw.world.getTile(AHEAD_X, AHEAD_Y).water = 0f;
        tw.world.getTile(LEFT_X, AHEAD_Y).water = 0f;
        tw.world.getTile(LEFT_X, AHEAD_Y).maxMinerals = 60f;
        tw.world.getTile(LEFT_X, AHEAD_Y).availableMinerals = 60f;

        TreeNode bud = tw.spawnBud(BUD_X, BUD_Y, Direction.down(), "FFF");

        assertThat(RootForaging.choose(tw.tree, bud))
            .isEqualTo(Direction.rotate(Direction.down(), 1));
    }

    /**
     * Левее первой суши (под океаном) корень не имеет права расти,
     * даже если там богатая почва.
     */
    @Test
    void score_leftOfPlantZone_isNegative() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 4, 6, 4});
        EnvironmentTile tile = tw.world.getTile(6, 4);
        tile.isSoil = true;
        tw.world.plantZoneMinX = 6;

        TreeNode node = new TreeNode(tw.tree, tile, tw.tree.root, RootState.INSTANCE,
            6, 4, Direction.up(), false, true, "F");

        // 6 — направление влево; цель (5,4) — богатая почва, но вне зоны
        assertThat(RootForaging.score(tw.tree, node, 6)).isNegative();
    }

    /**
     * При равных вариантах порядок перебора зависит от чётности возраста:
     * чётный тик — по часовой, нечётный — против. Иначе все корни
     * заворачивались бы в одну сторону (глобальный дрейф).
     */
    @Test
    void tieBreaksAlternateWithAge() {
        TestWorld tw = new TestWorld(new int[]{
            5, 5, 5, 4, AHEAD_X, AHEAD_Y, LEFT_X, AHEAD_Y, RIGHT_X, AHEAD_Y});
        tw.world.getTile(AHEAD_X, AHEAD_Y).water = 0f;
        tw.world.getTile(LEFT_X, AHEAD_Y).water = 1f;
        tw.world.getTile(RIGHT_X, AHEAD_Y).water = 1f;

        TreeNode bud = tw.spawnBud(BUD_X, BUD_Y, Direction.down(), "FFF");

        tw.tree.age = 0;
        int even = RootForaging.choose(tw.tree, bud);
        tw.tree.age = 1;
        int odd = RootForaging.choose(tw.tree, bud);

        assertThat(even).isEqualTo(Direction.rotate(Direction.down(), 1));
        assertThat(odd).isEqualTo(Direction.rotate(Direction.down(), -1));
    }

    /** Идти некуда (вокруг не почва) — курс не меняется. */
    @Test
    void refusesInvalidTargets() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 4});
        TreeNode bud = tw.spawnBud(BUD_X, BUD_Y, Direction.down(), "FFF");

        assertThat(RootForaging.score(tw.tree, bud, Direction.down())).isLessThan(0f);
        assertThat(RootForaging.choose(tw.tree, bud)).isEqualTo(Direction.down());
    }

    /** Занятый тайл по курсу — туда нельзя. */
    @Test
    void refusesOccupiedTile() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 4, AHEAD_X, AHEAD_Y});
        EnvironmentTile ahead = tw.world.getTile(AHEAD_X, AHEAD_Y);
        ahead.water = 1f;
        TreeNode other = TreeNode.createBud(tw.tree, tw.tree.root, ahead,
            AHEAD_X, AHEAD_Y, Direction.up(), "F", 0, false, true);
        tw.tree.allNodes.add(other);
        tw.world.authority().tryPlaceNode(AHEAD_X, AHEAD_Y, other);

        TreeNode bud = tw.spawnBud(BUD_X, BUD_Y, Direction.down(), "FFF");

        assertThat(RootForaging.score(tw.tree, bud, Direction.down())).isLessThan(0f);
    }

    /** В воздухе (крона) курс правилом не трогаем. */
    @Test
    void aerialNodesKeepTheirDirection() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        EnvironmentTile air = tw.world.getTile(5, 9);
        TreeNode bud = TreeNode.createBud(tw.tree, tw.tree.root, air, 5, 9,
            Direction.up(), "FFF", 0, false, false);
        tw.tree.allNodes.add(bud);

        assertThat(RootForaging.choose(tw.tree, bud)).isEqualTo(Direction.up());
    }
}
