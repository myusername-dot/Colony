package io.github.colony.render;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.SoilHorizon;
import io.github.colony.environment.WorldSettings;

public class TerrainRenderer {
    private final ShapeRenderer shapeRenderer;
    private final WeatherShaderRenderer weatherShaderRenderer;
    private final SpriteBatch worldBatch;
    private final Texture texGround, texGroundDeep, texGroundTop;

    private final Color colorAir = new Color(0.5f, 0.7f, 0.9f, 1f);
    private final Color colorWater = new Color(0.0f, 0.4f, 0.8f, 0.6f);
    private final Color colorWetAir = new Color(0.35f, 0.4f, 0.45f, 1f);
    private final Color colorDroughtAir = new Color(0.65f, 0.55f, 0.45f, 1f);

    // Тинты для почвенных горизонтов
    private final Color tintHumus = new Color(1.0f, 1.0f, 1.0f, 1f);
    private final Color tintEluvial = new Color(1.18f, 1.14f, 1.05f, 1f);   // Вымытый, светлый
    private final Color tintIlluvial = new Color(1.12f, 0.86f, 0.68f, 1f);  // Глинистый, рыжеватый
    private final Color tintBedrock = new Color(0.72f, 0.75f, 0.82f, 1f);   // Холодный серый камень

    public TerrainRenderer() {
        this.shapeRenderer = new ShapeRenderer();
        weatherShaderRenderer = new WeatherShaderRenderer();
        this.worldBatch = new SpriteBatch();

        this.texGround = new Texture("textures/ground.png");
        this.texGroundDeep = new Texture("textures/ground-deep.png");
        this.texGroundTop = new Texture("textures/ground-top.png");

        texGround.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        texGroundDeep.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        texGroundTop.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
    }

    public void render(float delta, OrthographicCamera camera, EnvironmentTile[][] grid,
                       WorldSettings settings, boolean shadersEnabled, int rootZoneMinX) {
        boolean showWeather = settings.simulationSpeed < 30;

        Color airColor = colorAir;
        if (showWeather) {
            if (settings.isWetSeason) airColor = colorWetAir;
            else if (settings.isDrought) airColor = colorDroughtAir;
        }

        shapeRenderer.setProjectionMatrix(camera.combined);

        // 1. ФОН (Воздух / Базовая вода)
        if (shadersEnabled) {
            weatherShaderRenderer.update(delta, settings);
            weatherShaderRenderer.render(camera, settings, grid, true);
        } else {
            shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
            for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
                for (int y = 0; y < WorldSettings.WORLD_HEIGHT; y++) {
                    EnvironmentTile tile = grid[x][y];
                    if (tile.isSoil) continue; // Землю рисуем текстурами

                    float px = x * WorldSettings.CELL_SIZE_PX;
                    float py = y * WorldSettings.CELL_SIZE_PX;
                    float r, g, b, a = 1f;

                    float light = Math.max(0.25f, tile.availableLight);
                    if (tile.hasWater) {
                        r = colorWater.r * light;
                        g = colorWater.g * light;
                        b = colorWater.b * light;
                        a = colorWater.a;
                    } else {
                        r = airColor.r * light;
                        g = airColor.g * light;
                        b = airColor.b * light;
                    }

                    shapeRenderer.setColor(r, g, b, a);
                    shapeRenderer.rect(px, py, WorldSettings.CELL_SIZE_PX, WorldSettings.CELL_SIZE_PX);
                }
            }
            shapeRenderer.end();
        }

