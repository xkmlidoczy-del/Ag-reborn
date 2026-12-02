package cn.academy.biohum;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One motion track for the model and the server's casting origin. */
public final class CastMotion {
    public enum Anchor { RIGHT, LEFT, BETWEEN, CHEST, GROUND, EYES, MOUTH, BACK, THIRD_HAND, RIGHT_SHOULDER }

    private record Key(float time, float[] angles) {}
    public record Style(String pattern, Anchor anchor, int tint, int accent, int core,
                        float scale, int trails, boolean quiet, String domain) {
      public boolean technical(){return "esper".equals(domain)||"technology".equals(domain);}
      public boolean ritual(){return "magic".equals(domain)||"occult".equals(domain);}
    }
    private record Clip(List<Key> keys, Style style) {}
    private static final Gson GSON = new Gson();
    private static final Map<String, Clip> CLIPS = new java.util.concurrent.ConcurrentHashMap<>();
    public static final float NODACHI_GRIP_ALONG = 9.4f;
    public static final float NODACHI_GRIP_DEPTH = -.35f;
    public static final float NODACHI_PITCH = 80f * Mth.DEG_TO_RAD;
    public static final float NODACHI_LENGTH = 22.95f;
    private static final int ROOT_X=18, ROOT_Y=19, ROOT_Z=20;

    static float clipTick(float elapsed, int actualWindup, int authoredWindup) {
        if (actualWindup <= 0 || authoredWindup <= 0 || actualWindup == authoredWindup) return elapsed;
        if (elapsed < actualWindup) return elapsed * authoredWindup / actualWindup;
        return authoredWindup + elapsed - actualWindup;
    }

    public static Style style(Skills.Skill skill) {
        return clip(skill.id()).style;
    }

    public static float[] sample(Skills.Skill skill, float ticks) {
        return sample(skill,ticks,ROOT_X);
    }

    private static float[] sample(Skills.Skill skill,float ticks,int dimensions) {
        float time = ticks / Math.max(1, skill.length());
        var keys = clip(skill.id()).keys;
        if (time <= keys.getFirst().time) return radians(keys.getFirst(),dimensions);
        if (time >= keys.getLast().time) return radians(keys.getLast(),dimensions);
        int end = 1;
        while (keys.get(end).time < time) end++;
        Key start = keys.get(end-1), finish = keys.get(end);
        float length = finish.time-start.time;
        float t = (time-start.time)/length, t2 = t*t, t3 = t2*t;
        float base = 3*t2-2*t3;
        var angles = new float[dimensions];
        for (int i=0; i<ROOT_X; i++) {
            float from = start.angles[i], to = finish.angles[i];
            float slope = (to-from)/length;
            float m0 = end>1 ? tangent(keys.get(end-2),start,i,slope) : 0;
            float m1 = end<keys.size()-1 ? tangent(finish,keys.get(end+1),i,slope) : 0;
            float value = Mth.lerp(base,from,to)+length*((t3-2*t2+t)*m0+(t3-t2)*m1);
            angles[i] = Mth.clamp(value,Math.min(from,to),Math.max(from,to))*Mth.DEG_TO_RAD;
        }
        return angles;
    }

    private static float tangent(Key start, Key end, int joint, float adjacent) {
        float slope = (end.angles[joint]-start.angles[joint])/(end.time-start.time);
        return slope*adjacent > 0 ? 2*slope*adjacent/(slope+adjacent) : 0;
    }

    private static float[] radians(Key key,int dimensions) {
        float[] result = Arrays.copyOf(key.angles,dimensions);
        for (int i=0; i<ROOT_X; i++) result[i] *= Mth.DEG_TO_RAD;
        return result;
    }

    public static float weight(float ticks, int windup, int recovery) {
        if (ticks < 0) return 0;
        float in = windup == 0 ? 1 : Mth.clamp(ticks / Math.min(4,windup),0,1);
        float out = Mth.clamp((windup+recovery-ticks) / Math.min(8,recovery),0,1);
        float x = Math.min(in,out);
        return x*x*(3-2*x);
    }

    public static float blend(Skills.Skill skill, float ticks) {
        int release=skill.windup();
        // The active sweep includes the segment into the release frame as well as follow-through.
        if (CloseCombat.isAttack(skill) && ticks>=release-1 && ticks<=release+3) return 1;
        return weight(ticks,release,skill.recovery());
    }

    public static float yaw(Vec3 from, Vec3 to, float fallback) {
        Vec3 delta=to.subtract(from);
        return delta.horizontalDistanceSqr()<1e-7 ? fallback
                : (float) (Math.atan2(-delta.x,delta.z)*Mth.RAD_TO_DEG);
    }

