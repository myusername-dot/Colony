// src/test/java/io/github/colony/organism/PendingXTest.java
package io.github.colony.organism.tree;

import io.github.colony.environment.MockWorldGrid;
import io.github.colony.organism.genome.Genome;
import io.github.colony.random.RandomSource;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * X-механика: залпы поколений.
 * <p>
 * Контексты (крона / корни) живут в двух чередующихся фазах:
 * <ul>
 *   <li><b>GROW</b> — растут BUD-ы, X-символы копят направления на узлах;</li>
 *   <li><b>DISPATCH</b> — залп разбирается по бюджету, BUD-ы контекста
 *       заморожены, поэтому все ветки поколения стартуют одновременно.</li>
 * </ul>
 * Переход GROW → DISPATCH — когда контекст опустел; DISPATCH → GROW — когда
 * разобраны все направления.
 */
class PendingXTest {

    private TestWorld air() {
        return new TestWorld(new int[]{5, 5});
    }

    /** Физический WOOD-хост в воздухе (правило "F"). */
    private TreeNode woodHost(TestWorld tw, int x, int y) {
        return TestNodes.attach(tw.tree, CellType.WOOD, x, y);
    }

    private long countBuds(TestWorld tw) {
        return tw.tree.allNodes.stream().filter(TreeNode::isBud).count();
    }

    private long countWood(TestWorld tw) {
        return tw.tree.allNodes.stream().filter(TreeNode::isWood).count();
    }

    // ================= создание побега =================

    @Test
    void pendingX_createsBudViaPipeline() {
        TestWorld tw = air();
        TreeNode host = woodHost(tw, 5, 6);
        host.pendingXDirections.add(Direction.up());

        tw.tree.update();

        TreeNode bud = tw.nodeAt(5, 7);
        assertThat(bud).isNotNull();
        assertThat(bud.isBud()).isTrue();
        // Новый физический побег — «сам себе» хост
        assertThat(bud.currentXHost()).isSameAs(bud);
        assertThat(host.pendingXDirections).isEmpty();
    }

    @Test
    void pendingX_costsGrowResources() {
        TestWorld tw = air();
        TreeNode host = woodHost(tw, 5, 6);
        host.pendingXDirections.add(Direction.up());

        float waterBefore = tw.pool.water;
        float energyBefore = tw.pool.energy;
        float mineralsBefore = tw.pool.minerals;

        // Только рост: метаболизм пул не трогает
        tw.tree.growth.growFiltered(true, true, Tree.StressType.NONE);

        assertThat(tw.nodeAt(5, 7)).isNotNull();
        assertThat(tw.pool.water)
            .isEqualTo(waterBefore - tw.genome.epigenetics.growCostWater);
        assertThat(tw.pool.energy)
            .isEqualTo(energyBefore - tw.genome.epigenetics.growCostEnergy);
        assertThat(tw.pool.minerals)
            .isEqualTo(mineralsBefore - tw.genome.epigenetics.growCostMinerals);
        assertThat(host.pendingXDirections).isEmpty();
    }

    // ================= сгорание невалидных задач =================

    @Test
    void pendingX_occupiedTarget_directionBurned() {
        TestWorld tw = air();
        TestWorld other = new TestWorld(new int[]{5, 5, 5, 7});
        tw.world.authority().tryPlaceNode(5, 7, other.tree.root);

        TreeNode host = woodHost(tw, 5, 6);
        host.pendingXDirections.add(Direction.up());

        tw.tree.update();

        assertThat(host.pendingXDirections).isEmpty();   // сгорело при разборе залпа
        assertThat(tw.world.getTile(5, 7).getOccupantNode()).isSameAs(other.tree.root);
        assertThat(tw.nodeAt(5, 7)).isNull();
    }

    @Test
    void pendingX_waterTile_directionBurned() {
        TestWorld tw = air();
        tw.world.getTile(5, 7).hasWater = true;

        TreeNode host = woodHost(tw, 5, 6);
        host.pendingXDirections.add(Direction.up());

        tw.tree.update();

        assertThat(host.pendingXDirections).isEmpty();
        assertThat(tw.nodeAt(5, 7)).isNull();
    }

    @Test
    void pendingX_soilAirBoundary_directionBurned() {
        // (4,6) помечен почвой; хост в воздухе (5,6) смотрит влево
        TestWorld tw = new TestWorld(new int[]{5, 5, 4, 6});
        TreeNode host = woodHost(tw, 5, 6);
        host.pendingXDirections.add(6); // влево

        tw.tree.update();

        assertThat(host.pendingXDirections).isEmpty();
        assertThat(tw.nodeAt(4, 6)).isNull();
    }

    @Test
    void pendingX_outOfWorld_directionBurned() {
        TestWorld tw = air();
        TreeNode host = woodHost(tw, 99, 99);   // MockWorldGrid(100, 100)
        host.pendingXDirections.add(Direction.up());

        tw.tree.update();

        assertThat(host.pendingXDirections).isEmpty();
    }

