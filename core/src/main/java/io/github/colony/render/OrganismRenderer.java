package io.github.colony.render;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.tree.*;

import java.util.IdentityHashMap;
import java.util.List;

/**
 * Пиксельная, но «связная» отрисовка организмов.
 * <p>
 * В режиме {@link WorldSettings.OrganismRenderMode#BRANCHES} дерево — набор
 * сегментов «родитель → ребёнок». Толщина сегмента считается по массе
 * поддерева: ствол держит всё дерево и толстый, тонкая ветка — почти
 * единица. Ветки плавно качаются на ветру: смещение зависит от глубины,
 * времени и координат дерева.
 * <p>
 * В режиме {@link WorldSettings.OrganismRenderMode#CELLS} остаётся старое
 * клеточное отображение квадратами — с ним удобнее следить за эволюцией
 * формы, и оно не качается.
 */
public class OrganismRenderer {

    private final ShapeRenderer shapeRenderer;
    private final float[] trunkBuf = new float[4];
    private final float[] leafBuf = new float[4];

    private static final float ROOT_R = 0.55f;
    private static final float ROOT_G = 0.32f;
    private static final float ROOT_B = 0.14f;

    /** Время для ветра; растёт только когда симуляция не на паузе. */
    private float windTime = 0f;

    public OrganismRenderer() {
        this.shapeRenderer = new ShapeRenderer();
    }

    public void render(OrthographicCamera camera, List<Tree> trees, List<Seed> seeds,
                       WorldSettings settings, float delta) {
        if (!settings.paused) {
            windTime += Math.min(delta, 0.1f);
        }

        shapeRenderer.setProjectionMatrix(camera.combined);
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);

        if (settings.organismRenderMode == WorldSettings.OrganismRenderMode.CELLS) {
            renderCells(trees, seeds, settings);
            shapeRenderer.end();
            return;
        }

        IdentityHashMap<Tree, TreeVisual> visuals = new IdentityHashMap<>();
        for (Tree tree : trees) {
            visuals.put(tree, buildVisual(tree));
        }
        for (Tree tree : trees) {
            drawBranches(tree, visuals.get(tree), settings);
        }
        for (Tree tree : trees) {
            drawPendingShoots(tree, visuals.get(tree));
        }
        for (Tree tree : trees) {
            drawBuds(tree, visuals.get(tree));
        }
        for (Tree tree : trees) {
            drawLeaves(tree, visuals.get(tree), settings);
        }
        for (Tree tree : trees) {
            drawFruits(tree, visuals.get(tree));
        }
        for (Seed seed : seeds) {
            drawSeed(seed);
        }

