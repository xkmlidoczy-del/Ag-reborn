package cn.aca.ultraman.client.render;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.world.CosmicTransitionMath;
import cn.aca.ultraman.world.CosmicTransitionMath.CompanionCelestialSpec;
import cn.aca.ultraman.world.CosmicTransitionMath.RingStyle;
import cn.aca.ultraman.world.SolarEnvironmentManager;
import cn.aca.ultraman.world.SpaceTravelManager;
import cn.aca.ultraman.world.SpaceTravelManager.PlanetTarget;
import cn.aca.ultraman.world.UltraDimensions;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 统一宇宙天体、太阳系伴星天幕与四段式无缝大气过渡渲染管线（V18.2）：
 * - 月球 (solar_moon)：零大气纯黑星穹 + 天顶悬停 14.8° 自转蓝色地球（Earthrise 地出奇观，含海洋高光、视差云层与夜城灯火）；
 * - 金星 (solar_venus)：Y=164/182 双层滚滚金黄浓硫酸云海（完全遮蔽下方 460°C 火山深渊，托举 Y=212 科特队浮空科考站）+ 1.38x 近轨巨日；
 * - 火星 (solar_mars)：粉橙铁锈天空 + 太阳四周反常冷蓝色米氏散射日落光晕 + 火卫一/火卫二双伴星；
 * - 木卫二 (solar_europa)：氧电离冰蓝极光帷幕 + 占视场 20.6° 的巨型条纹木星大红斑 + 硫磺火山木卫一；
 * - 土星环与泰坦星 (solar_saturn_titan)：深空与泰坦天幕共享 3 环带卡西尼环缝（C环/B主环/卡西尼暗缝/A外环）与圆柱本影切口！
 */
public final class CosmicSkyRenderer {
    private static final ResourceLocation STAR_SPRITE = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/environment/star_sprite.png");
    private static final ResourceLocation CLOUD_TEX = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/planet/planet_clouds.png");

    private CosmicSkyRenderer() {}

    public static Matrix4f buildCosmicProjection(Matrix4f baseProj) {
        Matrix4f cosmic = new Matrix4f(baseProj);
        float near = 0.5f;
        float far = 120000.0f;
        cosmic.m22(-(far + near) / (far - near));
        cosmic.m32(-(2.0f * far * near) / (far - near));
        return cosmic;
    }

    public static Vector3f computeContinuousSunDir(ClientLevel level, float partialTick, float spaceFactor) {
        Vector3f spaceSun = CosmicTransitionMath.universalSunDirection();
        ResourceKey<Level> dim = level.dimension();
        boolean dynamicDayCycle = dim.equals(Level.OVERWORLD)
                || dim.equals(UltraDimensions.SOLAR_MARS)
                || dim.equals(UltraDimensions.SOLAR_VENUS);
        if (dynamicDayCycle && spaceFactor < 0.999f) {
            float angle = level.getTimeOfDay(partialTick) * ((float) Math.PI * 2.0f);
            Vector3f localSun = new Vector3f(-Mth.sin(angle), Mth.cos(angle), -0.25f).normalize();
            float lockBlend = CosmicTransitionMath.smoothstep(0.10, 0.85, spaceFactor);
            return localSun.lerp(spaceSun, lockBlend).normalize();
        }
        return spaceSun;
    }

    public static void renderCosmicSky(
            ClientLevel level,
            float partialTick,
            Matrix4f modelViewMatrix,
            Matrix4f projectionMatrix,
            Camera camera,
            Runnable setupFog
    ) {
        ResourceKey<Level> dim = level.dimension();
        boolean isDeepSpace = dim.equals(UltraDimensions.DEEP_SPACE);
        boolean isOverworld = dim.equals(Level.OVERWORLD);
        Vec3 camPos = camera.getPosition();
        float spaceFactor = CosmicTransitionMath.effectivePlanetarySpaceFactor(dim, camPos.y);
        float overlayAlpha = isOverworld ? CosmicTransitionMath.overworldCosmicOverlayAlpha(camPos.y) : 1.0f;
        if (overlayAlpha <= 0.002f) {
            return;
        }

        float timeSec = CosmicTransitionMath.cosmicTimeSeconds(level, partialTick);
        Matrix4f cosmicProj = buildCosmicProjection(projectionMatrix);

        PlanetTarget localPlanet = SpaceTravelManager.findByDimension(dim);
        float theme = isDeepSpace ? 0.0f : localPlanet.nebulaTheme();
        Vector3f sunDir = computeContinuousSunDir(level, partialTick, spaceFactor);

        Vec3 baseSky = resolvePlanetaryBaseSky(level, dim, localPlanet, camPos, partialTick);
        Vec3 horizonSky = resolvePlanetaryHorizonSky(level, dim, localPlanet, baseSky);

        FogRenderer.setupNoFog();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        if (overlayAlpha < 0.999f) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        } else {
            RenderSystem.disableBlend();
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, overlayAlpha);

        // === 1. 360° 全封闭银河星云 + 行星定制瑞利/米氏散射大气穹顶 ===
        ShaderInstance skyShader = UltraShaders.cosmicSky();
        if (skyShader != null) {
            skyShader.safeGetUniform("SkyAtmoParams").set(spaceFactor, timeSec, theme, sunDir.y);
            skyShader.safeGetUniform("BaseSkyColor").set((float) baseSky.x, (float) baseSky.y, (float) baseSky.z);
            skyShader.safeGetUniform("HorizonColor").set((float) horizonSky.x, (float) horizonSky.y, (float) horizonSky.z);
            skyShader.safeGetUniform("SunDir").set(sunDir.x, sunDir.y, sunDir.z);

            VertexBuffer dome = CosmicStarfieldVbo.skyDome();
            dome.bind();
            dome.drawWithShader(modelViewMatrix, cosmicProj, skyShader);
            VertexBuffer.unbind();
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        // === 2. 4500 颗球面均匀正交切面恒星 VBO ===
        float baseStarVis = isOverworld ? level.getStarBrightness(partialTick) * 1.4f
                : (dim.equals(UltraDimensions.SOLAR_VENUS) || dim.equals(UltraDimensions.SOLAR_SATURN_TITAN) ? 0.08f
                : (dim.equals(UltraDimensions.SOLAR_MARS) ? 0.35f : 0.78f));
        float starAlpha = Mth.clamp(Math.max(baseStarVis, CosmicTransitionMath.smoothstep(0.06, 0.82, spaceFactor)), 0.0f, 1.0f) * overlayAlpha;
        if (starAlpha > 0.01f) {
            PoseStack starPose = new PoseStack();
            starPose.mulPose(modelViewMatrix);
            starPose.mulPose(Axis.YP.rotationDegrees((timeSec * 0.18f) % 360.0f));

            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
            );
            RenderSystem.setShaderTexture(0, STAR_SPRITE);
            RenderSystem.setShaderColor(1f, 1f, 1f, starAlpha);

            ShaderInstance starShader = GameRenderer.getPositionTexColorShader();
            if (starShader != null) {
                VertexBuffer stars = CosmicStarfieldVbo.starfield();
                stars.bind();
                stars.drawWithShader(starPose.last().pose(), cosmicProj, starShader);
                VertexBuffer.unbind();
            }
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }

