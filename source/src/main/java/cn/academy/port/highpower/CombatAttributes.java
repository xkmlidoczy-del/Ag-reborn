package cn.academy.port.highpower;

import java.math.BigDecimal;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Physical attributes use the vanilla registry; spell strength is an additional entity attribute. */
public final class CombatAttributes {
    public static final double LIMIT = 1e20;
    private static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(Registries.ATTRIBUTE, "academy");
    public static final DeferredHolder<Attribute, Attribute> ABILITY_POWER = ATTRIBUTES.register("ability_power",
            () -> new RangedAttribute("attribute.name.academy.ability_power", 0, 0, LIMIT).setSyncable(true));

    private CombatAttributes() {}

    public static void register(IEventBus bus) {
        ATTRIBUTES.register(bus);
        bus.addListener(CombatAttributes::attach);
    }

    @SuppressWarnings("unchecked")
    private static void attach(EntityAttributeModificationEvent event) {
        event.add(EntityType.PLAYER, ABILITY_POWER);
        event.add(cn.academy.port.city.CityNpcContent.NPC.get(), ABILITY_POWER);
        for (var titan : cn.academy.port.titan.TitanBlocks.TYPES.values()) {
            event.add(titan.get(), ABILITY_POWER, cn.academy.port.titan.TitanProfiles.get(titan.getId().getPath()).damageUnit().doubleValue());
        }
        for (EntityType<?> rawType : event.getTypes()) {
            var id = BuiltInRegistries.ENTITY_TYPE.getKey(rawType);
            if ("acabiohum".equals(id.getNamespace()) || "aca_ultraman".equals(id.getNamespace()) || "godzilla".equals(id.getNamespace())) {
                event.add((EntityType<? extends LivingEntity>) rawType, ABILITY_POWER);
            }
        }
    }

    public static BigDecimal installSkillPower(net.minecraft.world.entity.LivingEntity entity, BigDecimal base) {
        var instance = entity.getAttribute(ABILITY_POWER);
        if (instance == null) return base;
        double desired = base.doubleValue();
        if (instance.getBaseValue() != desired) instance.setBaseValue(desired);
        return BigDecimal.valueOf(instance.getValue());
    }
    public static BigDecimal skillPower(net.minecraft.world.entity.LivingEntity entity) {
        return BigDecimal.valueOf(entity.getAttributeValue(ABILITY_POWER));
    }

    /**
     * Adds (or replaces) a transient ability-power bonus such as an Ultraman form's combat power.
     * It composes with an enrolled esper's growth base instead of overwriting it through {@link #installSkillPower}.
     */
    public static void addTransientSkillPower(net.minecraft.world.entity.LivingEntity entity,
                                              net.minecraft.resources.ResourceLocation id, double amount) {
        var instance = entity.getAttribute(ABILITY_POWER);
        if (instance == null) return;
        removeTransientSkillPower(entity, id);
        if (Double.isFinite(amount) && amount != 0.0) {
            instance.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(id, amount,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        }
    }

    public static void removeTransientSkillPower(net.minecraft.world.entity.LivingEntity entity,
                                                 net.minecraft.resources.ResourceLocation id) {
        var instance = entity.getAttribute(ABILITY_POWER);
        if (instance != null && instance.getModifier(id) != null) instance.removeModifier(id);
    }

}
