# 状态 / Status


## 2027-01-02 五语种官方译名全量本土化（`zh_cn` / `en_us` / `zh_tw` / `ja_jp` / `fr_fr`，`10×5 = 32,945` 条，未 commit/未 push）

- **全 10 命名空间 × 5 语种 100% 键对齐与零错误校验**：
  - 范围：`academy`（`4,594`）、`aca_fauna`（`531`）、`titanecology`（`477`）、`aca_omnitrix`（`233`）、`acabiohum`（`228`）、`aca_ultraman`（`177`）、`aca_infinity`（`138`）、`godzilla`（`82`）、`acamech`（`78`）、`aca_domain67`（`51`），每语种 **`6,589`** 键，全量 **`32,945`** 条。
  - 新增校验工具 `source/scripts/i18n_tool.py`（检查键完整性、Java `Formatter` 占位符、`%%`、`{{var}}`、换行、`§`、繁中误转字/简体残余、日英漏译、法语排版与长标度）：源码树与终版主包 `META-INF/jarjar/` 内部实测 **`JAR_INTERNAL_NS=10, ERRORS=0`**，全 10 命名空间 `ja_jp` 非 CP932 汉字 **`0`**。
- **官方原作译名与深度清扫**：
  - 对齐《魔禁/超炮》（台灣角川 / 電撃文庫 / Yen Press / Ofelbe & ToaruLN FR，`Cité Scolaire` / `Électromaster` / `Fiamma de la Droite` / `Grand Prêtre` / `向量操作` / `算力`）、《奥特曼》（台灣官方 `超人力霸王迪卡` 等 / 円谷公式）、《哥斯拉》（`哥吉拉`/`王者基多拉`/`摩斯拉`/`デストロイア`/`機龍（3式機龍）`）、《Ben 10》（`少年駭客`/`X超人`/`Inferno`/`Incassable`/`AXLR`/`Quad`/`Énormosaure`/`Géant`/`Glacial`/`Régénérator`）、《漫威无限手套》（`無限寶石`/`Gant de l'Infini en uru`）及《龙珠》/《超人》星球译名，法语采用长标度（`millier`/`million`/`milliard`/`billion`/`billiard`/`trillion`）与逗号小数，ASCII 空格置于 `: ; ! ?` 前防 Minecraft 位图字体异常。
  - **`academy/zh_tw.json` 深度修复**：补齐 `132` 缺失键 + 重写 `822` 条 OpenCC/错字（`產命`/`休訊`/`取毒`/`慧力`/`恢複`/`修複`/`機製`）+ 深度清扫额外 **`410`** 条历史置换乱译（`高安儲載密儲險箱`/`清掃無行機`/`虛慧線線卡`/`取央`/`潛人`/`射盾`/`矢量→向量`/`麪→麵`）。
  - **`academy/ja_jp.json` 深度修复**：补齐 `132` 缺失键 + 重译 `1,477` 条漏翻英文与 6 处 `%s→%d` 格式缺陷 + 清扫 **`43`** 条非 CP932 简体汉字泄露（`铝板`/`白色幕墙板`/`高压磁気增幅コイル`/`domain_team.on` 等）；另修正 `aca_omnitrix/ja_jp.json` `星璇→星旋`（3 处）。
  - **源语言精准修错**：`academy/en_us.json`（3 条 `domain_team` 中文泄露、`unit.4/8/16/20` 汉字泄露、`beyond64 m`/`sucessfully`/`Shapless`/`esablish`/`vunlunerable`/`Disortion`/`definete`/`creative`/`、`）、`academy/zh_cn.json`（`Continue?→继续？`、`unit.3..18` 汉化、`student_id`/`heal_info`/`repair_info` `20%%` 对齐）、`godzilla/zh_cn.json`（`磷粉→鳞粉`）、`aca_ultraman/zh_cn.json`（`芝顿→杰顿`）、`acabiohum/en_us.json`（`Villlian→Villian` 及 14 处下划线实体名规范化）。
- **`titan-ecology` 内嵌包重打包与实测体积增量**：
  - 新增仓内受控 `source/integration/titan-ecology/lang/{zh_tw,ja_jp,fr_fr}.json`（各 `477` 键），更新 `patch_titan_ecology_v7.py`（补修 `喰→食`、`锯尾蠼→锯尾蠼螋` 与 `en_us` 23 条裸 `snake_case` 名）与 `replace_titan_ecology_assets.py` 注入额外语种，连续两轮 **`IDEMPOTENCE=OK`**。
  - `titan-ecology-expansion-0.1.0.jar`：`3,518,301 B → 3,545,812 B`（**`+27,511 B` = `+26.9 KB`**），SHA-256 **`51dc9dbfdbfb528d5c6e078900a6b5a71ca4a8c895aac950d061f37d5fa4959e`**（已同步 `build.gradle` 与 `README.md`）。
  - `slim_assets.py --check`：`206.01 MB → 206.82 MB / 221.0 MB`（**`+0.81 MB`** 源码增量，**`PASS`**）。
  - **终版主包**：`academy-generation-reborn-0.1.0-m41-highpower.0.81.5-city-a3.87-rc4.jar`：`129,674,577 B → 129,894,303 B`（压缩后实测仅增 **`+219,726 B` = `+214.6 KB`**），SHA-256 **`5b5100b929c6dac59064ed44b8cfe85a1b4e9e2243db0fc756cbdfe6df109ce9`**。
- **回归验证**：`:rosterBalanceAndO5Test` **`PASS`**、`:serverClassloadingTest` **`PASS 2491 common classes`**、`:agriCatalogTest` **`PASS (452 checks)`**、`:runHighPowerGameTest` 5 核心命名空间（`academy_story_phase1,acabiohum_combat_qa,academy_kaiju_integration,academy_ultraman_integration,academy_fauna_integration`）**`30/30 PASS` (`26s`)**；旧版 `.lang` 仅 `itemGroup.AcademyCraft` 保持既有现役标题差异，其余 `cat_engine`/`metal_former` 经典相等键全数原样未动。
- **诚实记录存量小瑕疵（未改代码逻辑）**：`ac.headsOrTails.{0,1}` 的 `en_us` 与 `zh_cn/ja_jp` 正反面相反（待核源码）、`aca_infinity` `time.secondary`（`5s`）与 `time_rewind`（`3s`）数值不一致、`aca_omnitrix` `banner_mach_9` 键名 vs `66×` 数值、`academy` `scatter_locator_plate.help` 含内部编号 `221`、`HighPowerThermalShellRuntimeTests`（未筛选全量跑时预存 `18.875 != 15.0`）、以及未随手改动的跨语种次要措辞差异。


## 2027-01-02 Round 2–5 总收口：光学 HUD V2 · 魔禁/超炮正统编年史 · T7=10¹⁶ 位阶 · 5 尊 V5 泰坦 · Apex 契约 · P1/P2 体验打磨（未 commit/未 push）

- **高定斜切光学 HUD V2.0 + 去重 + 避让**：
  - `assets/academy/textures/gui/bossbar/` 新增 **18 张 4× 超采样 RGBA 贴图**（`87.9 KiB`）；`AcademyBossBarOverlay` 全贴图驱动 + 顺序无关 `lastStoryWaveSeenMs (150ms)` 根治 `校准者`/`熔岩暴龙` 双条叠加 + 4 处 `1–3px` 像素精准对齐；`StoryBannerOverlay` `bh=36` 平滑淡出分层；`UltraHudOverlay` 抬至 **`sh-86/sh-81`**（`formBarY=sh-104`），四层彻底零重叠。
- **正统《魔禁/超炮》编年史剧情 V2.0 + 生存全功能闭环**：
  - 21 位原著角色严格按 `OT01..OT22 -> NT09 -> NT13 -> NT18` 排布（`D20` 移除神裂改为纯科学 4 连、`MAGIC_GODS` 正序 `fiamma -> othinus -> high_priest`、`D21` 标注“禁书外典”），`StoryWorldBeacons` 自动预埋 10 座 3D `story_beacon`（根治 `ChunkEvent.Load` 死锁），`CityDialogue` 升级 3 页性格翻页对白，`CityMap` `1x` 增加 `D7` 角标与 23 学区参考底网；
  - 补齐 `student_id` 全城商店/料理/医护/修理 8 折、`pulse_tracker`/`hound_supply_case` 诚实文案对齐、`PASSIVE_RESERVE_SHIELD` 持久化防丢拾刷盾、主世界统一冷却时钟、G03→G04 组件匹配与先取名防提示“空气”、`CITY_COIN` 拆堆与防传送白嫖、`CityMapStore` 二次进城 `ConcurrentModificationException`、`EncounterDomainManager` 异步复原期接管、标注过时旧文档 `CITY_NPC_ABILITY_NUMBERS_20261108.md`。
- **全局数值尺度统一对齐 `HighPowerLevel`（消除野外 2.7M / 960k 血墙与魔数补丁）**：
  - `TitanProfiles.java`：`T3 damageUnit = 95`（`4,845–6,926 HP`）、`T4 damageUnit = 140`（`7,350–10,080 HP`，**`lava_rex = 10,080`**）；
  - `RosterBalance.java`（100 角色 / 121 阶段严格单调）：`T0 55..78 -> T3 2,000..2,750 -> T4 4,500..6,000 -> T5 9,500..12,500 -> T6 14,000..18,000`；**`T7` 全部 4 位真魔神独立调至 `10¹⁶` 宇宙位阶**（`othinus 2.60e16/1.80e16/1.60e16`、`high_priest 2.10e16/1.50e16/1.35e16`、`nephthys 1.80e16/1.30e16/1.20e16`、`niang_niang 1.80e16/1.20e16/1.25e16`，`referenceD=1.35e16`，上限抬至 `1.0e19`）；`AcademyBossBarOverlay` 新增 `formatCompact(double)` 杜绝 `2147483647` 溢出（实拍 `2.60e16/2.60e16`）；
  - `StoryWaveSpawner.java` 清除全部 `0.0035`/`0.002`/`0.008`/`0.015` 魔数补丁，`STUDENT` 起全线 `1.0×` 原生直连。
- **5 尊提升最显著泰坦兼容适配 V5 优化模型 + `titan-ecology` 156 种精修 + 38 张贴图升级**：
  - `source/scripts/adapt_titan_v5_models.py`（数据驱动单一 `SPECIES_MAP`，幂等可复现）：适配 **`ossuary_dragon` (`174->413`)、`frost_bastion` (`214->353`)、`grove_titan` (`248->377`)、`dune_scorpion` (`343->450`)、`lava_rex` (`274->315`)**（保留更密的 `clockwork_rex`/`ironback`/`myco_frog` 原版不动），补齐全部 `TitanPattern` 技能挂点与 `tail_slam` SAT 碰撞校准，并对 39 块零厚度共面面片（含 `ossuary_dragon` 6 块翼膜）对称加厚 `inflate=0.3` 根治深度条纹（实机净省 `2.11 MB`）。
  - `titan-ecology-expansion-0.1.0.jar`（`3.36 MiB`，SHA-256 `ab5d577852b4c3a23cc4247c459e795a08551a8c53b2dd63de5c4554daf17e66`）：清除 11 种 21 块悬空 `wc_cuff_*`、去漂白、夜光 `<0.15%` 清零（中位 `0.189%->0.500%`）、**`68/68` 方块中文全汉化**（`ascii_only_blocks=0`）、`CitySpreadGuard` 都市双重防扩散（保留野外 SPR 寄生兽式感染机制不变）。
