# Titan Ecology Expansion V4.9（内嵌 V6/V7 资产替换与手术精修版）

本目录保存基于 Titan Ecology Expansion V4.9 运行时（保留全部 `.class`、`data/`、`META-INF/`、`sounds/` 不变）并经 `source/scripts/replace_titan_ecology_assets.py`（联动 `source/scripts/patch_titan_ecology_v7.py` 内存级确定性补丁，不修改上游 `/Volumes/Lenovo/titan-ecology-v5/`）幂等替换入最新 V6.0/V7.0 生物模型、动画、贴图与五语种（`zh_cn`/`en_us`/`zh_tw`/`ja_jp`/`fr_fr`）语言包的整合包。模组 ID 为 `titanecology`，元数据版本为 `0.1.0`，许可证为 MIT。当前内嵌 JAR（`3,545,812` 字节 / `3.38 MiB`）的 SHA-256 为 `51dc9dbfdbfb528d5c6e078900a6b5a71ca4a8c895aac950d061f37d5fa4959e`（Round 5 仅 `zh_cn` 方块汉化版：`ab5d577852b4c3a23cc4247c459e795a08551a8c53b2dd63de5c4554daf17e66`；2027-01-02 手术精修无汉化版：`f0d88da9717402d2274d53cd09e258b7e398ed137a8e08e60713bb1818f52790`；上一轮未精修 V6/V7 替换版：`e757574be3972603aea6f10dd82b615facac824d7f9fe4994e8f30e9fc59de32`；原 V4.9 瘦身版基线：`aa2f488e665b995c01a3a22651ae79ea9649cfa3bf980bd4c8c2dc4ca617a040`）。

- **替换明细**：全量替换 `156` 个基础实体（`148` `te_*` + `4` `colony_*` + `4` `remnant_*`）及 `8` 个阶段变体（`te_calamity_gazen_angler`、`te_combiner_vanguard_wolf`、`te_heart_of_basalt_colossus`、`te_ribcage_amalgam` 的 `_s2`/`_s3`），共 `164` `.geo.json`、`156` `.animation.json`、`164` 基图 `.png`、`164` `*_glowmask.png`（由 V5 `*_glow.png` 1:1 映射）与 `2` 份合并 `lang/*.json`（保留旧 `building.titanecology.*` 键并并入新键）。
- **2027-01-02 手术精修补丁（`patch_titan_ecology_v7.py`，共修 `111` 物种 / `110` 项贴图与夜光升级）**：
  - **几何清浮块**：移除 V5 `WORM_CHAIN.py:_ensure_worm_cuffs` 产生的 `21` 个悬空/臃肿异常方块（覆盖 `11` 种蠕虫与蜗牛：`te_ossuary_lamprey`、`te_cinder_hagfish`、`te_deadwood_mimic_boa`、`te_nerve_hairworm`、`te_lantern_mycelium_slug`、`te_hollow_reed_snail`、`te_bark_grazer_snail`、`te_carapace_drill_whelk`、`te_coolant_siphon_snail`、`te_lichen_carpet_planarian`、`te_rift_fluke_leech`）；复检全部 `156` 物种世界包围盒悬空间隙 `>0.5` 清零（`0`）。
  - **贴图去漂白与立体 AO**：重调 `te_flak_barrage_tortoise`、`remnant_scrap`、`te_walking_cranium`、`te_marrow_bore_beetle`、`te_ossuary_lamprey`、`te_drowned_rib_leviathan`、`te_cinder_hagfish`、`te_capacitor_medusa_drone`、`te_hyper_bloater_gastgeber`、`te_verwa_root_snare`、`te_lantern_mycelium_slug` 及 `10` 种低对比度扁平合金/生物种的 UV 面斜角 AO 与高光棱线。
  - **夜间 `glowmask` 可读性**：`156` 基础种 `<0.15%` 由 `22` 降至 `0`，`<0.25%` 由 `105` 降至 `13`，中位数由 `0.189%` 提至 `0.500%`（峰值 `0.977%`，壳体保持 `0%` 不泛白）。
  - **五语种本地化与旧键修复**：新增并纳入 `source/integration/titan-ecology/lang/{zh_tw,ja_jp,fr_fr}.json`（各 `477` 键，`errors=0`）；修复 `zh_cn` 的 `喰→食`、`锯尾蠼→锯尾蠼螋` 与 `en_us` 23 条裸 `snake_case` 实体/刷怪蛋名（全量 `5/5` 语种仅增 `26.9 KiB`）。
- **Batch TT 12 尊 30 格巨兽隔离说明**：`astral_moth`、`clockwork_rex`、`lava_rex` 等 12 尊巨兽位于本体 `source/src/main/resources/assets/academy/`，其 `TitanBoneRig.java` 与 `TitanEntity.java` 硬绑定旧骨骼名（与 V5 仅 2–3 根同名）及 `attack_a`/`hit`/`skill`/`walk` 动画名，直接替换将触发服务端碰撞骨骼异常，故保持本体原有资产不替换。

V4.9 增加分基地的分段道路检查和断路停运，按世界写入预算推进建设，保护隔离信标覆盖区域。包内新增 48 套结构和 8 款方向构件，四种地网和四种墙材使用加权变体。六种样板生物使用新的裁切片模型与贴图。

美术复修覆盖六种样板及六套阶段变体。翼膜、筋膜、背棘和散热片各自接入翼架、骨肋、背甲与背包铰链，配色取自相邻材质。编辑工程的模型和内嵌贴图与游戏资源同步。

主体贴图复修覆盖十种生物和八套 S2／S3 阶段造型。材质沿模型的头、背、腹、四肢与装甲绘制。阶段模型的 114 个共用 UV 面采用各自的图集位置。断腱驰龙、噬骸嵌合猎犬和灾厄凝袭沼鲸的眼组已移至头壳表面。

V4.9 上游源码已包含 rc4 的头部骨骼修复，在每次绘制结束时恢复头颈和身体的动画姿态。原 a3.87-rc4 发布包内嵌的 V4.8 修订哈希为 `9782f16cf9f43c3a7176febe111293c00097d4b835ab45ccb44161fa097ab8b0`。[V4.8 渲染修复补丁](head-rotation.patch)

在 `source/` 目录使用 Java 21 运行 `./gradlew jar`。Gradle 从本目录解析该依赖，校验所用版本的文件后将其嵌入 ACA 整合 JAR。客户端和服务端都使用同一份整合包，NeoForge 负责加载内部模组和 GeckoLib。

整合层在 `data/titanecology/tags/entity_type/` 合并四条生态链的 ACA 巨兽注册名。寄生链识别 `academy:ossuary_dragon`，血肉链识别 `academy:lava_rex`，菌群链识别 `academy:grove_titan`，机械链识别 `academy:clockwork_rex`。其余八只 ACA 巨兽加入 `neighbor_titans`。

ACA 将原版护甲属性上限提高到了 100。机械形态的自身护甲加成按 V4.8 原有的 30 点上限换算，外部装备和效果继续按 ACA 的原生属性规则叠加。
