package dev.lenovo.godzilla.effect;

import dev.lenovo.godzilla.entity.KaijuCombatSystem;
import java.util.List;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Custom environmental feedback & cross-kaiju counter MobEffects driven by Godzilla and the 15 kaiju.
 * Applies species-specific elemental counters to rival Kaiju as well as golems, mobs, and players.
 */
public final class KaijuMobEffect extends MobEffect {

    public enum EffectKind {
        RADIATION_SICKNESS,
        SPORE_INTERFERENCE,
        EMP_DISRUPTION,
        ABSOLUTE_FROSTBITE,
        GRAVITY_ANOMALY,
        MICRO_OXYGEN_DECAY,
        ACID_SMOG,
        TITAN_BLESSING,
        NUCLEAR_OVERLOAD,
        APEX_AWAKENING,
        HABITAT_RESONANCE,
        LACERATION_BLEED
    }

    private final EffectKind kind;

    public KaijuMobEffect(MobEffectCategory category, int color, EffectKind kind) {
        super(category, color);
        this.kind = kind;
    }

    public EffectKind kind() {
        return this.kind;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return switch (this.kind) {
            case RADIATION_SICKNESS, SPORE_INTERFERENCE, EMP_DISRUPTION -> duration % 40 == 0;
            case ABSOLUTE_FROSTBITE, MICRO_OXYGEN_DECAY, TITAN_BLESSING, LACERATION_BLEED -> duration % 20 == 0;
            case GRAVITY_ANOMALY -> duration % 15 == 0;
            case ACID_SMOG -> duration % 35 == 0;
            case NUCLEAR_OVERLOAD, APEX_AWAKENING, HABITAT_RESONANCE -> duration % 30 == 0;
        };
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return true;
        }
        int amp = Math.max(0, amplifier);

        // Route Kaiju targets through species-selective elemental counter & immunity rules!
        if (KaijuCombatSystem.isKaiju(entity)) {
            KaijuCombatSystem.applyCrossKaijuStatusTick(level, entity, this.kind, amp);
            return true;
        }

        boolean exemptPlayer = entity instanceof Player p && (p.isCreative() || p.isSpectator());
        MobEffectInstance inst = entity.getEffect(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(this));
        int dur = inst != null ? inst.getDuration() : 0;

