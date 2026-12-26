package cn.academy.biohum.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.loading.json.raw.Model;
import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;
import software.bernie.geckolib.util.RenderUtil;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Authored Story YSM v36 boutique cubes and UVs driven by ACA's six core joints plus lightweight
 * secondary inertia sway (hair, skirts, capes, ribbons, coat hems) and expression projection.
 */
final class StoryYsmMesh {
    private static final float PLAYER_FOOT = 24f / 16f;
    private static final float CAST_GRIP_Y = 9.4f / 16f;
    private static final float CAST_GRIP_Z = -.35f / 16f;
    private static final float SHEATH_X = 5f / 16f;
    private static final float SHEATH_Y = 10f / 16f;
    private static final int EMISSIVE_LIGHT = LightTexture.FULL_BRIGHT;

    private enum Joint {
        BODY("Body"), HEAD("Head"), RIGHT_ARM("RightArm"), LEFT_ARM("LeftArm"),
        RIGHT_LEG("RightLeg"), LEFT_LEG("LeftLeg");

        final String bone;

        Joint(String bone) { this.bone = bone; }

        ModelPart part(NpcModel model) {
            return switch (this) {
                case BODY -> model.body;
                case HEAD -> model.head;
                case RIGHT_ARM -> model.rightArm;
                case LEFT_ARM -> model.leftArm;
                case RIGHT_LEG -> model.rightLeg;
                case LEFT_LEG -> model.leftLeg;
            };
        }
    }

    private enum Detail {
        BODY(false),
        EYES_OPEN(false),
        EYES_CLOSED(false),
        SMILE_LID(false),
        MOUTH_REST(false),
        MOUTH_SMILE(false),
        MOUTH_ANGRY(false),
        BACK_SWORD(false),
        GLOW(true),
        GLOW_EYES_OPEN(true),
        GLOW_ACTIVE(true),
        HIDDEN(false);

        final boolean emissive;

        Detail(boolean emissive) {
            this.emissive = emissive;
        }

        static Detail of(String role, String bone, Detail inherited) {
            if (bone.startsWith("Emote")) return HIDDEN;
            if (bone.startsWith("ysmGlow")) {
                if (inherited == EYES_OPEN || bone.startsWith("ysmGlowEye")) return GLOW_EYES_OPEN;
                if (bone.startsWith("ysmGlowActive") || bone.startsWith("ysmGlowSkill")
                        || bone.startsWith("ysmGlowCombat") || bone.equals("ysmGlowHero")) {
                    return GLOW_ACTIVE;
                }
                return GLOW;
            }
            if (role.equals("kanzaki") && bone.equals("RifleLocator")) return BACK_SWORD;
            return switch (bone) {
                case "Eyes", "Pupils", "EyeShapeL", "EyeShapeR", "LeftPupil", "RightPupil" -> EYES_OPEN;
                case "EyelidsClosed", "BlinkLids" -> EYES_CLOSED;
                case "SmileLidL", "SmileLidR" -> SMILE_LID;
                case "MouthRest" -> MOUTH_REST;
                case "MouthSmile" -> MOUTH_SMILE;
                case "MouthAngry" -> MOUTH_ANGRY;
                case "MouthCat", "MouthOpen", "MouthO" -> HIDDEN;
                default -> inherited;
            };
        }

        boolean visible(NpcModel model, boolean hasEyelidsClosed, boolean hasSmileLid) {
            return switch (this) {
                case BODY -> true;
                case EYES_OPEN -> !(model.storyEyesClosed() && hasEyelidsClosed)
                        && !(model.storyExpression() == 1 && hasSmileLid);
                case EYES_CLOSED -> model.storyEyesClosed();
                case SMILE_LID -> model.storyExpression() == 1 && !model.storyEyesClosed();
                case MOUTH_REST -> model.storyExpression() == 0;
                case MOUTH_SMILE -> model.storyExpression() == 1;
                case MOUTH_ANGRY -> model.storyExpression() == 2;
                case BACK_SWORD -> !model.storyUsesAcaSword();
                case GLOW -> model.storyGlowEnabled();
                case GLOW_EYES_OPEN -> model.storyGlowEnabled()
                        && !(model.storyEyesClosed() && hasEyelidsClosed)
                        && !(model.storyExpression() == 1 && hasSmileLid);
                case GLOW_ACTIVE -> model.storyGlowEnabled() && model.storyActiveGlow();
                case HIDDEN -> false;
            };
        }
    }

