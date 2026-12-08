package io.github.colony.render;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldSettings;

public class WaterShaderRenderer {

    // Используем ту же степень двойки, что и в WeatherShaderRenderer, для единого размера пикселя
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
            "precision highp float;\n" +
            "#endif\n" +
            "varying vec4 v_color;\n" +
            "varying vec2 v_worldPos;\n" +
            "varying vec2 v_texCoord0;\n" +
            "uniform sampler2D u_texture;\n" +
            "uniform float u_time;\n" +
            "uniform float u_wavePhase;\n" +
            "uniform float u_waterLevel;\n" +
            "uniform float u_cellSize;\n" +
            "uniform float u_pixelSubdivisions;\n" +
            "uniform float u_rainIntensity;\n" +
            "uniform float u_murkiness;\n" +
            "\n" +
            "vec2 hash2(vec2 p) {\n" +
            "    return fract(sin(vec2(dot(p, vec2(127.1, 311.7)), dot(p, vec2(269.5, 183.3)))) * 43758.5453);\n" +
            "}\n" +
            "\n" +
            "// Матрица Байера 4x4 для пиксельного дизеринга (идентична погоде)\n" +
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
            "float voronoiCaustic(vec2 x, float time) {\n" +
            "    vec2 n = floor(x);\n" +
            "    vec2 f = fract(x);\n" +
            "    float m = 8.0;\n" +
            "    for (int j = -1; j <= 1; j++) {\n" +
            "        for (int i = -1; i <= 1; i++) {\n" +
            "            vec2 g = vec2(float(i), float(j));\n" +
            "            vec2 o = hash2(n + g);\n" +
            "            o = 0.5 + 0.45 * sin(time * 1.4 + 6.2831 * o);\n" +
            "            vec2 r = g + o - f;\n" +
            "            float d = dot(r, r);\n" +
            "            m = min(m, d);\n" +
            "        }\n" +
            "    }\n" +
            "    return pow(clamp(m, 0.0, 1.0), 3.0);\n" +
            "}\n" +
            "\n" +
            "float surfaceWave(float x, float phase, float rain) {\n" +
            "    float amp = mix(0.25, 0.65, rain);\n" +
            "    float w = 0.0;\n" +
            "    w += sin(x * 0.35 + phase) * 0.50;\n" +
            "    w += sin(x * 0.85 - phase * 1.3) * 0.30;\n" +
            "    w += sin(x * 1.90 + phase * 2.1) * 0.15;\n" +
            "    w += cos(x * 3.70 - phase * 2.8) * 0.05;\n" +
            "    return w * amp;\n" +
            "}\n" +
            "\n" +
            "void main() {\n" +
            "    // 1. Привязка к пиксельной сетке мира (как в шейдере погоды)\n" +
            "    vec2 cellUV = v_worldPos / u_cellSize;\n" +
            "    vec2 pixelCoord = floor(cellUV * u_pixelSubdivisions + 0.0001);\n" +
            "    vec2 uv = (pixelCoord + 0.5) / u_pixelSubdivisions;\n" +
            "    vec2 snappedWorldPos = uv * u_cellSize;\n" +
            "\n" +
            "    float dither = bayer4x4(pixelCoord);\n" +
            "    float pixelStep = u_cellSize / u_pixelSubdivisions;\n" +
            "\n" +
            "    // Биологическое затенение от деревьев (0.0 = на солнце, 1.0 = в тени)\n" +
            "    float shade = clamp(v_color.r, 0.0, 1.0);\n" +
            "    float quantizedShade = clamp(floor((shade + dither * 0.12) * 5.0) / 5.0, 0.0, 1.0);\n" +
            "    float sunLight = 1.0 - quantizedShade * 0.85;\n" +
            "\n" +
            "    // 2. Ступенчатая пиксельная линия волны\n" +
            "    float rawWave = surfaceWave(uv.x, u_wavePhase, u_rainIntensity) * u_cellSize;\n" +
            "    float waveOffset = floor(rawWave / pixelStep + 0.5) * pixelStep;\n" +
            "    float dynamicWaterLevel = u_waterLevel + waveOffset;\n" +
            "\n" +
            "    if (snappedWorldPos.y > dynamicWaterLevel) discard;\n" +
            "\n" +
            "    // Глубина в клетках от пиксельной поверхности волны\n" +
            "    float depth = (dynamicWaterLevel - snappedWorldPos.y) / u_cellSize;\n" +
            "    float depthFade = clamp(depth / 18.0, 0.0, 1.0);\n" +
            "\n" +
            "    // 3. Градиент глубины с пиксельным дизерингом\n" +
            "    vec3 surfaceTint = vec3(0.15, 0.48, 0.58);\n" +
            "    vec3 midColor    = vec3(0.05, 0.15, 0.30);\n" +
            "    vec3 deepColor   = vec3(0.01, 0.08, 0.15);\n" +
            "\n" +
            "    float midMix = clamp(floor((smoothstep(0.0, 0.35, depthFade) + dither * 0.16) * 4.0) / 3.0, 0.0, 1.0);\n" +
            "    float deepMix = clamp(floor((smoothstep(0.22, 0.55, depthFade) + dither * 0.16) * 4.0) / 3.0, 0.0, 1.0);\n" +
            "\n" +
            "    vec3 color = mix(surfaceTint, midColor, midMix);\n" +
            "    color = mix(color, deepColor, deepMix);\n" +
            "\n" +
            "    if (u_murkiness > 0.01) {\n" +
            "        vec3 murkyColor = mix(vec3(0.42, 0.45, 0.22), vec3(0.14, 0.13, 0.06), deepMix);\n" +
            "        color = mix(color, murkyColor, u_murkiness * 0.65);\n" +
            "    }\n" +
            "\n" +
            "    // Приглушаем основной цвет воды в тени деревьев\n" +
            "    color *= mix(1.0, 0.35, quantizedShade);\n" +
            "\n" +
            "    // 4. Пиксельные каустики в тон текущего слоя воды\n" +
            "    vec2 causticUV = vec2(uv.x * 0.45, depth * 0.65) + vec2(u_time * 0.12, -u_time * 0.08);\n" +
            "    float c1 = voronoiCaustic(causticUV, u_time);\n" +
            "    float c2 = voronoiCaustic(causticUV * 1.35 + vec2(3.1, 1.7), u_time * 0.8);\n" +
            "    float causticFade = smoothstep(0.0, 1.2, depth) * pow(1.0 - depthFade, 2.2);\n" +
            "    float rawCaustics = (c1 + c2 * 0.6) * causticFade;\n" +
            "    float pixelCaustics = step(0.18, rawCaustics + dither * 0.12);\n" +
            "\n" +
            "    // Строим цвет блика на основе цвета текущего слоя: усиливаем его яркость и добавляем легкий оттенок\n" +
            "    vec3 layerHighlight = color * 1.55 + mix(vec3(0.06, 0.16, 0.20), vec3(0.10, 0.11, 0.04), u_murkiness) * (1.0 - midMix * 0.9);\n" +
            "    float causticStrength = pixelCaustics * 0.35 * (1.0 - u_murkiness * 0.5) * sunLight;\n" +
            "    color = mix(color, layerHighlight, causticStrength);\n" +
            "\n" +
            "    // 5. Четкий пиксельный мениск и пиксельная пена\n" +
            "    float edgeDist = dynamicWaterLevel - snappedWorldPos.y;\n" +
            "    float meniscus = 1.0 - step(pixelStep * 1.5, edgeDist);\n" +
            "    float crest = clamp(waveOffset / (u_cellSize * 0.4), 0.0, 1.0);\n" +
            "    float foamNoise = fract(sin(floor(uv.x * u_pixelSubdivisions) * 12.9898 + floor(u_time * 4.0)) * 43758.5453);\n" +
            "    float foamBand = (1.0 - step(pixelStep * 3.5, edgeDist)) * (crest * 0.6 + u_rainIntensity * 0.5) * step(0.45, foamNoise);\n" +
            "\n" +
            "    vec3 edgeColor = mix(vec3(0.45, 0.62, 0.72), vec3(0.88, 0.97, 1.0), sunLight);\n" +
            "    float edgeFactor = clamp(meniscus * 0.9 + foamBand * 0.75, 0.0, 1.0);\n" +
            "    color = mix(color, edgeColor, edgeFactor);\n" +
            "\n" +
            "    // 6. Ступенчатая прозрачность с дизерингом\n" +
            "    float baseAlpha = mix(0.44, 0.76, midMix);\n" +
            "    baseAlpha = mix(baseAlpha, min(0.96, baseAlpha + 0.12), quantizedShade);\n" +
            "    float alpha = floor((baseAlpha + dither * 0.06) * 8.0) / 8.0;\n" +
            "    alpha = max(alpha, meniscus * 0.92);\n" +
            "\n" +
            "    // 7. Финальное ограничение палитры\n" +
            "    color = floor(color * 20.0 + 0.5) / 20.0;\n" +
            "\n" +
            "    gl_FragColor = vec4(color, alpha) * texture2D(u_texture, v_texCoord0);\n" +
            "}";

