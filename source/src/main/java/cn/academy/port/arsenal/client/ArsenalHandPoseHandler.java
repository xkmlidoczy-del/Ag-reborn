package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.item.ArsenalGeoItem;
import java.util.Set;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/**
 * Dynamically poses the player's holding arm(s) in third-person for Arsenal firearms, shields & staves
 * without conflicting with GeckoLib's GeoItem IClientItemExtensions registration.
 */
public final class ArsenalHandPoseHandler {
    private static final Set<String> TWO_HAND_RIFLES = Set.of(
            "portal_gun", "five_over_rail", "singularity_cannon", "gatling_buddha",
            "pulse_rifle", "gravity_gun", "laser_multitool", "terrain_leveler",
            "hf_saw", "mag_picker", "agr_beam", "rocket_jumper", "plasma_drill",
            "phase_deconstructor"
    );

    private static final Set<String> ONE_HAND_PISTOLS = Set.of(
            "coil_pistol", "wire_netgun", "nano_medgun", "holo_builder",
            "engineer_welder", "mag_grapple", "bat_grapple", "small_light",
            "megaphone", "web_shooter"
    );

    private static final Set<String> SHIELD_ITEMS = Set.of(
            "riot_shield", "funny_shield", "vibranium_shield", "sage_mirror", "mirage_mirror"
    );

    private static final Set<String> GREATSWORD_CASTERS = Set.of(
            "lightsaber", "excalibur", "ascalon_sword", "phase_cleaver", "dark_moon_gs",
            "rebellion_sword", "blasting_rod", "original_grimoire", "lotus_wand",
            "alchemy_architect", "ice_wand", "elder_wand"
    );

    private ArsenalHandPoseHandler() {}

    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        var model = event.getRenderer().getModel();
        if (player == null || model == null) return;

        boolean rightMain = player.getMainArm() == HumanoidArm.RIGHT;
        ItemStack rightStack = rightMain ? player.getItemInHand(InteractionHand.MAIN_HAND) : player.getItemInHand(InteractionHand.OFF_HAND);
        ItemStack leftStack = rightMain ? player.getItemInHand(InteractionHand.OFF_HAND) : player.getItemInHand(InteractionHand.MAIN_HAND);

        HumanoidModel.ArmPose rPose = resolvePose(player, rightStack, rightMain ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, false);
        HumanoidModel.ArmPose lPose = resolvePose(player, leftStack, rightMain ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, true);

        if (rPose != null) model.rightArmPose = rPose;
        if (lPose != null) model.leftArmPose = lPose;
    }

    private static HumanoidModel.ArmPose resolvePose(Player player, ItemStack stack, InteractionHand hand, boolean isLeft) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ArsenalGeoItem)) return null;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();

        if (TWO_HAND_RIFLES.contains(id)) {
            return HumanoidModel.ArmPose.CROSSBOW_HOLD;
        }
        if (ONE_HAND_PISTOLS.contains(id)) {
            return HumanoidModel.ArmPose.BOW_AND_ARROW;
        }
        if (SHIELD_ITEMS.contains(id)) {
            if ((player.isUsingItem() && player.getUsedItemHand() == hand) || hand == InteractionHand.OFF_HAND) {
                return HumanoidModel.ArmPose.BLOCK;
            }
            return HumanoidModel.ArmPose.ITEM;
        }
        if (GREATSWORD_CASTERS.contains(id) && player.isUsingItem() && player.getUsedItemHand() == hand) {
            return HumanoidModel.ArmPose.BOW_AND_ARROW;
        }
        return null;
    }
}
