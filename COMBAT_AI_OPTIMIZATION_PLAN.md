# ACA 本体人物战斗 AI 优化设计方案

> **适用代码库**：`/Volumes/Lenovo/ACA_0.81.2/work/gemini_domain_remake_20261128/repo/source`
> **涉及模块**：`src/hum/java/cn/academy/biohum/`（100 名剧情人物战斗 AI 与领域系统）、`src/main/java/cn/academy/port/city/CityNpcCombat.java`（主模块城市 NPC 战斗逻辑）
> **文档状态**：**核心模块 A / B / C 已落地**（`c77657c3`、`5602da57` 及 2026-12-29 `IronGolem` 共鸣核误识别修复与 `TokenEvents` 登出清理；`acabiohum_combat_qa` 自动化回归已接入验证）。客户端实机录屏验收与跨模块联动（`CityDefense`/`ultra`/`TitanEntity`）列为后续待办。

## 1. 背景与核心痛点总结

在实机体验 ACA 本体剧情人物战斗时，存在三类最直接影响战斗爽感与可读性的问题：

1. **攻击手感发僵、不连贯**：人物出招像“原地罚站搓招”，招式之间有明显顿挫，近身对抗缺乏拉扯感，且容易被轻击连点打断成木桩。
2. **攻击频繁落空**：近战挥击极易打空气，光束与地面大招在目标正常走位时经常打空，远程弹丸轻易被平移躲开，部分技能蓄力结束甚至会无故哑火并白吞冷却。
3. **构建大型战斗建筑的人物“体型小、找不到、打不到”**：奥帝努斯、僧正、右方之火、亚雷斯塔等人物展开几十格规模的实心建筑/领域后，本体依然是极小碰撞箱（甚至 15cm 妖精体型），AI 还会主动退到自家建筑背面隔墙轰炸，玩家在建筑迷宫里找不到人，攻击建筑本身也毫无收益。

---

## 2. 现状代码根因诊断

### 2.1 攻击手感不对的根因

| 问题现象 | 代码位置 | 根因说明 |
| :--- | :--- | :--- |
| 出招全程原地罚站 | `HumNpc.CombatGoal.tick()`、`CloseCombat.begin()`、`CombatSkills.start()` | 只要 `!technique().isEmpty() \|\| !casting().isEmpty()`，`CombatGoal` 直接 `return`，整个 `castWindup() + move.recovery()` 期间完全锁死移动与决策；起手均调用 `npc.getNavigation().stop()`。 |
| 近战缺乏突进压迫感 | `CastMotion.shapeCharacterPose()` | 前倾动作仅在模型空间移动 `ROOT_Z`（`-0.035` 至 `-0.14`），实体在世界坐标中零位移，视觉前冲与实际碰撞体脱节。 |
| 招与招之间明显发呆 | `HumNpc.CombatGoal.tick()`、`CityNpcCombat.java` | 招后额外追加 `delay = 8`（`CombatTactics.choose` 后）、`delay = 5`（`CloseCombat.react` 后）或 `4 + (getId() & 3)` ticks，再叠加 `repath = 11 + (getId() & 3)` ticks 的重寻路间隔；主模块 `CityNpcCombat` 同样在 `runtime.busy()` 时停寻路、`nextDecision = now + 8`，且 `distance <= 3` 停步后缺少近战兜底。 |
| 受击硬直生硬、易被打成木桩 | `Abilities.damaged()` | 无护盾霸体且空闲时直接塞入 `close_<id>_flinch`（仅在 `signatureAge() >= 4` 且敌方 `HumNpc` 正挥击中可取消），未区分轻重受击。 |
| 高阶非武斗派近身过于被动 | `CloseCombat.allowsCloseStrike()` | `Tier >= T3` 且不在 21 人 `MARTIAL_MELEE_ACTORS` 名单内的角色被禁止使用 `close_*_strike`，被贴到 `< 3.25` 格内只能被动触发 `close_*_react`（格挡/躲闪）。 |

### 2.2 攻击频繁落空的根因

