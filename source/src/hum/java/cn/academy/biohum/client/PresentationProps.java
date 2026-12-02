package cn.academy.biohum.client;

import cn.academy.biohum.BioHum;
import cn.academy.biohum.HumNpc;
import cn.academy.biohum.Skills;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Held media use the same bone transform as equipment. Inventory transfer stays on the server. */
final class PresentationProps {
    private static final Map<Item,ItemStack> MEDIA=new HashMap<>();

    static void draw(HumNpc npc,NpcModel model,ItemInHandRenderer renderer,PoseStack stack,
                     MultiBufferSource buffers,int light,float partial){
        var skill=activeSkill(npc,partial);
        if(skill==null)return;
        Item item=itemFor(skill.id());
        if(item==null)return;
        HumanoidArm arm=switch(skill.id()){
            case "analysis","spell_intercept","sheol_fear","orsola_reading","komoe_lesson","rimea_intelligence" -> HumanoidArm.LEFT;
            default -> HumanoidArm.RIGHT;
        };
        if(!(arm==npc.getMainArm()?npc.getMainHandItem():npc.getOffhandItem()).isEmpty())return;
        stack.pushPose();
        model.translateToHand(arm,stack);
        stack.mulPose(Axis.XP.rotationDegrees(-90));
        stack.mulPose(Axis.YP.rotationDegrees(180));
        boolean left=arm==HumanoidArm.LEFT;
        stack.translate((left?-1:1)/16f,.125,-.625);
        renderer.renderItem(npc,MEDIA.computeIfAbsent(item,ItemStack::new),
                left?ItemDisplayContext.THIRD_PERSON_LEFT_HAND:ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,left,stack,buffers,light);
        stack.popPose();
    }

    static boolean usesRemote(HumNpc npc,float partial){
        var right=npc.getMainArm()==HumanoidArm.RIGHT?npc.getMainHandItem():npc.getOffhandItem();
        var skill=activeSkill(npc,partial);
        return right.is(BioHum.MENTAL_REMOTE.get())
                ||right.isEmpty()&&skill!=null&&itemFor(skill.id())==BioHum.MENTAL_REMOTE.get();
    }

    private static Skills.Skill activeSkill(HumNpc npc,float partial){
        var skill=Skills.get(npc.technique());
        float age=npc.motionTick(npc.signatureAge()+partial);
        return skill!=null&&age>=2&&age<=skill.windup()+Math.min(8,skill.recovery())
                &&npc.abortAge()<4?skill:null;
    }

    private static Item itemFor(String skill){
        return switch(skill){
            case "mental_stop","mental_retreat","mental_assist","mental_memory" -> BioHum.MENTAL_REMOTE.get();
            case "enshuu_guidance","pattern_read_parry","ransuu_burst","judgment_report",
                 "network_triage","network_triage_care","tabigake_survey","flaw_expose_shot",
                 "seria_briefing","board_tactical_veto","sister_signal","rensa_scan",
                 "camera_flash_blind" -> BioHum.HAND_TERMINAL.get();
            case "analysis","spell_intercept","sheol_fear","orsola_reading","church_sanctuary_hymn",
                 "komoe_lesson","rimea_intelligence" -> Items.BOOK;
            case "shorthand_cast","shorthand_ice","shorthand_flare","shorthand_escape",
                 "onmyo_seal","immortal_talisman","cross_charm","miko_purify_barrier",
                 "fairytale_mirror_ward","occult_souvenir_charm" -> Items.PAPER;
            case "aim_track","aim_reacquire","whistle_redirect" -> BioHum.CRYSTAL.get();
            case "frog_doctor_care","defibrillator_shock","alchemist_rescue","yuiitsu_protocol",
                 "hallucination_clone_step","delusion_decoy_toss","antiskill_flashbang" -> Items.GLASS_BOTTLE;
            case "komoe_chalk_guard","dawn_wand","dawn_symbolic_shield","lotus_vault_strike",
                 "papal_sanctuary_repel" -> Items.BLAZE_ROD;
            case "iron_forehead_guard","wheel_barricade_slam" -> Items.SHIELD;
            case "royal_decoy_dispatch" -> Items.SPYGLASS;
            case "cleaner_spin_trip","dorm_care" -> Items.BREAD;
            case "coin_ladder","coin_bag_cushion" -> Items.GOLD_NUGGET;
            case "dvergr_forge","dainsleif_sheath_shock","krest_saw_cleave" -> Items.IRON_SWORD;
            default -> null;
        };
    }

    private PresentationProps(){}
}
