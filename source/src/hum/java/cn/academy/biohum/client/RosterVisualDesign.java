package cn.academy.biohum.client;

import cn.academy.biohum.CastMotion;
import cn.academy.biohum.Payloads;
import cn.academy.biohum.Skills;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

/** Procedural combat vocabulary. Geometry is laid out on the server's cue, never on the skill's theoretical reach. */
final class RosterVisualDesign {
    private static final Vec3 X = new Vec3(1, 0, 0);
    private static final Vec3 Y = new Vec3(0, 1, 0);
    private static final Vec3 Z = new Vec3(0, 0, 1);
    private static final double TAU = 2 * Math.PI;

    enum Form {
        HAND, STEEL, WIRE, BALLISTIC, ELECTRIC, ELECTRON, VECTOR, DARK_MATTER, REMOTE, SPATIAL,
        NETWORK, INSTRUMENT, MEDICINE, WAYFINDING, LENS, PAPER, RUNE, FLAME, WATER, STONE,
        LOOM, JADE, DOOR, AXIS, CROWN, CARBON, CRESCENT, CROSS
    }

    private record Identity(Form form, int base, int accent, int core) {}

    private static Identity identity(String actor) {
        return switch (actor) {
            case "touma", "kamizato" -> new Identity(Form.HAND, 0x4b4668, 0xb79aff, 0xffebfb);
            case "hamazura", "frenda", "yomikawa" -> new Identity(Form.BALLISTIC, 0x5f3628, 0xf0a46a, 0xffe2b8);
            case "mikoto", "misaka_worst", "thor" -> new Identity(Form.ELECTRIC, 0x1d4278, 0x56aaff, 0xcdf3ff);
            case "mugino" -> new Identity(Form.ELECTRON, 0x235746, 0x73ffad, 0xcaffdb);
            case "accelerator" -> new Identity(Form.VECTOR, 0x454867, 0xb9b5f1, 0xf4eeff);
            case "kakine", "kazakiri", "floris", "fraulein" -> new Identity(Form.DARK_MATTER, 0x583a72, 0xceaeec, 0xf8e5ff);
            case "misaki", "measure_heart", "mitsuari" -> new Identity(Form.REMOTE, 0x574351, 0xe8b863, 0xffe6a2);
            case "kuroko", "musujime" -> new Identity(Form.SPATIAL, 0x633052, 0xf286c9, 0xffd4ee);
            case "misaka_10032", "last_order", "takitsubo", "rensa" -> new Identity(Form.NETWORK, 0x275363, 0x80e2ed, 0xcaeff4);
            case "kanzaki" -> new Identity(Form.WIRE, 0x6f657d, 0xc8bddd, 0xf8edff);
            case "stiyl", "laura_coronzon" -> new Identity(Form.FLAME, 0x823348, 0xff8662, 0xffcf87);
            case "acqua" -> new Identity(Form.WATER, 0x254666, 0x468de5, 0xbfe6ff);
            case "sherry", "high_priest", "terra" -> new Identity(Form.STONE, 0x654638, 0xe1a76d, 0xffdcb2);
            case "nephthys" -> new Identity(Form.LOOM, 0x574a67, 0xcab1d6, 0xffedde);
            case "niang_niang" -> new Identity(Form.JADE, 0x41655d, 0x91f8c1, 0xffdd96);
            case "alice" -> new Identity(Form.DOOR, 0x512944, 0xef789c, 0xffc6ca);
            case "aiwass", "marian", "aureolus", "ht_trismegistus" -> new Identity(Form.AXIS, 0x575b64, 0xe0bb7e, 0xffdfaf);
            case "othinus", "ollerus" -> new Identity(Form.CRESCENT, 0x2c2c5f, 0x999ae8, 0xdad5ff);
            case "carissa", "elizard", "rimea", "villlian", "fiamma", "matthai" ->
                    new Identity(Form.CROWN, 0x6f3349, 0xf2b76e, 0xffdeb3);
            case "st_germain" -> new Identity(Form.CARBON, 0x344f65, 0x69c0cf, 0xc5f7fa);
            case "lidvia", "himegami", "index", "crc", "orsola", "sasha" ->
                    new Identity(Form.CROSS, 0x573851, 0xd989b4, 0xffd9db);
            case "anna", "anna_kingsford", "aradia", "bologna", "good_old_mary", "mut_thebes", "aleister",
                    "etzali", "tsuchimikado", "vasilisa", "vento", "agnese", "lucia", "angelene", "leivinia" ->
                    new Identity(Form.RUNE, 0x665078, 0xd4a1e6, 0xf2d5fa);
            case "komoe", "heaven_canceller", "yoshikawa", "kamijou_shiina", "kamijou_touya" ->
                    new Identity(Form.MEDICINE, 0x33574f, 0x7acfab, 0xd8f4db);
            case "misaka_misuzu" -> new Identity(Form.LENS, 0x435972, 0xb3c8ff, 0xffe9ca);
            case "oriana", "kumokawa_seria", "misaka_tabigake", "lancs" ->
                    new Identity(Form.PAPER, 0x634e42, 0xdaa87a, 0xffe1af);
            case "saten", "fremea", "uiharu", "fukiyose", "aogami", "maika", "bayloupe" ->
                    new Identity(Form.WAYFINDING, 0x344b50, 0x8abbad, 0xdaefd5);
            case "kihara_amata", "kihara_byouri", "kihara_enshuu", "kihara_ransuu", "kihara_yuiitsu" ->
                    new Identity(Form.INSTRUMENT, 0x475361, 0x98d7c8, 0xc6f4e5);
            case "tatemiya", "itsuwa", "knight_leader", "brunhild", "kihara_kagun", "lessar" ->
                    new Identity(Form.STEEL, 0x4f526b, 0x9db7d8, 0xeef4ff);
            case "silvia", "kinuhata", "kuroyoru", "kumokawa_maria", "sogiita" ->
                    new Identity(Form.HAND, 0x705242, 0xdabb8f, 0xffebc5);
            default -> new Identity(Form.INSTRUMENT, 0x475361, 0x9ecdc3, 0xc6f4e5);
        };
    }