- **Round 5 P1/P2 体验打磨（严守 P0 不动与 SPR 扩散红线）**：
  - `amethyst_fiber` 烧制/2×2 水池指引、D7 落地指引、`MENTOR` 全天候在岗（移除 `time < 13000`）、都市死亡返城提示、`student_id` 丢证免费补领、全通 10/10 重战入口、`CityDialogueScreen` `[立刻迎战]` 强调色与文本省略裁剪、`D20`/`MAGIC_GODS` 波次间 `5s` 喘息 + 回血/回盾 `35%` + 清过载（`onStoryIncomingDamage` 放行 `BYPASSES_INVULNERABILITY`）；
  - `UltraFlightSpeedLimit` 放开行星内红球 G4（`12 b/t`）；`TrainCarEntity` 重写 `shouldBeSaved()=false` 与登出/登录救出防幽灵车；`MechEntity` 增加车主锁与毁机返料；解除默认撞键（`CityMap` 打点 `N->.`、`Omnitrix` 护甲 `M->\` 全空键）；`720p guiScale=3` 彻底错开 `Target Rail`/`UltraHudOverlay`/`CockpitHud`（`0.55×` 左下）/`CityMap`/`StoryBanner`；`KaijuTerrainEffects` 保护 `story_city_map` 与箱子/建筑方块实体。
  - 22 构件 3D `story_beacon` + 9 枚 `64×64` 剧情图标 + 29 张 `<280B` 粗糙贴图升级 + `bone_spike.png` 竖缝修复；13 条着色器 `WARN` 清零；11 条削波归一 + 清理 39 条零引用旧 OGG（`-355.5 KB`）。
- **单一公共 Apex 战斗契约（仅限强力白名单，普通野怪 100% 不接入）**：
  - `PlayerShieldArmor.registerApexGuard` + `NativeCombatDamage.hurtApex` 统一接入 **12 尊泰坦、`acabiohum` 持盾强力角色（`T1+`，放过 `T0` 平民）、`UrbanCalibrator`、`GuardianEntity`、`world_boss`、`godzilla`**；
  - 防御端对非玩家 Apex 使用显式 `isPureEnvironment(source)`（免疫坠落/火/岩浆/溺水/窒息/仙人掌/浆果/饥饿/冻伤/干涸/撞墙/石笋/烫地/凋灵/无源雷击，放行 `BYPASSES_INVULNERABILITY`/`genericKill`/`/kill`/虚空及 `DamageTypes.MAGIC` 防破法术契约）；进攻端清零 `invulnerableTime=0` 并走 `CapBreak.hurt`（跳过创造/旁观/硬性 `isInvulnerable`）。
- **验证与终版产物（`git status`: `225` 项未提交 = `M 148 / D 39 / ?? 38`，`/Volumes/Lenovo` 可用 `497 GiB`）**：
  - `slim_assets.py --check`：**`206.01 MB / 221.0 MB PASS`**；`check-canon-sound-artifacts.py` **`16/16 PASS`**；`META-INF/jarjar/` **`9/9` 子包 SHA-256 `MATCH`**（加内嵌 `geckolib 4.7`），全部 `0o644`。
  - 自动化测试：`:rosterBalanceAndO5Test` **`154/154`**；`:serverClassloadingTest` **`2491` 公共类 PASS**；`:agriCatalogTest` **`452/452`**；`:runHighPowerGameTest`（全 7 命名空间 + `apex_combat_guard_and_pierce_contract` 含 `T7 othinus >= 2.5e16f` 断言）**`101/101 PASS` (`14.18 s`)**。
  - Metal GL 4.1 `zh_cn` 实机验收（`v2c/v2d/v2e/r3/r4/r5`）：`ERROR=0, FATAL=0, ConcurrentModification=0, unknown sound=0, mod shader WARN=0`；已目视复核 `r5v2_othinus_26e16_target_zh.png`、`r5v2_720p_mech_cockpit_bossbar_zh.png`、`r5v2_magic_gods_breather_zh.png`、`r5_720p_ultra_hud_vs_target_zh.png`。
  - 终版主包：`source/build/libs/academy-generation-reborn-0.1.0-m41-highpower.0.81.5-city-a3.87-rc4.jar`（`129,674,577 B`，SHA-256 **`f47d1b6e6655e2edff208f138f6f7dd01bca6034f03d45f6c1512a0df3946db6`**）；主要子包 `aca-bio-hum` (`abf03f72...`)、`aca-mech` (`6deb8442...`)、`aca-omnitrix` (`28202528...`)、`aca-ultraman` (`7f6ec8d7...`)、`godzilla-box` (`f6583abe...`)、`titan-ecology` (`ab5d5778...`)。
- **诚实遗留 / 存量非阻塞积压**：
  1. MC 1.21.1 原版毒伤底层共用 `DamageTypes.MAGIC`，为不破坏无源法术与零限伤契约暂不按 `MAGIC` 拦截；
  2. `run-showcase/saves/` 累积 **`1.4G`** 历史测试存档待确认清理；
  3. 预存非阻塞项：`:advancedMineRayDataTest`（未改动 `mdray_expert/blend_in.png` 旧哈希）、`Light Shield VFX2` 缺图、`achievement_icon#inventory` 缺图、`fish_computer/portraits/thinking` 降 mip `4->0`、`fleet` 警笛/引擎合成音、`titan-ecology` 刷怪权重/字幕/21 组克隆轮廓、`story_ysm_v36` 长裙/低对比度；
  4. `CityDialogue` 3 页翻页界面与 `kiryu heavy_attack` 远景、`canon_fx4_dissolve`/`classic_plasma_body` 特写待玩家实机顺手体验。

## 2026-12-29 V21.0 16 星域三环宇宙、红球 G1–G4、龙珠 Z 垂死那美克星与拉奥吞噬氪星渲染

- **6 颗新增核心星球（10 → 16 颗，明确跳过非星球 `lly`/露露耶）与三环立体排布**：
  - `UltraDimensions.java` 与 18 份 `data/aca_ultraman/{dimension,dimension_type,worldgen/biome}/*.json` 新增 `planet_namek`（`sea_level=62`）、`planet_krypton_doomsday`（`52`）、`planet_prism_xmas`（`62`）、`planet_empera_forge`（`62`）、`planet_l77`（`64`）、`planet_babel`（`63`）。
  - `SpaceTravelManager.java`：`DEEP_SPACE_MAX_RADIUS = 7200.0`（直径 `14.4 km`）；重排太阳系内环（`1015–1717m`，地月 `330m`）、奥特中环（`2543–2735m`）与外环/破碎特殊星球（`3097–4267m`），120 对行星两两 `edge_gap > 0`（除地月外最小表面净距 `502.1m` / 捕获壳净距 `450.1m`）；`DEEP_SPACE_JUPITER_POS` 对齐欧罗巴双星（`429.4m`），新增 `DEEP_SPACE_RAO_POS = (3920, -185, -2790)` / `RADIUS = 310.0` 压顶氪星（`555.0m`）。
- **超级红球 4 档推进、自动软减速与 MixinExtras 链式防回弹**：
  - `SpaceTravelManager.java` / `UltraAttachments.java` / `UltraTransformManager.java` / `SpaceFlightController.java` / `UltraPlayerMorphRenderer.java`：深空升级为 **`G1=2.40` / `G2=12.00` / `G3=40.00` / `G4=95.00 b/t`（`1900 m/s`）**，行星 **`1.45 / 3.20 / 7.50 / 12.00 b/t`**；动态预热壳 `prewarmMargin = max(90.0, speed * 20.0)`；距最近星球捕获壳 `<= 350m` 时 G3/G4 自动软减速；FOV 硬 clamp `<= 1.52f`。
  - 修复双 `@ModifyConstant(100.0f)` 启动崩溃：将 `AscalonFlightSpeedLimit.java` 与新增 `UltraFlightSpeedLimit.java`（注册于 `aca_ultraman.mixins.json` `"mixins"`）统一改为 MixinExtras **`@ModifyExpressionValue(at = @At(value = "CONSTANT", args = "floatValue=100.0F"))`** + `Math.max(original, 2000.0f / 12000.0f)` 链式叠加。
- **地形、地标、重力生态与程序化贴图（`source/src/ultra/`）**：
  - `SolarPlanetChunkGenerator.java` / `PlanetLandmarkPlacer.java` / `SolarEnvironmentManager.java`：实装 6 星特色地形、首都 `(0,0)` 露天降落坪与标志性地标（坎多蓝盾穹顶、那美克裂穹圣台、折射晶坛、安培拉黑铁王座、狮子座残垣、诺亚石碑），补齐 4 颗奥特星与 6 颗新星重力/生态（含氪星 `1.65g` + `90s` 周期日冕热浪风暴及坎多穹顶免疫、巴贝尔 `1.80g`）。
  - 新增 14 张 `512×256` 索引色 PNG 星球/拉奥贴图（合计 `632.9 KB`）。
- **破碎/特殊星球着色器、3D 无缝流带与 16 星域星图 UI**：
  - `ultra_planet.{vsh,fsh,json}`：新增向下兼容 `ShatterParams`/`CoreColor`（零未用警告）、昼夜裂纹衰减与柔和肩部色调压缩（根治昼面过曝），360° 沸腾光球红巨星拉奥（消除黑环与 `0.86R` 亮内环）。
  - **龙珠 Z 垂死那美克星**（`ShatterParams.z = 1.0f`）：深碧蓝翡翠海陆 + 宽大锯齿撕裂主断层与熔火创口（焦黑岩缘→暗红→炽橙→金白细芯）+ 扇形炸飞 7 边厚实 3D 翡翠岩块 + 4 道丝滑喷流弧。
  - **破碎末日氪星 ↔ 红巨星拉奥**：`SpecialPlanetRenderer.java` 通过共享截面顶点 `emitContinuousRibbon` + 三层叠画 `emitTripleLayerPlasmaArc` 彻底根治梳齿缝隙；实装 **6 道巨型拱形磁力日珥（`1.32R–1.56R`）+ 3 条反扑火舌 + 7 条螺旋吞噬漏斗 + 撞击热斑 + 36 块厚实 3D 多面体吸积残骸**；氪星地表叠加三层焦炭余烬灼烧质感（背阳玄武岩与翠绿氪石晶脉 → 过渡带煤火余烬 → 向阳熔融橙红）。
  - `SpaceMapScreen.java` / `UltraHudOverlay.java` / `UltraDimensionSkyEffects.java` / `lang/{zh_cn,en_us}.json`：升级 16 星域三环三列全息星图（修复背景模糊层压暗标题），HUD 支持 `G1–G4` 与 `[自动减速]` 提示。
- **验证与正式产物（2026-12-29）**：
  - `scripts/slim_assets.py --check`：`ASSET_BUDGET total=208.15 MB (limit=221.0 MB)` **`ASSET_BUDGET_PASS`**。
  - 联合 GameTest（`academy_ultraman_integration,academy_kaiju_integration,academy_fauna_integration`，`-PesperLegacyTestBypass=false`）：**`9/9 PASS`（`986.3 ms`）**（`serverClassloadingTest` `2463` 类全过）。
  - Metal GL 4.1 隐藏窗口实机验收：**`ERROR=0`、`FATAL=0`、`Mixin 冲突=0`、`ultra_planet: 0 warnings`**，目视复核 `qa29u_{krypton_rao,namek,namek_side,empera,prism}_space.png` 与 `qa29u_spacemap_16.png` 全部达标。
  - 最新正式产物（`source/build/libs/`）：
    - `academy-generation-reborn-0.1.0-m41-highpower.0.81.5-city-a3.87-rc4.jar`：`133,476,060 B`（`127M`），SHA-256 `d211e89402c16b096a460a1f326a72ab2a429b4800553b91a8f2c8bb9d0df4f7`
    - `aca-ultraman-neoforge-1.21.1-1.7.0-embedded.jar`：`7,204,788 B`（`6.9M`），SHA-256 `093037e6d3936feb75d209698aabd5d3822b1abf2c13679082f3156c59c87e50`
    - `aca-omnitrix-neoforge-1.21.1-0.8.4-embedded.jar`：`3,605,084 B`（`3.4M`），SHA-256 `ef098e3672102435a563654b7aa08e6070da14ca57d56c50b90df0f87331c2f8`

## 2026-12-29 阿斯卡隆仅加速飞行 66× + YSM 按需门控 + 共鸣核误识别修复 + `AgriCatalogTest` 修复 + 文档补录

- **阿斯卡隆（`aca_omnitrix 0.8.4`）仅加速飞行 66.0×（地面奔跑与普通飞行保持正常）**：
  - `AscalonService.java`：`MAX_FLIGHT_MULTIPLIER` `9.0f → 66.0f`（`BASE_FLIGHT_BLOCKS_PER_TICK = 0.55`，满速 `36.3 b/t = 726 m/s`）；**地面奔跑（`!flying`）零改动**；**普通前冲飞行（`forward && !isSprinting()`）维持 `1.0×` 巡航**（松开疾跑后 `drive.boost` 按 `1/10` 平滑回落至 `0`）；**仅疾跑前冲加速飞行（`forward && isSprinting()`）**按 `1/20`（`1.0s`）渐进拉升至 `66.0×`（`lerp = 0.52`），松开全部方向键仍零滑行悬停；修复 `rawStep < 15.0` 截断 bug（改为 `< maxStep * 1.6`），音爆阶跃调为 `18×/42×/64.5×`，掠杀气浪阈值调为 `>= 38.0×`。
  - 新增服务端 Mixin `AscalonFlightSpeedLimit`（注册于 `aca_omnitrix.mixins.json`）：仅在 `isArmored(player) && player.getAbilities().flying` 时将 `ServerGamePacketListenerImpl.handleMovePlayer` 平方位移上限 `100.0f` 提至 `2000.0f`（`√2000 ≈ 44.7 b/t`），防止专服/联机客机 `moved too quickly!` 拉回。
  - 客户端 `WristPost.java` / `AscalonRenderer.java`：全部 `machRatio` 按 `MAX_FLIGHT_MULTIPLIER - 1.0f` 归一化；FOV 增量 clamp 在 `14.0° * fovScale`，折射强度 `mult >= 24.0f` 后 clamp 在 `[0..1] * 0.28f`（防 66× 爆屏）；尾带连续阈值 `distanceToSqr` `36.0 → 2000.0`（`subSteps` 上限 `4→6`）；HUD 进度条与烫金阈值（`64.5f`）及 `zh_cn.json`/`en_us.json`（`flight_hint`、`banner_mach_9`）全量同步。
- **故事 NPC 按需 YSM 门控（`source/src/hum/`）**：
  - `StoryYsmAssets.java` 新增 `isEnabled()` 校验 `ModList.get().isLoaded("yes_steve_model") && ModList.get().isLoaded("geckolib")`，未安装 YSM 时早退不加载 `story_ysm_v36.zip`。
  - `NpcRenderer.java` 无 YSM 时直接回退已同步的 400 张 `64×64` `acabiohum` 原版重制皮肤（预缓存 4 表情 `_normal`/`_blink`/`_friendly`/`_angry` 及 `aleister_normal.png` 维生舱贴图）并保留 `*_details.png` 配件层；有 YSM 时保留 `story_ysm_v36` 自动释放与渲染逻辑。
- **战斗 AI `IronGolem` 共鸣核误识别修复与 `TokenEvents` 清理**：
  - `CombatDomainContext.java`：拦截 `PlayerInteractEvent.EntityInteract`（防铁锭修傀儡及 `aca_omnitrix` 钻石头紫水晶碎片误耗）；`handleCoreDamage` 过滤环境伤/无来源雷电与非玩家/非友军攻击（仅放行玩家及其归属随从/召唤物，`Construct` 补 `creatorId()`）。
  - `KaijuCombatSystem.java`（`mothra` 盟友）与 `KaijuMobEffect.java`（`EMP_DISRUPTION`/`TITAN_BLESSING`，修复 `return true;` 返回值）排除 `acabiohum_domain_core` 标签。
  - `CombatTactics.java`：`TokenEvents` 新增 `PlayerLoggedOutEvent` 清理对应 `ATTACK_TOKENS`。
  - `BioHumCombatRuntimeTests.java`：`hum08` 攻击者改为 `FakePlayer`，新增 `hum13` 验证怪物/无来源雷电/右键交互拦截及玩家正常传导破核。
