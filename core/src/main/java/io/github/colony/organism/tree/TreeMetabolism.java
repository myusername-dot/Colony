package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldGrid;
import io.github.colony.organism.genome.EpigeneticChromosome;

/**
 * Метаболизм дерева: сбор ресурсов, трата, стресс.
 * Отвечает за экономику и состояние стресса.
 * <p>
 * <b>Всасывание управляется дефицитом, а не наличием ресурса.</b>
 * Корни за тик забирают не больше, чем нужно для пополнения целевого
 * запаса ({@link EpigeneticChromosome#storageMultiplier}). Без этого
 * на богатой почве дерево качало воду и минералы «впрок»: энергозатраты
 * на всасывание и транспорт пропорциональны объёму, поэтому сеянец
 * на плодородной почве умирал от нехватки энергии при полном пуле
 * воды и минералов.
 */
public class TreeMetabolism {

    /** Нижняя граница доли целевого запаса под энергетическим стрессом. */
    private static final float MIN_STORAGE_RESERVE_SCALE = 0.05f;

    private final Tree tree;
    private final WorldGrid world;

    private float accumulatedUptakeEnergyCost = 0f;

    /** Стресс: давления по ресурсам, доминирующий тип и его сила. */
    private final TreeStress stress;

    public TreeMetabolism(Tree tree, WorldGrid world) {
        this.tree = tree;
        this.world = world;
        this.stress = new TreeStress(tree);
    }

    public Tree.StressType getCurrentStress() { return stress.current(); }

    /** Коэффициент продуктивности: 1.0 в норме, ниже — при угнетении. */
    public float vigor() { return stress.vigor(); }

    /** Сглаженная сила стресса (0 — норма, 1 — предел). */
    public float getStressSeverity() { return stress.severity(); }

    /**
     * Пересчитать стресс и продуктивность.
     */
    public void updateStress() {
        stress.update();
    }

    /**
     * Фаза сбора: корни всасывают, листья фотосинтезируют.
     */
    public void collectResources() {
        accumulatedUptakeEnergyCost = 0f;

        // Корни: спрос на этот тик = дефицит до целевого запаса.
        // waterScale/mineralScale делят этот дефицит между всеми корнями,
        // поэтому суммарное всасывание не превышает потребность.
        int roots = countUptakeRoots();
        float waterScale = 1f;
        float mineralScale = 1f;
        if (roots > 0) {
            EpigeneticChromosome genes = tree.genome.epigenetics;
            float reserve = storageReserveScale();
            float waterNeed = Math.max(0f, waterStorageCap() * reserve - tree.pool.water);
            float mineralNeed = Math.max(0f, mineralStorageCap() * reserve - tree.pool.minerals);

            float penalty = genes.neighborUptakePenalty;
            float waterPerRoot = genes.rootWaterUptakeRate * genes.waterUnitScale * (1f + 4f * penalty);
            float mineralPerRoot = genes.rootMineralUptakeRate * (1f + 4f * penalty);

            waterScale = clamp01(waterNeed / (roots * Math.max(waterPerRoot, 1e-6f)));
            mineralScale = clamp01(mineralNeed / (roots * Math.max(mineralPerRoot, 1e-6f)));
        }

        for (TreeNode node : tree.allNodes) {
            if (node.tile == null) continue;
            if (node.isRoot()) {
                collectFromRoot(node, waterScale, mineralScale);
            }
        }

        // Фотосинтез листьев
        for (Leaf leaf : tree.leaves) {
            EnvironmentTile tile = world.getTile(leaf.gridX, leaf.gridY);
            if (tile == null) continue;
            leaf.updateEfficiency(tree.genome);
            leaf.structuralEfficiency = leaf.efficiency * vigor();
            float k = 0.5f;
            float light = tile.availableLight;
            float lightFactor = light / (light + k);
            // minLeafLight — не жёсткий порог появления листа, а точка
            // светового насыщения: ниже неё эффективность падает линейно,
            // поэтому теневыносливый сеянец выживает под пологом, а светолюбивый
            // там просто не окупает лист.
            float minLight = tree.genome.epigenetics.minLeafLight;
            if (minLight > 0f && light < minLight) lightFactor *= light / minLight;
            leaf.photosyntheticEfficiency = leaf.structuralEfficiency * lightFactor;
            float produced = leaf.photosynthesisRate * leaf.photosyntheticEfficiency;
            tree.pool.energy += produced;
        }
    }