    static Form form(Skills.Skill skill) {
        Form signature = identity(skill.actor()).form();
        String prop = skill.prop();
        return switch (skill.action()) {
            case RAIL, ELECTRIC -> Form.ELECTRIC;
            case PLASMA -> Form.VECTOR;
            case WIRE -> Form.WIRE;
            case HEAL -> signature == Form.LOOM || signature == Form.RUNE ? signature : Form.MEDICINE;
            case ROUTE -> signature == Form.SPATIAL || signature == Form.DOOR ? signature : Form.WAYFINDING;
            case BLINK, CARRY -> signature == Form.DOOR ? signature : Form.SPATIAL;
            case SHOT, RELOAD -> Form.BALLISTIC;
            case TRACK, NETWORK, COPY, DISRUPT -> Form.NETWORK;
            case MIND -> Form.REMOTE;
            case BLADE, SLICE -> Form.STEEL;
            case BANISH, RETURN -> Form.HAND;
            case COLD -> Form.PAPER;
            case CROSS, CROSS_ALIGN, DEEP_BLOOD -> Form.CROSS;
            case VECTOR_THROW, PRESSURE -> signature == Form.HAND ? Form.HAND : Form.VECTOR;
            case FORGE -> Form.CARBON;
            case PHASE_WORLD, REWRITE, GUNGNIR -> Form.CRESCENT;
            default -> prop.contains("camera") ? Form.LENS
                    : prop.contains("coin_bag") || prop.contains("bread_blade") ? Form.PAPER
                    : prop.contains("sword") || prop.contains("spear") || prop.contains("mace_drive") ? Form.STEEL
                    : prop.contains("goggle") || prop.contains("network") ? Form.NETWORK
                    : prop.contains("defibrillator") || prop.contains("first_aid") ? Form.MEDICINE
                    : prop.contains("door") ? Form.DOOR
                    : prop.contains("chalk_ellis") ? Form.STONE : signature;
        };
    }

