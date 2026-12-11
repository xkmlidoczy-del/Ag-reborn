#!/Volumes/Lenovo/ACA_0.81.2/.venv/bin/python
"""
Generate Stage 2 Companion Crop System assets & data for AcademyCraft 1.21.1:
- Crisp 16x16 modern pixel-art sprites (hue-shifted palettes + clean outlines)
- Crop 4-stage block textures, fruit leaves 3-stage textures, saplings, planter faces
- Seeds, produce, fruits item sprites
- Blockstates, models (including cutout/cutout_mipped + tall cross for corn/rice)
- Loot tables, recipe, NeoForge c: & minecraft: tags
- Data-driven worldgen (configured_feature, placed_feature, biome_modifier)
- zh_cn.json & en_us.json updates
- Visual contact sheet at /Volumes/Lenovo/tmp/agri_v1_textures_sheet.png
"""
from __future__ import annotations

import json
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path("/Volumes/Lenovo/ACA_0.81.2/work/gemini_domain_remake_20261128/repo")
RES = ROOT / "source/src/main/resources"
ASSETS = RES / "assets/academy"
DATA_ACADEMY = RES / "data/academy"
DATA_C = RES / "data/c"
DATA_MC = RES / "data/minecraft"

TEX_BLOCK = ASSETS / "textures/block"
TEX_ITEM = ASSETS / "textures/item"
BLOCKSTATES = ASSETS / "blockstates"
MOD_BLOCK = ASSETS / "models/block"
MOD_ITEM = ASSETS / "models/item"
LANG_DIR = ASSETS / "lang"

LOOT_BLOCKS = DATA_ACADEMY / "loot_table/blocks"
RECIPES = DATA_ACADEMY / "recipe"
CFG_FEAT = DATA_ACADEMY / "worldgen/configured_feature"
PLC_FEAT = DATA_ACADEMY / "worldgen/placed_feature"
BIOME_MOD = DATA_ACADEMY / "neoforge/biome_modifier"

for d in (
    TEX_BLOCK, TEX_ITEM, BLOCKSTATES, MOD_BLOCK, MOD_ITEM,
    LOOT_BLOCKS, RECIPES, CFG_FEAT, PLC_FEAT, BIOME_MOD,
    DATA_C / "tags/item/foods", DATA_C / "tags/item/crops",
    DATA_MC / "tags/block", DATA_MC / "tags/item",
):
    d.mkdir(parents=True, exist_ok=True)

# ---------------------------------------------------------------------------
# Color helpers
# ---------------------------------------------------------------------------
TRANSPARENT = (0, 0, 0, 0)

def hex_rgba(h: str, a: int = 255) -> tuple[int, int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)

def draw_grid(rows: list[str], pal: dict[str, tuple[int, int, int, int]]) -> Image.Image:
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), f"Bad 16x16 grid: {[len(r) for r in rows]}"
    img = Image.new("RGBA", (16, 16), TRANSPARENT)
    px = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in (".", " "):
                continue
            px[x, y] = pal[ch]
    return img

