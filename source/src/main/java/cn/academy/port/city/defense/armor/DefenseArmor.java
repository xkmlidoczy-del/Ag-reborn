package cn.academy.port.city.defense.armor;

import cn.academy.port.city.defense.O5Effect;
import cn.academy.port.city.defense.O5OperativeEntity;
import cn.academy.port.highpower.CapacityProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Issued equipment is real armor, with the source module's materials and models. */
@net.neoforged.fml.common.EventBusSubscriber(modid="academy")
public final class DefenseArmor {
    public static final String NBT_PLAYER_O5_HITS = "academy_o5_hits";
    private static final ResourceLocation O5_KB_MODIFIER_ID = ResourceLocation.fromNamespaceAndPath("academy", "o5_full_set_kb");

    @SubscribeEvent public static void issueAmbient(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event){
        if(event.getEntity() instanceof cn.academy.port.city.CityNpcEntity npc&&!npc.level().isClientSide&&npc.look()==cn.academy.port.city.CityNpcEntity.Look.GUARD&&!npc.getPersistentData().getBoolean("academy_police_uniform_issued")){
            equip(npc,false);npc.getPersistentData().putBoolean("academy_police_uniform_issued",true);
        }
    }
    public static void register(IEventBus bus){
        DefenseArmorMaterials.MATERIALS.register(bus);DefenseArmorItems.ITEMS.register(bus);
        bus.addListener(DefenseArmor::creative);
    }
    private static void creative(BuildCreativeModeTabContentsEvent event){if(event.getTabKey()==CreativeModeTabs.COMBAT)DefenseArmorItems.ALL.forEach(h->event.accept(h.get()));}
    public static void equip(LivingEntity wearer,boolean o5){
        Item[] items=o5?new Item[]{DefenseArmorItems.BLACK_GOLD_HELMET.get(),DefenseArmorItems.BLACK_GOLD_CHESTPLATE.get(),DefenseArmorItems.BLACK_GOLD_LEGGINGS.get(),DefenseArmorItems.BLACK_GOLD_BOOTS.get()}:
            new Item[]{DefenseArmorItems.POLICE_HELMET.get(),DefenseArmorItems.POLICE_CHESTPLATE.get(),DefenseArmorItems.POLICE_LEGGINGS.get(),DefenseArmorItems.POLICE_BOOTS.get()};
        EquipmentSlot[] slots={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
        for(int i=0;i<slots.length;i++){
            wearer.setItemSlot(slots[i],new ItemStack(items[i]));
            if(wearer instanceof Mob mob)mob.setDropChance(slots[i],0);
        }
    }

    public static long playerConfirmedHits(ServerPlayer player) {
        return Math.max(0L, Math.min(50L, player.getPersistentData().getLong(NBT_PLAYER_O5_HITS)));
    }

    private static boolean isO5BareHandStrike(DamageSource source, Entity defender) {
        return source.getClass() == DamageSource.class
                && source.is(DamageTypes.PLAYER_ATTACK)
                && source.getEntity() instanceof ServerPlayer player
                && source.getDirectEntity() == player
                && defender != player
                && full(player, true)
                && player.getMainHandItem().isEmpty();
    }

    /** Full O5 protection cancels all non-void, non-kill damage and applies bare-handed factorial scaling. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void protectAndScaleO5Player(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && blocksAllNonVoid(player, event.getSource())) {
            event.setCanceled(true);
            if (event.getSource().is(DamageTypeTags.IS_FIRE)) player.clearFire();
            if (event.getSource().is(DamageTypeTags.IS_FALL)) player.fallDistance = 0f;
            if (player.tickCount % 6 == 0) {
                O5Effect.emit(player, 2, 0, Math.floorMod(player.tickCount / 6, 6), player.position(), player.position());
            }
            return;
        }
        if (isO5BareHandStrike(event.getSource(), event.getEntity())) {
            ServerPlayer attacker = (ServerPlayer) event.getSource().getDirectEntity();
            long nextOrdinal = Math.min(50L, playerConfirmedHits(attacker) + 1L);
            if (nextOrdinal >= 35L && event.getEntity().invulnerableTime > 10) {
                event.setCanceled(true);
                return;
            }
            event.setAmount(O5OperativeEntity.factorialDamage((int) nextOrdinal));
        }
    }

    /** Only increment confirmed O5 strike count when the strike was actually accepted (not parried/blocked). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void commitPlayerO5Strike(LivingIncomingDamageEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof LivingEntity victim)) return;
        if (!isO5BareHandStrike(event.getSource(), victim)) return;
        ServerPlayer attacker = (ServerPlayer) event.getSource().getDirectEntity();
        long nextOrdinal = Math.min(50L, playerConfirmedHits(attacker) + 1L);
        attacker.getPersistentData().putLong(NBT_PLAYER_O5_HITS, nextOrdinal);
        var center = victim.getBoundingBox().getCenter();
        O5Effect.emit(attacker, 1, (int) (nextOrdinal % 10), 1, attacker.position(), center);
        attacker.level().playSound(null, center.x, center.y, center.z,
                SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.8f, 0.55f);
    }

    /** 50th bare-handed hit in full O5 armor erases even invulnerable non-player threats. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void eraseOnFiftiethO5Punch(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide) return;
        if (!full(player, true) || !player.getMainHandItem().isEmpty()) return;
        if (!(event.getTarget() instanceof LivingEntity victim) || victim == player || victim instanceof Player) return;
        if (!victim.isAlive() || playerConfirmedHits(player) < 49L) return;
        victim.discard();
        player.getPersistentData().putLong(NBT_PLAYER_O5_HITS, 50L);
        var center = victim.getBoundingBox().getCenter();
        O5Effect.emit(player, 1, 9, 1, player.position(), center);
        attackerSound(player, center.x, center.y, center.z);
        event.setCanceled(true);
    }

    private static void attackerSound(ServerPlayer player, double x, double y, double z) {
        player.level().playSound(null, x, y, z, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.8f, 0.55f);
    }

    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot().isArmor()) {
            syncPlayerO5ArmorState(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncPlayerO5ArmorState(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncPlayerO5ArmorState(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncPlayerO5ArmorState(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncPlayerO5ArmorState(player);
        }
    }

    public static void syncPlayerO5ArmorState(ServerPlayer player) {
        boolean wearingFullO5 = full(player, true);
        var kb = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null) {
            boolean hasMod = kb.getModifier(O5_KB_MODIFIER_ID) != null;
            if (wearingFullO5 && !hasMod) {
                kb.addTransientModifier(new AttributeModifier(O5_KB_MODIFIER_ID, 1.0, AttributeModifier.Operation.ADD_VALUE));
            } else if (!wearingFullO5 && hasMod) {
                kb.removeModifier(O5_KB_MODIFIER_ID);
            }
        }
        if (!wearingFullO5) {
            player.getPersistentData().remove(NBT_PLAYER_O5_HITS);
        }
        CapacityProfile.equipmentChanged(player, player.getHealth(), player.getMaxHealth());
    }

    private static boolean blocksAllNonVoid(LivingEntity wearer, DamageSource source) {
        return !source.is(DamageTypes.FELL_OUT_OF_WORLD)
                && !source.is(DamageTypes.GENERIC_KILL)
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && full(wearer, true);
    }

    public static boolean full(LivingEntity entity,boolean o5){
        for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}){
            if(!(entity.getItemBySlot(slot).getItem() instanceof DefenseArmorItem a)||a.isO5()!=o5||a.getEquipmentSlot()!=slot)return false;
        }return true;
    }
}
