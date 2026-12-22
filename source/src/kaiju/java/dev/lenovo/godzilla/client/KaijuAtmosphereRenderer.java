package dev.lenovo.godzilla.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.lenovo.godzilla.GodzillaMod;
import dev.lenovo.godzilla.effect.KaijuEffects;
import dev.lenovo.godzilla.entity.GodzillaEntity;
import dev.lenovo.godzilla.entity.KaijuEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Matrix4f;

/**
 * Dynamic monster-driven sky dome, storm/aurora fog, and environmental weather particles
 * plus player-facing post-processing vignette & EMP interference pulses.
 */
@EventBusSubscriber(modid = GodzillaMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class KaijuAtmosphereRenderer {
    private static KaijuMaterialProfile.SkyTheme activeTheme = KaijuMaterialProfile.SkyTheme.NONE;
    private static String activeEntityId = "";
    private static float atmosWeight = 0.0F;
    private static float skillEnergy = 0.0F;
    private static float sheetFlash = 0.0F;
    private static Vec3 dominantDir = new Vec3(0.0D, 0.25D, -1.0D);
    private static int energyRgb = 0x22D8FF;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) {
            atmosWeight *= 0.90F;
            return;
        }
        Vec3 focus = mc.gameRenderer.getMainCamera().getPosition();
        AABB box = new AABB(focus, focus).inflate(220.0D, 110.0D, 220.0D);

        LivingEntity best = null;
        String bestId = null;
        String bestAction = "";
        double bestScore = -1.0D;

        for (GodzillaEntity gz : level.getEntitiesOfClass(GodzillaEntity.class, box, LivingEntity::isAlive)) {
            KaijuMaterialProfile.Material mat = KaijuMaterialProfile.of("godzilla");
            if (mat.skyTheme() == KaijuMaterialProfile.SkyTheme.NONE) continue;
            double d = Math.sqrt(gz.distanceToSqr(focus));
            String act = gz.activeVfxAction();
            double score = (act.isEmpty() ? 1.1D : 2.6D) * Math.max(0.05D, 1.0D - d / 230.0D);
            if (score > bestScore) {
                bestScore = score; best = gz; bestId = "godzilla"; bestAction = act;
            }
        }
        for (KaijuEntity kj : level.getEntitiesOfClass(KaijuEntity.class, box, LivingEntity::isAlive)) {
            String kid = kj.definition().id();
            KaijuMaterialProfile.Material mat = KaijuMaterialProfile.of(kid);
            if (mat.skyTheme() == KaijuMaterialProfile.SkyTheme.NONE) continue;
            double d = Math.sqrt(kj.distanceToSqr(focus));
            String act = kj.activeVfxAction();
            double score = (act.isEmpty() ? 1.0D : 2.5D) * Math.max(0.05D, 1.0D - d / 230.0D);
            if (score > bestScore) {
                bestScore = score; best = kj; bestId = kid; bestAction = act;
            }
        }

        if (best != null && bestId != null) {
            KaijuMaterialProfile.Material mat = KaijuMaterialProfile.of(bestId);
            activeTheme = mat.skyTheme();
            activeEntityId = bestId;
            energyRgb = mat.energyRgb();
            double d = Math.sqrt(best.distanceToSqr(focus));
            float ramp = Mth.clamp(best.tickCount / 220.0F, 0.28F, 1.0F);
            float targetW = Mth.clamp(1.18F - (float) (d / 225.0D), 0.18F, 1.0F) * (0.45F + 0.55F * ramp);
            boolean casting = !bestAction.isEmpty();
            atmosWeight = Mth.lerp(0.08F, atmosWeight, casting ? Math.min(1.0F, Math.max(targetW * 1.18F, 0.72F)) : targetW * 0.82F);
            skillEnergy = Mth.lerp(0.16F, skillEnergy, casting ? 1.0F : 0.0F);
            Vec3 toEnt = best.position().add(0, best.getBbHeight() * 0.6D, 0).subtract(focus);
            if (toEnt.lengthSqr() > 1e-4) {
                dominantDir = toEnt.normalize();
            }

            if ((activeTheme == KaijuMaterialProfile.SkyTheme.GHIDORAH_STORM
                    || activeTheme == KaijuMaterialProfile.SkyTheme.CRIMSON_ECLIPSE
                    || activeTheme == KaijuMaterialProfile.SkyTheme.EMP_AURORA)
                    && level.random.nextInt(casting ? 12 : 34) == 0) {
                sheetFlash = 1.0F;
            } else {
                sheetFlash *= 0.80F;
            }

            if (atmosWeight > 0.22F) {
                spawnThemeParticles(level, focus, activeTheme, atmosWeight, casting, bestId);
            }
        } else {
            atmosWeight = Mth.lerp(0.05F, atmosWeight, 0.0F);
            skillEnergy = Mth.lerp(0.10F, skillEnergy, 0.0F);
            sheetFlash *= 0.80F;
            if (atmosWeight < 0.02F) {
                activeTheme = KaijuMaterialProfile.SkyTheme.NONE;
                activeEntityId = "";
            }
        }

        applyPlayerEffectFeedback(mc);
    }

    private static void applyPlayerEffectFeedback(Minecraft mc) {
        var player = mc.player;
        if (player == null) {
            KaijuPostProcessor.setVignette(0, 0, 0, 0);
            return;
        }
        if (player.hasEffect(KaijuEffects.RADIATION_SICKNESS)) {
            KaijuPostProcessor.setVignette(0.18F, 0.86F, 1.0F, 0.22F);
            if (!player.isSpectator() && player.tickCount % 100 == 0) {
                player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.14F, 0.55F);
            }
        } else if (player.hasEffect(KaijuEffects.EMP_DISRUPTION)) {
            KaijuPostProcessor.setVignette(1.0F, 0.18F, 0.28F, 0.24F);
            if (player.tickCount % 45 == 0) {
                Vec3 ahead = player.position().add(player.getLookAngle().scale(4.0D));
                KaijuCameraEffects.triggerShockwave(ahead, 0.35F, 10.0F);
                if (!player.isSpectator()) {
                    player.playSound(SoundEvents.RESPAWN_ANCHOR_AMBIENT, 0.16F, 1.65F);
                }
            }
        } else if (player.hasEffect(KaijuEffects.ABSOLUTE_FROSTBITE)) {
            KaijuPostProcessor.setVignette(0.68F, 0.94F, 1.0F, 0.24F);
        } else if (player.hasEffect(KaijuEffects.SPORE_INTERFERENCE)) {
            KaijuPostProcessor.setVignette(0.32F, 0.92F, 0.25F, 0.22F);
        } else if (player.hasEffect(KaijuEffects.ACID_SMOG)) {
            KaijuPostProcessor.setVignette(0.58F, 0.82F, 0.14F, 0.22F);
        } else if (player.hasEffect(KaijuEffects.GRAVITY_ANOMALY)) {
            KaijuPostProcessor.setVignette(0.76F, 0.28F, 1.0F, 0.20F);
        } else if (player.hasEffect(KaijuEffects.MICRO_OXYGEN_DECAY)) {
            KaijuPostProcessor.setVignette(0.88F, 0.12F, 0.46F, 0.24F);
        } else if (player.hasEffect(KaijuEffects.TITAN_BLESSING)) {
            KaijuPostProcessor.setVignette(1.0F, 0.92F, 0.45F, 0.14F);
        } else if (activeTheme == KaijuMaterialProfile.SkyTheme.BLIZZARD_AURORA && skillEnergy > 0.2F) {
            KaijuPostProcessor.setVignette(0.72F, 0.94F, 1.0F, 0.20F * atmosWeight * skillEnergy);
        } else if (activeTheme == KaijuMaterialProfile.SkyTheme.VOLCANIC_ASH && skillEnergy > 0.25F) {
            KaijuPostProcessor.setVignette(0.95F, 0.30F, 0.08F, 0.18F * atmosWeight * skillEnergy);
        } else {
            KaijuPostProcessor.setVignette(0, 0, 0, 0);
        }
    }

    private static void spawnThemeParticles(ClientLevel level, Vec3 cam, KaijuMaterialProfile.SkyTheme theme,
                                            float weight, boolean casting, String entityId) {
        int count = casting ? 6 : 3;
        for (int i = 0; i < count; i++) {
            double dx = (level.random.nextDouble() - 0.5D) * 48.0D;
            double dy = (level.random.nextDouble() - 0.2D) * 20.0D;
            double dz = (level.random.nextDouble() - 0.5D) * 48.0D;
            if (dx * dx + dy * dy + dz * dz < 20.25D) {
                continue;
            }
            double px = cam.x + dx;
            double py = cam.y + dy;
            double pz = cam.z + dz;
            switch (theme) {
                case BLIZZARD_AURORA -> level.addParticle(ParticleTypes.SNOWFLAKE, px, py + 6.0D, pz, -0.18D, -0.09D, 0.12D);
                case VOLCANIC_ASH -> level.addParticle(level.random.nextBoolean() ? ParticleTypes.FLAME : ParticleTypes.ASH,
                        px, py - 2.0D, pz, 0.03D, 0.08D, 0.03D);
                case GHIDORAH_STORM -> level.addParticle(ParticleTypes.ELECTRIC_SPARK, px, py + 4.0D, pz, 0, -0.15D, 0);
                case ATOMIC_STORM -> {
                    if (casting || level.random.nextBoolean()) {
                        level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, px, py - 1.0D, pz, 0, 0.06D, 0);
                    }
                }
                case DIVINE_MIST -> level.addParticle(ParticleTypes.END_ROD, px, py + 2.0D, pz, 0, 0.03D, 0);
                case COSMIC_RIFT -> level.addParticle(level.random.nextBoolean() ? ParticleTypes.PORTAL : ParticleTypes.ELECTRIC_SPARK,
                        px, py + 1.5D, pz, 0, 0.04D, 0);
                case CRIMSON_ECLIPSE -> level.addParticle(ParticleTypes.ASH, px, py + 2.5D, pz, 0.02D, -0.03D, 0.02D);
                case BIO_SPORE -> level.addParticle(
                        "hedorah".equals(entityId)
                                ? (level.random.nextBoolean() ? ParticleTypes.ASH : ParticleTypes.LARGE_SMOKE)
                                : ParticleTypes.SPORE_BLOSSOM_AIR,
                        px, py + 2.0D, pz, 0.02D, 0.02D, 0.02D);
                case EMP_AURORA -> level.addParticle(ParticleTypes.ELECTRIC_SPARK, px, py + 2.0D, pz, 0, 0.05D, 0);
                default -> {}
            }
        }
    }

    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        if (atmosWeight <= 0.02F || activeTheme == KaijuMaterialProfile.SkyTheme.NONE) return;
        float[] target = fogRgbFor(activeTheme);
        float blend = atmosWeight * (0.42F + 0.30F * skillEnergy);
        float flashBoost = sheetFlash * 0.22F;
        event.setRed(Mth.clamp(Mth.lerp(blend, event.getRed(), target[0]) + flashBoost, 0.0F, 1.0F));
        event.setGreen(Mth.clamp(Mth.lerp(blend, event.getGreen(), target[1]) + flashBoost * 0.85F, 0.0F, 1.0F));
        event.setBlue(Mth.clamp(Mth.lerp(blend, event.getBlue(), target[2]) + flashBoost * 0.5F, 0.0F, 1.0F));
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        if (atmosWeight <= 0.02F || activeTheme == KaijuMaterialProfile.SkyTheme.NONE) return;
        float origFar = event.getFarPlaneDistance();
        float factor = switch (activeTheme) {
            case BLIZZARD_AURORA -> 0.54F;
            case GHIDORAH_STORM, VOLCANIC_ASH, BIO_SPORE -> 0.62F;
            case CRIMSON_ECLIPSE, COSMIC_RIFT -> 0.66F;
            case ATOMIC_STORM, EMP_AURORA -> 0.74F - 0.14F * skillEnergy;
            default -> 0.80F;
        };
        float newFar = Mth.lerp(atmosWeight, origFar, Math.max(48.0F, origFar * factor));
        event.setFarPlaneDistance(newFar);
        event.setNearPlaneDistance(Math.min(newFar * 0.15F, event.getNearPlaneDistance()));
        event.setCanceled(true);
    }

    private static Boolean softwareGl;

    public static void renderSkyDome(PoseStack poseStack, Matrix4f projMat, float partialTick) {
        if (atmosWeight <= 0.015F || activeTheme == KaijuMaterialProfile.SkyTheme.NONE) return;
        if (softwareGl == null) {
            String r = org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER);
            softwareGl = (r != null && r.toLowerCase().contains("software"));
        }
        if (softwareGl) {
            return;
        }
        ShaderInstance shader = KaijuShaders.vfxSkyDome();
        Minecraft mc = Minecraft.getInstance();
        if (shader == null || mc.level == null) return;

        float time = (mc.level.getGameTime() + partialTick) * 0.05F;
        float[] top = topSkyRgbFor(activeTheme);
        float[] hor = fogRgbFor(activeTheme);
        float cr = ((energyRgb >> 16) & 0xFF) / 255.0F;
        float cg = ((energyRgb >> 8) & 0xFF) / 255.0F;
        float cb = (energyRgb & 0xFF) / 255.0F;

        float themeId = switch (activeTheme) {
            case ATOMIC_STORM -> 0.0F;
            case GHIDORAH_STORM -> 1.0F;
            case BLIZZARD_AURORA -> 2.0F;
            case VOLCANIC_ASH -> 3.0F;
            case DIVINE_MIST -> 4.0F;
            case COSMIC_RIFT -> 5.0F;
            case CRIMSON_ECLIPSE -> 6.0F;
            case BIO_SPORE -> 7.0F;
            default -> 8.0F;
        };
        float swirlSpeed = switch (activeTheme) {
            case GHIDORAH_STORM -> 1.9F;
            case CRIMSON_ECLIPSE, COSMIC_RIFT -> 0.85F;
            case EMP_AURORA -> 1.25F;
            default -> 0.45F;
        };

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(KaijuShaders::vfxSkyDome);

        shader.safeGetUniform("uTime").set(time);
        shader.safeGetUniform("uSkyParams").set(atmosWeight * (0.76F + 0.24F * skillEnergy), themeId, sheetFlash, swirlSpeed);
        shader.safeGetUniform("uSkyTopColor").set(top[0], top[1], top[2], 1.0F);
        shader.safeGetUniform("uSkyHorizonColor").set(hor[0], hor[1], hor[2], 1.0F);
        shader.safeGetUniform("uCloudGlowColor").set(cr, cg, cb, 1.0F);
        shader.safeGetUniform("uEntityDir").set((float) dominantDir.x, (float) dominantDir.y, (float) dominantDir.z, skillEnergy);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(poseStack.last().pose());
        RenderSystem.applyModelViewMatrix();

        float R = 90.0F;
        int stacks = 10, slices = 24;
        for (int i = 0; i < stacks; i++) {
            float phi0 = (float) (-0.08 + (Math.PI * 0.54) * (i / (float) stacks));
            float phi1 = (float) (-0.08 + (Math.PI * 0.54) * ((i + 1) / (float) stacks));
            float y0 = Mth.sin(phi0) * R, r0 = Mth.cos(phi0) * R;
            float y1 = Mth.sin(phi1) * R, r1 = Mth.cos(phi1) * R;
            for (int j = 0; j < slices; j++) {
                float th0 = (float) (Math.PI * 2.0 * j / slices);
                float th1 = (float) (Math.PI * 2.0 * (j + 1) / slices);
                float x00 = Mth.cos(th0) * r0, z00 = Mth.sin(th0) * r0;
                float x01 = Mth.cos(th1) * r0, z01 = Mth.sin(th1) * r0;
                float x10 = Mth.cos(th0) * r1, z10 = Mth.sin(th0) * r1;
                float x11 = Mth.cos(th1) * r1, z11 = Mth.sin(th1) * r1;
                buf.addVertex(x00, y0, z00).setColor(1f, 1f, 1f, 1f);
                buf.addVertex(x10, y1, z10).setColor(1f, 1f, 1f, 1f);
                buf.addVertex(x11, y1, z11).setColor(1f, 1f, 1f, 1f);
                buf.addVertex(x00, y0, z00).setColor(1f, 1f, 1f, 1f);
                buf.addVertex(x11, y1, z11).setColor(1f, 1f, 1f, 1f);
                buf.addVertex(x01, y0, z01).setColor(1f, 1f, 1f, 1f);
            }
        }
        KaijuVfxRenderer.drawSafe(buf);
        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
    }

    private static float[] fogRgbFor(KaijuMaterialProfile.SkyTheme t) {
        return switch (t) {
            case GHIDORAH_STORM -> new float[]{0.32F, 0.25F, 0.14F};
            case BLIZZARD_AURORA -> new float[]{0.56F, 0.74F, 0.86F};
            case VOLCANIC_ASH -> new float[]{0.44F, 0.18F, 0.11F};
            case DIVINE_MIST -> new float[]{0.48F, 0.56F, 0.52F};
            case COSMIC_RIFT -> new float[]{0.24F, 0.13F, 0.36F};
            case CRIMSON_ECLIPSE -> new float[]{0.26F, 0.08F, 0.14F};
            case BIO_SPORE -> "hedorah".equals(activeEntityId)
                    ? new float[]{0.36F, 0.34F, 0.16F}
                    : new float[]{0.18F, 0.32F, 0.20F};
            case EMP_AURORA -> new float[]{0.24F, 0.10F, 0.22F};
            default -> new float[]{0.14F, 0.24F, 0.38F};
        };
    }

    private static float[] topSkyRgbFor(KaijuMaterialProfile.SkyTheme t) {
        return switch (t) {
            case GHIDORAH_STORM -> new float[]{0.08F, 0.07F, 0.05F};
            case BLIZZARD_AURORA -> new float[]{0.10F, 0.22F, 0.36F};
            case VOLCANIC_ASH -> new float[]{0.12F, 0.04F, 0.03F};
            case DIVINE_MIST -> new float[]{0.14F, 0.24F, 0.26F};
            case COSMIC_RIFT -> new float[]{0.05F, 0.02F, 0.14F};
            case CRIMSON_ECLIPSE -> new float[]{0.06F, 0.02F, 0.05F};
            case BIO_SPORE -> "hedorah".equals(activeEntityId)
                    ? new float[]{0.14F, 0.12F, 0.05F}
                    : new float[]{0.05F, 0.14F, 0.08F};
            case EMP_AURORA -> new float[]{0.07F, 0.03F, 0.11F};
            default -> new float[]{0.04F, 0.09F, 0.20F};
        };
    }

    private KaijuAtmosphereRenderer() {}
}