- **测试修复、文档同步与冗余包清理**：
  - `AgriCatalogTest.java`：新增 `checkPng32`，将 5 张实际为 `32×32` 的 `hydroponic_planter_*.png` 从 `checkPng16` 改为 `checkPng32`。
  - 更新 `source/integration/titan-ecology/README.md`（SHA `aa2f488e...`）、`source/integration/aca-omnitrix/README.md`（`0.8.4` 与加速飞行说明）及 `COMBAT_AI_OPTIMIZATION_PLAN.md` 顶部落地状态。
  - 清理 `source/build/libs/` 下 2 个冗余旧构建包（`*-bsafe-slim.jar` `128M`、`*_副本.jar` `364M`，经核验后者仅多出 7 张已在 `2026-12-22` 删除的零引用死贴图）及临时测试目录（共释放 `~504M`）。
- **验证与正式产物（2026-12-29）**：
  - `source/scripts/slim_assets.py --check`：`ASSET_BUDGET total=207.51 MB (limit=221.0 MB)` **`ASSET_BUDGET_PASS`**。
  - 统一离线构建与回归（`:compileOmnitrixJava :processOmnitrixResources :omnitrixJar :compileHumJava :processHumResources :humJar :compileKaijuJava :kaijuJar :jarJar :jar :serverClassloadingTest :agriCatalogTest :runHighPowerGameTest -PhighPowerTestNamespaces=acabiohum_combat_qa,academy_kaiju_integration,academy_ultraman_integration -PesperLegacyTestBypass=false`）：**`BUILD SUCCESSFUL in 54s`**。
    - `serverClassloadingTest`：**`PASS 2463 common classes`**
    - `agriCatalogTest`：**`PASS (452 checks)`**
    - `runHighPowerGameTest`：**`19/19 PASS`（`2.430 s`）**（`hum01–hum13` + `kaiju_integration` 3 + `ultra_integration` 3）
  - 最新正式产物（`source/build/libs/`）：
    - `academy-generation-reborn-0.1.0-m41-highpower.0.81.5-city-a3.87-rc4.jar`：`132,769,668 B`（`127M`），SHA-256 `b80b614b70fb060bf1e4d0508e48b2e6f93ce497e7a6952232e365ef0522fcc2`
    - `aca-bio-hum-0.9.1-embedded.jar`：`20,461,043 B`（`20M`），SHA-256 `02985e716df51e96893c2a12b2caf8468f2be7514c192d23c245f2b167d19f6d`
    - `aca-omnitrix-neoforge-1.21.1-0.8.4-embedded.jar`：`3,605,001 B`（`3.4M`），SHA-256 `ae392a04fc23f2778a9d46b162a3195734bce7e624345beed53ab21cbb09f82e`
    - `godzilla-box-1.21.1-neoforge-6.0.0-embedded.jar`：`4,835,770 B`（`4.6M`），SHA-256 `8dafa8ac523e62a4f560ddb2414c966a727057da288c6be179efd9548339e676`
- **待后续项**：客户端实机验收（阿斯卡隆 `66×` 加速飞行与地面/普通飞行对比、无 YSM/有 YSM 两种启动模式、战斗 AI 模块 A/B/C 录屏验收）、`aca_ultraman` `V/C/R` 等 8 键位冲突方案待拍板（当前保持原状）、`fleet` 296 条合成音与 4 条 `classic-oracles` 锁定旧音、`aca_ultraman` 7 条无害 unused uniform/sampler WARN。

## 2026-12-22 ~ 2026-12-28 阶段里程碑补录

- **`39864320`（2026-12-22）**：Tier-1 零视觉损失瘦身（主 JAR `180M → 125.19M`：`pngquant+oxipng`、RDP 动画抽稀及 `titan-ecology-expansion-0.1.0.jar` 去重至 `7,498,182 B` / SHA-256 `aa2f488e665b995c01a3a22651ae79ea9649cfa3bf980bd4c8c2dc4ca617a040`）。
- **`2eac7801` / `5164eb9a`（2026-12-23）**：升级 `StoryYsm` 桥接并阶段性索引 4 名 v20 标杆模型。
- **`29603ea9`（2026-12-26）**：内嵌全部 100 名 **`v36` 精品 YSM 2.6 模型**（`story_ysm_v36.zip` / `.json`，800 文件），移除旧皮肤及 v18.5.1/v20 配置，检测到 `yes_steve_model` 时自动释放。
- **`c77657c3` / `5602da57`（2026-12-26）**：落地 **Combat AI 模块 A / B / C**（近战扫掠与垫步、实时瞄准/弹道预判/韧性恢复、领域首领化与 `IronGolem + BlockDisplay` 共鸣核、攻击令牌上限、领域核心 UX 及 `hum08–hum12`）。
- **`0d5ac9b4`（2026-12-28）**：同步 `ACA-Skins-Remake` 全部 **435 张**过审重制皮肤（403 `acabiohum` + 31 `city_npc` + `urban_calibrator`）。

## 2026-12-22 永久画质优先瘦身（386M → 180M）+ Kaiju 原生动态等级与统一 `EsperDamageGuard`

- **Kaiju 100% 复用 ACA 本体原生系统**：
  - **动态等级分化（零自创数值表）**：恢复 `KaijuDefinition` 与 `GodzillaEntity` 全部原始上游底表（`260~1000 HP / 18~38 ATK`），通过 `KaijuAcademyBridge` 反射调用本体 `ContinuousHighPowerGrowth.protectedCapacity(q)`（与 `TitanProfiles` 完全同源的 `LEGACY` 对数曲线），按生态档位动态推导属性：`q=4.0`（`damageUnit=56,234`：`king_ghidorah`/`biollante`/`shimo`/`destoroyah`/`godzilla`/`kiryu`/`spacegodzilla`，如 `godzilla=2,249,360 HP / 262,425 ATK`、`king_ghidorah=2,811,700 HP`）、`q=3.85`（`~36,517`：`muto`/`gigan`/`kong`/`battra`）、`q=3.65`（`~20,535`：`hedorah`/`megalon`/`rodan`/`anguirus`/`mothra`）；技能伤害对齐 `TitanCombat.java:75`（`base * ability_power / 4`）。
  - **统一 `EsperDamageGuard` 防抹杀 + 零限伤 + 破无敌帧**：扩展本体 `EsperDamageGuard` 新增 `LivingProtector` 注册口与 `blockKillCommand()/blockForcedDeath()` 开关，所有 `GodzillaEntity`/`KaijuEntity` 统一并入本体唯一的 `EsperDamageRules` + `EsperProtectionConfig.policy()` 策略（免疫 `/kill`、非法 NaN/负值、强制 `die()` 与外部/百分比 `setHealth()`，环境伤按 `D×0.001` 缩放）；彻底删除单次限伤与踩踏 `22.0F` 限伤；所有外发攻击经 `KaijuAcademyBridge` 重置 `invulnerableTime=0` 并走 `NativeCombatDamage.hurt/hurtSkill`（`CapBreak`）；新增 OP 2 管理命令 `/godzilla kaiju clear`。
- **永久画质优先源码瘦身（`source/scripts/slim_assets.py` + `build.gradle`）**：
  - 清理垃圾与死资产：6 个 `.DS_Store`、6 张 0 引用 4K 护甲 PBR 贴图（`~9.94 MB`）、0 引用 `combat/energy_states.png`；生产 JAR 排除 `cn/academy/port/gametest/**`（`GAMETEST_CLASSES_IN_JAR=0`）。
  - 两轮源码树优化合计节省 **`~289.3 MB`**：第 1 轮 PNG 省 `83.84 MB`（700 张 `mean PSNR=45.73 dB / min=40.01 dB`）+ 245 份 `.animation.json`/`.geo.json` 压缩省 `84.86 MB`；第 2 轮修复 `acabiohum/textures/entity/*_normal.png` 表情皮肤误判保护并执行分模块画质上限（`acabiohum/entity` 256px、`skill` 128px、`academy/models`/`entity`/`worldboss` 1024px、`aca_fauna/entity` 256px、`aca_omnitrix/rig` 256px），PNG 再省 `104.35 MB`（541 张 `mean PSNR=43.32 dB / min=40.01 dB`），非锁定高码率 OGG 安全重编码省 `6.24 MB`（44 条锁定/经典音效原封不动）。
  - **修复伴生遮罩尺寸越界**：实机 OpenGL QA 捕获 GeckoLib 4.7 `AutoGlowingTexture` 在基图缩至 1024px 后仍读取 4096/2048px 发光遮罩导致的崩溃，已等比同步全部 **26 组** `*_glowmask.png`/`*_emission.png` 并写入 `slim_assets.py --check` 永久校验（`ASSET_BUDGET total=273.02 MB <= 290.0 MB`, `ASSET_BUDGET_PASS`）。
  - 源码体积变化：`src/hum` `152M→39M`、`src/fauna` `142M→49M`、`src/omnitrix` `18M→8.8M`、`src/main` `282M→211M`。
- **验证与正式产物（2026-12-22）**：
  - 经典锁定音效：`qa/check-canon-sound-artifacts.py` **16/16 PASS**。
  - 联合 GameTest（`academy_ultraman_integration,academy_kaiju_integration,academy_fauna_integration`，`-PesperLegacyTestBypass=false`）：**9/9 PASS（876.9 ms）**。
  - 实机 OpenGL 4.1 视觉验收（`runShowcaseClient -PshowcaseQA=true -PshowHidden=true`，1280×720 Metal GL 4.1）：`KAIJU_SHADER_LOADED` **9/9**、`POST_FAIL` **0**、`ERROR` **0**、`unknown sound` **0**；日志确认 `HP: 2249360.0/2249360 | ATK: 262425.0` 与 `Cleared 1 Godzilla/Kaiju entities`；目视通过 `run-showcase/screenshots/slim_qa_{godzilla_gomora,kiryu_armor,ghidorah_fauna}.png`（哥斯拉 + 哥莫拉、机龙 + `black_gold` 1K 护甲、基多拉 + 狮/非洲象）。
  - **标准构建正式 JAR（无需后处理脚本）**：
    - `academy-generation-reborn-0.1.0-m41-highpower.0.81.5-city-a3.87-rc4.jar`：**`386M → 180M`（`−53.4%`）**，SHA-256 `573a75f0cd05344f1541e93f89860613ba0a5dd9ba5c6d16b66fd667d3fe4b87`
    - `aca-bio-hum`：`148M → 29M`；`aca-fauna`：`35M → 20M`；`aca-omnitrix`：`16M → 6.3M`；`aca-ultraman`：`8.1M → 7.3M`；`godzilla`：`6.6M → 5.7M`（SHA-256 `1cdd18b673ac2fae4b4f2a9404c2710974323456cf6a6db1a1914da3472fcad1`）。

## 2026-12-22 嵌入 Kaiju-Box（`godzilla` 6.0.0）并对齐 Ultra 战斗梯队

- **来源与打包**：自独立仓 `kaiju-box-models` 分支 `feat/neoforge-1.21.1`（`91b623b`，含精简资源、射线俯仰修正与 22 处空 `MeshData` NPE 防护）导入 23 个 Java 文件与 197 项资产至 `source/src/kaiju/{java,resources}`，新增说明 `source/integration/aca-kaiju/NOTICE.md`。`source/build.gradle` 新增 `sourceSets.kaiju`、`addModdingDependenciesTo`、`neoForge.mods.godzilla`、`processKaijuResources`、`kaijuJar`（`Automatic-Module-Name: dev.lenovo.godzilla`）、`kaijuImplementation geckolib 4.7` 及 `jarJar files(kaijuJar)`。
- **ACA 联动与 Ultra 等效数值对齐**：
  - 新增可选反射桥 `KaijuAcademyBridge`（`NativeCombatDamage.hurt/hurtSkill`、`CombatAttributes.installSkillPower/skillPower`、`AcademyConfig.ATTACK_PLAYERS` 与 `ControlRelations.allied`、`absoluteDamage` 放行 `/kill` 与虚空）。
  - 全部 16 只怪兽对标 `aca_ultraman` 梯队并补全 `ARMOR_TOUGHNESS`（12–22）与 `KNOCKBACK_RESISTANCE`（0.92–1.0）：`godzilla`（2000 HP / 56 ATK / 28 Armor / 20 Toughness）、`king_ghidorah`（2400/66/28）、`shimo`（2300/62/28）、`biollante`（2200/60/26）、`destoroyah`（2200/62/28）、`spacegodzilla`（1850/58/26）、`kiryu`（1800/58/30）、`muto`（1300/48/24）、`gigan`（1250/50/24）、`kong`（1200/52/22）、`battra`（1150/46/22）、`hedorah`（1100/42/22）、`megalon`（1000/44/22）、`rodan`（950/42/20）、`anguirus`（900/38/24）、`mothra`（850/36/20）。
  - 战斗结算：`computeOutgoingSkillDamage` 基础倍率 `×2.0`；`BEAM`/`TRIPLE_BEAM`/`CONVERGING_BEAM`/`CROOKED_BEAM`/`PARABOLIC_STREAM`/`SHOCKWAVE_RING`/`EMP_DOME` 拆为 **55% 物理 + 45% 穿甲能量**（对标奥特曼 60/40）；泰坦单次受击上限由 `12%` 收紧至 `8%`（`genericKill` 穿透）；`KaijuCombatSystem` 将 `aca_ultraman:*` 视为跨模组敌对泰坦允许混战。
  - 创造栏门控：嵌入 `academy` 时不注册独立 `kaiju_eggs` 创造栏，16 枚刷怪蛋追加至原版 `SPAWN_EGGS` 栏。
  - 白名单与属性：`CombatAttributes` 挂载 `godzilla` 命名空间 `ability_power`；`VanillaCombatContract`、`VanillaMiningContract`、`CompatMode` 放行 `godzilla 6.0.0` 与 `mod/godzilla`。