    /**
     * @param waterScale   доля скорости всасывания воды (0..1), общая на тик
     * @param mineralScale доля скорости всасывания минералов (0..1)
     */
    private void collectFromRoot(TreeNode node, float waterScale, float mineralScale) {
        if (node.tile == null) return;
        if (!node.tile.isSoil) return;
        // Подводная почва — граница вне баланса: пить из неё нельзя,
        // иначе вода появляется в пуле, не убыв из учитываемой почвы
        if (node.gridY <= world.soilFloor()) return;
        // Вторая граница: левее первой суши (под океаном) корни не работают
        if (node.gridX < world.plantZoneMinX()) return;

        if (waterScale <= 0f && mineralScale <= 0f) return;

        node.localMinerals = node.tile.availableMinerals;

        float waterGain = 0f;
        float mineralGain = 0f;

        float waterRate = tree.genome.epigenetics.rootWaterUptakeRate * waterScale;
        float mineralRate = tree.genome.epigenetics.rootMineralUptakeRate * mineralScale;

        float takenHumidity = Math.min(node.tile.water, waterRate);
        node.tile.water -= takenHumidity;
        // Замкнутый баланс: вода переходит в пул 1:1 (без множителя),
        // иначе цикл воды не сходится
        waterGain += takenHumidity * tree.genome.epigenetics.waterUnitScale;

        node.localHumidity = node.tile.water;

        float takenMinerals = Math.min(node.tile.availableMinerals, mineralRate);
        node.tile.availableMinerals -= takenMinerals;
        mineralGain += takenMinerals;

        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        float penalty = tree.genome.epigenetics.neighborUptakePenalty;
        for (int[] d : dirs) {
            int nx = node.gridX + d[0];
            int ny = node.gridY + d[1];
            EnvironmentTile neighbor = world.getTile(nx, ny);
            boolean aboveBoundary = ny > world.soilFloor();
            boolean inPlantZone = nx >= world.plantZoneMinX();
            if (neighbor != null && neighbor.isSoil && aboveBoundary && inPlantZone) {
                float nw = Math.min(neighbor.water, waterRate * penalty);
                neighbor.water -= nw;
                waterGain += nw * tree.genome.epigenetics.waterUnitScale;

                float nm = Math.min(neighbor.availableMinerals, mineralRate * penalty);
                neighbor.availableMinerals -= nm;
                mineralGain += nm;
            }
        }

        // после расчёта waterGain / mineralGain, перед добавлением в пул:
        if (node.tile != null) {
            float depth = node.tile.baseDepth;   // 0 у поверхности, растёт вглубь
            // ~50% прироста стоимости на глубине 50, ~100% на глубине 100
            float transportEnergyCost = (waterGain + mineralGain) * depth * 0.03f;
            accumulatedUptakeEnergyCost += transportEnergyCost;
        }

        tree.pool.water += waterGain;
        tree.pool.minerals += mineralGain;

        // НОВОЕ: энергозатраты на всасывание
        accumulatedUptakeEnergyCost += waterGain
            * tree.genome.epigenetics.rootWaterAbsorptionEnergyPerRate
            * tree.genome.epigenetics.rootWaterUptakeRate;
        accumulatedUptakeEnergyCost += mineralGain
            * tree.genome.epigenetics.rootMineralAbsorptionEnergyPerRate
            * tree.genome.epigenetics.rootMineralUptakeRate;
    }

    /** Корни, которые реально могут пить (вне подводной границы). */
    private int countUptakeRoots() {
        int count = 0;
        for (TreeNode node : tree.allNodes) {
            if (node.isRoot() && node.tile != null
                && node.gridY > world.soilFloor()
                && node.gridX >= world.plantZoneMinX()) count++;
        }
        return count;
    }

    /**
     * Целевой запас воды в пуле (в единицах пула).
     * Без «пола»: у сеянца резерв — это его собственный пул из семени,
     * а не бесплатные 40 единиц сверху.
     */
    public float waterStorageCap() {
        EpigeneticChromosome genes = tree.genome.epigenetics;
        return genes.stressWaterPerNode * tree.allNodes.size() * genes.storageMultiplier;
    }

    /** Целевой запас минералов в пуле. */
    public float mineralStorageCap() {
        EpigeneticChromosome genes = tree.genome.epigenetics;
        return genes.stressMineralPerNode * tree.allNodes.size() * genes.storageMultiplier;
    }

