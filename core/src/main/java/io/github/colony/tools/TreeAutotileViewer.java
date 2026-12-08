package io.github.colony.tools;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.IntArray;
import java.util.TreeSet;

public class TreeAutotileViewer extends ApplicationAdapter {

    private ShapeRenderer shapeRenderer;
    private OrthographicCamera camera;
    private IntArray uniqueMasks;

    // --- Изменения размеров и параметров отображения ---
    private final float CELL_SIZE = 90f; // Увеличено в 2 раза (было 50)
    private final float GAP = 5f;        // Чуть больше отступ для крупных ячеек
    private final int COLUMNS = 10;        // Меньше колонок, так как ячейки стали крупнее

    // --- Настройки "органической" геометрии веток ---
    private final float BASE_THICKNESS = 22f; // Толщина ветки у основания в центре клетки
    private final float TIP_THICKNESS = 15f;   // Толщина ветки на краю клетки (сужение)

    // Количество сегментов — увеличили до 12, чтобы изгибы были более плавными
    final int SEGMENTS = 12;
    // Максимальная сила искривления ветки в пикселях
    final float BEND_FORCE = 5.0f;


    private final Color WOOD_COLOR = new Color(0.28f, 0.15f, 0.08f, 1f); // Насыщенный темно-коричневый

    // Направления битов (тригонометрический обход против часовой стрелки)
    private final int[][] DIRECTIONS = {
        {1, 0},   // 0: Вправо (1)
        {1, 1},   // 1: Вверх-Вправо (2)
        {0, 1},   // 2: Вверх (4)
        {-1, 1},  // 3: Вверх-Влево (8)
        {-1, 0},  // 4: Влево (16)
        {-1, -1}, // 5: Вниз-Влево (32)
        {0, -1},  // 6: Вниз (64)
        {1, -1}   // 7: Вниз-Вправо (128)
    };

    @Override
    public void create() {
        shapeRenderer = new ShapeRenderer();
        camera = new OrthographicCamera();
        // Увеличили экран, чтобы все 51 крупный тайл комфортно поместились
        camera.setToOrtho(false, 960, 700);

        generateUniqueMasks();
    }

    private void generateUniqueMasks() {
        TreeSet<Integer> canonicalSet = new TreeSet<>();
        boolean[] visited = new boolean[256];

        for (int mask = 0; mask < 256; mask++) {
            if (visited[mask]) continue;

            IntArray equivalents = getAllEquivalents(mask);
            int minEquivalent = mask;
            for (int i = 0; i < equivalents.size; i++) {
                int eq = equivalents.get(i);
                visited[eq] = true;
                if (eq < minEquivalent) {
                    minEquivalent = eq;
                }
            }
            canonicalSet.add(minEquivalent);
        }

        uniqueMasks = new IntArray();
        for (int mask : canonicalSet) {
            uniqueMasks.add(mask);
        }
    }

    private IntArray getAllEquivalents(int mask) {
        IntArray equivalents = new IntArray();
        int current = mask;
        for (int rot = 0; rot < 4; rot++) {
            equivalents.add(current);
            equivalents.add(flipHorizontal(current));
            equivalents.add(flipVertical(current));
            current = rotate90(current);
        }
        return equivalents;
    }

    private int rotate90(int mask) {
        return ((mask << 2) & 0xFF) | (mask >> 6);
    }

    private int flipHorizontal(int mask) {
        int flipped = 0;
        if ((mask & 1) != 0) flipped |= 16;
        if ((mask & 2) != 0) flipped |= 8;
        if ((mask & 4) != 0) flipped |= 4;
        if ((mask & 8) != 0) flipped |= 2;
        if ((mask & 16) != 0) flipped |= 1;
        if ((mask & 32) != 0) flipped |= 128;
        if ((mask & 64) != 0) flipped |= 64;
        if ((mask & 128) != 0) flipped |= 32;
        return flipped;
    }

    private int flipVertical(int mask) {
        int flipped = 0;
        if ((mask & 1) != 0) flipped |= 1;
        if ((mask & 2) != 0) flipped |= 128;
        if ((mask & 4) != 0) flipped |= 64;
        if ((mask & 8) != 0) flipped |= 32;
        if ((mask & 16) != 0) flipped |= 16;
        if ((mask & 32) != 0) flipped |= 8;
        if ((mask & 64) != 0) flipped |= 4;
        if ((mask & 128) != 0) flipped |= 2;
        return flipped;
    }

