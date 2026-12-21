package cn.aca.ultraman.attachment;

import cn.aca.ultraman.core.UltraHeroRegistry;
import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.core.roster.UltraFormGraph;
import cn.aca.ultraman.core.roster.UltraFormNode;
import cn.aca.ultraman.core.roster.UltraFormNodeType;
import cn.aca.ultraman.world.SpaceTravelManager;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.*;

public final class UltraAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "aca_ultraman");

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<UltraPlayerState>> PLAYER_STATE =
            ATTACHMENTS.register("player_state", () -> AttachmentType.builder(UltraPlayerState::new)
                    .serialize(UltraPlayerState.CODEC)
                    .copyOnDeath()
                    .build());

    public static class UltraPlayerState {
        public static final int MAX_ENERGY = 3600;
        public static final int RED_TIMER_THRESHOLD = 1080;

        public static final int BEAM_MAX_CD = 45;
        public static final int SPECIAL_MAX_CD = 28;
        public static final int MELEE_MAX_CD = 14;
        public static final int SHIELD_MAX_CD = 75;
        public static final int GIANT_MAX_CD = 16;
        public static final int WARP_CHARGE_TICKS_REQUIRED = 24;

        /** V19.0 空手连续衔接 QTE 连招窗口参数 */
        public static final int QTE_CHAIN_WINDOW_TICKS = 22;
        public static final int QTE_GOLDEN_MIN_REMAIN = 8;
        public static final int QTE_GOLDEN_MAX_REMAIN = 16;

        public record HeroKillCounts(Map<String, Integer> total, Map<String, Integer> elite) {
            public static final Codec<HeroKillCounts> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                    Codec.unboundedMap(Codec.STRING, Codec.INT)
                            .optionalFieldOf("total", Map.of())
                            .forGetter(k -> new LinkedHashMap<>(k.total)),
                    Codec.unboundedMap(Codec.STRING, Codec.INT)
                            .optionalFieldOf("elite", Map.of())
                            .forGetter(k -> new LinkedHashMap<>(k.elite))
            ).apply(inst, HeroKillCounts::new));

            public HeroKillCounts {
                total = total == null ? Map.of() : Map.copyOf(total);
                elite = elite == null ? Map.of() : Map.copyOf(elite);
            }
        }

        public static final Codec<UltraPlayerState> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Codec.STRING.fieldOf("heroId").forGetter(s -> s.heroId),
                Codec.STRING.fieldOf("formId").forGetter(s -> s.formId),
                Codec.STRING.listOf().fieldOf("unlockedHeroes").forGetter(s -> new ArrayList<>(s.unlockedHeroes)),
                Codec.STRING.listOf().optionalFieldOf("unlockedForms", List.of()).forGetter(s -> new ArrayList<>(s.unlockedForms)),
                Codec.INT.fieldOf("energy").forGetter(s -> s.energy),
                Codec.BOOL.fieldOf("giantMode").forGetter(s -> s.giantMode),
                Codec.BOOL.fieldOf("travelSphere").forGetter(s -> s.travelSphere),
                Codec.INT.fieldOf("cooldownTicks").forGetter(s -> s.cooldownTicks),
                Codec.INT.optionalFieldOf("mebiusKills", 0).forGetter(s -> s.mebiusKills),
                Codec.STRING.fieldOf("returnDim").forGetter(s -> s.returnDimension.location().toString()),
                Codec.INT.optionalFieldOf("cosmicTargetIndex", 1).forGetter(s -> s.cosmicTargetIndex),
                Codec.unboundedMap(Codec.STRING, BlockPos.CODEC)
                        .optionalFieldOf("departureAnchors", Map.of())
                        .forGetter(s -> new LinkedHashMap<>(s.departureAnchors)),
                Codec.INT.optionalFieldOf("formSwitchCd", 0).forGetter(s -> s.formSwitchCd),
                Codec.INT.optionalFieldOf("formTicksRemaining", 0).forGetter(s -> s.formTicksRemaining),
                Codec.INT.optionalFieldOf("formDurationMax", 0).forGetter(s -> s.formDurationMax),
                HeroKillCounts.CODEC
                        .optionalFieldOf("heroKillCounts", new HeroKillCounts(Map.of(), Map.of()))
                        .forGetter(s -> new HeroKillCounts(
                                new LinkedHashMap<>(s.heroKaijuKills),
                                new LinkedHashMap<>(s.heroEliteKills)))
        ).apply(inst, UltraPlayerState::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, UltraPlayerState> STREAM_CODEC = StreamCodec.of(
                (buf, s) -> {
                    buf.writeUtf(s.heroId);
                    buf.writeUtf(s.formId);
                    buf.writeVarInt(s.unlockedHeroes.size());
                    for (String id : s.unlockedHeroes) buf.writeUtf(id);
                    buf.writeVarInt(s.unlockedForms.size());
                    for (String f : s.unlockedForms) buf.writeUtf(f);
                    buf.writeVarInt(s.energy);
                    buf.writeBoolean(s.giantMode);
                    buf.writeBoolean(s.travelSphere);
                    buf.writeVarInt(s.cooldownTicks);
                    buf.writeVarInt(s.mebiusKills);
                    buf.writeUtf(s.returnDimension.location().toString());
                    buf.writeVarInt(s.cosmicTargetIndex);
                    buf.writeVarInt(s.departureAnchors.size());
                    for (Map.Entry<String, BlockPos> entry : s.departureAnchors.entrySet()) {
                        buf.writeUtf(entry.getKey());
                        buf.writeBlockPos(entry.getValue());
                    }
                    buf.writeVarInt(s.actionState);
                    buf.writeVarInt(s.actionTicks);
                    buf.writeVarInt(s.shieldTicks);
                    buf.writeVarInt(s.riseTicks);
                    buf.writeVarInt(s.beamCd);
                    buf.writeVarInt(s.specialCd);
                    buf.writeVarInt(s.meleeCd);
                    buf.writeVarInt(s.shieldCd);
                    buf.writeVarInt(s.giantCd);
                    buf.writeVarInt(s.spaceSpeedGear);
                    buf.writeVarInt(s.warpChargeTicks);
                    buf.writeVarInt(s.comboStage);
                    buf.writeVarInt(s.comboWindowTicks);
                    buf.writeBoolean(s.lastQtePerfect);
                    buf.writeBoolean(s.lastQteBranch);
                    buf.writeVarInt(s.formSwitchCd);
                    buf.writeVarInt(s.formTicksRemaining);
                    buf.writeVarInt(s.formDurationMax);
                    buf.writeVarInt(s.heroKaijuKills.size());
                    for (Map.Entry<String, Integer> entry : s.heroKaijuKills.entrySet()) {
                        buf.writeUtf(entry.getKey());
                        buf.writeVarInt(entry.getValue());
                    }
                    buf.writeVarInt(s.heroEliteKills.size());
                    for (Map.Entry<String, Integer> entry : s.heroEliteKills.entrySet()) {
                        buf.writeUtf(entry.getKey());
                        buf.writeVarInt(entry.getValue());
                    }
                    buf.writeFloat(s.barrierCurrent);
                    buf.writeFloat(s.barrierMax);
                },
                buf -> {
                    String hero = buf.readUtf();
                    String form = buf.readUtf();
                    int size = buf.readVarInt();
                    List<String> unlocked = new ArrayList<>(size);
                    for (int i = 0; i < size; i++) unlocked.add(buf.readUtf());
                    int fSize = buf.readVarInt();
                    List<String> unlockedF = new ArrayList<>(fSize);
                    for (int i = 0; i < fSize; i++) unlockedF.add(buf.readUtf());
                    int energy = buf.readVarInt();
                    boolean giant = buf.readBoolean();
                    boolean sphere = buf.readBoolean();
                    int cd = buf.readVarInt();
                    int kills = buf.readVarInt();
                    String dim = buf.readUtf();
                    int targetIdx = buf.readVarInt();
                    int anchorSize = buf.readVarInt();
                    Map<String, BlockPos> anchors = new LinkedHashMap<>(anchorSize);
                    for (int i = 0; i < anchorSize; i++) {
                        String aKey = buf.readUtf();
                        BlockPos aPos = buf.readBlockPos();
                        anchors.put(aKey, aPos);
                    }
                    UltraPlayerState s = new UltraPlayerState(
                            hero, form, unlocked, unlockedF, energy, giant, sphere, cd, kills, dim, targetIdx, anchors);
                    s.actionState = buf.readVarInt();
                    s.actionTicks = buf.readVarInt();
                    s.shieldTicks = buf.readVarInt();
                    s.riseTicks = buf.readVarInt();
                    s.beamCd = buf.readVarInt();
                    s.specialCd = buf.readVarInt();
                    s.meleeCd = buf.readVarInt();
                    s.shieldCd = buf.readVarInt();
                    s.giantCd = buf.readVarInt();
                    s.spaceSpeedGear = buf.readVarInt();
                    s.warpChargeTicks = buf.readVarInt();
                    s.comboStage = buf.readVarInt();
                    s.comboWindowTicks = buf.readVarInt();
                    s.lastQtePerfect = buf.readBoolean();
                    s.lastQteBranch = buf.readBoolean();
                    s.formSwitchCd = buf.readVarInt();
                    s.formTicksRemaining = buf.readVarInt();
                    s.formDurationMax = buf.readVarInt();
                    int heroKillSize = buf.readVarInt();
                    for (int i = 0; i < heroKillSize; i++) {
                        s.heroKaijuKills.put(buf.readUtf(), Math.max(0, buf.readVarInt()));
                    }
                    int eliteKillSize = buf.readVarInt();
                    for (int i = 0; i < eliteKillSize; i++) {
                        s.heroEliteKills.put(buf.readUtf(), Math.max(0, buf.readVarInt()));
                    }
                    float bCur = buf.readFloat();
                    float bMax = buf.readFloat();
                    s.setBarrier(bCur, bMax);
                    return s;
                }
        );

        public static final int ACTION_NONE = 0;
        public static final int ACTION_BEAM = 1;
        public static final int ACTION_MELEE_1 = 2;
        public static final int ACTION_MELEE_2 = 3;
        public static final int ACTION_SHIELD = 4;
        public static final int ACTION_SPECIAL = 5;
        public static final int ACTION_DASH_KICK = 6;
        /** V19.0 四大流派空手连续衔接 QTE 连段动作枚举 */
        public static final int ACTION_QTE_1 = 7;
        public static final int ACTION_QTE_2 = 8;
        public static final int ACTION_QTE_3 = 9;
        public static final int ACTION_QTE_4 = 10;
        public static final int ACTION_QTE_AIR = 11;
        public static final int ACTION_QTE_SPRINT = 12;

        public static boolean isQteComboAction(int act) {
            return act >= ACTION_QTE_1 && act <= ACTION_QTE_SPRINT;
        }

        public static int actionTotalDuration(int act) {
            return switch (act) {
                case ACTION_BEAM -> 32;
                case ACTION_SHIELD -> 20;
                case ACTION_SPECIAL, ACTION_DASH_KICK -> 18;
                case ACTION_QTE_1 -> 10;
                case ACTION_QTE_2 -> 11;
                case ACTION_QTE_3 -> 13;
                case ACTION_QTE_4 -> 18;
                case ACTION_QTE_AIR -> 15;
                case ACTION_QTE_SPRINT -> 13;
                default -> 12;
            };
        }

        private String heroId = "";
        private String formId = "";
        private final LinkedHashSet<String> unlockedHeroes = new LinkedHashSet<>();
        private final LinkedHashSet<String> unlockedForms = new LinkedHashSet<>();
        private int energy = MAX_ENERGY;
        private boolean giantMode = false;
        private boolean travelSphere = false;
        private int cooldownTicks = 0;
        private int formSwitchCd = 0;
        private int formTicksRemaining = 0;
        private int formDurationMax = 0;
        private int mebiusKills = 0;
        private final Map<String, Integer> heroKaijuKills = new LinkedHashMap<>();
        private final Map<String, Integer> heroEliteKills = new LinkedHashMap<>();
        private ResourceKey<Level> returnDimension = Level.OVERWORLD;
        private int cosmicTargetIndex = 1;
        private final Map<String, BlockPos> departureAnchors = new LinkedHashMap<>();

        private int actionState = ACTION_NONE;
        private int actionTicks = 0;
        private int shieldTicks = 0;
        private int riseTicks = 0;

        private int beamCd = 0;
        private int specialCd = 0;
        private int meleeCd = 0;
        private int shieldCd = 0;
        private int giantCd = 0;
        private int spaceSpeedGear = 1;
        private int warpChargeTicks = 0;
        private int comboStage = 0;
        private int comboWindowTicks = 0;
        private boolean lastQtePerfect = false;
        private boolean lastQteBranch = false;
        private transient int stuckTicks = 0;
        private transient long lastQteServerTick = -100L;
        private transient float barrierCurrent = 0.0f;
        private transient float barrierMax = 0.0f;

        private static int planetCount() {
            return Math.max(10, SpaceTravelManager.PLANETS.size());
        }

        public UltraPlayerState() {}

        public UltraPlayerState(String heroId, String formId, List<String> unlocked, List<String> unlockedForms,
                                int energy, boolean giantMode, boolean travelSphere, int cooldownTicks,
                                int mebiusKills, String returnDim, int cosmicTargetIndex) {
            this(heroId, formId, unlocked, unlockedForms, energy, giantMode, travelSphere, cooldownTicks,
                    mebiusKills, returnDim, cosmicTargetIndex, Map.of());
        }

        public UltraPlayerState(String heroId, String formId, List<String> unlocked, List<String> unlockedForms,
                                int energy, boolean giantMode, boolean travelSphere, int cooldownTicks,
                                int mebiusKills, String returnDim, int cosmicTargetIndex,
                                Map<String, BlockPos> departureAnchors) {
            this(heroId, formId, unlocked, unlockedForms, energy, giantMode, travelSphere, cooldownTicks,
                    mebiusKills, returnDim, cosmicTargetIndex, departureAnchors, 0, 0, 0);
        }

        public UltraPlayerState(String heroId, String formId, List<String> unlocked, List<String> unlockedForms,
                                int energy, boolean giantMode, boolean travelSphere, int cooldownTicks,
                                int mebiusKills, String returnDim, int cosmicTargetIndex,
                                Map<String, BlockPos> departureAnchors, int formSwitchCd,
                                int formTicksRemaining, int formDurationMax) {
            this(heroId, formId, unlocked, unlockedForms, energy, giantMode, travelSphere, cooldownTicks,
                    mebiusKills, returnDim, cosmicTargetIndex, departureAnchors, formSwitchCd,
                    formTicksRemaining, formDurationMax, Map.of(), Map.of());
        }

        public UltraPlayerState(String heroId, String formId, List<String> unlocked, List<String> unlockedForms,
                                int energy, boolean giantMode, boolean travelSphere, int cooldownTicks,
                                int mebiusKills, String returnDim, int cosmicTargetIndex,
                                Map<String, BlockPos> departureAnchors, int formSwitchCd,
                                int formTicksRemaining, int formDurationMax,
                                HeroKillCounts killCounts) {
            this(heroId, formId, unlocked, unlockedForms, energy, giantMode, travelSphere, cooldownTicks,
                    mebiusKills, returnDim, cosmicTargetIndex, departureAnchors, formSwitchCd,
                    formTicksRemaining, formDurationMax,
                    killCounts == null ? Map.of() : killCounts.total(),
                    killCounts == null ? Map.of() : killCounts.elite());
        }

        public UltraPlayerState(String heroId, String formId, List<String> unlocked, List<String> unlockedForms,
                                int energy, boolean giantMode, boolean travelSphere, int cooldownTicks,
                                int mebiusKills, String returnDim, int cosmicTargetIndex,
                                Map<String, BlockPos> departureAnchors, int formSwitchCd,
                                int formTicksRemaining, int formDurationMax,
                                Map<String, Integer> heroKaijuKills, Map<String, Integer> heroEliteKills) {
            this.heroId = heroId == null ? "" : heroId;
            this.formId = formId == null ? "" : formId;
            if (unlocked != null) this.unlockedHeroes.addAll(unlocked);
            if (unlockedForms != null) this.unlockedForms.addAll(unlockedForms);
            this.energy = Math.max(0, Math.min(MAX_ENERGY, energy));
            this.giantMode = giantMode;
            this.travelSphere = travelSphere;
            this.cooldownTicks = Math.max(0, cooldownTicks);
            this.formSwitchCd = Math.max(0, formSwitchCd);
            this.formTicksRemaining = Math.max(0, formTicksRemaining);
            this.formDurationMax = Math.max(this.formTicksRemaining, formDurationMax);
            this.mebiusKills = Math.max(0, mebiusKills);
            ResourceLocation loc = ResourceLocation.tryParse(returnDim == null ? "minecraft:overworld" : returnDim);
            this.returnDimension = ResourceKey.create(Registries.DIMENSION, loc == null ? Level.OVERWORLD.location() : loc);
            this.cosmicTargetIndex = Math.floorMod(cosmicTargetIndex, planetCount());
            if (departureAnchors != null) {
                for (Map.Entry<String, BlockPos> e : departureAnchors.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        this.departureAnchors.put(e.getKey(), e.getValue().immutable());
                    }
                }
            }
            if (heroKaijuKills != null) {
                for (Map.Entry<String, Integer> entry : heroKaijuKills.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0) {
                        this.heroKaijuKills.put(entry.getKey(), entry.getValue());
                    }
                }
            }
            if (heroEliteKills != null) {
                for (Map.Entry<String, Integer> entry : heroEliteKills.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0) {
                        this.heroEliteKills.put(entry.getKey(), entry.getValue());
                    }
                }
            }
        }

        public boolean isTransformed() {
            return !heroId.isEmpty() && UltraHeroRegistry.contains(heroId);
        }

        public UltraHeroSpec activeHero() {
            return isTransformed() ? UltraHeroRegistry.get(heroId) : null;
        }

        public UltraHeroSpec.UltraFormSpec activeForm() {
            UltraHeroSpec spec = activeHero();
            return spec == null ? null : spec.getForm(formId);
        }

        public boolean isRedTimer() {
            return isTransformed() && energy <= RED_TIMER_THRESHOLD;
        }

        public boolean isInGoldenQteWindow() {
            return comboStage >= 1 && comboStage < 4
                    && comboWindowTicks >= QTE_GOLDEN_MIN_REMAIN
                    && comboWindowTicks <= QTE_GOLDEN_MAX_REMAIN;
        }

        public String heroId() { return heroId; }
        public String formId() { return formId; }
        public Set<String> unlockedHeroes() { return Collections.unmodifiableSet(unlockedHeroes); }
        public Set<String> unlockedForms() { return Collections.unmodifiableSet(unlockedForms); }
        public int energy() { return energy; }
        public boolean giantMode() { return giantMode; }
        public boolean travelSphere() { return travelSphere; }
        public int cooldownTicks() { return cooldownTicks; }
        public int formSwitchCd() { return formSwitchCd; }
        public int formTicksRemaining() { return formTicksRemaining; }
        public int formDurationMax() { return formDurationMax; }
        public int mebiusKills() { return mebiusKills; }
        public Map<String, Integer> heroKaijuKills() { return Collections.unmodifiableMap(heroKaijuKills); }
        public Map<String, Integer> heroEliteKills() { return Collections.unmodifiableMap(heroEliteKills); }
        public int kaijuKillsFor(String heroId) { return heroId == null ? 0 : heroKaijuKills.getOrDefault(heroId, 0); }
        public int eliteKillsFor(String heroId) { return heroId == null ? 0 : heroEliteKills.getOrDefault(heroId, 0); }
        public ResourceKey<Level> returnDimension() { return returnDimension; }
        public int cosmicTargetIndex() { return Math.floorMod(cosmicTargetIndex, planetCount()); }
        public Map<String, BlockPos> departureAnchors() { return Collections.unmodifiableMap(departureAnchors); }
        public int actionState() { return actionState; }
        public int actionTicks() { return actionTicks; }
        public int shieldTicks() { return shieldTicks; }
        public int riseTicks() { return riseTicks; }
        public int beamCd() { return beamCd; }
        public int specialCd() { return specialCd; }
        public int meleeCd() { return meleeCd; }
        public int shieldCd() { return shieldCd; }
        public int giantCd() { return giantCd; }
        public int spaceSpeedGear() { return spaceSpeedGear; }
        public int warpChargeTicks() { return warpChargeTicks; }
        public int comboStage() { return comboStage; }
        public int comboWindowTicks() { return comboWindowTicks; }
        public boolean lastQtePerfect() { return lastQtePerfect; }
        public boolean lastQteBranch() { return lastQteBranch; }
        public int stuckTicks() { return stuckTicks; }
        public long lastQteServerTick() { return lastQteServerTick; }

        public void recordDepartureAnchor(ResourceKey<Level> dim, BlockPos pos) {
            if (dim != null && pos != null) {
                this.departureAnchors.put(dim.location().toString(), pos.immutable());
            }
        }

        public Optional<BlockPos> getDepartureAnchor(ResourceKey<Level> dim) {
            if (dim == null) return Optional.empty();
            return Optional.ofNullable(this.departureAnchors.get(dim.location().toString()));
        }

        public void clearDepartureAnchor(ResourceKey<Level> dim) {
            if (dim != null) {
                this.departureAnchors.remove(dim.location().toString());
            }
        }

        public void setHeroAndForm(String heroId, String formId) {
            this.heroId = heroId == null ? "" : heroId;
            this.formId = formId == null ? "" : formId;
        }

        public void unlockHero(String id) {
            if (id != null && UltraHeroRegistry.contains(id)) unlockedHeroes.add(id);
        }

        public boolean isUnlocked(String id) {
            return unlockedHeroes.contains(id);
        }

        public void unlockForm(String heroId, String formId) {
            unlockedForms.add(heroId + ":" + formId);
        }

        public boolean isFormUnlocked(String heroId, UltraHeroSpec.UltraFormSpec form) {
            UltraFormNode node = UltraFormGraph.node(heroId, form.id());
            boolean graphLocked = node != null && switch (node.type()) {
                case BOOST, FUSION, DARK -> true;
                default -> false;
            };
            if (!form.advanced() && !graphLocked) return true;
            return unlockedForms.contains(heroId + ":" + form.id());
        }

        public void setEnergy(int energy) { this.energy = Math.max(0, Math.min(MAX_ENERGY, energy)); }
        public void setGiantMode(boolean giantMode) { this.giantMode = giantMode; }
        public void setTravelSphere(boolean travelSphere) {
            this.travelSphere = travelSphere;
            if (!travelSphere) this.warpChargeTicks = 0;
        }
        public void setCooldownTicks(int cooldownTicks) { this.cooldownTicks = Math.max(0, cooldownTicks); }
        public void setFormSwitchCd(int ticks) { this.formSwitchCd = Math.max(0, ticks); }

        public void setFormContract(int remainingTicks, int durationTicks) {
            int duration = Math.max(0, durationTicks);
            this.formTicksRemaining = Math.min(Math.max(0, remainingTicks), duration);
            this.formDurationMax = duration;
        }

        public void clearFormContract() {
            this.formTicksRemaining = 0;
            this.formDurationMax = 0;
        }

        public void addMebiusKill() { this.mebiusKills++; }
        public void recordKaijuKill(String heroId, boolean elite) {
            if (heroId == null || heroId.isBlank()) return;
            heroKaijuKills.merge(heroId, 1, Integer::sum);
            if (elite) heroEliteKills.merge(heroId, 1, Integer::sum);
        }
        public void setReturnDimension(ResourceKey<Level> returnDimension) {
            if (returnDimension != null) this.returnDimension = returnDimension;
        }
        public void setCosmicTargetIndex(int idx) { this.cosmicTargetIndex = Math.floorMod(idx, planetCount()); }

        public void setAction(int state, int ticks) {
            this.actionState = state;
            this.actionTicks = Math.max(0, ticks);
        }

        public void setQteState(int stage, int windowTicks, boolean perfect, boolean branch) {
            this.comboStage = Math.max(0, Math.min(4, stage));
            this.comboWindowTicks = Math.max(0, windowTicks);
            this.lastQtePerfect = perfect;
            this.lastQteBranch = branch;
        }

        public void resetQteCombo() {
            this.comboStage = 0;
            this.comboWindowTicks = 0;
            this.lastQtePerfect = false;
            this.lastQteBranch = false;
        }

        public void setShieldTicks(int shieldTicks) { this.shieldTicks = Math.max(0, shieldTicks); }
        public void setRiseTicks(int riseTicks) { this.riseTicks = Math.max(0, riseTicks); }
        public void setBeamCd(int cd) { this.beamCd = Math.max(0, cd); }
        public void setSpecialCd(int cd) { this.specialCd = Math.max(0, cd); }
        public void setMeleeCd(int cd) { this.meleeCd = Math.max(0, cd); }
        public void setShieldCd(int cd) { this.shieldCd = Math.max(0, cd); }
        public void setGiantCd(int cd) { this.giantCd = Math.max(0, cd); }
        public void setSpaceSpeedGear(int gear) { this.spaceSpeedGear = Math.max(1, Math.min(3, gear)); }
        public void setWarpChargeTicks(int ticks) { this.warpChargeTicks = Math.max(0, ticks); }
        public void setStuckTicks(int ticks) { this.stuckTicks = Math.max(0, ticks); }
        public void setLastQteServerTick(long tick) { this.lastQteServerTick = tick; }
        public float barrierCurrent() { return barrierCurrent; }
        public float barrierMax() { return barrierMax; }
        public void setBarrier(float current, float max) {
            this.barrierMax = Float.isFinite(max) ? Math.max(0.0f, max) : 0.0f;
            this.barrierCurrent = Float.isFinite(current) ? Math.max(0.0f, current) : 0.0f;
        }
        public void clearBarrier() {
            this.barrierCurrent = 0.0f;
            this.barrierMax = 0.0f;
        }

        public boolean tickCooldowns() {
            if (beamCd > 0) beamCd--;
            if (specialCd > 0) specialCd--;
            if (meleeCd > 0) meleeCd--;
            if (shieldCd > 0) shieldCd--;
            if (giantCd > 0) giantCd--;
            boolean changed = false;
            if (formSwitchCd > 0) {
                formSwitchCd--;
                if (formSwitchCd == 0) changed = true;
            }
            if (formTicksRemaining > 0) {
                formTicksRemaining--;
                if (formTicksRemaining == 0) changed = true;
            }
            if (comboWindowTicks > 0) {
                comboWindowTicks--;
                if (comboWindowTicks == 0) {
                    comboStage = 0;
                    lastQtePerfect = false;
                    lastQteBranch = false;
                    changed = true;
                }
            }
            return changed;
        }

        public void clearTransform() {
            this.heroId = "";
            this.formId = "";
            this.giantMode = false;
            this.travelSphere = false;
            this.formSwitchCd = 0;
            this.formTicksRemaining = 0;
            this.formDurationMax = 0;
            this.actionState = ACTION_NONE;
            this.actionTicks = 0;
            this.shieldTicks = 0;
            this.riseTicks = 0;
            this.spaceSpeedGear = 1;
            this.warpChargeTicks = 0;
            this.comboStage = 0;
            this.comboWindowTicks = 0;
            this.lastQtePerfect = false;
            this.lastQteBranch = false;
            this.stuckTicks = 0;
            this.barrierCurrent = 0.0f;
            this.barrierMax = 0.0f;
        }

        public void copyFrom(UltraPlayerState other) {
            this.heroId = other.heroId;
            this.formId = other.formId;
            this.unlockedHeroes.clear();
            this.unlockedHeroes.addAll(other.unlockedHeroes);
            this.unlockedForms.clear();
            this.unlockedForms.addAll(other.unlockedForms);
            this.energy = other.energy;
            this.giantMode = other.giantMode;
            this.travelSphere = other.travelSphere;
            this.cooldownTicks = other.cooldownTicks;
            this.formSwitchCd = other.formSwitchCd;
            this.formTicksRemaining = other.formTicksRemaining;
            this.formDurationMax = other.formDurationMax;
            this.mebiusKills = other.mebiusKills;
            this.heroKaijuKills.clear();
            this.heroKaijuKills.putAll(other.heroKaijuKills);
            this.heroEliteKills.clear();
            this.heroEliteKills.putAll(other.heroEliteKills);
            this.returnDimension = other.returnDimension;
            this.cosmicTargetIndex = other.cosmicTargetIndex;
            this.departureAnchors.clear();
            this.departureAnchors.putAll(other.departureAnchors);
            this.actionState = other.actionState;
            this.actionTicks = other.actionTicks;
            this.shieldTicks = other.shieldTicks;
            this.riseTicks = other.riseTicks;
            this.beamCd = other.beamCd;
            this.specialCd = other.specialCd;
            this.meleeCd = other.meleeCd;
            this.shieldCd = other.shieldCd;
            this.giantCd = other.giantCd;
            this.spaceSpeedGear = other.spaceSpeedGear;
            this.warpChargeTicks = other.warpChargeTicks;
            this.comboStage = other.comboStage;
            this.comboWindowTicks = other.comboWindowTicks;
            this.lastQtePerfect = other.lastQtePerfect;
            this.lastQteBranch = other.lastQteBranch;
            this.barrierCurrent = other.barrierCurrent;
            this.barrierMax = other.barrierMax;
        }
    }
}
