package cn.academy.port.story;

import cn.academy.port.AcademyNetwork;
import cn.academy.port.city.CityEspers;
import cn.academy.port.city.CityGoods;
import cn.academy.port.city.CityNpcContent;
import cn.academy.port.city.CityNpcEntity;
import cn.academy.port.highpower.HighPowerCombat;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * V2.0 Canon Toaru / Railgun Chronicle Encounter Spawner:
 * - Strict canon timeline (OT03 -> OT12 -> OT15 -> Calibrator -> Act2 D17/D21/D20 -> OT22 Fiamma -> NT09 Othinus -> NT13 High Priest);
 * - Uses native unified HighPowerLevel-aligned TitanProfiles & RosterBalance values (default 1.0x; only early novice acts down-scale gently);
 * - Proper `.withEntity(boss)` binding on domain commands so boss kills/interruption cleanly restore domains;
 * - Coin stacks split <=64 for MC 1.21.1 codec safety; unloaded/escaped enemies NEVER grant victory rewards.
 */
@EventBusSubscriber(modid = "academy")
public final class StoryWaveSpawner {
    private static final double LEASH_DIST_SQR = 56.0 * 56.0;
    private static final String DMG_MULT_TAG = "academy:story_dmg_mult";
    private static final String MAX_HIT_FRAC_TAG = "academy:story_max_hit_frac";
    private static final ResourceLocation HP_MOD_ID = ResourceLocation.fromNamespaceAndPath("academy", "story_hp_scale");

    private enum Kind { CITY_NPC, CALIBRATOR_BOSS, BIOHUM_NPC, TITAN_BOSS }

    private record EnemySpec(Kind kind, String idOrNameKey, String phaseId, CityEspers.Profile esper,
                             int level, CityNpcEntity.Look look, int gunVariant, String domainCmd,
                             double hpMult, double dmgMult, double maxHitFrac, boolean clearShield) {
        static EnemySpec npc(String nameKey, CityEspers.Profile esper, int level, CityNpcEntity.Look look, int gun) {
            return new EnemySpec(Kind.CITY_NPC, nameKey, "", esper, level, look, gun, "", 1.0, 1.0, 1.0, false);
        }
        static EnemySpec calibrator(String nameKey) {
            return new EnemySpec(Kind.CALIBRATOR_BOSS, nameKey, "", CityEspers.Profile.NONE, 5, CityNpcEntity.Look.GUARD, -1, "", 1.0, 1.0, 1.0, false);
        }
        static EnemySpec biohum(String charId, String phaseId) {
            return new EnemySpec(Kind.BIOHUM_NPC, charId, phaseId, CityEspers.Profile.NONE, 5, CityNpcEntity.Look.GUARD, -1,
                    "", 1.0, 1.0, 1.0, false);
        }
        static EnemySpec biohum(String charId, String phaseId, String domainCmd, double maxHitFrac) {
            return new EnemySpec(Kind.BIOHUM_NPC, charId, phaseId, CityEspers.Profile.NONE, 5, CityNpcEntity.Look.GUARD, -1,
                    domainCmd, 1.0, 1.0, maxHitFrac, false);
        }
        static EnemySpec biohumNovice(String charId, String phaseId, double hpMult, double dmgMult) {
            return new EnemySpec(Kind.BIOHUM_NPC, charId, phaseId, CityEspers.Profile.NONE, 5, CityNpcEntity.Look.GUARD, -1,
                    "", hpMult, dmgMult, 1.0, true);
        }
        static EnemySpec titan(String titanId, double maxHitFrac) {
            return new EnemySpec(Kind.TITAN_BOSS, titanId, "", CityEspers.Profile.NONE, 5, CityNpcEntity.Look.GUARD, -1, "",
                    1.0, 1.0, maxHitFrac, false);
        }
    }

    public static final class EncounterSession {
        public final UUID sessionId = UUID.randomUUID();
        public final UUID playerId;
        public final StoryTracker.Encounter encounter;
        public final StoryTracker.Stage stage;
        public final ResourceKey<Level> dimension;
        public final BlockPos anchor;
        public final List<List<EnemySpec>> waves;
        public final ServerBossEvent bossBar;
        public final Set<UUID> aliveEnemies = ConcurrentHashMap.newKeySet();
        public int waveIndex;
        public int waveTotal;
        public long nextWaveAtTick;
        public boolean warnedDistance;
        public Vec3 lastDeathPos;
        public boolean triggeredDomain;