- **验证（2026-12-22）**：
  - 联合 GameTest（`academy_ultraman_integration,academy_kaiju_integration`，`-PesperLegacyTestBypass=false`）：**6/6 PASS（753.8 ms）**，验证 16 只怪兽注册、Ultra 梯队属性、`ability_power`、8% 单次上限、`genericKill` 穿透与严格模式白名单。
  - 实机 OpenGL 4.1 隐身客户端检测（`runShowcaseClient -PshowcaseQA=true -PshowHidden=true`，Metal GL 4.1，1280×720）：`KAIJU_SHADER_LOADED` **9/9**、`KAIJU_POST_PROCESSOR_FAILED` **0**、`ERROR` **0**、`Mixin` 冲突 **0**、`unknown sound` **0**；目视通过 `run-showcase/screenshots/kaiju_aca_{godzilla_breath,kiryu_missiles,ghidorah_beam}.png`（哥斯拉原子吐息 + `aca_ultraman:gomora` 同框、`KaijuPostProcessor` 与 `UltraHdrBloomPipeline` 零冲突、机龙 3D 导弹齐射、基多拉三头分叉金色引力闪电）。
  - 正式构建：`:assemble` 通过；`godzilla-box-1.21.1-neoforge-6.0.0-embedded.jar` **6,935,666 B**（SHA-256 `b794e6c81c0be4e7a99de42b3458aebeba79dd8c5d4b97993d38fb32c43159fa`）；整合主 JAR `academy-generation-reborn-0.1.0-m41-highpower.0.81.5-city-a3.87-rc4.jar` **386M**（SHA-256 `a4092a976600a668dcdff1c4271824baae3ada67f68e5838cbbe487f38533ba0`），`META-INF/jarjar/` 已含 `godzilla-box-1.21.1-neoforge-6.0.0-embedded.jar`。

## 2026-12-21 嵌入 ACA Ultraman 1.7.0（V20.0 M3 + 纯净音效 + 无损资源瘦身）

- **来源**：`ACA-Ultraman` 分支 `chore/slim-assets-20261221`（`7132d9d`，含 main `b4ed945` 的 19 英雄 / 46 形态 / 95 音效事件与 12-21 资源无损瘦身），复制到 `source/src/ultra/{java,resources}`；新增 sourceSet `ultra`、`addModdingDependenciesTo`、`neoForge.mods.aca_ultraman`、`processUltraResources`（`modVersion=1.7.0` 展开）、`ultraJar`（`Automatic-Module-Name: cn.aca.ultraman`）与 `jarJar files(ultraJar)`。
- **嵌入差异**：① 检测到 `academy` 已加载时不注册 `aca_ultraman:ultra_tab` 创造栏（物品仍全部注册）；② 删除 `data/aca_ultraman/recipe/` 全部 6 份配方（含 2 份 `academy` 联动配方）；③ 移除 QA 专用 `UltraAudioLoopbackMixin` 及 mixin 配置项（与本体 `cn.academy.port.fleet.mixin.AudioLoopbackMixin` 的 `Library#init → alcCreateContext` 重定向冲突）；④ `CombatAttributes` 将 `academy:ability_power` 挂到 `aca_ultraman` 命名空间全部可附属性实体（与 `acabiohum` 同分支）；⑤ `CompatMode.foreignMods()` 跳过 `aca_ultraman 1.7.0`。说明见 `source/integration/aca-ultraman/`。
- **验证（2026-12-21）**：`./gradlew --offline --no-daemon :compileUltraJava :processUltraResources :ultraJar` 与 `:jarJar :jar` 均 BUILD SUCCESSFUL；嵌入 jar `aca-ultraman-neoforge-1.21.1-1.7.0-embedded.jar` **8,476,154 B**（763 entries，102 OGG，`mods.toml` version=1.7.0，无 recipe、无 UltraAudioLoopbackMixin）；整合主 JAR `academy-generation-reborn-...jar` **398,048,137 B**，`META-INF/jarjar/metadata.json` 含 `cn.aca.ultraman`；`runHighPowerGameTest -PopenCompatTest=true -PhighPowerTestNamespaces=academy_fauna_integration` 启动日志列出 `aca_ultraman 1.7.0`，**3/3 通过（292.9 ms）**。
- **ACA 特色属性 / 保护结构接入（2026-12-21 追加）**：① `CombatAttributes.addTransientSkillPower/removeTransientSkillPower`：变身时 `UltraTransformManager.applyFormAttributes` 将形态战斗力（当前 `ATTACK_DAMAGE`）以瞬态修饰符写入 `academy:ability_power`（与已入账能力者成长基础值叠加，不覆盖），`clearAttributes` 移除；`UltraCombatHandler` 的 QTE 基础伤害改读 `CombatAttributes.skillPower`；15 只超兽在 `KaijuEntity` 构造时把基础攻击写入 `academy:ability_power`。② `EsperDamageGuard.registerProtector(Predicate, ToDoubleFunction)` 扩展点：变身中的 Ultraman 玩家视为受保护能力者，套用与能力者相同的 `generic_kill`（/kill）拒绝、非法伤害拒绝与环境伤害 `D×0.001` 缩放；未变身玩家不受保护。`AcaUltramanMod.onLivingIncomingDamage` 不再处理 `BYPASSES_INVULNERABILITY` 绝对伤害（/kill 交给 ACA 守卫按配置判定）。③ `PlayerShieldArmor.registerWristShield` 改为可叠加提供者：奥特屏障/超级红球期间 `holding=true`，获得 X 天神式霸体（无击退、免疫有害效果、取消非攻击伤害）。④ Ultra 的 QTE/光线/弹射/怪兽近战伤害改经反射桥 `UltraAcademyBridge` 走 `NativeCombatDamage.hurtSkill/hurt`（独立运行无 academy 时自动回退原版 `hurt`）；最大生命变化后调用 `CapacityProfile.equipmentChanged`。新增 `UltraIntegrationRuntimeTests`（命名空间 `academy_ultraman_integration`，`-PopenCompatTest=true -PesperLegacyTestBypass=false`，含数值屏障吸收断言）**3/3 通过**，与 `academy_fauna_integration` 合并运行 **6/6 通过**。边界补齐：① 数值屏障池 `UltraBarrier`（屏障触发时按形态建立 pool = maxHealthBonus×1.5+60，究极形态×2.5；经 `ExternalShieldHooks` → `NativeShieldEvent` 吸收，耗尽破盾并结束屏障；ACA 缺席时保留原 0.15×/至高超限减伤）；② 究极形态（`tiga:glitter` / `zero:ultimate` / `nexus:noa` / `cosmos:legend` / `max:galaxy`）光之奇迹保命：`LivingDeathEvent` 对非绝对致死伤害 120 s 冷却驳回一次，回满生命并重建屏障；③ 目标策略 `UltraAcademyBridge.canHarm`（`ControlRelations.allied` / 同队 / `AcademyConfig.ATTACK_PLAYERS`）已应用到 QTE、光线、弹射与 AoE；④ 在册能力者变身/切形态时不再被 Ultra 直接回满或抬到 85% 生命（`HighPowerCombat.enabled` 时跳过原有 `setHealth`，退变身只做原生上限钳制）。仍保留的边界：未 `HighPowerCombat.enroll` 进精确账本/分类护盾（避免永久改写玩家最大生命/分类）；未注册 `CapacityProfile` 保护容量（单槽冲突且会触发超大容量膨胀）；无 Alien X 式 1500 万攻击/10 亿屏障数值与 Ascalon 式无条件硬免疫；未做 ACA 成长/分类/数据联动；严格模式白名单未更新；客户端实机未验证。
- **音效接线与缺陷修复（2026-12-21，commit `9f0ee9ca`）**：① 接入 9 个已生成但未入表的 curated `_dry_1.ogg`（`em.{arc_weak,intensify_activate,mag_manip,railgun}`、`vecmanip.{directed_shock,groundshock,vec_accel,vec_deviation}`、`tp.tp_pre`），补 `attenuation_distance: 24`；② 清理 46 个新旧混排事件（`academy` 24 / `aca_omnitrix` 8 / `aca_infinity` 6 / `acamech` 8），剔除旧变体仅留 `_dry_*` 并保留原有最大衰减距离及多 pitch 变体；③ 补齐 `acabiohum/sounds.json` 缺失的 13 个 `foley.*` 事件，消除 `combat_audio.json` 105 条断链；④ 4 个 `space.*` 循环音重做等功率无缝交叉淡化（首尾 20ms RMS 差 ≤2.65 dB）；⑤ 4 个未锁定削波文件归一至 `-1.5 dBFS` 目标（`tp/guts`、`fleet/c03_mag_in_dry_1`、`carni_shift_dry_1`、`failsafe_dry_1`）；⑥ 修复近乎静音的 `foley/stone/cancel.ogg`（基于 `recover.ogg` 裁剪 0.42s + 2.2 kHz 低通，`peak=-3.22 dB` / `rms=-14.92 dB`）。`classic-oracles` 锁定的 4 个削波音与事件均未改动。验证：静态校验全过，`mineDetectDataTest`（13）、`advancedMineRayDataTest`（16）、`meltdownerLateCombatVisualTest`（30809）、`vectorCombatVisualTest`（310260）与 GameTest 6/6 通过（681.8 ms）。（注：全量 `:test` 中的 `:agriCatalogTest` 存在与本次无关的历史失败：`hydroponic_planter_top.png` 非 16×16。）
- **严格模式契约与 Ultraman HUD/天空收窄（2026-12-21，commit `931d7a24`）**：① `VanillaCombatContract` / `VanillaMiningContract` 补全 `aca_domain67 1.2.2`、`titanecology 0.1.0`、`aca_ultraman 1.7.0` 及对应 `mod/*` 数据包，并更新 `aca_infinity` `0.5.4→0.5.6`；② `CompatMode.foreignMods()` 更新 `aca_omnitrix 0.8.4`、`aca_infinity 0.5.6` 并跳过 `aca_domain67 1.2.2`、`titanecology 0.1.0`（运行期返回空）；③ `LevelRendererSkyMixin` 收窄为仅在 Ultraman 变身态接管主世界 `Y > 135` 天空，未变身玩家保持原版天空；④ `UltraBarrier` 数值池新增纯运行时字段 `barrierCurrent` / `barrierMax`（不改存档 `CODEC`），`UltraNetwork` 协议升至 `7`，`raise/clear/absorb` 实时同步并在 `UltraHudOverlay` 技能槽上方绘制紧凑屏障条与数值；⑤ `UltraIntegrationRuntimeTests` 补强屏障 HUD 同步、破盾归零、`CompatMode.foreignMods().isEmpty()` 及两个严格模式契约放行断言。验证：`:compileUltraJava :ultraJar :jarJar :jar` 与 GameTest **6/6 通过（698.4 ms）**。
- **C 项真实 OpenGL 客户端实机验证与超兽模型修复（2026-12-21）**：首轮隐藏窗口客户端 QA 捕获 `aca_ultraman:geo/kaiju/red_king.geo.json` 的 GeckoLib 4.7 启动崩溃（`Found bone with undefined parent (child -> parent): root -> `）；扫描确认全部 15 个 `src/ultra/resources/assets/aca_ultraman/geo/kaiju/*.geo.json` 的 `root` 骨骼均含历史遗留 `"parent": ""`。移除后复扫 78/78 `geo.json` 为 0 错误。重跑 `-PshowcaseQA=true -PshowHidden=true`（1280×720 Metal GL 4.1）：**0 ERROR / 0 FATAL / 0 Mixin 冲突 / 0 未知音效**，目视通过 3 张截图（`run-showcase/screenshots/c_ultra_{sky_untransformed,sky_transformed,barrier_hud}.png`）：未变身 Y=180 保持原版天空、变身迪迦后天空平滑接管、按 `X` 触发屏障后技能槽上方清晰渲染 `屏障 225/225` 青金色进度条。默认键位仍与本体存在 `V/C/R` 重叠；`aca_ultraman:ultra_aura`/`ultra_bloom_*` 有 7 条无害 unused uniform/sampler WARN。
- **边界**：C 项客户端实机验证已完成；`fleet` 296 条六枪六车合成音与 `classic-oracles` 锁定旧音待另行处理；未推送 GitHub。

## 2026-12-20 全模块音效纯净重建与 aca_fauna 体型/刷新重构

- **音效纯净重建（2,071 条重建 + 77 条新增 `*_dry_*` 精选干声变体，共 2,148 个 OGG 变更）**：按模块分布 academy 307、acabiohum 803、aca_fauna 848、aca_omnitrix 66（另新增 12）、aca_infinity 23（另新增 6）、acamech 15（另新增 8）、aca_domain67 9；同步更新 7 个模块的 `sounds.json`。清除源素材中的解说人声/站点水印污染，修复 `arsenal/cyber_katana_slash_dry_1`，并纠正 `acabiohum` 中 `gungnir` 误配枪声的问题；新增 `source/scripts/apply_curated_sfx.py`（显式时间码裁剪、44.1 kHz 单声道 Vorbis）。
- **aca_fauna 体型与刷新**：`Species.java` 新增 `visualScale()`/`effectiveWidth()`/`effectiveHeight()`/`effectiveClearance()`，53 物种体型放大并同步碰撞箱、生成净空、阴影半径与渲染矩阵；`FaunaCore`/`FaunaConfig` 提升追踪距离与刷新上限；`CityFaunaSpawns` 主世界按群系标签动态刷新 53 物种，新增水生水柱采样与城市公园/岸边扩充；53 份 `biome_modifier/*.json` 权重重平衡。
- **验证记录（详见 `/Volumes/Lenovo/docs/近期更新日志_20261220.md`）**：`arsenalRegressionTest` 147/147、6 项 `advancedMineRay*Test` 通过；`academy_fauna_integration` 2 项通过，`embedded_registries_and_reviewed_contracts` 因开发 classpath 严格模式白名单未含 `aca_infinity=0.5.6` / `aca_domain67=1.2.2` / `titanecology=0.1.0` 未过；无头实机录制 `unknown_sounds=0`。
- **边界**：本轮仅提交源码与音频资产，未重新打发布 JAR。