1. **近战“极窄骨骼端点扫掠 + 停步无垫步”**：
   - `CloseCombat.canReach()` 按武器长度（`FIST 1.18`、`SHORT 1.55`、`SWORD 1.9`、`SPEAR 2.12`、`LONG_SWORD 2.75`）乘以 `phaseScale()` 加 `target.getBbWidth() * 0.42` 判定够得着后立刻停步。
   - 前摇期间目标只需后撤 `0.3~0.6` 格，到仅 **4 tick** 的有效判定窗（`age >= move.windup() && age <= move.windup() + 3`）时，基于 `CastMotion.armPoint(...)` 计算的极细轨迹（`thickness` 仅 `FIST 0.19`、`SHORT 0.16`、`SWORD 0.13`、`LONG_SWORD 0.12`、`SPEAR 0.11`、`MACE 0.22`）便会直接挥空并触发 `WHIFF`。
   - 叠加三项严苛限制：进入 `windup` 后立刻停止 `faceCast` 转向；`HumNpc.faceCast()` 将近战俯仰角硬锁在 `±30°`；`canReach()` 限制严格手部高度带（`handHeight + 0.85 * scale` 到 `- 0.75 * scale`）；`CloseCombat.contact()` 只要胸口高度（`0.68 * bbHeight`）到命中点之间碰到任意一块半砖/楼梯/栅栏（`SkillTrajectory.surface(...).block() != null`）就判阻挡。
2. **光束与点目标技能在起手冻结静态坐标**：
   - `CombatTactics.choose()` 对 `acceptsBeamLead(skill)`（`RAIL`/`RAY`/`PLASMA` 且 `windup >= 8`）在起手时按 `clamp(windup * 0.4, 4, 7)` ticks 预估一个最多偏移 `1.6` 格的静态 `pendingPoint`。
   - `HumNpc.tick()` 在整个前摇内锁死瞄向该过时坐标，不再跟踪目标。地面点技能（`COLD`、`SHADE`、`IRON_COLOSSUS`、`VECTOR_THROW`、`UPHEAVE`、`WONDERLAND`、`sutra_pillar_cage`、`tectonic_clap_convergence`）同样在起手锁点。
   - `OthinusDuel.java` 的 `moonTick`（延迟 34 ticks）、`spearTick`（延迟 12 ticks）、`arrowsTick`（延迟 `22 + cursor * 5` 最多 67 ticks）也在创建 `Attack` 时即冻结起止坐标，全程无再追踪。
3. **投射物零预判、零膨胀**：
   - `Abilities.bolt()` 直接朝出手瞬间的 `target.getBoundingBox().getCenter()` 直线发射，无速度提前量与微追踪；`AbilityBolt.tick()` 走原版窄碰撞箱检测，平移即可轻松躲开。
4. **前摇结束二次校验哑火 + 矮掩体挡 AoE**：
   - `Abilities.finish()` 在前摇结束时再次调用 `CombatSkills.eligible()`，目标稍退一步超射程或擦到单格掩体就会静默 `CANCEL`，但冷却已在 `start()` 扣除。
   - `CombatSkills.burst()` 的范围爆炸也检查 `SkillTrajectory.surface(world, center, e.getBoundingBox().getCenter()).block() != null`，刚生成的战斗地形里一块半砖或台阶即可挡掉整次 AoE 伤害。

### 2.3 大型战斗建筑人物“找不到、打不到”的根因