    private enum SwayKind {
        HAIR_FRONT,
        HAIR_SIDE_L,
        HAIR_SIDE_R,
        HAIR_BACK,
        AHOGE,
        SKIRT_FRONT,
        SKIRT_BACK,
        SKIRT_LEFT,
        SKIRT_RIGHT,
        CAPE_BACK,
        RIBBON_L,
        RIBBON_R;

        static SwayKind classify(Joint joint, String bone) {
            if (joint == Joint.HEAD) {
                return switch (bone) {
                    case "HairFront", "front_h1" -> HAIR_FRONT;
                    case "HairSideL", "HairSideLeft", "LeftSideHair" -> HAIR_SIDE_L;
                    case "HairSideR", "HairSideRight", "RightSideHair" -> HAIR_SIDE_R;
                    case "HairBack", "HairBack1", "Ponytail1", "FLongHair",
                         "HairWingL1", "HairWingR1", "HairTail", "TwinTailL", "TwinTailR",
                         "SideTailL", "HairVeil", "VeilBack" -> HAIR_BACK;
                    case "Ahoge", "HairAhoge" -> AHOGE;
                    default -> null;
                };
            }
            if (joint == Joint.BODY) {
                return switch (bone) {
                    case "SkirtFront", "FrontSkirt", "RobeFront" -> SKIRT_FRONT;
                    case "SkirtBack", "BackSkirt", "RobeBack", "CoatHemBack",
                         "CoatBack", "BowTail", "Tail", "TailBack" -> SKIRT_BACK;
                    case "SkirtLeft", "LeftSkirt", "RobeSideL", "LeftCoat",
                         "CoatLeft", "CapeLeft" -> SKIRT_LEFT;
                    case "SkirtRight", "RightSkirt", "RobeSideR", "RightCoat",
                         "CoatRight", "CapeRight" -> SKIRT_RIGHT;
                    case "CapeBack", "CapeWingL", "CapeWingR", "RibbonBack" -> CAPE_BACK;
                    case "RibbonTailL" -> RIBBON_L;
                    case "RibbonTailR" -> RIBBON_R;
                    default -> null;
                };
            }
            return null;
        }