    // ================= граница поколения =================

    @Test
    void pendingX_blockedByActiveBud_deferred() {
        TestWorld tw = air();
        TreeNode host = woodHost(tw, 5, 6);
        tw.spawnBud(6, 6, Direction.up(), "F");   // активная ветка кроны
        host.pendingXDirections.add(Direction.up());

        tw.tree.update();

        assertThat(host.pendingXDirections).hasSize(1);
        assertThat(tw.nodeAt(5, 7)).isNull();
    }

    /** Залп стартует в том же тике, в котором завершилась последняя ветка. */
    @Test
    void pendingX_startsInSameTickAsLastBranchEnds() {
        TestWorld tw = air();
        TreeNode host = woodHost(tw, 5, 6);
        host.pendingXDirections.add(2);              // вправо, в (6,6)
        tw.spawnBud(8, 8, Direction.up(), "F");      // ветка текущего поколения

        tw.tree.update();      // почка (8,8) растёт: F → WOOD + почка (8,9)
        assertThat(host.pendingXDirections).hasSize(1);

        tw.tree.update();      // почка (8,9) завершается → поколение кончилось
        assertThat(tw.nodeAt(6, 6)).isNotNull();     // залп в этом же тике
        assertThat(host.pendingXDirections).isEmpty();
    }