1. **体量极度失衡**：
   - **奥帝努斯（`othinus`）**：`EncounterDomainManager` 展开半径 **24 格（直径 48m）** 的相位剪切断裂街区（`+3m` 高架、`-2m` 下沉路、桥墩、拱门），默认 `nt10_after` 形态 `scale = 0.08333333333333333`（15cm 妖精，碰撞箱 `0.05 × 0.15` 格，且 `phaseScale() < 0.3f` 时渲染距离压至 64m）；人形 `nt09_magic_god` 偏好距离达 `19.0` 格。
   - **僧正（`high_priest`）**：`startPriestRidge` 生成 **40×40 格、高 7~8+ 格** 的实心构造山脊，叠加 `sutra_pillar_cage`（6 根石柱）与 `tectonic_clap_convergence`（双侧合拢巨墙），本体仅普通小人形，站在 `11.5` 格外的山脊/石柱后。
   - **右方之火（`fiamma`）**：`bethlehem_star` 通过 `WorldEffects.fortress` 在 `+10m` 高空生成多层巨型浮空要塞（底盘下探 `-7`、主尖塔 `+12`、四角塔楼），本体在 `16.0` 格外极难辨认。
   - **亚雷斯塔（`aleister`）**：`WindowlessBuilding` 为 **25×56×25** 封闭高塔，本体位于 `Y = +36` 的 `BARRIER` 舱室内（`0.78 × 3.6` 碰撞箱），常规战斗难以直接接触。
   - 其他领域/建筑系（`alice`、`niang_niang`、`nephthys`、`crc`、`aureolus`、`kakine`、`accelerator` 等）同样存在实体被自建地形淹没的问题。
2. **AI 行为与建筑结构互相冲突**：
   - `CombatTactics.Movement.preferred()` 对 T6/T7 施法者设定的偏好距离高达 `16~19` 格，`< preferred * 0.56`（`9~10.6` 格）即后撤，地面寻路直接把人物带到自家建筑背面。
   - T6/T7 技能（`tier().rank >= 6` 在 `Rc9CosmicArts.allows` 与 `CombatTactics.choose`）允许无视视线释放，形成“AI 躲墙后单方面隔山打牛、玩家满场找人”的死循环。
3. **建筑本身缺乏空间引导与交互收益**：
   - 无 `ServerBossEvent` Boss 血条、无遮挡透视轮廓、无建筑核心→本体的能量牵引视觉线。
   - 玩家攻击巨型建筑本身对施法者零伤害、无破防收益，导致建筑沦为纯视觉噪音和寻路障碍。

---

## 3. 总体优化架构

本次优化围绕三大支柱展开，原则是**“视觉保留高精度与华丽感，判定与 AI 转向强游戏性宽容与清晰攻防博弈”**：

1. **动作流与手感重构**：将“起手锁死”改为“三段式动作窗口 + 物理垫步 + 可取消后摇 + 韧性分级硬直”。
2. **防落空与博弈重构**：近战改“骨骼视觉 + 3D 宽容扫掠双轨”；光束/大招改“前摇实时追踪 + 末段 4~6 tick 锁线预警”；弹道加轻度提前量与碰撞膨胀；消除末段白吞冷却。
3. **大型战斗建筑 Boss 化闭环**：为建筑系角色建立“**高台舞台显位 + 空间定位三件套 + 可击破共鸣核心（伤本体 + 破阵坠落） + 禁止隔墙白嫖**”的完整交互循环。

---

## 4. 模块级详细改造方案

### 模块 A：近战手感与命中重构

**主要涉及文件**：`HumNpc.java`、`CloseCombat.java`、`ObbSweep.java`、`CastMotion.java`、`CombatSkills.java`、`Abilities.java`、`CityNpcCombat.java`

#### A1. 三段式动作窗口与物理垫步（解决发僵与原地挥空）
将单次近战招式 `total = windup + recovery` 拆分为 4 个行为子阶段：
- **前摇前半段（`0 <= age < windup - 2`）**：允许低速微步（30%~45% 移速）并持续调用 `faceCast(liveTarget)` 修正朝向，不再一进前摇就停步锁死。
- **垫步突进窗（`age == max(0, windup - 2)`）**：计算目标水平距离 `dist`，若 `1.1 < dist <= reach + 1.4`，向实体 `deltaMovement` 注入一次短距前冲速度（等效步进 `0.28~0.55` 格，按武器类型区分，贴脸 `<= 1.1` 格时截断防止穿模），同时锁定最终挥击朝向。
- **有效判定窗（`windup <= age <= windup + 4`，由 4 tick 微扩至 5 tick）**：执行双轨命中检测，命中即施加顿帧/击退反馈并停止多余冲量。
- **后摇取消窗（`age >= windup + recovery * 0.65`）**：若目标已拉开距离或 AI 已选定下一段连招，允许提前用移动或连段派生取消剩余后摇。