def outline_sprite(img: Image.Image, outline_col: tuple[int, int, int, int]) -> Image.Image:
    """Add 4-neighbor dark outline only if pixel is transparent and adjacent to opaque."""
    out = img.copy()
    src = img.load()
    dst = out.load()
    for y in range(16):
        for x in range(16):
            if src[x, y][3] != 0:
                continue
            for dx, dy in ((1,0), (-1,0), (0,1), (0,-1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < 16 and 0 <= ny < 16 and src[nx, ny][3] > 0:
                    dst[x, y] = outline_col
                    break
    return out

def auto_outline(img: Image.Image, dark_factor: float = 0.36) -> Image.Image:
    """Per-pixel darkened hue-preserving outline."""
    out = img.copy()
    src = img.load()
    dst = out.load()
    for y in range(16):
        for x in range(16):
            if src[x, y][3] != 0:
                continue
            nbrs = []
            for dx, dy in ((1,0), (-1,0), (0,1), (0,-1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < 16 and 0 <= ny < 16 and src[nx, ny][3] > 0:
                    nbrs.append(src[nx, ny])
            if nbrs:
                r = sum(c[0] for c in nbrs) // len(nbrs)
                g = sum(c[1] for c in nbrs) // len(nbrs)
                b = sum(c[2] for c in nbrs) // len(nbrs)
                dst[x, y] = (max(12, int(r * dark_factor)), max(12, int(g * dark_factor * 0.96)), max(14, int(b * dark_factor * 1.05)), 255)
    return out

def save_tex(path: Path, img: Image.Image) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, format="PNG")

def write_json(path: Path, obj: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

# Shared modern lush greens (hue-shifted: highlight yellow-green -> shadow cool-teal)
G = {
    "H": hex_rgba("#b7e868"),  # sunlit leaf tip
    "L": hex_rgba("#76c442"),  # fresh leaf mid-light
    "M": hex_rgba("#46993b"),  # standard foliage
    "D": hex_rgba("#296635"),  # shadow foliage
    "S": hex_rgba("#1b452c"),  # deep stem shadow
    "T": hex_rgba("#6c4b2f"),  # woody stem
    "t": hex_rgba("#996d43"),  # light stem
    "K": hex_rgba("#1e291d"),  # dark outline
}

# ---------------------------------------------------------------------------
# 1. Item Sprites (Produce, Fruits, Seeds)
# ---------------------------------------------------------------------------
ITEM_SPRITES: dict[str, Image.Image] = {}

# Produce & Fruits (pixel art grids, inner pixels only -> auto_outline wraps cleanly)
P_PRODUCE = {
    "rice_panicle": (
        [
            "................",
            "........HH......",
            ".......HLLH.....",
            "......HLGGH.....",
            ".....HLLGGM.....",
            "....HLLGGMM.....",
            "...HLGGMMGG.....",
            "...LGGMMGGM.....",
            "....GMMGGMM.....",
            "....MMGGMMS.....",
            ".....MGGMS......",
            "......MMS.......",
            "......MS........",
            ".....MS.........",
            "....MS..........",
            "................",
        ],
        {
            "H": hex_rgba("#fff09c"), "L": hex_rgba("#f0cf5b"),
            "G": hex_rgba("#d9a938"), "M": hex_rgba("#b27d24"),
            "S": hex_rgba("#528534"),
        },
    ),
    "soybean": (
        [
            "................",
            ".........HHH....",
            "........HLLLM...",
            ".......HLGLLLM..",
            "......HLGLLGLLM.",
            ".....HLLGLLGLLD.",
            "....HLLGLLGGLLD.",
            "...HLLGLLGLLDD..",
            "...LLGLLGLLDD...",
            "....DDLLDD......",
            ".....MMMM.......",
            "...HLLGGLLD.....",
            "..HLLGLLGGD.....",
            "...DDLLDDD......",
            "................",
            "................",
        ],
        {
            "H": hex_rgba("#c9ec78"), "L": hex_rgba("#8ed04a"),
            "G": hex_rgba("#d7e88d"), "M": hex_rgba("#56a139"),
            "D": hex_rgba("#357330"),
        },
    ),
    "corn": (
        [
            "................",
            ".......HHH......",
            "......HYYGH.....",
            ".....HYGGYH.....",
            ".....YGGYYG.....",
            ".....YYGGYY.....",
            "....LYYGGYYM....",
            "...LLYYGGYYMM...",
            "...LLYYGGYYMM...",
            "...MLLYGGYMMM...",
            "...MMLLYYMMMM...",
            "....MMMDDMMM....",
            ".....MMMMDD.....",
            "......DDDD......",
            "................",
            "................",
        ],
        {
            "H": hex_rgba("#fff49e"), "Y": hex_rgba("#ffd13b"),
            "G": hex_rgba("#eba31e"), "L": hex_rgba("#89d14b"),
            "M": hex_rgba("#4fa339"), "D": hex_rgba("#2b6b33"),
        },
    ),
    "tomato": (
        [
            "................",
            ".......GG.......",
            ".....GGGGGG.....",
            "....GGRRRRGG....",
            "...HRRRRRRRRM...",
            "..HHRRRRRRRRMM..",
            "..HRRRRRRRRRRM..",
            "..RRRRRRRRRRMM..",
            "..RRRRRRRRRRMD..",
            "...RRRRRRRRMMD..",
            "...RRRRRRRMMDD..",
            "....MRRRRMMDD...",
            ".....DDDDDDD....",
            "................",
            "................",
            "................",
        ],
        {
            "G": hex_rgba("#52ab3a"), "H": hex_rgba("#ff9885"),
            "R": hex_rgba("#e83828"), "M": hex_rgba("#b81f1c"),
            "D": hex_rgba("#7a141c"),
        },
    ),
    "scallion": (
        [
            "................",
            "...........HH...",
            "..........HLL...",
            ".........HLLM...",
            "........HLLMD...",
            ".......HLLMD....",
            "......HLLMD.....",
            ".....LLLLD......",
            "....WWWWL.......",
            "...WWWCWW.......",
            "...WWCCW........",
            "..WWWCC.........",
            "..WWWW..........",
            "...WW...........",
            "................",
            "................",
        ],
        {
            "H": hex_rgba("#b0eb63"), "L": hex_rgba("#6ec240"),
            "M": hex_rgba("#429438"), "D": hex_rgba("#296634"),
            "W": hex_rgba("#f5f7ef"), "C": hex_rgba("#c8d6bd"),
        },
    ),
    "buckwheat": (
        [
            "................",
            "......HH........",
            ".....HBBH...HH..",
            "....HBDDH..HBBH.",
            ".....DDD..HBDDH.",
            "..HH......DDDD..",
            ".HBBH...HH......",
            ".HBDDH.HBBH.....",
            "..DDD..HBDDH....",
            "....MM..DDD.....",
            ".....MMMM.......",
            "......MMM.......",
            ".......SS.......",
            ".......S........",
            "................",
            "................",
        ],
        {
            "H": hex_rgba("#f2cf9b"), "B": hex_rgba("#c78b56"),
            "D": hex_rgba("#7d4e34"), "M": hex_rgba("#6aa842"),
            "S": hex_rgba("#447a32"),
        },
    ),
    "purple_sweet_potato": (
        [
            "................",
            ".........HHH....",
            ".......HHPPPM...",
            "......HPPPPPPM..",
            ".....HPPPPPPPPM.",
            "....HPPPPPPPPPD.",
            "...HPPPPPPPPMD..",
            "..HPPPPPPPPMD...",
            "..PPPPPPPPMD....",
            "...PPYYYPDD.....",
            "....YGGYDD......",
            ".....DDDD.......",
            "................",
            "................",
            "................",
            "................",
        ],
        {
            "H": hex_rgba("#ca7be3"), "P": hex_rgba("#993eb8"),
            "M": hex_rgba("#6c248c"), "D": hex_rgba("#481663"),
            "Y": hex_rgba("#ffe49e"), "G": hex_rgba("#f2c166"),
        },
    ),
    "chickpea": (
        [
            "................",
            "................",
            ".....HHH..HHH...",
            "....HCCCHHCCCH..",
            "....CCCCMCCCCM..",
            "...HHHHCMCCMD...",
            "..HCCCCHHDDD....",
            "..CCCCCHCCCH....",
            "...CCMDCCCCM....",
            "....DD..CCMD....",
            "........DDD.....",
            "......GGG.......",
            "................",
            "................",
            "................",
            "................",
        ],
        {
            "H": hex_rgba("#ffe7b3"), "C": hex_rgba("#e5be79"),
            "M": hex_rgba("#c4934d"), "D": hex_rgba("#8a5d2e"),
            "G": hex_rgba("#6bb043"),
        },
    ),
    "strawberry": (
        [
            "................",
            "......GGGG......",
            ".....GGGGGG.....",
            "....GGRRRRGG....",
            "...HRRYRRYRRR...",
            "..HRRRRRRRRRRM..",
            "..RRYRRRYRRRRM..",
            "..RRRRRRRRRRMM..",
            "...RRYRRRYRMM...",
            "...RRRRRRRRMM...",
            "....RRYRRRMD....",
            ".....RRRRDD.....",
            "......DDDD......",
            "................",
            "................",
            "................",
        ],
        {
            "G": hex_rgba("#52b342"), "H": hex_rgba("#ff9199"),
            "R": hex_rgba("#eb2d44"), "Y": hex_rgba("#ffe385"),
            "M": hex_rgba("#b81637"), "D": hex_rgba("#7a0d2b"),
        },
    ),
    "tea_leaf": (
        [
            "................",
            ".........HHH....",
            "........HLLLM...",
            "...HHH.HLLMMMD..",
            "..HLLLMLLMMMMD..",
            "..LLLLHLLMMMD...",
            "...MMLLMMDDD....",
            "....MMDD........",
            ".....SS.........",
            ".....S..........",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
        ],
        {
            "H": hex_rgba("#bcf073"), "L": hex_rgba("#70c443"),
            "M": hex_rgba("#3e8f38"), "D": hex_rgba("#245e31"),
            "S": hex_rgba("#574027"),
        },
    ),
    "coffee_bean": (
        [
            "................",
            "................",
            ".....HHH..HHH...",
            "....HBBBHBBBHM..",
            "...HBBKBBBKBBD..",
            "...BBKBBBKBBD...",
            "...HBBKBBBKBBD..",
            "....HBBBHBBBMD..",
            ".....DDDDDDDD...",
            "......HHHH......",
            ".....HBBBBM.....",
            ".....BBKBBD.....",
            "......DDDD......",
            "................",
            "................",
            "................",
        ],
        {
            "H": hex_rgba("#b8754b"), "B": hex_rgba("#7d462b"),
            "M": hex_rgba("#592e1c"), "D": hex_rgba("#3b1c12"),
            "K": hex_rgba("#24100a"),
        },
    ),
    "ginger": (
        [
            "................",
            ".......HHH......",
            "......HYYYM.....",
            "...HH.HYYYMD....",
            "..HYYHHYYMMD....",
            "..HYYYYYYMDHHH..",
            "...MYYYYYYYYYM..",
            "....MYYYYYYYMD..",
            "....HYYYYMMDD...",
            "...HYYYMM.......",
            "...MMMDD........",
            "................",
            "................",
            "................",
            "................",
            "................",
        ],
        {
            "H": hex_rgba("#ffe59e"), "Y": hex_rgba("#e5b55c"),
            "M": hex_rgba("#c28836"), "D": hex_rgba("#875722"),
        },
    ),
    "yuzu": (
        [
            "................",
            ".......GG.......",
            "......GGGG......",
            ".....HYYYYY.....",
            "...HHYYYYYYYM...",
            "..HYYYYYYYYYYM..",
            "..HYYYYYYYYYYM..",
            "..YYYYYYYYYYMD..",
            "..YYYYYYYYYYMD..",
            "...YYYYYYYYMDD..",
            "....MMMMMMMDD...",
            ".....DDDDDDD....",
            "................",
            "................",
            "................",
            "................",
        ],
        {
            "G": hex_rgba("#56ad3b"), "H": hex_rgba("#fff699"),
            "Y": hex_rgba("#f7d643"), "M": hex_rgba("#d9a321"),
            "D": hex_rgba("#a66e14"),
        },
    ),
    "orange": (
        [
            "................",
            ".......GG.......",
            "......GGGG......",
            "....HHOOOOO.....",
            "...HOOOOOOOOM...",
            "..HOOOOOOOOOOM..",
            "..HOOOOOOOOOOM..",
            "..OOOOOOOOOOMD..",
            "..OOOOOOOOOOMD..",
            "...OOOOOOOOMDD..",
            "....MMMMMMMDD...",
            ".....DDDDDDD....",
            "................",
            "................",
            "................",
            "................",
        ],
        {
            "G": hex_rgba("#4fa839"), "H": hex_rgba("#ffd280"),
            "O": hex_rgba("#ff8c1a"), "M": hex_rgba("#d95b0d"),
            "D": hex_rgba("#99360c"),
        },
    ),
    "lemon": (
        [
            "................",
            "................",
            "........GG......",
            ".....HHYYYY.....",
            "...HHYYYYYYYM...",
            "..HYYYYYYYYYYM..",
            "..YYYYYYYYYYYMD.",
            "...YYYYYYYYYYMD.",
            "....MYYYYYYMMDD.",
            ".....MMMMMMMDD..",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
        ],
        {
            "G": hex_rgba("#5bbd42"), "H": hex_rgba("#ffffb5"),
            "Y": hex_rgba("#ffea38"), "M": hex_rgba("#d9b516"),
            "D": hex_rgba("#9c7b11"),
        },
    ),
    "osmanthus_blossom": (
        [
            "................",
            "....HH....HH....",
            "...HYYH..HYYH...",
            "....HYOYYOYH....",
            ".....OYYYYO.....",
            "...HYOYOOYOYH...",
            "..HYYHOYYOHYYH..",
            "...HH..GG..HH...",
            "......GGGG......",
            ".......GG.......",
            "...HH..S...HH...",
            "..HYYH.S..HYYH..",
            "...HH......HH...",
            "................",
            "................",
            "................",
        ],
        {
            "H": hex_rgba("#fff9c7"), "Y": hex_rgba("#ffd94a"),
            "O": hex_rgba("#eba11c"), "G": hex_rgba("#529e3b"),
            "S": hex_rgba("#6e532b"),
        },
    ),
    "plum": (
        [
            "................",
            ".......GG.......",
            "......GGGG......",
            ".....HLLLLL.....",
            "...HHLLLLLLLM...",
            "..HLLLLLLLLLLM..",
            "..HLLLLLLLLLLM..",
            "..LLLLLLLLLLMD..",
            "...LLLLLLLLMMD..",
            "....MMMMMMMDD...",
            ".....DDDDDDD....",
            "................",
            "................",
            "................",
            "................",
            "................",
        ],
        {
            "G": hex_rgba("#4f8732"), "H": hex_rgba("#d9f78b"),
            "L": hex_rgba("#8bd94a"), "M": hex_rgba("#4fa839"),
            "D": hex_rgba("#2d7033"),
        },
    ),
}

for name, (rows, pal) in P_PRODUCE.items():
    ITEM_SPRITES[name] = auto_outline(draw_grid(rows, pal))

# Seed packets/grains (clean, readable 16x16 pixel seed designs)
SEED_COLORS = {
    "rice_seeds":        ("#fff2a8", "#e3ba4b", "#9e7523", "grain"),
    "soybean_seeds":     ("#f5ebb0", "#d4bf63", "#8c772d", "round"),
    "corn_seeds":        ("#fff085", "#ffb924", "#bd7511", "kernel"),
    "tomato_seeds":      ("#fff6d1", "#e6cc8a", "#9c7c46", "drop"),
    "scallion_seeds":    ("#a3b0b8", "#505966", "#282e3b", "drop"),
    "buckwheat_seeds":   ("#f0cf9c", "#b57b4a", "#6e4226", "tri"),
    "chickpea_seeds":    ("#ffe9bc", "#deb368", "#94682b", "round"),
    "strawberry_seeds":  ("#ffe9ad", "#e6a34c", "#9c5624", "drop"),
    "tea_seeds":         ("#c78a5b", "#854a2a", "#4f2616", "round"),
    "coffee_seeds":      ("#f0c99e", "#a86c3e", "#593018", "bean"),
}

SEED_SHAPES = {
    "grain": [
        "................",
        ".........HH.....",
        "........HML.....",
        "....HH..MLL.....",
        "...HML..LLD.....",
        "...MLL..........",
        "...LLD....HH....",
        ".........HML....",
        ".....HH..MLL....",
        "....HML..LLD....",
        "....MLL.........",
        "....LLD.........",
        "................",
        "................",
        "................",
        "................",
    ],
    "round": [
        "................",
        "................",
        ".....HH.........",
        "....HMML..HH....",
        "....MLLD.HMML...",
        ".....DD..MLLD...",
        "...HH.....DD....",
        "..HMML..HH......",
        "..MLLD.HMML.....",
        "...DD..MLLD.....",
        "........DD......",
        "................",
        "................",
        "................",
        "................",
        "................",
    ],
    "kernel": [
        "................",
        "................",
        ".....HH.........",
        "....HMML..HH....",
        "....MLLL.HMML...",
        "....LLDD.MLLL...",
        "...HH....LLDD...",
        "..HMML..HH......",
        "..MLLL.HMML.....",
        "..LLDD.MLLL.....",
        ".......LLDD.....",
        "................",
        "................",
        "................",
        "................",
        "................",
    ],
    "drop": [
        "................",
        "........H.......",
        ".......HML......",
        ".......MLL......",
        "....H..LLD......",
        "...HML.....H....",
        "...MLL....HML...",
        "...LLD....MLL...",
        ".....H....LLD...",
        "....HML.........",
        "....MLL.........",
        "....LLD.........",
        "................",
        "................",
        "................",
        "................",
    ],
    "tri": [
        "................",
        "......H.........",
        ".....HML..H.....",
        "....HMLLLHML....",
        "....LLLLDMLLD...",
        "..H..DDD........",
        ".HML....H.......",
        "HMLLL..HML......",
        "LLLLD.HMLLL.....",
        ".DDD..LLLLD.....",
        ".......DDD......",
        "................",
        "................",
        "................",
        "................",
        "................",
    ],
    "bean": [
        "................",
        "................",
        "....HHH.........",
        "...HMLML........",
        "...MDLDL..HHH...",
        "....DDD..HMLML..",
        "...HHH...MDLDL..",
        "..HMLML...DDD...",
        "..MDLDL.........",
        "...DDD..........",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
    ],
}

for sid, (h_col, m_col, d_col, shape_key) in SEED_COLORS.items():
    pal = {"H": hex_rgba(h_col), "M": hex_rgba(m_col), "L": hex_rgba(m_col), "D": hex_rgba(d_col)}
    ITEM_SPRITES[sid] = auto_outline(draw_grid(SEED_SHAPES[shape_key], pal))

for name, img in ITEM_SPRITES.items():
    save_tex(TEX_ITEM / f"{name}.png", img)

# ---------------------------------------------------------------------------
# 2. Crop Block Stage Textures (12 crops x 4 stages = 48 sprites)
# ---------------------------------------------------------------------------
BLOCK_SPRITES: dict[str, Image.Image] = {}

def make_stage0(tint_h="#b7e868", tint_m="#46993b") -> Image.Image:
    rows = [
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "....HH....HH....",
        "...HLLH..HLLH...",
        "....MM....MM....",
        "....DM....MD....",
        ".....D....D.....",
        ".....S....S.....",
    ]
    pal = dict(G)
    pal["H"] = hex_rgba(tint_h)
    pal["M"] = hex_rgba(tint_m)
    return auto_outline(draw_grid(rows, pal))

def make_stage1(tall: bool = False) -> Image.Image:
    if tall:
        rows = [
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            ".....H....H.....",
            "....HLM..MLH....",
            "....MM....MM....",
            "...HLM....MLH...",
            "...MM.H..H.MM...",
            "....MDM..MDM....",
            ".....DM..MD.....",
            ".....DS..SD.....",
            ".....DS..SD.....",
        ]
    else:
        rows = [
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "...HH......HH...",
            "..HLLH....HLLH..",
            "...MM..HH..MM...",
            "..HLM.HLLH.MLH..",
            "...DD..MM..DD...",
            ".....DDMMDDD....",
            "......SSSS......",
            ".....SS..SS.....",
        ]
    return auto_outline(draw_grid(rows, G))

def make_crop_stages(cid: str, accent_h: str, accent_m: str, mode: str) -> list[Image.Image]:
    s0 = make_stage0()
    s1 = make_stage1(tall=mode in ("tall", "paddy"))
    ah = hex_rgba(accent_h)
    am = hex_rgba(accent_m)
    fl = hex_rgba("#fff6cc")
    pal = dict(G)
    pal.update({"A": ah, "B": am, "W": fl})

    if mode == "paddy":
        s2 = auto_outline(draw_grid([
            "................",
            "................",
            "................",
            "...H........H...",
            "..HLM......MLH..",
            "..MM..H..H..MM..",
            ".HLM.HLMMLH.MLH.",
            ".MM..MM..MM..MM.",
            "..MD.MD..DM.DM..",
            "..DM.MM..MM.MD..",
            "..DS.DS..SD.SD..",
            "..DS.DS..SD.SD..",
            "...S.SS..SS.S...",
            "...S.SS..SS.S...",
            "...S.SS..SS.S...",
            "...S.SS..SS.S...",
        ], pal))
        s3 = auto_outline(draw_grid([
            "....AA....AA....",
            "...AAAB..BAAA...",
            "..AAB.M..M.BAA..",
            "..BB.AA..AA.BB..",
            "....AAABBBAA....",
            "...HLMMAAAMMLH..",
            "...MM.HLLH.MM...",
            "..HLM.MMMM.MLH..",
            "..MM..MDMM..MM..",
            "...DM.DDDD.MD...",
            "...DS..SS..SD...",
            "...DS..SS..SD...",
            "...SS..SS..SS...",
            "...SS..SS..SS...",
            "...SS..SS..SS...",
            "...SS..SS..SS...",
        ], pal))
    elif mode == "tall":
        s2 = auto_outline(draw_grid([
            ".......WW.......",
            "......WWWW......",
            ".......MM.......",
            "....H..MM..H....",
            "...HLM.MM.MLH...",
            "...MM.MMMM.MM...",
            "....MDMMMMDM....",
            "..H..MMMMMM..H..",
            ".HLM.MMDDMM.MLH.",
            ".MM..MMMMMM..MM.",
            "..MD.MMSSMM.DM..",
            "...D.SSSSSS.D...",
            ".....SSSSSS.....",
            "......SSSS......",
            "......SSSS......",
            "......SSSS......",
        ], pal))
        s3 = auto_outline(draw_grid([
            ".......WW.......",
            "......WWWW......",
            ".....W.MM.W.....",
            "...H..MMMM..H...",
            "..HLMAAMMAAMLH..",
            "..MM.ABMMBA.MM..",
            "...MDABMMBAMD...",
            "..H..ABMMBA..H..",
            ".HLM.AAMMAAMLH..",
            ".MM..MMSSMM..MM.",
            "..MD.MMSSMM.DM..",
            "...D.SSSSSS.D...",
            ".....SSSSSS.....",
            "......SSSS......",
            "......SSSS......",
            "......SSSS......",
        ], pal))
    elif mode == "bush":
        s2 = auto_outline(draw_grid([
            "................",
            "................",
            "......HHHH......",
            "....HHLLLLHH....",
            "...HLLWLLWLLH...",
            "..HLLLLLLLLLLH..",
            "..LLMMWLLWMMLL..",
            "..MMMLLLLLLMMM..",
            "...MMMMWWMMMM...",
            "...DDMMMMMMDD...",
            "....DDDDDDDD....",
            ".....TT..TT.....",
            ".....TT..TT.....",
            "......TTTT......",
            "......TTTT......",
            "................",
        ], pal))
        s3 = auto_outline(draw_grid([
            "................",
            "......HHHH......",
            "....HHLLLLHH....",
            "...HLLAALLAAH...",
            "..HLLABLLBALLH..",
            "..LLMMLLLLMMLL..",
            "..MMALLMMLLAMM..",
            "..MABMMMMMMBAM..",
            "...MMMMMMMMMM...",
            "...DDMAAMMMDD...",
            "....DDABDDDD....",
            ".....TT..TT.....",
            ".....TT..TT.....",
            "......TTTT......",
            "......TTTT......",
            "................",
        ], pal))
    elif mode == "root":
        s2 = auto_outline(draw_grid([
            "................",
            "................",
            "................",
            "....HH....HH....",
            "...HLLH..HLLH...",
            "..HLLLLHHLLLLH..",
            "..LLMMLLLLMMLL..",
            "...DDMMMMMMDD...",
            "....HLLMMLLH....",
            ".....DDMMDD.....",
            "......SSSS......",
            "......SSSS......",
            ".......SS.......",
            ".......SS.......",
            ".......AA.......",
            "......ABBA......",
        ], pal))
        s3 = auto_outline(draw_grid([
            "................",
            "...HH......HH...",
            "..HLLH....HLLH..",
            ".HLLLLH..HLLLLH.",
            ".LLMMLLHHLLMMLL.",
            "..DDMMMMMMMMDD..",
            "...HLLMMMMLLH...",
            "....DDMMMMDD....",
            ".....SSSSSS.....",
            "......SSSS......",
            ".....AA..AA.....",
            "....AAB..BAA....",
            "....ABB..BBA....",
            ".....BB..BB.....",
            "................",
            "................",
        ], pal))
    else:  # standard grain/pod/herb
        s2 = auto_outline(draw_grid([
            "................",
            "................",
            "................",
            "....HH....HH....",
            "...HLLW..WLLH...",
            "...MMLLHHLLMM...",
            "..HLM.HLLH.MLH..",
            "..MM..MMMM..MM..",
            "...MD.MDMD.DM...",
            "...DM.DDDD.MD...",
            "....D..SS..D....",
            ".......SS.......",
            ".......SS.......",
            ".......SS.......",
            ".......SS.......",
            ".......SS.......",
        ], pal))
        s3 = auto_outline(draw_grid([
            "................",
            "................",
            "...AA......AA...",
            "..AABH....HBAA..",
            "..BBMMH..HMMBB..",
            "...MMAAHHAA.MM..",
            "..HLMABMMBAMLH..",
            "..MM.BBBBBB.MM..",
            "...MD.MMMM.DM...",
            "...DM.DDDD.MD...",
            "....D..SS..D....",
            ".......SS.......",
            ".......SS.......",
            ".......SS.......",
            ".......SS.......",
            "................",
        ], pal))

    return [s0, s1, s2, s3]

CROP_VISUALS = {
    "rice":                ("#fff09c", "#d69f2e", "paddy"),
    "soybean":             ("#d9f285", "#94b84b", "standard"),
    "corn":                ("#ffe559", "#e09f1f", "tall"),
    "tomato":              ("#ff6352", "#c92020", "bush"),
    "scallion":            ("#f7faef", "#c9dec2", "standard"),
    "buckwheat":           ("#f7d6a6", "#bd7e4a", "standard"),
    "purple_sweet_potato": ("#c97be0", "#7d2c9c", "root"),
    "chickpea":            ("#ffe5ad", "#cca056", "standard"),
    "strawberry":          ("#ff475c", "#bd1534", "bush"),
    "tea_bush":            ("#d2fc83", "#85d14b", "bush"),
    "coffee_bush":         ("#e8483c", "#961c1c", "bush"),
    "ginger":              ("#ffe294", "#c78b36", "root"),
}

for cid, (ah, am, mode) in CROP_VISUALS.items():
    imgs = make_crop_stages(cid, ah, am, mode)
    for st, im in enumerate(imgs):
        key = f"{cid}_stage{st}"
        BLOCK_SPRITES[key] = im
        save_tex(TEX_BLOCK / f"{key}.png", im)

# ---------------------------------------------------------------------------
# 3. Fruit Trees: Saplings + 3-Stage Leaves
# ---------------------------------------------------------------------------
TREE_PALETTES = {
    "citrus":    ("#ffaa2b", "#d96711", "#8ce051", "#449635", "#245c2f"),
    "osmanthus": ("#ffe659", "#e3a61e", "#9fe05a", "#529e3b", "#2a6131"),
    "plum":      ("#a9f255", "#5ab837", "#76cc45", "#3b8a34", "#21542c"),
}

SAPLING_SHAPE = [
    "................",
    "......HHHH......",
    "....HHLLLLHH....",
    "...HLLMMMMLLH...",
    "..HLLMDDDDMLLH..",
    "..LLMMMMMMMMLL..",
    "...MMDDDDDDMM...",
    "....DDTTTDDD....",
    "......tTt.......",
    "......tTt.......",
    "......tTt.......",
    "......tTt.......",
    ".....tTTTt......",
    ".....TTTTT......",
    "................",
    "................",
]

for tid, (fh, fm, lh, lm, ld) in TREE_PALETTES.items():
    sap_pal = {
        "H": hex_rgba(lh), "L": hex_rgba(lm), "M": hex_rgba(ld), "D": hex_rgba("#183d25"),
        "t": hex_rgba("#9c6e44"), "T": hex_rgba("#634125"),
    }
    sap = auto_outline(draw_grid(SAPLING_SHAPE, sap_pal))
    BLOCK_SPRITES[f"{tid}_sapling"] = sap
    save_tex(TEX_BLOCK / f"{tid}_sapling.png", sap)
    ITEM_SPRITES[f"{tid}_sapling"] = sap
    save_tex(TEX_ITEM / f"{tid}_sapling.png", sap)

    # Lush cutout leaves texture (16x16 with transparent air pockets + optional fruit clusters)
    leaf_base = [
        "LLMM.DDMM..LLMM.",
        "HLLMMLLMM.HLLMMD",
        "HHLM.DDMDHLLM.DD",
        "DMDD.LLMM.MM.LLD",
        ".DD.HLLMMDD.HLLM",
        "LLMM.MMDDLLMM.DD",
        "HLLMMDDM.HLLMMLL",
        "MM.DD.DD..MMDDDD",
        ".DD.HLLM..DD.HLM",
        "LLMMLLMM.LLMM.MM",
        "HLLM.DDMDHLLM.DD",
        "MMDDLLMM.MMDD.LL",
        ".DD.HLLMMDD.HLLM",
        "LLMM.MMDDLLMM.MD",
        "HLLMMDDM.HLLMMDD",
        "MMDD.DD..MMMM.DD",
    ]
    pal = {
        "H": hex_rgba(lh), "L": hex_rgba(lm), "M": hex_rgba(ld),
        "D": hex_rgba("#1a4229"), "F": hex_rgba(fh), "f": hex_rgba(fm),
    }
    for stage in (0, 1, 2):
        rows = [list(r) for r in leaf_base]
        if stage == 1:
            # Tiny green/white buds
            for bx, by in ((2, 2), (10, 5), (5, 11), (13, 13)):
                rows[by][bx] = "H"
                rows[by + 1][bx] = "f"
        elif stage == 2:
            # Distinct fruit/blossom clusters
            clusters = [(2, 2), (10, 4), (4, 10), (12, 12)]
            if tid == "osmanthus":
                clusters += [(7, 1), (1, 7), (8, 8), (14, 7)]
            for cx, cy in clusters:
                rows[cy][cx] = "F"
                if cx + 1 < 16:
                    rows[cy][cx + 1] = "f"
                if cy + 1 < 16:
                    rows[cy + 1][cx] = "f"
        leaf_img = draw_grid(["".join(r) for r in rows], pal)
        key = f"{tid}_leaves_stage{stage}"
        BLOCK_SPRITES[key] = leaf_img
        save_tex(TEX_BLOCK / f"{key}.png", leaf_img)

# ---------------------------------------------------------------------------
# 4. Hydroponic Planter Textures (Academy City High-Tech Sleek Lab Unit)
# ---------------------------------------------------------------------------
def make_planter_textures() -> None:
    W0 = hex_rgba("#edf2f5")
    W1 = hex_rgba("#cfd9e0")
    W2 = hex_rgba("#9aaab8")
    W3 = hex_rgba("#526170")
    C0 = hex_rgba("#a8f8ff")
    C1 = hex_rgba("#38d9f5")
    C2 = hex_rgba("#127a9c")
    G1 = hex_rgba("#469952")
    S0 = hex_rgba("#3a444f")

    for lit in (False, True):
        # Side texture
        img = Image.new("RGBA", (16, 16), W1)
        px = img.load()
        for x in range(16):
            px[x, 0] = W0; px[x, 1] = W0
            px[x, 14] = W2; px[x, 15] = W3
        for y in range(2, 14):
            px[0, y] = W2; px[15, y] = W2
            px[1, y] = W0; px[14, y] = W1
        # Recessed tech trim
        for x in range(2, 14):
            px[x, 3] = W2; px[x, 12] = W2
            for y in range(4, 12):
                px[x, y] = S0
        # Window nutrient tank + status bar
        bar_bright = C0 if lit else hex_rgba("#4e8794")
        bar_mid = C1 if lit else hex_rgba("#2a5763")
        bar_dark = C2 if lit else hex_rgba("#1e3d47")
        for x in range(3, 13):
            px[x, 5] = bar_bright
            px[x, 6] = bar_mid
            px[x, 7] = bar_mid
            px[x, 8] = bar_dark
            px[x, 9] = G1 if x % 2 == 0 else bar_dark
            px[x, 10] = bar_dark
        # Side vents
        for x in (4, 6, 9, 11):
            px[x, 13] = C1 if lit else W3
        suffix = "_lit" if lit else ""
        BLOCK_SPRITES[f"hydroponic_planter_side{suffix}"] = img
        save_tex(TEX_BLOCK / f"hydroponic_planter_side{suffix}.png", img)

        # Top texture (glowing cyan nutrient tray + dark grow slots)
        top = Image.new("RGBA", (16, 16), W0)
        tpx = top.load()
        for y in range(16):
            for x in range(16):
                if x in (0, 15) or y in (0, 15):
                    tpx[x, y] = W2
                elif x in (1, 14) or y in (1, 14):
                    tpx[x, y] = W0
                elif x in (2, 13) or y in (2, 13):
                    tpx[x, y] = bar_bright
                else:
                    tpx[x, y] = hex_rgba("#1e2d36") if (x + y) % 3 == 0 else hex_rgba("#283e4a")
                    if lit and x in (5, 10) and y in (5, 10):
                        tpx[x, y] = C0
        BLOCK_SPRITES[f"hydroponic_planter_top{suffix}"] = top
        save_tex(TEX_BLOCK / f"hydroponic_planter_top{suffix}.png", top)

    bot = Image.new("RGBA", (16, 16), W2)
    bpx = bot.load()
    for y in range(16):
        for x in range(16):
            if 2 <= x <= 13 and 2 <= y <= 13:
                bpx[x, y] = W3 if (x + y) % 2 == 0 else S0
    BLOCK_SPRITES["hydroponic_planter_bottom"] = bot
    save_tex(TEX_BLOCK / "hydroponic_planter_bottom.png", bot)

make_planter_textures()

# ---------------------------------------------------------------------------
# 5. Blockstates, Models, Loot Tables, Recipe
# ---------------------------------------------------------------------------
TALL_CROP_STAGE_MODEL = {
    "ambientocclusion": False,
    "render_type": "minecraft:cutout",
    "textures": {"cross": "__TEX__", "particle": "__TEX__"},
    "elements": [
        {
            "from": [0.8, 0, 8], "to": [15.2, 26, 8],
            "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True},
            "shade": False,
            "faces": {
                "north": {"uv": [0, 0, 16, 16], "texture": "#cross"},
                "south": {"uv": [0, 0, 16, 16], "texture": "#cross"},
            },
        },
        {
            "from": [8, 0, 0.8], "to": [8, 26, 15.2],
            "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True},
            "shade": False,
            "faces": {
                "west": {"uv": [0, 0, 16, 16], "texture": "#cross"},
                "east": {"uv": [0, 0, 16, 16], "texture": "#cross"},
            },
        },
    ],
}

def make_tall_model(tex_ref: str) -> dict:
    s = json.dumps(TALL_CROP_STAGE_MODEL).replace("__TEX__", tex_ref)
    return json.loads(s)

CROPS = [
    ("rice", "rice_seeds", "rice_panicle", "paddy", False),
    ("soybean", "soybean_seeds", "soybean", "standard", False),
    ("corn", "corn_seeds", "corn", "tall", False),
    ("tomato", "tomato_seeds", "tomato", "bush", False),
    ("scallion", "scallion_seeds", "scallion", "standard", False),
    ("buckwheat", "buckwheat_seeds", "buckwheat", "standard", False),
    ("purple_sweet_potato", "purple_sweet_potato", "purple_sweet_potato", "root", True),
    ("chickpea", "chickpea_seeds", "chickpea", "standard", False),
    ("strawberry", "strawberry_seeds", "strawberry", "bush", False),
    ("tea_bush", "tea_seeds", "tea_leaf", "bush", False),
    ("coffee_bush", "coffee_seeds", "coffee_bean", "bush", False),
    ("ginger", "ginger", "ginger", "root", True),
]

for cid, seed_id, prod_id, mode, same_item in CROPS:
    cblock = f"{cid}_crop"
    write_json(BLOCKSTATES / f"{cblock}.json", {
        "variants": {
            f"age={st}": {"model": f"academy:block/{cid}_stage{st}"}
            for st in range(4)
        }
    })
    for st in range(4):
        tex = f"academy:block/{cid}_stage{st}"
        if (cid == "corn" and st >= 2) or (cid == "rice" and st == 3):
            write_json(MOD_BLOCK / f"{cid}_stage{st}.json", make_tall_model(tex))
        elif mode in ("bush", "paddy"):
            write_json(MOD_BLOCK / f"{cid}_stage{st}.json", {
                "parent": "minecraft:block/cross",
                "render_type": "minecraft:cutout",
                "textures": {"cross": tex},
            })
        else:
            write_json(MOD_BLOCK / f"{cid}_stage{st}.json", {
                "parent": "minecraft:block/crop",
                "render_type": "minecraft:cutout",
                "textures": {"crop": tex},
            })

    write_json(MOD_ITEM / f"{seed_id}.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"academy:item/{seed_id}"},
    })
    if not same_item:
        write_json(MOD_ITEM / f"{prod_id}.json", {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"academy:item/{prod_id}"},
        })

    # Loot table: mature (age=3) yields produce + bonus seeds
    age3_cond = {
        "condition": "minecraft:block_state_property",
        "block": f"academy:{cblock}",
        "properties": {"age": "3"},
    }
    if same_item:
        pools = [
            {
                "rolls": 1,
                "entries": [{"type": "minecraft:item", "name": f"academy:{prod_id}"}],
            },
            {
                "rolls": 1,
                "conditions": [age3_cond],
                "entries": [{
                    "type": "minecraft:item",
                    "name": f"academy:{prod_id}",
                    "functions": [{
                        "function": "minecraft:apply_bonus",
                        "enchantment": "minecraft:fortune",
                        "formula": "minecraft:binomial_with_bonus_count",
                        "parameters": {"extra": 2, "probability": 0.57},
                    }],
                }],
            },
        ]
    else:
        pools = [
            {
                "rolls": 1,
                "entries": [{
                    "type": "minecraft:alternatives",
                    "children": [
                        {
                            "type": "minecraft:item",
                            "conditions": [age3_cond],
                            "name": f"academy:{prod_id}",
                            "functions": [{
                                "function": "minecraft:apply_bonus",
                                "enchantment": "minecraft:fortune",
                                "formula": "minecraft:binomial_with_bonus_count",
                                "parameters": {"extra": 2, "probability": 0.57},
                            }],
                        },
                        {"type": "minecraft:item", "name": f"academy:{seed_id}"},
                    ],
                }],
            },
            {
                "rolls": 1,
                "conditions": [age3_cond],
                "entries": [{
                    "type": "minecraft:item",
                    "name": f"academy:{seed_id}",
                    "functions": [{
                        "function": "minecraft:apply_bonus",
                        "enchantment": "minecraft:fortune",
                        "formula": "minecraft:binomial_with_bonus_count",
                        "parameters": {"extra": 2, "probability": 0.57},
                    }],
                }],
            },
        ]
    write_json(LOOT_BLOCKS / f"{cblock}.json", {
        "type": "minecraft:block",
        "functions": [{"function": "minecraft:explosion_decay"}],
        "pools": pools,
    })

TREES = [
    ("citrus", ["yuzu", "orange", "lemon"]),
    ("osmanthus", ["osmanthus_blossom"]),
    ("plum", ["plum"]),
]

for tid, fruits in TREES:
    sap = f"{tid}_sapling"
    lvs = f"{tid}_leaves"
    write_json(BLOCKSTATES / f"{sap}.json", {
        "variants": {"": {"model": f"academy:block/{sap}"}}
    })
    write_json(MOD_BLOCK / f"{sap}.json", {
        "parent": "minecraft:block/cross",
        "render_type": "minecraft:cutout",
        "textures": {"cross": f"academy:block/{sap}"},
    })
    write_json(MOD_ITEM / f"{sap}.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"academy:item/{sap}"},
    })

    write_json(BLOCKSTATES / f"{lvs}.json", {
        "variants": {
            f"fruit_age={st}": {"model": f"academy:block/{lvs}_stage{st}"}
            for st in range(3)
        }
    })
    for st in range(3):
        write_json(MOD_BLOCK / f"{lvs}_stage{st}.json", {
            "parent": "minecraft:block/leaves",
            "render_type": "minecraft:cutout_mipped",
            "textures": {"all": f"academy:block/{lvs}_stage{st}"},
        })
    write_json(MOD_ITEM / f"{lvs}.json", {
        "parent": f"academy:block/{lvs}_stage2"
    })
    for fid in fruits:
        write_json(MOD_ITEM / f"{fid}.json", {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"academy:item/{fid}"},
        })

    # Sapling self-drop loot table
    write_json(LOOT_BLOCKS / f"{sap}.json", {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "conditions": [{"condition": "minecraft:survives_explosion"}],
            "entries": [{"type": "minecraft:item", "name": f"academy:{sap}"}],
        }],
    })
    # Leaves loot table (silk/shears -> leaves; else sapling chance + fruit_age=2 fruit drop)
    silk_or_shears = {
        "condition": "minecraft:any_of",
        "terms": [
            {
                "condition": "minecraft:match_tool",
                "predicate": {"items": "minecraft:shears"},
            },
            {
                "condition": "minecraft:match_tool",
                "predicate": {
                    "predicates": {
                        "minecraft:enchantments": [
                            {"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}
                        ]
                    }
                },
            },
        ],
    }
    fruit_entries = [{"type": "minecraft:item", "name": f"academy:{fid}"} for fid in fruits]
    write_json(LOOT_BLOCKS / f"{lvs}.json", {
        "type": "minecraft:block",
        "pools": [
            {
                "rolls": 1,
                "entries": [{
                    "type": "minecraft:alternatives",
                    "children": [
                        {
                            "type": "minecraft:item",
                            "conditions": [silk_or_shears],
                            "name": f"academy:{lvs}",
                        },
                        {
                            "type": "minecraft:item",
                            "conditions": [
                                {"condition": "minecraft:survives_explosion"},
                                {
                                    "condition": "minecraft:table_bonus",
                                    "enchantment": "minecraft:fortune",
                                    "chances": [0.06, 0.08, 0.1, 0.12],
                                },
                            ],
                            "name": f"academy:{sap}",
                        },
                    ],
                }],
            },
            {
                "rolls": 1,
                "conditions": [
                    {"condition": "minecraft:inverted", "term": silk_or_shears},
                    {
                        "condition": "minecraft:block_state_property",
                        "block": f"academy:{lvs}",
                        "properties": {"fruit_age": "2"},
                    },
                ],
                "entries": fruit_entries,
            },
        ],
    })

# Hydroponic Planter
write_json(BLOCKSTATES / "hydroponic_planter.json", {
    "variants": {
        "lit=false": {"model": "academy:block/hydroponic_planter"},
        "lit=true": {"model": "academy:block/hydroponic_planter_lit"},
    }
})
write_json(MOD_BLOCK / "hydroponic_planter.json", {
    "parent": "minecraft:block/cube_bottom_top",
    "textures": {
        "top": "academy:block/hydroponic_planter_top",
        "bottom": "academy:block/hydroponic_planter_bottom",
        "side": "academy:block/hydroponic_planter_side",
    },
})
write_json(MOD_BLOCK / "hydroponic_planter_lit.json", {
    "parent": "minecraft:block/cube_bottom_top",
    "textures": {
        "top": "academy:block/hydroponic_planter_top_lit",
        "bottom": "academy:block/hydroponic_planter_bottom",
        "side": "academy:block/hydroponic_planter_side_lit",
    },
})
write_json(MOD_ITEM / "hydroponic_planter.json", {
    "parent": "academy:block/hydroponic_planter"
})
write_json(LOOT_BLOCKS / "hydroponic_planter.json", {
    "type": "minecraft:block",
    "pools": [{
        "rolls": 1,
        "conditions": [{"condition": "minecraft:survives_explosion"}],
        "entries": [{"type": "minecraft:item", "name": "academy:hydroponic_planter"}],
    }],
})
write_json(RECIPES / "hydroponic_planter.json", {
    "type": "minecraft:crafting_shaped",
    "category": "misc",
    "key": {
        "G": {"item": "minecraft:glass"},
        "I": {"item": "minecraft:iron_ingot"},
        "R": {"item": "minecraft:redstone"},
        "W": {"item": "minecraft:water_bucket"},
        "D": {"item": "minecraft:dirt"},
    },
    "pattern": [
        "GDG",
        "IWI",
        "IRI",
    ],
    "result": {"count": 1, "id": "academy:hydroponic_planter"},
})

# ---------------------------------------------------------------------------
# 6. Tags (NeoForge c: & vanilla minecraft:)
# ---------------------------------------------------------------------------
write_json(DATA_C / "tags/item/seeds.json", {
    "replace": False,
    "values": [f"academy:{s}" for _, s, _, _, _ in CROPS],
})
write_json(DATA_C / "tags/item/crops.json", {
    "replace": False,
    "values": [f"academy:{p}" for _, _, p, _, _ in CROPS],
})
write_json(DATA_C / "tags/item/foods.json", {
    "replace": False,
    "values": [
        "academy:soybean", "academy:corn", "academy:tomato", "academy:scallion",
        "academy:purple_sweet_potato", "academy:chickpea", "academy:strawberry", "academy:ginger",
        "academy:yuzu", "academy:orange", "academy:lemon", "academy:plum",
    ],
})
write_json(DATA_C / "tags/item/foods/fruit.json", {
    "replace": False,
    "values": ["academy:strawberry", "academy:tomato", "academy:yuzu", "academy:orange", "academy:lemon", "academy:plum"],
})
write_json(DATA_C / "tags/item/foods/vegetable.json", {
    "replace": False,
    "values": ["academy:soybean", "academy:corn", "academy:scallion", "academy:purple_sweet_potato", "academy:chickpea", "academy:ginger"],
})
write_json(DATA_C / "tags/item/foods/grain.json", {
    "replace": False,
    "values": ["academy:rice_panicle", "academy:buckwheat"],
})
for cid, _, prod_id, _, _ in CROPS:
    write_json(DATA_C / f"tags/item/crops/{cid}.json", {
        "replace": False,
        "values": [f"academy:{prod_id}"],
    })

write_json(DATA_MC / "tags/block/crops.json", {
    "replace": False,
    "values": [f"academy:{c}_crop" for c, *_ in CROPS],
})
write_json(DATA_MC / "tags/block/saplings.json", {
    "replace": False,
    "values": [f"academy:{t}_sapling" for t, _ in TREES],
})
write_json(DATA_MC / "tags/block/leaves.json", {
    "replace": False,
    "values": [f"academy:{t}_leaves" for t, _ in TREES],
})
write_json(DATA_MC / "tags/item/saplings.json", {
    "replace": False,
    "values": [f"academy:{t}_sapling" for t, _ in TREES],
})
write_json(DATA_MC / "tags/item/leaves.json", {
    "replace": False,
    "values": [f"academy:{t}_leaves" for t, _ in TREES],
})

# ---------------------------------------------------------------------------
# 7. Worldgen (3 fruit trees + 3 wild crop patches + biome modifier)
# ---------------------------------------------------------------------------
for tid, _ in TREES:
    fid = f"{tid}_tree"
    write_json(CFG_FEAT / f"{fid}.json", {
        "type": "minecraft:tree",
        "config": {
            "decorators": [],
            "dirt_provider": {"type": "minecraft:simple_state_provider", "state": {"Name": "minecraft:dirt"}},
            "foliage_placer": {
                "type": "minecraft:blob_foliage_placer",
                "height": 3,
                "offset": 0,
                "radius": 2,
            },
            "foliage_provider": {
                "type": "minecraft:weighted_state_provider",
                "entries": [
                    {
                        "data": {
                            "Name": f"academy:{tid}_leaves",
                            "Properties": {"distance": "7", "fruit_age": "0", "persistent": "false", "waterlogged": "false"},
                        },
                        "weight": 4,
                    },
                    {
                        "data": {
                            "Name": f"academy:{tid}_leaves",
                            "Properties": {"distance": "7", "fruit_age": "1", "persistent": "false", "waterlogged": "false"},
                        },
                        "weight": 2,
                    },
                    {
                        "data": {
                            "Name": f"academy:{tid}_leaves",
                            "Properties": {"distance": "7", "fruit_age": "2", "persistent": "false", "waterlogged": "false"},
                        },
                        "weight": 3,
                    },
                ],
            },
            "force_dirt": False,
            "ignore_vines": True,
            "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 1, "lower_size": 0, "upper_size": 1},
            "trunk_placer": {"type": "minecraft:straight_trunk_placer", "base_height": 4, "height_rand_a": 2, "height_rand_b": 0},
            "trunk_provider": {
                "type": "minecraft:simple_state_provider",
                "state": {"Name": "minecraft:oak_log", "Properties": {"axis": "y"}},
            },
        },
    })
    write_json(PLC_FEAT / f"{fid}.json", {
        "feature": f"academy:{fid}",
        "placement": [
            {"type": "minecraft:rarity_filter", "chance": 18},
            {"type": "minecraft:in_square"},
            {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
            {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"},
            {
                "type": "minecraft:block_predicate_filter",
                "predicate": {
                    "type": "minecraft:would_survive",
                    "state": {"Name": f"academy:{tid}_sapling", "Properties": {"stage": "0"}},
                },
            },
            {"type": "minecraft:biome"},
        ],
    })

def wild_crop_patch_feature(feat_name: str, crop_ids: list[str], floor_blocks: list[str], waterlogged: bool, rarity: int, tries: int) -> None:
    entries = []
    for cid in crop_ids:
        props = {"age": "3"}
        if waterlogged:
            props["waterlogged"] = "true"
        entries.append({
            "data": {"Name": f"academy:{cid}_crop", "Properties": props},
            "weight": 1,
        })
    match_pred = {
        "type": "minecraft:all_of",
        "predicates": [
            {
                "type": "minecraft:matching_blocks",
                "blocks": ["minecraft:water"] if waterlogged else ["minecraft:air"],
            },
            {
                "type": "minecraft:matching_blocks",
                "offset": [0, 1, 0],
                "blocks": ["minecraft:air"],
            },
            {
                "type": "minecraft:matching_blocks",
                "offset": [0, -1, 0],
                "blocks": floor_blocks,
            },
        ],
    }
    write_json(CFG_FEAT / f"{feat_name}.json", {
        "type": "minecraft:random_patch",
        "config": {
            "feature": {
                "feature": {
                    "type": "minecraft:simple_block",
                    "config": {
                        "to_place": {
                            "type": "minecraft:weighted_state_provider",
                            "entries": entries,
                        }
                    },
                },
                "placement": [
                    {"type": "minecraft:block_predicate_filter", "predicate": match_pred}
                ],
            },
            "tries": tries,
            "xz_spread": 5,
            "y_spread": 2,
        },
    })
    write_json(PLC_FEAT / f"{feat_name}.json", {
        "feature": f"academy:{feat_name}",
        "placement": [
            {"type": "minecraft:rarity_filter", "chance": rarity},
            {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
            {"type": "minecraft:biome"},
        ],
    })

wild_crop_patch_feature(
    "wild_temperate_crops",
    ["soybean", "corn", "scallion", "buckwheat", "strawberry", "purple_sweet_potato"],
    ["minecraft:grass_block", "minecraft:dirt", "minecraft:podzol"],
    waterlogged=False, rarity=8, tries=20,
)
wild_crop_patch_feature(
    "wild_warm_crops",
    ["tomato", "chickpea", "tea_bush", "coffee_bush", "ginger"],
    ["minecraft:grass_block", "minecraft:dirt", "minecraft:coarse_dirt"],
    waterlogged=False, rarity=9, tries=18,
)
wild_crop_patch_feature(
    "wild_wetland_rice",
    ["rice"],
    ["minecraft:mud", "minecraft:dirt", "minecraft:clay", "minecraft:grass_block"],
    waterlogged=True, rarity=5, tries=22,
)

write_json(BIOME_MOD / "agri_worldgen.json", {
    "type": "neoforge:add_features",
    "biomes": "#minecraft:is_overworld",
    "features": [
        "academy:citrus_tree",
        "academy:osmanthus_tree",
        "academy:plum_tree",
        "academy:wild_temperate_crops",
        "academy:wild_warm_crops",
        "academy:wild_wetland_rice",
    ],
    "step": "vegetal_decoration",
})

# ---------------------------------------------------------------------------
# 8. Update zh_cn.json & en_us.json translations cleanly
# ---------------------------------------------------------------------------
ZH_KEYS = {
    "block.academy.hydroponic_planter": "学园都市智能水培盆",
    "academy.hydroponic_planter.status_powered": "水培状态：IF/FE 供能加速中 (%d / %d)",
    "academy.hydroponic_planter.status_passive": "水培状态：无土营养循环运行中 (%d / %d，通电可加速 3 倍)",
    "block.academy.rice_crop": "水稻",
    "item.academy.rice_seeds": "稻谷种子",
    "item.academy.rice_panicle": "稻穗",
    "block.academy.soybean_crop": "大豆",
    "item.academy.soybean_seeds": "大豆种子",
    "item.academy.soybean": "大豆",
    "block.academy.corn_crop": "甜玉米",
    "item.academy.corn_seeds": "玉米种子",
    "item.academy.corn": "甜玉米",
    "block.academy.tomato_crop": "番茄",
    "item.academy.tomato_seeds": "番茄种子",
    "item.academy.tomato": "番茄",
    "block.academy.scallion_crop": "香葱",
    "item.academy.scallion_seeds": "香葱种子",
    "item.academy.scallion": "香葱",
    "block.academy.buckwheat_crop": "荞麦",
    "item.academy.buckwheat_seeds": "荞麦种子",
    "item.academy.buckwheat": "荞麦",
    "block.academy.purple_sweet_potato_crop": "紫薯",
    "item.academy.purple_sweet_potato": "紫薯",
    "block.academy.chickpea_crop": "鹰嘴豆",
    "item.academy.chickpea_seeds": "鹰嘴豆种子",
    "item.academy.chickpea": "鹰嘴豆",
    "block.academy.strawberry_crop": "草莓",
    "item.academy.strawberry_seeds": "草莓种子",
    "item.academy.strawberry": "草莓",
    "block.academy.tea_bush_crop": "茶树",
    "item.academy.tea_seeds": "茶树种子",
    "item.academy.tea_leaf": "鲜茶叶",
    "block.academy.coffee_bush_crop": "咖啡灌木",
    "item.academy.coffee_seeds": "咖啡种子",
    "item.academy.coffee_bean": "咖啡豆",
    "block.academy.ginger_crop": "生姜",
    "item.academy.ginger": "生姜",
    "block.academy.citrus_sapling": "柑橘树苗",
    "block.academy.citrus_leaves": "柑橘树叶",
    "item.academy.yuzu": "柚子",
    "item.academy.orange": "甜橙",
    "item.academy.lemon": "柠檬",
    "block.academy.osmanthus_sapling": "桂花树苗",
    "block.academy.osmanthus_leaves": "桂花树叶",
    "item.academy.osmanthus_blossom": "桂花",
    "block.academy.plum_sapling": "青梅树苗",
    "block.academy.plum_leaves": "青梅树叶",
    "item.academy.plum": "青梅",
}

EN_KEYS = {
    "block.academy.hydroponic_planter": "Academy Hydroponic Planter",
    "academy.hydroponic_planter.status_powered": "Hydroponic Boost Active (%d / %d Energy)",
    "academy.hydroponic_planter.status_passive": "Hydroponic Passive Mode (%d / %d Energy — wire IF/FE for 3x speed)",
    "block.academy.rice_crop": "Rice Crop",
    "item.academy.rice_seeds": "Rice Seeds",
    "item.academy.rice_panicle": "Rice Panicle",
    "block.academy.soybean_crop": "Soybean Crop",
    "item.academy.soybean_seeds": "Soybean Seeds",
    "item.academy.soybean": "Soybean",
    "block.academy.corn_crop": "Sweet Corn Crop",
    "item.academy.corn_seeds": "Corn Seeds",
    "item.academy.corn": "Sweet Corn",
    "block.academy.tomato_crop": "Tomato Crop",
    "item.academy.tomato_seeds": "Tomato Seeds",
    "item.academy.tomato": "Tomato",
    "block.academy.scallion_crop": "Scallion Crop",
    "item.academy.scallion_seeds": "Scallion Seeds",
    "item.academy.scallion": "Scallion",
    "block.academy.buckwheat_crop": "Buckwheat Crop",
    "item.academy.buckwheat_seeds": "Buckwheat Seeds",
    "item.academy.buckwheat": "Buckwheat",
    "block.academy.purple_sweet_potato_crop": "Purple Sweet Potato Crop",
    "item.academy.purple_sweet_potato": "Purple Sweet Potato",
    "block.academy.chickpea_crop": "Chickpea Crop",
    "item.academy.chickpea_seeds": "Chickpea Seeds",
    "item.academy.chickpea": "Chickpea",
    "block.academy.strawberry_crop": "Strawberry Bush",
    "item.academy.strawberry_seeds": "Strawberry Seeds",
    "item.academy.strawberry": "Strawberry",
    "block.academy.tea_bush_crop": "Tea Bush",
    "item.academy.tea_seeds": "Tea Seeds",
    "item.academy.tea_leaf": "Fresh Tea Leaves",
    "block.academy.coffee_bush_crop": "Coffee Bush",
    "item.academy.coffee_seeds": "Coffee Seeds",
    "item.academy.coffee_bean": "Coffee Beans",
    "block.academy.ginger_crop": "Ginger Crop",
    "item.academy.ginger": "Ginger",
    "block.academy.citrus_sapling": "Citrus Sapling",
    "block.academy.citrus_leaves": "Citrus Leaves",
    "item.academy.yuzu": "Yuzu",
    "item.academy.orange": "Sweet Orange",
    "item.academy.lemon": "Lemon",
    "block.academy.osmanthus_sapling": "Osmanthus Sapling",
    "block.academy.osmanthus_leaves": "Osmanthus Leaves",
    "item.academy.osmanthus_blossom": "Osmanthus Blossom",
    "block.academy.plum_sapling": "Plum Sapling",
    "block.academy.plum_leaves": "Plum Leaves",
    "item.academy.plum": "Green Plum",
}

for fname, extra in (("zh_cn.json", ZH_KEYS), ("en_us.json", EN_KEYS)):
    fpath = LANG_DIR / fname
    data = json.loads(fpath.read_text(encoding="utf-8"))
    data.update(extra)
    write_json(fpath, data)

# ---------------------------------------------------------------------------
# 9. Render visual QA contact sheet of all generated textures
# ---------------------------------------------------------------------------
all_entries = [(f"item:{k}", v) for k, v in ITEM_SPRITES.items()] + [(f"blk:{k}", v) for k, v in BLOCK_SPRITES.items()]
cols = 10
rows_cnt = (len(all_entries) + cols - 1) // cols
cell_w, cell_h = 116, 92
sheet = Image.new("RGBA", (cols * cell_w + 16, rows_cnt * cell_h + 16), (26, 30, 36, 255))
draw = ImageDraw.Draw(sheet)

for idx, (label, sp) in enumerate(all_entries):
    r, c = divmod(idx, cols)
    x0 = 8 + c * cell_w
    y0 = 8 + r * cell_h
    draw.rectangle([x0 + 2, y0 + 2, x0 + cell_w - 4, y0 + cell_h - 4], fill=(42, 47, 56, 255), outline=(72, 82, 96, 255))
    big = sp.resize((64, 64), Image.Resampling.NEAREST)
    sheet.alpha_composite(big, (x0 + (cell_w - 64) // 2, y0 + 6))
    draw.text((x0 + 6, y0 + 74), label[:17], fill=(225, 232, 240, 255))

qa_path = Path("/Volumes/Lenovo/tmp/agri_v1_textures_sheet.png")
qa_path.parent.mkdir(parents=True, exist_ok=True)
sheet.save(qa_path)
print(f"Generated {len(ITEM_SPRITES)} item textures, {len(BLOCK_SPRITES)} block textures. Sheet -> {qa_path}")
