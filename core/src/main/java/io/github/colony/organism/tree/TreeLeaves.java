package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldGrid;

import java.util.*;

/**
 * Логика листьев дерева: создание, старение, смерть, восстановление.
 * <p>
 * НЕ хранит список листьев — он в Tree.leaves (это данные дерева).
 * НЕ управляет ресурсами напрямую — использует tree.pool.
 * НЕ управляет затенением — это LightSystem.
 * <p>
 * Ответственность:
 * - createLeaf  — создать лист на узле в направлении;
 * - updateLeaves — старение, смерть, возврат минералов;
 * - recoverLeaves — восстановление отпавших листьев из слотов;
 * - updateLeafSlotCooldowns — уменьшение regrowCooldown у слотов.
 */
public class TreeLeaves {

//    /** Во сколько раз запас энергии должен превышать цену листа. */
//    public static final float LEAF_ENERGY_RESERVE = 3f;

    private final Tree tree;
    private final WorldGrid world;

    private final Random rnd;

    public TreeLeaves(Tree tree, WorldGrid world) {
        this.tree = tree;
        this.world = world;
        this.rnd = tree.rng.world;
    }

    /**
     * Создать лист на узле в направлении leafDir (0-7).
     * <p>
     * Слот должен быть создан заранее (в growLeaf).
     * Если слот занят или условия не позволяют — вернуть null.
     */
    public Leaf createLeaf(TreeNode node, int leafDir) {
        TreeNode physicalNode = LSystemInterpreter.resolvePhysical(node);
        if (physicalNode == null) {
            System.err.println("createLeaf: physicalNode == null");
            return null;
        }

        // Лимит на узел: считаем занятые слоты
        int count = 0;
        for (TreeNode.RegrowSlot slot : physicalNode.regrowSlots) {
            if (slot.isOccupied) count++;
        }
        if (count >= tree.genome.epigenetics.maxLeavesPerNode) return null;

        // Слот должен быть создан (в growLeaf)
        TreeNode.RegrowSlot slot = physicalNode.getSlot(leafDir);
        if (slot.isOccupied) return null;

        int lx = physicalNode.gridX + Direction.DX[leafDir];
        int ly = physicalNode.gridY + Direction.DY[leafDir];

        EnvironmentTile tile = world.getTile(lx, ly);
        if (tile == null) return null;
        if (tile.isSoil || tile.hasWater) return null;
        if (tile.getOccupantLeaf() != null || tile.getOccupantFruit() != null) return null;   // геттеры

        // Жёсткого порога по свету нет: лист в тени создать можно, но работать
        // он будет хуже (см. TreeMetabolism#collectResources). Иначе сеянец под
        // сомкнутым пологом не может сделать ни одного листа и гибнет, так и не
        // получив шанса на просвет. В полной темноте лист — чистый убыток.
        if (tile.availableLight <= 0.01f) return null;

        float energyCost  = tree.genome.epigenetics.growCostEnergy * 0.3f;
        float waterCost   = tree.genome.epigenetics.growCostWater * 0.5f;
        float mineralCost = tree.genome.epigenetics.leafMineralContent;
        if (!tree.pool.trySpend(energyCost, waterCost, mineralCost)) return null;

        // Замкнутый баланс: вода листа транспирируется в бак сразу,
        // минералы остаются в листе и вернутся в почву при его смерти
        tree.getWorld().waterCycle().evaporate(waterCost / tree.genome.epigenetics.waterUnitScale);

        Leaf leaf = new Leaf(physicalNode, lx, ly, leafDir, tree.genome);
        if (!world.authority().tryPlaceLeaf(lx, ly, leaf))
            throw new IllegalStateException("!world.authority().tryPlaceLeaf(lx, ly, leaf)");
        tree.leaves.add(leaf);

        slot.isOccupied = true;
        slot.regrowCooldown = 0;
        return leaf;
    }

    public void updateLeaves() {
        Iterator<Leaf> it = tree.leaves.iterator();
        while (it.hasNext()) {
            Leaf leaf = it.next();
            leaf.age++;

            if (leaf.isDead()) {
                // Лист падает на поверхность и отдаёт минералы в почву
                // (а не в воздушный тайл, иначе ресурс пропадает)
                EnvironmentTile ground = groundBelow(leaf.gridX, leaf.gridY);
                if (ground != null) {
                    ground.addMinerals(leaf.mineralContent);
                }
                world.authority().releaseLeaf(leaf.gridX, leaf.gridY, leaf);

                TreeNode.RegrowSlot slot = leaf.attachedTo.getSlot(leaf.direction);
                slot.isOccupied = false;
                slot.regrowCooldown = tree.genome.epigenetics.regrowDelay;
                it.remove();
            }
        }
    }

    /**
     * Восстановить свободные слоты (листья или фрукты).
     * <p>
     * Шанс — на узел (один раз за тик). Если шанс сработал — перебираем
     * слоты узла (перемешано) и пытаемся создать лист или фрукт в первом
     * валидном слоте. Если создать не удалось — переходим к следующему слоту.
     */
    public void recoverSlots(boolean fastRecover) {
        float chance = fastRecover
            ? tree.genome.epigenetics.stressRegrowChance
            : tree.genome.epigenetics.normalRegrowChance;

        for (TreeNode node : tree.allNodes) {
            if (!node.isWood()) continue;
            if (node.isInSoilContext) continue;

            // Шанс на узел (один раз)
            if (rnd.nextFloat() >= chance) continue;

            // Перебираем слоты узла (перемешано)
            List<TreeNode.RegrowSlot> slots = new ArrayList<>(node.regrowSlots);
            Collections.shuffle(slots, rnd);
            boolean canFruit = tree.isMature
                && tree.fruits.size() < tree.genome.epigenetics.maxFruitingNodes
                && rnd.nextFloat() < tree.genome.epigenetics.fruitChance;

            for (TreeNode.RegrowSlot slot : slots) {
                if (slot.isOccupied || slot.regrowCooldown > 0) continue;

                // Решение: лист или фрукт
                boolean created;
                if (canFruit) {
                    created = tree.reproduction.createFruit(node, slot.direction) != null;
                } else {
                    created = createLeaf(node, slot.direction) != null;
                }
                if (created) break;  // один объект на узел за тик
            }
        }
    }

    public void updateLeafSlotCooldowns() {
        for (TreeNode node : tree.allNodes) {
            for (TreeNode.RegrowSlot slot : node.regrowSlots) {
                if (slot.regrowCooldown > 0) slot.regrowCooldown--;
            }
        }
    }

    /** Первый почвенный тайл вниз по колонке — куда падает лист. */
    private EnvironmentTile groundBelow(int gx, int gy) {
        for (int y = gy; y >= 0; y--) {
            EnvironmentTile tile = world.getTile(gx, y);
            if (tile != null && tile.isSoil) return tile;
        }
        return null;
    }
}