    public static Vec3 release(HumNpc npc, Skills.Skill skill, float yaw) {
        return world(npc, skill, aimed(npc,skill,skill.windup()), yaw);
    }

    public static Vec3 world(HumNpc npc, Skills.Skill skill, float[] angles, float yaw) {
        if(npc.suspended())return WindowlessBuilding.console(npc,yaw);
        return modelToWorld(npc,anchor(style(skill).anchor,angles,npc.profile().slim()),yaw);
    }

    static Vec3 modelToWorld(HumNpc npc,Vec3 local,float yaw) {
        // Vanilla translates the baked humanoid down from its 24-pixel standing height.
        return npc.position().add(new Vec3(local.x,1.501-local.y,-local.z)
                .scale(npc.phaseScale()*npc.getScale()).yRot(-yaw*Mth.DEG_TO_RAD));
    }

    public static float[] aimed(HumNpc npc, Skills.Skill skill, float ticks) {
        boolean stance=usesStance(skill);
        float[] angles=sample(skill,ticks,stance?ROOT_Z+1:ROOT_X);
        shapeCharacterPose(npc,skill,ticks,angles);
        float pitch=npc.castPitch()*Mth.DEG_TO_RAD;
        // Minecraft pitch is negative upward. Arm +Y (at rest) rotates towards -Z
        // when its X angle decreases. The head and the holding arm must agree.
        switch (style(skill).anchor) {
            case RIGHT, RIGHT_SHOULDER -> angles[0]+=pitch*.86f;
            case LEFT -> angles[3]+=pitch*.86f;
            case BETWEEN -> {angles[0]+=pitch*.64f;angles[3]+=pitch*.64f;}
            default -> {}
        }
        angles[6]=Mth.clamp(angles[6],-.18f,.18f);
        float rollLimit=stance?.29f:.024f;
        angles[8]=Mth.clamp(angles[8],-rollLimit,rollLimit);
        angles[9]=Mth.clamp(angles[9]+pitch*.73f,-1.22f,1.22f);
        fitStance(angles,1,npc.onGround());
        return angles;
    }

    private static void shapeCharacterPose(HumNpc npc, Skills.Skill skill, float ticks, float[] angles) {
        float phase=Mth.clamp(ticks/Math.max(1,skill.windup()),0f,1f);
        float anticipation=Mth.sin(phase*Mth.PI);
        float release=(float)Mth.smoothstep(phase);
        float recovery=Mth.clamp((ticks-skill.windup())/Math.max(1,skill.recovery()),0f,1f);
        float drive=release*(1-(float)Mth.smoothstep(recovery));
        switch(skill.id()){
            case "close_touma_strike" -> {
                // A short transfer onto the left lead leg with the right fist following the hip.
                angles[ROOT_X]+=.035f*drive;
                angles[ROOT_Z]+=.035f*anticipation-.10f*drive;
            }
            case "close_sogiita_strike" -> {
                // Load the rear leg, drop the right shoulder and plant wider through the swing.
                angles[ROOT_X]-=.060f*drive;
                angles[ROOT_Z]+=.075f*anticipation-.14f*drive;
            }
            case "close_kanzaki_strike","close_kanzaki_counter","yuisen" -> angles[ROOT_Z]-=.035f*drive;
            case "komoe_first_aid" -> angles[ROOT_Z]-=.038f*drive;
            case "railgun" -> {
                if(npc.visualTier(skill.id())>=4){
                    float coil=anticipation*anticipation;
                    angles[0]+=.40f*coil;
                    angles[3]-=.46f*coil;
                    angles[4]+=.22f*coil;
                    angles[15]+=.12f*coil;
                }
            }
            default -> {
                if(skill.id().endsWith("_flinch"))flinch(npc,skill,ticks,angles);
                else if(skill.prop().startsWith("close_evade")){
                    var movement=npc.position().subtract(npc.getPosition(0));
                    var lateral=Vec3.directionFromRotation(0,npc.castYaw()+90);
                    float side=(float)Mth.clamp(movement.dot(lateral)*10,-1,1)*drive;
                    angles[7]+=.34f*side;
                    angles[8]+=.24f*side;
                    angles[14]+=.22f*side;
                    angles[17]+=.22f*side;
                    angles[ROOT_X]+=.09f*side;
                }else if (skill.id().startsWith("close_")&&CloseCombat.isAttack(skill)){
                    shapeCloseFamily(npc,skill,angles,anticipation,drive);
                }
            }
        }
    }