#### A2. 近战双轨命中判定（解决挥空与地形卡判）
保留 `CastMotion.armPoint(...)` 驱动刀光、轨迹粒子与精确击中特效，但在 `CloseCombat.contact()` 中新增基于 `ObbSweep` 的**前向 3D 胶囊/扇形宽容扫掠兜底**：

| 参数项 | 现状值 | 建议改造值 | 说明 |
| :--- | :--- | :--- | :--- |
| 武器判定厚度 `thickness` | `0.11 ~ 0.22` 格 | 下限提升至 `0.45 ~ 0.60` 格（扫掠胶囊半径） | 解决细武器极易擦肩挥空 |
| 近战距离宽容边际 | 严格 `reach * scale + bbWidth * 0.42` | 兜底扇形额外 `+0.35 ~ 0.50` 格 | 配合垫步消除目标微后撤落空 |
| 近战俯仰角上限 `pitchLimit` | `±30°`（`HumNpc.faceCast`） | 放宽至 `±50°` | 适配跳跃、楼梯与坡地战斗 |
| 手部垂直高度容差 | `+0.85 * scale` / `-0.75 * scale` | 放宽至 `+1.25 * scale` / `-1.10 * scale` | 防止台阶高低差漏判 |
| 地形阻挡过滤 | 任意固体方块阻断 | 忽略碰撞箱高度 `< 0.6` 格的方块（半砖、楼梯、地毯、矮坎） | 消除不平整地形吞伤害 |

#### A3. 压缩决策停顿与分级硬直
- **缩短决策与寻路周期**：交战中 `CombatGoal` 的招后 `delay` 从 `8` 降至 `2~4` ticks，近战追击期 `repath` 从 `11` 降至 `4~5` ticks；主模块 `CityNpcCombat` 将 `nextDecision` 步长从 `8` 降至 `3~4` ticks，并在 `distance <= 3` 时增加轻击或后撤步。
- **韧性/分级硬直（`Abilities.damaged()`）**：引入轻量级隐藏韧性值（或受击累积阈值）。普通轻击只扣韧性并给微弱击退，不强行切入 `close_<id>_flinch`；仅当单次高伤、破防技或韧性归零时触发 `flinch`（持续时间压至 `6~8` ticks），结束后赋予 `15~20` ticks 的防连续硬直霸体。
- **放宽非武斗派近身反制**：保留 21 人 `MARTIAL_MELEE_ACTORS` 的近战连段特权，但允许其他 `Tier >= T3` 角色在目标贴近 `< 3.25` 格且反制冷却就绪时，释放一次带小幅击退与自身后跳的“护体推开/近身爆气”技，替代原地被动挨打或死板格挡。

---

### 模块 B：光束、点目标与弹道防落空

**主要涉及文件**：`CombatTactics.java`、`HumNpc.java`、`Abilities.java`、`AbilityBolt.java`、`CombatSkills.java`、`OthinusDuel.java`

#### B1. 光束与地面大招：两段式“实时追踪 + 末段锁线预警”
彻底废除 `CombatTactics.choose()` 在起手瞬间冻结静态 `pendingPoint` 的机制：
1. **追踪期（`0 <= age < windup - lockTicks`）**：每 tick 持续读取目标实时位置并做平滑转向追踪（可设角速度上限，如 `18°~25°/tick`，保证高速绕背仍能规避）。
2. **锁线预警期（最后 `lockTicks = 4 ~ 6` ticks）**：冻结最终落点或光束终点，同步向客户端发送醒目的**锁定预警红线/地面高亮法阵与蓄力音效**。
3. **释放结算**：沿锁定线打出高威光束或地面爆发。
- **体验收益**：AI 不再因为目标在前摇初期走了两步就朝空气放炮；玩家则能通过“观察最后 0.2~0.3 秒红线锁定 → 闪避/跳跃”获得极佳的见招拆招正反馈。
- **`OthinusDuel.java` 同步改造**：`moonTick`（34 ticks）、`spearTick`（12 ticks）、`arrowsTick`（22~67 ticks）改为在各自触发前 `6~8` ticks 再最终锁定 `end` 坐标并打出落点警示，而非在 `Attack` 创建瞬间锁死。

