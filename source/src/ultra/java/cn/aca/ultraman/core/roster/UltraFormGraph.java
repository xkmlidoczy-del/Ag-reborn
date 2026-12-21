package cn.aca.ultraman.core.roster;

import cn.aca.ultraman.core.UltraHeroRegistry;
import cn.aca.ultraman.core.UltraHeroSpec;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 可校验的形态图谱。内建图谱覆盖当前 19 名角色的全部 46 个形态；
 * 类型支持 BASE / MODE / ARMOR / BOOST / FUSION / DARK，M3 已实装真实 ARMOR 武装节点。
 */
public final class UltraFormGraph {
    private static final UltraFormGraph BUILTIN = buildBuiltin();

    private final Map<String, UltraFormNode> nodes;
    private final Map<String, List<UltraFormNode>> nodesByHero;

    private UltraFormGraph(Collection<UltraFormNode> source) {
        Map<String, UltraFormNode> index = new LinkedHashMap<>();
        Map<String, List<UltraFormNode>> byHero = new LinkedHashMap<>();
        for (UltraFormNode node : source) {
            UltraFormNode previous = index.putIfAbsent(node.key(), node);
            if (previous != null) {
                throw new IllegalArgumentException("Duplicate form graph node: " + node.key());
            }
            byHero.computeIfAbsent(node.heroId(), ignored -> new ArrayList<>()).add(node);
        }
        Map<String, List<UltraFormNode>> immutable = new LinkedHashMap<>();
        byHero.forEach((hero, list) -> immutable.put(hero, List.copyOf(list)));
        this.nodes = Collections.unmodifiableMap(index);
        this.nodesByHero = Collections.unmodifiableMap(immutable);
        List<String> structuralErrors = validateStructure();
        if (!structuralErrors.isEmpty()) {
            throw new IllegalArgumentException("Invalid form graph:\n - " + String.join("\n - ", structuralErrors));
        }
    }

    public static UltraFormGraph of(Collection<UltraFormNode> nodes) {
        return new UltraFormGraph(nodes);
    }

    public static UltraFormGraph builtin() {
        return BUILTIN;
    }

    public static UltraFormNode node(String heroId, String formId) {
        return BUILTIN.get(heroId, formId);
    }

    public static List<UltraFormNode> nodes(String heroId) {
        return BUILTIN.nodesFor(heroId);
    }

    public static String baseFormId(String heroId) {
        return BUILTIN.baseForm(heroId);
    }

    public UltraFormNode get(String heroId, String formId) {
        if (heroId == null || formId == null) return null;
        return nodes.get(UltraFormNode.key(heroId, formId));
    }

    public List<UltraFormNode> nodesFor(String heroId) {
        return nodesByHero.getOrDefault(heroId, List.of());
    }

    public String baseForm(String heroId) {
        for (UltraFormNode node : nodesFor(heroId)) {
            if (node.type() == UltraFormNodeType.BASE) return node.formId();
        }
        return null;
    }

    public Collection<UltraFormNode> all() {
        return nodes.values();
    }