    /**
     * Доля целевого запаса, которую дерево готово держать прямо сейчас.
     * <p>
     * При энергетическом стрессе цель снижается: дерево перестаёт делать
     * запасы «впрок» и тратит энергию только на текущее потребление.
     * Скорость всасывания при этом не падает — иначе стресс отключал бы
     * водоснабжение именно тогда, когда вода нужна для фотосинтеза.
     */
    private float storageReserveScale() {
        if (stress.current() != Tree.StressType.ENERGY) return 1f;
        float cut = tree.genome.epigenetics.stressUptakeCut * stress.severity();
        return Math.max(MIN_STORAGE_RESERVE_SCALE, 1f - cut);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    /**
     * Фаза трат: upkeep всех узлов и листьев.
     */
    public void payUpkeep() {
        float energyCost = 0f;
        float waterCost = 0f;
        float mineralCost = 0f;

        for (TreeNode node : tree.allNodes) {
            switch (node.type()) {
                case WOOD:
                    energyCost += tree.genome.epigenetics.woodUpkeepEnergy;
                    waterCost += tree.genome.epigenetics.woodUpkeepWater;
                    break;
                case ROOT:
                    energyCost += tree.genome.epigenetics.rootUpkeepEnergy;
                    mineralCost += tree.genome.epigenetics.rootUpkeepMinerals;
                    break;
                case BUD:
                case DORMANT_BUD:
                    energyCost += tree.genome.epigenetics.woodUpkeepEnergy * 0.5f;
                    break;
            }
        }

        float sizePenalty = 2f;
        // большое дерево тратит больше ресурсов на поддержание узлов
        float sizeFactor = (float) Math.pow(tree.allNodes.size() / 100f, sizePenalty);
        sizeFactor = Math.max(sizeFactor, 1f);

        energyCost *= sizeFactor;
        waterCost *= sizeFactor;
        mineralCost *= sizeFactor;

        // НОВОЕ: добавить стоимость всасывания (без sizeFactor — она уже per-root)
        energyCost += accumulatedUptakeEnergyCost;
        accumulatedUptakeEnergyCost = 0f;

        float ageFactor = tree.age / 300f; // FIXME 300f?
        float senescenceMultiplier = ageFactor > 0.7f
            ? 1f + 4f * (ageFactor - 0.7f) * (ageFactor - 0.7f) / 0.09f
            : 1f;

        energyCost *= senescenceMultiplier;
        waterCost *= senescenceMultiplier;
        mineralCost *= senescenceMultiplier;

        for (Leaf leaf : tree.leaves) {
            // количество потраченных ресурсов зависит от базовой эффективности фотосинтеза
            // и коэффициента эффективности листа
            // FIXME большой коэффициент photosynthesisRate востребован только из-за неравномерности
            //  трат при потреблении корней воды и минералов, когда копится огромный пулл
            float efficientSpending = (float) Math.pow(leaf.photosynthesisRate / 1.5f, 2f) * leaf.photosyntheticEfficiency;
            // CHECK ME что так сильно влияет на рост; нужно ли списывать энергию?
            //energyCost += tree.genome.epigenetics.leafUpkeepEnergy * (1f + efficientSpending);
            waterCost  += tree.genome.epigenetics.leafUpkeepWater * (1f + efficientSpending);
            mineralCost += tree.genome.epigenetics.leafUpkeepMineral * (1f + efficientSpending);
        }

        float poolWaterBefore = tree.pool.water;
        float poolMineralsBefore = tree.pool.minerals;

        tree.pool.energy -= energyCost;
        tree.pool.water -= waterCost;
        tree.pool.minerals -= mineralCost;

        // FIXME выглядит как вечное списание долгов
        if (tree.pool.energy < 0f) tree.pool.energy = 0f;
        if (tree.pool.water < 0f) tree.pool.water = 0f;
        if (tree.pool.minerals < 0f) tree.pool.minerals = 0f;

        // Замкнутый баланс: вода уходит в дождевой бак (транспирация),
        // минералы возвращаются в почву у корня (корневые выделения)
        float spentWater = Math.min(waterCost, Math.max(0f, poolWaterBefore));
        if (spentWater > 0f) {
            tree.getWorld().waterCycle().evaporate(spentWater / tree.genome.epigenetics.waterUnitScale);
        }
        float spentMinerals = Math.min(mineralCost, Math.max(0f, poolMineralsBefore));
        if (spentMinerals > 0f) {
            // Минералы не «тратятся» — они остаются в тканях и вернутся
            // в почву при разложении дерева (см. Tree.dispose)
            tree.wasteMinerals += spentMinerals;
        }
    }
}