        EncounterSession(ServerPlayer player, StoryTracker.Encounter encounter, BlockPos anchor, List<List<EnemySpec>> waves) {
            this.playerId = player.getUUID();
            this.encounter = encounter;
            this.stage = encounter.stage;
            this.dimension = player.serverLevel().dimension();
            this.anchor = anchor.immutable();
            this.waves = waves;
            this.lastDeathPos = Vec3.atBottomCenterOf(anchor);
            BossEvent.BossBarColor color = switch (encounter) {
                case CALIBRATOR -> BossEvent.BossBarColor.BLUE;
                case D17_MUGINO, STUDENT, PROTOCOL, ALEISTER -> BossEvent.BossBarColor.YELLOW;
                case D21_TITAN -> BossEvent.BossBarColor.RED;
                case MAGIC_GODS -> BossEvent.BossBarColor.PURPLE;
                default -> BossEvent.BossBarColor.BLUE;
            };
            this.bossBar = new ServerBossEvent(encounter.title(), color, BossEvent.BossBarOverlay.PROGRESS);
            this.bossBar.addPlayer(player);
        }

        void updateBar() {
            int remaining = aliveEnemies.size();
            float progress = waveTotal <= 0 ? 0f : Math.max(0f, Math.min(1f, (float) remaining / (float) waveTotal));
            bossBar.setProgress(progress);
            bossBar.setName(Component.translatable("academy.story.bossbar.wave",
                    encounter.title(), waveIndex + 1, waves.size(), remaining));
        }
    }

    private static final Map<UUID, EncounterSession> SESSIONS_BY_PLAYER = new ConcurrentHashMap<>();
    private static final Map<UUID, EncounterSession> SESSIONS_BY_ENEMY = new ConcurrentHashMap<>();

    private StoryWaveSpawner() {}

    public static EncounterSession activeSession(ServerPlayer player) {
        return player == null ? null : SESSIONS_BY_PLAYER.get(player.getUUID());
    }

    public static boolean startEncounter(ServerPlayer player, StoryTracker.Stage stage, BlockPos anchor) {
        return startEncounter(player, StoryTracker.Encounter.defaultForStage(stage), anchor);
    }

    public static boolean startEncounter(ServerPlayer player, StoryTracker.Encounter encounter, BlockPos anchor) {
        if (player == null || encounter == null || anchor == null || !player.isAlive() || player.isRemoved()
                || player.isSpectator()) return false;
        abortPlayer(player, true);

        List<List<EnemySpec>> waves = buildWaves(encounter);
        EncounterSession session = new EncounterSession(player, encounter, anchor, waves);
        SESSIONS_BY_PLAYER.put(player.getUUID(), session);
        StoryEncounterContext.registerEncounter(player.getUUID(), session.sessionId, List.of());

        if (!spawnWave(player.serverLevel(), player, session, 0)) {
            cleanupSession(player.serverLevel().getServer(), session, true);
            player.sendSystemMessage(Component.translatable("academy.story.encounter.no_space")
                    .withStyle(ChatFormatting.RED));
            return false;
        }
        sendBanner(player, encounter.title().getString(), encounter.rewardSummary().getString(), bannerColor(encounter));
        player.sendSystemMessage(Component.translatable("academy.story.encounter.started", encounter.title())
                .withStyle(ChatFormatting.AQUA));
        return true;
    }

    private static int bannerColor(StoryTracker.Encounter enc) {
        return switch (enc) {
            case MAGIC_GODS -> 0xFFD466;
            case D21_TITAN -> 0xFF3844;
            case D17_MUGINO, STUDENT, PROTOCOL, ALEISTER -> 0xFF9E2C;
            default -> 0x2CE6FF;
        };
    }

    public static void sendBanner(ServerPlayer player, String title, String subtitle, int rgb) {
        if (player == null || player.connection == null) return;
        CompoundTag tag = new CompoundTag();
        tag.putString("kind", "story_banner");
        tag.putString("title", title);
        tag.putString("subtitle", subtitle);
        tag.putInt("rgb", rgb & 0xFFFFFF);
        PacketDistributor.sendToPlayer(player, new AcademyNetwork.ClientData(tag));
    }