    /**
     * 与角色/形态注册表交叉校验。返回空列表表示图谱与可玩模型完全对齐。
     */
    public List<String> validateAgainstRegistry(Collection<UltraHeroSpec> heroes) {
        List<String> errors = new ArrayList<>();
        Set<String> expectedKeys = new HashSet<>();

        for (UltraHeroSpec hero : heroes) {
            List<UltraFormNode> graphNodes = nodesFor(hero.id());
            if (graphNodes.isEmpty()) {
                errors.add("Hero has no form graph: " + hero.id());
                continue;
            }
            long baseCount = graphNodes.stream().filter(n -> n.type() == UltraFormNodeType.BASE).count();
            if (baseCount != 1) {
                errors.add("Hero must have exactly one BASE node: " + hero.id() + " (found " + baseCount + ")");
            } else {
                UltraFormNode base = graphNodes.stream()
                        .filter(n -> n.type() == UltraFormNodeType.BASE)
                        .findFirst()
                        .orElseThrow();
                if (!base.formId().equals(hero.defaultForm().id())) {
                    errors.add("Hero default form must be the BASE node: " + hero.id()
                            + " (default=" + hero.defaultForm().id() + ", base=" + base.formId() + ")");
                }
            }
            for (UltraHeroSpec.UltraFormSpec form : hero.forms()) {
                String key = UltraFormNode.key(hero.id(), form.id());
                expectedKeys.add(key);
                if (!nodes.containsKey(key)) {
                    errors.add("Registered form has no graph node: " + key);
                }
            }
            for (UltraFormNode node : graphNodes) {
                boolean registered = hero.forms().stream().anyMatch(form -> form.id().equals(node.formId()));
                if (!registered) {
                    errors.add("Unknown form in graph: " + node.key());
                }
            }
        }

        for (String actualKey : nodes.keySet()) {
            if (!expectedKeys.contains(actualKey)) {
                errors.add("Graph node has no registered form: " + actualKey);
            }
        }
        return List.copyOf(errors);
    }

    private List<String> validateStructure() {
        List<String> errors = new ArrayList<>();
        for (Map.Entry<String, List<UltraFormNode>> heroEntry : nodesByHero.entrySet()) {
            String heroId = heroEntry.getKey();
            List<UltraFormNode> heroNodes = heroEntry.getValue();
            long baseCount = heroNodes.stream().filter(n -> n.type() == UltraFormNodeType.BASE).count();
            if (baseCount != 1) {
                errors.add(heroId + " must define exactly one BASE node (found " + baseCount + ")");
            }
            for (UltraFormNode node : heroNodes) {
                if (node.type() != UltraFormNodeType.BASE && node.parentIds().isEmpty()) {
                    errors.add(node.key() + " must declare at least one parent");
                }
                for (String parentId : node.parentIds()) {
                    if (!nodes.containsKey(UltraFormNode.key(heroId, parentId))) {
                        errors.add(node.key() + " references missing parent " + parentId);
                    }
                }
                if (node.type() == UltraFormNodeType.FUSION && node.durationTicks() <= 0) {
                    errors.add(node.key() + " is FUSION but has no finite duration");
                }
                for (String partnerKey : node.resonancePartnerKeys()) {
                    if (!partnerKey.contains(":")) {
                        errors.add(node.key() + " declares malformed resonance partner key " + partnerKey);
                    } else if (!nodes.containsKey(partnerKey)) {
                        errors.add(node.key() + " references unknown resonance partner " + partnerKey);
                    }
                }
            }
            Set<String> visiting = new LinkedHashSet<>();
            Set<String> visited = new HashSet<>();
            for (UltraFormNode node : heroNodes) {
                detectCycle(node, visiting, visited, errors);
            }
        }
        return errors;
    }

    private void detectCycle(UltraFormNode node, Set<String> visiting, Set<String> visited, List<String> errors) {
        if (visited.contains(node.key())) return;
        if (!visiting.add(node.key())) {
            errors.add("Form graph contains a parent cycle at " + node.key());
            return;
        }
        for (String parentId : node.parentIds()) {
            UltraFormNode parent = nodes.get(UltraFormNode.key(node.heroId(), parentId));
            if (parent != null) detectCycle(parent, visiting, visited, errors);
        }
        visiting.remove(node.key());
        visited.add(node.key());
    }

