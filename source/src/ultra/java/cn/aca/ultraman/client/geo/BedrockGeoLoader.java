package cn.aca.ultraman.client.geo;

import com.google.gson.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 标准 Bedrock 1.12.0 .geo.json 解析器（V7.0）：
 * 同时支持：
 * 1. `poly_mesh`（`normalized_uvs`、`positions`、`normals`、`uvs`、`polys` 四边形/三角形平滑顶点法线曲面网格）；
 * 2. `cubes` Per-Face UV 对象格式（north/south/east/west/up/down -> uv + uv_size）；
 * 3. `cubes` 传统 Box-UV 数组格式（15 只怪兽向后兼容）。
 */
public final class BedrockGeoLoader {
    private static final String[] FACE_ORDER = {"north", "south", "east", "west", "up", "down"};
    private static final Map<ResourceLocation, BedrockGeoModel> CACHE = new HashMap<>();

    private BedrockGeoLoader() {}

    public static void clearCache() {
        CACHE.clear();
    }

    public static BedrockGeoModel load(ResourceLocation loc) {
        return CACHE.computeIfAbsent(loc, BedrockGeoLoader::readInternal);
    }

    private static BedrockGeoModel readInternal(ResourceLocation loc) {
        try {
            Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(loc);
            if (res.isEmpty()) return null;
            try (var reader = new InputStreamReader(res.get().open(), StandardCharsets.UTF_8)) {
                return parseFromReader(reader);
            }
        } catch (Exception e) {
            return null;
        }
    }

    public static BedrockGeoModel parseFromReader(Reader reader) {
        JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
        JsonArray geos = root.getAsJsonArray("minecraft:geometry");
        if (geos == null || geos.isEmpty()) return null;
        JsonObject geo = geos.get(0).getAsJsonObject();
        JsonObject desc = geo.getAsJsonObject("description");
        int texW = desc.has("texture_width") ? desc.get("texture_width").getAsInt() : 128;
        int texH = desc.has("texture_height") ? desc.get("texture_height").getAsInt() : 128;

        Map<String, BedrockGeoModel.Bone> bones = new LinkedHashMap<>();
        List<BedrockGeoModel.Bone> rootBones = new ArrayList<>();

        JsonArray boneArr = geo.getAsJsonArray("bones");
        if (boneArr != null) {
            for (JsonElement el : boneArr) {
                JsonObject bo = el.getAsJsonObject();
                String name = bo.get("name").getAsString();
                String parent = bo.has("parent") ? bo.get("parent").getAsString() : "";
                float[] pivot = vec3(bo.getAsJsonArray("pivot"), 0, 0, 0);
                float[] rot = vec3(bo.getAsJsonArray("rotation"), 0, 0, 0);
                boolean mirror = bo.has("mirror") && bo.get("mirror").getAsBoolean();

                List<BedrockGeoModel.Cube> cubes = new ArrayList<>();
                if (bo.has("cubes")) {
                    for (JsonElement ce : bo.getAsJsonArray("cubes")) {
                        JsonObject co = ce.getAsJsonObject();
                        float[] origin = vec3(co.getAsJsonArray("origin"), 0, 0, 0);
                        float[] size = vec3(co.getAsJsonArray("size"), 1, 1, 1);
                        float[] cPivot = co.has("pivot") ? vec3(co.getAsJsonArray("pivot"), pivot[0], pivot[1], pivot[2]) : pivot;
                        float[] cRot = co.has("rotation") ? vec3(co.getAsJsonArray("rotation"), 0, 0, 0) : new float[]{0, 0, 0};
                        float inflate = co.has("inflate") ? co.get("inflate").getAsFloat() : 0f;
                        boolean cMirror = co.has("mirror") ? co.get("mirror").getAsBoolean() : mirror;

                        JsonElement uvEl = co.get("uv");
                        if (uvEl != null && uvEl.isJsonObject()) {
                            JsonObject uvObj = uvEl.getAsJsonObject();
                            float[][] perFace = new float[6][];
                            for (int fi = 0; fi < FACE_ORDER.length; fi++) {
                                String fn = FACE_ORDER[fi];
                                if (uvObj.has(fn) && uvObj.get(fn).isJsonObject()) {
                                    JsonObject fo = uvObj.getAsJsonObject(fn);
                                    float[] fuv = vec2(fo.getAsJsonArray("uv"), 0, 0);
                                    float[] fsz = fo.has("uv_size") ? vec2(fo.getAsJsonArray("uv_size"), 1, 1) : new float[]{1, 1};
                                    perFace[fi] = new float[]{fuv[0], fuv[1], fsz[0], fsz[1]};
                                }
                            }
                            cubes.add(new BedrockGeoModel.Cube(origin, size, cPivot, cRot, inflate, cMirror, 0f, 0f, perFace));
                        } else {
                            float[] uv = (uvEl != null && uvEl.isJsonArray()) ? vec2(uvEl.getAsJsonArray(), 0, 0) : new float[]{0, 0};
                            cubes.add(new BedrockGeoModel.Cube(origin, size, cPivot, cRot, inflate, cMirror, uv[0], uv[1], null));
                        }
                    }
                }

                BedrockGeoModel.PolyMesh polyMesh = null;
                if (bo.has("poly_mesh") && bo.get("poly_mesh").isJsonObject()) {
                    polyMesh = parsePolyMesh(bo.getAsJsonObject("poly_mesh"));
                }

                var bone = new BedrockGeoModel.Bone(name, parent, pivot, rot, cubes, polyMesh);
                bones.put(name, bone);
            }
        }
        for (BedrockGeoModel.Bone bone : bones.values()) {
            if (bone.parent().isEmpty() || !bones.containsKey(bone.parent())) {
                rootBones.add(bone);
            } else {
                bones.get(bone.parent()).children().add(bone);
            }
        }
        return new BedrockGeoModel(texW, texH, rootBones, bones);
    }