#### B2. 投射物（`AbilityBolt`）轻度预判与柔化碰撞
- **一阶速度提前量**：`Abilities.bolt()` 发射时估算飞行时间 `t = clamp(dist / speed, 0, 14)` ticks，将瞄准点改为 `targetCenter + targetVelocity * t * leadFactor`（`leadFactor = 0.45 ~ 0.60`，水平偏移上限 `2.5` 格，防止目标瞬间折返时弹道飞偏）。
- **柔化实体命中箱**：在 `AbilityBolt.tick()` 的实体射线检测中，对目标实体 AABB 做 `0.25 ~ 0.40` 格的膨胀（大型光弹/雷球可给 `0.45` 格），方块碰撞仍保持原始窄箱，避免弹丸擦边穿模却容易撞墙。

#### B3. 取消前摇末段白吞冷却 & 放宽 AoE 掩体判定
- **降级释放替代静默 `CANCEL`**：`Abilities.finish()` 结算时，若目标只是微超射程（如超 `<= 3` 格）或刚闪入矮掩体后，不要静默取消并白扣冷却，改为朝**最后锁定的方向/位置正常释放**；仅当目标死亡、切换维度或彻底脱战时才取消并返还 `70%` 冷却。
- **`CombatSkills.burst()` 忽略矮障碍**：范围爆炸的视线校验跳过高度 `< 0.6` 格的半砖、楼梯、台阶与非完整方块，并允许爆炸中心略微抬高 `+0.4` 格做采样，防止地面刚生成的碎石/地形边缘吞掉整次 AoE 伤害。

---

### 模块 C：大型战斗建筑人物的“寻敌与破局闭环”

**主要涉及文件**：`EncounterDomainManager.java`、`WorldEffects.java`、`WindowlessBuilding.java`、`CombatTactics.java`、`HumNpc.java`、`OthinusDuel.java`

#### C1. 统一大型领域战斗契约（架构抽象）
在 `EncounterDomainManager` 与 `WorldEffects` 中为半径 `>= 12` 格的战斗建筑引入统一的运行时上下文 `CombatDomainContext`：
- `stageAnchor`：建筑的标志性“舞台焦点位”（施法者默认驻留/回归的高台或露台坐标）。
- `tetherOrigin`：建筑视觉中心（用于连接能量脐带至施法者本体）。
- `cores`：建筑绑定的 `1~3` 个可攻击**共鸣核心实体**列表（大碰撞箱、独立血量、伤害传导回本体）。
- `occludedTicks`：记录施法者与当前目标被自家建筑完全阻断视线的连续时长。

#### C2. 空间定位三件套（彻底解决“找不到人”）
只要施法者处于活跃大型战斗建筑中，自动启用以下机制：
1. **专属 Boss 血条（`ServerBossEvent`）**：进入领域范围（如 `radius + 16` 格）的玩家自动看到施法者血条与当前建筑/领域阶段名称（如“相位断裂街区 — 锚点未破”），清晰传达战斗状态。
2. **持续能量脐带 / 冲天定位光柱**：从建筑核心 `tetherOrigin` 到施法者本体持续渲染一条高对比度能量连线，并在施法者头顶加一道柔和的垂直天际微光柱。即使施法者被山脊或楼体遮挡，玩家抬头扫一眼即可秒定位。
3. **遮挡透视轮廓**：当施法者与玩家之间被自家建筑阻挡超过 `20` ticks（1 秒）或距离超过 `14` 格时，自动给予施法者短暂的 `MobEffects.GLOWING`（或自定义边缘高亮），视线恢复后平滑熄灭。

