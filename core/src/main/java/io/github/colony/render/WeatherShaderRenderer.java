package io.github.colony.render;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldSettings;

public class WeatherShaderRenderer {

    // Используем степень двойки (4.0, 8.0, 16.0), чтобы деление в шейдере было точным без погрешностей
    private static final float PIXEL_SUBDIVISIONS = 4.0f;

    private static final String VERTEX_SHADER =
        "attribute vec4 a_position;\n" +
            "attribute vec4 a_color;\n" +
            "attribute vec2 a_texCoord0;\n" +
            "uniform mat4 u_projTrans;\n" +
            "varying vec4 v_color;\n" +
            "varying vec2 v_worldPos;\n" +
            "varying vec2 v_texCoord0;\n" +
            "void main() {\n" +
            "    v_color = a_color;\n" +
            "    v_worldPos = a_position.xy;\n" +
            "    v_texCoord0 = a_texCoord0;\n" +
            "    gl_Position = u_projTrans * a_position;\n" +
            "}";

    private static final String FRAGMENT_SHADER =
        "#ifdef GL_ES\n" +
            "precision highp float;\n" + // highp убирает плавание пикселей при зуме
            "#endif\n" +
            "varying vec4 v_color;\n" +
            "varying vec2 v_worldPos;\n" +
            "varying vec2 v_texCoord0;\n" +
            "uniform sampler2D u_texture;\n" +
            "uniform float u_time;\n" +
            "uniform float u_cloudOffset;\n" +
            "uniform float u_rainPhase;\n" +
            "uniform float u_cellSize;\n" +
            "uniform float u_pixelSubdivisions;\n" +
            "uniform vec2 u_worldSize;\n" +
            "uniform float u_waterLevel;\n" +
            "uniform float u_rainIntensity;\n" +
            "uniform float u_wetSeason;\n" +
            "uniform float u_drought;\n" +
            "\n" +
            "float hash(vec2 p) {\n" +
            "    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);\n" +
            "}\n" +
            "\n" +
            "float noise(vec2 p) {\n" +
            "    vec2 i = floor(p);\n" +
            "    vec2 f = fract(p);\n" +
            "    vec2 u = f * f * (3.0 - 2.0 * f);\n" +
            "    return mix(mix(hash(i + vec2(0.0, 0.0)), hash(i + vec2(1.0, 0.0)), u.x),\n" +
            "               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);\n" +
            "}\n" +
            "\n" +
            "float fbm(vec2 p) {\n" +
            "    float v = 0.0;\n" +
            "    float a = 0.5;\n" +
            "    for (int i = 0; i < 4; i++) {\n" +
            "        v += a * noise(p);\n" +
            "        p = p * 2.02 + vec2(1.7, 9.2);\n" +
            "        a *= 0.5;\n" +
            "    }\n" +
            "    return v;\n" +
            "}\n" +
            "\n" +
            "// Матрица Байера 4x4 для пиксельного дизеринга\n" +
            "float bayer4x4(vec2 pixelCoord) {\n" +
            "    vec2 p = mod(floor(pixelCoord + 0.001), 4.0);\n" +
            "    float x = p.x;\n" +
            "    float y = p.y;\n" +
            "    float index = 0.0;\n" +
            "    if (y < 0.5) {\n" +
            "        index = (x < 0.5) ? 0.0 : (x < 1.5) ? 8.0 : (x < 2.5) ? 2.0 : 10.0;\n" +
            "    } else if (y < 1.5) {\n" +
            "        index = (x < 0.5) ? 12.0 : (x < 1.5) ? 4.0 : (x < 2.5) ? 14.0 : 6.0;\n" +
            "    } else if (y < 2.5) {\n" +
            "        index = (x < 0.5) ? 3.0 : (x < 1.5) ? 11.0 : (x < 2.5) ? 1.0 : 9.0;\n" +
            "    } else {\n" +
            "        index = (x < 0.5) ? 15.0 : (x < 1.5) ? 7.0 : (x < 2.5) ? 13.0 : 5.0;\n" +
            "    }\n" +
            "    return (index / 16.0) - 0.5;\n" +
            "}\n" +
            "\n" +
            "// Слой падающих капель дождя\n" +
            "float rainLayer(vec2 uv, float scale, float speed, float angle) {\n" +
            "    uv.x += uv.y * angle;\n" +
            "    uv.y += u_rainPhase * speed;\n" +
            "    vec2 grid = vec2(uv.x * scale, uv.y * scale * 0.18);\n" +
            "    vec2 id = floor(grid);\n" +
            "    vec2 f = fract(grid);\n" +
            "    float rnd = hash(id);\n" +
            "    if (rnd > 0.22) return 0.0;\n" +
            "    float xOffset = fract(rnd * 37.0) * 0.6 + 0.2;\n" +
            "    float line = 1.0 - smoothstep(0.0, 0.08, abs(f.x - xOffset));\n" +
            "    float streak = smoothstep(0.0, 0.3, f.y) * (1.0 - smoothstep(0.7, 1.0, f.y));\n" +
            "    return line * streak * fract(rnd * 19.0);\n" +
            "}\n" +
            "\n" +
            "void main() {\n" +
            "    // 1. Стабильное вычисление пиксельной сетки в координатах клеток (избавляет от бага при зуме)\n" +
            "    vec2 cellUV = v_worldPos / u_cellSize;\n" +
            "    // Добавляем крошечный эпсилон (1e-4), чтобы избежать дрожания границ при float-делении\n" +
            "    vec2 pixelCoord = floor(cellUV * u_pixelSubdivisions + 0.0001);\n" +
            "    vec2 uv = (pixelCoord + 0.5) / u_pixelSubdivisions;\n" +
            "    vec2 snappedWorldPos = uv * u_cellSize;\n" +
            "\n" +
            "    float heightNorm = clamp(snappedWorldPos.y / u_worldSize.y, 0.0, 1.0);\n" +
            "    float light = clamp(v_color.r, 0.25, 1.0);\n" +
            "    float dither = bayer4x4(pixelCoord);\n" +
            "\n" +
            "    // 2. Градиент неба с пиксельным дизерингом\n" +
            "    vec3 clearSkyTop = vec3(0.30, 0.56, 0.88);\n" +
            "    vec3 clearSkyBot = vec3(0.68, 0.85, 0.96);\n" +
            "    vec3 wetSkyTop   = vec3(0.20, 0.25, 0.31);\n" +
            "    vec3 wetSkyBot   = vec3(0.40, 0.45, 0.50);\n" +
            "    vec3 drySkyTop   = vec3(0.58, 0.45, 0.32);\n" +
            "    vec3 drySkyBot   = vec3(0.84, 0.68, 0.46);\n" +
            "\n" +
            "    float gradFactor = clamp(smoothstep(0.15, 0.95, heightNorm) + dither * 0.14, 0.0, 1.0);\n" +
            "    gradFactor = floor(gradFactor * 6.0) / 5.0;\n" +
            "\n" +
            "    vec3 clearColor = mix(clearSkyBot, clearSkyTop, gradFactor);\n" +
            "    vec3 wetColor   = mix(wetSkyBot, wetSkyTop, gradFactor);\n" +
            "    vec3 dryColor   = mix(drySkyBot, drySkyTop, gradFactor);\n" +
            "\n" +
            "    vec3 skyColor = clearColor;\n" +
            "    skyColor = mix(skyColor, wetColor, u_wetSeason);\n" +
            "    skyColor = mix(skyColor, dryColor, u_drought);\n" +
            "\n" +
            "    // 3. Пиксельные облака с четкими ступеньками и тенью снизу\n" +
            "    vec2 cloudUV = vec2(uv.x * 0.035 + u_cloudOffset, uv.y * 0.09);\n" +
            "    float cloudNoise = fbm(cloudUV);\n" +
            "    float cloudMask = smoothstep(0.35, 0.90, heightNorm);\n" +
            "    float cloudThreshold = mix(0.54, 0.32, u_wetSeason);\n" +
            "\n" +
            "    float cloudDensity = (cloudNoise * cloudMask) - cloudThreshold;\n" +
            "    float cloudStep = floor((cloudDensity + dither * 0.06) * 14.0);\n" +
            "\n" +
            "    if (cloudStep > 0.0 && u_drought < 0.8) {\n" +
            "        vec3 cloudBase = mix(vec3(0.76, 0.84, 0.92), vec3(0.22, 0.25, 0.30), u_wetSeason);\n" +
            "        vec3 cloudHigh = mix(vec3(0.96, 0.98, 1.00), vec3(0.34, 0.38, 0.44), u_wetSeason);\n" +
            "        vec3 cColor = (cloudStep > 2.0) ? cloudHigh : cloudBase;\n" +
            "        float cAlpha = mix(0.75, 0.90, u_wetSeason) * (1.0 - u_drought);\n" +
            "        skyColor = mix(skyColor, cColor, cAlpha);\n" +
            "    }\n" +
            "\n" +
            "    // 5. Освещенность тайла (с пиксельным дизерингом на границах тени)\n" +
            "    float quantizedLight = floor((light + dither * 0.08) * 6.0) / 6.0;\n" +
            "    skyColor *= clamp(quantizedLight, 0.25, 1.0);\n" +
            "\n" +
            "    // 6. Пыльная дымка у поверхности при засухе\n" +
            "    if (u_drought > 0.01) {\n" +
            "        float dustHaze = (1.0 - smoothstep(0.0, 0.45, heightNorm));\n" +
            "        float dustNoise = fbm(vec2(uv.x * 0.07 + u_time * 0.09, uv.y * 0.07));\n" +
            "        float dustPixel = step(0.45, dustHaze * dustNoise * 1.6 + dither * 0.22);\n" +
            "        vec3 dustColor = vec3(0.76, 0.62, 0.42) * clamp(quantizedLight, 0.25, 1.0);\n" +
            "        skyColor = mix(skyColor, dustColor, dustPixel * 0.55 * u_drought);\n" +
            "    }\n" +
            "\n" +
            "    // 7. Дождь: используем гладкие cellUV, чтобы капли не ломались при зуме,\n" +
            "    // и приглушаем их цвет в сезон дождей, чтобы они не резали глаз на темном фоне\n" +
            "    if (u_rainIntensity > 0.01 && v_worldPos.y > u_waterLevel) {\n" +
            "        float r1 = rainLayer(cellUV, 1.8, 28.0, 0.18);\n" +
            "        float r2 = rainLayer(cellUV + vec2(13.7, 5.2), 2.9, 20.0, 0.15);\n" +
            "        float rainDrops = (r1 * 0.7 + r2 * 0.45) * u_rainIntensity;\n" +
            "\n" +
            "        // В ясную погоду (грибной дождь) капли светлее, в сезон дождей — темнее и сдержаннее\n" +
            "        vec3 clearRainColor = vec3(0.72, 0.82, 0.92);\n" +
            "        vec3 wetRainColor   = vec3(0.42, 0.48, 0.55);\n" +
            "        vec3 rainColor = mix(clearRainColor, wetRainColor, u_wetSeason) * mix(0.45, 0.95, light);\n" +
            "\n" +
            "        float maxRainAlpha = mix(0.55, 0.38, u_wetSeason);\n" +
            "        skyColor = mix(skyColor, rainColor, clamp(rainDrops, 0.0, maxRainAlpha));\n" +
            "    }\n" +
            "\n" +
            "    // 8. Финальное ограничение палитры\n" +
            "    skyColor = floor(skyColor * 20.0 + 0.5) / 20.0;\n" +
            "\n" +
            "    gl_FragColor = vec4(skyColor, 1.0) * texture2D(u_texture, v_texCoord0);\n" +
            "}";
    private final SpriteBatch batch;
    private final ShaderProgram shader;
    private final Texture whitePixel;
    private float elapsedTime = 0f;
    private float rainPhase = 0f;
    /** Накопленный сдвиг облаков: ветер плавно меняет направление. */
    private float cloudOffset = 0f;
    private float wetBlend = 0f;
    private float droughtBlend = 0f;
    private boolean compiled = false;