        Quaternionf rotation(NpcModel model) {
            float t = model.storyAge() * 0.095f + model.storyPhaseOffset();
            float speed = model.storyWalkSpeed();
            float fall = Mth.clamp(-model.storyVerticalSpeed(), -0.5f, 0.9f);
            float turnRad = model.storyTurnSpeed() * Mth.DEG_TO_RAD;
            float surge = model.storyCastPower();
            float headPitch = model.head.xRot;
            float rx = 0f, ry = 0f, rz = 0f;

            switch (this) {
                case HAIR_FRONT -> {
                    // Negative xRot lifts bangs slightly forward away from the forehead; never clips inward.
                    rx = Mth.clamp(-Math.max(0f, headPitch) * 0.22f - speed * 0.045f - Math.max(0f, fall) * 0.09f
                            + (Mth.sin(t * 1.15f) - 1f) * 0.012f, -0.105f, 0.018f);
                    rz = Mth.clamp(-turnRad * 0.08f + Mth.cos(t * 0.95f) * 0.010f, -0.055f, 0.055f);
                }
                case HAIR_SIDE_L -> {
                    rx = Mth.clamp(-headPitch * 0.25f + speed * 0.085f + fall * 0.14f
                            + Mth.sin(t * 1.08f) * 0.018f, -0.14f, 0.18f);
                    ry = Mth.clamp(-turnRad * 0.12f, -0.10f, 0.10f);
                    // Negative zRot swings left (+X) sidelock outward away from the left cheek.
                    rz = Mth.clamp(-(speed * 0.055f + Math.max(0f, fall) * 0.08f + surge * 0.04f
                            + (Mth.sin(t * 0.92f) + 1f) * 0.012f), -0.13f, 0.008f);
                }
                case HAIR_SIDE_R -> {
                    rx = Mth.clamp(-headPitch * 0.25f + speed * 0.085f + fall * 0.14f
                            + Mth.sin(t * 1.08f + 0.45f) * 0.018f, -0.14f, 0.18f);
                    ry = Mth.clamp(-turnRad * 0.12f, -0.10f, 0.10f);
                    // Positive zRot swings right (-X) sidelock outward away from the right cheek.
                    rz = Mth.clamp(speed * 0.055f + Math.max(0f, fall) * 0.08f + surge * 0.04f
                            + (Mth.sin(t * 0.92f + 0.45f) + 1f) * 0.012f, -0.008f, 0.13f);
                }
                case HAIR_BACK -> {
                    // Positive xRot trails back-hair toward +Z, preventing neck clipping on look-down or sprint.
                    float lookDownGuard = Math.max(0f, headPitch) * 0.62f;
                    rx = Mth.clamp(lookDownGuard + speed * 0.22f + Math.max(0f, fall) * 0.28f + surge * 0.09f
                            + (Mth.sin(t * 1.12f) + 1f) * 0.020f, 0f, 0.42f);
                    ry = Mth.clamp(-turnRad * 0.18f, -0.18f, 0.18f);
                    rz = Mth.clamp(-turnRad * 0.14f + Mth.cos(t * 0.88f) * (0.016f + speed * 0.025f), -0.16f, 0.16f);
                }
                case AHOGE -> {
                    rx = Mth.clamp(speed * 0.20f + fall * 0.26f + Mth.sin(t * 1.85f) * 0.055f, -0.22f, 0.28f);
                    rz = Mth.clamp(-turnRad * 0.18f + Mth.cos(t * 1.55f) * 0.045f, -0.20f, 0.20f);
                }
                case SKIRT_FRONT -> {
                    // Dynamically clear forward-swinging or seated thighs (leg.xRot < 0 means forward in PlayerModel).
                    float fwdLeg = Math.min(0f, Math.min(model.rightLeg.xRot, model.leftLeg.xRot));
                    rx = Mth.clamp(fwdLeg * 0.82f - speed * 0.07f - Math.max(0f, fall) * 0.08f
                            - (Mth.sin(t * 1.05f) + 1f) * 0.008f, -1.32f, 0f);
                }
                case SKIRT_BACK -> {
                    // Dynamically clear backward-swinging thighs (leg.xRot > 0) and trail backward during motion.
                    float backLeg = Math.max(0f, Math.max(model.rightLeg.xRot, model.leftLeg.xRot));
                    rx = Mth.clamp(backLeg * 0.76f + speed * 0.14f + Math.max(0f, fall) * 0.15f
                            + (Mth.sin(t * 1.05f + 0.8f) + 1f) * 0.012f, 0f, 0.95f);
                }
                case SKIRT_LEFT -> {
                    float stride = Math.abs(model.leftLeg.xRot) * 0.12f + Math.max(0f, -model.leftLeg.zRot);
                    rz = Mth.clamp(-(stride + speed * 0.08f + Math.max(0f, fall) * 0.10f
                            + (Mth.sin(t * 0.96f) + 1f) * 0.010f), -0.45f, 0f);
                }
                case SKIRT_RIGHT -> {
                    float stride = Math.abs(model.rightLeg.xRot) * 0.12f + Math.max(0f, model.rightLeg.zRot);
                    rz = Mth.clamp(stride + speed * 0.08f + Math.max(0f, fall) * 0.10f
                            + (Mth.sin(t * 0.96f + 0.5f) + 1f) * 0.010f, 0f, 0.45f);
                }
                case CAPE_BACK -> {
                    rx = Mth.clamp(0.03f + speed * 0.36f + Math.max(0f, fall) * 0.38f + surge * 0.16f
                            + (Mth.sin(t * 1.18f) + 1f) * 0.028f, 0.02f, 0.62f);
                    ry = Mth.clamp(-turnRad * 0.22f, -0.22f, 0.22f);
                    rz = Mth.clamp(-turnRad * 0.16f + Mth.cos(t * 0.94f) * (0.022f + speed * 0.035f), -0.20f, 0.20f);
                }
                case RIBBON_L -> {
                    rx = Mth.clamp(-speed * 0.15f - Math.max(0f, fall) * 0.14f
                            + Mth.sin(t * 1.42f) * 0.035f, -0.32f, 0.06f);
                    rz = Mth.clamp(-(0.02f + speed * 0.08f + Mth.cos(t * 1.22f) * 0.028f), -0.24f, 0.02f);
                }
                case RIBBON_R -> {
                    rx = Mth.clamp(-speed * 0.15f - Math.max(0f, fall) * 0.14f
                            + Mth.sin(t * 1.42f + 0.65f) * 0.035f, -0.32f, 0.06f);
                    rz = Mth.clamp(0.02f + speed * 0.08f + Mth.cos(t * 1.22f + 0.65f) * 0.028f, -0.02f, 0.24f);
                }
            }
            return new Quaternionf().rotationZYX(rz, ry, rx);
        }
    }