    @Override
    public void render() {
        // Темный глубокий фон для контраста дерева
        Gdx.gl.glClearColor(0.06f, 0.06f, 0.08f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        camera.update();
        shapeRenderer.setProjectionMatrix(camera.combined);

        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        shapeRenderer.setColor(WOOD_COLOR);

        for (int i = 0; i < uniqueMasks.size; i++) {
            int mask = uniqueMasks.get(i);

            int row = i / COLUMNS;
            int col = i % COLUMNS;

            float cellX = GAP + col * (CELL_SIZE + GAP) + CELL_SIZE / 2f;
            float cellY = Gdx.graphics.getHeight() - (GAP + row * (CELL_SIZE + GAP) + CELL_SIZE / 2f);

            int activeBranchesCount = 0;

            for (int bit = 0; bit < 8; bit++) {
                if ((mask & (1 << bit)) != 0) {
                    activeBranchesCount++;
                    int[] dir = DIRECTIONS[bit];

                    // Полная длина ветки от центра до края
                    float targetX = cellX + dir[0] * (CELL_SIZE / 2f);
                    float targetY = cellY + dir[1] * (CELL_SIZE / 2f);

                    // Перпендикуляр для задания толщины и направления изгиба
                    float dx = dir[0];
                    float dy = dir[1];
                    float len = (float) Math.sqrt(dx * dx + dy * dy);
                    float nx = -dy / len;
                    float ny = dx / len;

                    // Координаты начала ветки
                    float prevX = cellX;
                    float prevY = cellY;
                    float prevThickness = BASE_THICKNESS;

                    // ... дальше идет цикл по SEGMENTS без изменений

                    for (int step = 1; step <= SEGMENTS; step++) {
                        // Прогресс от 0.0 (центр) до 1.0 (край)
                        float t = (float) step / SEGMENTS;

                        // Базовые (линейные) координаты без изгиба
                        float currX = cellX + (targetX - cellX) * t;
                        float currY = cellY + (targetY - cellY) * t;

                        // --- Расчет искривления ---
                        // Синусоида делает форму изгиба дугообразной: sin(pi * t) дает 0 на концах и 1 в центре
                        float wave = (float) Math.sin(Math.PI * t);

                        // Детерминированный «шум»: используем индекс маски и бита, чтобы у каждой ветки был свой неповторимый изгиб
                        float seed = (float) Math.sin(mask * 4.5f + bit * 12.3f);

                        // Смещаем координату вдоль перпендикуляра ветки
                        float offset = seed * BEND_FORCE * wave;
                        currX += nx * offset;
                        currY += ny * offset;

                        // --- Нелинейное вычисление толщины (парабола) ---
                        float curve = (1.0f - t) * (1.0f - t);
                        float currThickness = TIP_THICKNESS + (BASE_THICKNESS - TIP_THICKNESS) * curve;

                        // Координаты полигона предыдущего шага
                        float p1x = prevX + nx * (prevThickness / 2f);
                        float p1y = prevY + ny * (prevThickness / 2f);
                        float p2x = prevX - nx * (prevThickness / 2f);
                        float p2y = prevY - ny * (prevThickness / 2f);

                        // Координаты полигона текущего шага
                        float p3x = currX - nx * (currThickness / 2f);
                        float p3y = currY - ny * (currThickness / 2f);
                        float p4x = currX + nx * (currThickness / 2f);
                        float p4y = currY + ny * (currThickness / 2f);

                        // Отрисовка кусочка ветки (трапеции)
                        shapeRenderer.triangle(p1x, p1y, p2x, p2y, p3x, p3y);
                        shapeRenderer.triangle(p1x, p1y, p3x, p3y, p4x, p4y);

                        // Сдвигаем указатели для следующего сегмента
                        prevX = currX;
                        prevY = currY;
                        prevThickness = currThickness;
                    }
                }
            }

            // Изолированный узел без ветвей
            if (activeBranchesCount == 0) {
                shapeRenderer.circle(cellX, cellY, BASE_THICKNESS * 0.4f, 8);
            }
        }

        shapeRenderer.end();
    }

    @Override
    public void dispose() {
        shapeRenderer.dispose();
    }
}
