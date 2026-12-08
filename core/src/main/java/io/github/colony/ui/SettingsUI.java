package io.github.colony.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import com.kotcrab.vis.ui.VisUI;
import com.kotcrab.vis.ui.widget.*;
import io.github.colony.environment.WorldSettings;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Экранные настройки среды на VisUI.
 * <p>
 * Все параметры здесь читаются системами каждый тик, поэтому тащить
 * ползунок можно прямо во время симуляции. Настройки, которые меняют
 * генерацию мира ({@code initialRainTank}, {@code oceanUnitPerTile},
 * {@code submergedSoilDepth}, рельеф), сюда сознательно не вынесены:
 * их изменение требует пересоздания мира, а не одного присваивания.
 * <p>
 * Окна сгруппированы по агрегатам: почва, вода, климат, мир. Открытые окна
 * переиспользуются, а не плодятся копиями.
 */
public class SettingsUI {

    private final Stage stage;
    private final WorldSettings settings;
    private final Map<String, VisWindow> windows = new HashMap<>();

    public SettingsUI(WorldSettings settings) {
        this.settings = settings;
        this.stage = new Stage(new ScreenViewport());

        if (!VisUI.isLoaded()) {
            VisUI.load(VisUI.SkinScale.X1);
        }

        buildMenu();
    }