#### C3. “拆核心 = 伤本体 + 破阵坠落”传导机制（彻底解决“打不到”）
在每类大型建筑的**玩家地面可达区域**生成 `1~3` 个显眼的**共鸣核心实体**（建议碰撞箱 `1.6 × 2.5` 格，带旋转晶体/符文光环与血条提示）：
- **伤害传导**：玩家攻击核心时，核心将所受伤害的 **`60%~80%`** 直接作为真实/能力伤害传导给施法者本体，并在核心→本体之间迸发一道受击反噬光束与音效，让玩家一眼明确“打这里能伤到 Boss”。
- **破核崩塌与强制输出窗口**：击破核心后触发三联反馈：
  1. 建筑局部或整体提前坍塌消散（减少视野遮挡）；
  2. 强制打断施法者当前蓄力与护盾；
  3. 将施法者拉拽/坠落至核心附近开阔地面，并使其进入 **`3~5` 秒破防僵直（受击增伤 20%~30%）**，让近战与远程流派都拥有爽快的爆发窗口。

#### C4. 禁止“躲在自家建筑后隔墙白嫖”
- **站位与建筑拓扑绑定**：在大型建筑激活期间，`CombatTactics.Movement` 优先使用 `stageAnchor` 及其周边可直视玩家的开阔环带作为站位锚点，禁止 AI 退到自家实心墙体/山脊背面。
- **视线阻断惩罚与主动现身**：虽然 T6/T7 技能保留强压迫力，但当 `occludedTicks >= 40` ticks（2 秒）时，AI **禁止继续隔墙原地放招**，必须优先触发一次“升空/跃迁至玩家视野高点”，或向玩家方向震碎一条直达高台的**进攻通道/能量跳板**。

#### C5. 重点建筑系人物定制方案对照表

| 人物 | 建筑特征与当前痛点 | 舞台显位（`stageAnchor`） | 共鸣核心（玩家地面可打） | 特殊体态/交互处理 |
| :--- | :--- | :--- | :--- | :--- |
| **奥帝努斯（`othinus`）** | 48m 相位剪切断裂街区；`nt10_after` 仅 `0.0833` 缩体（15cm）；`preferred = 19.0` | 高架桥断口正中央或悬浮于路灯锚点正上方 `+2.5m` | **相位路灯锚点**（1~2 座，放大碰撞箱至 `1.6 × 2.8`） | `nt10_after` 参战/开领域时自动投影为常规人形，或包裹 `0.8 × 1.2` 高亮**魔神相位光环**（打光环即伤本体） |
| **僧正（`high_priest`）** | 40×40×8 实心构造山脊 + 6 石柱笼 + 双侧合拢巨墙；藏在石山背面 | 自动立于构造山脊**最高主峰顶部**，面向玩家 | **龙脉石碑核**（山脚 2 座）+ 围困石柱中的 **1 根发光主柱** | 击破主柱立刻震碎石柱笼并震落僧正；山脊正面预留 2 条宽阶梯缓坡供近战突进 |
| **右方之火（`fiamma`）** | `+10m` 高空多层浮空要塞（伯利恒之星）；本体在高空/远处难以触及 | 悬停于要塞**面向玩家的正面露台/圣光王座** | 地面投放 **2 座星辰牵引晶塔**（与浮空要塞以金色光链相连） | 击破地面晶塔触发要塞失衡下沉，将右方之火强拉至低空进入近战可及高度 |
| **亚雷斯塔（`aleister`）** | 25×56×25 封闭无窗大楼；本体锁在 `Y = +36` 屏障舱内 | 室外触发战斗时，在大楼外墙中段展开**外部投影作战平台**或允许经外部光梯直达 | 大楼底层外围 **3 处供能魔术节点** | 破坏外部节点逐层解除 `Y = +36` 屏障压制，或逼迫亚雷斯塔的战斗投影降临地面交锋 |
| **其他领域系**（`alice`、`niang_niang`、`nephthys`、`crc` 等） | 紫水晶地形、乾坤炉穹顶、冥河洪流、七壁墓等易遮挡小体型 | 统一绑定领域中心祭坛/穹顶焦点位，接入通用定位三件套 | 统一挂载 `1~2` 个通用领域共鸣核 | 接入 `occludedTicks >= 40` 强制显位规则 |