    @Test
    void pendingX_rootsDoNotWaitForCrown() {
        // (5,4) и (5,3) — почва; корень дерева в (5,5)
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 4, 5, 3});

        TreeNode rootHost = woodHost(tw, 5, 4);      // в почве
        rootHost.pendingXDirections.add(Direction.down());   // → (5,3)

        TreeNode aerialHost = woodHost(tw, 6, 6);    // в воздухе
        aerialHost.pendingXDirections.add(Direction.up());   // → (6,7)

        tw.spawnBud(8, 8, Direction.up(), "F");      // активная ветка кроны

        tw.tree.update();

        // Корни не ждут крону: их залп разобран
        assertThat(tw.nodeAt(5, 3)).isNotNull();
        assertThat(rootHost.pendingXDirections).isEmpty();
        // А крона ждёт свою ветку
        assertThat(aerialHost.pendingXDirections).hasSize(1);
    }

    @Test
    void pendingX_aerialGrowthDisabled_notStarted() {
        TestWorld tw = air();
        TreeNode host = woodHost(tw, 5, 6);
        host.pendingXDirections.add(Direction.up());

        // Стресс-гейт: кроне расти нельзя в этом тике
        tw.tree.growth.growFiltered(false, true, Tree.StressType.NONE);

        assertThat(host.pendingXDirections).hasSize(1);
        assertThat(tw.nodeAt(5, 7)).isNull();
    }

    /**
     * Уже начатый залп тоже обязан ждать стресс: иначе дерево под ENERGY/WATER
     * продолжало бы тратить бюджет на X-побеги, обходя гейт.
     */
    @Test
    void pendingX_activeWave_waitsUnderStress() {
        TestWorld tw = air();
        TreeNode host = woodHost(tw, 5, 6);
        for (int dir = 0; dir < Direction.COUNT; dir++) {
            host.pendingXDirections.add(dir);
        }

        // Первый тик: залп начат, но бюджет разобрал только часть направлений
        tw.tree.growth.growFiltered(true, true, Tree.StressType.NONE);
        int pendingAfterStart = host.pendingXDirections.size();
        long budsAfterStart = countBuds(tw);
        assertThat(pendingAfterStart).isGreaterThan(0);

        // Крона под стрессом: залп не должен продвигаться
        tw.tree.growth.growFiltered(false, true, Tree.StressType.ENERGY);

        assertThat(host.pendingXDirections).hasSize(pendingAfterStart);
        assertThat(countBuds(tw)).isEqualTo(budsAfterStart);
    }

    // ================= фаза DISPATCH: заморозка =================

    /**
     * Ключевое свойство поколения: BUD-ы, созданные залпом, не растут, пока
     * залп не разобран целиком. Иначе ветки одного поколения стартовали бы
     * в разные тики и форма зависела бы от порядка разбора.
     */
    @Test
    void pendingX_salvoBudsWaitForWholeSalvo() {
        TestWorld tw = air();
        TreeNode host = woodHost(tw, 5, 6);
        for (int dir : new int[]{0, 1, 2, 3, 5, 6}) {   // 6 валидных направлений
            host.pendingXDirections.add(dir);
        }

        // Тик 1: пул = 3 задачи, созданы 3 BUD-а, 3 направления остались
        tw.tree.growth.growFiltered(true, true, Tree.StressType.NONE);
        assertThat(countBuds(tw)).isEqualTo(3);
        assertThat(countWood(tw)).isEqualTo(2);          // только корень + хост
        assertThat(host.pendingXDirections).hasSize(3);

        // Тик 2: залп доразобран; созданные BUD-ы всё ещё заморожены
        tw.tree.growth.growFiltered(true, true, Tree.StressType.NONE);
        assertThat(countBuds(tw)).isEqualTo(6);
        assertThat(countWood(tw)).isEqualTo(2);          // ни одна ветка не тронулась
        assertThat(host.pendingXDirections).isEmpty();

        // Тик 3: фаза сменилась — заморозка снята, ветки пошли в рост
        tw.tree.growth.growFiltered(true, true, Tree.StressType.NONE);
        assertThat(countWood(tw)).isGreaterThan(2);
    }

    /**
     * Залп больше бюджета разбирается порциями: хвост остаётся на узлах
     * (никакой отдельной очереди), а не теряется.
     */
    @Test
    void pendingX_waveLimitedByGrowSlots() {
        TestWorld tw = air();
        TreeNode host = woodHost(tw, 5, 6);
        for (int dir = 0; dir < Direction.COUNT; dir++) {
            host.pendingXDirections.add(dir);
        }

        tw.tree.growth.growFiltered(true, true, Tree.StressType.NONE);

        // 8 направлений, одно (вниз, в (5,5)) сгорело сразу; разобрано 3
        assertThat(countBuds(tw)).isEqualTo(3);
        assertThat(host.pendingXDirections).hasSize(Direction.COUNT - 1 - 3);
    }

    // ================= изоляция деревьев =================

    @Test
    void pendingX_phasesArePerTree() {
        MockWorldGrid world = new MockWorldGrid(100, 100);
        Tree tree1 = newTree(world, 10, 10);
        Tree tree2 = newTree(world, 20, 20);

        TreeNode host1 = attachWood(tree1, world, 10, 11);
        TreeNode host2 = attachWood(tree2, world, 20, 21);
        host1.pendingXDirections.add(Direction.up());
        host2.pendingXDirections.add(Direction.up());

        // Тик только для первого дерева
        tree1.growth.growFiltered(true, true, Tree.StressType.NONE);

        assertThat(host1.pendingXDirections).isEmpty();
        assertThat(tree1.allNodes.stream().filter(TreeNode::isBud).count()).isEqualTo(1);

        // Второе дерево не тронуто: ни залпа, ни BUD-а
        assertThat(host2.pendingXDirections).hasSize(1);
        assertThat(tree2.allNodes.stream().filter(TreeNode::isBud).count()).isZero();
    }

    /** Хост, выпавший из дерева, просто перестаёт учитываться — задачи нет. */
    @Test
    void pendingX_removedHost_isIgnored() {
        TestWorld tw = air();
        TreeNode host = woodHost(tw, 5, 6);
        host.pendingXDirections.add(Direction.up());

        tw.tree.removeNode(host);

        tw.tree.growth.growFiltered(true, true, Tree.StressType.NONE);

        assertThat(tw.nodeAt(5, 7)).isNull();
        TreeInvariants.verify(tw.tree);   // никаких orphan-узлов
    }

    // ================= хост без программы роста =================

    /**
     * Корень дерева — единственный узел с пустым правилом. X-побег от него
     * дал бы BUD без символов (через тик — WOOD), поэтому задача сгорает,
     * не тратя ни тайла, ни growCost.
     */
    @Test
    void pendingX_fromRulelessHost_burnedWithoutCost() {
        TestWorld tw = air();
        TreeNode root = tw.tree.root;
        assertThat(root.ruleString).isEmpty();

        root.pendingXDirections.add(Direction.up());
        float energyBefore = tw.pool.energy;
        float waterBefore = tw.pool.water;
        float mineralsBefore = tw.pool.minerals;

        tw.tree.growth.growFiltered(true, true, Tree.StressType.NONE);

        assertThat(root.pendingXDirections).isEmpty();
        assertThat(tw.nodeAt(5, 6)).isNull();
        assertThat(tw.pool.energy).isEqualTo(energyBefore);
        assertThat(tw.pool.water).isEqualTo(waterBefore);
        assertThat(tw.pool.minerals).isEqualTo(mineralsBefore);
    }

    @Test
    void pendingX_fromRoot_burnedOnUpdate() {
        TestWorld tw = air();
        tw.tree.root.pendingXDirections.add(Direction.up());

        tw.tree.update();

        assertThat(tw.tree.root.pendingXDirections).isEmpty();
        assertThat(tw.nodeAt(5, 6)).isNull();
    }

    // ================= helpers =================

    private static Tree newTree(MockWorldGrid world, int x, int y) {
        Tree tree = new Tree(Genome.defaultGenome(), x, y, world.getTile(x, y), world,
            new ResourcePool(1000, 1000, 1000), new RandomSource(42L));
        assertTrue(world.authority().tryPlaceNode(x, y, tree.root));
        return tree;
    }

    private static TreeNode attachWood(Tree tree, MockWorldGrid world, int x, int y) {
        TreeNode node = TestNodes.create(tree, tree.root, CellType.WOOD,
            world.getTile(x, y), x, y, Direction.up(), false, false, "F");
        assertTrue(world.authority().tryPlaceNode(x, y, node));
        tree.allNodes.add(node);
        return node;
    }
}