    private record Scene(MultiBufferSource buffers, PoseStack.Pose pose, Payloads.SkillCue cue, Form form,
                         Vec3 from, Vec3 to, Vec3 forward, Vec3 across, Vec3 high,
                         int base, int accent, int core, int tier, int layers, float t, float a, int seed) {
        boolean grand() { return tier >= 6; }
        boolean trained() { return tier >= 3; }
        boolean distinctPath() { return from.distanceToSqr(to) > .01; }
        int detail(int essential, int extra) { return essential + (layers > 0 ? extra : 0); }
        double localRadius() { return Math.clamp(cue.size() * (trained() ? .58 : .36), .22, grand() ? 2.8 : trained() ? 1.45 : .65); }
        VertexConsumer ink() { return buffers.getBuffer(BioGrandMaterial.DARK_SHEATH); }

        void line(Vec3 first, Vec3 last, double width, int rgb, float gain) {
            Vec3 delta = last.subtract(first);
            if (delta.lengthSqr() < 1e-8 || width <= 0 || gain * a < .007f) return;
            Vec3 midpoint = first.lerp(last, .5);
            Vec3 axis = delta.normalize();
            Vec3 side = axis.cross(midpoint).normalize();
            if (side.lengthSqr() < 1e-6) side = GrandMeshKit.orthoA(axis);
            side = side.scale(width * .5);
            GrandMeshKit.quadGrad(ink(), pose, first.add(side), first.subtract(side), last.subtract(side), last.add(side),
                    BioGrandMaterial.argb(rgb, a * gain, first), BioGrandMaterial.argb(rgb, a * gain, last));
        }

        void stroke(Vec3 start, Vec3 end, double width, float gain) {
            line(start, end, width * 2.15, base, gain * .78f);
            line(start, end, width, accent, gain);
        }

        void panel(Vec3 p, Vec3 q, Vec3 r, Vec3 s, float gain) {
            GrandMeshKit.quadGrad(ink(), pose, p, q, r, s, BioGrandMaterial.argb(base, a * gain, p),
                    BioGrandMaterial.argb(accent, a * gain * .55f, r));
        }

        void polygon(Vec3 center, Vec3 u, Vec3 v, double radius, double phase, int sides, double fraction,
                     double width, float gain) {
            for (int i = 0; i < sides; i++) {
                double start = phase + TAU * i / sides;
                double end = start + TAU * fraction / sides;
                stroke(polar(center, u, v, radius, start), polar(center, u, v, radius, end), width, gain);
            }
        }
    }

    static boolean draw(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                        Vec3 from, Vec3 to, CastMotion.Style style, float t, float alpha, int layers) {
        var skill = Skills.get(cue.skill());
        if (skill == null || cue.cue() == Payloads.Cue.WINDUP) return false;
        Scene s = scene(skill, cue, buffers, pose, from, to, style, t, alpha, layers);
        switch (cue.cue()) {
            case WINDUP -> {}
            case RELEASE -> release(s, skill);
            case BEAM, REFLECT -> trajectory(s);
            case FIELD -> field(s);
            case MOVE -> movement(s);
            case IMPACT, WALL, TERRAIN, PARRY -> contact(s);
            case CANCEL, WHIFF, RECOVER, ILLUSION -> resolution(s);
        }
        return true;
    }