        shapeRenderer.end();
    }

    // ================= VISUAL SNAPSHOT =================

    private static final class NodeVisual {
        final float x;
        final float y;
        final float offsetX;
        final float offsetY;
        final int depth;
        final int mass;

        NodeVisual(float x, float y, float offsetX, float offsetY, int depth, int mass) {
            this.x = x;
            this.y = y;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.depth = depth;
            this.mass = mass;
        }
    }

    private static final class TreeVisual {
        final IdentityHashMap<TreeNode, NodeVisual> nodes = new IdentityHashMap<>();
        final int maxDepth;
        final int totalMass;

        TreeVisual(int maxDepth, int totalMass) {
            this.maxDepth = maxDepth;
            this.totalMass = totalMass;
        }
    }

    private TreeVisual buildVisual(Tree tree) {
        IdentityHashMap<TreeNode, Integer> depths = new IdentityHashMap<>();
        IdentityHashMap<TreeNode, Integer> masses = new IdentityHashMap<>();
        int maxDepth = 0;

        for (TreeNode node : tree.allNodes) {
            int depth;
            if (node.parent == null) {
                depth = 0;
            } else {
                Integer parentDepth = depths.get(node.parent);
                depth = parentDepth != null ? parentDepth + 1 : depthOf(node);
            }
            depths.put(node, depth);
            masses.put(node, 1);
            if (depth > maxDepth) maxDepth = depth;
        }

        // Масса поддерева: parent идёт раньше детей, поэтому reverse-проход
        // сворачивает всё снизу вверх.
        for (int i = tree.allNodes.size() - 1; i >= 0; i--) {
            TreeNode node = tree.allNodes.get(i);
            TreeNode parent = node.parent;
            if (parent == null) continue;
            Integer parentMass = masses.get(parent);
            if (parentMass == null) continue;
            masses.put(parent, parentMass + masses.get(node));
        }

        int totalMass = Math.max(1, tree.allNodes.size());
        TreeVisual visual = new TreeVisual(maxDepth, totalMass);
        float phase = (tree.root.gridX * 0.73f + tree.root.gridY * 0.37f) % 6.2831855f;

        for (TreeNode node : tree.allNodes) {
            int depth = depths.get(node);
            float offsetX = windX(node, depth, maxDepth, phase);
            float offsetY = windY(node, depth, maxDepth, phase);
            visual.nodes.put(node, new NodeVisual(
                centerX(node) + offsetX,
                centerY(node) + offsetY,
                offsetX, offsetY, depth, masses.get(node)));
        }
        return visual;
    }

    private float windX(TreeNode node, int depth, int maxDepth, float phase) {
        if (maxDepth <= 0) return 0f;
        float h = depth / (float) maxDepth;
        float amp = WorldSettings.CELL_SIZE_PX * 0.22f * h * h;
        if (node.isInSoilContext) amp *= 0.12f;
        return amp * (float) Math.sin(
            windTime * 1.35f + phase + node.gridX * 0.09f + node.gridY * 0.05f + depth * 0.35f);
    }

    private float windY(TreeNode node, int depth, int maxDepth, float phase) {
        if (maxDepth <= 0) return 0f;
        float h = depth / (float) maxDepth;
        float amp = WorldSettings.CELL_SIZE_PX * 0.055f * h * h;
        if (node.isInSoilContext) amp *= 0.12f;
        return amp * (float) Math.cos(
            windTime * 1.1f + phase + node.gridX * 0.07f + depth * 0.27f);
    }

    // ================= CELLS (старый режим) =================

    /**
     * Старое клеточное отображение: каждый узел — отдельный квадрат.
     * Оставлено для наблюдения за эволюцией формы и отладки.
     */
    private void renderCells(List<Tree> trees, List<Seed> seeds, WorldSettings settings) {
        for (Tree tree : trees) {
            TreeColorMapper.trunkColor(tree.genome, tree.age, settings.treeColorMode, trunkBuf);
            for (TreeNode node : tree.allNodes) {
                float px = node.gridX * WorldSettings.CELL_SIZE_PX;
                float py = node.gridY * WorldSettings.CELL_SIZE_PX;
                CellType type = node.type();
                switch (type) {
                    case WOOD:         shapeRenderer.setColor(trunkBuf[0], trunkBuf[1], trunkBuf[2], 1f); break;
                    case ROOT:         shapeRenderer.setColor(0.6f, 0.3f, 0.1f, 1f); break;
                    case BUD:          shapeRenderer.setColor(1f, 0.9f, 0.3f, 1f); break;
                    case DORMANT_BUD:  shapeRenderer.setColor(1f, 0.5f, 0.4f, 1f); break;
                }
                shapeRenderer.rect(px + 1, py + 1,
                    WorldSettings.CELL_SIZE_PX - 2, WorldSettings.CELL_SIZE_PX - 2);
            }
        }
        for (Tree tree : trees) {
            for (TreeNode node : tree.allNodes) {
                if (node.pendingXDirections.isEmpty()) continue;
                shapeRenderer.setColor(1f, 0.4f, 0.8f, 1f);
                shapeRenderer.circle(centerX(node), centerY(node), 2f, 8);
            }
        }
        for (Tree tree : trees) {
            TreeColorMapper.leafBaseColor(tree.genome, settings.treeColorMode, leafBuf);
            for (Leaf leaf : tree.leaves) {
                float px = leaf.gridX * WorldSettings.CELL_SIZE_PX;
                float py = leaf.gridY * WorldSettings.CELL_SIZE_PX;
                float eff = Math.max(0.2f, leaf.structuralEfficiency);
                float wilt = 1f - eff;
                float r = leafBuf[0] + wilt * 0.55f;
                float g = leafBuf[1] * eff + 0.30f * wilt;
                float b = leafBuf[2] * eff;

                float flicker = leafFlicker(tree, leaf, settings);
                shapeRenderer.setColor(r * flicker, g * flicker, b * flicker, 1f);
                float size = WorldSettings.CELL_SIZE_PX * (0.3f + 0.5f * eff)
                    * (0.97f + 0.03f * flicker);
                float offset = (WorldSettings.CELL_SIZE_PX - size) / 2f;
                shapeRenderer.rect(px + offset, py + offset, size, size);
            }
        }
        for (Tree tree : trees) {
            for (Fruit fruit : tree.fruits) {
                float px = fruit.gridX * WorldSettings.CELL_SIZE_PX;
                float py = fruit.gridY * WorldSettings.CELL_SIZE_PX;
                float progress = 1f - (float) fruit.ripeTicksLeft
                    / Math.max(1, fruit.genome.epigenetics.fruitMaturityAge);

                float r = 0.3f + 0.7f * progress;
                float g = 0.9f - 0.7f * progress;
                float b = 0.5f;

                shapeRenderer.setColor(r, g, b, 1f);
                float size = WorldSettings.CELL_SIZE_PX * (0.5f + 0.3f * progress);
                float offset = (WorldSettings.CELL_SIZE_PX - size) / 2f;
                shapeRenderer.rect(px + offset, py + offset, size, size);
            }
        }
        for (Seed seed : seeds) {
            float px = seed.x * WorldSettings.CELL_SIZE_PX;
            float py = seed.y * WorldSettings.CELL_SIZE_PX;
            shapeRenderer.setColor(0.9f, 0.7f, 0.2f, 1f);
            shapeRenderer.circle(px, py, 3f, 8);
        }
    }

    // ================= BRANCHES =================

    private void drawBranches(Tree tree, TreeVisual visual, WorldSettings settings) {
        TreeColorMapper.trunkColor(tree.genome, tree.age, settings.treeColorMode, trunkBuf);

        for (TreeNode node : tree.allNodes) {
            if (node.parent == null) continue;
            if (node.gridX == node.parent.gridX && node.gridY == node.parent.gridY) continue;

            NodeVisual from = visual.nodes.get(node.parent);
            NodeVisual to = visual.nodes.get(node);
            if (from == null || to == null) continue;

            float width = branchWidth(node, to.mass, visual.totalMass);
            setBranchColor(node, to.depth);
            shapeRenderer.rectLine(from.x, from.y, to.x, to.y, width);
        }

        // Круглые соединения прячут квадратные стыки rectLine.
        for (TreeNode node : tree.allNodes) {
            if (!node.isWood() && !node.isRoot()) continue;
            NodeVisual nv = visual.nodes.get(node);
            if (nv == null) continue;
            float width = branchWidth(node, nv.mass, visual.totalMass);
            setBranchColor(node, nv.depth);
            shapeRenderer.circle(nv.x, nv.y, width * 0.5f, 8);
        }
    }

    private void setBranchColor(TreeNode node, int depth) {
        float shade = Math.max(0.55f, 1f - depth * 0.025f);
        if (node.isRoot() || node.isInSoilContext) {
            shapeRenderer.setColor(ROOT_R * shade, ROOT_G * shade, ROOT_B * shade, 1f);
        } else {
            shapeRenderer.setColor(
                trunkBuf[0] * shade, trunkBuf[1] * shade, trunkBuf[2] * shade, 1f);
        }
    }

    /**
     * Толщина от массы поддерева: у корня/ствола масса ~ всё дерево,
     * у конечной ветки — единица. sqrt даёт заметную разницу между
     * скелетными и тонкими ветками, но не превращает всё в иголки.
     */
    private static float branchWidth(TreeNode node, int mass, int totalMass) {
        boolean root = node.isRoot() || node.isInSoilContext;
        float base = root ? 0.34f : 0.52f;
        float t = Math.min(1f, mass / (float) Math.max(1, totalMass));
        float taper = 0.30f + 0.70f * (float) Math.sqrt(t);
        float width = WorldSettings.CELL_SIZE_PX * base * taper;
        return Math.max(1.2f, width);
    }

    private static int depthOf(TreeNode node) {
        int depth = 0;
        TreeNode p = node;
        while (p.parent != null) {
            depth++;
            p = p.parent;
        }
        return depth;
    }

    // ================= BUDS / SHOOTS =================

    private void drawBuds(Tree tree, TreeVisual visual) {
        for (TreeNode node : tree.allNodes) {
            NodeVisual nv = visual.nodes.get(node);
            if (nv == null) continue;
            if (node.isBud()) {
                shapeRenderer.setColor(1f, 0.86f, 0.25f, 1f);
                shapeRenderer.circle(nv.x, nv.y,
                    WorldSettings.CELL_SIZE_PX * 0.28f, 8);
            } else if (node.isDormantBud()) {
                shapeRenderer.setColor(1f, 0.45f, 0.35f, 1f);
                shapeRenderer.circle(nv.x, nv.y,
                    WorldSettings.CELL_SIZE_PX * 0.22f, 8);
            }
        }
    }

    private void drawPendingShoots(Tree tree, TreeVisual visual) {
        shapeRenderer.setColor(1f, 0.45f, 0.85f, 1f);
        for (TreeNode node : tree.allNodes) {
            if (node.pendingXDirections.isEmpty()) continue;
            NodeVisual nv = visual.nodes.get(node);
            if (nv == null) continue;
            for (int dir : node.pendingXDirections) {
                float ex = nv.x + Direction.DX[dir] * WorldSettings.CELL_SIZE_PX * 0.55f;
                float ey = nv.y + Direction.DY[dir] * WorldSettings.CELL_SIZE_PX * 0.55f;
                shapeRenderer.rectLine(nv.x, nv.y, ex, ey, 1.4f);
                shapeRenderer.circle(ex, ey, 1.2f, 6);
            }
        }
    }

    // ================= LEAVES / FRUITS / SEEDS =================

    /**
     * Косметическое мерцание листа. Это не состояние листа и не RNG:
     * только функция времени, координат и генов. На симуляцию не влияет.
     *
     * @return множитель яркости/размера около 1.0
     */
    private float leafFlicker(Tree tree, Leaf leaf, WorldSettings settings) {
        if (!settings.enhancedShadows) return 1f;
        float base = Math.max(0.001f, leaf.shadingStrength);
        float amp = base * tree.genome.epigenetics.shadowFlickerAmplitude;
        float period = Math.max(1, tree.genome.epigenetics.shadowFlickerPeriod);
        float phase = leaf.gridX * 0.37f + leaf.gridY * 0.53f
            + tree.root.gridX * 0.11f;
        float wave = (float) Math.sin(windTime * (6.2831855f / period) + phase);
        float delta = amp * wave / base;
        return Math.max(0.7f, Math.min(1.3f, 1f + delta * 0.25f));
    }

    private void drawLeaves(Tree tree, TreeVisual visual, WorldSettings settings) {
        TreeColorMapper.leafBaseColor(tree.genome, settings.treeColorMode, leafBuf);
        for (Leaf leaf : tree.leaves) {
            float eff = Math.max(0.2f, leaf.structuralEfficiency);
            float wilt = 1f - eff;

            NodeVisual host = visual.nodes.get(leaf.attachedTo);
            float hx = host != null ? host.x : centerX(leaf.gridX);
            float hy = host != null ? host.y : centerY(leaf.gridY);
            float ox = host != null ? host.offsetX : 0f;
            float oy = host != null ? host.offsetY : 0f;

            float lx = centerX(leaf.gridX) + ox * 1.05f;
            float ly = centerY(leaf.gridY) + oy * 1.05f;

            // Черешок: лист больше не «висит в воздухе» отдельно от ветки.
            shapeRenderer.setColor(0.30f, 0.38f, 0.16f, 1f);
            shapeRenderer.rectLine(hx, hy, lx, ly, 1.1f);

            float r = leafBuf[0] + wilt * 0.55f;
            float g = leafBuf[1] * eff + 0.30f * wilt;
            float b = leafBuf[2] * eff;
            float flicker = leafFlicker(tree, leaf, settings);
            shapeRenderer.setColor(r * flicker, g * flicker, b * flicker, 1f);

            float size = WorldSettings.CELL_SIZE_PX * (0.55f + 0.45f * eff)
                * (0.97f + 0.03f * flicker);
            boolean horizontal = leaf.direction == 2 || leaf.direction == 6;
            float w = size * (horizontal ? 1.15f : 0.78f);
            float h = size * (horizontal ? 0.78f : 1.15f);
            shapeRenderer.ellipse(lx - w / 2f, ly - h / 2f, w, h);
        }
    }

    private void drawFruits(Tree tree, TreeVisual visual) {
        for (Fruit fruit : tree.fruits) {
            NodeVisual host = visual.nodes.get(fruit.attachedTo);
            float hx = host != null ? host.x : centerX(fruit.gridX);
            float hy = host != null ? host.y : centerY(fruit.gridY);
            float ox = host != null ? host.offsetX : 0f;
            float oy = host != null ? host.offsetY : 0f;

            float fx = centerX(fruit.gridX) + ox * 1.05f;
            float fy = centerY(fruit.gridY) + oy * 1.05f;

            shapeRenderer.setColor(0.35f, 0.30f, 0.10f, 1f);
            shapeRenderer.rectLine(hx, hy, fx, fy, 1.2f);

            float progress = 1f - (float) fruit.ripeTicksLeft
                / Math.max(1, fruit.genome.epigenetics.fruitMaturityAge);
            shapeRenderer.setColor(0.3f + 0.7f * progress,
                0.9f - 0.7f * progress, 0.5f, 1f);
            float radius = WorldSettings.CELL_SIZE_PX * (0.22f + 0.16f * progress);
            shapeRenderer.circle(fx, fy, radius, 10);
        }
    }

    private void drawSeed(Seed seed) {
        float px = seed.x * WorldSettings.CELL_SIZE_PX;
        float py = seed.y * WorldSettings.CELL_SIZE_PX;
        shapeRenderer.setColor(0.35f, 0.25f, 0.08f, 1f);
        shapeRenderer.circle(px, py, 3.6f, 8);
        shapeRenderer.setColor(0.92f, 0.74f, 0.24f, 1f);
        shapeRenderer.circle(px, py, 2.6f, 8);
    }

    // ================= HELPERS =================

    private static float centerX(TreeNode node) {
        return centerX(node.gridX);
    }

    private static float centerY(TreeNode node) {
        return centerY(node.gridY);
    }

    private static float centerX(int gridX) {
        return gridX * WorldSettings.CELL_SIZE_PX + WorldSettings.CELL_SIZE_PX / 2f;
    }

    private static float centerY(int gridY) {
        return gridY * WorldSettings.CELL_SIZE_PX + WorldSettings.CELL_SIZE_PX / 2f;
    }

    public void dispose() {
        shapeRenderer.dispose();
    }
}