    /** Canon Toaru / Railgun wave table on the unified HighPowerLevel scale (1.0x native from STUDENT onward). */
    private static List<List<EnemySpec>> buildWaves(StoryTracker.Encounter enc) {
        return switch (enc) {
            // Act 1 - 0 [Lv.1]: Touma/Index opening + Stiyl rune skirmish probe (gentle novice tuning)
            case PROLOGUE -> List.of(
                    List.of(
                            EnemySpec.npc("academy.story.enemy.rogue_drone", CityEspers.Profile.NONE, 1, CityNpcEntity.Look.GUARD, 0),
                            EnemySpec.biohumNovice("stiyl", "ot07", 0.25, 0.20)
                    )
            );
            // Act 1 - 1 [Lv.2]: Sisters Arc - Darkside patrol -> Accelerator (ot03_preinjury novice tuning)
            case BROADCAST -> List.of(
                    List.of(
                            EnemySpec.npc("academy.story.enemy.darkside_patrol", CityEspers.Profile.NONE, 1, CityNpcEntity.Look.GUARD, 0),
                            EnemySpec.npc("academy.story.enemy.darkside_patrol", CityEspers.Profile.NONE, 2, CityNpcEntity.Look.GUARD, 1),
                            EnemySpec.npc("academy.story.enemy.darkside_patrol", CityEspers.Profile.NONE, 2, CityNpcEntity.Look.GUARD, 1)
                    ),
                    List.of(
                            EnemySpec.biohumNovice("accelerator", "ot03_preinjury", 0.20, 0.15)
                    )
            );
            // Act 1 - 2 [Lv.3]: Hound Dogs - Amata Kihara (native 1.0x)
            case STUDENT -> List.of(
                    List.of(
                            EnemySpec.npc("academy.story.enemy.hound_rifleman", CityEspers.Profile.NONE, 2, CityNpcEntity.Look.GUARD, 2),
                            EnemySpec.npc("academy.story.enemy.hound_rifleman", CityEspers.Profile.NONE, 2, CityNpcEntity.Look.GUARD, 2),
                            EnemySpec.npc("academy.story.enemy.hound_marksman", CityEspers.Profile.NONE, 2, CityNpcEntity.Look.GUARD, 3)
                    ),
                    List.of(
                            EnemySpec.biohum("kihara_amata", "ot12_hound_dog")
                    )
            );
            // Act 1 - 3 [Lv.3]: Darkside War - Kakine Teitoku (native 1.0x)
            case PROTOCOL -> List.of(
                    List.of(
                            EnemySpec.npc("academy.story.enemy.protocol_gunner", CityEspers.Profile.MELT, 3, CityNpcEntity.Look.ESPER_LAB, -1),
                            EnemySpec.npc("academy.story.enemy.protocol_controller", CityEspers.Profile.MENTAL, 3, CityNpcEntity.Look.ESPER_ART, -1),
                            EnemySpec.npc("academy.story.enemy.hound_rifleman", CityEspers.Profile.NONE, 3, CityNpcEntity.Look.GUARD, 2)
                    ),
                    List.of(
                            EnemySpec.biohum("kakine", "ot15_human")
                    )
            );
            // Act 1 - 4 [Lv.3]: Urban Calibrator Finale
            case CALIBRATOR -> List.of(
                    List.of(
                            EnemySpec.calibrator("academy.urban.npc.calibrator"),
                            EnemySpec.npc("academy.story.enemy.calibrator_escort", CityEspers.Profile.ELECTRO, 3, CityNpcEntity.Look.ESPER_LAB, -1),
                            EnemySpec.npc("academy.story.enemy.calibrator_escort", CityEspers.Profile.VECTOR, 3, CityNpcEntity.Look.ESPER_LAB, -1)
                    )
            );
            // Act 2 - D17 [Lv.4]: ITEM Breakup - Mugino Shizuri (native 1.0x, 22% hit cap)
            case D17_MUGINO -> List.of(
                    List.of(
                            EnemySpec.npc("academy.story.enemy.hound_rifleman", CityEspers.Profile.NONE, 3, CityNpcEntity.Look.GUARD, 2),
                            EnemySpec.npc("academy.story.enemy.hound_marksman", CityEspers.Profile.NONE, 3, CityNpcEntity.Look.GUARD, 3),
                            EnemySpec.biohum("mugino", "ot15_preinjury", "", 0.22)
                    )
            );
            // Act 2 - D21 [Lv.5 Apocrypha]: Lava Rex (native 1.0x unified TitanProfiles = ~10,080 HP, 15% hit cap)
            case D21_TITAN -> List.of(
                    List.of(
                            EnemySpec.titan("lava_rex", 0.15)
                    )
            );
            // Act 2 - D20 [Lv.5]: Daihasei Pure-Science Gauntlet (native 1.0x: Kuroko -> Misaki -> Mikoto -> Accelerator)
            case D20_TOURNAMENT -> List.of(
                    List.of(EnemySpec.biohum("kuroko", "ot08")),
                    List.of(EnemySpec.biohum("misaki", "nt11")),
                    List.of(EnemySpec.biohum("mikoto", "ot03")),
                    List.of(EnemySpec.biohum("accelerator", "ot03_preinjury", "", 0.20))
            );
            // Act 3 - 6 [EX Lv.5+]: Aleister Crowley (native 1.0x, 12% hit cap)
            case ALEISTER -> List.of(
                    List.of(
                            EnemySpec.biohum("aleister", "nt18_outside", "", 0.12),
                            EnemySpec.npc("academy.story.enemy.protocol_vanguard", CityEspers.Profile.VECTOR, 4, CityNpcEntity.Look.ESPER_FIELD, -1)
                    )
            );
            // Act 3 - 7 [EX Lv.5+]: STRICT CANON ORDER: OT22 Fiamma -> NT09 Othinus -> NT13 High Priest (native 1.0x)
            case MAGIC_GODS -> List.of(
                    List.of(EnemySpec.biohum("fiamma", "ot22_holy_right", "", 0.15)),
                    List.of(EnemySpec.biohum("othinus", "nt09_magic_god", "biohum domain othinus", 0.12)),
                    List.of(EnemySpec.biohum("high_priest", "nt13_magic_god", "biohum domain priest", 0.12))
            );
        };
    }

