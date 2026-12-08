package io.github.colony;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.graphics.OrthographicCamera;
import io.github.colony.environment.WorldSettings;
import io.github.colony.random.RandomSource;
import io.github.colony.render.WorldRenderer;
import io.github.colony.simulationengine.SimulationEngine;
import io.github.colony.ui.SettingsUI;

/**
 * Точка входа libGDX: создаёт мир, камеру, рендер и UI и обрабатывает ввод.
 * <p>
 * Камера работает в пикселях мира ({@link WorldSettings#CELL_SIZE_PX}),
 * HUD — в отдельном виртуальном разрешении. При изменении окна мир
 * сохраняет свой масштаб, а HUD вписывается в новое окно.
 */
public class Colony extends ApplicationAdapter {

    /** Зерно по умолчанию: мир воспроизводим от запуска к запуску. */
    public static final long DEFAULT_SEED = 44;
    private OrthographicCamera camera;
    private WorldSettings settings;
    private SimulationEngine simulation;
    private WorldRenderer renderer;

    private SettingsUI settingsUI;

    @Override
    public void create() {
        settings = new WorldSettings();
        camera = new OrthographicCamera();
        camera.setToOrtho(false, com.badlogic.gdx.Gdx.graphics.getWidth(), com.badlogic.gdx.Gdx.graphics.getHeight());
        // По умолчанию мир воспроизводим: одинаковый код + одинаковое зерно =
        // одна и та же симуляция. Своё зерно можно задать -Dcolony.seed=<n>.
        long seed = Long.getLong("colony.seed", DEFAULT_SEED);
        System.out.println("[Colony] simulation seed = " + seed);
        RandomSource rng = new RandomSource(seed);
        simulation = new SimulationEngine(settings, rng);
        renderer = new WorldRenderer(camera);

        // Инициализируем UI
        settingsUI = new SettingsUI(settings);

        camera.position.set((WorldSettings.WORLD_WIDTH * WorldSettings.CELL_SIZE_PX) / 2f, (WorldSettings.WORLD_HEIGHT * WorldSettings.CELL_SIZE_PX) / 2f, 0);
        camera.update();

        final com.badlogic.gdx.math.Vector3 lastTouch = new com.badlogic.gdx.math.Vector3();
        com.badlogic.gdx.InputMultiplexer multiplexer = new com.badlogic.gdx.InputMultiplexer();

        // ВАЖНО: Добавляем сцену интерфейса первой, чтобы она блокировала клики сквозь меню
        multiplexer.addProcessor(settingsUI.getStage());

        multiplexer.addProcessor(new com.badlogic.gdx.InputAdapter() {
            @Override
            public boolean keyDown(int keycode) {
                if (keycode == com.badlogic.gdx.Input.Keys.NUM_1) {
                    settings.simulationSpeed = 1;
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.NUM_2) {
                    settings.simulationSpeed = 2;
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.NUM_3) {
                    settings.simulationSpeed = 5;
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.NUM_4) {
                    settings.simulationSpeed = 15;
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.NUM_5) {
                    settings.simulationSpeed = 30;
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.NUM_6) {
                    settings.simulationSpeed = 100;
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.NUM_7) {
                    settings.simulationSpeed = 1000;
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.NUM_8) {
                    settings.simulationSpeed = 10000;
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.SPACE) {
                    simulation.spawnTestSeed();
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.P) {
                    settings.paused = !settings.paused;
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.F1) {
                    settings.showHud = !settings.showHud;
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.PERIOD) {  // клавиша "."
                    if (settings.paused) {
                        simulation.updateStep();
                        settings.totalTicksPassed++;
                    }
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.T) {
                    settings.enhancedShadows = !settings.enhancedShadows;
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.C) {
                    WorldSettings.TreeColorMode[] modes = WorldSettings.TreeColorMode.values();
                    int next = (settings.treeColorMode.ordinal() + 1) % modes.length;
                    settings.treeColorMode = modes[next];
                    System.out.println("Tree color mode: " + settings.treeColorMode);
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.O) {
                    WorldSettings.OrganismRenderMode[] modes =
                        WorldSettings.OrganismRenderMode.values();
                    int next = (settings.organismRenderMode.ordinal() + 1) % modes.length;
                    settings.organismRenderMode = modes[next];
                    System.out.println("Organism render: " + settings.organismRenderMode);
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.V) {
                    WorldSettings.OverlayMode[] modes = WorldSettings.OverlayMode.values();
                    int next = (settings.overlayMode.ordinal() + 1) % modes.length;
                    settings.overlayMode = modes[next];
                    System.out.println("Overlay: " + settings.overlayMode);
                    return true;
                }
                if (keycode == com.badlogic.gdx.Input.Keys.K) {
                    WorldSettings.ShadersMode[] modes = WorldSettings.ShadersMode.values();
                    int next = (settings.shadersMode.ordinal() + 1) % modes.length;
                    settings.shadersMode = modes[next];
                    System.out.println("Shaders mode: " + settings.shadersMode);
                    return true;
                }
                return false;
            }

            @Override
            public boolean scrolled(float amountX, float amountY) {
                camera.zoom += amountY * 0.05f;
                if (camera.zoom < 0.1f) camera.zoom = 0.1f;
                if (camera.zoom > 5.0f) camera.zoom = 5.0f;
                camera.update();
                return true;
            }

            @Override
            public boolean touchDown(int screenX, int screenY, int pointer, int button) {
                lastTouch.set(screenX, screenY, 0);
                return false;
            }

            @Override
            public boolean touchDragged(int screenX, int screenY, int pointer) {
                if (com.badlogic.gdx.Gdx.input.isButtonPressed(com.badlogic.gdx.Input.Buttons.RIGHT)) {
                    float deltaX = screenX - lastTouch.x;
                    float deltaY = screenY - lastTouch.y;
                    camera.position.x -= deltaX * camera.zoom;
                    camera.position.y += deltaY * camera.zoom;
                    camera.update();
                    lastTouch.set(screenX, screenY, 0);
                    return true;
                }
                return false;
            }
        });

        com.badlogic.gdx.Gdx.input.setInputProcessor(multiplexer);
    }