    private record Face(float[] vertices, float nx, float ny, float nz) {
        void emit(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
            for (int i = 0; i < vertices.length; i += 5) {
                out.addVertex(pose, vertices[i], vertices[i + 1], vertices[i + 2]).setColor(color)
                        .setUv(vertices[i + 3], vertices[i + 4]).setOverlay(overlay).setLight(light)
                        .setNormal(pose, nx, ny, nz);
            }
        }
    }

    private record SecondaryPart(SwayKind sway, Vector3f relPivot, Map<Detail, List<Face>> faces) {
        void draw(NpcModel model, PoseStack poses, VertexConsumer out, int light, int overlay, int color,
                  boolean hasEyelidsClosed, boolean hasSmileLid) {
            if (model.storySwayEnabled() && !model.storySuspended()) {
                poses.pushPose();
                poses.translate(relPivot.x, relPivot.y, relPivot.z);
                poses.mulPose(sway.rotation(model));
                poses.translate(-relPivot.x, -relPivot.y, -relPivot.z);
                emitBatches(faces, model, poses.last(), out, light, overlay, color, hasEyelidsClosed, hasSmileLid);
                poses.popPose();
            } else {
                emitBatches(faces, model, poses.last(), out, light, overlay, color, hasEyelidsClosed, hasSmileLid);
            }
        }
    }

    private record Part(Joint joint, Vector3f pivot, Vector3f grip, Map<Detail, List<Face>> faces,
                        List<SecondaryPart> secondaries) {
        void drawFaces(NpcModel model, PoseStack poses, VertexConsumer out, int light, int overlay, int color,
                       boolean hasEyelidsClosed, boolean hasSmileLid) {
            emitBatches(faces, model, poses.last(), out, light, overlay, color, hasEyelidsClosed, hasSmileLid);
            for (var sec : secondaries) {
                sec.draw(model, poses, out, light, overlay, color, hasEyelidsClosed, hasSmileLid);
            }
        }
    }

