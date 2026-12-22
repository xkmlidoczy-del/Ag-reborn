package dev.lenovo.godzilla;

import dev.lenovo.godzilla.entity.KaijuDefinition;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** Shared completeness checks keep batch-built creatures from failing when assets are absent. */
public final class KaijuResources {
    private KaijuResources() {}

    public static List<String> requiredPaths(KaijuDefinition definition) {
        String id = definition.id();
        return List.of(
                "geo/kaiju/" + id + ".geo.json",
                "animations/kaiju/" + id + ".animation.json",
                "textures/entity/kaiju/" + id + ".png",
                "textures/entity/kaiju/" + id + "_emissive.png");
    }

    /** Check the resources packaged in the mod, safe to call on a dedicated server. */
    public static List<String> missingFromMod(KaijuDefinition definition) {
        List<String> missing = new ArrayList<>();
        ClassLoader loader = GodzillaMod.class.getClassLoader();
        for (String path : requiredPaths(definition)) {
            String classpathPath = "assets/" + GodzillaMod.MOD_ID + "/" + path;
            try (InputStream stream = loader.getResourceAsStream(classpathPath)) {
                if (stream == null) {
                    missing.add(path);
                }
            } catch (IOException exception) {
                missing.add(path);
            }
        }
        return List.copyOf(missing);
    }

    /** Check resources after normal Minecraft resource-pack resolution on the client. */
    public static List<String> missingFrom(ResourceManager manager, KaijuDefinition definition) {
        List<String> missing = new ArrayList<>();
        for (String path : requiredPaths(definition)) {
            if (manager.getResource(ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, path)).isEmpty()) {
                missing.add(path);
            }
        }
        return List.copyOf(missing);
    }

    public static boolean isPackaged(KaijuDefinition definition) {
        return missingFromMod(definition).isEmpty();
    }
}
