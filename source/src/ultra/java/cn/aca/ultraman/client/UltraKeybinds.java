package cn.aca.ultraman.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

public final class UltraKeybinds {
    public static final String CATEGORY = "key.categories.aca_ultraman";

    public static final KeyMapping FORM_WHEEL = new KeyMapping(
            "key.aca_ultraman.form_wheel", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, CATEGORY);
    public static final KeyMapping FIRE_BEAM = new KeyMapping(
            "key.aca_ultraman.fire_beam", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);
    public static final KeyMapping SPECIAL_SKILL = new KeyMapping(
            "key.aca_ultraman.special_skill", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CATEGORY);
    public static final KeyMapping MELEE_STRIKE = new KeyMapping(
            "key.aca_ultraman.melee", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CATEGORY);
    public static final KeyMapping ULTRA_SHIELD = new KeyMapping(
            "key.aca_ultraman.shield", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATEGORY);
    public static final KeyMapping RED_SPHERE = new KeyMapping(
            "key.aca_ultraman.red_sphere", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);
    public static final KeyMapping COSMIC_WARP = new KeyMapping(
            "key.aca_ultraman.cosmic_warp", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);
    public static final KeyMapping TOGGLE_GIANT = new KeyMapping(
            "key.aca_ultraman.toggle_giant", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);

    private UltraKeybinds() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(FORM_WHEEL);
        event.register(FIRE_BEAM);
        event.register(SPECIAL_SKILL);
        event.register(MELEE_STRIKE);
        event.register(ULTRA_SHIELD);
        event.register(RED_SPHERE);
        event.register(COSMIC_WARP);
        event.register(TOGGLE_GIANT);
    }
}
