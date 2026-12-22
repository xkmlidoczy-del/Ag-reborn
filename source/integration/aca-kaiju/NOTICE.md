# NOTICE

Godzilla: Voxel Titan Edition（`godzilla` 6.0.0）源码与精简资产来自独立仓 `kaiju-box-models`（分支 `feat/neoforge-1.21.1`，commit `91b623b`）。上游 `META-INF/neoforge.mods.toml` 声明 `license="All Rights Reserved"`（用户自有工程）。

嵌入 Ag 重生（`academy`）时做了以下调整：
- 移除全部未使用的 LabPBR `*_n.png`/`*_s.png` 贴图并压缩动画/几何 JSON（继承自 `kaiju-box-models` `6720401` 精简版，资源约 `7.1 MiB`）。
- 接入可选反射桥 `KaijuAcademyBridge`，在加载 `academy` 时将伤害路由至 `NativeCombatDamage.hurt` / `hurtSkill`、安装 `academy:ability_power` 属性并遵循 `AcademyConfig.ATTACK_PLAYERS` 与 `ControlRelations.allied`。
- 将全部 16 只怪兽的基础生命、攻击、护甲、护甲韧性、抗击退与技能伤害倍率对齐至 `aca_ultraman` 战斗梯队，能量/吐息类技能改为 `55%` 物理 + `45%` 穿甲能量分段结算。
- 创造栏注册按 `academy` 是否加载进行门控（独立运行时保留独立创造栏；嵌入 ACA 时将 16 枚刷怪蛋追加至原版 `SPAWN_EGGS` 栏）。
