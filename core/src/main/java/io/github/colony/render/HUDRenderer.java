package io.github.colony.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.FitViewport;
import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.tree.Tree;
import io.github.colony.organism.tree.TreeNode;
import io.github.colony.simulationengine.SimulationEngine;
import io.github.colony.simulationengine.WorldLedger;

import java.util.Locale;

/**
 * Текстовый HUD: две колонки в виртуальном разрешении 1280x720.
 * <p>
 * HUD рисуется в {@link FitViewport}: при изменении размера окна он
 * масштабируется целиком и никогда не вылезает за границы, а не
 * перерисовывается в пиксельных координатах окна. Для читаемости у текста
 * есть тёмная тень — без панелей, чтобы не закрывать мир.
 * <p>
 * Левый столбец — управление, климат, баланс мира и сводка по деревьям.
 * Правый — океан/почва и детали тайла/узла под мышью; он прижат к правому
 * краю и выровнен по нему, чтобы не висеть в центре экрана.
 * <p>
 * Показ/скрытие — {@link WorldSettings#showHud} (клавиша F1).
 */
public class HUDRenderer {

    /** Виртуальное разрешение HUD: FitViewport сам впишет его в окно. */
    private static final float HUD_WIDTH = 1280f;
    private static final float HUD_HEIGHT = 720f;
    private static final float MARGIN = 24f;
    private static final float LINE_HEIGHT = 22f;
    private static final float SECTION_GAP = 12f;
    private static final float FONT_SCALE = 1.15f;

    private static final Color WHITE = Color.WHITE;
    private static final Color ACCENT = new Color(1f, 0.85f, 0.35f, 1f);
    private static final Color RESOURCE = new Color(0.6f, 0.9f, 0.6f, 1f);
    private static final Color MUTED = new Color(0.75f, 0.8f, 0.85f, 1f);
    private static final Color WARNING = new Color(1f, 0.75f, 0.2f, 1f);
    private static final Color SHADOW = new Color(0f, 0f, 0f, 0.8f);

    /** Как часто пересчитывать мировой баланс (в тиках симуляции). */
    public static final int LEDGER_REFRESH_TICKS = 11000;

    private final SpriteBatch hudBatch;
    private final BitmapFont font;
    private final GlyphLayout glyph;
    private final FitViewport viewport;

    private WorldLedger cachedLedger;
    private long cachedLedgerTick = -1;

    public HUDRenderer() {
        this.hudBatch = new SpriteBatch();
        this.font = new BitmapFont();
        this.font.getData().setScale(FONT_SCALE);
        this.font.setColor(WHITE);
        this.glyph = new GlyphLayout();
        this.viewport = new FitViewport(HUD_WIDTH, HUD_HEIGHT);
    }

    /** Вызывать из {@code Colony.resize}: FitViewport подгоняет HUD под окно. */
    public void resize(int width, int height) {
        viewport.update(width, height, true);
    }

    /**
     * Пересчитать баланс, если прошли очередные {@link #LEDGER_REFRESH_TICKS}
     * тиков. Считать 33 000 тайлов каждый кадр слишком дорого.
     */
    private WorldLedger ledger(SimulationEngine simulation, WorldSettings settings) {
        long bucket = settings.totalTicksPassed / LEDGER_REFRESH_TICKS;
        long cachedBucket = cachedLedgerTick / LEDGER_REFRESH_TICKS;
        if (cachedLedger == null || bucket != cachedBucket) {
            cachedLedger = WorldLedger.snapshot(simulation);
            cachedLedgerTick = settings.totalTicksPassed;
        }
        return cachedLedger;
    }

    public void render(SimulationEngine simulation, WorldSettings settings,
                       int mouseGridX, int mouseGridY) {
        if (!settings.showHud) return;

        // Первый кадр может прийти до resize() — сами подгоним вьюпорт.
        if (viewport.getScreenWidth() <= 0 || viewport.getScreenHeight() <= 0) {
            resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        }
        viewport.apply();

        hudBatch.setProjectionMatrix(viewport.getCamera().combined);
        hudBatch.begin();

        Column left = new Column(MARGIN, false);
        Column right = new Column(HUD_WIDTH - MARGIN, true);

        drawLeftColumn(left, simulation, settings);
        drawRightColumn(right, simulation, settings, mouseGridX, mouseGridY);

        hudBatch.end();
    }

