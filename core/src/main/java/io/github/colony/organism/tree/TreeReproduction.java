package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.organism.genome.Genome;
import io.github.colony.environment.WorldGrid;

import java.util.Iterator;
import java.util.Random;

/**
 * Размножение дерева: плоды и семена.
 * Отделено от Tree, чтобы Tree не знал детали размножения.
 */
public class TreeReproduction {

    /**
     * Сколько тиков плод может голодать, прежде чем дерево его сбросит.
     * Проверка «хватит ли запаса на плод» при закладке убрана: она была
     * ещё одним абсолютным порогом, который мешал размножаться деревьям
     * с небольшим, но достаточным пулом. Плод, который не могут докормить,
     * абортируется и возвращает накопленное в пул.
     */
    private static final int FRUIT_ABORT_TICKS = 15;

    private final Tree tree;
    private final WorldGrid world;
    private final Random rnd;

    public TreeReproduction(Tree tree, WorldGrid world) {
        this.tree = tree;
        this.world = world;
        this.rnd = tree.rng.genetics;
    }

    public Fruit createFruit(TreeNode node, int fruitDir) {
        if (!tree.isMature) return null;
        // Запрет плодов по стрессу убран: это эволюционируемый тормоз, который
        // отбор просто выключал (stressMineralSatisfaction уезжал в ноль)
        if (tree.fruits.size() >= tree.genome.epigenetics.maxFruitingNodes) return null;

        TreeNode physicalNode = LSystemInterpreter.resolvePhysical(node);
        if (physicalNode == null) {
            System.err.println("createFruit: physicalNode == null");
            return null;
        }

        // Слот должен быть создан при росте (в growLeaf)
        TreeNode.RegrowSlot slot = physicalNode.getSlot(fruitDir);
        if (slot.isOccupied) return null;  // уже занят (листом или фруктом)

        int fx = physicalNode.gridX + Direction.DX[fruitDir];
        int fy = physicalNode.gridY + Direction.DY[fruitDir];

        EnvironmentTile tile = world.getTile(fx, fy);
        if (tile == null) return null;
        if (tile.isSoil || tile.hasWater) return null;
        if (tile.getOccupantLeaf() != null || tile.getOccupantFruit() != null) return null;

        Fruit fruit = new Fruit(physicalNode, fx, fy, fruitDir, tree.genome);
        if (!world.authority().tryPlaceFruit(fx, fy, fruit)) return null;   // было: tile.occupantFruit = fruit
        tree.fruits.add(fruit);

        slot.isOccupied = true;
        slot.regrowCooldown = 0;
        return fruit;
    }

    public void updateFruits() {
        Iterator<Fruit> it = tree.fruits.iterator();
        while (it.hasNext()) {
            Fruit fruit = it.next();

            if (fruit.isRipe()) {
                world.authority().releaseFruit(fruit.gridX, fruit.gridY, fruit);
                Genome childGenome = tree.genome.mutate(rnd);
                // Пул семени — ровно то, что плод накопил за созревание
                Seed seed = new Seed(
                    fruit.gridX + 0.5f,
                    fruit.gridY + 0.5f,
                    childGenome,
                    tree,
                    new ResourcePool(fruit.storedEnergy,
                        fruit.storedWater, fruit.storedMinerals)
                );
                tree.pendingSeeds.add(seed);

                // Освободить слот
                TreeNode.RegrowSlot slot = fruit.attachedTo.getSlot(fruit.direction);
                slot.isOccupied = false;
                slot.regrowCooldown = tree.genome.epigenetics.regrowDelay;

                it.remove();
                continue;
            }

            if (tree.pool.trySpend(fruit.costPerTickEnergy,
                fruit.costPerTickWater,
                fruit.costPerTickMinerals)) {
                // Ресурсы копятся в плоде и перейдут в семя (не из воздуха)
                fruit.storedEnergy += fruit.costPerTickEnergy;
                fruit.storedWater += fruit.costPerTickWater;
                fruit.storedMinerals += fruit.costPerTickMinerals;
                fruit.ripeTicksLeft--;
                fruit.failedFeedTicks = 0;
            } else if (++fruit.failedFeedTicks > FRUIT_ABORT_TICKS) {
                // Дерево не может докормить плод: сбрасываем его и возвращаем
                // накопленное в пул, иначе плод навсегда занимает слот и
                // блокирует и листья, и следующие плоды.
                tree.pool.add(fruit.storedEnergy, fruit.storedWater, fruit.storedMinerals);
                fruit.storedEnergy = 0f;
                fruit.storedWater = 0f;
                fruit.storedMinerals = 0f;
                world.authority().releaseFruit(fruit.gridX, fruit.gridY, fruit);
                TreeNode.RegrowSlot slot = fruit.attachedTo.getSlot(fruit.direction);
                slot.isOccupied = false;
                slot.regrowCooldown = tree.genome.epigenetics.regrowDelay;
                it.remove();
            }
        }
    }
}
