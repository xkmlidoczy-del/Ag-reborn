# ACA Ultraman 1.7.0 整合

Ag 重生内置 ACA Ultraman（`academy:ultraman` 附属模组，mod id `aca_ultraman`，沿用独立版的物品、实体、音效与存档 ID），适用于 Minecraft 1.21.1、NeoForge 21.1.252 和 Java 21。客户端和服务端各装一份 Ag 重生整合 JAR，升级时移出单独安装的 ACA Ultraman JAR。

Gradle 从 `source/src/ultra/` 编译 1.7.0（V20.0 M3）源码与资产，并作为 NeoForge Jar-in-Jar 模块打包进主 JAR。

## 嵌入差异

- **隐藏独立创造栏**：检测到 `academy` 已加载时不再注册 `aca_ultraman:ultra_tab` 创造物品栏；19 件变身器与全部物品仍然注册，可通过命令、JEI 与既有存档获取。
- **删除配方**：`data/aca_ultraman/recipe/` 的 6 份配方（含 2 份 `academy` 联动配方）不随整合包提供，未设置替代合成路径。
- **音频采集**：不包含独立版的 QA 专用 `UltraAudioLoopbackMixin`（与本体 `cn.academy.port.fleet.mixin.AudioLoopbackMixin` 对 `com.mojang.blaze3d.audio.Library#init` 的 `alcCreateContext` 重定向冲突）；`UltraAvAudio` 保持惰性，不影响正常游玩。
- **配套属性（ACA 特色属性/保护结构）**：
  - `academy:ability_power`：`CombatAttributes` 命名空间分支把该属性挂到 `aca_ultraman` 全部可附属性实体；15 只怪兽构造时把基础攻击写入该属性；变身玩家由 `UltraTransformManager` 以瞬态修饰符写入当前形态战斗力（与已入账能力者的成长基础值叠加，不覆盖），退变身移除；QTE 基础伤害读取该属性。
  - 能力者保护：`EsperDamageGuard.registerProtector` 将“变身中的 Ultraman 玩家”登记为受保护能力者——沿用能力者规则拒绝 `generic_kill`（/kill，可由 `EsperProtectionConfig.blockKillCommand` 关闭）、拒绝非法伤害、并将环境伤害按形态强度 `D × 0.001` 缩放；未变身玩家不受影响。绝对伤害（`BYPASSES_INVULNERABILITY`）不再被奥特屏障的 0.15×/至高超限取消逻辑吞掉，而是交由 ACA 守卫判定。
  - 护盾霸体：`PlayerShieldArmor.registerWristShield` 已改为可叠加提供者；奥特屏障或超级红球激活期间按“持盾/霸体”处理（无击退、免疫有害效果、取消非攻击伤害）。
  - 伤害账本：Ultra 的 QTE、光线、弹射/必杀、怪兽近战通过反射桥 `cn.aca.ultraman.academy.UltraAcademyBridge` 调用 `NativeCombatDamage.hurtSkill / hurt`（缺 academy 时自动回退原版 `hurt`，独立版行为不变）；形态切换改最大生命后调用 `CapacityProfile.equipmentChanged`。
  - `CompatMode.foreignMods()` 将 `aca_ultraman 1.7.0` 视为已审阅的内置模块；代码侧联动全部为反射 + 可选降级，`ultra` sourceSet 不需编译依赖主模块。
  - 数值屏障：`UltraBarrier` 在屏障触发时按形态建立数值池（`maxHealthBonus×1.5+60`，究极形态×2.5），经 `ExternalShieldHooks` → `NativeShieldEvent` 吸收伤害，池空即破盾；ACA 缺席时沿用原 0.15×/至高超限逻辑。
  - 究极形态保命：闪耀迪迦 / 究极赛罗 / 诺亚 / 雷杰多 / 麦克斯银河在非绝对致死伤害下，每 120 s 触发一次“光之奇迹”（驳回死亡、回满、重建屏障）。
  - 目标策略：`UltraAcademyBridge.canHarm` 应用 `ControlRelations.allied`、同队与 `AcademyConfig.ATTACK_PLAYERS` 到 QTE / 光线 / 弹射 / AoE。
  - 在册能力者变身不免费回血：`HighPowerCombat.enabled(player)` 时跳过 Ultra 原有的满血/85% 抬血。
  - 暂未纳入：`HighPowerCombat.enroll` 精确账本/分类护盾、`CapacityProfile` 保护容量、Alien X 式的超高数值（1500 万攻击力/10 亿屏障）与 Ascalon 式无条件硬免疫。
- **键位注意**：独立版默认键位 `V/C/R` 与本体的 `V/C/R` 默认绑定存在重叠，整合环境可按需在「控制」中重绑。

来源与许可见 [NOTICE.md](NOTICE.md)。
