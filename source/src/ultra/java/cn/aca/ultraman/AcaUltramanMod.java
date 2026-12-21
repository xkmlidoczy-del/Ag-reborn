package cn.aca.ultraman;

import cn.aca.ultraman.academy.UltraAcademyBridge;
import cn.aca.ultraman.academy.UltraBarrier;
import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.attachment.UltraAttachments.UltraPlayerState;
import cn.aca.ultraman.client.*;
import cn.aca.ultraman.client.render.*;
import cn.aca.ultraman.core.UltraCombatHandler;
import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.core.UltraTransformManager;
import cn.aca.ultraman.item.UltraTransformerItem;
import cn.aca.ultraman.network.UltraNetwork;
import cn.aca.ultraman.registry.ModBlocks;
import cn.aca.ultraman.registry.ModEntities;
import cn.aca.ultraman.registry.ModItems;
import cn.aca.ultraman.registry.ModSounds;
import cn.aca.ultraman.registry.ModWorldgen;
import cn.aca.ultraman.world.SolarEnvironmentManager;
import cn.aca.ultraman.world.SpaceTravelManager;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;

@Mod("aca_ultraman")
public class AcaUltramanMod {
    public AcaUltramanMod(IEventBus modBus) {
        UltraAttachments.ATTACHMENTS.register(modBus);
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        // 嵌入 Ag 重生（academy 已加载）时不注册独立创造栏，物品本体、命令与 JEI 仍可用。
        if (!net.neoforged.fml.ModList.get().isLoaded("academy")) {
            ModItems.TABS.register(modBus);
        }
        ModEntities.ENTITIES.register(modBus);
        ModSounds.SOUND_EVENTS.register(modBus);
        ModWorldgen.CHUNK_GENERATORS.register(modBus);

        modBus.addListener(UltraNetwork::register);
        modBus.addListener(ModEntities::registerAttributes);
        modBus.addListener(ModEntities::registerSpawnPlacements);

        NeoForge.EVENT_BUS.addListener(this::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener(this::onPlayerChangedDimension);
        NeoForge.EVENT_BUS.addListener(this::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(this::onEntityJoinLevel);
        NeoForge.EVENT_BUS.addListener(this::onLivingIncomingDamage);
        NeoForge.EVENT_BUS.addListener(this::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(this::onAttackEntity);
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);

        // ACA 本体联动（无 academy 时全部自动降级为无操作）：变身玩家视为受保护的能力者，屏障/红球期间获得霸体。
        UltraAcademyBridge.registerProtector(
                player -> {
                    var state = player.getData(UltraAttachments.PLAYER_STATE);
                    return state != null && state.isTransformed();
                },
                player -> Math.max(1.0, player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)));
        UltraAcademyBridge.registerShieldArmor(player -> {
            var state = player.getData(UltraAttachments.PLAYER_STATE);
            return state != null && state.isTransformed() && (state.shieldTicks() > 0 || state.travelSphere());
        });
        UltraAcademyBridge.registerExternalShield((player, remaining) -> UltraBarrier.absorb(player, remaining));

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientHooks.init(modBus);
        }
    }

