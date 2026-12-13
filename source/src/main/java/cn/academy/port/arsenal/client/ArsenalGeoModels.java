package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalCatalog;
import cn.academy.port.arsenal.ArsenalSpec;
import cn.academy.port.arsenal.ArsenalTrack;
import cn.academy.port.arsenal.block.ArsenalFacilityBlockEntity;
import cn.academy.port.arsenal.block.FacilityKind;
import java.util.Locale;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;

/**
 * Unified GeckoLib 4.7 model locators for all 147 Arsenal 3D models, textures (+ AutoGlowing _emissive), and animations.
 */
public final class ArsenalGeoModels {
    private ArsenalGeoModels() {}

    public static String trackFolder(ArsenalTrack track) {
        return switch (track) {
            case SCIENCE -> "science";
            case MAGIC -> "magic";
            case PHASE999 -> "phase999";
        };
    }

    public static ResourceLocation geoPath(String id) {
        return ResourceLocation.fromNamespaceAndPath("academy", "geo/arsenal/" + id + ".geo.json");
    }

    public static ResourceLocation texPath(ArsenalTrack track, String id) {
        return ResourceLocation.fromNamespaceAndPath("academy",
                "textures/arsenal/" + trackFolder(track) + "/" + id + ".png");
    }

    public static ResourceLocation animPath(String id) {
        return ResourceLocation.fromNamespaceAndPath("academy", "animations/arsenal/" + id + ".animation.json");
    }

    public static <T extends GeoAnimatable> GeoModel<T> forSpec(ArsenalSpec spec) {
        final ResourceLocation geo = geoPath(spec.id());
        final ResourceLocation tex = texPath(spec.track(), spec.id());
        final ResourceLocation anim = animPath(spec.id());
        return new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(T animatable) {
                return geo;
            }

            @Override
            public ResourceLocation getTextureResource(T animatable) {
                return tex;
            }

            @Override
            public ResourceLocation getAnimationResource(T animatable) {
                return anim;
            }
        };
    }

    public static <T extends GeoAnimatable> GeoModel<T> dynamicByVisualId(Function<T, String> idExtractor, String fallbackId) {
        return new GeoModel<>() {
            private String resolveDedicatedEntity(T animatable) {
                String raw = idExtractor.apply(animatable);
                if (raw == null || raw.isEmpty()) return null;
                String clean = raw.toLowerCase(Locale.ROOT).replace("academy:", "");
                return ("astral_wolf".equals(clean) || "shadow_clone".equals(clean)) ? clean : null;
            }

            private ArsenalSpec resolve(T animatable) {
                String raw = idExtractor.apply(animatable);
                if (raw != null && !raw.isEmpty()) {
                    String clean = raw.toLowerCase(Locale.ROOT).replace("academy:", "");
                    ArsenalSpec found = ArsenalCatalog.get(clean);
                    if (found != null) return found;
                }
                ArsenalSpec fb = ArsenalCatalog.get(fallbackId);
                return fb != null ? fb : ArsenalCatalog.all().values().iterator().next();
            }

            @Override
            public ResourceLocation getModelResource(T animatable) {
                String ded = resolveDedicatedEntity(animatable);
                return ded != null ? geoPath(ded) : geoPath(resolve(animatable).id());
            }

            @Override
            public ResourceLocation getTextureResource(T animatable) {
                String ded = resolveDedicatedEntity(animatable);
                if (ded != null) return texPath(ArsenalTrack.PHASE999, ded);
                ArsenalSpec spec = resolve(animatable);
                return texPath(spec.track(), spec.id());
            }

            @Override
            public ResourceLocation getAnimationResource(T animatable) {
                String ded = resolveDedicatedEntity(animatable);
                return ded != null ? animPath(ded) : animPath(resolve(animatable).id());
            }
        };
    }

    public static GeoModel<ArsenalFacilityBlockEntity> facilityModel() {
        return new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(ArsenalFacilityBlockEntity be) {
                FacilityKind k = be.kind();
                return geoPath(k.id);
            }

            @Override
            public ResourceLocation getTextureResource(ArsenalFacilityBlockEntity be) {
                FacilityKind k = be.kind();
                return texPath(k.track, k.id);
            }

            @Override
            public ResourceLocation getAnimationResource(ArsenalFacilityBlockEntity be) {
                FacilityKind k = be.kind();
                return animPath(k.id);
            }
        };
    }
}