    private static UltraFormGraph buildBuiltin() {
        List<UltraFormNode> nodes = List.of(
                base("ultraman", "type_c"),
                base("seven", "base"),
                base("taro", "base"),
                base("mebius", "base"),
                boost("mebius", "brave", 0, 180, 24, "base"),
                base("zero", "base"),
                boost("zero", "ultimate", 0, 240, 30, "base"),
                base("joneus", "base"),
                base("titus", "base"),
                base("orb", "spacium_zeperion"),
                mode("orb", "burnmite", 160, 20, "spacium_zeperion"),
                mode("orb", "hurricane_slash", 160, 20, "spacium_zeperion"),
                boost("orb", "origin", 0, 240, 30, "spacium_zeperion", "burnmite", "hurricane_slash"),
                base("z", "alpha_edge"),
                mode("z", "beta_smash", 160, 20, "alpha_edge"),
                mode("z", "gamma_future", 160, 20, "alpha_edge"),
                boost("z", "delta_rise_claw", 0, 240, 30, "alpha_edge", "beta_smash", "gamma_future"),
                base("tiga", "multi"),
                mode("tiga", "power", 160, 20, "multi"),
                mode("tiga", "sky", 160, 20, "multi"),
                boost("tiga", "glitter", 0, 220, 30, "multi", "power", "sky"),
                base("gaia", "v2"),
                boost("gaia", "supreme", 0, 220, 28, "v2"),
                base("dyna", "flash"),
                mode("dyna", "strong", 140, 18, "flash"),
                mode("dyna", "miracle", 140, 18, "flash"),
                base("agul", "v1"),
                boost("agul", "v2", 0, 180, 24, "v1"),
                boost("agul", "supreme", 0, 240, 30, "v2"),
                base("cosmos", "luna"),
                mode("cosmos", "corona", 120, 18, "luna"),
                boost("cosmos", "eclipse", 0, 180, 24, "luna", "corona"),
                boost("cosmos", "space_corona", 0, 180, 24, "corona"),
                boost("cosmos", "future", 0, 260, 32, "eclipse", "space_corona"),
                fusion("cosmos", "legend", 300, 500, 60,
                        List.of("eclipse", "space_corona", "future"),
                        List.of("justice:standard", "justice:crusher"), true),
                base("justice", "standard"),
                mode("justice", "crusher", 140, 20, "standard"),
                base("nexus", "anphans"),
                boost("nexus", "junis", 0, 180, 24, "anphans"),
                boost("nexus", "junis_blue", 0, 200, 26, "junis"),
                boost("nexus", "noa", 0, 320, 36, "junis", "junis_blue"),
                base("max", "base"),
                armor("max", "galaxy", 180, 24, "base"),
                base("hikari", "hunter_knight"),
                boost("hikari", "hikari", 0, 180, 24, "hunter_knight"),
                base("belial", "base")
        );
        UltraFormGraph graph = new UltraFormGraph(nodes);
        List<String> errors = graph.validateAgainstRegistry(UltraHeroRegistry.all());
        if (!errors.isEmpty()) {
            throw new IllegalStateException("Built-in form graph mismatch:\n - " + String.join("\n - ", errors));
        }
        return graph;
    }

    private static UltraFormNode base(String heroId, String formId) {
        return new UltraFormNode(heroId, formId, UltraFormNodeType.BASE, List.of(), 0, 0, 0, false);
    }

    private static UltraFormNode mode(String heroId, String formId, int energyCost, int cooldownTicks, String... parents) {
        return new UltraFormNode(heroId, formId, UltraFormNodeType.MODE, List.of(parents), 0, energyCost, cooldownTicks, false);
    }

    private static UltraFormNode armor(String heroId, String formId, int energyCost, int cooldownTicks, String... parents) {
        return new UltraFormNode(heroId, formId, UltraFormNodeType.ARMOR, List.of(parents), 0, energyCost, cooldownTicks, false);
    }

    private static UltraFormNode boost(String heroId, String formId, int durationTicks, int energyCost,
                                       int cooldownTicks, String... parents) {
        return new UltraFormNode(heroId, formId, UltraFormNodeType.BOOST, List.of(parents), durationTicks, energyCost, cooldownTicks, false);
    }

    private static UltraFormNode fusion(String heroId, String formId, int durationTicks, int energyCost,
                                        int cooldownTicks, List<String> parents,
                                        List<String> resonancePartnerKeys, boolean soloBondAllowed) {
        return new UltraFormNode(heroId, formId, UltraFormNodeType.FUSION, parents, durationTicks, energyCost,
                cooldownTicks, true, resonancePartnerKeys, soloBondAllowed);
    }
}