        // === 3. 主恒星白热光球 + 行星日心距缩放与光谱日冕（含火星冷蓝米氏落日光晕 & 伴星日食衰减） ===
        float eclipseTransmittance = computeSolarEclipseTransmittance(level, camPos, sunDir, isDeepSpace);
        renderPrimarySunCorona(modelViewMatrix, cosmicProj, camera, dim, sunDir, timeSec, spaceFactor, overlayAlpha, eclipseTransmittance);

        // === 4. 深空 16 大行星 + 木星/拉奥伴星系统 + 洛希极限吸积流 / 或行星地表特殊与伴星天幕 ===
        RenderSystem.enableCull();
        if (isDeepSpace) {
            renderDeepSpacePlanets(modelViewMatrix, cosmicProj, camPos, sunDir, timeSec);
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        } else {
            renderPlanetaryCompanionBodies(modelViewMatrix, cosmicProj, dim, camPos.y, sunDir, timeSec, overlayAlpha);
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        if (setupFog != null) setupFog.run();
    }

    private static Vec3 resolvePlanetaryBaseSky(
            ClientLevel level, ResourceKey<Level> dim, PlanetTarget localPlanet, Vec3 camPos, float partialTick
    ) {
        if (dim.equals(Level.OVERWORLD)) {
            return level.getSkyColor(camPos, partialTick);
        }
        if (dim.equals(UltraDimensions.SOLAR_VENUS)) {
            return new Vec3(0.76, 0.55, 0.16);
        }
        if (dim.equals(UltraDimensions.SOLAR_MARS)) {
            boolean storm = SolarEnvironmentManager.isMartianDustStormActive(level);
            return storm ? new Vec3(0.76, 0.34, 0.16) : new Vec3(0.64, 0.34, 0.21);
        }
        if (dim.equals(UltraDimensions.SOLAR_EUROPA)) {
            return new Vec3(0.05, 0.16, 0.28);
        }
        if (dim.equals(UltraDimensions.SOLAR_SATURN_TITAN)) {
            return new Vec3(0.56, 0.32, 0.09);
        }
        if (dim.equals(UltraDimensions.PLANET_NAMEK)) {
            return new Vec3(0.14, 0.56, 0.44);
        }
        if (dim.equals(UltraDimensions.PLANET_KRYPTON_DOOMSDAY)) {
            return new Vec3(0.46, 0.12, 0.08);
        }
        if (dim.equals(UltraDimensions.PLANET_PRISM_XMAS)) {
            return new Vec3(0.18, 0.14, 0.38);
        }
        if (dim.equals(UltraDimensions.PLANET_EMPERA_FORGE)) {
            return new Vec3(0.08, 0.03, 0.05);
        }
        if (dim.equals(UltraDimensions.PLANET_L77)) {
            return new Vec3(0.58, 0.24, 0.12);
        }
        if (dim.equals(UltraDimensions.PLANET_BABEL)) {
            return new Vec3(0.68, 0.72, 0.80);
        }
        return rgbToVec3(localPlanet.primaryColor(), 0.42f);
    }

    private static Vec3 resolvePlanetaryHorizonSky(
            ClientLevel level, ResourceKey<Level> dim, PlanetTarget localPlanet, Vec3 baseSky
    ) {
        if (dim.equals(Level.OVERWORLD)) {
            return new Vec3(
                    Mth.lerp(0.45, baseSky.x, 0.72),
                    Mth.lerp(0.45, baseSky.y, 0.85),
                    Mth.lerp(0.45, baseSky.z, 1.00));
        }
        if (dim.equals(UltraDimensions.SOLAR_VENUS)) {
            return new Vec3(0.95, 0.74, 0.28);
        }
        if (dim.equals(UltraDimensions.SOLAR_MARS)) {
            boolean storm = SolarEnvironmentManager.isMartianDustStormActive(level);
            return storm ? new Vec3(0.92, 0.46, 0.24) : new Vec3(0.88, 0.54, 0.36);
        }
        if (dim.equals(UltraDimensions.SOLAR_EUROPA)) {
            return new Vec3(0.14, 0.42, 0.62);
        }
        if (dim.equals(UltraDimensions.SOLAR_SATURN_TITAN)) {
            return new Vec3(0.88, 0.54, 0.18);
        }
        if (dim.equals(UltraDimensions.PLANET_NAMEK)) {
            return new Vec3(0.38, 0.82, 0.64);
        }
        if (dim.equals(UltraDimensions.PLANET_KRYPTON_DOOMSDAY)) {
            return new Vec3(0.86, 0.28, 0.12);
        }
        if (dim.equals(UltraDimensions.PLANET_PRISM_XMAS)) {
            return new Vec3(0.56, 0.44, 0.86);
        }
        if (dim.equals(UltraDimensions.PLANET_EMPERA_FORGE)) {
            return new Vec3(0.48, 0.14, 0.06);
        }
        if (dim.equals(UltraDimensions.PLANET_L77)) {
            return new Vec3(0.92, 0.48, 0.22);
        }
        if (dim.equals(UltraDimensions.PLANET_BABEL)) {
            return new Vec3(0.92, 0.90, 0.84);
        }
        return rgbToVec3(localPlanet.glowColor(), 0.68f);
    }