    private static void shapeCloseFamily(HumNpc npc,Skills.Skill skill,float[] angles,float load,float drive) {
        switch(skill.prop()){
            case "close_jab" -> {
                switch(npc.characterId){
                    case "kihara_amata","kinuhata","yomikawa","silvia","thor","kumokawa_maria" -> {
                        angles[3]-=.18f*load;
                        angles[5]-=.12f*load;
                        angles[12]+=.17f*drive;
                        angles[15]-=.24f*drive;
                        angles[ROOT_Z]-=.05f*drive;
                    }
                    default -> {
                        angles[3]-=.26f*load;
                        angles[4]+=.14f*load;
                        angles[14]+=.10f*drive;
                        angles[17]-=.10f*drive;
                    }
                }
            }
            case "close_butt","close_staff","close_thrust" -> {
                // Support the long weapon with the free arm and step behind the line of attack.
                angles[3]-=.28f*drive;
                angles[4]-=.16f*drive;
                angles[5]+=.08f*drive;
                angles[15]-=.17f*drive;
            }
            case "close_sabre","close_royal","close_flame" -> {
                angles[5]-=.30f*drive;
                angles[12]-=.17f*drive;
                angles[15]+=.13f*drive;
            }
            case "close_heavy" -> {
                angles[3]-=.24f*load;
                angles[6]+=.10f*load;
                angles[8]-=.11f*drive;
                angles[14]+=.12f*drive;
                angles[17]-=.12f*drive;
                angles[ROOT_Z]-=.055f*drive;
            }
            default -> {}
        }
    }

    private static void flinch(HumNpc npc,Skills.Skill skill,float ticks,float[] angles) {
        float time=Mth.clamp(ticks/Math.max(1,skill.length()),0f,1f);
        float hit=1-(float)Mth.smoothstep(time);
        float side=npc.hitSide(), front=npc.hitFront();
        var reaction=Skills.get("close_"+npc.characterId+"_react");
        boolean armed=reaction!=null&&reaction.prop().startsWith("close_guard")
                &&!reaction.prop().endsWith("_jab");
        boolean trained=CloseCombat.hasAttack(npc)&&CloseCombat.allowsCloseStrike(npc);
        boolean highPower=npc.visualTier(skill.id())>=6;
        float deflection=armed?.73f:highPower?.60f:1f;
        float brace=(.5f+.5f*front)*hit;
        // A protected weapon hand, braced fists, and an unarmed cover have different silhouettes.
        angles[0]=Mth.lerp(hit,angles[0],armed?-.33f:trained?-.77f:-.93f-.23f*side);
        angles[3]=Mth.lerp(hit,angles[3],armed?-.64f:trained?-.92f:-.93f+.23f*side);
        angles[2]+=(armed?.03f:.18f)*brace;
        angles[5]-=(armed?.08f:.19f)*brace;
        angles[6]-=.20f*front*hit*deflection;
        angles[7]+=.30f*side*hit*deflection;
        angles[8]+=.24f*side*hit*deflection;
        angles[9]+=.24f*front*hit;
        angles[10]-=.18f*side*hit;
        angles[11]-=.14f*side*hit;
        angles[12]+=(trained?.13f:.24f)*front*hit;
        angles[15]-=(trained?.14f:.20f)*front*hit;
        angles[14]+=.12f*side*hit;
        angles[17]+=.12f*side*hit;
        angles[ROOT_X]+=.045f*side*hit*deflection;
        angles[ROOT_Z]+=.040f*front*hit*deflection;
    }

    public static boolean usesStance(Skills.Skill skill) {
        return switch(skill.id()){
            case "close_touma_strike","close_sogiita_strike","close_kanzaki_strike","close_kanzaki_counter",
                 "yuisen","komoe_first_aid" -> true;
            default -> skill.id().endsWith("_flinch")||skill.prop().startsWith("close_evade")
                    ||skill.id().startsWith("close_")&&CloseCombat.isAttack(skill);
        };
    }

    /** Keeps the lower of the two soles at standing height while the other leg steps. */
    public static void fitStance(float[] angles,float blend,boolean grounded) {
        if(angles.length<=ROOT_Z)return;
        angles[ROOT_X]*=blend;
        angles[ROOT_Z]*=blend;
        float sole=Math.max(Mth.cos(angles[12])*Mth.cos(angles[14]),Mth.cos(angles[15])*Mth.cos(angles[17]));
        angles[ROOT_Y]=grounded?.75f*(1-sole):0;
    }

    public static Vec3 stanceOffset(float[] angles) {
        return angles.length>ROOT_Z?new Vec3(angles[ROOT_X],angles[ROOT_Y],angles[ROOT_Z]):Vec3.ZERO;
    }