    private final SpriteBatch batch;
    private final ShaderProgram shader;
    private final Texture whitePixel;

    private float elapsedTime = 0f;
    private float wavePhase = 0f;
    private boolean compiled = false;

    public WaterShaderRenderer() {
        this.batch = new SpriteBatch();
        this.shader = new ShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        if (!shader.isCompiled()) {
            System.err.println("WaterRenderer: shader compile failed");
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

    public void update(float delta, float rainIntensity) {
        elapsedTime += delta;
        float waveSpeed = 1.0f + rainIntensity * 1.0f;
        wavePhase += delta * waveSpeed;
    }

    public void render(OrthographicCamera camera, WorldSettings settings, EnvironmentTile[][] grid) {
        if (!compiled) return;
        float cellSize = WorldSettings.CELL_SIZE_PX;
        float waterLevelPx = settings.currentWaterHeight * cellSize;
        shader.bind();
        shader.setUniformMatrix("u_projTrans", camera.combined);
        shader.setUniformf("u_time", elapsedTime); // Добавлена передача u_time для каустик и пены
        shader.setUniformf("u_wavePhase", wavePhase);
        shader.setUniformf("u_waterLevel", waterLevelPx);
        shader.setUniformf("u_cellSize", cellSize);
        shader.setUniformf("u_pixelSubdivisions", PIXEL_SUBDIVISIONS);
        shader.setUniformf("u_rainIntensity", settings.rainIntensity * 0.5f);
        shader.setUniformf("u_murkiness", settings.isDrought ? 1f : 0f);
        batch.setProjectionMatrix(camera.combined);
        batch.setShader(shader);
        batch.begin();
        int maxY = Math.min(WorldSettings.WORLD_HEIGHT, (int) Math.ceil(settings.currentWaterHeight) + 3);
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            for (int y = 0; y < maxY; y++) {
                EnvironmentTile tile = grid[x][y];
                if (!tile.isSoil && tile.hasWater) {
                    float shade = Math.min(1f, Math.max(0f, tile.biologicalShade));
                    batch.setColor(shade, 1f, 1f, 1f);
                    batch.draw(whitePixel, x * cellSize, y * cellSize, cellSize, cellSize);
                }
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