    private static float computeSolarEclipseTransmittance(
            ClientLevel level, Vec3 camPos, Vector3f sunDir, boolean isDeepSpace
    ) {
        float transmit = 1.0f;
        if (isDeepSpace) {
            for (PlanetTarget target : SpaceTravelManager.PLANETS) {
                transmit = Math.min(transmit, evalDeepSpaceBodyEclipse(target.beaconPos(), target.planetRadius(), camPos, sunDir));
            }
            transmit = Math.min(transmit, evalDeepSpaceBodyEclipse(
                    CosmicTransitionMath.DEEP_SPACE_JUPITER_POS, CosmicTransitionMath.DEEP_SPACE_JUPITER_RADIUS, camPos, sunDir));
            transmit = Math.min(transmit, evalDeepSpaceBodyEclipse(
                    CosmicTransitionMath.DEEP_SPACE_RAO_POS, CosmicTransitionMath.DEEP_SPACE_RAO_RADIUS, camPos, sunDir));
        } else {
            for (CompanionCelestialSpec comp : CosmicTransitionMath.companionsForDimension(level.dimension())) {
                Vector3f relComp = new Vector3f(comp.skyDirection()).mul(comp.renderDistance());
                transmit = Math.min(transmit,
                        CosmicTransitionMath.computeSinglePlanetEclipseTransmittance(relComp, comp.renderRadius(), sunDir));
            }
            if (camPos.y >= CosmicTransitionMath.PLANET_EMERGE_START_Y) {
                float planetAlpha = CosmicTransitionMath.concentricPlanetAlpha(camPos.y);
                if (planetAlpha > 0.05f) {
                    PlanetTarget local = SpaceTravelManager.findByDimension(level.dimension());
                    float radius = (float) local.planetRadius();
                    float centerY = (float) CosmicTransitionMath.concentricPlanetCenterY(camPos.y, radius);
                    float rawT = CosmicTransitionMath.computeSinglePlanetEclipseTransmittance(
                            new Vector3f(0f, centerY, 0f), radius, sunDir);
                    transmit = Mth.lerp(planetAlpha, 1.0f, rawT);
                }
            }
        }
        return transmit;
    }

    private static float evalDeepSpaceBodyEclipse(Vec3 bodyPos, double bodyRadius, Vec3 camPos, Vector3f sunDir) {
        Vec3 relTrue = bodyPos.subtract(camPos);
        double trueDist = relTrue.length();
        if (trueDist < 0.01) return 1.0f;
        double renderDist = CosmicTransitionMath.logarithmicRenderDistance(trueDist);
        double scaleRatio = renderDist / trueDist;
        Vector3f relRenderCenter = new Vector3f(
                (float) (relTrue.x * scaleRatio),
                (float) (relTrue.y * scaleRatio),
                (float) (relTrue.z * scaleRatio)
        );
        float renderRadius = (float) (bodyRadius * scaleRatio);
        return CosmicTransitionMath.computeSinglePlanetEclipseTransmittance(relRenderCenter, renderRadius, sunDir);
    }

    private static void renderPrimarySunCorona(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Camera camera,
            ResourceKey<Level> dim, Vector3f sunDir, float timeSec, float spaceFactor,
            float overlayAlpha, float eclipseTransmittance
    ) {
        ShaderInstance coronaShader = UltraShaders.sunCorona();
        if (coronaShader == null) return;

        Vector3f look = camera.getLookVector();
        float viewAlign = Mth.clamp(look.dot(sunDir), 0.0f, 1.0f);
        float flareBoost = (0.35f + 0.95f * (float) Math.pow(viewAlign, 3.0) * (0.35f + 0.65f * spaceFactor))
                * eclipseTransmittance;

        Vector3f refUp = Math.abs(sunDir.y) > 0.92f ? new Vector3f(1f, 0f, 0f) : new Vector3f(0f, 1f, 0f);
        Vector3f right = new Vector3f(refUp).cross(sunDir).normalize();
        Vector3f up = new Vector3f(sunDir).cross(right).normalize();

        float sizeScale = 1.0f;
        int r = 255, g = 255, b = 214;
        if (dim.equals(UltraDimensions.LAND_OF_LIGHT)) {
            r = 145; g = 255; b = 225;
        } else if (dim.equals(UltraDimensions.SOLAR_VENUS)) {
            // 金星 0.72 AU 近轨巨日 + 浓硫酸云层漫射金辉
            sizeScale = Mth.lerp(spaceFactor, 1.42f, 1.25f);
            r = 255; g = 228; b = 142;
        } else if (dim.equals(UltraDimensions.SOLAR_MARS)) {
            // 火星 1.52 AU 远日 + 标志性反常冷蓝色米氏散射落日光晕！
            sizeScale = 0.74f;
            r = (int) Mth.lerp(spaceFactor, 138f, 245f);
            g = (int) Mth.lerp(spaceFactor, 204f, 248f);
            b = 255;
        } else if (dim.equals(UltraDimensions.SOLAR_EUROPA)) {
            // 木星轨道 5.2 AU 远距冷白恒星
            sizeScale = 0.48f;
            r = 222; g = 242; b = 255;
        } else if (dim.equals(UltraDimensions.SOLAR_SATURN_TITAN)) {
            // 土星轨道 9.5 AU 琥珀霾漫射远日
            sizeScale = 0.42f;
            r = 255; g = 198; b = 122;
        } else if (dim.equals(UltraDimensions.PLANET_KRYPTON_DOOMSDAY)) {
            sizeScale = 0.68f;
            r = 255; g = 112; b = 56;
        } else if (dim.equals(UltraDimensions.PLANET_NAMEK)) {
            sizeScale = 0.85f;
            r = 212; g = 255; b = 228;
        } else if (dim.equals(UltraDimensions.PLANET_EMPERA_FORGE)) {
            sizeScale = 0.42f;
            r = 255; g = 148; b = 46;
        } else if (dim.equals(UltraDimensions.PLANET_PRISM_XMAS)) {
            sizeScale = 0.90f;
            r = 242; g = 228; b = 255;
        } else if (dim.equals(UltraDimensions.PLANET_BABEL)) {
            sizeScale = 0.96f;
            r = 255; g = 248; b = 224;
        }

        float dist = 138.0f;
        float halfSize = (32.0f + 10.0f * spaceFactor) * sizeScale;
        Vector3f center = new Vector3f(sunDir).mul(dist);

        int a = (int) Mth.clamp(255.0f * overlayAlpha * (0.20f + 0.80f * eclipseTransmittance), 0.0f, 255.0f);
        if (a <= 2) return;

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.depthMask(false);
        RenderSystem.setShader(UltraShaders::sunCorona);
        coronaShader.safeGetUniform("CoronaParams").set(timeSec, flareBoost, spaceFactor, 0.0f);

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        addBillboardVert(buf, modelViewMat, center, right, up, -halfSize, -halfSize, 0f, 0f, r, g, b, a);
        addBillboardVert(buf, modelViewMat, center, right, up,  halfSize, -halfSize, 1f, 0f, r, g, b, a);
        addBillboardVert(buf, modelViewMat, center, right, up,  halfSize,  halfSize, 1f, 1f, r, g, b, a);
        addBillboardVert(buf, modelViewMat, center, right, up, -halfSize,  halfSize, 0f, 1f, r, g, b, a);
        BufferUploader.drawWithShader(buf.buildOrThrow());

        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    /**
     * 行星地表伴星天幕渲染：
     * - 月球：天顶 14.8° 蓝色自转地球（Earthrise）；
     * - 火星：火卫一与火卫二双卫星；
     * - 木卫二：天际 20.6° 巨型条纹木星大红斑 + 硫磺火山木卫一；
     * - 泰坦：天幕斜跨 48.4° 卡西尼宽环巨型土星（含真实行星本影切口）。
     */
    private static void renderPlanetaryCompanionBodies(
            Matrix4f modelViewMat, Matrix4f cosmicProj, ResourceKey<Level> dim,
            double cameraY, Vector3f sunDir, float timeSec, float overlayAlpha
    ) {
        List<CompanionCelestialSpec> companions = CosmicTransitionMath.companionsForDimension(dim);
        if (companions.isEmpty()) return;

        // 升空至 Y > 350 临近切入深空时平滑淡出伴星视差投影，无缝衔接深空真实 3D 坐标
        float departFade = 1.0f - CosmicTransitionMath.smoothstep(355.0, 448.0, cameraY);
        float compAlpha = overlayAlpha * departFade;
        if (compAlpha <= 0.01f) return;

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);

        for (CompanionCelestialSpec comp : companions) {
            Vector3f relCenter = new Vector3f(comp.skyDirection()).mul(comp.renderDistance());
            boolean isBlackSun = dim.equals(UltraDimensions.PLANET_EMPERA_FORGE)
                    && comp.zhName() != null && comp.zhName().contains("黑日");
            if (!isBlackSun) {
                drawCustomShaderBody(
                        modelViewMat, cosmicProj,
                        comp.textureId(), comp.glowColor(),
                        comp.axialTiltDeg(), comp.ringStyle(),
                        comp.cloudStrength(), comp.oceanSpecStrength(),
                        relCenter, comp.renderRadius(),
                        compAlpha, sunDir, timeSec * comp.spinSpeedMultiplier()
                );
            }
            SpecialPlanetRenderer.renderSurfaceCompanionOverlay(
                    modelViewMat, cosmicProj, dim,
                    relCenter, comp.skyDirection(), comp.renderRadius(),
                    comp.glowColor(), comp.zhName(), compAlpha, timeSec
            );
        }
    }

