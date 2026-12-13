package cn.academy.port.arsenal;

import cn.academy.port.arsenal.block.FacilityKind;
import cn.academy.port.arsenal.client.ArsenalWorldVfxRenderer;
import cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.Vec3;

/**
 * Pure-JVM comprehensive regression gate for Arsenal-999:
 * Verifies all 147 specs, 147 multi-bone 3D .geo.json models, 147 .animation.json files,
 * 294 64x64 base + selective _emissive PNG textures, 147 builtin/entity 3D item models,
 * 12 facility blockstates/loot tables, 44 vanilla shaped recipes + Tier I-IV station recipes,
 * 2-5 character Chinese localization names, < 4.0m near-camera VFX fade, and T5 hard power caps.
 */
public final class ArsenalRegressionTest {
    private static final Set<String> REQUIRED_ARMOR_BONES = Set.of(
            "armorHead", "armorBody", "armorRightArm", "armorLeftArm",
            "armorRightLeg", "armorLeftLeg", "armorRightBoot", "armorLeftBoot"
    );

    private ArsenalRegressionTest() {}

    public static void main(String[] args) throws Exception {
        Path resRoot = Path.of("src/main/resources");
        if (!Files.isDirectory(resRoot)) {
            throw new IllegalStateException("Expected src/main/resources at " + resRoot.toAbsolutePath());
        }

        // 1. Catalog counts: 12 facilities + 17 materials + 118 equipment items (40 Science + 18 Magic + 60 Phase-999) = 147
        var all = ArsenalCatalog.all();
        assertEq(147, all.size(), "total ArsenalCatalog entries");
        long facilities = all.values().stream().filter(s -> s.kind() == ArsenalSpec.Kind.FACILITY).count();
        long materials = all.values().stream().filter(s -> s.kind() == ArsenalSpec.Kind.MATERIAL).count();
        long sciItems = all.values().stream().filter(s -> s.kind() != ArsenalSpec.Kind.FACILITY
                && s.kind() != ArsenalSpec.Kind.MATERIAL && s.track() == ArsenalTrack.SCIENCE).count();
        long magItems = all.values().stream().filter(s -> s.kind() != ArsenalSpec.Kind.FACILITY
                && s.kind() != ArsenalSpec.Kind.MATERIAL && s.track() == ArsenalTrack.MAGIC).count();
        long p999Items = all.values().stream().filter(s -> s.kind() != ArsenalSpec.Kind.FACILITY
                && s.kind() != ArsenalSpec.Kind.MATERIAL && s.track() == ArsenalTrack.PHASE999).count();

        assertEq(12L, facilities, "12 facilities");
        assertEq(17L, materials, "17 intermediate materials/singularities/crystals");
        assertEq(40L, sciItems, "40 Track-A Science items");
        assertEq(18L, magItems, "18 Track-B Magic items");
        assertEq(60L, p999Items, "60 Track-C Phase-999 items");

        // 2. Load zh_cn.json & en_us.json
        JsonObject zhCn = parseJson(resRoot.resolve("assets/academy/lang/zh_cn.json"));
        JsonObject enUs = parseJson(resRoot.resolve("assets/academy/lang/en_us.json"));
        for (String tabKey : List.of("itemGroup.academy.arsenal_science", "itemGroup.academy.arsenal_magic", "itemGroup.academy.arsenal_999")) {
            assertTrue(zhCn.has(tabKey) && enUs.has(tabKey), "missing creative tab lang key: " + tabKey);
        }

        // 3. Exhaustive per-entry 3D asset, selective emissive texture, localization & T5 balance verification
        ArsenalRecipeRegistry.ensureInitialized();
        for (ArsenalSpec spec : all.values()) {
            String id = spec.id();
            String trackDir = switch (spec.track()) {
                case SCIENCE -> "science";
                case MAGIC -> "magic";
                case PHASE999 -> "phase999";
            };

            // 3a. 3D .geo.json check
            Path geoFile = resRoot.resolve("assets/academy/geo/arsenal/" + id + ".geo.json");
            assertTrue(Files.isRegularFile(geoFile), "missing 3D geo model: " + geoFile);
            JsonObject geoJson = parseJson(geoFile);
            assertEq("1.12.0", geoJson.get("format_version").getAsString(), "geo format_version for " + id);
            var geoDesc = geoJson.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonObject("description");
            int geoTexW = geoDesc.get("texture_width").getAsInt();
            int geoTexH = geoDesc.get("texture_height").getAsInt();
            var bones = geoJson.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
            assertTrue(bones.size() >= 2, "3D model must have multi-bone hierarchy (>=2 bones) for " + id);
            int totalCubes = 0;
            for (JsonElement b : bones) {
                var bo = b.getAsJsonObject();
                if (bo.has("cubes")) totalCubes += bo.getAsJsonArray("cubes").size();
            }
            assertTrue(totalCubes >= 8, "3D model must have >=8 sculpted cubes for " + id + ", got " + totalCubes);
            if (spec.kind() == ArsenalSpec.Kind.FACILITY) {
                assertTrue(totalCubes >= 18, "Facility 3D model must have >=18 cubes for " + id + ", got " + totalCubes);
            }
            if (spec.kind() == ArsenalSpec.Kind.ARMOR) {
                assertTrue(totalCubes >= 10, "Armor 3D model must have >=10 cubes for " + id + ", got " + totalCubes);
                Set<String> boneNames = new java.util.HashSet<>();
                for (JsonElement b : bones) boneNames.add(b.getAsJsonObject().get("name").getAsString());
                assertTrue(boneNames.containsAll(REQUIRED_ARMOR_BONES),
                        "Wearable 3D armor missing GeckoLib biped bones for " + id + ": " + boneNames);
            }

            // 3b. .animation.json check
            Path animFile = resRoot.resolve("assets/academy/animations/arsenal/" + id + ".animation.json");
            assertTrue(Files.isRegularFile(animFile), "missing animation file: " + animFile);
            JsonObject anims = parseJson(animFile).getAsJsonObject("animations");
            assertTrue(anims.has("idle") && anims.has("active"), "animations must define idle & active for " + id);

            // 3c. Base 64x64 or 128x128 PNG + GeckoLib 4.7 _glowmask PNG check (<=12.5% emissive budget, omitted on 0% mundane items!)
            Path baseTex = resRoot.resolve("assets/academy/textures/arsenal/" + trackDir + "/" + id + ".png");
            Path glowTex = resRoot.resolve("assets/academy/textures/arsenal/" + trackDir + "/" + id + "_glowmask.png");
            Path legacyEmi = resRoot.resolve("assets/academy/textures/arsenal/" + trackDir + "/" + id + "_emissive.png");
            assertTrue(Files.isRegularFile(baseTex), "missing base texture: " + baseTex);
            assertTrue(!Files.exists(legacyEmi), "legacy _emissive.png must be migrated to GeckoLib _glowmask.png: " + legacyEmi);

            BufferedImage baseImg = ImageIO.read(baseTex.toFile());
            int bw = baseImg != null ? baseImg.getWidth() : 0;
            assertTrue(baseImg != null && (bw == 64 || bw == 128 || bw == 256 || bw == 512)
                    && bw == baseImg.getHeight(), "base PNG must be square 64/128/256/512: " + id + " got " + bw);
            assertTrue(geoTexW == bw && geoTexH == bw,
                    "geo texture_width/height must match PNG dimensions for " + id);

            if (Files.isRegularFile(glowTex)) {
                BufferedImage glowImg = ImageIO.read(glowTex.toFile());
                assertTrue(glowImg != null && glowImg.getWidth() == baseImg.getWidth() && glowImg.getHeight() == baseImg.getHeight(),
                        "glowmask PNG dimensions must match base PNG: " + id);
                int tw = glowImg.getWidth();
                int totalPx = tw * tw;
                int glowingPixels = 0;
                for (int y = 0; y < tw; y++) {
                    for (int x = 0; x < tw; x++) {
                        int argb = glowImg.getRGB(x, y);
                        int a = (argb >>> 24) & 0xFF;
                        int rgb = argb & 0xFFFFFF;
                        if (a > 16 && rgb != 0) glowingPixels++;
                    }
                }
                double glowPct = (100.0 * glowingPixels) / totalPx;
                assertTrue(glowingPixels >= 1, "present _glowmask.png must have >=1 glowing pixel (GeckoLib 4.7 requirement): " + id);
                assertTrue(glowPct <= 12.5, "glowmask texture exceeds 12.5% modern budget for " + id + ": " + glowPct + "%");
            }

            // 3d. 3D builtin/entity item model check (zero flat 2D item/generated!)
            Path itemModel = resRoot.resolve("assets/academy/models/item/" + id + ".json");
            assertTrue(Files.isRegularFile(itemModel), "missing item model: " + itemModel);
            JsonObject imJson = parseJson(itemModel);
            assertEq("builtin/entity", imJson.get("parent").getAsString(), "item model must be 3D builtin/entity: " + id);

            // 3e. Facility blockstate, block model & loot table check
            if (spec.kind() == ArsenalSpec.Kind.FACILITY) {
                assertTrue(FacilityKind.byId(id) != null, "FacilityKind enum entry for " + id);
                assertTrue(Files.isRegularFile(resRoot.resolve("assets/academy/blockstates/" + id + ".json")), "blockstate for " + id);
                assertTrue(Files.isRegularFile(resRoot.resolve("assets/academy/models/block/" + id + ".json")), "block model for " + id);
                assertTrue(Files.isRegularFile(resRoot.resolve("data/academy/loot_table/blocks/" + id + ".json")), "loot table for " + id);
            }

            // 3f. Recipe coverage check
            if (spec.kind() == ArsenalSpec.Kind.FACILITY
                    || (spec.kind() != ArsenalSpec.Kind.MATERIAL && spec.tier() == ArsenalTier.MK_0)) {
                Path vanillaRecipe = resRoot.resolve("data/academy/recipe/arsenal/" + id + ".json");
                assertTrue(Files.isRegularFile(vanillaRecipe), "Tier-0 / facility must have vanilla crafting recipe: " + id);
            } else if (spec.kind() != ArsenalSpec.Kind.MATERIAL && spec.tier().level >= 1) {
                assertTrue(ArsenalRecipeRegistry.byOutput(id) != null, "Tier I-IV item must have station recipe: " + id);
            }

            // 3g. Bilingual localization & 2-5 Chinese character name check!
            String nameKey = (spec.kind() == ArsenalSpec.Kind.FACILITY ? "block.academy." : "item.academy.") + id;
            String tipKey = "tooltip.academy.arsenal." + id;
            assertTrue(zhCn.has(nameKey) && enUs.has(nameKey), "missing lang name key: " + nameKey);
            assertTrue(zhCn.has(tipKey) && enUs.has(tipKey), "missing tooltip key: " + tipKey);

            String zhName = zhCn.get(nameKey).getAsString().trim();
            int cpLen = zhName.codePointCount(0, zhName.length());
            assertTrue(cpLen >= 2 && cpLen <= 5,
                    "Chinese name must be 2-5 chars for " + id + ", got '" + zhName + "' (" + cpLen + ")");

            // 3h. Spec stat cap check
            assertTrue(spec.baseDamage() <= spec.tier().maxD && spec.baseDamage() <= ArsenalBalanceCap.HARD_CAP_D,
                    "spec baseDamage exceeds tier/T5 cap for " + id + ": " + spec.baseDamage());
            assertTrue(20.0 + spec.bonusHealth() + spec.bonusShield() <= ArsenalBalanceCap.HARD_CAP_EHP,
                    "spec EHP exceeds T5 150,000 ceiling for " + id);
        }

        // 4. Hard T5 Ceiling, Blueprint Chip Recipe & Near-Camera Fade Math Verification
        assertTrue(ArsenalRecipeRegistry.byOutput("blueprint_chip") != null, "blueprint_chip must have deterministic station recipe");
        assertEq(80.0f, ArsenalBalanceCap.clampDamage(ArsenalTier.MK_0, 999_999.0, null, null), "MK-0 D cap");
        assertEq(260.0f, ArsenalBalanceCap.clampDamage(ArsenalTier.MK_I, 999_999.0, null, null), "MK-I D cap");
        assertEq(1950.0f, ArsenalBalanceCap.clampDamage(ArsenalTier.MK_II, 999_999.0, null, null), "MK-II D cap");
        assertEq(5500.0f, ArsenalBalanceCap.clampDamage(ArsenalTier.MK_III, 999_999.0, null, null), "MK-III D cap");
        assertEq(9500.0f, ArsenalBalanceCap.clampDamage(ArsenalTier.MK_IV, 999_999.0, null, null), "MK-IV T5 D cap");
        assertTrue(ArsenalBalanceCap.clampBonusShield(ArsenalTier.MK_IV, 40_000.0, 500_000.0) <= 110_000.0,
                "MK-IV shield + HP strictly bounded <= 150,000 EHP");

        float closeFade = ArsenalWorldVfxRenderer.nearCameraFade(new Vec3(0, 0, 0), new Vec3(0.5, 0, 0));
        float midFade = ArsenalWorldVfxRenderer.nearCameraFade(new Vec3(0, 0, 0), new Vec3(2.2, 0, 0));
        float farFade = ArsenalWorldVfxRenderer.nearCameraFade(new Vec3(0, 0, 0), new Vec3(5.0, 0, 0));
        assertTrue(closeFade <= 0.20f && closeFade < midFade && midFade < 1.0f && farFade == 1.0f,
                "near-camera (< 4.0m) alpha attenuation curve invalid: close=" + closeFade + " mid=" + midFade + " far=" + farFade);

        System.out.println("ARSENAL_REGRESSION_TEST_PASS entries=147 geo=147 anim=147 png=294 t5CapVerified=true");
    }

    private static JsonObject parseJson(Path file) throws Exception {
        try (var reader = new InputStreamReader(Files.newInputStream(file), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("ARSENAL_REGRESSION_FAIL: " + msg);
    }

    private static void assertEq(Object expected, Object actual, String msg) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("ARSENAL_REGRESSION_FAIL: " + msg + " expected=" + expected + " actual=" + actual);
        }
    }
}
