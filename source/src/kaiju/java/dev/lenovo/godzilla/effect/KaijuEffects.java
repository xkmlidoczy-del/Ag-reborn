package dev.lenovo.godzilla.effect;

import dev.lenovo.godzilla.GodzillaMod;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Deferred registry for all 12 canon kaiju environmental feedback & self-empowerment MobEffects.
 */
public final class KaijuEffects {
    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, GodzillaMod.MOD_ID);

    public static final DeferredHolder<MobEffect, MobEffect> RADIATION_SICKNESS = MOB_EFFECTS.register(
            "radiation_sickness",
            () -> new KaijuMobEffect(MobEffectCategory.HARMFUL, 0x34E8FF, KaijuMobEffect.EffectKind.RADIATION_SICKNESS));

    public static final DeferredHolder<MobEffect, MobEffect> SPORE_INTERFERENCE = MOB_EFFECTS.register(
            "spore_interference",
            () -> new KaijuMobEffect(MobEffectCategory.HARMFUL, 0x68EE44, KaijuMobEffect.EffectKind.SPORE_INTERFERENCE)
                    .addAttributeModifier(Attributes.ATTACK_SPEED, ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, "spore_interference_attack_speed"),
                            -0.20D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    public static final DeferredHolder<MobEffect, MobEffect> EMP_DISRUPTION = MOB_EFFECTS.register(
            "emp_disruption",
            () -> new KaijuMobEffect(MobEffectCategory.HARMFUL, 0xFF334A, KaijuMobEffect.EffectKind.EMP_DISRUPTION));

    public static final DeferredHolder<MobEffect, MobEffect> ABSOLUTE_FROSTBITE = MOB_EFFECTS.register(
            "absolute_frostbite",
            () -> new KaijuMobEffect(MobEffectCategory.HARMFUL, 0x7CEEFF, KaijuMobEffect.EffectKind.ABSOLUTE_FROSTBITE)
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, "absolute_frostbite_movement_speed"),
                            -0.28D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    public static final DeferredHolder<MobEffect, MobEffect> GRAVITY_ANOMALY = MOB_EFFECTS.register(
            "gravity_anomaly",
            () -> new KaijuMobEffect(MobEffectCategory.HARMFUL, 0xC84BFF, KaijuMobEffect.EffectKind.GRAVITY_ANOMALY));

    public static final DeferredHolder<MobEffect, MobEffect> MICRO_OXYGEN_DECAY = MOB_EFFECTS.register(
            "micro_oxygen_decay",
            () -> new KaijuMobEffect(MobEffectCategory.HARMFUL, 0xE8247A, KaijuMobEffect.EffectKind.MICRO_OXYGEN_DECAY)
                    .addAttributeModifier(Attributes.ARMOR, ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, "micro_oxygen_decay_armor"),
                            -4.0D, AttributeModifier.Operation.ADD_VALUE));

    public static final DeferredHolder<MobEffect, MobEffect> ACID_SMOG = MOB_EFFECTS.register(
            "acid_smog",
            () -> new KaijuMobEffect(MobEffectCategory.HARMFUL, 0x8CD42E, KaijuMobEffect.EffectKind.ACID_SMOG)
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, "acid_smog_movement_speed"),
                            -0.14D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    public static final DeferredHolder<MobEffect, MobEffect> TITAN_BLESSING = MOB_EFFECTS.register(
            "titan_blessing",
            () -> new KaijuMobEffect(MobEffectCategory.BENEFICIAL, 0xFFE870, KaijuMobEffect.EffectKind.TITAN_BLESSING)
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, "titan_blessing_movement_speed"),
                            0.15D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    /** Active charge state: Godzilla Nuclear Overload (+45% atomic/pulse), Kong Charged Axe (+40% armor-piercing), or Mothra Burning Gift (+35% all ATK). */
    public static final DeferredHolder<MobEffect, MobEffect> NUCLEAR_OVERLOAD = MOB_EFFECTS.register(
            "nuclear_overload",
            () -> new KaijuMobEffect(MobEffectCategory.BENEFICIAL, 0x24EAFF, KaijuMobEffect.EffectKind.NUCLEAR_OVERLOAD));

    /** Phase-2 (<50% HP) Titan Awakening (+15% DR & +20% faster cooldowns; amp 1 = Kiryu <35% HP Showa Bone Berserk). */
    public static final DeferredHolder<MobEffect, MobEffect> APEX_AWAKENING = MOB_EFFECTS.register(
            "apex_awakening",
            () -> new KaijuMobEffect(MobEffectCategory.BENEFICIAL, 0xFF7A1C, KaijuMobEffect.EffectKind.APEX_AWAKENING));

    /** Active species-specific environmental habitat resonance self-buff across all 16 Titans. */
    public static final DeferredHolder<MobEffect, MobEffect> HABITAT_RESONANCE = MOB_EFFECTS.register(
            "habitat_resonance",
            () -> new KaijuMobEffect(MobEffectCategory.BENEFICIAL, 0x52F296, KaijuMobEffect.EffectKind.HABITAT_RESONANCE));

    /** Gigan cybernetic scythe/buzzsaw armor-piercing bleeding wound. */
    public static final DeferredHolder<MobEffect, MobEffect> LACERATION_BLEED = MOB_EFFECTS.register(
            "laceration_bleed",
            () -> new KaijuMobEffect(MobEffectCategory.HARMFUL, 0xD91A2A, KaijuMobEffect.EffectKind.LACERATION_BLEED));

    private KaijuEffects() {}
}