        switch (this.kind) {
            case RADIATION_SICKNESS -> {
                if (!exemptPlayer) {
                    entity.hurt(level.damageSources().magic(), 1.0F + amp * 0.5F);
                    if (entity instanceof Player p) {
                        p.causeFoodExhaustion(0.6F);
                    }
                }
                if (entity.getRandom().nextFloat() < 0.18F) {
                    AABB box = entity.getBoundingBox().inflate(10.0D);
                    for (Creeper creeper : level.getEntitiesOfClass(Creeper.class, box, c -> c.isAlive() && !c.isPowered())) {
                        CompoundTag tag = new CompoundTag();
                        creeper.addAdditionalSaveData(tag);
                        tag.putBoolean("powered", true);
                        creeper.readAdditionalSaveData(tag);
                        break;
                    }
                }
                emitParticles(level, entity,
                        entity.getRandom().nextBoolean() ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.ELECTRIC_SPARK, 3);
            }
            case SPORE_INTERFERENCE -> {
                if (!exemptPlayer && entity instanceof Mob mob && mob.getRandom().nextFloat() < 0.45F) {
                    mob.setTarget(null);
                    Vec3 cur = mob.getDeltaMovement();
                    double jx = (mob.getRandom().nextDouble() - 0.5D) * 0.24D;
                    double jz = (mob.getRandom().nextDouble() - 0.5D) * 0.24D;
                    mob.setDeltaMovement(cur.x + jx, cur.y, cur.z + jz);
                    mob.hurtMarked = true;
                }
                emitParticles(level, entity, ParticleTypes.SPORE_BLOSSOM_AIR, 4);
            }
            case EMP_DISRUPTION -> {
                if (entity.getTags().contains("acabiohum_domain_core")) {
                    return true;
                }
                if (entity instanceof IronGolem || entity instanceof SnowGolem || entity instanceof AbstractGolem) {
                    entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 3, false, true));
                    entity.hurt(level.damageSources().lightningBolt(), 1.5F + amp);
                } else if (entity instanceof Creeper creeper) {
                    creeper.setSwellDir(-1);
                } else if (entity instanceof Player p && !exemptPlayer && dur % 80 == 0) {
                    ItemStack held = p.getMainHandItem();
                    if (!held.isEmpty()) {
                        p.getCooldowns().addCooldown(held.getItem(), 22);
                    }
                    p.stopUsingItem();
                }
                emitParticles(level, entity, ParticleTypes.ELECTRIC_SPARK, 4);
            }
            case ABSOLUTE_FROSTBITE -> {
                if (!exemptPlayer) {
                    int freezeStep = 28 + amp * 12;
                    entity.setTicksFrozen(Math.min(entity.getTicksRequiredToFreeze() + 50, entity.getTicksFrozen() + freezeStep));
                    if (entity instanceof Blaze || entity instanceof MagmaCube || entity instanceof Strider) {
                        entity.hurt(level.damageSources().freeze(), 2.5F);
                    }
                }
                emitParticles(level, entity, ParticleTypes.SNOWFLAKE, 4);
            }
            case GRAVITY_ANOMALY -> {
                if (!exemptPlayer) {
                    Vec3 v = entity.getDeltaMovement();
                    if (dur % 60 < 40) {
                        double vy = Math.min(0.28D, v.y + 0.09D);
                        entity.setDeltaMovement(v.x, vy, v.z);
                        entity.resetFallDistance();
                    } else {
                        entity.setDeltaMovement(v.x, v.y - 0.08D, v.z);
                    }
                    entity.hurtMarked = true;
                }
                emitParticles(level, entity, ParticleTypes.PORTAL, 4);
            }
            case MICRO_OXYGEN_DECAY -> {
                if (!exemptPlayer) {
                    int nextAir = Math.max(-18, entity.getAirSupply() - (16 + amp * 6));
                    entity.setAirSupply(nextAir);
                    if (nextAir <= -10) {
                        float dmg = (1.0F + amp * 0.5F)
                                * (entity instanceof WaterAnimal || entity.getType().is(EntityTypeTags.AQUATIC) ? 2.0F : 1.0F);
                        entity.hurt(level.damageSources().drown(), dmg);
                    }
                }
                emitParticles(level, entity, ParticleTypes.LARGE_SMOKE, 3);
            }
            case ACID_SMOG -> {
                if (!exemptPlayer) {
                    entity.hurt(level.damageSources().magic(), 1.0F + amp * 0.5F);
                    if (entity instanceof Player p) {
                        p.causeFoodExhaustion(0.5F);
                    }
                }
                emitParticles(level, entity,
                        entity.getRandom().nextBoolean() ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.SNEEZE, 3);
            }
            case TITAN_BLESSING -> {
                if (entity.getTags().contains("acabiohum_domain_core")) {
                    return true;
                }
                if (entity instanceof Player || entity instanceof Animal || entity instanceof AbstractVillager || entity instanceof IronGolem) {
                    if (entity.getHealth() < entity.getMaxHealth()) {
                        entity.heal(1.0F + amp * 0.5F);
                    }
                    List<Holder<MobEffect>> harmful = List.of(
                            KaijuEffects.RADIATION_SICKNESS,
                            KaijuEffects.SPORE_INTERFERENCE,
                            KaijuEffects.EMP_DISRUPTION,
                            KaijuEffects.ABSOLUTE_FROSTBITE,
                            KaijuEffects.GRAVITY_ANOMALY,
                            KaijuEffects.MICRO_OXYGEN_DECAY,
                            KaijuEffects.ACID_SMOG,
                            KaijuEffects.LACERATION_BLEED);
                    level.getServer().execute(() -> {
                        if (entity.isAlive()) {
                            for (Holder<MobEffect> bad : harmful) {
                                entity.removeEffect(bad);
                            }
                        }
                    });
                } else if (entity.getType().is(EntityTypeTags.UNDEAD)) {
                    entity.hurt(level.damageSources().onFire(), 2.0F);
                }
                emitParticles(level, entity, ParticleTypes.END_ROD, 3);
            }
            case LACERATION_BLEED -> {
                if (!exemptPlayer) {
                    entity.hurt(level.damageSources().magic(), 1.5F + amp * 0.8F);
                }
                emitParticles(level, entity, ParticleTypes.CRIT, 4);
            }
            case NUCLEAR_OVERLOAD -> emitParticles(level, entity, ParticleTypes.ELECTRIC_SPARK, 3);
            case APEX_AWAKENING -> emitParticles(level, entity, ParticleTypes.FLAME, 3);
            case HABITAT_RESONANCE -> emitParticles(level, entity, ParticleTypes.HAPPY_VILLAGER, 2);
        }
        return true;
    }

    public static void emitParticles(ServerLevel level, LivingEntity entity, ParticleOptions type, int count) {
        double spreadX = Math.max(0.25D, entity.getBbWidth() * 0.45D);
        double spreadY = Math.max(0.35D, entity.getBbHeight() * 0.35D);
        level.sendParticles(type, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5D, entity.getZ(),
                count, spreadX, spreadY, spreadX, 0.02D);
    }
}