    public WeatherShaderRenderer() {
        this.batch = new SpriteBatch();
        this.shader = new ShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        if (!shader.isCompiled()) {
            System.err.println("WeatherRenderer: shader compile failed");
            System.err.println(shader.getLog());
            compiled = false;
        } else {
            compiled = true;
        }
        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        this.whitePixel = new Texture(pm);
        pm.dispose();
    }

    public void update(float delta, WorldSettings settings) {
        elapsedTime += delta;
        rainPhase += delta;
        // Ветер меняет направление, а не дует всё время влево: облака
        // уходят то в одну, то в другую сторону (в среднем равномерно).
        cloudOffset += delta * 0.04f * (float) Math.sin(elapsedTime * 0.06f);
        boolean showWeather = settings.simulationSpeed < 30;
        float targetWet = (showWeather && settings.isWetSeason) ? 1f : 0f;
        float targetDrought = (showWeather && settings.isDrought) ? 1f : 0f;
        float blendSpeed = Math.min(1f, delta * 1.5f);
        wetBlend += (targetWet - wetBlend) * blendSpeed;
        droughtBlend += (targetDrought - droughtBlend) * blendSpeed;
    }

    public void render(OrthographicCamera camera, WorldSettings settings, EnvironmentTile[][] grid, boolean waterShaderEnabled) {
        if (!compiled) return;
        float cellSize = WorldSettings.CELL_SIZE_PX;
        float worldW = WorldSettings.WORLD_WIDTH * cellSize;
        float worldH = WorldSettings.WORLD_HEIGHT * cellSize;
        boolean showWeather = settings.simulationSpeed < 30;
        shader.bind();
        shader.setUniformMatrix("u_projTrans", camera.combined);
        shader.setUniformf("u_time", elapsedTime);
        shader.setUniformf("u_cloudOffset", cloudOffset);
        shader.setUniformf("u_rainPhase", rainPhase);
        shader.setUniformf("u_cellSize", cellSize);
        shader.setUniformf("u_pixelSubdivisions", PIXEL_SUBDIVISIONS);
        shader.setUniformf("u_worldSize", worldW, worldH);
        shader.setUniformf("u_waterLevel", settings.currentWaterHeight * cellSize);
        shader.setUniformf("u_rainIntensity", showWeather ? settings.rainIntensity : 0f);
        shader.setUniformf("u_wetSeason", wetBlend);
        shader.setUniformf("u_drought", droughtBlend);
        batch.setProjectionMatrix(camera.combined);
        batch.setShader(shader);
        batch.begin();
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            for (int y = 0; y < WorldSettings.WORLD_HEIGHT; y++) {
                EnvironmentTile tile = grid[x][y];
                if (tile.isSoil) continue;
                float light;
                if (tile.hasWater && waterShaderEnabled) {
                    light = Math.max(0.25f, 1f - tile.biologicalShade);
                } else {
                    light = Math.max(0.25f, tile.availableLight);
                }
                batch.setColor(light, 1f, 1f, 1f);
                batch.draw(whitePixel, x * cellSize, y * cellSize, cellSize, cellSize);
            }
        }
        batch.end();
        batch.setColor(Color.WHITE);
        batch.setShader(null);
    }

    public void dispose() {
        batch.dispose();
        shader.dispose();
        whitePixel.dispose();
    }
}