    private record DeepRenderBody(
            String texId,
            int glowColor,
            Vec3 worldPos,
            double trueRadius,
            float axialTiltDeg,
            RingStyle ringStyle,
            float cloudStrength,
            float oceanSpecStrength,
            boolean showPinpoint
    ) {}

    private static void renderDeepSpacePlanets(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Vec3 camPos, Vector3f sunDir, float timeSec
    ) {
        List<DeepRenderBody> bodies = new ArrayList<>(SpaceTravelManager.PLANETS.size() + 1);
        for (PlanetTarget p : SpaceTravelManager.PLANETS) {
            RingStyle rs = !p.hasRing() ? RingStyle.NONE
                    : ("solar_saturn_titan".equals(p.id()) ? RingStyle.SATURN_CASSINI : RingStyle.STANDARD);
            String texId = "solar_saturn_titan".equals(p.id()) ? "companion_saturn" : p.id();
            bodies.add(new DeepRenderBody(
                    texId, p.glowColor(), p.beaconPos(), p.planetRadius(),
                    p.axialTiltDeg(), rs, p.cloudStrength(), p.oceanSpecStrength(), true));
        }
        // 在木卫二欧罗巴轨道外侧同步渲染伴生巨行星「木星」（大红斑条纹气态巨行星，构成真实木星系奇观）
        bodies.add(new DeepRenderBody(
                "companion_jupiter", 0xFFE8B278,
                CosmicTransitionMath.DEEP_SPACE_JUPITER_POS,
                CosmicTransitionMath.DEEP_SPACE_JUPITER_RADIUS,
                3.1f, RingStyle.NONE, 0.35f, 0.05f, false));
        // 在末日氪星近邻同步渲染洛希极限伴星红巨星「拉奥」（沸腾暗红超巨星 + 脉冲日冕）
        bodies.add(new DeepRenderBody(
                "companion_rao", 0xFFFF5A28,
                CosmicTransitionMath.DEEP_SPACE_RAO_POS,
                CosmicTransitionMath.DEEP_SPACE_RAO_RADIUS,
                8.5f, RingStyle.NONE, 0.08f, 0.0f, false));

        bodies.sort(Comparator.comparingDouble((DeepRenderBody b) -> b.worldPos().distanceToSqr(camPos)).reversed());

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);

        for (DeepRenderBody body : bodies) {
            Vec3 relTrue = body.worldPos().subtract(camPos);
            double trueDist = relTrue.length();
            if (trueDist < 0.01) continue;

            double renderDist = CosmicTransitionMath.logarithmicRenderDistance(trueDist);
            double scaleRatio = renderDist / trueDist;
            Vector3f relRenderCenter = new Vector3f(
                    (float) (relTrue.x * scaleRatio),
                    (float) (relTrue.y * scaleRatio),
                    (float) (relTrue.z * scaleRatio)
            );
            float renderRadius = (float) (body.trueRadius() * scaleRatio);

            drawCustomShaderBody(
                    modelViewMat, cosmicProj,
                    body.texId(), body.glowColor(),
                    body.axialTiltDeg(), body.ringStyle(),
                    body.cloudStrength(), body.oceanSpecStrength(),
                    relRenderCenter, renderRadius, 1.0f, sunDir, timeSec
            );

            if (body.showPinpoint()) {
                double angularRadius = body.trueRadius() / Math.max(trueDist, 1.0);
                if (angularRadius < 0.14) {
                    float beaconAlpha = 1.0f - CosmicTransitionMath.smoothstep(0.045, 0.14, angularRadius);
                    drawDistantPlanetStarPinpoint(modelViewMat, cosmicProj, relRenderCenter, body.glowColor(), beaconAlpha);
                }
            }
        }