    public static Vec3 anchor(Anchor anchor, float[] angles, boolean slim) {
        return switch (anchor) {
            case RIGHT -> hand(angles,slim,true);
            case LEFT -> hand(angles,slim,false);
            case BETWEEN -> hand(angles,slim,true).lerp(hand(angles,slim,false),.5);
            case CHEST -> upperBody(angles,new Vec3(0,.34,-.18));
            case GROUND -> new Vec3(0,1.47,-.48);
            case EYES -> face(angles,-.24);
            case MOUTH -> face(angles,-.115);
            case BACK -> upperBody(angles,new Vec3(0,.21,.22));
            case THIRD_HAND -> upperBody(angles,new Vec3(-.38,-.21,-.22));
            case RIGHT_SHOULDER -> shoulder(angles,slim,true).add(0,.06,-.10);
        };
    }

    private static Vec3 face(float[] angles, double height) {
        var point = new Vector3f(0,(float)height,-.26f);
        new Quaternionf().rotationZYX(angles[11],angles[10],angles[9]).transform(point);
        return upperBody(angles,Vec3.ZERO).add(point.x,point.y,point.z);
    }

    private static Vec3 hand(float[] angles, boolean slim, boolean right) {
        return armPoint(angles,slim,right,9.4f,-.35f);
    }

    static Vec3 armPoint(float[] angles,boolean slim,boolean right,float along,float depth) {
        int i = right ? 0 : 3;
        var tip = new Vector3f(0,along/16f,depth/16f);
        new Quaternionf().rotationZYX(angles[i+2],angles[i+1],angles[i]).transform(tip);
        return shoulder(angles,slim,right).add(tip.x,tip.y,tip.z);
    }

    static Vec3 nodachiTip(float[] angles, boolean slim){
        return armPoint(angles,slim,true,NODACHI_GRIP_ALONG+Mth.sin(NODACHI_PITCH)*NODACHI_LENGTH,
                NODACHI_GRIP_DEPTH-Mth.cos(NODACHI_PITCH)*NODACHI_LENGTH);
    }

    public static Vec3 shoulder(float[] angles, boolean slim, boolean right) {
        return upperBody(angles,new Vec3((right?-5:5)/16.0,(slim?2.5:2)/16.0,0));
    }

    public static Vec3 upperBody(float[] angles, Vec3 modelPoint) {
        var point=new Vector3f((float)modelPoint.x,(float)modelPoint.y-.72f,(float)modelPoint.z);
        new Quaternionf().rotationZYX(angles[8],angles[7],angles[6]).transform(point);
        return new Vec3(point.x,point.y+.72,point.z).add(stanceOffset(angles));
    }

    private static Clip clip(String id) {
        return CLIPS.computeIfAbsent(id,key->{
            try (var in=CastMotion.class.getResourceAsStream("/assets/acabiohum/motions/"+key+".json")) {
                if (in==null) throw new IllegalStateException("Missing cast motion "+key);
                var clip=GSON.fromJson(new InputStreamReader(in,StandardCharsets.UTF_8),Clip.class);
                if (clip.style==null || clip.keys==null || clip.keys.size()<2) {
                    throw new IllegalStateException("Invalid cast motion "+key);
                }
                return clip;
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    /** Client-readable live hand socket in world space at a given cast tick & body yaw. */
    public static Vec3 handWorld(HumNpc npc, Skills.Skill skill, float ticks, boolean right, float yaw) {
        if (npc.suspended()) return WindowlessBuilding.console(npc, yaw);
        float[] angles = skill != null ? aimed(npc, skill, ticks) : new float[18];
        return modelToWorld(npc, hand(angles, npc.profile().slim(), right), yaw);
    }

    /** Client-readable live weapon tip (e.g., Saten's aluminum bat or Kanzaki's Nodachi) extending from the hand socket. */
    public static Vec3 weaponTipWorld(HumNpc npc, Skills.Skill skill, float ticks, boolean right, float reachPixels, float yaw) {
        if (npc.suspended()) return WindowlessBuilding.console(npc, yaw);
        float[] angles = skill != null ? aimed(npc, skill, ticks) : new float[18];
        Vec3 tipLocal = right&&npc.characterId.equals("kanzaki") ? nodachiTip(angles,npc.profile().slim())
                : armPoint(angles, npc.profile().slim(), right, 9.4f + reachPixels * 0.35f, -0.35f - reachPixels * 0.92f);
        return modelToWorld(npc, tipLocal, yaw);
    }

    /** Client-readable waist scabbard mouth (e.g., Kanzaki's left-hip Seven-Sky-Seven-Slashes iaido sheath). */
    public static Vec3 hipSheathWorld(HumNpc npc, Skills.Skill skill, float ticks, boolean leftSide, float yaw) {
        float[] angles = skill != null ? aimed(npc, skill, ticks) : new float[18];
        Vec3 hipLocal = upperBody(angles, new Vec3(leftSide ? 0.24 : -0.24, 0.74, -0.10));
        return modelToWorld(npc, hipLocal, yaw);
    }

    private CastMotion() {}
}