## 2026-12-19 55 条显式时间码精剪音效听审通过并接入（待终端实机重录）

- **显式清单与脚本**：新建 `scratch/sfx_curated_20261218/curated_cuts.json`（55 条全部含来源哈希、原链接、显式起止时间码与语义说明）及 `repo/source/scripts/apply_curated_sfx.py`（`atrim` 精确裁剪、单声道、固定增益峰值归一至约 `−2.0 dBFS`、无 `dynaudnorm`、保留 48 kHz WAV 母版与 44.1 kHz Vorbis q5 OGG）。
- **逐条听审与精修**：全部 55/55 条预览 OGG 已逐条听审通过，清除原先盲剪混入的 BGM、旁白、站点水印与通用 UI 叮咚声；并对 `babylon_gate_chime`、`gacha_capsule_spin`、`omnitrix:classic_shift/restore`、`infinity:stone_socket/power_smash/snap`、`acamech:step` 共 8 条执行二次起止精修与复听（`aca_infinity:snap` 精修至 `282.38–283.68s` 彻底去除残余人声）。
- **接入与离线校验**：已写入 `academy`（33）、`aca_omnitrix`（8）、`aca_infinity`（6）、`acamech`（8）的 `sounds/` 与 `sounds.json`（4 模块共 953 条引用、缺失 0 条）；`qa/check-canon-sound-artifacts.py` 16/16 通过；离线 Gradle `classes omnitrixClasses infinityClasses mechClasses showcaseQaClasses` 编译通过。
- **待完成实机重录**：因代理命令行沙箱屏蔽 `com.apple.hiservices-xpcservice` / WindowServer 导致原生 GLFW 窗口初始化挂起，已生成一键串行重录脚本 `run_curated_av_rerecord.sh`（依次运行 `--only sounds` → `--only specials` → `--only 147 --resume` → `--only groups` → `qa_updated_av_suite.py` → `make_av_contact_sheets.py`），在正常 macOS 终端运行即可输出至全新的 `/Volumes/Lenovo/animation/output/Ag重生_全更新有声实机_20261218/`（不覆盖 `_作废_` 包）。

## 2026-12-18 全更新实机录制（盲剪音轨版已作废）

- 接手文档：[HANDOFF_音效重剪与重录_20261218.md](../HANDOFF_音效重剪与重录_20261218.md)。
- **作废原因**：新增的 55 个 `*_dry_1.ogg` 未按原片语义定位段落。`apply_prepared_sfx.py` 只从 B 站合辑找非静音区间，再用哈希随机取偏移，导致 `holy_blade_slash` 等切到配乐、多个科技/机械事件切到 UI 提示音或被配乐/旁白污染，属于不可用的盲剪低质素材。已撤回全部 55 个变体注册，OGG 从源码树移入 `scratch/sfx_blindcut_quarantine_20261218/`；四个模块 `sounds.json` 已恢复到未追加密变体的状态。
- 录制包已改名为 `/Volumes/Lenovo/animation/output/_作废_Ag重生_全更新有声实机_盲剪音轨版_20261218/`，根目录含 `作废警告.md`，其中 `03_55个新增音效_盲剪作废/` 仅用于复盘错误，不得作为成品。画面与流程仍有参考价值：256 个 MP4 均为原生 NeoForge 1.21.1 隐藏窗口真实帧、H.264 1280×720@30fps + AAC 48kHz 双声道，147 项与 43 专题采集丢帧为 0、16 份日志均有 `QA_DONE` 且未知声音事件为 0。
- 保留可复用的画面/流程修复：O5 第 3/8/50 次阶乘裸拳、五人空降至 `y=64.0 height=3.6 armored=true` 状态均由实机断言；重力枪完成浮空牵引与释放；Gate of Babylon 按源码真实双模式录制（王律齐射三视角 + 黄金宝库界面），纠正了旧脚本的“四模式”重复循环标注；专题镜头间的宝库界面泄漏已通过前后强制关闭容器解决。
- 下一步：55 个音效必须改为显式来源与时间码（优先原片/游戏干声，逐条按事件语义和声学特征筛选），通过试听与声学检查后再回填 `sounds.json`，随后重录受影响的音轨与视频。录制工具 `record_updated_av_suite.py`、`qa_updated_av_suite.py`、`make_av_contact_sheets.py` 保留在工作目录。

## 2026-12-18 首批预制音效变体接入（已撤回）

- 原新增 `source/scripts/apply_prepared_sfx.py` 从 `/Volumes/Lenovo/配音/audio-fetch/sources/` 的 `batch03`/`batch04` 源素材按静音区间与音量随机筛选短片段；该做法不能保证截到目标事件，整批 55 个变体已撤回并隔离，脚本保留 `--revert` 用于清理。
- 共接入 55 个新变体：`academy` 33 个（电磁/矢量/传送技能、`c03` 物品、`arsenal` 武装与设施/扭蛋效果）、`aca_omnitrix` 8 个、`aca_infinity` 6 个、`acamech` 8 个。新增音频合计约 517 KB，单文件最大 15.6 KB，峰值最高 −3.2 dBFS，平均音量最低 −31.8 dB，无声/爆音异常。
- 校验：四个模块 `sounds.json` 共 953 条引用、缺失 0；`qa/check-canon-sound-artifacts.py` 16/16 锁定原音通过；离线 `classes testClasses omnitrixClasses infinityClasses mechClasses` 及 `groundShockVisualTest`、`mineDetectDataTest`、`bodyIntensifyVisualTest`、`meltdownerLateCombatVisualTest`、`vectorCombatVisualTest`、`teleporterFinalVisualTest` 全部通过。
- 边界：全量 `test` 任务会在既有 `agriCatalogTest` 处失败：`hydroponic_planter_top.png` 在 `72892102` 中已升级为 32×32，但测试仍要求 16×16，与本轮音效改动无关；当前仅完成源素材变体接入，尚未逐条人工试听确认语义匹配度。

## 2026-12-12 全套食物与作物 Jappa / 农夫乐事级质感精修（`feat/jappa-texture-overhaul`）

- **色彩与像素工艺重构（`tools/jappa_pixel_engine.py` + `tools/regenerate_all_jappa_art.py`）**：
  - 按材质物理属性引入 **HSV 色相偏移（Hue Shifting）**（植物暗部偏青绿/高光偏暖黄绿、肉类/烤物暗部偏酒红紫褐、米饭奶油高光禁纯白）与 **固定左上角 45° 定向光影**，全面消除枕头阴影与均质塑料感。
  - 实施 **Jappa 选择性轮廓（Sel-Out）**：作物 48 张与果树叶 9 张方块贴图彻底取消死黑外边、以蓬松叶簇（`leaf_puff`）与内部 AO 孔隙融入地形；物品图标受光上边缘柔化、背光下底边保留饱和暗调，不规则破框细节（拉面竹筷、海苔、鸡肉块、蛋糕草莓、鲷鱼尾、风车饼等）重塑 50 种都市食物辨识度。
  - **3D 手持美食图集精修**：在保持 `textures/items/city/physical/*.png` 全部 50 份 `128×128` 4×4 UV 布局不变的前提下，针对米饭、酥炸肉排、蔬菜、黑漆瓷盘进行单遍 2×2 像素微纹理增强。
- **验证**：`./gradlew --offline classes testClasses test serverClassloadingTest terminalClientIntegrationTest terminalInputRegressionTest terminalAcceptanceProjectionTest respawnSoftlockTest cityMapLogicTest agriCatalogTest cityFoodsOverhaulTest jarJar assemble` 通过（`BUILD SUCCESSFUL in 1m 39s`）；离屏实机三阶段联合验收 `Exit 0`（`crops/trees/hydro/prep/cook/food` 6 项交互全 `true`），更新演示视频 `/Volumes/Lenovo/animation/output/Ag重生_地图作物美食全三阶段_实机验收_20261212/Ag重生_三阶段全功能_实机演示.mp4`。

## 2026-12-12 50 种都市食物重绘、料理厨具、全合成配方与 CP 增益（阶段 3，`feat/city-foods-v2`）

- **50 种都市食物现代 2D 图标重绘**：通过 `tools/generate_city_foods_v2.py` 将 `textures/items/city/` 下全部 50 种食物图标替换为 16×16 手工像素艺术（便当/盖饭/拉面乌冬/烤串/甜点/冰饮与特制瓶装饮料，含清晰外轮廓与色相渐变，保留 3D 手持 UV 模型兼容）。
- **料理厨具新增（`cn.academy.port.agri`）**：
  - **学园料理切配台（`prep_board`）**：低矮台面方块，空手右键提示，持收割谷穗、农作物或果实右键直接切配脱壳提取种子并概率副产成品食材（如稻穗→水稻种子+概率米饼，茶叶→茶种+概率冷泡绿茶）。
  - **学园智能电磁灶台（`induction_cooker` + `InductionCookerBlockEntity`）**：对接 FE 与 ACA IF（`ImagFluxReceiver`），支持原版可食用熔炼配方及特产料理（如甜玉米→酱香烤玉米、紫薯→紫薯蒙布朗、咖啡豆→冰拿铁等），通电 40 tick 极速烹饪、断电 100 tick 被动烹饪，完成自动弹出食物。
- **全系 50 项生存合成与差异化 CP 增益**：
  - 生成全部 50 项都市食物合成配方（`data/academy/recipe/city_food_<id>.json`），深度联动阶段二 12 种伴生作物与 3 种果树产出。
  - 新增 `CityFoodBuffs.java` 并更新 `CityGoods.java`，为 50 种料理分别配置药水效果与超能力者算力（CP）恢复（正餐 +200–260 CP、轻食 +115–150 CP、零食 +60–95 CP、特饮/茶饮专注 +150–240 CP 与 -35–65 过载缓解），物品悬浮提示直接展示恢复与冷却数值。
- **验证**：`./gradlew --offline classes testClasses test serverClassloadingTest terminalClientIntegrationTest terminalInputRegressionTest terminalAcceptanceProjectionTest respawnSoftlockTest cityMapLogicTest agriCatalogTest cityFoodsOverhaulTest jarJar assemble` 通过（`BUILD SUCCESSFUL in 1m 28s`：`CityFoodsOverhaulTest` 340 checks PASS、`AgriCatalogTest` 452 checks PASS、`CityMapLogicTest` 11 checks PASS、`RespawnSoftlockRegressionTest` 18 checks PASS、`serverClassloadingTest` 2,394 类 PASS）。

## 2026-12-11 现代伴生作物、果树、水培箱与地图小修（阶段 2，`feat/city-crops-v1`）

- **CityMap 小修**：将 `CityMap.MapScreen.render(...)` 中新建路标颜色预览矩形移至 widget 绘制之后以屏幕坐标绘制，修复按钮 `TerminalSkin.FRAME` 遮挡颜色块的问题。
- **新增农业系统（`cn.academy.port.agri.*`，命名空间 `academy`）**：
  - **12 种现代伴生作物**：`rice`（支持浅水淹水 `waterlogged` 水田种植与高植株形态）、`soybean`、`corn`（两格高植株）、`tomato`、`scallion`、`buckwheat`、`purple_sweet_potato`（块根兼作种子与食材）、`chickpea`、`strawberry`、`tea_bush`（多年生可重复采摘）、`coffee_bush`（多年生可重复采摘）、`ginger`。全系作物成熟后支持空手右键就地采摘并回退生长阶段。
  - **3 种可采摘果树与树苗**：`citrus`（柑橘树：柑橘树苗、结果树叶，成熟掉/采 `yuzu`/`orange`/`lemon`）、`osmanthus`（桂花树：金色花簇落香粒子、产 `osmanthus_blossom`）、`plum`（青梅树：产 `plum`），树叶支持骨粉催熟与成熟右键采摘。
  - **学园都市智能水培盆（`hydroponic_planter`）**：无土栽培方块 + `HydroponicPlanterBlockEntity`，同时对接 FE（Forge Energy）与 ACA IF（`ImagFluxReceiver`），通电加速（35 tick 推进一次 + 发光提示）且断电保持低速无土自循环（100 tick），附合成配方。
  - **完整美术、数据与世界生成**：新增 `tools/generate_agri_assets.py` 生成 30 张物品 16×16 像素贴图、65 张方块贴图（4 阶段作物/3 阶段果叶/树苗/水培盆），以及全部方块状态、模型、战利品表、`c:` / `minecraft:` 物品与方块标签、主世界果树与野生作物 `worldgen` + `neoforge:biome_modifier` 与 `zh_cn`/`en_us` 词条。
- **验证**：`./gradlew --offline classes testClasses test serverClassloadingTest terminalClientIntegrationTest terminalInputRegressionTest terminalAcceptanceProjectionTest respawnSoftlockTest cityMapLogicTest agriCatalogTest jarJar assemble` 通过（`BUILD SUCCESSFUL in 1m 8s`：`AgriCatalogTest` 452 checks PASS、`CityMapLogicTest` 11 checks PASS、`RespawnSoftlockRegressionTest` 18 checks PASS、`serverClassloadingTest` 2,387 类 PASS）。

## 2026-12-11 终端都市地图（CityMap V2）现代重制（阶段 1，`feat/city-map-v2`）