        // 洛希极限 3D 贝塞尔曲线吸积流：连接破碎末日氪星与红巨星拉奥
        PlanetTarget krypton = SpaceTravelManager.findById("planet_krypton_doomsday");
        if (krypton != null) {
            SpecialPlanetRenderer.drawRaoAccretionStream(modelViewMat, cosmicProj, camPos, krypton, timeSec);
        }
    }

    public static void drawSingleShaderPlanet(
            Matrix4f modelViewMat,
            Matrix4f cosmicProj,
            PlanetTarget target,
            Vector3f relCenter,
            float radius,
            float alphaFade,
            Vector3f sunDir,
            float timeSec
    ) {
        RingStyle rs = !target.hasRing() ? RingStyle.NONE
                : ("solar_saturn_titan".equals(target.id()) ? RingStyle.SATURN_CASSINI : RingStyle.STANDARD);
        drawCustomShaderBody(
                modelViewMat, cosmicProj,
                target.id(), target.glowColor(),
                target.axialTiltDeg(), rs,
                target.cloudStrength(), target.oceanSpecStrength(),
                relCenter, radius, alphaFade, sunDir, timeSec
        );
    }

    public static void drawCustomShaderBody(
            Matrix4f modelViewMat,
            Matrix4f cosmicProj,
            String texId,
            int glowColor,
            float axialTiltDeg,
            RingStyle ringStyle,
            float cloudStrength,
            float oceanSpecStrength,
            Vector3f relCenter,
            float radius,
            float alphaFade,
            Vector3f sunDir,
            float timeSec
    ) {
        ShaderInstance shader = UltraShaders.ultraPlanet();
        if (shader == null || alphaFade <= 0.002f) return;

        ResourceLocation dayTex = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/planet/" + texId + ".png");
        ResourceLocation nightTex = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/planet/" + texId + "_night.png");

        float ar = ((glowColor >>> 16) & 0xFF) / 255.0f;
        float ag = ((glowColor >>> 8) & 0xFF) / 255.0f;
        float ab = (glowColor & 0xFF) / 255.0f;
        float atmoAlpha = ("solar_moon".equals(texId) || "companion_mars_moon".equals(texId)) ? 0.06f
                : ("companion_rao".equals(texId) ? 1.25f : 1.0f);

        CosmicTransitionMath.ShatterSpec shatterSpec = CosmicTransitionMath.shatterSpecForPlanetId(texId);
        float shatterFactor = shatterSpec != null ? shatterSpec.shatterFactor() : 0.0f;
        float coreR = shatterSpec != null ? shatterSpec.coreR() : 1.0f;
        float coreG = shatterSpec != null ? shatterSpec.coreG() : 0.55f;
        float coreB = shatterSpec != null ? shatterSpec.coreB() : 0.16f;
        float shatterSeed = SpecialPlanetRenderer.shaderSeedForPlanet(texId);
        float crackScale = SpecialPlanetRenderer.crackScaleForPlanet(texId);

        float spinRad = CosmicTransitionMath.planetSpinRadians(timeSec);
        float tiltRad = (float) Math.toRadians(axialTiltDeg);

        RenderSystem.setShaderTexture(0, dayTex);
        RenderSystem.setShaderTexture(1, nightTex);
        RenderSystem.setShaderTexture(2, CLOUD_TEX);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        VertexBuffer sphere = CosmicStarfieldVbo.unitSphere();
        sphere.bind();

        // Pass 0: 实心 64×48 天体球面
        RenderSystem.enableCull();
        GL11.glCullFace(GL11.GL_BACK);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        if (alphaFade < 0.995f) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        } else {
            RenderSystem.disableBlend();
        }

        shader.safeGetUniform("SunDir").set(sunDir.x, sunDir.y, sunDir.z);
        shader.safeGetUniform("AtmoColor").set(ar, ag, ab, atmoAlpha);
        shader.safeGetUniform("PlanetCenterRadius").set(relCenter.x, relCenter.y, relCenter.z, radius);
        shader.safeGetUniform("PlanetParams").set(timeSec, cloudStrength, oceanSpecStrength, 0.0f);
        shader.safeGetUniform("PlanetSpin").set(spinRad, tiltRad, alphaFade, 0.0f);
        shader.safeGetUniform("ShatterParams").set(shatterFactor, timeSec, shatterSeed, crackScale);
        shader.safeGetUniform("CoreColor").set(coreR, coreG, coreB);
        sphere.drawWithShader(modelViewMat, cosmicProj, shader);

        // Pass 1: 外层 1.075x 背面大气边缘瑞利散射壳（无大气天体如月球/火卫仅保留极微边缘）
        if (atmoAlpha > 0.12f) {
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
            );
            RenderSystem.depthMask(false);
            GL11.glCullFace(GL11.GL_FRONT);

            shader.safeGetUniform("PlanetCenterRadius").set(relCenter.x, relCenter.y, relCenter.z, radius * 1.075f);
            shader.safeGetUniform("PlanetParams").set(timeSec, cloudStrength, oceanSpecStrength, 1.0f);
            sphere.drawWithShader(modelViewMat, cosmicProj, shader);
        }

        GL11.glCullFace(GL11.GL_BACK);
        VertexBuffer.unbind();

        // Pass 2: 特殊光环由 SpecialPlanetRenderer 接管，常规带环星球保留原阴影环
        boolean customSpecialRing = "planet_prism_xmas".equals(texId)
                || "planet_empera_forge".equals(texId)
                || "planet_babel".equals(texId);
        if (ringStyle != RingStyle.NONE && !customSpecialRing) {
            drawDepthTestedPlanetaryRing(modelViewMat, cosmicProj, relCenter, radius, tiltRad, timeSec, glowColor, alphaFade, sunDir, ringStyle);
        }

        // Pass 3: 破碎核心光晕、绕轨 3D 浮空碎裂陆块与特殊天体光环
        SpecialPlanetRenderer.drawSpecialAttachments(
                modelViewMat, cosmicProj, texId, relCenter, radius, tiltRad, alphaFade, sunDir, timeSec);

        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    private static void drawDepthTestedPlanetaryRing(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Vector3f center,
            float planetRadius, float tiltRad, float timeSec, int glowColor, float alphaFade,
            Vector3f sunDir, RingStyle ringStyle
    ) {
        boolean saturnCassini = (ringStyle == RingStyle.SATURN_CASSINI);
        float ringSpinDeg = -(timeSec * (saturnCassini ? 2.6f : 4.5f)) % 360f;

        PoseStack pose = new PoseStack();
        pose.mulPose(modelViewMat);
        pose.translate(center.x, center.y, center.z);
        pose.mulPose(Axis.ZP.rotation(tiltRad + (saturnCassini ? 0.06f : 0.14f)));
        pose.mulPose(Axis.XP.rotationDegrees(saturnCassini ? 18f : 14f));
        pose.mulPose(Axis.YP.rotationDegrees(ringSpinDeg));

        Matrix3f ringToWorld = new Matrix3f()
                .rotateZ(tiltRad + (saturnCassini ? 0.06f : 0.14f))
                .rotateX((float) Math.toRadians(saturnCassini ? 18.0 : 14.0))
                .rotateY((float) Math.toRadians(ringSpinDeg));

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        int cr = (glowColor >>> 16) & 0xFF;
        int cg = (glowColor >>> 8) & 0xFF;
        int cb = glowColor & 0xFF;
        Matrix4f mat = pose.last().pose();

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int segs = 72;
        Vector3f tmpWorld = new Vector3f();

        if (saturnCassini) {
            // 土星标志性三重环带：内侧半透 C 纱环 (1.24..1.45R) + 璀璨奶油金 B 主环 (1.46..1.84R) + 卡西尼暗环缝 + 外侧 A 环 (1.94..2.28R)
            float c0R = planetRadius * 1.24f, c1R = planetRadius * 1.45f;
            float b0R = planetRadius * 1.46f, b1R = planetRadius * 1.84f;
            float a0R = planetRadius * 1.94f, a1R = planetRadius * 2.28f;
            int aCrepe = (int) (68 * alphaFade);
            int aMainB = (int) (182 * alphaFade);
            int aOuterA = (int) (126 * alphaFade);

            for (int i = 0; i < segs; i++) {
                float ang0 = (float) (i * Math.PI * 2.0 / segs);
                float ang1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
                addRingQuadSegment(buf, mat, ringToWorld, tmpWorld, ang0, ang1, c0R, c1R,
                        195, 168, 128, 12, 215, 190, 146, aCrepe, planetRadius, sunDir);
                addRingQuadSegment(buf, mat, ringToWorld, tmpWorld, ang0, ang1, b0R, b1R,
                        238, 214, 164, aMainB, 255, 242, 206, aMainB, planetRadius, sunDir);
                addRingQuadSegment(buf, mat, ringToWorld, tmpWorld, ang0, ang1, a0R, a1R,
                        226, 198, 152, aOuterA, cr, cg, cb, 8, planetRadius, sunDir);
            }
        } else {
            int aInnerBase = (int) (135 * alphaFade);
            int aMidBase = (int) (88 * alphaFade);
            float r0 = planetRadius * 1.32f, r1 = planetRadius * 1.62f;
            float r2 = planetRadius * 1.72f, r3 = planetRadius * 1.98f;
            for (int i = 0; i < segs; i++) {
                float ang0 = (float) (i * Math.PI * 2.0 / segs);
                float ang1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
                addRingQuadSegment(buf, mat, ringToWorld, tmpWorld, ang0, ang1, r0, r1,
                        cr, cg, cb, 18, 255, 255, 255, aInnerBase, planetRadius, sunDir);
                addRingQuadSegment(buf, mat, ringToWorld, tmpWorld, ang0, ang1, r2, r3,
                        cr, cg, cb, aMidBase, cr, cg, cb, 0, planetRadius, sunDir);
            }
        }

        BufferUploader.drawWithShader(buf.buildOrThrow());

        RenderSystem.enableCull();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    private static void addRingQuadSegment(
            BufferBuilder buf, Matrix4f mat, Matrix3f ringToWorld, Vector3f scratch,
            float a0, float a1, float rInner, float rOuter,
            int rIn, int gIn, int bIn, int alphaIn,
            int rOut, int gOut, int bOut, int alphaOut,
            float planetRadius, Vector3f sunDir
    ) {
        float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
        float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
        float u00 = evalRingUmbra(ringToWorld, scratch, c0 * rInner, s0 * rInner, planetRadius, sunDir);
        float u01 = evalRingUmbra(ringToWorld, scratch, c0 * rOuter, s0 * rOuter, planetRadius, sunDir);
        float u11 = evalRingUmbra(ringToWorld, scratch, c1 * rOuter, s1 * rOuter, planetRadius, sunDir);
        float u10 = evalRingUmbra(ringToWorld, scratch, c1 * rInner, s1 * rInner, planetRadius, sunDir);

        addShadedRingVertex(buf, mat, c0 * rInner, s0 * rInner, rIn, gIn, bIn, alphaIn, u00);
        addShadedRingVertex(buf, mat, c0 * rOuter, s0 * rOuter, rOut, gOut, bOut, alphaOut, u01);
        addShadedRingVertex(buf, mat, c1 * rOuter, s1 * rOuter, rOut, gOut, bOut, alphaOut, u11);
        addShadedRingVertex(buf, mat, c1 * rInner, s1 * rInner, rIn, gIn, bIn, alphaIn, u10);
    }

    private static float evalRingUmbra(
            Matrix3f ringToWorld, Vector3f scratch, float lx, float lz, float planetRadius, Vector3f sunDir
    ) {
        scratch.set(lx, 0f, lz).mul(ringToWorld);
        return CosmicTransitionMath.computeRingUmbraFactor(scratch, planetRadius, sunDir);
    }

    private static void addShadedRingVertex(
            BufferBuilder buf, Matrix4f mat, float lx, float lz, int r, int g, int b, int baseAlpha, float umbraFactor
    ) {
        float penumbraWarm = 4.0f * umbraFactor * (1.0f - umbraFactor) * 0.25f;
        int sr = (int) Mth.clamp((r * umbraFactor) + 255.0f * penumbraWarm, 0f, 255f);
        int sg = (int) Mth.clamp((g * umbraFactor) + 120.0f * penumbraWarm, 0f, 255f);
        int sb = (int) Mth.clamp(b * umbraFactor, 0f, 255f);
        int sa = (int) Mth.clamp(baseAlpha * umbraFactor, 0f, 255f);
        buf.addVertex(mat, lx, 0f, lz).setColor(sr, sg, sb, sa);
    }

    private static void drawDistantPlanetStarPinpoint(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Vector3f relCenter, int glowColor, float alpha
    ) {
        if (alpha <= 0.01f) return;
        float dist = relCenter.length();
        if (dist < 1.0f) return;
        Vector3f dir = new Vector3f(relCenter).div(dist);
        Vector3f refUp = Math.abs(dir.y) > 0.92f ? new Vector3f(1f, 0f, 0f) : new Vector3f(0f, 1f, 0f);
        Vector3f right = new Vector3f(refUp).cross(dir).normalize();
        Vector3f up = new Vector3f(dir).cross(right).normalize();

        float size = dist * 0.032f;
        int cr = (glowColor >>> 16) & 0xFF;
        int cg = (glowColor >>> 8) & 0xFF;
        int cb = glowColor & 0xFF;
        int ca = (int) Mth.clamp(alpha * 245f, 0f, 255f);

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShaderTexture(0, STAR_SPRITE);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        addBillboardVert(buf, modelViewMat, relCenter, right, up, -size, -size, 0f, 0f, cr, cg, cb, ca);
        addBillboardVert(buf, modelViewMat, relCenter, right, up,  size, -size, 1f, 0f, cr, cg, cb, ca);
        addBillboardVert(buf, modelViewMat, relCenter, right, up,  size,  size, 1f, 1f, cr, cg, cb, ca);
        addBillboardVert(buf, modelViewMat, relCenter, right, up, -size,  size, 0f, 1f, cr, cg, cb, ca);
        BufferUploader.drawWithShader(buf.buildOrThrow());

        RenderSystem.enableDepthTest();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        ResourceKey<Level> dim = level.dimension();
        boolean isDeepSpace = dim.equals(UltraDimensions.DEEP_SPACE);

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY && dim.equals(Level.OVERWORLD)) {
            if (CosmicTransitionMath.overworldCosmicOverlayAlpha(camPos.y) > 0.002f) {
                renderCosmicSky(level, partialTick, event.getModelViewMatrix(), event.getProjectionMatrix(), camera, null);
            }
            return;
        }

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS && !isDeepSpace) {
            boolean isVenus = dim.equals(UltraDimensions.SOLAR_VENUS);
            if (isVenus || camPos.y >= CosmicTransitionMath.ATMO_TAKEOVER_Y) {
                renderCloudDecks(event.getModelViewMatrix(), event.getProjectionMatrix(), camPos, level, partialTick);
            }
            double emergeThreshold = isVenus ? 236.0 : CosmicTransitionMath.PLANET_EMERGE_START_Y;
            if (camPos.y >= emergeThreshold) {
                renderConcentricDeparturePlanet(event.getModelViewMatrix(), event.getProjectionMatrix(), camPos, level, partialTick);
            }
            return;
        }

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            float spaceFactor = CosmicTransitionMath.effectivePlanetarySpaceFactor(dim, camPos.y);
            var state = mc.player.getData(UltraAttachments.PLAYER_STATE);
            boolean redSphere = state.travelSphere();
            int gear = (isDeepSpace || redSphere) ? state.spaceSpeedGear() : 1;
            CosmicStarfieldVbo.renderWarpStarStreaks(
                    event.getModelViewMatrix(), camPos, mc.player.getDeltaMovement(), spaceFactor, gear, redSphere);

            if (isDeepSpace && !mc.options.hideGui) {
                renderDeepSpacePlanetLabels(event.getModelViewMatrix(), camera, camPos);
            }
        }
    }

    private static void renderCloudDecks(
            Matrix4f modelViewMat, Matrix4f projMat, Vec3 camPos, ClientLevel level, float partialTick
    ) {
        PlanetTarget planet = SpaceTravelManager.findByDimension(level.dimension());
        if (planet.cloudStrength() <= 0.01f) return;

        boolean isVenus = level.dimension().equals(UltraDimensions.SOLAR_VENUS);
        boolean isTitan = level.dimension().equals(UltraDimensions.SOLAR_SATURN_TITAN);

        float deckAlpha;
        if (isVenus) {
            // 金星 Y=164/182 常驻滚滚浓硫酸黄云海：站在 Y=213 浮空科考站上低头即是无边金黄云海！
            deckAlpha = 1.0f - CosmicTransitionMath.smoothstep(325.0, 395.0, camPos.y);
        } else {
            float highFade = 1.0f - CosmicTransitionMath.smoothstep(295.0, 365.0, camPos.y);
            float lowEntry = CosmicTransitionMath.smoothstep(135.0, 170.0, camPos.y);
            deckAlpha = lowEntry * highFade;
        }
        if (deckAlpha <= 0.01f) return;

        float timeSec = CosmicTransitionMath.cosmicTimeSeconds(level, partialTick);
        Matrix4f cosmicProj = buildCosmicProjection(projMat);

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderTexture(0, CLOUD_TEX);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        FogRenderer.setupNoFog();

        int cr, cg, cb;
        if (isVenus) {
            cr = 246; cg = 204; cb = 92;
        } else if (isTitan) {
            cr = 232; cg = 152; cb = 62;
        } else if (level.dimension().equals(UltraDimensions.SOLAR_MARS)) {
            cr = 235; cg = 148; cb = 108;
        } else {
            float dayBright = level.dimension().equals(Level.OVERWORLD)
                    ? Mth.clamp(0.28f + 0.72f * Mth.cos(level.getTimeOfDay(partialTick) * ((float) Math.PI * 2f)) * 1.4f, 0.24f, 1.0f)
                    : 0.88f;
            cr = (int) (245 * dayBright);
            cg = (int) (250 * dayBright);
            cb = (int) (255 * dayBright);
        }

        double lowDeckY = isVenus ? 164.0 : CosmicTransitionMath.CLOUD_DECK_LOW_Y;
        double highDeckY = isVenus ? 182.0 : CosmicTransitionMath.CLOUD_DECK_HIGH_Y;
        int aLow = (int) Mth.clamp(deckAlpha * 195 * planet.cloudStrength(), 0f, 242f);
        int aHigh = (int) Mth.clamp(deckAlpha * 155 * planet.cloudStrength(), 0f, 224f);

        drawCloudPlane(modelViewMat, camPos, lowDeckY, 960.0f, timeSec * 0.0032f, aLow, cr, cg, cb);
        drawCloudPlane(modelViewMat, camPos, highDeckY, 1120.0f, -timeSec * 0.0022f + 0.37f, aHigh, cr, cg, cb);
        if (isVenus && camPos.y > 175.0) {
            // 金星浮空科考站（Y=212）头顶稀疏金纱高云（Y=252）
            drawCloudPlane(modelViewMat, camPos, 252.0, 1180.0f, timeSec * 0.0040f + 0.19f, (int) (deckAlpha * 88), 255, 226, 138);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    private static void drawCloudPlane(
            Matrix4f modelViewMat, Vec3 camPos, double deckY, float extent,
            float uvDrift, int alpha, int cr, int cg, int cb
    ) {
        if (alpha <= 4) return;
        float relY = (float) (deckY - camPos.y);
        float proximity = Mth.clamp(Math.abs(relY) / 4.0f, 0.28f, 1.0f);
        int centerA = (int) (alpha * proximity);
        if (centerA <= 4) return;

        float uShift = (float) (camPos.x * 0.00055) + uvDrift;
        float vShift = (float) (camPos.z * 0.00055);
        int grid = 6;
        float step = (extent * 2.0f) / grid;

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int gx = 0; gx < grid; gx++) {
            for (int gz = 0; gz < grid; gz++) {
                float x0 = -extent + gx * step;
                float x1 = x0 + step;
                float z0 = -extent + gz * step;
                float z1 = z0 + step;

                int a00 = radialEdgeAlpha(x0, z0, extent, centerA);
                int a10 = radialEdgeAlpha(x1, z0, extent, centerA);
                int a11 = radialEdgeAlpha(x1, z1, extent, centerA);
                int a01 = radialEdgeAlpha(x0, z1, extent, centerA);

                float u0 = uShift + (x0 / extent) * 1.35f;
                float u1 = uShift + (x1 / extent) * 1.35f;
                float v0 = vShift + (z0 / extent) * 1.35f;
                float v1 = vShift + (z1 / extent) * 1.35f;

                buf.addVertex(modelViewMat, x0, relY, z0).setUv(u0, v0).setColor(cr, cg, cb, a00);
                buf.addVertex(modelViewMat, x1, relY, z0).setUv(u1, v0).setColor(cr, cg, cb, a10);
                buf.addVertex(modelViewMat, x1, relY, z1).setUv(u1, v1).setColor(cr, cg, cb, a11);
                buf.addVertex(modelViewMat, x0, relY, z1).setUv(u0, v1).setColor(cr, cg, cb, a01);
            }
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static int radialEdgeAlpha(float x, float z, float extent, int baseAlpha) {
        float r = Mth.sqrt(x * x + z * z) / extent;
        float fade = 1.0f - CosmicTransitionMath.smoothstep(0.45, 0.98, r);
        return (int) (baseAlpha * fade);
    }

    private static void renderConcentricDeparturePlanet(
            Matrix4f modelViewMat, Matrix4f projMat, Vec3 camPos, ClientLevel level, float partialTick
    ) {
        boolean isVenus = level.dimension().equals(UltraDimensions.SOLAR_VENUS);
        float planetAlpha = isVenus
                ? CosmicTransitionMath.smoothstep(236.0, CosmicTransitionMath.PLANET_FULL_OPAQUE_Y + 25.0, camPos.y)
                : CosmicTransitionMath.concentricPlanetAlpha(camPos.y);
        if (planetAlpha <= 0.005f) return;

        PlanetTarget target = SpaceTravelManager.findByDimension(level.dimension());
        float radius = (float) target.planetRadius();
        float centerY = (float) CosmicTransitionMath.concentricPlanetCenterY(camPos.y, radius);
        Vector3f relCenter = new Vector3f(0.0f, centerY, 0.0f);

        float spaceFactor = CosmicTransitionMath.effectivePlanetarySpaceFactor(level.dimension(), camPos.y);
        Vector3f sunDir = computeContinuousSunDir(level, partialTick, spaceFactor);
        float timeSec = CosmicTransitionMath.cosmicTimeSeconds(level, partialTick);
        Matrix4f cosmicProj = buildCosmicProjection(projMat);

        FogRenderer.setupNoFog();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        drawSingleShaderPlanet(modelViewMat, cosmicProj, target, relCenter, radius, planetAlpha, sunDir, timeSec);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private static void renderDeepSpacePlanetLabels(Matrix4f modelViewMat, Camera camera, Vec3 camPos) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        for (PlanetTarget p : SpaceTravelManager.PLANETS) {
            Vec3 rel = p.beaconPos().subtract(camPos);
            double dist = rel.length();
            if (dist < 8.0) continue;

            Vec3 labelAnchor = p.beaconPos().add(0, p.planetRadius() * 1.18, 0).subtract(camPos);
            double anchorLen = labelAnchor.length();
            Vec3 virtualPos = labelAnchor.scale(42.0 / Math.max(anchorLen, 1.0));

            PoseStack pose = new PoseStack();
            pose.mulPose(modelViewMat);
            pose.translate(virtualPos.x, virtualPos.y, virtualPos.z);
            pose.mulPose(camera.rotation());
            pose.scale(0.085f, -0.085f, 0.085f);

            int surfaceDist = Math.max(0, (int) Math.round(dist - p.planetRadius()));
            String tag = switch (p.id()) {
                case "planet_krypton_doomsday" -> " [破碎]";
                case "planet_namek" -> " [破碎·三日]";
                case "planet_empera_forge" -> " [破碎·黑日]";
                case "planet_l77" -> " [破碎·双星]";
                case "monster_graveyard" -> " [破碎]";
                case "planet_prism_xmas" -> " [棱镜]";
                case "planet_babel" -> " [高重]";
                default -> "";
            };
            String text = String.format("◇ %s%s [%.2fg] (%dm)", p.zhName(), tag, p.gravityRatio(), surfaceDist);
            float x = -font.width(text) / 2.0f;
            font.drawInBatch(text, x, 0f, (p.glowColor() & 0xFFFFFF) | 0xFF000000, false,
                    pose.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH, 0x55040814, LightTexture.FULL_BRIGHT);
        }
        buffers.endBatch();
    }

    private static void addBillboardVert(
            BufferBuilder buf, Matrix4f mat, Vector3f center, Vector3f right, Vector3f up,
            float rx, float ry, float u, float v, int r, int g, int b, int a
    ) {
        float x = center.x + right.x * rx + up.x * ry;
        float y = center.y + right.y * rx + up.y * ry;
        float z = center.z + right.z * rx + up.z * ry;
        buf.addVertex(mat, x, y, z).setUv(u, v).setColor(r, g, b, a);
    }

    private static Vec3 rgbToVec3(int rgb, float scale) {
        return new Vec3(
                (((rgb >>> 16) & 0xFF) / 255.0) * scale,
                (((rgb >>> 8) & 0xFF) / 255.0) * scale,
                ((rgb & 0xFF) / 255.0) * scale
        );
    }
}
