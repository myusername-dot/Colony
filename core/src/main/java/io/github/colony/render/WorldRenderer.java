package io.github.colony.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.OrthographicCamera;
import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.tree.Seed;
import io.github.colony.organism.tree.Tree;
import io.github.colony.simulationengine.SimulationEngine;

import java.util.List;

/**
 * Собирает рендер мира: фон/почва, вода, организмы и HUD.
 * <p>
 * HUD живёт в собственном {@code FitViewport} и обновляется в
 * {@link #resize(int, int)}; мир — в камере {@code Colony}.
 */
public class WorldRenderer {
    private final OrthographicCamera camera;
    private final WaterShaderRenderer waterRenderer;
    private final TerrainRenderer terrainRenderer;
    private final OrganismRenderer organismRenderer;
    private final HUDRenderer hudRenderer;

    public WorldRenderer(OrthographicCamera camera) {
        this.camera = camera;
        this.waterRenderer = new WaterShaderRenderer();
        this.terrainRenderer = new TerrainRenderer();
        this.organismRenderer = new OrganismRenderer();
        this.hudRenderer = new HUDRenderer();
    }

    /** Сообщить рендерам новый размер окна (прежде всего — HUD). */
    public void resize(int width, int height) {
        hudRenderer.resize(width, height);
    }

    public void render(SimulationEngine simulation, WorldSettings settings) {
        boolean shadersEnabled = (settings.shadersMode == WorldSettings.ShadersMode.ENABLE);
        EnvironmentTile[][] grid = simulation.getEnvGrid();

        // 1. Фон и Земля
        terrainRenderer.render(Gdx.graphics.getDeltaTime(), camera, grid, settings,
            shadersEnabled, simulation.plantZoneMinX());

        // 2. Вода (Шейдер)
        if (shadersEnabled) {
            waterRenderer.update(Gdx.graphics.getDeltaTime(), settings.rainIntensity);
            // Если нужно: waterRenderer.updateShadowMap(grid);
            waterRenderer.render(camera, settings, grid);
        }
    }

    public void renderOrganic(List<Tree> trees, List<Seed> seeds, WorldSettings settings,
                              float delta) {
        organismRenderer.render(camera, trees, seeds, settings, delta);
    }

    public void drawHUD(SimulationEngine simulation, WorldSettings settings, int mouseGridX, int mouseGridY) {
        hudRenderer.render(simulation, settings, mouseGridX, mouseGridY);
    }

    public void dispose() {
        terrainRenderer.dispose();
        organismRenderer.dispose();
        hudRenderer.dispose();
        waterRenderer.dispose();
    }
}