- **范围与约束**：仅升级客户端都市地图应用（`CityMapStore.java`、`CityMapWaypoints.java`、`CityMap.java`、`TerminalClient.java` 快捷键挂载及中英语言键），未修改 `TerminalHud`、`TerminalPointerInput` 等经典终端核心逻辑，严守 `serverClassloadingTest` 隔离约束。
- **核心升级**：
  - **1:1 分块高程缓存与持久化**：`CityMapStore` 按 `16×16` 区块 LRU（上限 1,024 区块）采样地表，加入北/西高程差坡度明暗、水深渐变与建筑/道路区分，探索记录与路标按世界+维度持久化至 `academy_city_map/`。
  - **路标与自动死亡点**：`CityMapWaypoints` 支持右键点击大地图任意点打点、6 色切换、列表定位/删除及玩家死亡位置自动更新。
  - **HUD 与大地图交互**：小地图升级至 `88×88` 分辨率，支持 `0.5× / 1× / 2× / 4×` 四档缩放、北向上/视角旋转切换、分层实体雷达（剧情角色/城市 NPC/玩家/敌对/友好）、边缘方向路标提示，以及坐标+生物群系+游戏时间显示；大地图支持左键拖拽漫游、滚轮缩放、光标悬停探测及快捷按键（`M` 开关、`N` 打点、`]` 缩放）。
- **验证**：`./gradlew --offline classes testClasses test serverClassloadingTest terminalClientIntegrationTest terminalInputRegressionTest terminalAcceptanceProjectionTest respawnSoftlockTest cityMapLogicTest jarJar assemble` 通过（`BUILD SUCCESSFUL in 46s`），新增 `CityMapLogicTest` 11 checks PASS，全部既有 `terminal*` 校验与 `serverClassloadingTest`（2,374 类）零回归。

## 2026-12-11 V6.5 光线渲染与着色器架构精修（`feat/v6-grand-vfx-phase5`）

- **范围与目标**：在 Phase 1–4 基础上继续仅针对客户端渲染管线与短板视觉开展精修，战斗伤害、领域恢复与死亡防卡死逻辑零改动。
- **渲染管线与着色器升级**：
  - `volumetric_plasma_flow.fsh` 重写径向羽化遮罩与白炽高热梯度，消除光束与能量面片的 45% 硬切边缘。
  - `bio_kawase_blur.fsh`、`bio_kawase_blur.json`、`bio_bloom_composite.json` 与新增 `bio_cinema_grade.json`（由 `BioCosmicShaders.cinemaGradeShader()` 注册）将单层 Bloom 升级为 4 级 Dual-Kawase 金字塔（真彩 `after - before` 差异掩码 + 5-Tap 下采样 + 8-Tap Tent 上采样），并联动 `BioCinemaDirector.cinemaDim()` 在白昼为 T4–T7 技能增加电影压暗与暗角反差。
  - `SplineRibbonMesh.drawVolumetricRibbon` 与 `GrandMeshKit.prismaticBeamTube` 完成横截面 0-alpha 羽化与交叉光晕强化。
  - 重点补强 `OthinusSky`（`gungnir` 扩展 `IMPACT`/`FIELD` 贯天星神枪光柱、`othinus_sky_crossbow` 加粗）、`PrototypeGrandFx`（`railgun` 加粗与炮口焰）、`ApexGrandFx`（一方 `vector_guard`/`choker_calculate` 矢量偏转轨道环、垣根 6 片发光纯白羽翼、艾华斯 5 格黄金-铂白双翼、安娜 `rose_spell`）及 `RosterGrandFx`（食蜂锁定波纹）。
- **验证与归档（JAR SHA-256 `62cc35c016c7e446b208ad8fcb4aa35efd45a7a76dde7c39bc1d9ef6df75c61c`）**：
  - GL 4.1 Metal `compile_shaders` 校验 `bio_kawase_blur.fsh` 与 `volumetric_plasma_flow.fsh` 均 `LINK_OK`；Gradle 离线全套验证通过（`BUILD SUCCESSFUL in 1m 29s`）。
  - 实机 12 项核心战斗规则回归 `edge-new-v65`（`confirmed: 12`、`process 0`）、`v65-low` 降级检验（`Exit 0`、`REVIEW_DONE`）及 29 项高清 `showcase`（`29/29`、`process 0`）全部通过，对比图已归档至 `/Volumes/Lenovo/animation/output/Ag重生_V6.5_光线与着色器精修验收_20261211/V6.5_前后实机对比.jpg`，交付包归档至 `/Volumes/Lenovo/ACA_0.81.2/delivery/Ag重生_a3.87-v6.5_光线与着色器精修_20261211/`。

## 2026-12-11 全角色特效与演出 V6 最高标准升级（Phase 1–4）

- **分支栈与范围**：基于 `gemini/domain-remake-20261128`（`6d4b1ea2`）依次完成 `feat/v6-grand-vfx-phase1` → `phase2` → `phase3` → `phase4`；严格保持全部战斗伤害数值、领域恢复（`changed=0`）与死亡防卡死逻辑零改动。
- **Phase 1–4 实施内容**：
  - **V6 渲染与演出底座**：补全 11 份主动技能动作 JSON `"joints"` 字段；新增 8 张 512×512 4×4 Flipbook 图集与 `BioFlipbookParticles`、`BioPostEffects`（Kawase Bloom 与真实 `SceneColor`/`SceneDepth` 折射，自定义 FBO 采样器避开 MC `ShaderInstance` `Sampler0`/`Sampler1` 覆写）、`BioCinemaDirector`（天色气氛、Trauma 震动、FOV 脉冲、纯客户端视觉 Hitstop）及 `PresentationConfig` 四项开关（`cameraShakeScale`、`skyAtmosphereFx`、`postBloom`、`screenRefraction`）。
  - **全梯度实装**：完成 5 名标杆角色（Phase 1）、T7/T6 巅峰 9 人组与安娜·金斯福德专属 cue（Phase 2）、T5 13 人 + T4 19 人核心战力与 `drawHighTierDomainBurst` / `drawT4SignatureArts`（Phase 3），以及 Phase 4 对 `ContactFx.java`（近战移动/收招微尘与 `PARRY`/`tier >= 2` 星芒）与 `RosterGrandFx.java`（T3–T2 家族 Flipbook 点缀 + T0/T1 零光污染克制）的收官抛光。
- **最终离线与实机验证（Phase 4 JAR SHA-256 `0d0a8bb69cd45517b4ef4555a0c6b95639657f93b0c0ed57585b522585fdd8df`）**：
  - Gradle 离线全套验证 `classes humClasses testClasses test serverClassloadingTest macroRulesTest canonIntegrationDefaultTest canonFormalReleaseGate respawnSoftlockTest jarJar assemble` 通过（`BUILD SUCCESSFUL in 1m 32s`：`serverClassloadingTest` 2,374 类、`respawnSoftlockTest` 18 项、`canonFormalReleaseGate` 5,835 项均 PASS）。
  - 实机 12 项核心战斗规则回归（`edge-new-v6-phase4`）12/12 全部通过（`confirmed: 12`，`process 0`）。
  - `LOW` 画质降级检验（`v6-phase4-low`）`Exit 0`、`REVIEW_QUALITY LOW`、`REVIEW_DONE` 完成。
  - Phase 1–4 实机抽检总览图全部目视通过，交付归档于 `/Volumes/Lenovo/ACA_0.81.2/delivery/Ag重生_a3.87-v6_全角色特效升级_20261211/`。

## 2026-12-11 死亡卡重生界面（死挡）修复与兼容加固

- **修改范围与设计前提**：仅修改主模组仓库（`/Volumes/Lenovo/ACA_0.81.2/work/gemini_domain_remake_20261128/repo`）；完整保留玩家免疫代码秒杀/强制 `die()`、免疫 `/kill`、无百分比伤害、护盾霸体以及 `Ascalon` 存活期保护等全部原有设计。
- **问题定位与修复清单**：
  1. **纯 ACA 内部死后跨 tick 回血源头（`aca_infinity` / `aca_domain67`）**：
     - `GauntletService.handleAction` 与 `StoneAbilities.castSkill`/`castSnap` 增加 `!player.isAlive() || player.isDeadOrDying()` 守卫，阻止已死亡玩家仍可通过输入缓冲触发 `castTimeRewind` 的 `player.setHealth(...)`。
     - `InfinityClient.onClientTick` 在 `!mc.player.isAlive() || mc.player.isDeadOrDying()` 时清空输入缓冲 `bufferedActionId`/`bufferedArg0` 并吞空按键；`Domain67Manager.handlePlayerAction` 同步补全存活校验。
  2. **正生命强制死亡与抹除保护（`CombatErasure` / `EsperDamageGuard`）**：
     - `CombatErasure.erase` 在 `player.setHealth(0F)` 后补 `if (player.getHealth() > 0F) return false;` 校验，防止外部只拦截扣血不拦截 `die()` 时配合 `CombatEventMixin` 在正生命强发击杀包。
     - `EsperDamageGuard.death` 新增未入册玩家的全局正生命 `die()` 拦截（`policy.enabled() && policy.blockForcedDeath() && player.getHealth() > 0.0F && !CombatErasure.committing(...)`），同时保持 `EsperDamageRules` 与 `EsperDamageGuard.guard` 原逻辑不变。
  3. **`Ascalon` 死亡态兼容（`aca_omnitrix`）**：
     - `AscalonProtection.omnitrix$ascalonGetHealth` 在 `cur <= 0f && p.deathTime > 0` 时不再伪装返回满血；`AscalonService.blockForcedRemoval` 增加 `sp.deathTime <= 0`，存活期继续拦截强制移除，真实死亡后放行 `PlayerList.respawn(..., RemovalReason.KILLED)`。
  4. **双端重生兜底与诊断日志**：
     - 新增纯服务端 `RespawnSoftlockGuard`（`WeakHashMap<Object, WeakReference<Object>>` 按精确对象引用记录已执行到 `ServerPlayer.die` 尾部的玩家，并在 `Clone` / `PlayerRespawnEvent` / `PlayerLoggedOutEvent` 清理）与 `RespawnSoftlockMixin`（挂接 `ServerGamePacketListenerImpl.handleClientCommand`，在确认本次死亡实例已发击杀包但血量回正时打 `WARN` 日志并放行 `PERFORM_RESPAWN`），在 `ControlledPlayerHitMixin` 的 `die` `TAIL` 打点，并注册到 `academy.combat-attributes.mixins.json`。
     - 新增客户端 `RespawnSoftlockClientGuard`：若 `DeathScreen` 打开期间本地玩家 `getHealth() > 0.0F && !isDeadOrDying()`，记 `WARN` 日志并自动 `mc.setScreen(null)`。
- **验证与构建**：
  - 新增回归测试 `RespawnSoftlockRegressionTest`（注册为 Gradle `respawnSoftlockTest` 并接入 `test`/`check`），实测 `PASS 18 checks`。
  - Gradle 离线全套验证 `classes infinityClasses domain67Classes omnitrixClasses testClasses test serverClassloadingTest macroRulesTest canonIntegrationDefaultTest canonFormalReleaseGate jarJar assemble` 通过（`BUILD SUCCESSFUL in 22s`，`serverClassloadingTest` 通过 `2,374` 个公共类，未发生客户端命名空间泄漏）。
  - 独立运行 `EsperDamageRulesRegressionTest`：`PASS 20845 esper damage rules`。
  - 另按 `runHighPowerGameTest -PhighPowerTestNamespaces=academy_esper_guard` 实跑 NeoForge 启动全部 11 个模组与 Mixin 注入（无 Mixin 加载异常；其中 14 项预存高能/兼容配置边界断言失败属既有现状）。

## 2026-12-07 全模块音效重构与零音效子模组 SoundEvent 补齐

- **范围与约束**：仅修改主模组集成仓库（`/Volumes/Lenovo/ACA_0.81.2/work/gemini_domain_remake_20261128/repo`）；独立子模组仓库（`ACA-mech`、`aca-domain67-standalone`、`aca-omnitrix-standalone`、`infinity-gauntlet-forge1201`）保持未改动。仅优化和补充 SFX（新增与重构音轨统一为 48 kHz 单声道 `.ogg`），未向模组加入语音或背景音乐。
- **CC0 / 公有领域素材溯源**：
  - `aca_fauna` 采用 Wikimedia Commons CC0/PD 分类动物与 Yellowstone NPS 野生动物实录、NOAA Fisheries 美国政府公有领域海洋生物录音（合计 64 条）及开源 CC0 音效库。
  - `academy`、`aca_omnitrix`、`acabiohum`、`acamech`、`aca_domain67`、`aca_infinity` 采用 SPDX CC0 音效包（`cc0-sounds`、`sfx-kit`）结合自研 Python DSP 管线（30 Hz 高通、活动区响度归一、早期反射/丝绒噪混响、低频下潜与编码后闭环削波检验）。
  - 署名与来源记录已更新至 `source/src/fauna/resources/META-INF/licenses/aca-fauna/{AUDIO_SOURCES.md,audio-sources.json}` 及 `source/integration/aca-{omnitrix,hum,mech,domain67,infinity}/NOTICE.md`。