    private static void emitBatches(Map<Detail, List<Face>> batches, NpcModel model, PoseStack.Pose pose,
                                    VertexConsumer out, int light, int overlay, int color,
                                    boolean hasEyelidsClosed, boolean hasSmileLid) {
        for (var batch : batches.entrySet()) {
            Detail detail = batch.getKey();
            if (!detail.visible(model, hasEyelidsClosed, hasSmileLid)) continue;
            int batchLight = detail.emissive ? EMISSIVE_LIGHT : light;
            for (var face : batch.getValue()) {
                face.emit(pose, out, batchLight, overlay, color);
            }
        }
    }

    private record JointPose(Vector3f pivot, Quaternionf rotation) {
        void apply(PoseStack poses) {
            poses.translate(pivot.x, pivot.y, pivot.z);
            poses.mulPose(rotation);
        }

        Vector3f transform(Vector3f local) {
            return rotation.transform(new Vector3f(local)).add(pivot);
        }
    }

    private final Map<Joint, Part> parts;
    private final Vector3f sheath;
    private final boolean hasEyelidsClosed;
    private final boolean hasSmileLid;

    private StoryYsmMesh(Map<Joint, Part> parts, Vector3f sheath, boolean hasEyelidsClosed, boolean hasSmileLid) {
        this.parts = parts;
        this.sheath = sheath;
        this.hasEyelidsClosed = hasEyelidsClosed;
        this.hasSmileLid = hasSmileLid;
    }

