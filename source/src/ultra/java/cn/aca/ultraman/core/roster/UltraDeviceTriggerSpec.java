package cn.aca.ultraman.core.roster;

import java.util.List;
import java.util.Objects;

/**
 * 主变身器使用的钥匙、卡片、水晶或勋章等触发件。
 * 触发件不伪装成独立主变身器，只声明它服务的主设备与目标形态。
 */
public record UltraDeviceTriggerSpec(
        String id,
        String zhName,
        List<String> targetFormIds
) {
    public UltraDeviceTriggerSpec {
        id = Objects.requireNonNull(id, "id").trim();
        zhName = Objects.requireNonNull(zhName, "zhName").trim();
        targetFormIds = targetFormIds == null ? List.of() : targetFormIds.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
        if (id.isEmpty() || zhName.isEmpty()) {
            throw new IllegalArgumentException("Trigger id and zhName must not be empty");
        }
    }
}