    /** Small identity cues complement authored specialists without layering another major effect on them. */
    static void addAuthoredAccent(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                  Vec3 from, Vec3 to, CastMotion.Style style, float t, float alpha, int layers) {
        if (layers == 0 || cue.step() >= 0 || cue.cue() != Payloads.Cue.RELEASE) return;
        var skill = Skills.get(cue.skill());
        if (skill == null) return;
        Scene s = scene(skill, cue, buffers, pose, from, to, style, t, alpha * .76f, layers);
        crest(s, s.from(), s.across(), s.high(), s.localRadius() * .6, .62f * (1 - t));
    }

    private static Scene scene(Skills.Skill skill, Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                               Vec3 from, Vec3 to, CastMotion.Style style, float t, float alpha, int layers) {
        Identity id = identity(skill.actor());
        Vec3 forward = to.subtract(from).normalize();
        if (forward.lengthSqr() < 1e-6) {
            forward = new Vec3(from.x, 0, from.z).normalize();
            if (forward.lengthSqr() < .01) forward = Z;
        }
        Vec3 across = GrandMeshKit.orthoA(forward);
        Vec3 high = forward.cross(across).normalize();
        int seed = 31 * skill.id().hashCode() + cue.actor().hashCode();
        int accent = mix(id.accent(), style.accent() == 0 ? id.accent() : style.accent(), .25);
        return new Scene(buffers, pose, cue, form(skill), from, to, forward, across, high, id.base(), accent,
                id.core(), Math.clamp(cue.tier(), 0, 7), layers, t, alpha, seed);
    }

    private static void release(Scene s, Skills.Skill skill) {
        double radius = s.localRadius();
        crest(s, s.from(), s.across(), s.high(), radius * (.6 + s.t() * .5), .98f);
        if (skill.shape() == Skills.Shape.ARC || skill.shape() == Skills.Shape.IMPACT) {
            Vec3 q = s.from().add(s.forward().scale(radius * (.35 + s.t() * .85)));
            if (s.form() == Form.WIRE) {
                for (int i = -1; i <= 1; i++) {
                    s.line(s.from().add(s.high().scale(i * .15)), q.add(s.across().scale(i * radius)), .018, s.core(), .84f);
                }
            } else {
                Vec3 u = s.across().scale(radius), v = s.high().scale(radius * .26);
                s.panel(q.subtract(u), q.add(v), q.add(u), q.subtract(v), .34f);
                s.stroke(q.subtract(u), q.add(v), .037, .82f);
                s.stroke(q.add(v), q.add(u), .037, .82f);
            }
        }
    }

