package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.organism.genome.Genome;

public final class LSystemInterpreter {

    private LSystemInterpreter() {}

    public static boolean stepBud(TreeNode node) {
        BudState bud = node.budState();      // ← замена assertIsBud: типизированный доступ
        if (!node.isGrowing()) {
            return endBud(node, node.owner);
        }

        char symbol = node.currentBudSymbol();
        Tree tree = node.owner;
        Genome genome = tree.genome;

        switch (symbol) {
            case 'F': return growForward(node, genome, tree);
            case '+': node.direction = Direction.rotate(node.direction, 1); bud.advance(); return true;
            case '-': node.direction = Direction.rotate(node.direction, -1); bud.advance(); return true;
            case '[': return branch(node, tree);
            case ']': return endBud(node, tree);
            case 'L': return growLeaf(node, genome, tree);
            case 'X': return placeX(node, tree);
            default:  bud.advance(); return true;
        }
    }

    static boolean placeX(TreeNode node, Tree tree) {
        TreeNode host = node.currentXHost();      // ← бросает, если физического предка нет
        host.pendingXDirections.add(RootForaging.choose(tree, node));
        node.budState().advance();
        return true;
    }

    static boolean branch(TreeNode bud, Tree tree) {
        BudState budState = bud.budState();
        Integer closeIdx = bud.bracketPairs == null ? null : bud.bracketPairs.get(budState.ruleIndex());
        if (closeIdx == null) {
            budState.advance();
            return true;
        }

        TreeNode clone = TreeNode.createBud(tree, bud, null, bud.gridX, bud.gridY,
            bud.direction, bud.ruleString, budState.ruleIndex() + 1,
            true, bud.isInSoilContext);
        tree.addNode(clone);

        budState.setRuleIndex(closeIdx + 1);
        return true;
    }

    static boolean growForward(TreeNode bud, Genome genome, Tree tree) {
        if (bud.isInSoilContext) {
            // Правило задаёт структуру, почва — поправку курса на шаг
            bud.direction = RootForaging.choose(tree, bud);
        }
        int nx = bud.gridX + Direction.DX[bud.direction];
        int ny = bud.gridY + Direction.DY[bud.direction];

        EnvironmentTile target = tree.getWorld().getTile(nx, ny);
        if (target == null) return endBud(bud, tree);

        boolean targetInSoil = target.isSoil;
        if (bud.isInSoilContext != targetInSoil) return endBud(bud, tree);
        // Корень не имеет права выйти левее первой суши (под океан)
        if (targetInSoil && nx < tree.getWorld().plantZoneMinX()) return endBud(bud, tree);

        TreeNode existing = target.getOccupantNode();
        if (existing != null) {
            if (existing.owner == tree) return endBud(bud, tree);
            // BUD → DORMANT_BUD
            bud.setState(bud.budState().toDormant(5 + tree.rng.world.nextInt(5)));
            return true;
        }

        if (!tree.pool.trySpend(genome.epigenetics.growCostEnergy,
            genome.epigenetics.growCostWater,
            genome.epigenetics.growCostMinerals)) {
            return false;
        }

        // Замкнутый баланс: минералы уходят в ткани, вода транспирируется в бак
        tree.bodyMinerals += genome.epigenetics.growCostMinerals;
        tree.getWorld().waterCycle().evaporate(genome.epigenetics.growCostWater / genome.epigenetics.waterUnitScale);

        if (bud.isClone) {
            TreeNode newNode = new TreeNode(tree, target, bud.parent,
                targetInSoil ? RootState.INSTANCE : WoodState.INSTANCE,
                nx, ny, bud.direction, false, targetInSoil, bud.ruleString);

            if (!tree.getWorld().authority().tryPlaceNode(nx, ny, newNode)) {
                bud.parent.children.remove(newNode);
                throw new IllegalStateException(
                    "growForward: tile " + nx + "," + ny + " occupied but we checked it was free");
            }
            tree.addNode(newNode);

            int newRuleIndex = bud.budState().ruleIndex() + 1;
            TreeNode newBud = TreeNode.createBud(tree, newNode, null, nx, ny,
                bud.direction, bud.ruleString, newRuleIndex, true, targetInSoil);
            tree.addNode(newBud);

            tree.removeNode(bud);
        } else {
            // BUD → WOOD/ROOT — тот же объект, только state меняется
            int newRuleIndex = bud.budState().ruleIndex() + 1;
            bud.setState(targetInSoil ? RootState.INSTANCE : WoodState.INSTANCE);

            TreeNode newBud = TreeNode.createBud(tree, bud, target, nx, ny,
                bud.direction, bud.ruleString, newRuleIndex, false, targetInSoil);
            tree.addNode(newBud);
        }
        return true;
    }

    static boolean growLeaf(TreeNode bud, Genome genome, Tree tree) {
        // Сторону первого листа/плода выбираем случайно: раньше всегда
        // пробовался rotate(+1), поэтому крона и разлёт семян получали
        // систематический сдвиг в одну сторону («ветер дует влево»).
        boolean clockwiseFirst = tree.rng.world.nextBoolean();
        int leafDir1 = Direction.rotate(bud.direction, clockwiseFirst ? 1 : -1);
        int leafDir2 = Direction.rotate(bud.direction, clockwiseFirst ? -1 : 1);

        TreeNode physicalNode = resolvePhysical(bud);
        if (physicalNode != null) {
            physicalNode.getOrCreateSlot(leafDir1);
            physicalNode.getOrCreateSlot(leafDir2);
        }

        if (tree.isMature
            && tree.rng.world.nextFloat() < genome.epigenetics.fruitChance
            && tree.fruits.size() < genome.epigenetics.maxFruitingNodes) {
            Fruit fruit = tree.reproduction.createFruit(bud, leafDir1);
            if (fruit == null) tree.reproduction.createFruit(bud, leafDir2);
        } else {
            Leaf created = tree.leavesLogic.createLeaf(bud, leafDir1);
            if (created == null) tree.leavesLogic.createLeaf(bud, leafDir2);
        }

        bud.budState().advance();
        return true;
    }

    static TreeNode resolvePhysical(TreeNode node) {
        TreeNode p = node;
        while (p != null && (p.isClone || p.tile == null)) p = p.parent;
        return p;
    }

    public static boolean endBud(TreeNode node, Tree tree) {
        if (node.isClone && !hasPhysicalChildren(node)) {
            tree.removeNode(node);
        } else if (!node.isClone) {
            if (node.isBud() || node.isDormantBud()) {
                node.setState(node.isInSoilContext ? RootState.INSTANCE : WoodState.INSTANCE);
            }
        } else {
            // Клон с детьми: tile == null гарантирован конструктором
            tree.removeNode(node);
        }
        return false;
    }

    static boolean hasPhysicalChildren(TreeNode node) {
        for (TreeNode child : node.children) {
            if (child.isWood() || child.isRoot()) return true;
            if ((child.isBud() || child.isDormantBud()) && child.tile != null) return true;
        }
        return !node.pendingXDirections.isEmpty();
    }
}