    private static void restoreDomains(ServerLevel level) {
        if (level == null || level.getServer() == null) return;
        try {
            var src = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
            level.getServer().getCommands().performPrefixedCommand(src, "biohum domain restore");
            level.getServer().getCommands().performPrefixedCommand(src, "biohum othinus restore");
        } catch (RuntimeException ignored) {
            // Safe fallback if commands unavailable.
        }
    }

    private static boolean spawnWave(ServerLevel level, ServerPlayer player, EncounterSession session, int index) {
        if (index < 0 || index >= session.waves.size()) return false;
        if (session.triggeredDomain) {
            restoreDomains(level);
            session.triggeredDomain = false;
        }
        session.waveIndex = index;
        List<EnemySpec> specs = session.waves.get(index);
        session.waveTotal = specs.size();
        session.aliveEnemies.clear();

        Vec3 look = player.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1e-4) look = new Vec3(0, 0, 1);
        else look = look.normalize();

        int spawnedCount = 0;
        for (int i = 0; i < specs.size(); i++) {
            EnemySpec spec = specs.get(i);
            double distOffset = spec.kind() == Kind.TITAN_BOSS ? 26.0 : (spec.kind() == Kind.CALIBRATOR_BOSS ? 12.0 : 9.0);
            Vec3 pos = findSafeSpawnPos(level, session.anchor, player.position(), look, i, specs.size(), distOffset);
            if (pos == null) continue;
            LivingEntity entity = createEnemy(level, player, session, spec, pos);
            if (entity == null) continue;
            if (level.addFreshEntity(entity)) {
                session.aliveEnemies.add(entity.getUUID());
                SESSIONS_BY_ENEMY.put(entity.getUUID(), session);
                StoryEncounterContext.addEnemy(session.sessionId, entity.getUUID());
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + 1.0, pos.z, 20, 0.5, 0.85, 0.5, 0.05);
                if (!spec.domainCmd().isEmpty()) {
                    session.triggeredDomain = true;
                    try {
                        // Bind real boss entity as casterId (.withEntity(entity)) to prevent duplicate overlapping domains!
                        var src = level.getServer().createCommandSourceStack()
                                .withLevel(level)
                                .withPosition(pos)
                                .withEntity(entity)
                                .withPermission(4)
                                .withSuppressedOutput();
                        level.getServer().getCommands().performPrefixedCommand(src, spec.domainCmd());
                    } catch (RuntimeException ignored) {
                        // Safe fallback if domain command unavailable.
                    }
                }
                spawnedCount++;
            }
        }
        if (spawnedCount == 0) return false;
        session.waveTotal = spawnedCount;
        session.updateBar();
        level.playSound(null, session.anchor.getX() + 0.5, session.anchor.getY() + 1.0, session.anchor.getZ() + 0.5,
                SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 0.9f, 1.25f);
        return true;
    }

    private static LivingEntity createEnemy(ServerLevel level, ServerPlayer player, EncounterSession session,
                                            EnemySpec spec, Vec3 pos) {
        return switch (spec.kind()) {
            case CALIBRATOR_BOSS -> {
                UrbanCalibrator.Boss boss = UrbanCalibrator.BOSS.get().create(level);
                if (boss == null) yield null;
                boss.moveTo(pos.x, pos.y, pos.z, player.getYRot() + 180f, 0f);
                boss.setCustomName(Component.translatable(spec.idOrNameKey()));
                boss.setCustomNameVisible(false);
                HighPowerCombat.enroll(boss, 5);
                boss.setTarget(player);
                markStoryEnemy(boss, session, player, spec);
                yield boss;
            }
            case BIOHUM_NPC -> {
                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE
                        .getOptional(ResourceLocation.fromNamespaceAndPath("acabiohum", spec.idOrNameKey()))
                        .orElse(null);
                if (type == null || !(type.create(level) instanceof Mob mob)) {
                    yield createFallbackCityNpc(level, player, session, spec, pos);
                }
                if (!spec.phaseId().isEmpty()) {
                    CompoundTag nbt = new CompoundTag();
                    mob.saveWithoutId(nbt);
                    nbt.putString("PhaseId", spec.phaseId());
                    nbt.putInt("BioMode", 2);
                    if (spec.clearShield()) nbt.putFloat("BioShield", 0.0f);
                    mob.load(nbt);
                }
                applyHpScaling(mob, spec.hpMult());
                mob.moveTo(pos.x, pos.y, pos.z, player.getYRot() + 180f, 0f);
                mob.setPersistenceRequired();
                mob.setCustomNameVisible(false);
                if (!player.isCreative() && !player.isSpectator()) mob.setTarget(player);
                markStoryEnemy(mob, session, player, spec);
                yield mob;
            }
            case TITAN_BOSS -> {
                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE
                        .getOptional(ResourceLocation.fromNamespaceAndPath("academy", spec.idOrNameKey()))
                        .orElse(null);
                if (type == null || !(type.create(level) instanceof Mob mob)) {
                    yield createFallbackCityNpc(level, player, session, spec, pos);
                }
                applyHpScaling(mob, spec.hpMult());
                mob.moveTo(pos.x, pos.y, pos.z, player.getYRot() + 180f, 0f);
                mob.setPersistenceRequired();
                if (!player.isCreative() && !player.isSpectator()) mob.setTarget(player);
                markStoryEnemy(mob, session, player, spec);
                yield mob;
            }
            case CITY_NPC -> {
                CityNpcEntity npc = CityNpcContent.NPC.get().create(level);
                if (npc == null) yield null;
                npc.moveTo(pos.x, pos.y, pos.z, player.getYRot() + 180f, 0f);
                npc.prepareStoryEnemy(player, spec.esper(), spec.level(), spec.look(), spec.gunVariant(),
                        Component.translatable(spec.idOrNameKey()));
                npc.setCustomNameVisible(false);
                markStoryEnemy(npc, session, player, spec);
                yield npc;
            }
        };
    }

    private static LivingEntity createFallbackCityNpc(ServerLevel level, ServerPlayer player, EncounterSession session,
                                                      EnemySpec spec, Vec3 pos) {
        CityNpcEntity npc = CityNpcContent.NPC.get().create(level);
        if (npc == null) return null;
        npc.moveTo(pos.x, pos.y, pos.z, player.getYRot() + 180f, 0f);
        npc.prepareStoryEnemy(player, CityEspers.Profile.ELECTRO, 4, CityNpcEntity.Look.ESPER_FIELD, -1,
                Component.literal(spec.idOrNameKey()));
        npc.setCustomNameVisible(false);
        markStoryEnemy(npc, session, player, spec);
        return npc;
    }

    private static void applyHpScaling(Mob mob, double hpMult) {
        if (Math.abs(hpMult - 1.0) > 1e-4) {
            var attr = mob.getAttribute(Attributes.MAX_HEALTH);
            if (attr != null) {
                attr.removeModifier(HP_MOD_ID);
                attr.addPermanentModifier(new AttributeModifier(
                        HP_MOD_ID, hpMult - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        mob.setHealth(mob.getMaxHealth());
    }

    private static void markStoryEnemy(LivingEntity entity, EncounterSession session, ServerPlayer owner, EnemySpec spec) {
        var pd = entity.getPersistentData();
        pd.putBoolean(StoryEncounterContext.STORY_ENEMY_TAG, true);
        pd.putUUID(StoryEncounterContext.STORY_SESSION_TAG, session.sessionId);
        pd.putUUID(StoryEncounterContext.STORY_OWNER_TAG, owner.getUUID());
        if (Math.abs(spec.dmgMult() - 1.0) > 1e-4) pd.putDouble(DMG_MULT_TAG, spec.dmgMult());
        if (spec.maxHitFrac() < 0.999) pd.putDouble(MAX_HIT_FRAC_TAG, spec.maxHitFrac());
    }

    /** Difficulty curve enforcement: scales outgoing story boss damage & caps per-hit burst on bosses. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onStoryIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        float amount = event.getAmount();
        if (!Float.isFinite(amount) || amount <= 0f) return;

        // 1. Outgoing damage from a calibrated story boss
        Entity attacker = event.getSource().getEntity();
        if (attacker != null && attacker.getPersistentData().contains(DMG_MULT_TAG)) {
            double mul = attacker.getPersistentData().getDouble(DMG_MULT_TAG);
            if (Double.isFinite(mul) && mul > 0.0 && mul < 10.0) {
                event.setAmount(Math.max(1.0f, (float) (amount * mul)));
            }
        }

        // 2. Per-hit damage cap on high-tier story bosses (prevents mech/relic one-shots)
        LivingEntity victim = event.getEntity();
        if (victim != null && victim.getPersistentData().contains(MAX_HIT_FRAC_TAG)) {
            double frac = victim.getPersistentData().getDouble(MAX_HIT_FRAC_TAG);
            if (Double.isFinite(frac) && frac > 0.0 && frac < 1.0) {
                float cap = Math.max(1.0f, (float) (victim.getMaxHealth() * frac));
                if (event.getAmount() > cap) {
                    event.setAmount(cap);
                }
            }
        }
    }

    private static Vec3 findSafeSpawnPos(ServerLevel level, BlockPos anchor, Vec3 playerPos, Vec3 forward,
                                         int ordinal, int total, double preferredDist) {
        Vec3 side = new Vec3(-forward.z, 0, forward.x);
        double spread = (ordinal - (total - 1) * 0.5) * 4.5;
        for (double dist : new double[]{preferredDist, preferredDist + 3.0, Math.max(5.5, preferredDist - 2.5), preferredDist + 6.0}) {
            Vec3 candidate = playerPos.add(forward.scale(dist)).add(side.scale(spread));
            Vec3 safe = snapToSafeGround(level, BlockPos.containing(candidate));
            if (safe != null) return safe;
        }
        for (int radius : new int[]{5, 8, 11, 14, 4}) {
            for (int step = 0; step < 12; step++) {
                double angle = ((step + ordinal * 4) % 12) * (Math.PI / 6.0);
                BlockPos probe = anchor.offset((int) Math.round(Math.cos(angle) * radius), 0,
                        (int) Math.round(Math.sin(angle) * radius));
                Vec3 safe = snapToSafeGround(level, probe);
                if (safe != null) return safe;
            }
        }
        return snapToSafeGround(level, anchor.above());
    }

    private static Vec3 snapToSafeGround(ServerLevel level, BlockPos base) {
        if (!level.hasChunkAt(base) || !level.getWorldBorder().isWithinBounds(base)) return null;
        for (int dy = 4; dy >= -5; dy--) {
            BlockPos feet = base.offset(0, dy, 0);
            BlockPos below = feet.below();
            if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) continue;
            if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) continue;
            if (!level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) continue;
            if (!level.getBlockState(feet.above(2)).getCollisionShape(level, feet.above(2)).isEmpty()) continue;
            if (!level.getFluidState(feet).isEmpty()) continue;
            return new Vec3(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
        }
        return null;
    }

    private static void addCoinStacks(List<ItemStack> drops, int total) {
        int remaining = Math.max(0, total);
        int maxStack = Math.max(1, Math.min(64, CityGoods.CITY_COIN.get().getDefaultMaxStackSize()));
        while (remaining > 0) {
            int take = Math.min(remaining, maxStack);
            drops.add(new ItemStack(CityGoods.CITY_COIN.get(), take));
            remaining -= take;
        }
    }

    private static List<ItemStack> buildRewards(ServerPlayer player, StoryTracker.Encounter enc) {
        List<ItemStack> drops = new ArrayList<>();
        switch (enc) {
            case PROLOGUE -> {
                if (CityStoryItems.highestStudentIdLevel(player) < 1) {
                    drops.add(CityStoryItems.createStudentId(1));
                }
                drops.add(new ItemStack(CityStoryItems.AIM_BOOST_CHIP.get(), 1));
                drops.add(new ItemStack(Items.COOKED_BEEF, 3));
            }
            case BROADCAST -> {
                drops.add(new ItemStack(CityStoryItems.PULSE_TRACKER.get(), 1));
                drops.add(new ItemStack(CityStoryItems.AIM_BOOST_CHIP.get(), 2));
                addCoinStacks(drops, 20);
            }
            case STUDENT -> {
                drops.add(new ItemStack(CityStoryItems.HOUND_SUPPLY_CASE.get(), 1));
                if (!CityStoryItems.upgradeStudentIdInInventory(player, 2)) {
                    drops.add(CityStoryItems.createStudentId(2));
                }
            }
            case PROTOCOL -> {
                drops.add(new ItemStack(CityStoryItems.AIM_BOOST_CHIP.get(), 3));
                addCoinStacks(drops, 40);
            }
            case CALIBRATOR -> {
                drops.add(new ItemStack(CityStoryItems.CALIBRATOR_CORE.get(), 1));
                if (!CityStoryItems.upgradeStudentIdInInventory(player, 3)) {
                    drops.add(CityStoryItems.createStudentId(3));
                }
                addCoinStacks(drops, 80);
            }
            case D17_MUGINO -> {
                drops.add(new ItemStack(CityStoryItems.MECH_DROP_BEACON.get(), 1));
                drops.add(new ItemStack(CityStoryItems.AIM_BOOST_CHIP.get(), 2));
                addCoinStacks(drops, 120);
            }
            case D21_TITAN -> {
                drops.add(new ItemStack(CityStoryItems.TITAN_CORE.get(), 1));
                if (!CityStoryItems.upgradeStudentIdInInventory(player, 4)) {
                    drops.add(CityStoryItems.createStudentId(4));
                }
                addCoinStacks(drops, 150);
            }
            case D20_TOURNAMENT -> {
                drops.add(new ItemStack(CityStoryItems.AIM_BOOST_CHIP.get(), 4));
                if (!CityStoryItems.upgradeStudentIdInInventory(player, 5)) {
                    drops.add(CityStoryItems.createStudentId(5));
                }
                addCoinStacks(drops, 200);
            }
            case ALEISTER -> {
                drops.add(new ItemStack(CityStoryItems.ALEISTER_PHASE_KEY.get(), 1));
                addCoinStacks(drops, 250);
            }
            case MAGIC_GODS -> {
                drops.add(new ItemStack(CityStoryItems.MAGIC_GOD_CREST.get(), 1));
                addCoinStacks(drops, 500);
            }
        }
        return drops;
    }

    public static void abortPlayer(ServerPlayer player, boolean discardEnemies) {
        if (player == null) return;
        EncounterSession session = SESSIONS_BY_PLAYER.get(player.getUUID());
        if (session != null) cleanupSession(player.serverLevel().getServer(), session, discardEnemies);
    }

    private static void cleanupSession(MinecraftServer server, EncounterSession session, boolean discardEnemies) {
        if (session == null) return;
        SESSIONS_BY_PLAYER.remove(session.playerId, session);
        session.bossBar.removeAllPlayers();
        ServerLevel level = server == null ? null : server.getLevel(session.dimension);
        for (UUID enemyId : List.copyOf(session.aliveEnemies)) {
            SESSIONS_BY_ENEMY.remove(enemyId, session);
            if (discardEnemies && level != null) {
                Entity e = level.getEntity(enemyId);
                if (e != null && !e.isRemoved()) e.discard();
            }
        }
        session.aliveEnemies.clear();
        if (session.triggeredDomain && level != null) {
            restoreDomains(level);
            session.triggeredDomain = false;
        }
        StoryEncounterContext.endEncounter(session.playerId, session.sessionId);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEnemyDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) return;
        if (entity.getRemovalReason() != null && entity.getRemovalReason() != Entity.RemovalReason.KILLED) {
            return;
        }
        EncounterSession session = SESSIONS_BY_ENEMY.remove(entity.getUUID());
        if (session == null) return;
        session.aliveEnemies.remove(entity.getUUID());
        StoryEncounterContext.removeEnemy(session.sessionId, entity.getUUID());
        session.lastDeathPos = entity.position();
        session.updateBar();

        if (!session.aliveEnemies.isEmpty()) return;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(session.playerId);
        if (player == null || !player.isAlive() || player.serverLevel() != level) {
            cleanupSession(level.getServer(), session, true);
            return;
        }
        int nextWave = session.waveIndex + 1;
        if (nextWave < session.waves.size()) {
            boolean breather = session.encounter == StoryTracker.Encounter.D20_TOURNAMENT
                    || session.encounter == StoryTracker.Encounter.MAGIC_GODS;
            if (breather) {
                // 5s breather + 35% HP/shield restore + overload clear between multi-boss gauntlet waves
                session.nextWaveAtTick = level.getGameTime() + 100L;
                player.heal(player.getMaxHealth() * 0.35f);
                if (HighPowerCombat.enabled(player)) {
                    HighPowerCombat.rechargeShieldFraction(player, new java.math.BigDecimal("0.35"));
                }
                var progress = cn.academy.port.AbilityStorage.get(player);
                if (progress != null) {
                    progress.overload = 0.0;
                    progress.overloadFine = true;
                    cn.academy.port.AbilityStorage.save(player);
                    AcademyNetwork.sync(player);
                }
                player.sendSystemMessage(Component.translatable("academy.story.encounter.wave_breather",
                        nextWave + 1, session.waves.size()).withStyle(ChatFormatting.GREEN));
                return;
            }
            player.sendSystemMessage(Component.translatable("academy.story.encounter.next_wave",
                    nextWave + 1, session.waves.size()).withStyle(ChatFormatting.YELLOW));
            if (!spawnWave(level, player, session, nextWave)) {
                cleanupSession(level.getServer(), session, true);
            }
            return;
        }
        Vec3 dropPos = session.lastDeathPos;
        cleanupSession(level.getServer(), session, false);
        List<ItemStack> rewards = buildRewards(player, session.encounter);
        StoryLootDropper.dropGuaranteed(level, dropPos, player, rewards);
        sendBanner(player,
                Component.translatable("academy.story.banner.cleared", session.encounter.title()).getString(),
                session.encounter.rewardSummary().getString(),
                0x4CE08A);
        StoryTracker.completeEncounter(player, session.encounter);
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer sp) {
            EncounterSession session = SESSIONS_BY_PLAYER.get(sp.getUUID());
            if (session != null) {
                cleanupSession(sp.serverLevel().getServer(), session, true);
                sp.sendSystemMessage(Component.translatable("academy.story.encounter.retry_hint")
                        .withStyle(ChatFormatting.YELLOW));
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) abortPlayer(sp, true);
    }

    @SubscribeEvent
    public static void onPlayerDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) abortPlayer(sp, true);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 != 0 || SESSIONS_BY_PLAYER.isEmpty()) return;
        for (EncounterSession session : List.copyOf(SESSIONS_BY_PLAYER.values())) {
            ServerLevel level = server.getLevel(session.dimension);
            ServerPlayer player = server.getPlayerList().getPlayer(session.playerId);
            if (level == null || player == null || !player.isAlive() || player.serverLevel() != level) {
                cleanupSession(server, session, true);
                continue;
            }
            Vec3 anchorCenter = Vec3.atBottomCenterOf(session.anchor);
            boolean isTitan = session.encounter == StoryTracker.Encounter.D21_TITAN;
            double abortDist = isTitan ? 120.0 : 72.0;
            double abortDistSqr = abortDist * abortDist;
            double warnDist = abortDist - 16.0;
            double distSqr = player.position().distanceToSqr(anchorCenter);
            double leashDistSqr = isTitan ? (96.0 * 96.0) : LEASH_DIST_SQR;
            if (distSqr > abortDistSqr) {
                cleanupSession(server, session, true);
                player.sendSystemMessage(Component.translatable("academy.story.encounter.aborted_distance")
                        .withStyle(ChatFormatting.YELLOW));
                continue;
            }
            if (distSqr > warnDist * warnDist && !session.warnedDistance) {
                session.warnedDistance = true;
                player.displayClientMessage(Component.translatable("academy.story.encounter.distance_warn"), true);
            } else if (distSqr < (warnDist - 4.0) * (warnDist - 4.0)) {
                session.warnedDistance = false;
            }
            // Pending multi-boss breather countdown before spawning next wave
            if (session.nextWaveAtTick > 0L) {
                if (level.getGameTime() >= session.nextWaveAtTick) {
                    session.nextWaveAtTick = 0L;
                    int nextWave = session.waveIndex + 1;
                    player.sendSystemMessage(Component.translatable("academy.story.encounter.next_wave",
                            nextWave + 1, session.waves.size()).withStyle(ChatFormatting.YELLOW));
                    if (!spawnWave(level, player, session, nextWave)) {
                        cleanupSession(server, session, true);
                    }
                }
                continue;
            }
            boolean hasUnloaded = false;
            Iterator<UUID> it = session.aliveEnemies.iterator();
            while (it.hasNext()) {
                UUID id = it.next();
                Entity e = level.getEntity(id);
                if (e == null) {
                    hasUnloaded = true;
                    continue;
                }
                if (!(e instanceof LivingEntity living) || living.isRemoved()) {
                    if (e.getRemovalReason() == Entity.RemovalReason.KILLED) {
                        it.remove();
                        SESSIONS_BY_ENEMY.remove(id, session);
                        StoryEncounterContext.removeEnemy(session.sessionId, id);
                    } else {
                        hasUnloaded = true;
                    }
                    continue;
                }
                if (!living.isAlive()) {
                    it.remove();
                    SESSIONS_BY_ENEMY.remove(id, session);
                    StoryEncounterContext.removeEnemy(session.sessionId, id);
                    continue;
                }
                if (living.isInWall() || living.position().distanceToSqr(anchorCenter) > leashDistSqr) {
                    Vec3 safe = snapToSafeGround(level, session.anchor);
                    if (safe != null) living.teleportTo(safe.x, safe.y, safe.z);
                }
            }
            session.updateBar();
            if (session.aliveEnemies.isEmpty() && !hasUnloaded) {
                cleanupSession(server, session, true);
                player.sendSystemMessage(Component.translatable("academy.story.encounter.retry_hint")
                        .withStyle(ChatFormatting.YELLOW));
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SESSIONS_BY_PLAYER.clear();
        SESSIONS_BY_ENEMY.clear();
    }

    /** Exposed for unit/GameTest verification of exact canon encounter roster ordering & scaling. */
    public static List<String> waveEnemyIds(StoryTracker.Encounter encounter) {
        List<String> out = new ArrayList<>();
        for (List<EnemySpec> wave : buildWaves(encounter)) {
            for (EnemySpec spec : wave) out.add(spec.idOrNameKey());
        }
        return out;
    }
}