- **各模块音效与代码交付**：
  - `academy`（主模组，`15M`，669 `.ogg` / 414 `sounds.json` 事件，`missing=0`）：重构全部 16 条 `canon/*.ogg`；对其余 32 条未锁定立体声/高爆音（含 `worldboss/*`、`vecmanip/*`、`em/*`、`g03/*` 等）完成单声道降混与消波；完整保留 29 条测试 SHA-256/Oracle 锁定经典原音字节及 1 条 2D UI `ability/deny.ogg`。
  - `aca_omnitrix`（`980K`，78 `.ogg` / 78 事件）：全量重构 48 kHz 单声道，`missing=0`、`clip>=0.96=0`、`max_pk=0.859`、`med_rms=-13.7dB`（低/中/高频中位能量 `20.3%/61.3%/4.0%`）。
  - `acabiohum`（`9.1M`，803 `.ogg` / 803 事件）：重构 229 条拟音、570 条战斗及 4 条 `space/*.ogg` 无缝循环（`space/capsule.ogg` `6.4%/93.2%/0.4%`），并在 `sounds.json` 增补 `[0.96, 1.00, 1.05]` 音高变体；`missing=0`、`clip>=0.96=0`、`max_pk=0.926`、`med_rms=-15.4dB`（`22.1%/45.8%/8.4%`）。
  - `aca_fauna`（`10M`，848 `.ogg` / 424 事件）：53 种生物 × 8 类事件 × 2 变体全部以真实 CC0/PD 生物实录与物理声学塑形重构；`missing=0`、`clip>=0.96=0`、`max_pk=0.895`、`med_rms=-15.2dB`（`1.4%/92.1%/0.5%`）。
  - `acamech`（`268K`，26 `.ogg` / 22 事件）：新增 `MechSounds.java` 并在 `MechMod.java` 注册 `DeferredRegister<SoundEvent>`，替换 `MechEntity.java`、`MechCrate.java`、`RangedCombat.java` 原版 `SoundEvents`；补齐 `sounds.json` 与中英字幕；`missing=0`、`clip>=0.96=0`、`max_pk=0.881`、`med_rms=-14.6dB`（`52.7%/36.1%/3.2%`）。
  - `aca_domain67`（`120K`，9 `.ogg` / 7 事件）：新增 `Domain67Sounds.java` 并在 `AcaDomain67.java` 注册，替换 `Domain67Manager.java`、`CursedLogEntity.java` 原版 `SoundEvents`；补齐 `sounds.json` 与中英字幕；`missing=0`、`clip>=0.96=0`、`max_pk=0.853`、`med_rms=-14.2dB`（`58.7%/25.9%/6.0%`）。
  - `aca_infinity`（`380K`，29 `.ogg` / 29 事件）：新增 `InfinitySounds.java` 并在 `AcaInfinity.java` 注册，替换 `InfinityGauntletItem.java`、`StoneItem.java`、`GauntletService.java`、`SanctuaryBeaconItem.java`、`ShipOrdnanceEntity.java`、`SanctuaryShipEntity.java`、`StoneAbilities.java`、`client/InfinityWheelScreen.java` 原版 `SoundEvents`；补齐 `sounds.json` 与中英字幕；`missing=0`、`clip>=0.96=0`、`max_pk=0.854`、`med_rms=-14.0dB`（`37.9%/41.9%/5.5%`）。
- **验证与构建结果**：
  - `qa/check-canon-sound-artifacts.py` 通过（`{"pass": true, "clips": 16, "failures": []}`）；7 个模块 `sounds.json` 缺漏引用为 0。
  - Gradle 离线回归与打包（`macroRulesTest`、`mineDetectDataTest`、`advancedMineRayDataTest`、`meltdownerLateCombatVisualTest`、`vectorCombatVisualTest`、`vectorFinalVisualTest`、`metalFormerVisualTest`、`terminalMediaTest`、`serverClassloadingTest`、`canonIntegrationDefaultTest`、`canonFormalReleaseGate`、`test`、`jarJar`、`assemble`、`domain67QaJar`、`mechQaJar`）全部通过（`BUILD SUCCESSFUL in 16s`，`67 actionable tasks`），主包 `source/build/libs/academy-generation-reborn-0.1.0-m41-highpower.0.81.5-city-a3.87-rc4.jar`（`352M`）。
  - NeoForge `runGameTestServer`（`academy` 命名空间）：全部 11 个模组无音效注册错误；387 项通过 366 项，21 项失败均与音效无关（涉及 `omnitrix` 模拟玩家空 Netty Channel NPE 或高能/经典数值兼容断言）。

## 2026-11-27 角色黑片与装备挂点修复

- 神裂腿旁的黑片来自刀鞘的透明采样。旧刀鞘有五个面完全落在透明区。修正版按素材的竖向条带映射刀鞘、刀刃、刀柄、阿斯卡隆和五和的枪尖。双方客户端均通过六个武器部件的 UV 不透明采样校验。
- 肩颈偏移随躯干转动，手持装备、技能道具和蓄力视觉共用 YSM 手掌挂点。施法时保留手臂原始长度，神裂的刀鞘随腰部挂点移动，食蜂的同一动作保留一只遥控器。
- 用最终整合 JAR 联机复拍神裂的收刀、蓄势和唯闪，核对美琴蓄力及命中、食蜂实际控制目标、亚雷斯塔倒悬，以及阿斯卡隆和五和的长枪。专服有包端和原外观端各完成 100 位角色的身份与贴图核验。
- 本地包为 `Ag-reborn-a3.87-rc4-story-ysm-renderfix.jar`，SHA-256 为 `ca43eca10d4091cf1ffff42e195d58912fd3b6039e02bf43848b893a0f3ef4c9`。

## 2026-11-27 整包运行卡顿实测

- 四轮真实单机测试含一轮原外观、两轮初版带模型包、一轮黑片修正版带模型包。空闲、城市往返与十名剧情角色实战累计 268.01 秒，超过 50 毫秒的长帧和长刻均为 0。
- 四轮均复现切换场景尖峰。初次进城服务端峰值 321.71–491.33 毫秒，返回主世界客户端峰值 113.78–134.14 毫秒。长帧采到客户端区块包处理和天空光重建，一次进城长刻采到服务端等待区块加载。

## 2026-11-27 六七餐厅 1.2.2

- 施法者的展开与收回提示共用一个槽位。正常广播、滚木与盒饭走已有演出，重复冷却提示按冷却时间合并。专服 GameTest 9/9，后台实机连续操作只记录展开与收回两个角落弹窗。[操作说明](source/integration/aca-domain67/README.md)

## 2026-11-27 ACA 故事组 v18.5.1 客户端外观

- 角色外观按客户端安装的模型资源与角色 ID 自动映射。已验证新版 ZIP 和旧版解压目录两种布局。资源就绪前使用该角色的原有模型。
- 三位候选在后台单机和本机专服双端复测通过。御坂美琴的超电磁炮、神裂火织的唯闪均在服务端造成实际扣血，亚雷斯塔按原有维生舱姿态倒悬。两端逐位核对同一个实体 UUID、剧情阶段和实际贴图。
- 扩展后用百人版 JAR 在专服逐个渲染全部 100 位角色。装模型端读取 100 套对应外貌，无包端读取 100 套原有模型。
## 2026-11-26 Titan Ecology V4.9 主体贴图复修

- ACA 本体已接入十种生物与八套阶段变体的主体贴图复修。修复 114 个 UV 重叠面，以及驰龙、猎犬和沼鲸的眼组被头壳遮挡的问题。[整合说明](source/integration/titan-ecology/README.md)
- `verifyTitanEcologyArtifact compileJava jar` 离线构建成功，严格 UV 校验 164/164。同一交付 JAR 在后台客户端完成 40 组同机位对照。整合包归档差分为内嵌生态 JAR，生态包内差分为 29 项模型及贴图资源。
- 本地整合包为 `Ag-reborn-a3.87-rc4-ecology-v49-body.jar`，SHA-256 为 `1d25db5d062d6cecb21cc18fedb4abda9f7c37467c16bf3896a785a4490c8eaf`。

## 2026-11-26 Titan Ecology V4.9 样板生物美术复修

- 本地接入六种样板及六套阶段变体的模型和贴图复修。ACA 包归档差分为内嵌的生态 JAR，生态包差分为 32 项模型或贴图资源。[集成说明](source/integration/titan-ecology/README.md)
- `verifyTitanEcologyArtifact compileJava jar` 离线构建成功。同一整合 JAR 在后台客户端拍摄 25 个场景，覆盖近景、侧面、远景简模、阶段形态和机械狼变形。候选 JAR `Ag-reborn-a3.87-rc4-ecology-v49-art.jar` 的 SHA-256 为 `c49dde0ae3959c17541131029134bc0353a8ca580fc8721067e1a24df0c88556`。

## 2026-11-26 Titan Ecology V4.9 本地接入

- 从上游同步通过 221 项 GameTest、164 项严格 UV 校验和两次干净构建的 V4.9 JAR。内嵌 JAR 的 SHA-256 为 `b990f1d961c05a458609db10aba1098c622049ad6e102aa60513fd25c8d0d1a4`。[集成说明](source/integration/titan-ecology/README.md)
- 离线运行 `verifyTitanEcologyArtifact compileJava` 成功。后台加载 V4.9，按游戏默认的开放兼容与霸体规则运行 `academy_real_attributes`，19/19 项通过，其中三项桥接覆盖巨兽归属、能力扣血和机械变形护甲。首轮默认旧测试兼容配置下有四项能力断言失败，切换为上述游戏规则后通过。

## 2026-11-26 a3.87-rc4 附属种群头部骨骼

- 修复 V4.8 客户端将头、颈和飞行倾角写回共享骨骼的问题。视线偏转只在绘制期间叠加，渲染结束恢复 GeckoLib 的关键帧姿态和标记。转向经过 ±180° 时按最短角差计算，简化模型与全模型使用同一朝向。
- 后台实机以原 rc3 和本地 rc4 对照六只实体。相同输入下，机械狼的累计偏航由约 −1,978° 恢复为稳定的 −30°，沼鲸由约 −1,584° 恢复为 −24°。双头暴君的主头、颈部及副头分别为 22.1°、11.9°、18.7°。机械狼跨角度边界时实测 −2°。同种两只、待机、攻击、飞行和机械变形均复测。
- 同一整合 JAR 通过 217 项生态专服测试。SHA-256 为 `578ded2c83ea0799eba43a94a09200b9ced7ea0c18ce64626cbd92605c602ec2`。

## 2026-11-26 a3.87-rc3 六七餐厅联测

- 基于 a3.87-rc2 纳入 ACA Domain 67 1.2.1。修复有食客时餐桌渲染崩溃。默认用左右方括号展开和广播，英文分号施放滚木，英文单引号施放盒饭。快捷键以背包携带扩音器为条件，并给手持枪械让位。
- 九项六七餐厅 GameTest 全部通过，同一整合 JAR 的 190 项原有回归和 rc2 技能专项均通过。LV1 被滚木击中时，盾从 6 归零、生命从 26 降到 22，移动向量保持原值。NeoForge 取消滚木伤害时，血量与位移保持原值。
- 常规渲染与 Iris Complementary Reimagined 均用真实客户端走完食客、广播、滚木、盒饭及复原。两轮各核对 25,452 个地表方块状态，箱内 64 颗钻石保留。Iris 沿用模块自带的兼容显示，跳过独立的全屏后处理。
- 本地候选包为 `Ag-reborn-a3.87-rc3.jar`，SHA-256 为 `36cebed2f697977f57d990e0ada5d796843a80ccd7cbe0efc159fe28c4a96d58`。原有七个内嵌依赖与 rc2 的包内字节一致。

## 2026-11-26 a3.87-rc2 技能条件与受控爆破联测

- `fix/a3.87-skills-p0-p2` 基于 rc1 完成离线构建。本地整合包 `Ag-reborn-a3.87-rc2.jar` 的 SHA-256 为 `20fbc38d1fcc5163d79121a78998190e52be35ceeb0fc0fa9a1c8fb329f27589`。
- 修复 `/academy dev` 后同一刻施法仍被过载拦截的问题。四项专项均通过，覆盖创造模式、跨模组目标与友军、空放及四个 LV5 伤害技能、地形落点与受控爆破。
- 同一候选包通过 186 项整合回归、294 项开放模式能力与液影回归、75 项严格模式液影回归，以及 217 项 Titan Ecology 回归。另跑的旧契约中，开放模式的 2 项及严格模式的 24 项失败均与 rc1 一致。Gradle 全量检查的 32 项历史失败也在 rc1 原样复现。

## 2026-11-25 a3.87-rc1 Titan Ecology V4.8 联测