    private void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            if (sp.tickCount % 80 == 0) {
                UltraNetwork.syncCosmicClockToPlayer(sp);
            }
            SolarEnvironmentManager.tickPlayerSolarEnvironment(sp);
            UltraTransformManager.tickPlayer(sp);
        }
    }

    private void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity living) {
            SolarEnvironmentManager.syncEntityPlanetaryGravity(living);
        }
    }

    private void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            SolarEnvironmentManager.syncEntityPlanetaryGravity(sp);
            UltraNetwork.syncToTrackingAndSelf(sp);
            UltraNetwork.syncCosmicClockToPlayer(sp);
        }
    }

    private void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            SolarEnvironmentManager.syncEntityPlanetaryGravity(sp);
            UltraNetwork.syncCosmicClockToPlayer(sp);
            UltraNetwork.syncToTrackingAndSelf(sp);
        }
    }

    private void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            SolarEnvironmentManager.syncEntityPlanetaryGravity(sp);
            UltraNetwork.syncCosmicClockToPlayer(sp);
        }
    }

    /**
     * 服务端实体近战兜底：若玩家直接通过原版攻击交互命中实体，同步汇入 V19.0 空手 QTE 连招状态机（内部自动按帧间隔去重，不重复结算）。
     */
    private void onAttackEntity(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        var state = sp.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed() || state.travelSphere()) return;
        Item held = sp.getMainHandItem().getItem();
        if ((held instanceof TieredItem || held instanceof ShearsItem) && !(held instanceof UltraTransformerItem)) {
            return;
        }
        event.setCanceled(true);
        boolean sprint = sp.isSprinting() && sp.fallDistance < 0.65f && sp.getDeltaMovement().y <= 0.22;
        boolean air = !sprint && !sp.onGround() && !sp.getAbilities().flying && (sp.getDeltaMovement().y > 0.12 || sp.fallDistance > 0.45f);
        UltraCombatHandler.triggerLeftClickQteCombo(sp, false, sprint, air);
    }

    private void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.isCanceled()) return;
        var source = event.getSource();
        if (event.getEntity().level().dimension().equals(cn.aca.ultraman.world.UltraDimensions.DEEP_SPACE)
                && source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            event.setCanceled(true);
            return;
        }
        // 绝对伤害（/kill 的 generic_kill、虚空等）交给 ACA 的 EsperDamageGuard（已把变身玩家注册为受保护能力者）判定；
        // 不再被奥特屏障/红球的 0.15x 等普通减伤逻辑吞掉或削弱。
        if (UltraAcademyBridge.absoluteDamage(source)) return;

        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        var state = sp.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;

        if (source.is(DamageTypes.IN_WALL)
                || source.is(DamageTypes.CRAMMING)
                || source.is(DamageTypes.FLY_INTO_WALL)
                || source.is(DamageTypes.FALL)) {
            event.setCanceled(true);
            return;
        }

        if (state.shieldTicks() > 0) {
            // X 天神式数值屏障：存在数值池时由 ACA NativeShieldEvent 吸收，不再套用 0.15x/至高超限取消。
            if (UltraAcademyBridge.externalShieldActive() && UltraBarrier.current(sp) > 0.0f) return;
            boolean supreme = ("tiga".equals(state.heroId()) && "glitter".equals(state.formId()))
                    || ("zero".equals(state.heroId()) && "ultimate".equals(state.formId()));
            if (supreme) {
                event.setCanceled(true);
            } else {
                event.setAmount(event.getAmount() * 0.15f);
            }
            sp.level().playSound(null, sp.blockPosition(), ModSounds.BARRIER_REFLECT.get(), SoundSource.PLAYERS, 0.9f, 1.0f);
            return;
        }

        if (state.travelSphere()) {
            event.setAmount(event.getAmount() * 0.15f);
            return;
        }

        // V19.0 刚力重装流派（泰塔斯 / 盖亚 / 迪迦强力 / 贝塔冲击等）空手 QTE 出招期间享有 50% 霸体减伤！
        UltraHeroSpec.UltraFormSpec activeForm = state.activeForm();
        if (activeForm != null
                && activeForm.special().combatStyle() == UltraHeroSpec.CombatStyle.POWERHOUSE
                && UltraPlayerState.isQteComboAction(state.actionState())) {
            event.setAmount(event.getAmount() * 0.50f);
        }
    }

    /** 究极形态（闪耀迪迦/究极赛罗/诺亚/雷杰多/麦克斯银河）的光之奇迹保命：非绝对致死伤害 120 秒冷却驳回一次。 */
    private void onLivingDeath(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer sp)) return;
        var state = sp.getData(UltraAttachments.PLAYER_STATE);
        if (state == null || !state.isTransformed()) return;
        if (UltraAcademyBridge.absoluteDamage(event.getSource())) return;
        if (!UltraBarrier.isApexForm(state.heroId(), state.formId())) return;
        long now = sp.level().getGameTime();
        var data = sp.getPersistentData();
        if (now < data.getLong("aca_ultraman_apex_failsafe_until")) return;
        data.putLong("aca_ultraman_apex_failsafe_until", now + 2400L);
        event.setCanceled(true);
        sp.deathTime = 0;
        sp.hurtTime = 0;
        sp.clearFire();
        sp.resetFallDistance();
        sp.removeAllEffects();
        sp.setHealth(sp.getMaxHealth());
        var form = state.activeForm();
        state.setShieldTicks(60);
        UltraBarrier.raise(sp, UltraBarrier.poolFor(state.heroId(), state.formId(), form != null ? form.maxHealthBonus() : 200.0f));
        UltraNetwork.syncToTrackingAndSelf(sp);
        sp.level().playSound(null, sp.blockPosition(), ModSounds.ULTRA_BARRIER.get(), SoundSource.PLAYERS, 1.25f, 1.0f);
        sp.displayClientMessage(Component.literal("§6★ 光之奇迹·形态核心重启：濒死伤害已被光之力改写！"), true);
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ultra")
                .then(Commands.literal("travel")
                        .then(Commands.argument("planet", StringArgumentType.word())
                                .executes(ctx -> {
                                    ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                    String planet = StringArgumentType.getString(ctx, "planet");
                                    SpaceTravelManager.warpToPlanetById(sp, planet);
                                    return 1;
                                })))
                .then(Commands.literal("morph")
                        .then(Commands.argument("hero", StringArgumentType.word())
                                .executes(ctx -> {
                                    ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                    String hero = StringArgumentType.getString(ctx, "hero");
                                    if (!UltraTransformManager.transformWithAutoGiant(sp, hero, "", true)) {
                                        sp.sendSystemMessage(Component.literal("§c未知奥特曼 ID: " + hero));
                                    }
                                    return 1;
                                })))
        );
    }

    private static final class ClientHooks {
        private static long lastClientAttackTick = -100L;

        static void init(IEventBus modBus) {
            modBus.addListener(UltraKeybinds::register);
            modBus.addListener(UltraDimensionSkyEffects::register);
            modBus.addListener(UltraShaders::registerShaders);
            modBus.addListener(ClientHooks::onRegisterClientExtensions);
            modBus.addListener(ClientHooks::onRegisterRenderers);
            modBus.addListener(ClientHooks::onRegisterGui);

            NeoForge.EVENT_BUS.addListener(UltraPlayerMorphRenderer::onRenderLivingPre);
            NeoForge.EVENT_BUS.addListener(UltraPlayerMorphRenderer::onRenderHand);
            NeoForge.EVENT_BUS.addListener(UltraPlayerMorphRenderer::onRenderArm);
            NeoForge.EVENT_BUS.addListener(SpaceFlightController::onComputeFov);
            NeoForge.EVENT_BUS.addListener(SpaceFlightController::onComputeFogColor);
            NeoForge.EVENT_BUS.addListener(SpaceFlightController::onRenderFog);
            NeoForge.EVENT_BUS.addListener(CosmicSkyRenderer::onRenderLevelStage);
            NeoForge.EVENT_BUS.addListener(UltraHdrBloomPipeline::onRenderLevelStage);
            NeoForge.EVENT_BUS.addListener(ClientHooks::onInteractionKeyTriggered);
            NeoForge.EVENT_BUS.addListener(ClientHooks::onClientTick);
        }

        /**
         * V19.0 变身态左键平 A 拦截与零延迟 QTE 连招接入：
         * - 若手持原版挖掘工具（镐/斧/铲/剪刀）且准星正对近距方块：保留正常挖掘破坏体验；
         * - 其余状态（空手、持变身器、对敌、空中或疾跑）：左键立即触发第一/三人称流派 QTE 连招动画并向服务端发包执行巨人宽体扫掠打击！
         */
        private static void onInteractionKeyTriggered(InputEvent.InteractionKeyMappingTriggered event) {
            if (!event.isAttack()) return;
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.player == null || mc.level == null || mc.screen != null) return;

            var state = mc.player.getData(UltraAttachments.PLAYER_STATE);
            if (!state.isTransformed() || state.travelSphere()) return;

            Item held = mc.player.getMainHandItem().getItem();
            boolean holdingMiningTool = (held instanceof TieredItem || held instanceof ShearsItem)
                    && !(held instanceof UltraTransformerItem);
            if (holdingMiningTool && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) {
                return;
            }

            event.setCanceled(true);
            event.setSwingHand(true);

            long now = mc.level.getGameTime();
            UltraHeroSpec.UltraFormSpec form = state.activeForm();
            int minGap = (form != null && form.special().combatStyle() == UltraHeroSpec.CombatStyle.AGILE_BLADE) ? 4 : 5;
            if (lastClientAttackTick >= 0 && (now - lastClientAttackTick) >= 0 && (now - lastClientAttackTick) < minGap) {
                return;
            }
            lastClientAttackTick = now;

            boolean sprint = mc.player.isSprinting() && mc.player.fallDistance < 0.65f && mc.player.getDeltaMovement().y <= 0.22;
            boolean air = !sprint && !mc.player.onGround() && !mc.player.getAbilities().flying && (mc.player.getDeltaMovement().y > 0.12 || mc.player.fallDistance > 0.45f);

            // 客户端零延迟动作预演（服务端权威状态包随后无缝对齐）
            int predictedAct;
            if (air && state.comboStage() == 0) {
                predictedAct = UltraPlayerState.ACTION_QTE_AIR;
            } else if (sprint && state.comboStage() == 0) {
                predictedAct = UltraPlayerState.ACTION_QTE_SPRINT;
            } else if (state.comboStage() >= 1 && state.comboStage() < 4 && state.comboWindowTicks() > 0) {
                predictedAct = switch (state.comboStage() + 1) {
                    case 2 -> UltraPlayerState.ACTION_QTE_2;
                    case 3 -> UltraPlayerState.ACTION_QTE_3;
                    default -> UltraPlayerState.ACTION_QTE_4;
                };
            } else {
                predictedAct = UltraPlayerState.ACTION_QTE_1;
            }
            state.setAction(predictedAct, UltraPlayerState.actionTotalDuration(predictedAct));
            mc.player.swing(InteractionHand.MAIN_HAND);

            PacketDistributor.sendToServer(new UltraNetwork.LeftClickComboPayload(false, sprint, air));
        }

        private static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
            Item[] transformerItems = ModItems.TRANSFORMERS.values().stream()
                    .map(DeferredHolder::get)
                    .toArray(Item[]::new);
            if (transformerItems.length > 0) {
                event.registerItem(UltraTransformerItemRenderer.ITEM_EXTENSIONS, transformerItems);
            }
        }

        private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ModEntities.ULTRA_BEAM.get(), UltraBeamRenderer::new);
            event.registerEntityRenderer(ModEntities.ULTRA_PROJECTILE.get(), UltraProjectileRenderer::new);
            event.registerEntityRenderer(ModEntities.PLANET_BEACON.get(), PlanetBeaconRenderer::new);
            for (var type : ModEntities.allKaijuTypes()) {
                event.registerEntityRenderer(type.get(), KaijuRenderer::new);
            }
        }

        private static void onRegisterGui(RegisterGuiLayersEvent event) {
            event.registerAboveAll(ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_hud"), new UltraHudOverlay());
        }

        private static void onClientTick(ClientTickEvent.Post event) {
            cn.aca.ultraman.client.UltraAvAudio.pumpIdleTick();
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.player == null) return;
            SpaceFlightController.tickClientFlight(mc);
            while (UltraKeybinds.FORM_WHEEL.consumeClick()) {
                mc.setScreen(new UltraFormWheelScreen());
            }
            while (UltraKeybinds.FIRE_BEAM.consumeClick()) {
                PacketDistributor.sendToServer(new UltraNetwork.UltraActionPayload(UltraNetwork.ActionType.FIRE_BEAM));
            }
            while (UltraKeybinds.SPECIAL_SKILL.consumeClick()) {
                PacketDistributor.sendToServer(new UltraNetwork.UltraActionPayload(UltraNetwork.ActionType.SPECIAL_SKILL));
            }
            while (UltraKeybinds.MELEE_STRIKE.consumeClick()) {
                PacketDistributor.sendToServer(new UltraNetwork.UltraActionPayload(UltraNetwork.ActionType.MELEE_STRIKE));
            }
            while (UltraKeybinds.ULTRA_SHIELD.consumeClick()) {
                PacketDistributor.sendToServer(new UltraNetwork.UltraActionPayload(UltraNetwork.ActionType.ULTRA_SHIELD));
            }
            while (UltraKeybinds.RED_SPHERE.consumeClick()) {
                PacketDistributor.sendToServer(new UltraNetwork.UltraActionPayload(UltraNetwork.ActionType.TOGGLE_RED_SPHERE));
            }
            while (UltraKeybinds.COSMIC_WARP.consumeClick()) {
                boolean breach = Screen.hasShiftDown() || mc.options.keyShift.isDown();
                PacketDistributor.sendToServer(new UltraNetwork.UltraActionPayload(
                        breach ? UltraNetwork.ActionType.TRIGGER_COSMIC_BREACH : UltraNetwork.ActionType.CYCLE_COSMIC_TARGET));
            }
            while (UltraKeybinds.TOGGLE_GIANT.consumeClick()) {
                PacketDistributor.sendToServer(new UltraNetwork.UltraActionPayload(UltraNetwork.ActionType.TOGGLE_GIANT));
            }
        }
    }
}