    private void drawLeftColumn(Column c, SimulationEngine simulation, WorldSettings settings) {
        c.header("COLONY");
        c.line("F1 HUD | P pause | . step | Space seed | 1-8 speed");
        c.line("C color | O render | T flicker | V overlay | K shaders");
        c.line("Wheel zoom | RMB pan");
        c.line("Speed: x" + settings.simulationSpeed
            + "   Color: " + settings.treeColorMode);
        c.line("Render: " + settings.organismRenderMode
            + "   Overlay: " + settings.overlayMode);
        c.line("Shaders: " + settings.shadersMode
            + "   Leaf flicker: " + (settings.enhancedShadows ? "on" : "off"));

        c.header("CLIMATE");
        c.line("Tick: " + settings.totalTicksPassed
            + "   Season: " + seasonName(settings));
        c.line(rainText(settings), settings.rainIntensity > 0f ? RESOURCE : WHITE);
        if (settings.paused) c.line("[PAUSED] press P to resume, . to step", WARNING);

        c.header("WORLD RESOURCES");
        WorldLedger ledger = ledger(simulation, settings);
        for (String line : ledger.lines()) c.line(line, RESOURCE);

        c.header("ORGANISMS");
        c.line("Trees: " + simulation.getTrees().size()
            + "   Seeds: " + simulation.getSeeds().size());
        if (!simulation.getTrees().isEmpty()) {
            Tree t = simulation.getTrees().get(0);
            c.line(String.format(Locale.ROOT, "Tree #0   age: %d / %d",
                t.age, t.genome.epigenetics.maxOrganismAge));
            c.line("  Stress: " + t.metabolism.getCurrentStress()
                + "   Nodes: " + t.nodeCount());
            c.line("  Leaves: " + t.leaves.size()
                + "   Fruits: " + t.fruits.size());
            c.line(String.format(Locale.ROOT, "  Energy: %.1f   Water: %.1f",
                t.pool.energy, t.pool.water));
            c.line(String.format(Locale.ROOT, "  Minerals: %.1f", t.pool.minerals));
        }
    }

    private void drawRightColumn(Column c, SimulationEngine simulation, WorldSettings settings,
                                 int mouseGridX, int mouseGridY) {
        c.header("OCEAN / SOIL");
        c.line("Ocean level: " + settings.currentWaterHeight
            + " (min " + WorldSettings.OCEAN_LEVEL_MIN
            + ", max " + WorldSettings.OCEAN_LEVEL_MAX + ")");
        c.line("Soil floor: " + settings.soilFloorY()
            + "   Root zone: x >= " + simulation.plantZoneMinX());

        boolean inside = mouseGridX >= 0 && mouseGridX < WorldSettings.WORLD_WIDTH
            && mouseGridY >= 0 && mouseGridY < WorldSettings.WORLD_HEIGHT;

        c.header("TILE");
        if (!inside) {
            c.line("Move mouse over the world", MUTED);
            return;
        }

        EnvironmentTile tile = simulation.getEnvGrid()[mouseGridX][mouseGridY];
        c.line("Grid: X=" + mouseGridX + "  Y=" + mouseGridY);
        c.line("Type: " + tileType(tile));
        c.line(String.format(Locale.ROOT, "Humidity: %.0f%%   Light: %.0f%%",
            tile.humidity() * 100f, tile.availableLight * 100f));
        c.line(String.format(Locale.ROOT, "Minerals: %.1f / %.1f",
            tile.availableMinerals, tile.maxMinerals));

        TreeNode node = tile.getOccupantNode();
        if (node != null) {
            c.header("NODE");
            c.line("Type: " + node.type() + "   In soil: " + node.isInSoilContext);
            c.line("Direction: " + node.direction + "   Clone: " + node.isClone);
            if (node.isBud() || node.isDormantBud()) {
                c.line("Rule index: " + node.ruleIndex());
            }
            if (!node.pendingXDirections.isEmpty()) {
                c.line("Pending X: " + node.pendingXDirections.size());
            }
        }
    }

    private static String seasonName(WorldSettings settings) {
        if (settings.isWetSeason) return "Wet season";
        if (settings.isDrought) return "Drought";
        return "Normal";
    }

    private static String rainText(WorldSettings settings) {
        if (settings.rainIntensity <= 0f) return "Rain: off";
        return String.format(Locale.ROOT, "Rain: on (intensity %.2f, %d ticks left)",
            settings.rainIntensity, settings.rainRemainingTicks);
    }

    private static String tileType(EnvironmentTile tile) {
        if (tile.isSoil) {
            return tile.horizon == null ? "Soil" : "Soil (" + tile.horizon.name() + ")";
        }
        return tile.hasWater ? "Ocean water" : "Air";
    }

    /**
     * Одна колонка: держит текущую высоту и рисует строки с тенью.
     * <p>
     * {@code rightAligned} — для правой колонки: каждая строка считается
     * через {@link GlyphLayout} и прижимается к правому краю.
     */
    private final class Column {
        private final float anchorX;
        private final boolean rightAligned;
        private float y;

        Column(float anchorX, boolean rightAligned) {
            this.anchorX = anchorX;
            this.rightAligned = rightAligned;
            this.y = HUD_HEIGHT - MARGIN;
        }

        void header(String text) {
            y -= SECTION_GAP;
            line(text, ACCENT);
        }

        void line(String text) {
            line(text, WHITE);
        }

        void line(String text, Color color) {
            float x = anchorX;
            if (rightAligned) {
                glyph.setText(font, text);
                x -= glyph.width;
            }
            // Тень: HUD читается и над светлым небом, и над пёстрой почвой.
            font.setColor(SHADOW);
            font.draw(hudBatch, text, x + 1f, y - 1f);
            font.setColor(color);
            font.draw(hudBatch, text, x, y);
            y -= LINE_HEIGHT;
        }
    }

    public void dispose() {
        hudBatch.dispose();
        font.dispose();
    }
}
