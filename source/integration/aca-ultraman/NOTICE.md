# NOTICE

ACA Ultraman 1.7.0（V20.0 M3）源码与资产来自独立仓 https://github.com/xkmlidoczy-del/ACA-Ultraman （commit b4ed945，2026-12-21 合并 12-20 纯净音效分支）。上游 `META-INF/neoforge.mods.toml` 声明 `license="MIT"`。

嵌入时做了以下调整：资源无损瘦身（251 张 PNG 无损重编码、78 份 geo JSON 压缩空白、删除未被引用的 `beam_helix.png`）、删除 `data/aca_ultraman/recipe/`、不包含 QA 专用 `UltraAudioLoopbackMixin` 及其 mixin 配置项、创造栏注册按 `academy` 是否加载进行门控。