    private static void trajectory(Scene s) {
        if (!s.distinctPath()) {
            contact(s);
            return;
        }
        double distance = s.from().distanceTo(s.to());
        double width = s.localRadius() * (s.trained() ? .16 : .11);
        int steps = Math.clamp((int) Math.ceil(distance * .7), 3, s.detail(10, 9));
        switch (s.form()) {
            case ELECTRIC, NETWORK, FLAME -> {
                Vec3 previous = s.from();
                for (int i = 1; i <= steps; i++) {
                    double u = i / (double) steps;
                    double envelope = Math.sin(Math.PI * u);
                    double drift = Math.sin(i * 8.1 + s.seed() * .01 + s.t() * 7) * width * envelope * 2.3;
                    Vec3 node = s.from().lerp(s.to(), u).add(s.across().scale(drift));
                    s.stroke(previous, node, width, .94f);
                    if (i % 3 == 0 && i < steps && s.layers() > 0) {
                        Vec3 branch = node.add(s.across().scale(-drift * 2.1)).add(s.high().scale(width * 1.5));
                        s.line(node, branch, width * .41, s.core(), .60f);
                    }
                    previous = node;
                }
            }
            case VECTOR, AXIS, CARBON, ELECTRON -> {
                s.stroke(s.from(), s.to(), width * 1.7, .86f);
                s.line(s.from(), s.to(), width * .35, s.core(), .94f);
                int facets = s.form() == Form.CARBON ? 3 : s.form() == Form.ELECTRON ? 5 : 4;
                for (int i = 1; i < steps; i += 2) {
                    Vec3 center = s.from().lerp(s.to(), i / (double) steps);
                    double radius = width * (s.form() == Form.ELECTRON ? 1.7 + (double) i / steps : 2.1);
                    s.polygon(center, s.across(), s.high(), radius, s.t() * .6 + i * .18, facets,
                            s.form() == Form.ELECTRON ? .85 : .56, width * .33, .70f);
                }
            }
            case WIRE, LOOM, WATER -> {
                int strands = s.form() == Form.WIRE ? 2 : s.detail(2, 1);
                for (int strand = 0; strand < strands; strand++) {
                    Vec3 previous = s.from();
                    for (int i = 1; i <= steps; i++) {
                        double u = i / (double) steps;
                        double twist = Math.sin(u * TAU + s.t() * 5 + strand * TAU / strands);
                        Vec3 q = s.from().lerp(s.to(), u).add(s.across().scale(twist * width * 2 * Math.sin(Math.PI * u)));
                        s.line(previous, q, width * .59, strand % 2 == 0 ? s.core() : s.accent(), .84f);
                        previous = q;
                    }
                }
            }
            case BALLISTIC -> {
                double length = Math.min(distance, .8 + distance * .17);
                Vec3 tip = s.from().lerp(s.to(), Math.clamp(s.t() * 1.75, 0, 1));
                Vec3 tail = tip.subtract(s.forward().scale(Math.min(length, s.from().distanceTo(tip))));
                s.stroke(tail, tip, width, .96f);
                s.line(tail.lerp(tip, .6), tip, width * .45, s.core(), .94f);
            }
            default -> {
                s.stroke(s.from(), s.to(), width, .91f);
                if (s.trained()) {
                    int crests = Math.min(s.detail(3, 2), steps);
                    for (int i = 1; i < crests; i++) {
                        Vec3 at = s.from().lerp(s.to(), i / (double) crests);
                        crest(s, at, s.across(), s.high(), width * 2.1, .52f);
                    }
                }
            }
        }
        if (s.cue().cue() == Payloads.Cue.REFLECT) crest(s, s.from(), s.across(), s.high(), Math.max(.30, width * 2.6), .85f);
    }

    private static void field(Scene s) {
        Vec3 ground = s.to().add(0, .055, 0);
        double radius = Math.max(.35, s.cue().size());
        Vec3 side = s.across();
        if (Math.abs(side.y) > .08) side = X;
        Vec3 straight = side.cross(Y).normalize();
        if (s.form() == Form.WAYFINDING || s.form() == Form.MEDICINE || s.form() == Form.NETWORK
                || s.form() == Form.INSTRUMENT || s.form() == Form.LENS) {
            int marks = s.detail(radius > 8 ? 8 : 4, 4);
            for (int i = 0; i < marks; i++) {
                double angle = i * TAU / marks;
                Vec3 at = polar(ground, side, straight, radius, angle);
                Vec3 radial = at.subtract(ground).normalize();
                Vec3 tangent = radial.cross(Y);
                double length = Math.clamp(radius * .10, .19, .86);
                s.stroke(at.subtract(tangent.scale(length)), at.add(tangent.scale(length)), .048, .84f);
                s.stroke(at, at.subtract(radial.scale(length * 1.25)), .048, .76f);
            }
            crest(s, ground.add(0, .07, 0), side, straight, Math.min(radius * .58, .9), .93f);
            return;
        }
        int sides = s.form() == Form.STONE || s.form() == Form.CROWN ? 6
                : s.form() == Form.CARBON || s.form() == Form.DARK_MATTER ? 3
                : s.form() == Form.DOOR || s.form() == Form.CROSS || s.form() == Form.PAPER ? 4 : 8;
        double width = Math.clamp(radius * .010, .035, .18);
        s.polygon(ground, side, straight, radius, Math.PI / sides, sides, .60, width, .81f);
        int stations = s.detail(4, s.grand() ? 4 : 2);
        for (int i = 0; i < stations; i++) {
            double angle = i * TAU / stations;
            Vec3 base = polar(ground, side, straight, radius * .88, angle);
            Vec3 tangential = base.subtract(ground).normalize().cross(Y);
            if (s.trained()) {
                double height = Math.min(s.grand() ? 6.5 : 2.3, radius * (s.grand() ? .18 : .20));
                Vec3 top = base.add(0, height, 0);
                s.stroke(base, top, width * .86, .73f);
                crest(s, top, tangential, Y, Math.clamp(radius * .085, .20, s.grand() ? 1.65 : .85), .83f);
            } else {
                Vec3 back = polar(ground, side, straight, radius * .73, angle);
                s.stroke(base, back, width, .66f);
            }
        }
        if (s.trained() && s.layers() > 0) {
            Vec3 center = ground.add(Y.scale(Math.min(s.grand() ? 3.0 : 1, radius * .10)));
            crest(s, center, side, straight, Math.min(radius * .32, s.grand() ? 5.5 : 2.5), .78f);
        }
    }

