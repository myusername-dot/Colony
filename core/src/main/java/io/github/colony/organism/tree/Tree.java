package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldGrid;
import io.github.colony.organism.genome.Genome;
import io.github.colony.random.RandomSource;

import java.util.ArrayList;
import java.util.List;

/**
 * Дерево — организм с геномом, пулом ресурсов и списком узлов.
 * <p>
 * Один тик ({@link #update()}) идёт в таком порядке:
 * <ol>
 *   <li>пересчёт стресса ({@link TreeMetabolism#updateStress()});</li>
 *   <li>сбор воды/минералов корнями и фотосинтез листьев;</li>
 *   <li>содержание узлов и листьев ({@code payUpkeep});</li>
 *   <li>рост кроны и корней ({@link TreeGrowth});</li>
 *   <li>старение листьев и созревание плодов;</li>
 *   <li>проверка смерти (энергия/вода/минералы/возраст).</li>
 * </ol>
 * Ресурсы дерева замкнуты с миром: вода уходит в дождевой бак,
 * минералы — в ткани и после смерти возвращаются в почву.
 */
public class Tree {

    private final WorldGrid world;
    public final RandomSource rng;

    public final TreeReproduction reproduction;

    public final TreeMetabolism metabolism;
    public final TreeGrowth growth;

    public final Genome genome;
    public final ResourcePool pool;
    public final TreeNode root;
    public int age = 0;
    public boolean isMature = false;
    public boolean alive = true;

    /**
     * Минералы, вложенные в ткани (рост). Вода в теле не копится: она
     * транспирируется в дождевой бак сразу. При смерти всё это вернётся
     * в почву — так минеральный баланс мира остаётся замкнутым.
     */
    /**
     * Минералы, израсходованные на метаболизм. Не возвращаются в почву
     * сразу (это было бы неестественно) — хранятся в тканях и уходят в
     * почву вместе с остальной массой при смерти дерева.
     */
    public float wasteMinerals = 0f;
    public float bodyMinerals = 0f;

    /** Сколько тиков подряд энергия на нуле, прежде чем дерево погибнет. */
    public static final int ENERGY_GRACE_TICKS = 2;
    public static final int MINERAL_AND_WATER_GRACE_TICKS = 10;
    private int zeroEnergyTicks = 0;
    private int zeroMineralAndWaterTicks = 0;

    public final TreeLeaves leavesLogic;

    /**
     * Все узлы организма (для быстрого обхода).
     */
    public final List<TreeNode> allNodes = new ArrayList<>();

    /**
     * Все листья организма.
     */
    public final List<Leaf> leaves = new ArrayList<>();

    public final List<Fruit> fruits = new ArrayList<>();
    public final List<Seed> pendingSeeds = new ArrayList<>();

    public final TreeLogger logger;

    /**
     * Типы стресса. В зависимости от типа — разное поведение.
     */
    public enum StressType {
        /**
         * Нет стресса. Дерево растёт нормально, восстанавливает листья редко.
         */
        NONE,

        /**
         * Мало энергии. Дерево:
         * - восстанавливает листья (быстро);
         * - замедляет рост.
         */
        ENERGY,

        /**
         * Мало воды. Дерево:
         * - сбрасывает листья (снижает транспирацию);
         * - замедляет рост.
         */
        WATER,

        /**
         * Мало минералов. Дерево:
         * - приоритет — рост корней;
         * - замедление роста кроны.
         */
        MINERALS
    }

    public Tree(Genome genome, int rootX, int rootY, EnvironmentTile tile, WorldGrid world,
                ResourcePool startingPool, RandomSource rng) {
        this.logger = new TreeLogger(this);
        this.genome = genome;
        this.pool = startingPool;
        this.world = world;
        this.rng = rng;
        this.reproduction = new TreeReproduction(this, world);
        this.metabolism = new TreeMetabolism(this, world);
        this.growth = new TreeGrowth(this, world);
        // Корень — единственный узел без программы роста: пустая строка, а не null.
        // Так не нужно ветвить проверки на null, а X-побег от корня отсекается
        // в GrowthCommitter.hasGrowthProgram (направление сгорает без затрат).
        this.root = new TreeNode(this, tile, null, WoodState.INSTANCE,
            rootX, rootY, Direction.up(), false, false, "");
        this.leavesLogic = new TreeLeaves(this, world);
        allNodes.add(root);
    }