    private void buildMenu() {
        MenuBar menuBar = new MenuBar();
        Menu settingsMenu = new Menu("Настройки");

        MenuItem soilItem = new MenuItem("Почва");
        MenuItem waterItem = new MenuItem("Вода");
        MenuItem climateItem = new MenuItem("Климат");
        MenuItem worldItem = new MenuItem("Мир");

        settingsMenu.addItem(soilItem);
        settingsMenu.addItem(waterItem);
        settingsMenu.addItem(climateItem);
        settingsMenu.addItem(worldItem);
        menuBar.addMenu(settingsMenu);

        soilItem.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent event, Actor actor) { showSoilWindow(); }
        });
        waterItem.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent event, Actor actor) { showWaterWindow(); }
        });
        climateItem.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent event, Actor actor) { showClimateWindow(); }
        });
        worldItem.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent event, Actor actor) { showWorldWindow(); }
        });

        VisTable menuTable = new VisTable();
        menuTable.setFillParent(true);
        menuTable.top().left();
        menuTable.add(menuBar.getTable()).fillX().expandX();
        stage.addActor(menuTable);
    }

    private void showSoilWindow() {
        showWindow("soil", "Почва", 380f, 360f, table -> {
            addSlider(table, "Макс. минералы почвы: ", 10f, 500f, 5f,
                settings.maxSoilMinerals, v -> settings.maxSoilMinerals = v);
            addSlider(table, "Вымывание водой: ", 0f, 3f, 0.05f,
                settings.soilLeachingFactor, v -> settings.soilLeachingFactor = v);
            addSlider(table, "Испарение почвы: ", 0f, 0.05f, 0.001f,
                settings.soilEvaporationRate, v -> settings.soilEvaporationRate = v);
            addSlider(table, "Испарение в засуху: ", 0f, 0.1f, 0.002f,
                settings.soilEvaporationRateDrought, v -> settings.soilEvaporationRateDrought = v);
        });
    }

    private void showWaterWindow() {
        showWindow("water", "Вода", 380f, 450f, table -> {
            addSlider(table, "Макс. минералы океана: ", 1f, 50f, 0.5f,
                settings.maxOceanMinerals, v -> settings.maxOceanMinerals = v);
            addSlider(table, "Геотерм. источники: ", 0f, 0.2f, 0.005f,
                settings.oceanGeothermalRate, v -> settings.oceanGeothermalRate = v);
            addSlider(table, "Скорость течений: ", 0f, 0.5f, 0.01f,
                settings.oceanCurrentSpeed, v -> settings.oceanCurrentSpeed = v);
            addSlider(table, "Испарение океана: ", 0f, 5f, 0.1f,
                settings.oceanEvaporationRate, v -> settings.oceanEvaporationRate = v);
            addSlider(table, "Доля дождя в океан: ", 0f, 1f, 0.05f,
                settings.rainOceanShare, v -> settings.rainOceanShare = v);
        });
    }

    private void showClimateWindow() {
        showWindow("climate", "Климат", 380f, 530f, table -> {
            addSlider(table, "Дождь, норма: ", 0f, 1f, 0.01f,
                settings.rainChanceNormal, v -> settings.rainChanceNormal = v);
            addSlider(table, "Дождь, сезон дождей: ", 0f, 1f, 0.01f,
                settings.rainChanceWet, v -> settings.rainChanceWet = v);
            addSlider(table, "Дождь, засуха: ", 0f, 1f, 0.01f,
                settings.rainChanceDrought, v -> settings.rainChanceDrought = v);
            addSlider(table, "Макс. дождь на тайл: ", 0f, 2f, 0.05f,
                settings.rainPerTile, v -> settings.rainPerTile = v);
            addIntSlider(table, "Длина сезона, тиков: ", 30f, 1000f, 10f,
                settings.seasonDurationTicks, v -> settings.seasonDurationTicks = v);
            addSlider(table, "Поглощение света водой: ", 0f, 0.2f, 0.005f,
                settings.lightWaterAbsorption, v -> settings.lightWaterAbsorption = v);
        });
    }

    private void showWorldWindow() {
        showWindow("world", "Мир", 380f, 230f, table -> {
            addCheckBox(table, "Показывать HUD (F1)", settings.showHud,
                v -> settings.showHud = v);
            addCheckBox(table, "Мерцание листьев и теней (T)", settings.enhancedShadows,
                v -> settings.enhancedShadows = v);
            addCheckBox(table, "Шейдеры воды и погоды (K)",
                settings.shadersMode == WorldSettings.ShadersMode.ENABLE,
                v -> settings.shadersMode = v
                    ? WorldSettings.ShadersMode.ENABLE
                    : WorldSettings.ShadersMode.DISABLE);
        });
    }

    private void showWindow(String key, String title, float width, float height,
                            Consumer<VisTable> content) {
        VisWindow existing = windows.get(key);
        if (existing != null && existing.getStage() != null) {
            existing.toFront();
            return;
        }

        VisWindow window = new VisWindow(title, true);
        window.setSize(width, height);
        window.centerWindow();
        window.setMovable(true);
        window.addCloseButton();

        VisTable table = new VisTable(true);
        table.defaults().left().pad(6);
        content.accept(table);

        window.add(table).fill().expand().pad(10);
        stage.addActor(window);
        windows.put(key, window);
    }

    /** Подпись + ползунок; значение пишется в settings сразу при движении. */
    private void addSlider(VisTable table, String prefix,
                           float min, float max, float step, float initial,
                           Consumer<Float> setter) {
        final VisLabel label = new VisLabel();
        final VisSlider slider = new VisSlider(min, max, step, false);
        slider.setValue(initial);
        updateLabel(label, prefix, initial);
        slider.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                float value = slider.getValue();
                setter.accept(value);
                updateLabel(label, prefix, value);
            }
        });
        table.add(label).left().row();
        table.add(slider).fillX().expandX().row();
    }

    /** Ползунок с целым значением (длина сезона). */
    private void addIntSlider(VisTable table, String prefix,
                              float min, float max, float step, int initial,
                              Consumer<Integer> setter) {
        final VisLabel label = new VisLabel();
        final VisSlider slider = new VisSlider(min, max, step, false);
        slider.setValue(initial);
        label.setText(prefix + initial);
        slider.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                int value = Math.round(slider.getValue());
                setter.accept(value);
                label.setText(prefix + value);
            }
        });
        table.add(label).left().row();
        table.add(slider).fillX().expandX().row();
    }

    private void addCheckBox(VisTable table, String text, boolean initial,
                             Consumer<Boolean> setter) {
        final VisCheckBox box = new VisCheckBox(text, initial);
        box.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                setter.accept(box.isChecked());
            }
        });
        table.add(box).left().row();
    }

    private void updateLabel(VisLabel label, String prefix, float value) {
        String formatted;
        if (Math.abs(value) < 0.1f) {
            formatted = String.format(Locale.ROOT, "%.3f", value);
        } else if (Math.abs(value) < 10f) {
            formatted = String.format(Locale.ROOT, "%.2f", value);
        } else {
            formatted = String.format(Locale.ROOT, "%.1f", value);
        }
        label.setText(prefix + formatted);
    }

    public void updateAndDraw() {
        stage.act(Gdx.graphics.getDeltaTime());
        stage.draw();
    }

    public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
    }

    public Stage getStage() {
        return stage;
    }

    public void dispose() {
        stage.dispose();
        if (VisUI.isLoaded()) {
            VisUI.dispose();
        }
    }
}