    static StoryYsmMesh bake(String role, String geometry) {
        var raw = KeyFramesAdapter.GEO_GSON.fromJson(geometry, Model.class);
        var baked = BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(raw));
        var anchors = new HashMap<String, Vector3f>();
        for (var root : baked.topLevelBones()) pivots(root, new PoseStack(), anchors);
        // Normalize the sole and neck to the standing ACA model. The NPC's
        // regular phase scale applies to the whole character afterward.
        float scale = PLAYER_FOOT / requiredPivot(anchors, Joint.HEAD.bone).y;
        if (!Float.isFinite(scale) || scale <= 0) throw new IllegalArgumentException("Invalid story model scale");
        var parts = new EnumMap<Joint, Part>(Joint.class);
        for (Joint joint : Joint.values()) {
            var pivot = project(requiredPivot(anchors, joint.bone), scale);
            Vector3f grip = null;
            if (joint == Joint.RIGHT_ARM || joint == Joint.LEFT_ARM) {
                String hand = joint == Joint.RIGHT_ARM ? "RightHandLocator" : "LeftHandLocator";
                grip = project(requiredPivot(anchors, hand), scale).sub(pivot);
            }
            parts.put(joint, new Part(joint, pivot, grip, new EnumMap<>(Detail.class), new ArrayList<>()));
        }
        boolean[] flags = new boolean[2]; // [0]=hasEyelidsClosed, [1]=hasSmileLid
        for (var root : baked.topLevelBones()) {
            collect(role, root, new PoseStack(), parts.get(Joint.BODY), null, Detail.BODY,
                    parts, anchors, scale, flags);
        }
        // The original scabbard and hilt share a pivot. Move both to the
        // model's own belt instead of leaving them beside the wider vanilla hip.
        var waistAnchor = anchors.get("LeftWaistLocator");
        var sheath = waistAnchor != null
                ? project(waistAnchor, scale).sub(parts.get(Joint.BODY).pivot())
                : new Vector3f(SHEATH_X, SHEATH_Y, 0f);
        return new StoryYsmMesh(parts, sheath, flags[0], flags[1]);
    }

    private static Vector3f requiredPivot(Map<String, Vector3f> pivots, String bone) {
        var pivot = pivots.get(bone);
        if (pivot == null) throw new IllegalArgumentException("Missing story bone " + bone);
        return pivot;
    }

    private static void pivots(GeoBone bone, PoseStack stack, Map<String, Vector3f> out) {
        stack.pushPose();
        RenderUtil.prepMatrixForBone(stack, bone);
        out.put(bone.getName(), stack.last().pose().transformPosition(
                bone.getPivotX() / 16, bone.getPivotY() / 16, bone.getPivotZ() / 16, new Vector3f()));
        for (var child : bone.getChildBones()) pivots(child, stack, out);
        stack.popPose();
    }

    private static Vector3f project(Vector3f p, float scale) {
        // GeckoLib's local X and Y face the opposite way from the PlayerModel mesh.
        return new Vector3f(-p.x * scale, PLAYER_FOOT - p.y * scale, p.z * scale);
    }

    private static void collect(String role, GeoBone bone, PoseStack stack, Part parentJoint,
                                SecondaryPart activeSecondary, Detail inherited,
                                Map<Joint, Part> parts, Map<String, Vector3f> anchors,
                                float scale, boolean[] flags) {
        if (bone.isHidden() || Boolean.TRUE.equals(bone.shouldNeverRender())) return;
        var detail = Detail.of(role, bone.getName(), inherited);
        if (detail == Detail.HIDDEN) return;

        var targetJoint = parentJoint;
        var targetSecondary = activeSecondary;
        for (Joint joint : Joint.values()) {
            if (joint.bone.equals(bone.getName())) {
                targetJoint = parts.get(joint);
                targetSecondary = null;
                break;
            }
        }
        if (targetSecondary == null) {
            SwayKind sway = SwayKind.classify(targetJoint.joint(), bone.getName());
            if (sway != null) {
                var rawAnchor = anchors.get(bone.getName());
                if (rawAnchor != null) {
                    var relPivot = project(rawAnchor, scale).sub(targetJoint.pivot());
                    targetSecondary = new SecondaryPart(sway, relPivot, new EnumMap<>(Detail.class));
                    targetJoint.secondaries().add(targetSecondary);
                }
            }
        }

        stack.pushPose();
        RenderUtil.prepMatrixForBone(stack, bone);
        if (!bone.getCubes().isEmpty()) {
            // Project recessed v36 expression bones forward by the exact extra.animation.json shifts
            // in Head-local space (-0.52 lids, -0.50 smile mouth) so tilted heads stay perfectly aligned.
            float forwardShift = switch (detail) {
                case EYES_CLOSED -> {
                    flags[0] = true;
                    yield -0.52f / 16f;
                }
                case SMILE_LID -> {
                    flags[1] = true;
                    yield -0.52f / 16f;
                }
                case MOUTH_SMILE -> -0.50f / 16f;
                default -> 0f;
            };
            if (forwardShift != 0f) {
                stack.pushPose();
                stack.translate(0f, 0f, forwardShift);
            }
            var faceMap = targetSecondary != null ? targetSecondary.faces() : targetJoint.faces();
            var faces = faceMap.computeIfAbsent(detail, key -> new ArrayList<>());
            for (var cube : bone.getCubes()) {
                stack.pushPose();
                RenderUtil.translateToPivotPoint(stack, cube);
                RenderUtil.rotateMatrixAroundCube(stack, cube);
                RenderUtil.translateAwayFromPivotPoint(stack, cube);
                var transform = stack.last();
                for (var quad : cube.quads()) {
                    if (quad == null) continue;
                    var normal = transform.normal().transform(new Vector3f(quad.normal()));
                    RenderUtil.fixInvertedFlatCube(cube, normal);
                    float[] vertices = new float[quad.vertices().length * 5];
                    int i = 0;
                    for (var vertex : quad.vertices()) {
                        var position = transform.pose().transformPosition(vertex.position(), new Vector3f());
                        var local = project(position, scale).sub(targetJoint.pivot());
                        vertices[i++] = local.x;
                        vertices[i++] = local.y;
                        vertices[i++] = local.z;
                        vertices[i++] = vertex.texU();
                        vertices[i++] = vertex.texV();
                    }
                    faces.add(new Face(vertices, -normal.x, -normal.y, normal.z));
                }
                stack.popPose();
            }
            if (forwardShift != 0f) {
                stack.popPose();
            }
        }
        for (var child : bone.getChildBones()) {
            collect(role, child, stack, targetJoint, targetSecondary, detail, parts, anchors, scale, flags);
        }
        stack.popPose();
    }

    private JointPose poseFor(NpcModel model, Part part) {
        var joint = part.joint().part(model);
        var base = new Vector3f(joint.x / 16f, joint.y / 16f, joint.z / 16f);
        var rest = joint.getInitialPose();
        var offset = new Vector3f(part.pivot()).sub(rest.x / 16f, rest.y / 16f, rest.z / 16f);
        if (part.joint() != Joint.RIGHT_LEG && part.joint() != Joint.LEFT_LEG) {
            // ACA rotates the chest and the shoulder/neck translations together.
            // The model-space offset to each authored pivot must turn with them.
            new Quaternionf().rotationZYX(model.body.zRot, model.body.yRot, model.body.xRot).transform(offset);
        }
        var position = new Vector3f(base).add(offset);
        // v36 models already carry sculpted ±13.5 deg Z A-stance rest rotations in bind pose.
        var rotation = new Quaternionf().rotationZYX(joint.zRot, joint.yRot, joint.xRot);
        if (part.grip() != null) {
            float weight = model.storyGripWeight(part.joint() == Joint.RIGHT_ARM);
            if (weight > 0) {
                var palmDirection = rotation.transform(new Vector3f(part.grip()));
                var castDirection = rotation.transform(new Vector3f(0, CAST_GRIP_Y, CAST_GRIP_Z)).sub(offset);
                if (castDirection.lengthSquared() > 1e-6f) {
                    // Keep the authored arm length, including its sleeve and fingers.
                    // Only the active cast hand aims toward ACA's release point.
                    var aim = new Quaternionf().rotationTo(palmDirection.normalize(), castDirection.normalize());
                    aim.mul(rotation);
                    rotation.slerp(aim, weight);
                }
            }
        }
        return new JointPose(position, rotation);
    }

    Vector3f gripPosition(NpcModel model, boolean right) {
        var part = parts.get(right ? Joint.RIGHT_ARM : Joint.LEFT_ARM);
        return poseFor(model, part).transform(part.grip());
    }

    void translateToGrip(NpcModel model, boolean right, PoseStack poses) {
        var part = parts.get(right ? Joint.RIGHT_ARM : Joint.LEFT_ARM);
        poseFor(model, part).apply(poses);
        poses.translate(part.grip().x, part.grip().y, part.grip().z);
    }

    void translateToHeldPart(NpcModel model, boolean right, PoseStack poses) {
        translateToGrip(model, right, poses);
        poses.translate(0, -CAST_GRIP_Y, -CAST_GRIP_Z);
    }

    void translateToSheath(NpcModel model, PoseStack poses) {
        poseFor(model, parts.get(Joint.BODY)).apply(poses);
        poses.translate(sheath.x - SHEATH_X, sheath.y - SHEATH_Y, sheath.z);
    }

    void render(NpcModel model, PoseStack poses, VertexConsumer out, int light, int overlay, int color) {
        for (var part : parts.values()) {
            if (!part.joint().part(model).visible) continue;
            poses.pushPose();
            poseFor(model, part).apply(poses);
            part.drawFaces(model, poses, out, light, overlay, color, hasEyelidsClosed, hasSmileLid);
            poses.popPose();
        }
    }

    int secondaryCount() {
        int total = 0;
        for (var part : parts.values()) total += part.secondaries().size();
        return total;
    }

    boolean hasEyelidsClosed() { return hasEyelidsClosed; }
    boolean hasSmileLid() { return hasSmileLid; }
    Vector3f headPivot() { return new Vector3f(parts.get(Joint.HEAD).pivot()); }
}