    public void addNode(TreeNode node) {
        allNodes.add(node);
    }

    public TreeNode spawnInitialBud(EnvironmentTile tile, int gx, int gy, int direction, String rule) {
        if (tile == null || tile.getOccupantNode() != null) return null;
        if (rule == null) { System.err.println("spawnInitialBud: rule is null!"); return null; }
        TreeNode bud = TreeNode.createBud(this, root, tile, gx, gy, direction,
            rule, 0, false, tile.isSoil);   // без currentXHost
        allNodes.add(bud);
        return bud;
    }

    static java.util.Map<Integer, Integer> buildBracketPairs(String rule) {
        java.util.Map<Integer, Integer> pairs = new java.util.HashMap<>();
        if (rule == null) return new java.util.HashMap<>();  // ← защита
        java.util.Deque<Integer> stack = new java.util.ArrayDeque<>();
        for (int i = 0; i < rule.length(); i++) {
            char c = rule.charAt(i);
            if (c == '[') stack.push(i);
            else if (c == ']') {
                if (!stack.isEmpty()) {
                    int open = stack.pop();
                    pairs.put(open, i);
                }
            }
        }
        return pairs;
    }

    /**
     * Удалить узел из организма (например, погибший BUD).
     */
    public void removeNode(TreeNode node) {
        if (node.parent != null) {
            for (TreeNode child : new ArrayList<>(node.children)) {
                child.parent = node.parent;
                node.parent.children.add(child);
            }
        }
        node.detachFromParent();
        node.children.clear();
        if (node.tile != null) {
            world.authority().releaseNode(node.gridX, node.gridY, node);   // было: node.tile.occupantNode = null
            node.tile = null;
        }
        allNodes.remove(node);
    }

    // ================= ФАЗА 3: РОСТ =================

    public void update() {
        age++;

        metabolism.updateStress();
        Tree.StressType stress = metabolism.getCurrentStress();

        metabolism.collectResources();
        metabolism.payUpkeep();

        leavesLogic.updateLeafSlotCooldowns();

        isMature = genome.epigenetics.isMature(age, allNodes.size());

        boolean growIfIsMature = !isMature || rng.world.nextFloat() >= genome.epigenetics.postMaturityGrowthSlowdown;
        // Реакция на стресс плавная: чем сильнее давление, тем меньше шанс роста
        float stressSeverity = metabolism.getStressSeverity();

        boolean growCrown;
        boolean growRoots = rng.world.nextFloat() >= genome.epigenetics.rootGrowthSlowdown;

        float stressChance = genome.epigenetics.stressGrowthSlowdown * stressSeverity;
        switch (stress) {
            case ENERGY:
                // Энергии мало — быстрее восстанавливаем листья, рост тормозим.
                // Всасывание при этом тоже сжимается (TreeMetabolism#storageReserveScale):
                // дерево не делает запасов, пока не восстановит энергобаланс.
                leavesLogic.recoverSlots(true);
                growCrown = growIfIsMature && rng.world.nextFloat() >= stressChance;
                growRoots = growRoots && growIfIsMature && rng.world.nextFloat() >= stressChance;
                break;
            case WATER:
            case MINERALS:
                // Воды мало — сбрасываем листья, корни растут охотнее кроны
                leavesLogic.recoverSlots(false);
                growCrown = growIfIsMature && rng.world.nextFloat() >= stressChance;
                growRoots = growRoots && growIfIsMature;
                break;
            case NONE:
            default:
                leavesLogic.recoverSlots(false);
                growCrown = growIfIsMature;
                growRoots = growRoots && growIfIsMature;
                break;
        }
        growth.growFiltered(growCrown, growRoots, stress);

        // X-побеги (pendingXDirections) разбираются в TreeGrowth.dispatchXPhases:
        // их бюджет и стресс-гейты общие с F, но залп идёт отдельной фазой.
        leavesLogic.updateLeaves();
        reproduction.updateFruits();

        // Энергия на нуле — не мгновенная смерть: дерево могло потратить
        // всё на рост и ещё способно восстановиться фотосинтезом.
        if (pool.energy <= 0f) zeroEnergyTicks++; else zeroEnergyTicks = 0;
        if (pool.water <= 0f || pool.minerals <= 0f) zeroMineralAndWaterTicks++; else zeroMineralAndWaterTicks = 0;
        if (zeroEnergyTicks > ENERGY_GRACE_TICKS || zeroMineralAndWaterTicks > MINERAL_AND_WATER_GRACE_TICKS ||
            age >= genome.epigenetics.maxOrganismAge) {
            alive = false;
        }

        for (TreeNode node : allNodes) {
            node.age++;
        }

        logger.logTreeTick();
        if (TreeInvariants.DEBUG_VERIFY) {
            TreeInvariants.verify(this);
        }
    }

