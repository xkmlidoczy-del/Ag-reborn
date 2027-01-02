package dev.lenovo.godzilla.entity;

import dev.lenovo.godzilla.academy.KaijuAcademyBridge;
import dev.lenovo.godzilla.effect.KaijuEffects;
import dev.lenovo.godzilla.sound.KaijuSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

/**
 * Progressive macro-scale (up to 104-block) canon world-impact & ecological bio-feedback engine:
 * - Active skill terrain upheaval & macro landform carving.
 * - Cross-Kaiju shockwave jolts, species-selective status auras, and Megalon crystal-shattering geothermal drills.
 */
public final class KaijuTerrainEffects {

    private static boolean canModify(ServerLevel level) {
        if ("academy:story_city_map".equals(level.dimension().location().toString())) {
            return false;
        }
        return level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    private static boolean isProtectedPlayerBlock(BlockState state) {
        return state.hasBlockEntity()
                || state.is(BlockTags.BEDS)
                || state.is(BlockTags.SHULKER_BOXES)
                || state.is(BlockTags.PLANKS)
                || state.is(BlockTags.STONE_BRICKS)
                || state.is(BlockTags.WOOL)
                || state.is(BlockTags.TERRACOTTA)
                || state.is(BlockTags.DOORS)
                || state.is(BlockTags.ANVIL)
                || state.is(BlockTags.IMPERMEABLE)
                || state.is(Blocks.CRAFTING_TABLE)
                || state.is(Blocks.SMITHING_TABLE)
                || state.is(Blocks.GRINDSTONE)
                || state.is(Blocks.STONECUTTER)
                || state.is(Blocks.LOOM)
                || state.is(Blocks.CARTOGRAPHY_TABLE)
                || state.is(Blocks.BOOKSHELF)
                || state.is(Blocks.BRICKS)
                || state.is(Blocks.QUARTZ_BLOCK)
                || state.is(Blocks.ENDER_CHEST)
                || state.is(Blocks.RESPAWN_ANCHOR)
                || state.is(Blocks.LODESTONE)
                || state.is(Blocks.OBSIDIAN)
                || state.is(Blocks.CRYING_OBSIDIAN)
                || state.is(Blocks.NETHER_PORTAL)
                || state.is(Blocks.END_PORTAL)
                || state.is(Blocks.END_PORTAL_FRAME);
    }

    private static boolean isLoadedAt(ServerLevel level, int x, int y, int z) {
        return level.isLoaded(new BlockPos(x, y, z));
    }

    /**
     * Prevents macro spires, crystal monoliths, obsidian spikes, and magma fissures from spawning
     * underneath or immediately abutting any living Kaiju's wide bounding box.
     */
    private static boolean isTooCloseToAnyKaiju(ServerLevel level, int bx, int cy, int bz, double extraMargin) {
        AABB probe = new AABB(bx - 26.0D, cy - 18.0D, bz - 26.0D, bx + 27.0D, cy + 32.0D, bz + 27.0D);
        for (LivingEntity ent : level.getEntitiesOfClass(LivingEntity.class, probe, LivingEntity::isAlive)) {
            if (!KaijuCombatSystem.isKaiju(ent)) {
                continue;
            }
            AABB kb = ent.getBoundingBox().inflate(extraMargin, 2.0D, extraMargin);
            if (bx + 0.5D >= kb.minX && bx + 0.5D <= kb.maxX && bz + 0.5D >= kb.minZ && bz + 0.5D <= kb.maxZ) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNaturalGroundTerrain(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT)
                || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM) || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.MUD) || state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE)
                || state.is(Blocks.COBBLESTONE) || state.is(Blocks.SAND) || state.is(Blocks.RED_SAND)
                || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.CLAY) || state.is(BlockTags.TERRACOTTA) || state.is(Blocks.NETHERRACK)
                || state.is(Blocks.BASALT) || state.is(Blocks.BLACKSTONE) || state.is(Blocks.SOUL_SOIL)
                || state.is(Blocks.SOUL_SAND) || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.BLUE_ICE) || state.is(Blocks.ICE) || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.MOSS_BLOCK) || state.is(Blocks.TUFF) || state.is(Blocks.CALCITE)
                || state.is(Blocks.END_STONE);
    }

    private static boolean isBreakableSurface(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
            return false;
        }
        return state.getDestroySpeed(level, pos) >= 0.0F;
    }

    private static boolean isReplaceableForStructure(ServerLevel level, BlockPos pos, BlockState state) {
        return state.isAir() || !state.getFluidState().isEmpty()
                || state.is(BlockTags.LEAVES) || state.is(BlockTags.FLOWERS)
                || state.is(Blocks.SNOW) || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS)
                || isBreakableSurface(level, pos, state);
    }

    private static double progressiveRadius(double maxR, float progress) {
        return Math.min(maxR, 16.0D + Math.max(0.0D, maxR - 16.0D) * progress);
    }

    private static double sampleRingDist(RandomSource rng, double maxRadius) {
        if (rng.nextFloat() < 0.48F) {
            return maxRadius * (0.38D + 0.62D * rng.nextDouble());
        }
        return 2.5D + rng.nextDouble() * Math.max(1.0D, maxRadius - 2.5D);
    }

    /** Push/jolt hostile entities (including rival Kaiju with heavy-mass damping, plus non-allied mobs/players). */
    public static void radialPlayerShock(ServerLevel level, LivingEntity source, Vec3 center,
                                         double radius, double horizPush, double vertLift,
                                         MobEffectInstance effect) {
        AABB box = new AABB(center, center).inflate(radius, Math.max(12.0D, radius * 0.45D), radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            if (target == source) {
                continue;
            }
            if (target instanceof Player p && (p.isCreative() || p.isSpectator())) {
                continue;
            }
            if (source != null && KaijuCombatSystem.areAllied(source, target)) {
                continue;
            }
            double dx = target.getX() - center.x;
            double dz = target.getZ() - center.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > radius) {
                continue;
            }
            boolean targetIsKaiju = KaijuCombatSystem.isKaiju(target);
            double kbRes = Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0D, 1.0D);
            double massScale = (targetIsKaiju ? 0.28D : 1.0D) * (1.0D - kbRes);
            double falloff = (1.0D - (dist / Math.max(1.0D, radius)) * 0.65D) * massScale;
            double nx = dist > 0.1D ? dx / dist : 0.0D;
            double nz = dist > 0.1D ? dz / dist : 0.0D;
            double effHoriz = horizPush * falloff;
            double effLift = targetIsKaiju ? 0.0D : (vertLift * falloff);
            if (Math.abs(effHoriz) > 1.0E-4D || Math.abs(effLift) > 1.0E-4D) {
                target.push(nx * effHoriz, effLift, nz * effHoriz);
                target.hurtMarked = true;
            }
            if (effect != null && !KaijuCombatSystem.isImmuneToKaijuEffect(target, effect.getEffect())) {
                target.addEffect(new MobEffectInstance(
                        effect.getEffect(), effect.getDuration(), effect.getAmplifier(), false, true));
            }
        }
    }

    /**
     * Applies distance-graded custom KaijuEffects to eligible targets (including rival Kaiju for harmful effects,
     * and allied Kaiju/players for Mothra's TITAN_BLESSING) plus ecological panic fleeing on animals/villagers.
     */
    public static void applyBioFeedbackAndPanic(ServerLevel level, LivingEntity source, Vec3 center,
                                                double radius, net.minecraft.core.Holder<MobEffect> effect, int duration,
                                                int amplifier, boolean causePanic) {
        RandomSource rng = level.random;
        boolean beneficial = (effect == KaijuEffects.TITAN_BLESSING);
        AABB box = new AABB(center, center).inflate(radius, Math.max(18.0D, radius * 0.45D), radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            if (target == source) {
                continue;
            }
            if (target instanceof Player p && p.isSpectator()) {
                continue;
            }
            double dx = target.getX() - center.x;
            double dz = target.getZ() - center.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > radius) {
                continue;
            }
            if (effect != null) {
                boolean allied = source != null && KaijuCombatSystem.areAllied(source, target);
                boolean shouldApply = beneficial
                        ? (source == null || allied || target instanceof Player || target instanceof Animal || target instanceof AbstractVillager)
                        : (!allied && !(target instanceof Player p && p.isCreative()));
                if (shouldApply && !KaijuCombatSystem.isImmuneToKaijuEffect(target, effect)) {
                    int tieredAmp = dist < radius * 0.45D ? amplifier + 1 : amplifier;
                    target.addEffect(new MobEffectInstance(effect, duration, tieredAmp, true, true));
                }
            }
            if (causePanic && (target instanceof Animal || target instanceof AbstractVillager)
                    && target instanceof PathfinderMob pm && !pm.isNoAi()) {
                double ang = dist > 0.5D ? Math.atan2(dz, dx) : rng.nextDouble() * Math.PI * 2.0D;
                double tx = target.getX() + Math.cos(ang) * 18.0D;
                double tz = target.getZ() + Math.sin(ang) * 18.0D;
                int bx = (int) Math.floor(tx);
                int bz = (int) Math.floor(tz);
                if (isLoadedAt(level, bx, (int) target.getY(), bz)) {
                    int ty = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
                    pm.getNavigation().moveTo(tx, ty, tz, 1.38D);
                }
            }
        }
    }

    /** Megalon drill / heavy physical crystal-breaker: shatters nearby Amethyst monoliths and updates SpaceGodzilla shield. */
    public static int shatterNearbyCrystals(ServerLevel level, LivingEntity breaker, Vec3 center, double radius) {
        if (!canModify(level)) {
            return 0;
        }
        int r = Math.max(3, Math.min(16, (int) Math.ceil(radius)));
        BlockPos c = BlockPos.containing(center);
        int shattered = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                for (int dy = -2; dy <= 12; dy++) {
                    cursor.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    if (!level.isLoaded(cursor)) continue;
                    BlockState st = level.getBlockState(cursor);
                    if (st.is(Blocks.AMETHYST_BLOCK) || st.is(Blocks.BUDDING_AMETHYST)
                            || st.is(Blocks.AMETHYST_CLUSTER) || st.is(Blocks.CALCITE)) {
                        if (level.destroyBlock(cursor, false, breaker)) {
                            shattered++;
                        }
                    }
                }
            }
        }
        if (shattered > 0) {
            KaijuCombatSystem.refreshNearbySpaceGodzillaShields(level, center);
        }
        return shattered;
    }

    /** Megalon geothermal drill-leap shockwave: scorches magma ring, shatters crystals & ignites nearby enemies. */
    public static void megalonGeothermalBurst(ServerLevel level, LivingEntity source, Vec3 center, double radius) {
        shatterNearbyCrystals(level, source, center, radius + 3.0D);
        igniteNearHeat(level, source, center, radius);
        if (canModify(level)) {
            paintContiguousPatch(level, center, radius, 1.0F, 3.4D, Blocks.MAGMA_BLOCK, Blocks.BASALT, Blocks.FIRE, true);
        }
        level.sendParticles(ParticleTypes.FLAME, center.x, center.y + 1.0D, center.z, 36, 4.0D, 0.8D, 4.0D, 0.08D);
    }

    /** Stamps a contiguous multi-block organic patch onto loaded terrain within the expanding wavefront. */
    public static void paintContiguousPatch(ServerLevel level, Vec3 center, double maxR, float progress,
                                            double patchR, Block primary, Block secondary,
                                            Block surfaceTop, boolean ignite) {
        RandomSource rng = level.random;
        double currR = progressiveRadius(maxR, progress);
        double ang = rng.nextDouble() * Math.PI * 2.0D;
        double dist = sampleRingDist(rng, currR);
        int cx = (int) Math.floor(center.x + Math.cos(ang) * dist);
        int cz = (int) Math.floor(center.z + Math.sin(ang) * dist);
        int cy = (int) Math.floor(center.y);
        int pr = Math.max(2, Math.min(5, (int) Math.ceil(patchR)));
        double rSq = patchR * patchR;

        for (int dx = -pr; dx <= pr; dx++) {
            for (int dz = -pr; dz <= pr; dz++) {
                double dSq = dx * dx + dz * dz;
                if (dSq > rSq || (dSq > rSq * 0.55D && rng.nextFloat() < 0.25F)) {
                    continue;
                }
                int bx = cx + dx;
                int bz = cz + dz;
                if (!isLoadedAt(level, bx, cy, bz)) {
                    continue;
                }
                int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
                if (Math.abs(topY - center.y) > 9.0D) {
                    continue;
                }
                BlockPos pos = new BlockPos(bx, topY, bz);
                BlockState st = level.getBlockState(pos);
                if (!isBreakableSurface(level, pos, st)) {
                    continue;
                }
                Block chosen = rng.nextFloat() < 0.65F ? primary : secondary;
                level.setBlock(pos, chosen.defaultBlockState(), 3);
                BlockPos above = pos.above();
                if (level.isLoaded(above) && level.getBlockState(above).isAir()) {
                    if (ignite && rng.nextFloat() < 0.16F) {
                        level.setBlock(above, Blocks.FIRE.defaultBlockState(), 3);
                    } else if (surfaceTop != null) {
                        float prob = surfaceTop == Blocks.SNOW ? 0.62F : 0.20F;
                        if (rng.nextFloat() < prob) {
                            level.setBlock(above, surfaceTop.defaultBlockState(), 3);
                        }
                    }
                }
            }
        }
    }

    /** Picks a loaded ground coordinate outside every living Kaiju's safe bounding margin. */
    private static BlockPos pickSafeMacroSite(ServerLevel level, Vec3 center, double minDist, double maxR, double kaijuMargin) {
        RandomSource rng = level.random;
        int cy = (int) Math.floor(center.y);
        double span = Math.max(4.5D, maxR - minDist);
        for (int attempt = 0; attempt < 6; attempt++) {
            double ang = rng.nextDouble() * Math.PI * 2.0D;
            double dist = minDist + rng.nextDouble() * span;
            int bx = (int) Math.floor(center.x + Math.cos(ang) * dist);
            int bz = (int) Math.floor(center.z + Math.sin(ang) * dist);
            if (!isLoadedAt(level, bx, cy, bz)) {
                continue;
            }
            if (isTooCloseToAnyKaiju(level, bx, cy, bz, kaijuMargin)) {
                continue;
            }
            return new BlockPos(bx, cy, bz);
        }
        return null;
    }

    /** Shimo slanted 6-12 block tall glacial spire with 2x2/3x3 base. */
    private static void buildMacroIceSpire(ServerLevel level, Vec3 center, double maxR) {
        BlockPos site = pickSafeMacroSite(level, center, 10.5D, Math.max(15.0D, maxR), 5.5D);
        if (site == null) {
            return;
        }
        RandomSource rng = level.random;
        int bx = site.getX();
        int bz = site.getZ();
        int baseY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
        if (Math.abs(baseY - center.y) > 9.0D) {
            return;
        }
        int h = 6 + rng.nextInt(7);
        int leanX = rng.nextBoolean() ? 1 : -1;
        int leanZ = rng.nextBoolean() ? 1 : -1;
        for (int dy = 0; dy <= h; dy++) {
            int ox = (dy / 4) * leanX;
            int oz = ((dy + 1) / 5) * leanZ;
            int span = dy < h / 3 ? 1 : 0;
            for (int dx = 0; dx <= span; dx++) {
                for (int dz = 0; dz <= span; dz++) {
                    BlockPos p = new BlockPos(bx + ox + dx, baseY + dy, bz + oz + dz);
                    if (!level.isLoaded(p) || isTooCloseToAnyKaiju(level, p.getX(), baseY, p.getZ(), 4.5D)) continue;
                    BlockState st = level.getBlockState(p);
                    if (isReplaceableForStructure(level, p, st)) {
                        Block b = (dy >= h - 2 || rng.nextFloat() < 0.35F) ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
                        level.setBlock(p, b.defaultBlockState(), 3);
                    }
                }
            }
        }
        level.sendParticles(ParticleTypes.SNOWFLAKE, bx + 0.5D, baseY + h + 0.5D, bz + 0.5D,
                14, 1.0D, 1.5D, 1.0D, 0.04D);
    }

    /** SpaceGodzilla towering 7-14 block crystal citadel monolith with 3x3 tapered base & clusters. */
    private static void buildMacroCrystalMonolith(ServerLevel level, Vec3 center, double maxR) {
        BlockPos site = pickSafeMacroSite(level, center, 10.5D, Math.max(15.0D, maxR), 5.5D);
        if (site == null) {
            return;
        }
        RandomSource rng = level.random;
        int bx = site.getX();
        int bz = site.getZ();
        int baseY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
        if (Math.abs(baseY - center.y) > 9.0D) {
            return;
        }
        int h = 7 + rng.nextInt(8);
        for (int dy = 0; dy <= h; dy++) {
            int r = dy < h / 3 ? 1 : (dy < (2 * h) / 3 ? 1 : 0);
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (r == 1 && dy >= h / 3 && Math.abs(dx) + Math.abs(dz) > 1) {
                        continue;
                    }
                    BlockPos p = new BlockPos(bx + dx, baseY + dy, bz + dz);
                    if (!level.isLoaded(p) || isTooCloseToAnyKaiju(level, p.getX(), baseY, p.getZ(), 4.5D)) continue;
                    BlockState st = level.getBlockState(p);
                    if (isReplaceableForStructure(level, p, st)) {
                        Block b = rng.nextFloat() < 0.22F ? Blocks.BUDDING_AMETHYST : Blocks.AMETHYST_BLOCK;
                        level.setBlock(p, b.defaultBlockState(), 3);
                    }
                }
            }
        }
        BlockPos tip = new BlockPos(bx, baseY + h + 1, bz);
        if (level.isLoaded(tip) && level.getBlockState(tip).isAir()) {
            level.setBlock(tip, Blocks.AMETHYST_CLUSTER.defaultBlockState(), 3);
        }
        for (int[] off : new int[][]{{-2, 0}, {2, 0}, {0, -2}, {0, 2}}) {
            BlockPos cp = new BlockPos(bx + off[0], baseY + 1, bz + off[1]);
            if (level.isLoaded(cp) && !isTooCloseToAnyKaiju(level, cp.getX(), baseY, cp.getZ(), 4.5D)
                    && level.getBlockState(cp).isAir()
                    && isBreakableSurface(level, cp.below(), level.getBlockState(cp.below()))
                    && rng.nextFloat() < 0.60F) {
                level.setBlock(cp, Blocks.AMETHYST_CLUSTER.defaultBlockState(), 3);
            }
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, bx + 0.5D, baseY + h + 1.0D, bz + 0.5D,
                16, 0.8D, 1.2D, 0.8D, 0.06D);
    }

    /** Rodan jagged 8-14 block volcanic lava & magma fissure carved across loaded ground. */
    private static void carveLavaFissure(ServerLevel level, Vec3 center, double maxR) {
        RandomSource rng = level.random;
        double startAng = rng.nextDouble() * Math.PI * 2.0D;
        double dist = 8.5D + rng.nextDouble() * Math.max(4.0D, maxR - 8.5D);
        double fx = center.x + Math.cos(startAng) * dist;
        double fz = center.z + Math.sin(startAng) * dist;
        double walkAng = startAng + (rng.nextDouble() - 0.5D) * 1.4D;
        double dirX = Math.cos(walkAng);
        double dirZ = Math.sin(walkAng);
        int len = 8 + rng.nextInt(7);
        int cy = (int) Math.floor(center.y);

        for (int s = 0; s < len; s++) {
            double jitter = (rng.nextDouble() - 0.5D) * 1.2D;
            int bx = (int) Math.floor(fx + dirX * s - dirZ * jitter);
            int bz = (int) Math.floor(fz + dirZ * s + dirX * jitter);
            for (int ox = -1; ox <= 1; ox++) {
                for (int oz = -1; oz <= 1; oz++) {
                    if (Math.abs(ox) + Math.abs(oz) > 1) continue;
                    int px = bx + ox;
                    int pz = bz + oz;
                    if (!isLoadedAt(level, px, cy, pz) || isTooCloseToAnyKaiju(level, px, cy, pz, 2.5D)) continue;
                    int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz) - 1;
                    if (Math.abs(topY - center.y) > 8.0D) continue;
                    BlockPos pos = new BlockPos(px, topY, pz);
                    BlockState st = level.getBlockState(pos);
                    if (!isBreakableSurface(level, pos, st)) continue;
                    boolean core = (ox == 0 && oz == 0);
                    level.setBlock(pos, (core ? Blocks.MAGMA_BLOCK : Blocks.BASALT).defaultBlockState(), 3);
                    if (core && rng.nextFloat() < 0.45F && level.isLoaded(pos.above()) && level.getBlockState(pos.above()).isAir()) {
                        level.setBlock(pos.above(), Blocks.FIRE.defaultBlockState(), 3);
                    }
                }
            }
        }
    }

    /** Biollante twisting 4-9 block giant mossy vine tentacle column. */
    private static void buildMacroVineTentacle(ServerLevel level, Vec3 center, double maxR) {
        BlockPos site = pickSafeMacroSite(level, center, 10.5D, Math.max(15.0D, maxR), 5.5D);
        if (site == null) {
            return;
        }
        RandomSource rng = level.random;
        int bx = site.getX();
        int bz = site.getZ();
        int baseY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
        if (Math.abs(baseY - center.y) > 8.0D) {
            return;
        }
        int h = 4 + rng.nextInt(6);
        int cx = bx;
        int cz = bz;
        for (int dy = 1; dy <= h; dy++) {
            if (dy % 2 == 0 && rng.nextFloat() < 0.65F) {
                cx += rng.nextInt(3) - 1;
                cz += rng.nextInt(3) - 1;
            }
            if (isTooCloseToAnyKaiju(level, cx, baseY, cz, 4.5D)) {
                continue;
            }
            BlockPos trunk = new BlockPos(cx, baseY + dy, cz);
            if (!level.isLoaded(trunk)) continue;
            if (isReplaceableForStructure(level, trunk, level.getBlockState(trunk))) {
                Block stem = dy % 3 == 0 ? Blocks.OAK_LOG : Blocks.MOSS_BLOCK;
                level.setBlock(trunk, stem.defaultBlockState(), 3);
            }
            for (int[] off : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
                if (rng.nextFloat() < 0.55F) {
                    BlockPos leafPos = new BlockPos(cx + off[0], baseY + dy, cz + off[1]);
                    if (level.isLoaded(leafPos) && !isTooCloseToAnyKaiju(level, leafPos.getX(), baseY, leafPos.getZ(), 4.5D)
                            && level.getBlockState(leafPos).isAir()) {
                        Block leaf = rng.nextBoolean() ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES;
                        level.setBlock(leafPos, leaf.defaultBlockState(), 3);
                    }
                }
            }
        }
    }

    /** Destoroyah / Battra jagged 5-10 block blackstone & crying obsidian micro-oxygen spire. */
    private static void buildMacroObsidianSpike(ServerLevel level, Vec3 center, double maxR) {
        BlockPos site = pickSafeMacroSite(level, center, 10.5D, Math.max(15.0D, maxR), 5.5D);
        if (site == null) {
            return;
        }
        RandomSource rng = level.random;
        int bx = site.getX();
        int bz = site.getZ();
        int baseY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
        if (Math.abs(baseY - center.y) > 9.0D) {
            return;
        }
        int h = 5 + rng.nextInt(6);
        for (int dy = 0; dy <= h; dy++) {
            int span = dy < h / 2 ? 1 : 0;
            for (int dx = 0; dx <= span; dx++) {
                for (int dz = 0; dz <= span; dz++) {
                    BlockPos p = new BlockPos(bx + dx, baseY + dy, bz + dz);
                    if (!level.isLoaded(p) || isTooCloseToAnyKaiju(level, p.getX(), baseY, p.getZ(), 4.5D)) continue;
                    BlockState st = level.getBlockState(p);
                    if (isReplaceableForStructure(level, p, st)) {
                        Block b = (dy >= h - 2 || rng.nextFloat() < 0.35F) ? Blocks.CRYING_OBSIDIAN : Blocks.BLACKSTONE;
                        level.setBlock(p, b.defaultBlockState(), 3);
                    }
                }
            }
        }
    }

    /** Launch real surface blocks radially outward & upward as FallingBlockEntity debris + wide dust/seismic shock. */
    public static void upheavalBurst(ServerLevel level, Vec3 center, double radius,
                                     int maxBlocks, double launchPower, boolean ignite) {
        upheavalBurst(level, null, center, radius, maxBlocks, launchPower, ignite);
    }

    public static void upheavalBurst(ServerLevel level, LivingEntity source, Vec3 center, double radius,
                                     int maxBlocks, double launchPower, boolean ignite) {
        double safeR = Math.max(4.5D, Math.min(24.0D, radius));
        radialPlayerShock(level, source, center, safeR * 1.55D, 0.45D * launchPower, 0.34D * launchPower, null);
        if (!canModify(level)) {
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    center.x, center.y + 0.8D, center.z, 26, safeR * 0.55D, 0.7D, safeR * 0.55D, 0.04D);
            return;
        }
        RandomSource rng = level.random;
        int launched = 0;
        int attempts = Math.max(maxBlocks * 3, 24);
        int cy = (int) Math.floor(center.y);
        for (int i = 0; i < attempts && launched < maxBlocks; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0D;
            double dist = 1.0D + rng.nextDouble() * Math.max(1.0D, safeR - 1.0D);
            int bx = (int) Math.floor(center.x + Math.cos(ang) * dist);
            int bz = (int) Math.floor(center.z + Math.sin(ang) * dist);
            if (!isLoadedAt(level, bx, cy, bz) || isTooCloseToAnyKaiju(level, bx, cy, bz, 1.5D)) {
                continue;
            }
            int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
            if (Math.abs(topY - center.y) > Math.max(7.0D, safeR + 2.0D)) {
                continue;
            }
            BlockPos pos = new BlockPos(bx, topY, bz);
            BlockState state = level.getBlockState(pos);
            if (!isBreakableSurface(level, pos, state)) {
                continue;
            }

            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                    bx + 0.5D, topY + 0.9D, bz + 0.5D, 10, 0.45D, 0.45D, 0.45D, 0.14D);
            FallingBlockEntity debris = FallingBlockEntity.fall(level, pos, state);
            if (debris != null) {
                debris.dropItem = false;
                double outX = (bx + 0.5D - center.x) / Math.max(1.0D, dist);
                double outZ = (bz + 0.5D - center.z) / Math.max(1.0D, dist);
                debris.setDeltaMovement(
                        outX * (0.32D + 0.36D * rng.nextDouble()) * launchPower,
                        (0.50D + 0.48D * rng.nextDouble()) * launchPower,
                        outZ * (0.32D + 0.36D * rng.nextDouble()) * launchPower
                );
                debris.hurtMarked = true;
            }
            if (ignite && rng.nextFloat() < 0.48F && level.getBlockState(pos).isAir()) {
                level.setBlock(pos, Blocks.FIRE.defaultBlockState(), 3);
            }
            launched++;
        }
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                center.x, center.y + 0.8D, center.z, 28, safeR * 0.50D, 0.7D, safeR * 0.50D, 0.04D);
    }

    /** Large-scale species-specific terrain damage at beam / stream / frost impact point. */
    public static void beamTerrainImpact(ServerLevel level, Vec3 impactPos, String species, Vec3 forward) {
        beamTerrainImpact(level, null, impactPos, species, forward);
    }

    public static void beamTerrainImpact(ServerLevel level, LivingEntity attacker, Vec3 impactPos, String species, Vec3 forward) {
        String id = species == null ? "" : species;
        // Status bio-feedback applies even if mobGriefing is off!
        switch (id) {
            case "godzilla" -> applyBioFeedbackAndPanic(level, attacker, impactPos, 16.0D, KaijuEffects.RADIATION_SICKNESS, 140, 1, true);
            case "king_ghidorah", "battra" -> applyBioFeedbackAndPanic(level, attacker, impactPos, 15.0D, KaijuEffects.EMP_DISRUPTION, 120, 1, true);
            case "shimo", "kiryu" -> applyBioFeedbackAndPanic(level, attacker, impactPos, 15.0D, KaijuEffects.ABSOLUTE_FROSTBITE, 120, 1, true);
            case "spacegodzilla" -> applyBioFeedbackAndPanic(level, attacker, impactPos, 15.0D, KaijuEffects.GRAVITY_ANOMALY, 100, 1, true);
            case "destoroyah" -> applyBioFeedbackAndPanic(level, attacker, impactPos, 15.0D, KaijuEffects.MICRO_OXYGEN_DECAY, 120, 1, true);
            case "gigan" -> applyBioFeedbackAndPanic(level, attacker, impactPos, 13.0D, KaijuEffects.EMP_DISRUPTION, 90, 0, true);
            case "biollante" -> applyBioFeedbackAndPanic(level, attacker, impactPos, 15.0D, KaijuEffects.SPORE_INTERFERENCE, 130, 1, true);
            case "hedorah" -> applyBioFeedbackAndPanic(level, attacker, impactPos, 15.0D, KaijuEffects.ACID_SMOG, 130, 1, true);
            default -> {}
        }
        if (!canModify(level)) {
            return;
        }
        RandomSource rng = level.random;
        switch (id) {
            case "godzilla" -> {
                upheavalBurst(level, attacker, impactPos, 9.0D, 12, 1.25D, true);
                paintContiguousPatch(level, impactPos, 11.0D, 1.0F, 3.8D, Blocks.PODZOL, Blocks.COARSE_DIRT, null, false);
            }
            case "king_ghidorah", "battra" -> {
                upheavalBurst(level, attacker, impactPos, 8.5D, 11, 1.20D, true);
                paintContiguousPatch(level, impactPos, 9.0D, 1.0F, 3.2D, Blocks.NETHERRACK, Blocks.MAGMA_BLOCK, Blocks.FIRE, true);
                if ("king_ghidorah".equals(id) && rng.nextFloat() < 0.40F) {
                    spawnSafeLightning(level, impactPos, 10.0D, 28.0D);
                }
            }
            case "megalon" -> {
                upheavalBurst(level, attacker, impactPos, 8.5D, 11, 1.20D, true);
                paintContiguousPatch(level, impactPos, 8.5D, 1.0F, 3.2D, Blocks.MAGMA_BLOCK, Blocks.BASALT, Blocks.FIRE, true);
                shatterNearbyCrystals(level, attacker, impactPos, 10.0D);
            }
            case "shimo", "kiryu" -> {
                freezeAndSpike(level, impactPos, "shimo".equals(id) ? 10.5D : 8.5D, true);
                if ("shimo".equals(id)) {
                    buildMacroIceSpire(level, impactPos, 9.0D);
                }
            }
            case "spacegodzilla" -> {
                upheavalBurst(level, attacker, impactPos, 8.0D, 9, 1.10D, false);
                sproutCrystalPillars(level, impactPos, 12.0D, 5);
                buildMacroCrystalMonolith(level, impactPos, 10.0D);
            }
            case "destoroyah", "gigan" -> {
                carveTrench(level, impactPos, forward, "gigan".equals(id) ? 7 : 11, "destoroyah".equals(id));
                if ("destoroyah".equals(id)) {
                    buildMacroObsidianSpike(level, impactPos, 8.0D);
                }
            }
            case "biollante" -> paintContiguousPatch(level, impactPos, 10.0D, 1.0F, 3.8D, Blocks.MOSS_BLOCK, Blocks.MUD, Blocks.FLOWERING_AZALEA, false);
            case "hedorah" -> paintContiguousPatch(level, impactPos, 10.0D, 1.0F, 3.8D, Blocks.SOUL_SOIL, Blocks.MUD, null, false);
            default -> upheavalBurst(level, attacker, impactPos, 6.5D, 7, 1.00D, true);
        }
        if ("megalon".equals(id) && rng.nextFloat() < 0.65F) {
            BlockPos firePos = BlockPos.containing(impactPos).above();
            if (level.isLoaded(firePos) && level.getBlockState(firePos).isAir() && !level.getBlockState(firePos.below()).isAir()) {
                level.setBlock(firePos, Blocks.FIRE.defaultBlockState(), 3);
            }
        }
    }

    /** SpaceGodzilla towering amethyst crystal spire clusters erupting from ground. */
    public static void sproutCrystalPillars(ServerLevel level, Vec3 center, double radius, int count) {
        if (!canModify(level)) {
            return;
        }
        RandomSource rng = level.random;
        double effRadius = Math.max(radius, 14.5D);
        for (int i = 0; i < count; i++) {
            BlockPos site = pickSafeMacroSite(level, center, 7.5D, effRadius, 3.8D);
            if (site == null) {
                continue;
            }
            int bx = site.getX();
            int bz = site.getZ();
            int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
            if (Math.abs(topY - center.y) > 9.0D) {
                continue;
            }
            int h = 3 + rng.nextInt(4);
            for (int dy = 1; dy <= h; dy++) {
                BlockPos p = new BlockPos(bx, topY + dy, bz);
                if (level.isLoaded(p) && level.getBlockState(p).isAir()) {
                    level.setBlock(p, Blocks.AMETHYST_BLOCK.defaultBlockState(), 3);
                }
            }
            BlockPos tip = new BlockPos(bx, topY + h + 1, bz);
            if (level.isLoaded(tip) && level.getBlockState(tip).isAir()) {
                level.setBlock(tip, Blocks.AMETHYST_CLUSTER.defaultBlockState(), 3);
            }
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, bx + 0.5D, topY + h + 0.8D, bz + 0.5D,
                    12, 0.45D, 0.6D, 0.45D, 0.06D);
        }
        KaijuCombatSystem.refreshNearbySpaceGodzillaShields(level, center);
    }

    /** Rodan wide supersonic thermal shockwave: strips canopy, hurls turf, opens magma fissures & pushes foes. */
    public static void rodanSonicStrip(ServerLevel level, LivingEntity source, Vec3 center, double radius) {
        double shockR = Math.max(20.0D, Math.min(36.0D, radius * 1.30D));
        radialPlayerShock(level, source, center, shockR, 1.35D, 0.48D, null);
        igniteNearHeat(level, source, center, shockR * 0.65D);
        if (!canModify(level)) {
            return;
        }
        int r = Math.min(22, (int) Math.ceil(shockR * 0.72D));
        BlockPos origin = BlockPos.containing(center);
        int cy = origin.getY();
        for (int dx = -r; dx <= r; dx += 2) {
            for (int dz = -r; dz <= r; dz += 2) {
                if (dx * dx + dz * dz > r * r) {
                    continue;
                }
                int bx = origin.getX() + dx;
                int bz = origin.getZ() + dz;
                if (!isLoadedAt(level, bx, cy, bz)) {
                    continue;
                }
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
                BlockPos pos = new BlockPos(bx, top, bz);
                BlockState state = level.getBlockState(pos);
                if (state.is(BlockTags.LEAVES) || state.is(BlockTags.FLOWERS)
                        || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS)) {
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                            bx + 0.5D, top + 0.5D, bz + 0.5D, 5, 0.4D, 0.4D, 0.4D, 0.18D);
                    level.removeBlock(pos, false);
                }
            }
        }
        upheavalBurst(level, source, center, Math.min(18.0D, shockR * 0.60D), 16, 1.35D, true);
        carveLavaFissure(level, center, 16.0D);
        level.sendParticles(ParticleTypes.FLAME, center.x, center.y + 0.8D, center.z, 45, 5.5D, 0.7D, 5.5D, 0.10D);
    }

    /** MUTO ultra-wide EMP dome: heavy ground shock + blackout lights & shatter glass + EMP_DISRUPTION. */
    public static void empExtinguishAndShatter(ServerLevel level, LivingEntity source, Vec3 center, double radius) {
        double empR = Math.max(30.0D, Math.min(46.0D, radius * 1.55D));
        radialPlayerShock(level, source, center, empR, 0.95D, 0.30D,
                new MobEffectInstance(MobEffects.DARKNESS, 65, 0));
        applyBioFeedbackAndPanic(level, source, center, empR, KaijuEffects.EMP_DISRUPTION, 160, 1, true);
        if (!canModify(level)) {
            return;
        }
        upheavalBurst(level, source, center, Math.min(16.0D, empR * 0.42D), 16, 1.25D, false);
        int r = Math.min(32, (int) Math.ceil(empR * 0.85D));
        BlockPos c = BlockPos.containing(center);
        for (int dx = -r; dx <= r; dx += 2) {
            for (int dy = -4; dy <= 10; dy += 2) {
                for (int dz = -r; dz <= r; dz += 2) {
                    if (dx * dx + dz * dz > r * r) {
                        continue;
                    }
                    BlockPos pos = c.offset(dx, dy, dz);
                    if (!level.isLoaded(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)
                            || state.is(Blocks.SOUL_TORCH) || state.is(Blocks.SOUL_WALL_TORCH)
                            || state.is(Blocks.REDSTONE_TORCH) || state.is(Blocks.REDSTONE_WALL_TORCH)
                            || state.is(Blocks.FIRE) || state.is(Blocks.LANTERN)
                            || state.is(Blocks.SOUL_LANTERN) || state.is(Blocks.CAMPFIRE)) {
                        level.removeBlock(pos, false);
                        level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5D, pos.getY() + 0.4D, pos.getZ() + 0.5D,
                                4, 0.15D, 0.15D, 0.15D, 0.03D);
                    } else if (!state.isAir()) {
                        String key = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
                        if (key.contains("glass") || key.contains("redstone_lamp")) {
                            level.destroyBlock(pos, false);
                        }
                    }
                }
            }
        }
    }

    /** Mothra non-destructive golden pollen wake: clears storms, blooms turf & grants TITAN_BLESSING to allies & players. */
    public static void mothraDivineWake(ServerLevel level, LivingEntity source, Vec3 center, double radius) {
        double blessR = Math.max(30.0D, radius * 1.45D);
        applyBioFeedbackAndPanic(level, source, center, blessR, KaijuEffects.TITAN_BLESSING, 180, 1, false);
        level.sendParticles(ParticleTypes.END_ROD, center.x, center.y + 3.0D, center.z,
                42, blessR * 0.40D, 2.5D, blessR * 0.40D, 0.04D);
        if (level.isRaining()) {
            level.setWeatherParameters(1200, 0, false, false);
        }
        if (canModify(level)) {
            purifyAndBloom(level, center, 24.0D, 18);
        }
    }

    /**
     * Progressive macro-scale ecosystem engine run continuously for Godzilla and all 15 kaiju.
     * Transforms contiguous multi-block patches and raises monumental canon landforms (up to 104 blocks radius).
     */
    public static void tickAmbientEnvironment(LivingEntity mob, String species, int tickCount) {
        if (!(mob.level() instanceof ServerLevel level) || species == null) {
            return;
        }
        boolean noAi = mob instanceof Mob m && m.isNoAi();
        int step = noAi ? 12 : 20;
        if (tickCount % step != 0) {
            return;
        }
        float progress = noAi
                ? Mth.clamp(tickCount / 280.0F, 0.25F, 1.0F)
                : Mth.clamp(tickCount / 1200.0F, 0.18F, 1.0F);
        Vec3 pos = mob.position();
        boolean grief = canModify(level);
        RandomSource rng = level.random;

        switch (species) {
            case "godzilla" -> {
                double maxR = 96.0D;
                double currR = progressiveRadius(maxR, progress);
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 4.0D, Blocks.PODZOL, Blocks.COARSE_DIRT, null, false);
                    paintContiguousPatch(level, pos, maxR, progress, 3.2D, Blocks.MYCELIUM, Blocks.PODZOL, null, false);
                    paintContiguousPatch(level, pos, maxR * 0.65D, progress, 3.0D, Blocks.BASALT, Blocks.SOUL_SOIL, Blocks.SOUL_FIRE, true);
                    boilWaterPatch(level, pos, currR * 0.85D, 12);
                    stripLeavesRing(level, pos, currR * 0.60D, 12);
                }
                radialPlayerShock(level, mob, pos, currR * 0.45D, 0.34D, 0.12D, null);
                applyBioFeedbackAndPanic(level, mob, pos, currR, KaijuEffects.RADIATION_SICKNESS, 140, 0, true);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y + 4.5D, pos.z,
                        26, Math.min(30.0D, currR * 0.35D), 3.5D, Math.min(30.0D, currR * 0.35D), 0.03D);
            }
            case "king_ghidorah" -> {
                double maxR = 104.0D;
                double currR = progressiveRadius(maxR, progress);
                if (!level.isThundering() && !noAi) {
                    level.setWeatherParameters(0, 600, true, true);
                }
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 4.0D, Blocks.NETHERRACK, Blocks.BASALT, Blocks.FIRE, true);
                    paintContiguousPatch(level, pos, maxR * 0.85D, progress, 3.2D, Blocks.BASALT, Blocks.MAGMA_BLOCK, Blocks.FIRE, true);
                    spawnSafeLightning(level, pos, 14.0D, currR);
                    stripLeavesRing(level, pos, currR * 0.85D, 18);
                }
                radialPlayerShock(level, mob, pos, currR * 0.78D, 0.52D, 0.16D, null);
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.80D, KaijuEffects.EMP_DISRUPTION, 120, 0, true);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + 8.5D, pos.z,
                        30, Math.min(32.0D, currR * 0.35D), 5.0D, Math.min(32.0D, currR * 0.35D), 0.08D);
            }
            case "shimo" -> {
                double maxR = 104.0D;
                double currR = progressiveRadius(maxR, progress);
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 4.4D, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.SNOW, false);
                    paintContiguousPatch(level, pos, maxR, progress, 3.6D, Blocks.BLUE_ICE, Blocks.PACKED_ICE, Blocks.SNOW, false);
                    chillPatch(level, pos, currR, 26, true);
                    if (rng.nextFloat() < 0.72F) {
                        buildMacroIceSpire(level, pos, currR * 0.88D);
                    }
                }
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.85D, KaijuEffects.ABSOLUTE_FROSTBITE, 140, 0, true);
                level.sendParticles(ParticleTypes.SNOWFLAKE, pos.x, pos.y + 4.5D, pos.z,
                        46, Math.min(32.0D, currR * 0.38D), 4.0D, Math.min(32.0D, currR * 0.38D), 0.04D);
            }
            case "rodan" -> {
                double maxR = 100.0D;
                double currR = progressiveRadius(maxR, progress);
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 4.0D, Blocks.BASALT, Blocks.MAGMA_BLOCK, Blocks.FIRE, true);
                    paintContiguousPatch(level, pos, maxR * 0.85D, progress, 3.2D, Blocks.MAGMA_BLOCK, Blocks.NETHERRACK, Blocks.FIRE, true);
                    if (rng.nextFloat() < 0.65F) {
                        carveLavaFissure(level, pos, currR * 0.80D);
                    }
                    stripLeavesRing(level, pos, currR * 0.85D, 16);
                    boilWaterPatch(level, pos, currR * 0.75D, 10);
                }
                radialPlayerShock(level, mob, pos, currR * 0.75D, 0.58D, 0.22D, null);
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.82D, null, 0, 0, true);
                if (!mob.hasEffect(KaijuEffects.ABSOLUTE_FROSTBITE)) {
                    igniteNearHeat(level, mob, pos, currR * 0.35D);
                }
                level.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 4.5D, pos.z,
                        28, Math.min(28.0D, currR * 0.35D), 3.5D, Math.min(28.0D, currR * 0.35D), 0.05D);
            }
            case "spacegodzilla" -> {
                double maxR = 100.0D;
                double currR = progressiveRadius(maxR, progress);
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 3.6D, Blocks.AMETHYST_BLOCK, Blocks.CALCITE, Blocks.AMETHYST_CLUSTER, false);
                    if (rng.nextFloat() < 0.78F) {
                        buildMacroCrystalMonolith(level, pos, currR * 0.85D);
                    }
                }
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.82D, KaijuEffects.GRAVITY_ANOMALY, 100, 0, true);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + 5.0D, pos.z,
                        28, Math.min(28.0D, currR * 0.35D), 4.0D, Math.min(28.0D, currR * 0.35D), 0.06D);
            }
            case "destoroyah" -> {
                double maxR = 100.0D;
                double currR = progressiveRadius(maxR, progress);
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 3.8D, Blocks.BLACKSTONE, Blocks.CRYING_OBSIDIAN, null, false);
                    evaporateAndWither(level, pos, currR * 0.85D, 14);
                    if (rng.nextFloat() < 0.72F) {
                        buildMacroObsidianSpike(level, pos, currR * 0.84D);
                    }
                }
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.82D, KaijuEffects.MICRO_OXYGEN_DECAY, 120, 0, true);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y + 3.5D, pos.z,
                        24, Math.min(28.0D, currR * 0.35D), 3.0D, Math.min(28.0D, currR * 0.35D), 0.03D);
            }
            case "biollante" -> {
                double maxR = 96.0D;
                double currR = progressiveRadius(maxR, progress);
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 4.4D, Blocks.MOSS_BLOCK, Blocks.MUD, Blocks.FLOWERING_AZALEA, false);
                    paintContiguousPatch(level, pos, maxR, progress, 3.5D, Blocks.MOSS_BLOCK, Blocks.MOSS_BLOCK, Blocks.MOSS_CARPET, false);
                    if (rng.nextFloat() < 0.72F) {
                        buildMacroVineTentacle(level, pos, currR * 0.85D);
                    }
                }
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.85D, KaijuEffects.SPORE_INTERFERENCE, 140, 0, true);
                level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, pos.x, pos.y + 4.5D, pos.z,
                        36, Math.min(28.0D, currR * 0.38D), 3.5D, Math.min(28.0D, currR * 0.38D), 0.02D);
            }
            case "hedorah" -> {
                double maxR = 96.0D;
                double currR = progressiveRadius(maxR, progress);
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 4.2D, Blocks.SOUL_SOIL, Blocks.MUD, null, false);
                    paintContiguousPatch(level, pos, maxR, progress, 3.4D, Blocks.MUD, Blocks.COARSE_DIRT, null, false);
                    stripLeavesRing(level, pos, currR * 0.75D, 10);
                    oxidizeCopperPatch(level, pos, currR * 0.80D, 14);
                }
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.85D, KaijuEffects.ACID_SMOG, 140, 0, true);
                level.sendParticles(ParticleTypes.ASH, pos.x, pos.y + 4.0D, pos.z,
                        30, Math.min(28.0D, currR * 0.36D), 3.5D, Math.min(28.0D, currR * 0.36D), 0.03D);
            }
            case "muto" -> {
                double maxR = 100.0D;
                double currR = progressiveRadius(maxR, progress);
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 3.8D, Blocks.DEEPSLATE, Blocks.TUFF, null, false);
                    blackoutLightsRadius(level, pos, currR, 18);
                }
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.86D, KaijuEffects.EMP_DISRUPTION, 140, 0, true);
                radialPlayerShock(level, mob, pos, currR * 0.45D, 0.05D, 0.0D,
                        new MobEffectInstance(MobEffects.DARKNESS, 65, 0));
                level.sendParticles(ParticleTypes.SMOKE, pos.x, pos.y + 3.5D, pos.z,
                        24, Math.min(28.0D, currR * 0.36D), 3.0D, Math.min(28.0D, currR * 0.36D), 0.03D);
            }
            case "mothra" -> {
                double maxR = 96.0D;
                double currR = progressiveRadius(maxR, progress);
                if (level.isRaining() && !noAi) {
                    level.setWeatherParameters(1200, 0, false, false);
                }
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 4.2D, Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK, Blocks.OXEYE_DAISY, false);
                    purifyAndBloom(level, pos, currR * 0.85D, 16);
                }
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.85D, KaijuEffects.TITAN_BLESSING, 160, 0, false);
                level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 5.0D, pos.z,
                        24, Math.min(28.0D, currR * 0.36D), 3.5D, Math.min(28.0D, currR * 0.36D), 0.03D);
            }
            case "battra" -> {
                double maxR = 96.0D;
                double currR = progressiveRadius(maxR, progress);
                if (!level.isThundering() && !noAi) {
                    level.setWeatherParameters(0, 600, true, true);
                }
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 3.6D, Blocks.BLACKSTONE, Blocks.CRYING_OBSIDIAN, Blocks.FIRE, true);
                    if (rng.nextFloat() < 0.50F) {
                        buildMacroObsidianSpike(level, pos, currR * 0.80D);
                    }
                }
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.80D, KaijuEffects.EMP_DISRUPTION, 120, 0, true);
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.42D, KaijuEffects.MICRO_OXYGEN_DECAY, 70, 0, false);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + 6.0D, pos.z,
                        24, Math.min(26.0D, currR * 0.35D), 3.5D, Math.min(26.0D, currR * 0.35D), 0.06D);
            }
            case "kiryu" -> {
                double maxR = 76.0D;
                double currR = progressiveRadius(maxR, progress);
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 3.5D, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.SNOW, false);
                    chillPatch(level, pos, currR * 0.78D, 14, false);
                }
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.80D, KaijuEffects.ABSOLUTE_FROSTBITE, 110, 0, true);
                level.sendParticles(ParticleTypes.SNOWFLAKE, pos.x, pos.y + 3.0D, pos.z,
                        22, Math.min(20.0D, currR * 0.35D), 2.5D, Math.min(20.0D, currR * 0.35D), 0.03D);
            }
            case "gigan" -> {
                double maxR = 72.0D;
                double currR = progressiveRadius(maxR, progress);
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 3.2D, Blocks.COARSE_DIRT, Blocks.BASALT, null, false);
                }
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.78D, KaijuEffects.EMP_DISRUPTION, 100, 0, true);
                level.sendParticles(ParticleTypes.CRIT, pos.x, pos.y + 4.0D, pos.z,
                        20, Math.min(18.0D, currR * 0.32D), 2.5D, Math.min(18.0D, currR * 0.32D), 0.08D);
            }
            case "megalon" -> {
                double maxR = 76.0D;
                double currR = progressiveRadius(maxR, progress);
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 3.4D, Blocks.MAGMA_BLOCK, Blocks.BASALT, Blocks.FIRE, true);
                    if (rng.nextFloat() < 0.65F) {
                        spawnAmbientDebris(level, pos, currR * 0.55D, 5);
                    }
                }
                igniteNearHeat(level, mob, pos, Math.min(14.0D, currR * 0.25D));
                radialPlayerShock(level, mob, pos, currR * 0.72D, 0.32D, 0.18D, null);
                applyBioFeedbackAndPanic(level, mob, pos, currR * 0.78D, null, 0, 0, true);
                level.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 2.0D, pos.z,
                        18, Math.min(16.0D, currR * 0.30D), 1.8D, Math.min(16.0D, currR * 0.30D), 0.04D);
            }
            case "kong", "anguirus" -> {
                double maxR = 68.0D;
                double currR = progressiveRadius(maxR, progress);
                boolean moving = mob.getDeltaMovement().horizontalDistanceSqr() > 0.002D;
                if (grief) {
                    paintContiguousPatch(level, pos, maxR, progress, 3.2D, Blocks.COARSE_DIRT, Blocks.COBBLESTONE, null, false);
                }
                if (moving) {
                    radialPlayerShock(level, mob, pos, currR * 0.85D, 0.42D, 0.24D, null);
                    applyBioFeedbackAndPanic(level, mob, pos, currR, null, 0, 0, true);
                    if (grief) {
                        stripLeavesRing(level, pos, currR * 0.70D, 8);
                        if (rng.nextFloat() < 0.65F) {
                            spawnAmbientDebris(level, pos, currR * 0.48D, 5);
                        }
                    }
                } else {
                    applyBioFeedbackAndPanic(level, mob, pos, currR * 0.65D, null, 0, 0, true);
                }
            }
            default -> {}
        }
    }

    private static void igniteNearHeat(ServerLevel level, LivingEntity mob, Vec3 center, double radius) {
        AABB box = new AABB(center, center).inflate(radius, 10.0D, radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            if (target == mob || target.fireImmune()) {
                continue;
            }
            if (mob != null && KaijuCombatSystem.areAllied(mob, target)) {
                continue;
            }
            if (target instanceof Player p && (p.isCreative() || p.isSpectator())) {
                continue;
            }
            if (target.distanceToSqr(center) <= radius * radius) {
                target.igniteForSeconds(3);
            }
        }
    }

    private static void boilWaterPatch(ServerLevel level, Vec3 center, double radius, int samples) {
        RandomSource rng = level.random;
        int cy = (int) Math.floor(center.y);
        for (int i = 0; i < samples; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0D;
            double dist = sampleRingDist(rng, radius);
            int bx = (int) Math.floor(center.x + Math.cos(ang) * dist);
            int bz = (int) Math.floor(center.z + Math.sin(ang) * dist);
            if (!isLoadedAt(level, bx, cy, bz)) {
                continue;
            }
            int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
            BlockPos pos = new BlockPos(bx, topY, bz);
            if (level.getBlockState(pos).getFluidState().is(FluidTags.WATER)) {
                level.sendParticles(ParticleTypes.CLOUD, bx + 0.5D, topY + 0.9D, bz + 0.5D,
                        3, 0.2D, 0.2D, 0.2D, 0.04D);
                level.sendParticles(ParticleTypes.BUBBLE_POP, bx + 0.5D, topY + 0.9D, bz + 0.5D,
                        3, 0.2D, 0.1D, 0.2D, 0.02D);
            }
        }
    }

    private static void oxidizeCopperPatch(ServerLevel level, Vec3 center, double radius, int samples) {
        RandomSource rng = level.random;
        int cy = (int) Math.floor(center.y);
        for (int i = 0; i < samples; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0D;
            double dist = 2.0D + rng.nextDouble() * Math.max(2.0D, radius - 2.0D);
            int bx = (int) Math.floor(center.x + Math.cos(ang) * dist);
            int bz = (int) Math.floor(center.z + Math.sin(ang) * dist);
            if (!isLoadedAt(level, bx, cy, bz)) {
                continue;
            }
            int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
            for (int dy = -2; dy <= 3; dy++) {
                BlockPos pos = new BlockPos(bx, topY + dy, bz);
                if (!level.isLoaded(pos)) {
                    continue;
                }
                BlockState st = level.getBlockState(pos);
                if (st.is(Blocks.COPPER_BLOCK)) {
                    level.setBlock(pos, Blocks.EXPOSED_COPPER.defaultBlockState(), 3);
                } else if (st.is(Blocks.EXPOSED_COPPER)) {
                    level.setBlock(pos, Blocks.WEATHERED_COPPER.defaultBlockState(), 3);
                } else if (st.is(Blocks.WEATHERED_COPPER)) {
                    level.setBlock(pos, Blocks.OXIDIZED_COPPER.defaultBlockState(), 3);
                }
            }
        }
    }

    private static void spawnSafeLightning(ServerLevel level, Vec3 center, double minR, double maxR) {
        RandomSource rng = level.random;
        double ang = rng.nextDouble() * Math.PI * 2.0D;
        double dist = minR + rng.nextDouble() * Math.max(2.0D, maxR - minR);
        int bx = (int) Math.floor(center.x + Math.cos(ang) * dist);
        int bz = (int) Math.floor(center.z + Math.sin(ang) * dist);
        if (!isLoadedAt(level, bx, (int) Math.floor(center.y), bz)) {
            return;
        }
        int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz);
        if (!level.getEntitiesOfClass(Player.class, new AABB(bx - 5, topY - 4, bz - 5, bx + 5, topY + 6, bz + 5)).isEmpty()) {
            return;
        }
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(bx + 0.5D, topY, bz + 0.5D);
            level.addFreshEntity(bolt);
        }
    }

    private static void stripLeavesRing(ServerLevel level, Vec3 center, double radius, int maxSamples) {
        RandomSource rng = level.random;
        int cy = (int) Math.floor(center.y);
        for (int i = 0; i < maxSamples; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0D;
            double dist = 4.0D + rng.nextDouble() * Math.max(2.0D, radius - 4.0D);
            int bx = (int) Math.floor(center.x + Math.cos(ang) * dist);
            int bz = (int) Math.floor(center.z + Math.sin(ang) * dist);
            if (!isLoadedAt(level, bx, cy, bz)) {
                continue;
            }
            int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
            BlockPos pos = new BlockPos(bx, topY, bz);
            BlockState st = level.getBlockState(pos);
            if (st.is(BlockTags.LEAVES) || st.is(BlockTags.FLOWERS) || st.is(Blocks.TALL_GRASS) || st.is(Blocks.SHORT_GRASS)) {
                level.removeBlock(pos, false);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, st),
                        bx + 0.5D, topY + 0.5D, bz + 0.5D, 4, 0.3D, 0.3D, 0.3D, 0.14D);
            }
        }
    }

    public static void chillPatch(ServerLevel level, Vec3 center, double radius, int samples, boolean snowLayer) {
        if (!canModify(level)) {
            return;
        }
        RandomSource rng = level.random;
        int cy = (int) Math.floor(center.y);
        for (int i = 0; i < samples; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0D;
            double dist = sampleRingDist(rng, radius);
            int bx = (int) Math.floor(center.x + Math.cos(ang) * dist);
            int bz = (int) Math.floor(center.z + Math.sin(ang) * dist);
            if (!isLoadedAt(level, bx, cy, bz)) {
                continue;
            }
            int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
            if (Math.abs(topY - center.y) > 9.0D) {
                continue;
            }
            BlockPos pos = new BlockPos(bx, topY, bz);
            BlockState st = level.getBlockState(pos);
            if (st.getFluidState().is(FluidTags.WATER)) {
                level.setBlock(pos, Blocks.ICE.defaultBlockState(), 3);
            } else if (st.getFluidState().is(FluidTags.LAVA)) {
                level.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), 3);
            } else if (st.is(Blocks.FIRE) || st.is(Blocks.TORCH) || st.is(Blocks.CAMPFIRE)) {
                level.removeBlock(pos, false);
            } else if (isBreakableSurface(level, pos, st) && snowLayer && level.isLoaded(pos.above())
                    && level.getBlockState(pos.above()).isAir()) {
                level.setBlock(pos.above(), Blocks.SNOW.defaultBlockState(), 3);
            }
        }
    }

    private static void purifyAndBloom(ServerLevel level, Vec3 center, double radius, int samples) {
        RandomSource rng = level.random;
        int cy = (int) Math.floor(center.y);
        Block[] flowers = {Blocks.DANDELION, Blocks.POPPY, Blocks.BLUE_ORCHID, Blocks.ALLIUM, Blocks.OXEYE_DAISY};
        for (int i = 0; i < samples; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0D;
            double dist = sampleRingDist(rng, radius);
            int bx = (int) Math.floor(center.x + Math.cos(ang) * dist);
            int bz = (int) Math.floor(center.z + Math.sin(ang) * dist);
            if (!isLoadedAt(level, bx, cy, bz)) {
                continue;
            }
            int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
            BlockPos pos = new BlockPos(bx, topY, bz);
            BlockState st = level.getBlockState(pos);
            if (st.is(Blocks.COARSE_DIRT) || st.is(Blocks.MUD) || st.is(Blocks.SOUL_SOIL)
                    || st.is(Blocks.NETHERRACK) || st.is(Blocks.BLACKSTONE) || st.is(Blocks.PODZOL)) {
                level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
                st = level.getBlockState(pos);
            }
            if ((st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.MOSS_BLOCK)) && level.isLoaded(pos.above())
                    && level.getBlockState(pos.above()).isAir()) {
                level.setBlock(pos.above(), flowers[rng.nextInt(flowers.length)].defaultBlockState(), 3);
            }
        }
    }

    private static void evaporateAndWither(ServerLevel level, Vec3 center, double radius, int samples) {
        RandomSource rng = level.random;
        int cy = (int) Math.floor(center.y);
        for (int i = 0; i < samples; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0D;
            double dist = sampleRingDist(rng, radius);
            int bx = (int) Math.floor(center.x + Math.cos(ang) * dist);
            int bz = (int) Math.floor(center.z + Math.sin(ang) * dist);
            if (!isLoadedAt(level, bx, cy, bz)) {
                continue;
            }
            int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
            BlockPos pos = new BlockPos(bx, topY, bz);
            BlockState st = level.getBlockState(pos);
            if (st.getFluidState().is(FluidTags.WATER)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                level.sendParticles(ParticleTypes.CLOUD, bx + 0.5D, topY + 0.5D, bz + 0.5D, 4, 0.2D, 0.2D, 0.2D, 0.03D);
            } else if (st.is(BlockTags.LEAVES) || st.is(BlockTags.FLOWERS) || st.is(Blocks.SHORT_GRASS) || st.is(Blocks.TALL_GRASS)) {
                level.removeBlock(pos, false);
            }
        }
    }

    private static void blackoutLightsRadius(ServerLevel level, Vec3 center, double radius, int samples) {
        RandomSource rng = level.random;
        int cy = (int) Math.floor(center.y);
        for (int i = 0; i < samples; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0D;
            double dist = 3.0D + rng.nextDouble() * Math.max(2.0D, radius - 3.0D);
            int bx = (int) Math.floor(center.x + Math.cos(ang) * dist);
            int bz = (int) Math.floor(center.z + Math.sin(ang) * dist);
            if (!isLoadedAt(level, bx, cy, bz)) {
                continue;
            }
            int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz);
            for (int dy = -2; dy <= 5; dy++) {
                BlockPos p = new BlockPos(bx, topY + dy, bz);
                if (!level.isLoaded(p)) {
                    continue;
                }
                BlockState st = level.getBlockState(p);
                if (st.is(Blocks.TORCH) || st.is(Blocks.WALL_TORCH)
                        || st.is(Blocks.REDSTONE_TORCH) || st.is(Blocks.REDSTONE_WALL_TORCH)
                        || st.is(Blocks.LANTERN) || st.is(Blocks.SOUL_LANTERN)
                        || st.is(Blocks.FIRE) || st.is(Blocks.CAMPFIRE)) {
                    level.removeBlock(p, false);
                    level.sendParticles(ParticleTypes.SMOKE, p.getX() + 0.5D, p.getY() + 0.4D, p.getZ() + 0.5D,
                            3, 0.1D, 0.1D, 0.1D, 0.02D);
                } else if (!st.isAir()) {
                    String key = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
                    if (key.contains("glass") || key.contains("redstone_lamp")) {
                        level.destroyBlock(p, false);
                    }
                }
            }
        }
    }

    private static void spawnAmbientDebris(ServerLevel level, Vec3 center, double radius, int count) {
        upheavalBurst(level, center, radius, count, 0.72D, false);
    }

    private static void scorchSurface(ServerLevel level, Vec3 center, double radius,
                                      Block a, Block b, int patches) {
        RandomSource rng = level.random;
        int cy = (int) Math.floor(center.y);
        for (int i = 0; i < patches; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0D;
            double dist = sampleRingDist(rng, radius);
            int bx = (int) Math.floor(center.x + Math.cos(ang) * dist);
            int bz = (int) Math.floor(center.z + Math.sin(ang) * dist);
            if (!isLoadedAt(level, bx, cy, bz)) {
                continue;
            }
            int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
            if (Math.abs(topY - center.y) > 7.5D) {
                continue;
            }
            BlockPos pos = new BlockPos(bx, topY, bz);
            BlockState st = level.getBlockState(pos);
            if (isBreakableSurface(level, pos, st)) {
                level.setBlock(pos, (rng.nextBoolean() ? a : b).defaultBlockState(), 3);
                BlockPos above = pos.above();
                if (rng.nextFloat() < 0.45F && level.isLoaded(above) && level.getBlockState(above).isAir()) {
                    level.setBlock(above, Blocks.FIRE.defaultBlockState(), 3);
                }
            }
        }
    }

    private static void freezeAndSpike(ServerLevel level, Vec3 center, double radius, boolean burstShards) {
        RandomSource rng = level.random;
        int cy = (int) Math.floor(center.y);
        for (int i = 0; i < 18; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0D;
            double dist = rng.nextDouble() * radius;
            int bx = (int) Math.floor(center.x + Math.cos(ang) * dist);
            int bz = (int) Math.floor(center.z + Math.sin(ang) * dist);
            if (!isLoadedAt(level, bx, cy, bz)) {
                continue;
            }
            int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
            if (Math.abs(topY - center.y) > 7.0D) {
                continue;
            }
            BlockPos pos = new BlockPos(bx, topY, bz);
            BlockState st = level.getBlockState(pos);
            if (isBreakableSurface(level, pos, st)) {
                level.setBlock(pos, (rng.nextFloat() < 0.55F ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState(), 3);
            }
        }
        for (int s = 0; s < 5; s++) {
            BlockPos site = pickSafeMacroSite(level, center, 6.8D, Math.max(12.0D, radius * 1.15D), 3.6D);
            if (site == null) {
                continue;
            }
            int bx = site.getX();
            int bz = site.getZ();
            int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
            int h = 3 + rng.nextInt(3);
            for (int dy = 1; dy <= h; dy++) {
                BlockPos sp = new BlockPos(bx, topY + dy, bz);
                if (level.isLoaded(sp) && level.getBlockState(sp).isAir()) {
                    level.setBlock(sp, (dy >= h - 1 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState(), 3);
                }
            }
        }
        if (burstShards) {
            upheavalBurst(level, center, Math.max(6.0D, radius * 0.78D), 8, 1.05D, false);
        }
        level.sendParticles(ParticleTypes.SNOWFLAKE, center.x, center.y + 1.5D, center.z,
                38, radius * 0.55D, 1.2D, radius * 0.55D, 0.05D);
    }

    private static void carveTrench(ServerLevel level, Vec3 impactPos, Vec3 forward, int maxLaunch, boolean obsidianCrust) {
        upheavalBurst(level, impactPos, 7.5D, maxLaunch, 1.15D, false);
        if (obsidianCrust) {
            scorchSurface(level, impactPos, 6.5D, Blocks.CRYING_OBSIDIAN, Blocks.BLACKSTONE, 6);
        }
        level.sendParticles(ParticleTypes.LARGE_SMOKE, impactPos.x, impactPos.y + 0.8D, impactPos.z,
                22, 2.2D, 0.6D, 2.2D, 0.04D);
    }

    public static void tickLocomotionTrampleAndBreak(Mob kaiju, String id, int tickCount,
                                                     boolean heavyOrCharging, boolean forceUnstuck) {
        tickLocomotionTrampleAndBreak(kaiju, id, tickCount, heavyOrCharging, forceUnstuck, false);
    }

    /**
     * v10.0 Pre-Movement Bulldozer Obstacle Crushing & Trampling Engine:
     * - Executed BEFORE super.tick() (Entity.move) every single tick so blocking fences, trees, signs,
     *   waterlogged obstacles, and obsidian spikes are pulverized before collision or maxUpStep popping occurs.
     * - Preserves natural 1-block hillside terrain steps while obliterating clutter and 2+ block walls.
     */
    public static void tickLocomotionTrampleAndBreak(Mob kaiju, String id, int tickCount,
                                                     boolean heavyOrCharging, boolean forceUnstuck,
                                                     boolean tryingToMove) {
        if (!(kaiju.level() instanceof ServerLevel level) || kaiju.isNoAi() || !kaiju.isAlive()) {
            return;
        }
        Vec3 vel = kaiju.getDeltaMovement();
        double horizSpeedSq = vel.x * vel.x + vel.z * vel.z;
        boolean moving = horizSpeedSq > 0.0004D;
        boolean pivoting = Math.abs(Mth.wrapDegrees(kaiju.yBodyRot - kaiju.yBodyRotO)) > 0.40F;

        if ((moving || pivoting || heavyOrCharging || forceUnstuck) && tickCount % 6 == 0) {
            double footTopY = kaiju.getY() + Math.min(3.4D, Math.max(1.8D, kaiju.getBbHeight() * 0.35D));
            AABB footBox = new AABB(
                    kaiju.getBoundingBox().minX - 0.85D,
                    kaiju.getY() - 0.5D,
                    kaiju.getBoundingBox().minZ - 0.85D,
                    kaiju.getBoundingBox().maxX + 0.85D,
                    footTopY,
                    kaiju.getBoundingBox().maxZ + 0.85D);
            double atkAttr = kaiju.getAttributeValue(Attributes.ATTACK_DAMAGE);
            float trampleDmg = (float) Math.max(6.0D, atkAttr * (heavyOrCharging ? 0.50D : 0.28D));
            boolean hitAny = false;
            for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, footBox, e -> e != kaiju && e.isAlive())) {
                if (victim instanceof Player p && (p.isCreative() || p.isSpectator())) {
                    continue;
                }
                if (KaijuCombatSystem.areAllied(kaiju, victim)) {
                    continue;
                }
                if (KaijuCombatSystem.isKaiju(victim) && victim != kaiju.getTarget()) {
                    continue;
                }
                if (victim.invulnerableTime > 6) {
                    continue;
                }
                if (KaijuAcademyBridge.hurt(victim, kaiju.damageSources().mobAttack(kaiju), trampleDmg)) {
                    Vec3 away = victim.position().subtract(kaiju.position());
                    double len = Math.max(0.1D, away.horizontalDistance());
                    boolean victimIsKaiju = KaijuCombatSystem.isKaiju(victim);
                    double vKbRes = Mth.clamp(victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0D, 1.0D);
                    double push = (heavyOrCharging ? 1.15D : 0.72D) * (victimIsKaiju ? 0.32D : 1.0D) * (1.0D - vKbRes);
                    double vLift = victimIsKaiju ? 0.0D : 0.36D;
                    if (push > 1.0E-4D || vLift > 1.0E-4D) {
                        victim.push(away.x / len * push, vLift, away.z / len * push);
                    }
                    hitAny = true;
                }
            }
            if (hitAny || ((moving || pivoting) && kaiju.onGround() && tickCount % 18 == 0)) {
                level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        kaiju.getX(), kaiju.getY() + 0.3D, kaiju.getZ(),
                        hitAny ? 12 : 6, kaiju.getBbWidth() * 0.32D, 0.2D, kaiju.getBbWidth() * 0.32D, 0.02D);
                if (hitAny) {
                    level.playSound(null, kaiju.getX(), kaiju.getY(), kaiju.getZ(),
                            KaijuSounds.TRAMPLE_CRUSH.get(), SoundSource.HOSTILE, 2.2F, 0.94F + level.random.nextFloat() * 0.12F);
                }
            }
        }

        boolean wantsBreak = tryingToMove || moving || pivoting || heavyOrCharging || kaiju.horizontalCollision || forceUnstuck;
        if (!wantsBreak || !canModify(level) || !EventHooks.canEntityGrief(level, kaiju)) {
            return;
        }

        Vec3 fwd = moving
                ? new Vec3(vel.x, 0.0D, vel.z).normalize()
                : Vec3.directionFromRotation(0.0F, kaiju.yBodyRot).normalize();
        double fwdShift = (heavyOrCharging || forceUnstuck) ? 1.85D : 1.30D;
        double pad = forceUnstuck ? 1.45D : 0.80D;
        AABB sweep = kaiju.getBoundingBox().inflate(pad, 0.0D, pad)
                .expandTowards(fwd.x * fwdShift, 0.0D, fwd.z * fwdShift);
        int minX = Mth.floor(sweep.minX);
        int maxX = Mth.floor(sweep.maxX);
        int minZ = Mth.floor(sweep.minZ);
        int maxZ = Mth.floor(sweep.maxZ);
        int minY = Mth.floor(kaiju.getY() + 0.02D);
        int maxY = Mth.floor(kaiju.getY() + Math.min(kaiju.getBbHeight() + 0.6D, 15.0D));

        int cap = (heavyOrCharging || forceUnstuck) ? 160 : 96;
        int[] brokenRef = new int[]{0};
        boolean[] amethystRef = new boolean[]{false};
        RandomSource rng = level.random;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        // Pre-scan (x, minY + 1, z) BEFORE Pass 1 so Pass 2 knows which y == minY blocks are tree/spike/wall stumps
        boolean[][] pillarColumns = new boolean[Math.max(1, maxX - minX + 1)][Math.max(1, maxZ - minZ + 1)];
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                cursor.set(x, minY + 1, z);
                if (!level.isLoaded(cursor)) continue;
                BlockState up = level.getBlockState(cursor);
                if (!up.isAir() && (!up.getCollisionShape(level, cursor).isEmpty() || up.is(BlockTags.LEAVES))) {
                    pillarColumns[x - minX][z - minZ] = true;
                }
            }
        }

        // Pass 1: Clear leg/waist collision zone above maxUpStep (minY + 1 .. minY + 3) first so trees/walls never block
        int midTop = Math.min(maxY, minY + 3);
        for (int y = minY + 1; y <= midTop && brokenRef[0] < cap; y++) {
            crushLayer(level, kaiju, id, cursor, y, minY, minX, maxX, minZ, maxZ, pillarColumns, forceUnstuck, heavyOrCharging, cap, brokenRef, amethystRef, rng);
        }
        // Pass 2: Clear ground-level (y == minY) fences, walls, signs, waterlogged clutter, spire stumps & non-terrain obstacles
        if (brokenRef[0] < cap) {
            crushLayer(level, kaiju, id, cursor, minY, minY, minX, maxX, minZ, maxZ, pillarColumns, forceUnstuck, heavyOrCharging, cap, brokenRef, amethystRef, rng);
        }
        // Pass 3: Clear upper torso, head & forest canopy (minY + 4 .. maxY)
        for (int y = midTop + 1; y <= maxY && brokenRef[0] < cap; y++) {
            crushLayer(level, kaiju, id, cursor, y, minY, minX, maxX, minZ, maxZ, pillarColumns, forceUnstuck, heavyOrCharging, cap, brokenRef, amethystRef, rng);
        }

        if (amethystRef[0]) {
            KaijuCombatSystem.refreshNearbySpaceGodzillaShields(level, kaiju.position());
        }
        if (brokenRef[0] > 0 && tickCount % 6 == 0) {
            level.playSound(null, kaiju.getX(), kaiju.getY() + 2.0D, kaiju.getZ(),
                    KaijuSounds.BLOCK_COLLAPSE.get(), SoundSource.HOSTILE, 2.0F, 0.92F + rng.nextFloat() * 0.16F);
        }
    }

    private static boolean isBroadNaturalHillTerrace(ServerLevel level, int x, int y, int z, BlockState state) {
        if (!isNaturalGroundTerrain(state)) {
            return false;
        }
        int solidTerrainNeighbors = 0;
        BlockPos.MutableBlockPos nbPos = new BlockPos.MutableBlockPos();
        int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            nbPos.set(x + d[0], y, z + d[1]);
            if (!level.isLoaded(nbPos)) continue;
            BlockState nb = level.getBlockState(nbPos);
            if (isNaturalGroundTerrain(nb) && !nb.getCollisionShape(level, nbPos).isEmpty()) {
                solidTerrainNeighbors++;
            }
        }
        return solidTerrainNeighbors >= 3;
    }

    private static void crushLayer(ServerLevel level, Mob kaiju, String id, BlockPos.MutableBlockPos cursor,
                                   int y, int minY, int minX, int maxX, int minZ, int maxZ,
                                   boolean[][] pillarColumns,
                                   boolean forceUnstuck, boolean heavyOrCharging, int cap,
                                   int[] brokenRef, boolean[] amethystRef, RandomSource rng) {
        double footY = kaiju.getY();
        for (int x = minX; x <= maxX && brokenRef[0] < cap; x++) {
            for (int z = minZ; z <= maxZ && brokenRef[0] < cap; z++) {
                cursor.set(x, y, z);
                if (!level.isLoaded(cursor)) {
                    continue;
                }
                BlockState state = level.getBlockState(cursor);
                if (state.isAir()) {
                    continue;
                }
                float hardness = state.getDestroySpeed(level, cursor);
                if (hardness < 0.0F || hardness > 55.0F) {
                    continue;
                }

                var shape = state.getCollisionShape(level, cursor);
                boolean hasCollision = !shape.isEmpty();
                boolean hindranceNoCollision = state.is(Blocks.COBWEB) || state.is(Blocks.SWEET_BERRY_BUSH)
                        || state.is(Blocks.POWDER_SNOW) || (y > minY && state.is(BlockTags.LEAVES));
                // Pure liquids (water/lava source or flowing) and harmless grass/kelp with zero collision are left untouched
                if (!hasCollision && !hindranceNoCollision) {
                    continue;
                }

                double blockTopY = hasCollision
                        ? (y + shape.max(net.minecraft.core.Direction.Axis.Y))
                        : (y + 1.0D);
                // Never break the floor slab/block that the Kaiju is already standing on top of
                if (blockTopY <= footY + 0.08D) {
                    continue;
                }

                // Always protect block entities (chests, furnaces, beacons, beds, etc.) and key player building blocks.
                if (isProtectedPlayerBlock(state)) {
                    continue;
                }

                // At y == minY, only preserve broad natural 1-block hillside terraces (3+ terrain neighbors, NOT a pillar/tree/spike stump)
                boolean wasPillarStump = pillarColumns != null && pillarColumns[x - minX][z - minZ];
                if (y == minY && !forceUnstuck && !wasPillarStump && blockTopY <= footY + 1.12D
                        && isBroadNaturalHillTerrace(level, x, y, z, state)) {
                    continue;
                }

                boolean wasAmethyst = state.is(Blocks.AMETHYST_BLOCK) || state.is(Blocks.BUDDING_AMETHYST);
                boolean drop = rng.nextInt(9) == 0 && hardness >= 1.0F;
                if (level.destroyBlock(cursor, drop, kaiju)) {
                    brokenRef[0]++;
                    if (wasAmethyst) {
                        amethystRef[0] = true;
                    }
                    if (brokenRef[0] <= 10) {
                        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                                x + 0.5D, y + 0.5D, z + 0.5D, 3, 0.3D, 0.3D, 0.3D, 0.08D);
                    }
                }
            }
        }
    }

    private KaijuTerrainEffects() {}
}