- a3.86 源码已备份到 GitHub 的 `backup/a3.86-20261125` 分支，远端提交为 `e5409098781cdf255ebc0cdb962cf9f19dcbf6fc`。[备份](https://github.com/xkmlidoczy-del/Ag-reborn/tree/backup/a3.86-20261125)
- 本体嵌入 V4.8 原始交付 JAR，接入四条链的 ACA 巨兽标签与八只邻近巨兽。两种机械生物的变形护甲与独立版一致，外部修正仍可叠加。本地候选包 SHA-256 为 `e6d0a617da5b50d436a8fdb48a61907132680bad1863afb04309e6ce1a11d5d2`。
- 同一候选包通过 217 项生态专服测试和 179 项 ACA、无限手套及跨模组测试。早期构建有一次筑巢地板断言读到骨髓膜，最终全量通过。独立版和整合版各追加 8 次相同筑巢用例，均通过。
- 种子 42 中，三座主世界基地和一座下界基地均自然生成。四处保持加载并模拟观察者，连续推进 14,800 刻，寄生、血肉与菌群达到 S2，机械达到 S3。重启后再运行 400 刻，四个母巢 ID、阶段和 125 个实体居民的 UUID 均保留。
- a3.86 都市存档副本可在后台图形客户端打开。客户端读到 148 套模型、贴图和动画资源，四条链的代表生物在同一场景渲染，并记录了机械狼两种形态。另用独立图形客户端连接本机专服，核对四座自然母巢附近的居民物种与存档 UUID。
- 联机性能尚有问题。下界远距传送到主世界菌群基地，两轮到达采样的服务端 P99 分别达到 2,780.7 和 3,044.1 毫秒。复跑时该地站定后的 P99 为 28.4 毫秒，再次传送返回为 988.7 毫秒，随后站定为 18.2 毫秒。JFR 记录到玩家取脚下方块时同步等待区块，后台线程同时在生成地形。本版供本地联测。

## 2026-11-25 a3.86 无限手套模型

- 内置 ACA Infinity 0.5.6。新的左手骨架按佩戴手镜像。第一人称的拇指朝内，第三人称的腕口连着小臂、指尖朝下、宝石朝外。宽臂和细臂各自使用对应的腕部中心。
- 模型包含可活动的三节指甲片、关节铆钉、带内衬的喇叭形腕甲、六个独立镶座及切面宝石。手持、物品栏与展示框使用同一骨架和实际镶嵌数据。模型与贴图可从 `source/model-sources/infinity/gauntlet.py` 重建。
- 同一整合 JAR 通过三个 1920×1080 后台客户端场景。已检查左右手第一与第三人称、两种臂型、选石轮盘、空槽与镶石、背包、手持、展示框，以及通过 J 和 Z 实际触发的施法与响指。宽臂场景使用 Iris 与 Complementary Reimagined High。
- 本地整合包为 `Ag-reborn-a3.86.jar`，SHA-256 为 `edda14d2ee7bf1f0375a25d2c339514d3fcb569eb4918e030090b717807467b4`。

## 2026-11-25 a3.85 能力成长与战斗平衡

- 普通 LV1 至 LV5 的原生生命为 26、42、150、580、2,000，基础盾为 6、12、50、190、600。从 LV3 开始加快成长。a3.84 原生存档按各项余额的剩余比例迁移，重复读取和重载由版本标记去重。
- 常规重招的设计值约 200，少数重招接近 300。专服实测同一发超电磁炮对满状态 LV5 扣 294.272 基础盾，生命为 2,000。对满状态 LV1 则一发击倒。等离子炮碰撞和抵达同刻触发时合为一次爆炸，实扣 296.01。
- 正式整合 JAR 通过 176 项后台专服 GameTest 和 9 组规则回归。六个内嵌依赖与 a3.84 逐字节一致。SHA-256 为 `66a50663dcdc4ce0c7390df6f777b61f75b58777f0584e7dc998b766337a7114`。

## 2026-11-24 a3.84 战斗强化与属性 HUD

- 普通能力等级的基准技能强度为 8、14、24、38、54。满熟练电弧从 LV1 的 1.44 点增长到 LV5 的 9.72 点，经典技能还按解锁阶位计倍率。
- 霸体盾拦截推力、负面控制和装备封印。实测普通攻击扣 6 盾，空间宝石扣 20 盾，玩家未被击退、冻结或传送。
- 六石伤害进入原生交易。响指按 PvP、阵营和保护标签选取目标，分别提交实体移除和玩家死亡。已核对两种首领的真实扣血、查户口、心控、干扰和响指，以及持剑玩家的扣血、定身、死亡和重生。
- 默认属性 HUD 为半透明细条。F7 切换属性显示，Alt 展开，H 轮盘开着时收起 ACA 状态界面。1920×1080 原生客户端已截图核对。
- 同一交付 JAR 通过 43 项联装实测和 165 项专服 GameTest。内置 Infinity 0.5.5。校验值为 `eb3defcce86af4ed91cc2f4efbea175e59bb8e9b23470f5f9e3b2fedb3239bc1`。

## 2026-11-23 a3.83 鱼形计算者

- 以 a3.82-r1 的 `2e2e24195188` 为基线，向 ACA 本体注册 `academy:fish_computer`、右键菜单、创造栏和合成配方。保留演示版三张全身贴图。
- 用 a3.83 整合 JAR 打开独立演示存档。三台设备的上下半格、方块实体、各自立绘和库存物品均成功迁移。实测两格占位、顶部阻挡、右键菜单、投影切换、各半格生存破坏只掉落一个物品及重新放置换图。服务端加载配方并组装出一个新物品。
- 整合 JAR 通过既有的 165 项专服战斗回归，六个内嵌依赖与 a3.82-r1 的包内内容一致。

## 2026-11-23 a3.82 终端地图与战斗数值

- 基于 a3.81 正式源码 `728b8fb34d35`。普通 LV5 的原生最大生命为 100，基础盾为 50，基准技能强度为 24。X 表、X 天神、阿斯卡隆、巨兽、O5 与无限手套按各自的保护规则结算。
- 终端地图页与小地图共用 96 × 96 方块的地表缓存。属性 HUD 依次显示生命与护盾，Alt 展开各层余额。盾条标出 DNA 盾和实际霸体状态。
- 专用服战斗与六石批次通过 165 项，都市警备、O5 和巨兽批次通过 100 项。两名客户端已核对同一技能标识和靶子的实际生命。等级成长、盾池分摊、HUD 快照与原版心形兜底均有回归覆盖。
- 浮力救援在专服会将实际缓降的玩家误判为悬空。服务端现在记录受制动玩家的实际高度下降，静止、反向上升和过期的记录仍交给原版检查。修复后，施术者与旁观者均收到救援场以及后续两招的施法标识。
- 本机 16 GiB M6 按内存、CPU 与已预留的资源安排 Java 验收。两项轻量 Java 检查实测重叠 3.21 秒。专服和两客户端合计 3 个 JVM，采样合计驻留内存峰值 5,666 MiB。十二系 56 招已完成单机与专服施法标识核对。
- 4 GiB 堆、4 个 JVM 可见核心下，以同一组输入交叉测试新旧版本。五个 LV5 同屏的两轮 P99 从 13.196 和 13.068 毫秒降至 12.434 和 12.443 毫秒。同存档双客户端专服四巨兽同时施法，两轮原生最大刻为 27.860 和 8.984 毫秒。更早一批出现过 74.993 和 108.951 毫秒的集成服长刻，三批原始读数均随交付件保留。
- 旧档先读取上次保存的生命和有效上限。装备模式切换保留各层剩余比例。部分旧腕表未保存 DNA 盾余额，遇到缺失值时沿用旧版的初始化规则。

## 2026-11-21 a3.81 真实扣血、受控友军和宝石光影

- 实体和装备可通过 NeoForge 能力接口公开独立盾血、战斗阶段和限时封印。技能按实际扣盾、扣血、救援、死亡或移除统计。凋零斯拉的 75,000、外部改伤 30、取消 0 三组实扣均已复测。无救援时，2,000 万生命的凋零斯拉单击归零并在第 400 刻只记一次击杀。六石响指保留目标原有的虚空免疫。
- 心灵傀儡、心灵宝石和鬼影附身共用受控关系，跨刻弹体保留发射时的归属。双敌人点名和受控泰坦护主通过。破盾当击仍能抵抗击退，灾变焰魔抓取扣盾 13、破盾后的普通火球扣血 38。
- 在泰坦 Neo 的 15 种生物、21 个类型或变体上，从近侧身体表面招募、罚站和未元之刃命中均已核对。凋零斯拉在脚下及身体中段遭未元之刃各实扣 60 万。罚站和短距离近战均使用可见身体或部件的距离。
- 修复光影开启时缺失的宝石光束。原版及 Complementary Reimagined 下各有施术者、旁观者两台客户端实测。八项新增机制用例、174 项专服回归、11 项联装回归通过，后两批有重叠。单机真实永爱之刃仍能救援，装备封印的跨重启行为由支持接口的独立装备验证。
- 整合内置 Omnitrix 0.8.3 和 Infinity 0.5.4。正式 JAR 的 SHA-256 为 `5e3fcd955fbbdfe00636f160cc5721ff07f2fccb148a6998abd1879b9e7fcaea`。[第三方接入方式](source/docs/跨模组战斗接口.md)

## 2026-11-20 a3.80 X 表、模组生物控制与焰魔受击

- X 表持续变身，退形后可再次变身。默认英文逗号摘戴手套，单机实测完整六石手套回包、X 表存档重进和客户端 HUD。
- 心灵傀儡、心灵宝石与腕表附身已通过灾变及其他模组首领验证，补齐超大实体可见身体及分段判定。灾变 3.33 焰魔抓取 LV5 时实测扣盾 13，普通火球破盾后实体生命减少 38。
- 正式整合 JAR 通过 174 项专服回归和 11 项额外联装测试，两个专服批次包含重叠用例。内置 Omnitrix 0.8.2 和 Infinity 0.5.3。

## 2026-11-19 a3.78 终极演出与结算

- LV5 无生效结果时返还当次 CP，冷却最多 10 刻。强化提示依据服务端结算。
- 12 系 56 个 LV5 接入终极演出。162 项 GameTest、12 系 Iris 样本、本机双客户端旁观通过。
- 五个 LV5 同屏最长帧 39.17 ms，四巨兽施法最长服务刻 20.43 ms。[GitHub Release](https://github.com/xkmlidoczy-del/Ag-reborn/releases/tag/v0.81.5-city-a3.78)

## 2026-11-19 a3.77 全模组一体整合（Omnitrix 0.8.0 + Infinity 0.5.1）

- 在 a3.75 伤害破限基线上同步升级内置 **ACA Omnitrix 0.8.0**，并正式内置 **ACA Infinity 0.5.1**（无限手套、六颗无限原石、圣殿二号旗舰），由 `source/build.gradle` 一键编译打包为单一整合 JAR。
- 实装四层通用模组 AI 强制接管（兼容原版 Goal、Brain 行为树、灾变 Boss 与自定义模组实体控制及傀儡代打）、空间残影嘲讽反炸与潜行强制换位、现实弹幕化蝶回血与削攻缩体、时停弹幕冻结反拍及灵魂逃跑/禁碰撞机制。
- 腕表与手套同步升级 U1 准星发丝微弧无遮挡 HUD、无黑框全息选角/选石界面，以及 V1 三色阶 LUT、双相位流场、Voronoi 镜面碎裂与三维多股曲线能量鞭特效；全套键位完成上下文隔离，零按键冲突。
- 通过独立源码构建、`coreTest`、`dataTest`、`macroRulesTest`、`serverClassloadingTest` 及专服 GameTest 回归校验。

## 2026-11-19 a3.75 源码备份

- 纳入 a3.73 真实属性和统一盾池、都市地图与 HUD、a3.74 Fauna 刷新及 a3.75 破限。
- 79 项回归、4 项正式包混装专项和本机专服双客户端验证通过。五个 LV5 同屏和四巨兽并发仍有偶发长帧或长刻，a3.74 同场景也复现。

## 2026-11-18 a3.72 发布记录

更新日期 2026-11-18

- a3.72 将 X 天神贴图、骨骼和定格后处理移到客户端资源加载阶段。LV5 预载共享及进攻特效贴图，复用渲染类型缓存。巨兽骨骼与技能动画在 NeoForge 模组加载阶段解析。
- Apple M6 单机 1080p 相同场景冷启动复测，a3.71 → a3.72 最长帧分别为 X 天神应急变身 110.50 → 21.10 ms，定格 55.05 → 9.86 ms，五个 LV5 同屏 70.05 → 45.23 ms。四巨兽同时施法最长服务刻由 69.24 降到 14.82 ms。a3.72 数据取两轮较高值。
- 实测覆盖本机原版渲染。资源重载、圣剑贴图恢复、71 项巨兽 GameTest 和三组规则测试均通过。

## 2026-11-18 的 a3.71 整合记录


更新日期 2026-11-18

- a3.71 基于 a3.70 内置 ACA Omnitrix 0.7.0，包含三表、阿斯卡隆及原有机甲、动物、人物模块与 GeckoLib 4.7。沿用腕位数据与协议 8。保留 ACA 的 `V`，圣剑覆甲用 `M`，持表和持剑时鼠标优先控制装备。[安装与操作](source/integration/aca-omnitrix/README.md)
- 整合 JAR 实测 32 种外观、21 组主动技能、11 种畸变攻击及 0.3.0 腕位读取。单人及本机专服飞行达 9×，松键首刻和 20 刻位移均为 0。本机双客户端通过公告板换图、变身与场景时点同步、Carnitrix 接管重连和死亡掉落。
- 主模组 71 项巨兽 GameTest、三组规则测试及旧档十二巨兽读取通过。四只静态巨兽短样本的帧间隔 P95 为 13.64 ms。跨机延迟、第三方光影和长时间多人仍待专项验证。

## 2026-11-17 的 a3.68 整合记录


更新日期 2026-11-17

- `0.81.5-city-a3.68` 内置 ACA bio HUM 0.9.1 和原有的动物、机甲模块。创造物品栏独立分类收录 100 枚人物刷怪蛋。
- 无窗之楼仅自动生成一名亚雷斯塔。a3.68 本地最终包通过新存档、a3.67 旧城副本、重启、移除后无补刷、原生刷怪蛋和专服启动实测。测试涵盖整合入口和默认生成。
- 保留独立人物模块的权利声明及运行资源。公开源码与构建范围见 [来源与清理说明](SOURCE_PROVENANCE.md)。

## 2026-11-17 的 a3.67 整合记录

更新日期 2026-11-17

- `0.81.5-city-a3.67` 内置 ACA Fauna 0.1.17 R18、ACA Mech 0.4.5 和一份 GeckoLib 4.7。
- 本地最终包通过 180 项专服测试。客户端实测旧独立 Fauna 存档迁移、幼体成长，以及主世界与两张学园都市地图的生成规则。长期自然分布、音效听感与公网联机尚待验证。
- 保留 a3.66 的战斗、光影及电梯修复。公开快照的整理范围见 [来源与清理说明](SOURCE_PROVENANCE.md)。

## 2026-11-14 的验证记录

更新日期 2026-11-14

- 当前公开源码为 `0.81.5-city-a3.63-mech.1`，在 a3.63 的新城内装、真实电梯及 a3.62 技能修复基础上内置三台可驾驶机甲。
- a3.63 本地版的 69 项内装专项通过。相关原生测试共 143 项，142 项通过，1 项 D15 屋顶断言在原 R5 已复现。真实双客户端验证同乘、重连与旁观，另完成 10 名 NPC 和 5 部电梯的短时负载测试。
- 本次公开源码通过独立构建与产物比对。贴图的非画面元数据清理见 [来源与清理说明](SOURCE_PROVENANCE.md)。
- a3.63 的长期运行和高延迟联机仍待验证。

# 2026-11-14 · a3.63-mech.1 Beta

内置 ACA Mech 0.4.3 三台可驾驶机甲，保留原 `acamech` 存档 ID，加入机甲与现有枪械共用 G 键的驾驶隔离。最终包的单客户端／内置服务器检查覆盖三机部署、配方、驾驶、近远程、掩体与维护；0.4.2 机甲测试存档副本读取通过。开发测试服在严格模式下机甲契约与既有伤害保护共 28 项通过，coreTest、dataTest、macroRulesTest 通过。未重跑完整历史检查；旧都市存档、真实远程多人、长期运行及所有能力与机甲的交互尚未逐项复测。
