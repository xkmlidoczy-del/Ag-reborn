# 来源

本地同人模组。Ben 10、Omnitrix、角色与系列设定来自 Cartoon Network Studios 和 Man of Action。基础表参考 2005 年初代动画，X 天神参考《The Forge of Creation》。Carnitrix 及其畸变设计参考 Canibal (@canibal099 / @canibaloso77) 的同人设定。

0.4.0 使用内置 ImageGen 制作六套转面参考与八格材质底稿。转面用于核对造型，材质灰阶细节经过取样、重配色、UV 烘焙和透明度处理后进入游戏图集。原始底稿与提示词位于源码的 `art/imagegen-0.4.0/`。

0.3.0 的 22 套角色网格与图集由本工程制作，外形沿用 v2 转面方案。参考库 `art/open_source_models/` 收录 Yusuf Ismail 的 Ben 10 Mod 几何、贴图和发光遮罩。0.2.0 曾将其十种经典形态的部分贴图重烘焙到游戏 UV。上游固定提交为 `a34f7d54b6aeffc6c48bfdf501ae1f7c5c46815d`，正式 JAR 附带参考库的许可证。[BSD 3-Clause 许可证](licenses/Ben-10-Mod-BSD-3-Clause.txt) · [上游 LICENSE](https://github.com/RealYusufIsmail-Mc-Mods/Ben-10-Mod/blob/a34f7d54b6aeffc6c48bfdf501ae1f7c5c46815d/LICENSE.txt)

0.4.3 音效管线 `tools/build_sounds.py` 基于两套开源 CC0-1.0 音效库混音制作（48 kHz 单声道 Ogg Vorbis）：[SFX Kit by Wyzowl](https://github.com/wyzowl/sfx-kit)（[CC0 许可证](licenses/Wyzowl-SFX-Kit-CC0.txt)）与 [plinkfx](https://github.com/maximilianfeix/plinkfx)（[CC0 音效许可证](licenses/Plinkfx-CC0-Sounds.txt)）；2026-12 进一步叠加 [CC0-Public-Domain-Sounds](https://github.com/lavenderdotpet/CC0-Public-Domain-Sounds)（CC0-1.0）瞬态与动态均衡处理并统一锁定至 `-1.4 dBFS` 峰值上限。

- https://www.youtube.com/watch?v=JlqkvF5GudE
- https://dwaynemcduffie.com/wp-content/uploads/2024/07/WEBSITE-B10UA-ep116-The-Forge-of-Creation-SCRIPT-AS-RECORDED.pdf
- https://twitter.com/canibaloso77/status/2119165093221159265
- https://twitter.com/canibaloso77/status/2121372628380250584
