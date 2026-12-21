package cn.aca.ultraman.core.roster;

import java.util.Objects;
import java.util.List;

/**
 * 主变身器或原初光契约的静态定义。
 */
public record UltraTransformationDeviceSpec(
        String id,
        String zhName,
        String heroId,
        UltraDeviceFamily family,
        boolean primaryDevice,
        String gestureHint,
        List<UltraDeviceTriggerSpec> triggers,
        List<String> compatibilityAliases
) {
    public UltraTransformationDeviceSpec {
        String normalizedId = Objects.requireNonNull(id, "id").trim();
        id = normalizedId;
        zhName = Objects.requireNonNull(zhName, "zhName").trim();
        heroId = Objects.requireNonNull(heroId, "heroId").trim();
        family = Objects.requireNonNull(family, "family");
        gestureHint = gestureHint == null ? "" : gestureHint.trim();
        triggers = triggers == null ? List.of() : List.copyOf(triggers);
        compatibilityAliases = compatibilityAliases == null ? List.of() : compatibilityAliases.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty() && !s.equals(normalizedId))
                .distinct()
                .toList();
        if (id.isEmpty() || zhName.isEmpty() || heroId.isEmpty()) {
            throw new IllegalArgumentException("Device id, name and heroId must not be empty");
        }
    }

    public boolean hasTriggers() {
        return !triggers.isEmpty();
    }

    public String triggerSummary() {
        return triggers.stream().map(UltraDeviceTriggerSpec::zhName).reduce((a, b) -> a + " / " + b).orElse("");
    }
}
