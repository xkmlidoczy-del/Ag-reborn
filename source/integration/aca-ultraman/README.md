# ACA Ultraman 1.7.0 整合

Ag 重生内置 ACA Ultraman（`academy:ultraman` 附属模组，mod id `aca_ultraman`，沿用独立版的物品、实体、音效与存档 ID），适用于 Minecraft 1.21.1、NeoForge 21.1.252 和 Java 21。客户端和服务端各装一份 Ag 重生整合 JAR，升级时移出单独安装的 ACA Ultraman JAR。

Gradle 从 `source/src/ultra/` 编译 1.7.0（V20.0 M3）源码与资产，并作为 NeoForge Jar-in-Jar 模块打包进主 JAR。

## 嵌入差异

- **隐藏独立创造栏**：检测到 `academy` 已加载时不再注册 `aca_ultraman:ultra_tab` 创造物品栏；19 件变身器与全部物品仍然注册，可通过命令、JEI 与既有存档获取。
- **删除配方**：`data/aca_ultraman/recipe/` 的 6 份配方（含 2 份 `academy` 联动配方）不随整合包提供，未设置替代合成路径。
- **音频采集**：不包含独立版的 QA 专用 `UltraAudioLoopbackMixin`（与本体 `cn.academy.port.fleet.mixin.AudioLoopbackMixin` 对 `com.mojang.blaze3d.audio.Library#init` 的 `alcCreateContext` 重定向冲突）；`UltraAvAudio` 保持惰性，不影响正常游玩。
- **配套属性**：`academy:ability_power`（技能强度）通过 `CombatAttributes` 的实体命名空间分支挂到 `aca_ultraman` 的全部可附属性怪兽上（初始值 0，与 `acabiohum` 实体一致）；`CompatMode.foreignMods()` 将 `aca_ultraman 1.7.0` 视为已审阅的内置模块。
- **键位注意**：独立版默认键位 `V/C/R` 与本体的 `V/C/R` 默认绑定存在重叠，整合环境可按需在「控制」中重绑。

来源与许可见 [NOTICE.md](NOTICE.md)。