---

## 5. 分阶段实施路线图与验收标准

### 5.1 实施优先级

| 阶段 | 核心改造内容 | 涉及核心类 | 风险等级 | 预期体感提升 |
| :--- | :--- | :--- | :--- | :--- |
| **P0-1：近战手感与防挥空** | 三段式动作窗 + 短距物理垫步 + `ObbSweep` 宽容扫掠 + 忽略 `< 0.6` 格矮方块 + 压缩 `CombatGoal` 停顿 | `CloseCombat.java`、`HumNpc.java`、`ObbSweep.java`、`CombatSkills.java`、`CityNpcCombat.java` | 低 | 立刻消除近战原地罚站与频繁挥空 |
| **P0-2：远程与大招精准化** | 光束/点技改“前摇追踪 + 末段 4~6 tick 锁线预警” + `OthinusDuel` 延迟锁点 + `AbilityBolt` 提前量/碰撞膨胀 + 取消末段白吞冷却 | `CombatTactics.java`、`HumNpc.java`、`Abilities.java`、`AbilityBolt.java`、`OthinusDuel.java` | 低-中 | 显著提升远程命中率与玩家闪避博弈感 |
| **P1：大型建筑显位与防白嫖** | `CombatDomainContext` + 舞台高台显位 + Boss 血条/能量脐带/遮挡发光 + 奥帝努斯妖精态战斗光环 + 遮挡超 2 秒禁止隔墙白嫖 | `EncounterDomainManager.java`、`WorldEffects.java`、`CombatTactics.java`、`HumNpc.java` | 中 | 彻底解决“找不到人、打不到 15cm 小体型” |
| **P2：共鸣核心与完整 Boss 闭环** | 可攻击共鸣核心实体（60%~80% 伤本体传导 + 破核崩塌坠落 + 3~5 秒破防窗）+ 韧性分级硬直 + 非武斗派贴脸推开技 | `EncounterDomainManager.java`、`WorldEffects.java`、`WindowlessBuilding.java`、`Abilities.java`、`CloseCombat.java` | 中 | 让大型战斗建筑成为可攻克、高正反馈的立体 Boss 战 |

### 5.2 实机与自动化验收标准

1. **近战命中与手感验收**：
   - 玩家在平地、1 格台阶、半砖地形上以常规步行速度后撤或侧移时，近战系 `HumNpc` 连续 10 次攻击命中率应从当前偏低状态稳定提升至 **>= 70%**（不计主动冲刺/瞬移闪避）。
   - 连续出招间隔肉眼无明显“发呆站桩”，轻击连点不会将高阶 NPC 永久打成僵直木桩。
2. **远程与大招验收**：
   - 玩家匀速横移时，`AbilityBolt` 与光束类技能能够形成有效逼位；在末段 4~6 ticks 预警线出现后，玩家主动变向或闪避可稳定躲开（“不走位必中、看预警可躲”）。
   - 前摇结束时不再出现无故 `CANCEL` 哑火且吞冷却的日志/现象。
3. **大型战斗建筑验收（重点实测奥帝努斯、僧正、右方之火）**：
   - 领域展开 1 秒内，玩家无论面向何处，均能通过 Boss 血条 + 天际能量脐带 + 遮挡轮廓在 **2 秒内**定位施法者与共鸣核心。
   - 攻击共鸣核心时本体血条可见同步扣血并有粒子连线反馈；击破核心后建筑崩塌且施法者坠落至近战可打位置。
   - 奥帝努斯处于 `nt10_after` 妖精态参战时，玩家近战挥砍其战斗光环可稳定命中，不再出现对着空气挥剑的情况。