    /**
     * Освободить ресурсы дерева: тайлы, листья, плоды.
     * <p>
     * Замкнутый баланс: вода пула уходит в дождевой бак (транспирация),
     * минералы пула и тканей — в почву (разложение). Корни и ствол отдают
     * на своём тайле, крона «падает» на первый почвенный тайл колонки.
     */
    public void dispose() {
        if (pool.water > 0f) {
            world.waterCycle().evaporate(pool.water / genome.epigenetics.waterUnitScale);
            pool.water = 0f;
        }

        float mineralsToReturn = pool.minerals + bodyMinerals + wasteMinerals;
        pool.minerals = 0f;
        bodyMinerals = 0f;
        wasteMinerals = 0f;

        for (Leaf leaf : leaves) {
            mineralsToReturn += leaf.mineralContent;
        }
        for (Fruit fruit : fruits) {
            mineralsToReturn += fruit.storedMinerals;
            if (fruit.storedWater > 0f) {
                world.waterCycle().evaporate(fruit.storedWater / genome.epigenetics.waterUnitScale);
                fruit.storedWater = 0f;
            }
        }

        if (mineralsToReturn > 0f) {
            int nodes = allNodes.size();
            if (nodes > 0) {
                float share = mineralsToReturn / nodes;
                for (TreeNode node : allNodes) {
                    int[] target = depositTargetXY(node);
                    if (target != null) depositSpread(target[0], target[1], share);
                }
            }
        }

        for (TreeNode node : allNodes) {
            if (node.tile != null) {
                world.authority().releaseNode(node.gridX, node.gridY, node);
                node.tile = null;
            }
        }
        for (Leaf leaf : leaves) {
            world.authority().releaseLeaf(leaf.gridX, leaf.gridY, leaf);
        }
        for (Fruit fruit : fruits) {
            world.authority().releaseFruit(fruit.gridX, fruit.gridY, fruit);
        }
        allNodes.clear();
        pendingSeeds.clear();
        leaves.clear();
        fruits.clear();
    }

    /**
     * Разложить порцию по тайлу и его почвенным соседям, чтобы масса
     * не сваливалась кучей в одну клетку (иначе на карте видны вспышки
     * и «лучи» из переполненных тайлов).
     */
    private void depositSpread(int gx, int gy, float amount) {
        EnvironmentTile target = world.getTile(gx, gy);
        if (target == null || !target.isSoil) return;

        EnvironmentTile left = world.getTile(gx - 1, gy);
        EnvironmentTile right = world.getTile(gx + 1, gy);
        boolean hasLeft = left != null && left.isSoil;
        boolean hasRight = right != null && right.isSoil;
        int parts = 1 + (hasLeft ? 1 : 0) + (hasRight ? 1 : 0);
        float part = amount / parts;

        target.addMinerals(part);
        if (hasLeft) left.addMinerals(part);
        if (hasRight) right.addMinerals(part);
    }

    /** Куда падает масса узла: корни — на месте, крона — на поверхность почвы. */
    private int[] depositTargetXY(TreeNode node) {
        if (node.tile != null && node.tile.isSoil) return new int[]{node.gridX, node.gridY};
        for (int y = node.gridY; y >= 0; y--) {
            EnvironmentTile tile = world.getTile(node.gridX, y);
            if (tile != null && tile.isSoil) return new int[]{node.gridX, y};
        }
        return null;
    }

    // Deprecated: используй leavesLogic.createLeaf
    @Deprecated
    public Leaf createLeaf(TreeNode node, int leafDir) {
        return leavesLogic.createLeaf(node, leafDir);
    }

    public WorldGrid getWorld() {
        return world;
    }

    public int nodeCount() {
        return allNodes.size();
    }
}