        // 2. ЗЕМЛЯ (Текстуры + цвет горизонтов)
        worldBatch.setProjectionMatrix(camera.combined);
        worldBatch.begin();
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            for (int y = 0; y < WorldSettings.WORLD_HEIGHT; y++) {
                EnvironmentTile tile = grid[x][y];
                if (!tile.isSoil) continue;

                boolean isTop = (y == WorldSettings.WORLD_HEIGHT - 1) || !grid[x][y + 1].isSoil;
                float px = x * WorldSettings.CELL_SIZE_PX;
                float py = y * WorldSettings.CELL_SIZE_PX;
                float light = Math.max(isTop ? 0.7f : 0.42f, tile.availableLight);

                Texture tex = getTextureForTile(tile, isTop);
                Color tint = getTintForHorizon(tile.horizon);

                // Перемножаем освещение на оттенок горизонта (ограничиваем сверху 1.0f)
                float r = Math.min(1.0f, tint.r * light);
                float g = Math.min(1.0f, tint.g * light);
                float b = Math.min(1.0f, tint.b * light);

                worldBatch.setColor(r, g, b, 1f);
                worldBatch.draw(tex, px, py, WorldSettings.CELL_SIZE_PX, WorldSettings.CELL_SIZE_PX);
            }
        }
        worldBatch.end();

        // 2b. ОВЕРЛЕЙ: распределение воды / минералов по почве
        if (settings.overlayMode != WorldSettings.OverlayMode.OFF) {
            // Без явного блендинга альфа игнорируется и заливка становится
            // сплошной — поэтому включаем смешивание только на этот проход
            com.badlogic.gdx.Gdx.gl.glEnable(com.badlogic.gdx.graphics.GL20.GL_BLEND);
            com.badlogic.gdx.Gdx.gl.glBlendFunc(
                com.badlogic.gdx.graphics.GL20.GL_SRC_ALPHA,
                com.badlogic.gdx.graphics.GL20.GL_ONE_MINUS_SRC_ALPHA);

            shapeRenderer.setProjectionMatrix(camera.combined);
            shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
            boolean waterMode = settings.overlayMode == WorldSettings.OverlayMode.WATER;
            for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
                for (int y = 0; y < WorldSettings.WORLD_HEIGHT; y++) {
                    EnvironmentTile tile = grid[x][y];
                    if (!tile.isSoil) continue;
                    // Ниже барьера почва всегда насыщена (1.0) — незачем заливать,
                    // а активная полоса под водой должна быть видна
                    if (waterMode && y <= settings.soilFloorY()) continue;

                    float saturation;
                    if (waterMode) {
                        saturation = tile.humidity();          // та же величина, что в HUD
                    } else {
                        saturation = tile.maxMinerals > 0f
                            ? tile.availableMinerals / tile.maxMinerals
                            : 0f;
                    }
                    float t = Math.min(1f, Math.max(0f, saturation));

                    float px = x * WorldSettings.CELL_SIZE_PX;
                    float py = y * WorldSettings.CELL_SIZE_PX;
                    if (waterMode) {
                        // сухо — бледно-голубой, мокро — насыщенный синий
                        shapeRenderer.setColor(
                            0.75f - 0.70f * t,
                            0.85f - 0.60f * t,
                            1.00f,
                            0.25f + 0.55f * t);
                    } else {
                        // минералы: жёлтый (мало) → красный (избыток)
                        shapeRenderer.setColor(
                            0.95f,
                            0.75f - 0.55f * t,
                            0.15f,
                            0.25f + 0.60f * t);
                    }
                    shapeRenderer.rect(px, py, WorldSettings.CELL_SIZE_PX, WorldSettings.CELL_SIZE_PX);
                }
            }
            // Линия барьера: видно, докуда корни могут дотянуться
            int floor = settings.soilFloorY();
            for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
                if (floor < 0 || floor >= WorldSettings.WORLD_HEIGHT) continue;
                if (!grid[x][floor].isSoil) continue;
                shapeRenderer.setColor(1f, 1f, 0.2f, 0.9f);
                shapeRenderer.rect(x * WorldSettings.CELL_SIZE_PX,
                    floor * WorldSettings.CELL_SIZE_PX,
                    WorldSettings.CELL_SIZE_PX, 2f);
            }

            // Вторая граница: левая стенка растительной зоны — первая суша
            // правее океана, от уровня воды вниз до нижнего барьера.
            int level = settings.currentWaterHeight;
            if (rootZoneMinX > 0 && rootZoneMinX < WorldSettings.WORLD_WIDTH
                && level > floor) {
                shapeRenderer.setColor(1f, 0.6f, 0.15f, 0.9f);
                shapeRenderer.rect(
                    rootZoneMinX * WorldSettings.CELL_SIZE_PX - 1f,
                    floor * WorldSettings.CELL_SIZE_PX,
                    2f,
                    (level - floor) * WorldSettings.CELL_SIZE_PX);
            }

            shapeRenderer.end();

            com.badlogic.gdx.Gdx.gl.glDisable(com.badlogic.gdx.graphics.GL20.GL_BLEND);
        }
    }

    private Texture getTextureForTile(EnvironmentTile tile, boolean isTop) {
        if (isTop) return texGroundTop;
        if (tile.horizon == SoilHorizon.BEDROCK) return texGroundDeep;
        return texGround;
    }

    private Color getTintForHorizon(SoilHorizon horizon) {
        switch (horizon) {
            case ELUVIAL:
                return tintEluvial;
            case ILLUVIAL:
                return tintIlluvial;
            case BEDROCK:
                return tintBedrock;
            case HUMUS:
            default:
                return tintHumus;
        }
    }

    public void dispose() {
        shapeRenderer.dispose();
        worldBatch.dispose();
        texGround.dispose();
        texGroundDeep.dispose();
        texGroundTop.dispose();
    }
}