    private static void movement(Scene s) {
        double width = s.localRadius();
        if (s.form() == Form.SPATIAL || s.form() == Form.DOOR || s.form() == Form.CRESCENT) {
            crest(s, s.from().add(0, .09, 0), s.across(), s.high(), width * .88, .59f);
            crest(s, s.to().add(0, .09, 0), s.across(), s.high(), width, .92f);
            return;
        }
        if (!s.distinctPath()) return;
        int steps = Math.clamp((int) (s.from().distanceTo(s.to()) * .65), 2, s.detail(5, 4));
        for (int i = 0; i < steps; i++) {
            double at = (i + .4) / steps;
            Vec3 center = s.from().lerp(s.to(), at).add(0, .07, 0);
            Vec3 tip = center.add(s.forward().scale(width * .40));
            Vec3 side = s.across().scale(width * (.78 - .26 * at));
            s.stroke(center.add(side), tip, .036, .78f);
            s.stroke(center.subtract(side), tip, .036, .78f);
        }
    }

    private static void contact(Scene s) {
        double r = s.localRadius() * (.60 + s.t() * .72);
        Vec3 center = s.to();
        if (s.cue().cue() == Payloads.Cue.PARRY) {
            crest(s, center, s.across(), s.high(), r * 1.25, .95f);
            return;
        }
        if (s.cue().cue() == Payloads.Cue.WALL || s.cue().cue() == Payloads.Cue.TERRAIN) {
            Vec3 u = s.distinctPath() ? s.across() : X;
            Vec3 v = s.distinctPath() ? s.high() : Z;
            Vec3 offset = s.distinctPath() ? s.forward().scale(-.075) : Y.scale(.075);
            center = s.to().add(offset);
            int sides = s.form() == Form.STONE || s.form() == Form.CARBON ? 3 : 5;
            s.polygon(center, u, v, r, 0, sides, .52, .035, .91f);
            for (int i = 0; i < sides; i++) {
                double phase = i * TAU / sides + s.t() * .1;
                s.line(polar(center, u, v, r * .28, phase), polar(center, u, v, r, phase),
                        .025, s.core(), .82f);
            }
            if (s.layers() > 0 && s.trained()) {
                GrandMeshKit.fragmentSpray(s.buffers(), s.pose(), center, offset.normalize(), r * .84,
                        s.base(), s.core(), s.t(), s.a(), s.seed(), s.grand() ? 12 : 7,
                        GrandMeshKit.FragmentForm.CHIP);
            }
            return;
        }
        crest(s, center, s.across(), s.high(), r, .98f);
        if (s.trained() && s.layers() > 0) {
            for (int i = 0; i < s.detail(3, s.grand() ? 4 : 2); i++) {
                double angle = i * 2.39996 + Math.floorMod(s.seed(), 29);
                Vec3 dir = s.across().scale(Math.cos(angle)).add(s.high().scale(Math.sin(angle) * .8))
                        .add(s.forward().scale(-.24)).normalize();
                Vec3 here = center.add(dir.scale(r * (.35 + s.t() * .65)));
                s.line(here, here.add(dir.scale(r * .24)), .024, i % 2 == 0 ? s.core() : s.accent(), .78f);
            }
        }
    }