    private static BedrockGeoModel.PolyMesh parsePolyMesh(JsonObject pm) {
        boolean normUvs = pm.has("normalized_uvs") && pm.get("normalized_uvs").getAsBoolean();

        JsonArray posArr = pm.getAsJsonArray("positions");
        JsonArray nrmArr = pm.getAsJsonArray("normals");
        JsonArray uvArr = pm.getAsJsonArray("uvs");
        JsonArray polyArr = pm.getAsJsonArray("polys");
        if (posArr == null || nrmArr == null || uvArr == null || polyArr == null) {
            return null;
        }

        float[][] positions = new float[posArr.size()][3];
        for (int i = 0; i < posArr.size(); i++) {
            positions[i] = vec3(posArr.get(i).getAsJsonArray(), 0f, 0f, 0f);
        }

        float[][] normals = new float[nrmArr.size()][3];
        for (int i = 0; i < nrmArr.size(); i++) {
            normals[i] = vec3(nrmArr.get(i).getAsJsonArray(), 0f, 1f, 0f);
        }

        float[][] uvs = new float[uvArr.size()][2];
        for (int i = 0; i < uvArr.size(); i++) {
            uvs[i] = vec2(uvArr.get(i).getAsJsonArray(), 0f, 0f);
        }

        List<int[][]> polys = new ArrayList<>(polyArr.size());
        for (int i = 0; i < polyArr.size(); i++) {
            JsonElement pe = polyArr.get(i);
            if (!pe.isJsonArray()) continue;
            JsonArray verts = pe.getAsJsonArray();
            if (verts.size() < 3) continue;
            int[][] poly = new int[verts.size()][3];
            boolean valid = true;
            for (int k = 0; k < verts.size(); k++) {
                JsonArray vi = verts.get(k).getAsJsonArray();
                if (vi == null || vi.size() < 3) {
                    valid = false;
                    break;
                }
                int pi = vi.get(0).getAsInt();
                int ni = vi.get(1).getAsInt();
                int ui = vi.get(2).getAsInt();
                if (pi < 0 || pi >= positions.length || ni < 0 || ni >= normals.length || ui < 0 || ui >= uvs.length) {
                    valid = false;
                    break;
                }
                poly[k][0] = pi;
                poly[k][1] = ni;
                poly[k][2] = ui;
            }
            if (valid) {
                polys.add(poly);
            }
        }
        return new BedrockGeoModel.PolyMesh(normUvs, positions, normals, uvs, polys);
    }

    private static float[] vec3(JsonArray arr, float x, float y, float z) {
        if (arr == null || arr.size() < 3) return new float[]{x, y, z};
        return new float[]{arr.get(0).getAsFloat(), arr.get(1).getAsFloat(), arr.get(2).getAsFloat()};
    }

    private static float[] vec2(JsonArray arr, float u, float v) {
        if (arr == null || arr.size() < 2) return new float[]{u, v};
        return new float[]{arr.get(0).getAsFloat(), arr.get(1).getAsFloat()};
    }
}