    @Override
    public void render() {
        float delta = com.badlogic.gdx.Gdx.graphics.getDeltaTime();
        com.badlogic.gdx.utils.ScreenUtils.clear(0, 0, 0, 1);

        if (!settings.paused) {
            settings.climateTimer += delta;
            if (settings.climateTimer >= settings.spawnInterval) {
                for (int i = 0; i < settings.simulationSpeed; i++) {
                    simulation.updateStep();
                    settings.totalTicksPassed++;
                    simulation.maybeLogAnalytics(settings.totalTicksPassed);
                }
                settings.climateTimer = 0f;
            }
        }
        com.badlogic.gdx.math.Vector3 mouseWorldCoords = new com.badlogic.gdx.math.Vector3(com.badlogic.gdx.Gdx.input.getX(), com.badlogic.gdx.Gdx.input.getY(), 0);
        camera.unproject(mouseWorldCoords);
        int mouseGridX = (int) (mouseWorldCoords.x / WorldSettings.CELL_SIZE_PX);
        int mouseGridY = (int) (mouseWorldCoords.y / WorldSettings.CELL_SIZE_PX);
        renderer.render(simulation, settings);
        renderer.renderOrganic(simulation.getTrees(), simulation.getSeeds(), settings, delta);
        renderer.drawHUD(simulation, settings, mouseGridX, mouseGridY);

        // UI настроек рисуется поверх мира и HUD.
        settingsUI.updateAndDraw();
    }

    @Override
    public void resize(int width, int height) {
        camera.viewportWidth = width;
        camera.viewportHeight = height;
        camera.update();

        // HUD — свой FitViewport; UI — свой ScreenViewport.
        renderer.resize(width, height);
        settingsUI.resize(width, height);
    }

    @Override
    public void dispose() {
        renderer.dispose();
        settingsUI.dispose();
        simulation.dispose();
    }
}