    private static void resolution(Scene s) {
        switch (s.cue().cue()) {
            case CANCEL -> {
                Vec3 side = s.across().scale(s.localRadius() * (1.1 - s.t() * .45));
                Vec3 height = s.high().scale(s.localRadius() * .70);
                s.stroke(s.from().subtract(side).subtract(height), s.from().add(side).add(height), .038, .89f);
                s.stroke(s.from().subtract(side).add(height), s.from().add(side).subtract(height), .038, .89f);
            }
            case WHIFF -> s.line(s.from(), s.from().lerp(s.to(), .45), .026, s.accent(), .52f);
            case RECOVER -> crest(s, s.from(), s.across(), s.high(), s.localRadius() * (1 - s.t() * .72), .41f);
            case ILLUSION -> {
                Vec3 offset = s.across().scale(.16 + .22 * s.t());
                crest(s, s.to().subtract(offset), s.across(), s.high(), s.localRadius(), .51f);
                crest(s, s.to().add(offset), s.across(), s.high(), s.localRadius() * .81, .32f);
            }
            default -> {}
        }
    }

    private static void crest(Scene s, Vec3 center, Vec3 u, Vec3 v, double r, float gain) {
        double w = Math.clamp(r * .075, .015, .13);
        Vec3 left = center.subtract(u.scale(r));
        Vec3 right = center.add(u.scale(r));
        Vec3 high = center.add(v.scale(r));
        Vec3 low = center.subtract(v.scale(r));
        switch (s.form()) {
            case MEDICINE, CROSS -> {
                s.stroke(left, right, w * 1.3, gain);
                s.stroke(low, high, w * 1.3, gain);
                if (s.form() == Form.CROSS) {
                    Vec3 beam = center.add(v.scale(r * .24));
                    s.stroke(beam.subtract(u.scale(r * .62)), beam.add(u.scale(r * .62)), w * .74, gain);
                } else s.polygon(center, u, v, r * 1.12, Math.PI * .25, 4, .41, w * .59, gain * .8f);
            }
            case WAYFINDING, STEEL, BALLISTIC -> {
                Vec3 c = center.add(v.scale(r * .5));
                s.stroke(left, c, w, gain);
                s.stroke(c, right, w, gain);
                if (s.form() == Form.STEEL) {
                    s.panel(left, c, right, low, gain * .27f);
                    s.line(left, right, w * .56, s.core(), gain * .86f);
                } else if (s.form() == Form.BALLISTIC) s.stroke(low, high, w * .69, gain * .74f);
            }
            case SPATIAL, DOOR, INSTRUMENT, NETWORK -> {
                for (int row : new int[]{-1, 1}) for (int col : new int[]{-1, 1}) {
                    Vec3 corner = center.add(u.scale(col * r)).add(v.scale(row * r));
                    s.stroke(corner, corner.subtract(u.scale(col * r * .41)), w, gain);
                    s.stroke(corner, corner.subtract(v.scale(row * r * (s.form() == Form.DOOR ? .79 : .41))), w, gain);
                }
                if (s.form() == Form.NETWORK) {
                    s.stroke(high, center, w * .69, gain);
                    s.stroke(center, left, w * .69, gain);
                    s.stroke(center, right, w * .69, gain);
                }
            }
            case LENS, REMOTE, CRESCENT -> {
                int n = s.form() == Form.LENS ? 6 : 10;
                s.polygon(center, u, v, r, s.form() == Form.CRESCENT ? .25 : Math.PI * .25, n,
                        s.form() == Form.CRESCENT ? .69 : .85, w, gain);
                if (s.form() == Form.REMOTE) {
                    s.line(left, right, w * .54, s.core(), gain);
                    s.line(low, high, w * .54, s.core(), gain);
                } else if (s.form() == Form.CRESCENT) {
                    s.polygon(center.add(u.scale(r * .34)), u, v, r * .69, .32, n, .49, w * .8, gain * .7f);
                }
            }
            case PAPER, LOOM, WATER, WIRE -> {
                for (int i = -1; i <= 1; i++) {
                    Vec3 start = left.add(v.scale(i * r * .32));
                    Vec3 bend = center.add(v.scale((.23 * Math.sin(s.t() * 5 + i) + i * .32) * r));
                    Vec3 end = right.add(v.scale(i * r * .32));
                    s.stroke(start, bend, w * .72, gain);
                    s.stroke(bend, end, w * .72, gain);
                    if (s.form() == Form.PAPER && i == 0) {
                        s.panel(start, bend, end, center.subtract(v.scale(r * .52)), gain * .31f);
                    }
                }
            }
            case ELECTRIC, FLAME, ELECTRON -> {
                Vec3 bendA = center.add(u.scale(-r * .28)).add(v.scale(-r * .11));
                Vec3 bendB = center.add(u.scale(r * .31)).add(v.scale(r * .26));
                s.stroke(left, bendA, w, gain);
                s.stroke(bendA, bendB, w * 1.25, gain);
                s.stroke(bendB, right, w, gain);
                if (s.form() == Form.FLAME) {
                    s.stroke(bendA, low, w * .72, gain * .78f);
                    s.stroke(bendB, high, w * .72, gain * .78f);
                }
            }
            case DARK_MATTER, CARBON, VECTOR, AXIS, STONE, JADE, CROWN, RUNE -> {
                int count = switch (s.form()) {
                    case DARK_MATTER, CARBON -> 3;
                    case VECTOR, AXIS -> 4;
                    case STONE, CROWN -> 6;
                    case JADE -> 8;
                    default -> 5;
                };
                double phase = s.form() == Form.VECTOR ? Math.PI * .25 : Math.PI * .5;
                s.polygon(center, u, v, r, phase, count, s.form() == Form.DARK_MATTER ? .93 : .68, w, gain);
                if (s.form() == Form.CROWN || s.form() == Form.STONE) {
                    s.stroke(left, high, w, gain);
                    s.stroke(high, right, w, gain);
                } else if (s.form() == Form.JADE) {
                    for (int i = 0; i < 4; i++) {
                        double angle = i * Math.PI * .5;
                        s.line(polar(center, u, v, r * .35, angle), polar(center, u, v, r * .90, angle), w, s.core(), gain);
                    }
                } else if (s.form() == Form.DARK_MATTER) {
                    s.panel(left, high, right, low, gain * .32f);
                    s.stroke(center, high, w, gain);
                }
            }
            case HAND -> {
                s.stroke(left, high, w, gain);
                s.stroke(high, right, w, gain);
                s.stroke(center.subtract(u.scale(r * .47)), low, w * .8, gain * .9f);
                s.stroke(low, center.add(u.scale(r * .47)), w * .8, gain * .9f);
            }
        }
    }

    private static Vec3 polar(Vec3 center, Vec3 u, Vec3 v, double radius, double angle) {
        return center.add(u.scale(Math.cos(angle) * radius)).add(v.scale(Math.sin(angle) * radius));
    }

    private static int mix(int a, int b, double amount) {
        int red = (int) (((a >> 16) & 255) * (1 - amount) + ((b >> 16) & 255) * amount);
        int green = (int) (((a >> 8) & 255) * (1 - amount) + ((b >> 8) & 255) * amount);
        int blue = (int) ((a & 255) * (1 - amount) + (b & 255) * amount);
        return red << 16 | green << 8 | blue;
    }

    private RosterVisualDesign() {}
}
