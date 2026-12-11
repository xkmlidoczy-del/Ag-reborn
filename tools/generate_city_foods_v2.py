#!/Volumes/Lenovo/ACA_0.81.2/.venv/bin/python
"""
Generate Stage 3 City Foods Overhaul & Kitchen Stations for AcademyCraft 1.21.1:
- 50 handcrafted 16x16 modern pixel-art 2D food icons in textures/items/city/<id>.png
- Kitchen station blocks: prep_board & induction_cooker (textures, blockstates, models, loot, recipes)
- 50 crafting recipes combining Stage 2 crops & fruits with vanilla ingredients
- zh_cn.json & en_us.json updates
- Visual contact sheet at /Volumes/Lenovo/tmp/city_foods_v2_icons_sheet.png
"""
from __future__ import annotations

import json
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path("/Volumes/Lenovo/ACA_0.81.2/work/gemini_domain_remake_20261128/repo")
RES = ROOT / "source/src/main/resources"
ASSETS = RES / "assets/academy"
DATA = RES / "data/academy"

TEX_CITY = ASSETS / "textures/items/city"
TEX_BLOCK = ASSETS / "textures/block"
BLOCKSTATES = ASSETS / "blockstates"
MOD_BLOCK = ASSETS / "models/block"
MOD_ITEM = ASSETS / "models/item"
LANG_DIR = ASSETS / "lang"
LOOT_BLOCKS = DATA / "loot_table/blocks"
RECIPES = DATA / "recipe"

TRANSPARENT = (0, 0, 0, 0)

def hx(c: str) -> tuple[int, int, int, int]:
    c = c.lstrip("#")
    return (int(c[0:2], 16), int(c[2:4], 16), int(c[4:6], 16), 255)

def grid(rows: list[str], pal: dict[str, tuple[int, int, int, int]]) -> Image.Image:
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), f"Bad grid: {[len(r) for r in rows]}"
    img = Image.new("RGBA", (16, 16), TRANSPARENT)
    px = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in (".", " "):
                continue
            px[x, y] = pal[ch]
    return img

def auto_outline(img: Image.Image, factor: float = 0.34) -> Image.Image:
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
                dst[x, y] = (max(14, int(r * factor)), max(12, int(g * factor * 0.95)), max(16, int(b * factor * 1.05)), 255)
    return out

def write_json(path: Path, obj: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

# ---------------------------------------------------------------------------
# Reusable vessel pixel templates + per-food toppings for ultra-clean variety
# ---------------------------------------------------------------------------
def make_bento(rice_col, main_hi, main_mid, main_dark, box_col, accent_col, garn_col="#6bc443", fish=False) -> Image.Image:
    rows = [
        "................",
        "................",
        "..BBBBBBBBBBBB..",
        ".BRRRRRBMMMMMMB.",
        ".BRRWWRBMHMHMHB.",
        ".BRRRRRBMHMHMHB.",
        ".BRRWRRBMDDDDMB.",
        ".BRRRRRBMAAGAMB.",
        ".BRRAARBMMMMMMB.",
        ".BRRRRRBMDDDDMB.",
        "..BBBBBBBBBBBB..",
        "..DDDDDDDDDDDD..",
        "...DDDDDDDDDD...",
        "................",
        "................",
        "................",
    ]
    if fish:
        rows[4] = ".BRRWWRBMMHAAAB."
        rows[5] = ".BRRRRRBMHMMGGM."
        rows[6] = ".BRRWRRBDDDDDDM."
    pal = {
        "B": hx(box_col), "D": hx("#2b262d"),
        "R": hx(rice_col), "W": hx("#ffffff"),
        "M": hx(main_mid), "H": hx(main_hi),
        "A": hx(accent_col), "G": hx(garn_col),
    }
    return auto_outline(grid(rows, pal))

def make_bowl(bowl_hi, bowl_lo, fill_hi, fill_mid, fill_lo, top1, top2="#64bd40", steam=True) -> Image.Image:
    rows = [
        "................",
        "....S.....S....." if steam else "................",
        ".....S...S......" if steam else "................",
        "................",
        "...TTTTTTTTTT...",
        "..THF11FF22FHT..",
        "..TF1FF11FF2MT..",
        "..BFMMMMMMMMMB..",
        "..BBLLLLLLLLBB..",
        "...BBBBBBBBBB...",
        "...BCCCCCCCCB...",
        "....BBBBBBBB....",
        ".....CCCCCC.....",
        "................",
        "................",
        "................",
    ]
    pal = {
        "S": hx("#e8f0f5"),
        "T": hx("#fff2df"),
        "H": hx(fill_hi), "F": hx(fill_mid), "M": hx(fill_lo),
        "1": hx(top1), "2": hx(top2),
        "B": hx(bowl_hi), "L": hx(bowl_lo), "C": hx("#5b5e6b"),
    }
    return auto_outline(grid(rows, pal))

def make_noodles(bowl_col, broth_col, noodle_hi, noodle_lo, top1, top2="#62bf43", steam=True) -> Image.Image:
    rows = [
        "................",
        ".....S...S......" if steam else "................",
        "......S.S......." if steam else "................",
        ".........CC.....",
        "........CC......",
        "...NNNNCCNNNN...",
        "..NBNN111N22BN..",
        "..BNNN1N1N2NBB..",
        "..BLLLLLLLLLLB..",
        "..BBBBBBBBBBBB..",
        "...BBBBBBBBBB...",
        "....BDDDDDDB....",
        ".....DDDDDD.....",
        "................",
        "................",
        "................",
    ]
    pal = {
        "S": hx("#eef4f8"), "C": hx("#b07846"),
        "N": hx(noodle_hi), "L": hx(noodle_lo),
        "1": hx(top1), "2": hx(top2),
        "B": hx(bowl_col), "D": hx(broth_col),
    }
    return auto_outline(grid(rows, pal))

def make_bottle(cap_col, glass_hi, liquid_hi, liquid_mid, liquid_lo, label_col, fruit_col) -> Image.Image:
    rows = [
        "................",
        ".......CC.......",
        ".......CC.......",
        "......GGGG......",
        "......GLLG......",
        ".....GGLLGG.....",
        "....GHLLLLLG....",
        "....GLLLLLLG....",
        "....GAAFFAAG....",
        "....GAAAAAAAG..."[:16],
        "....GMLLLLMG....",
        "....GMMMMMMG....",
        "....GMMMMMMG....",
        ".....GGGGGG.....",
        "................",
        "................",
    ]
    rows[9] = "....GAAFFAAG...."
    pal = {
        "C": hx(cap_col), "G": hx(glass_hi),
        "H": hx(liquid_hi), "L": hx(liquid_mid), "M": hx(liquid_lo),
        "A": hx(label_col), "F": hx(fruit_col),
    }
    return auto_outline(grid(rows, pal))

def make_iced_cup(cup_col, top_col, straw_col, ice_col, base_col) -> Image.Image:
    rows = [
        "................",
        ".........SS.....",
        "........SS......",
        "......TTTTTT....",
        ".....TIIIIITT...",
        "....CCCCCCCCCC..",
        "....CHLLLLLLHC..",
        "....CHLLLLLLHC..",
        "....CMMMMMMMMC..",
        ".....CMMMMMMC...",
        ".....CBBBBBBC...",
        ".....CBBBBBBC...",
        "......CCCCCC....",
        "......BBBBBB....",
        "................",
        "................",
    ]
    pal = {
        "S": hx(straw_col), "T": hx(top_col), "I": hx(ice_col),
        "C": hx("#e8f2f7"), "H": hx("#ffffff"),
        "L": hx(cup_col), "M": hx(base_col), "B": hx("#593a27"),
    }
    return auto_outline(grid(rows, pal))

def make_onigiri(fill_hi, fill_lo) -> Image.Image:
    rows = [
        "................",
        "................",
        "......WWWW......",
        ".....WWWWWW.....",
        "....WWWFFWWW....",
        "....WWFFLFWW....",
        "...WWWWFFWWWW...",
        "...WWWWWWWWWW...",
        "..WWWWNNNNWWWW..",
        "..WWNNNNNNNNWW..",
        "..WWNNNNNNNNWW..",
        "...NNNNNNNNNN...",
        "....NNNNNNNN....",
        "................",
        "................",
        "................",
    ]
    pal = {"W": hx("#f7f6ee"), "F": hx(fill_hi), "L": hx(fill_lo), "N": hx("#26422c")}
    return auto_outline(grid(rows, pal))

def make_toast(crust_col, bread_col, top_hi, top_mid, spot_col) -> Image.Image:
    rows = [
        "................",
        "................",
        "....CCCCCCCC....",
        "...CBBBBBBBBC...",
        "..CBBTHHHHTBBC..",
        "..CBBTMSSMTBBC..",
        "..CBBTHMMHTBBC..",
        "..CBBTMSSMTBBC..",
        "..CBBTTTTTTBBC..",
        "...CBBBBBBBBC...",
        "...CBBBBBBBBC...",
        "...CCCCCCCCCC...",
        "................",
        "................",
        "................",
        "................",
    ]
    pal = {
        "C": hx(crust_col), "B": hx(bread_col),
        "T": hx(top_mid), "H": hx(top_hi), "M": hx(top_mid), "S": hx(spot_col),
    }
    return auto_outline(grid(rows, pal))

# All 50 custom food icons
FOOD_ICONS: dict[str, Image.Image] = {}

# 1. Canteen (10)
FOOD_ICONS["curry_chicken_rice"] = make_bento("#faf7eb", "#ffd059", "#d9881c", "#9e5411", "#473733", "#e6b85c")
FOOD_ICONS["teriyaki_chicken_bento"] = make_bento("#faf7eb", "#d97b38", "#9e481e", "#6b2814", "#8a2929", "#fff2a6")
FOOD_ICONS["oyakodon"] = make_bowl("#d95b45", "#942b22", "#fff29e", "#f5ca49", "#ebe6d3", "#e08e51", "#6bc443")
FOOD_ICONS["mushroom_beef_rice"] = make_bowl("#4e5c78", "#2d374d", "#a66c49", "#754328", "#f2efe4", "#d1a677", "#69ba45")
FOOD_ICONS["vegetable_tofu_rice"] = make_bowl("#769e66", "#44693a", "#fff9e6", "#d9d0b2", "#f5f2e6", "#7cd44e", "#ff9138")
FOOD_ICONS["salted_mackerel_bento"] = make_bento("#faf7eb", "#9ec4d9", "#5c859e", "#38566b", "#3a4559", "#ffe869", "#70c443", fish=True)
FOOD_ICONS["tomato_egg_udon"] = make_noodles("#b54b3c", "#75251e", "#f7f2dc", "#e85d3f", "#ffe559", "#69c445")
FOOD_ICONS["cream_corn_soup"] = make_bowl("#ebe6dc", "#b8b0a2", "#fff6a8", "#ffd44d", "#ebae26", "#f29d18", "#5bb842")
FOOD_ICONS["campus_milk"] = auto_outline(grid([
    "................",
    "......WWWW......",
    ".....WWBBWW.....",
    "....WWWWWWWW....",
    "....WBBBBBBW....",
    "....WBWWWWBW....",
    "....WBBBBBBW....",
    "....WWWWWWWW....",
    "....WBBBBBBW....",
    "....WBBBBBBW....",
    "....WWWWWWWW....",
    "....WDDDDDDW....",
    ".....WWWWWW.....",
    "................",
    "................",
    "................",
], {"W": hx("#f7fbff"), "B": hx("#479be6"), "D": hx("#2b6bb0")}))
FOOD_ICONS["training_barley_tea"] = make_bottle("#703812", "#e8f2f5", "#c97a2e", "#944d15", "#5e2d0b", "#f5e2ba", "#874212")

# 2. Food Street (10)
FOOD_ICONS["soy_sauce_ramen"] = make_noodles("#2e303b", "#7a4424", "#ffd966", "#995c2b", "#f29688", "#65c443")
FOOD_ICONS["beef_yakisoba"] = make_noodles("#3b3536", "#5e331f", "#b8793e", "#703c1e", "#8f4e32", "#ff5947")
FOOD_ICONS["fried_dumpling_set"] = auto_outline(grid([
    "................",
    "................",
    "................",
    ".....HHH.HHH....",
    "...HHMMMHHMMMH..",
    "..HHMMMHHMMMHHH.",
    "..HMMDBBMMDBBMH.",
    "..PPPPPPPPPPPP..",
    ".PPSSPPSSPPSSPP.",
    ".PPLLLLLLLLLLPP.",
    "..PPPPPPPPPPPP..",
    "...DDDDDDDDDD...",
    "................",
    "................",
    "................",
    "................",
], {"H": hx("#fff0b5"), "M": hx("#e8b658"), "B": hx("#a86220"), "D": hx("#7a4012"),
    "P": hx("#f2efe9"), "L": hx("#c4c0b8"), "S": hx("#4d2a1b")}))
FOOD_ICONS["takoyaki"] = auto_outline(grid([
    "................",
    "......SS..SS....",
    "....HHHHHHHH....",
    "...HBBHHHBBHH...",
    "..HBMMBHBMMBBH..",
    "..BMMMMBMMMMMB..",
    "..TTTGGGGGGTTT..",
    "..TTTTBBBBTTTT..",
    "...TTTTTTTTTT...",
    "....TTTTTTTT....",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"S": hx("#e38864"), "H": hx("#ffd07a"), "B": hx("#70361b"), "M": hx("#cf7e36"),
    "G": hx("#56a339"), "T": hx("#d1985c")}))
FOOD_ICONS["scallion_chicken_skewer"] = auto_outline(grid([
    "................",
    "...........HH...",
    "..........HMM...",
    ".........HMMD...",
    "........GGGG....",
    ".......GGDD.....",
    "......HHMM......",
    ".....HMMDD......",
    "....GGGG........",
    "...GGMM.........",
    "...MDD..........",
    "..SS............",
    ".SS.............",
    "................",
    "................",
    "................",
], {"H": hx("#f5b873"), "M": hx("#bf6c2e"), "D": hx("#7d3d19"),
    "G": hx("#80d44e"), "S": hx("#d6ae7a")}))
FOOD_ICONS["soy_grilled_corn"] = auto_outline(grid([
    "................",
    "..........HH....",
    ".........HYYH...",
    "........HYBBYH..",
    ".......HYBYYBYH.",
    "......HYBYYBYH..",
    ".....HYBYYBYH...",
    "....HYBYYBYH....",
    "....YBBYYBH.....",
    ".....BBBBH......",
    "....SS..........",
    "...SS...........",
    "................",
    "................",
    "................",
    "................",
], {"H": hx("#fff085"), "Y": hx("#ffb924"), "B": hx("#b56216"), "S": hx("#d1a871")}))
FOOD_ICONS["fried_tofu_rice_cake"] = auto_outline(grid([
    "................",
    "................",
    "......HHHH......",
    ".....HYYYYH.....",
    ".....YMMMMY.....",
    "......HHHH......",
    ".....HWWWWWH....",
    ".....WCCCCW.....",
    ".....WCCCCW.....",
    "......SSSS......",
    ".......SS.......",
    ".......SS.......",
    ".......SS.......",
    "................",
    "................",
    "................",
], {"H": hx("#ffdb80"), "Y": hx("#e09936"), "M": hx("#a35c1e"),
    "W": hx("#fff9eb"), "C": hx("#e0d0b4"), "S": hx("#cfa169")}))
FOOD_ICONS["taiyaki"] = auto_outline(grid([
    "................",
    "................",
    ".....HHHHHH.....",
    "...HHMMMMMMHH...",
    "..HMMMKKMMMMMH..",
    "..HMMMRRMMMMMMH.",
    ".HMMMMRRMMMMMMMH",
    ".MMMMDDDDDDMMMMM",
    "..MMDDDDDDDDMM..",
    "...MMDDDDDDMM...",
    "....MM....MM....",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"H": hx("#ffe08f"), "M": hx("#d9933b"), "D": hx("#99581d"),
    "R": hx("#7a272a"), "K": hx("#381f14")}))
FOOD_ICONS["kinako_dango"] = auto_outline(grid([
    "................",
    ".......HHH......",
    "......HKKKH.....",
    "......KKKKK.....",
    ".......WWW......",
    "......WWWWW.....",
    "......WCCCW.....",
    ".......GGG......",
    "......GGGGG.....",
    "......GDDDG.....",
    ".......SS.......",
    ".......SS.......",
    ".......SS.......",
    ".......SS.......",
    "................",
    "................",
], {"H": hx("#fff0b5"), "K": hx("#e3b659"), "W": hx("#fff9ed"), "C": hx("#dfd0b8"),
    "G": hx("#85cc49"), "D": hx("#4f9134"), "S": hx("#cfa067")}))
FOOD_ICONS["ginger_soda"] = make_bottle("#e6a629", "#e8f7fa", "#ffea94", "#ebb034", "#bf7a1b", "#fff5d1", "#e09f26")

# 3. West District (10)
FOOD_ICONS["salmon_onigiri"] = make_onigiri("#ff9978", "#de5a43")
FOOD_ICONS["ume_onigiri"] = make_onigiri("#e84863", "#ab1d3b")
FOOD_ICONS["tamago_sandwich"] = auto_outline(grid([
    "................",
    "................",
    ".....CCCCCC.....",
    "....CBBBBBBC....",
    "...CBBYYYYBBC...",
    "..CBBYYYYYYBBC..",
    "..CBBGGGGYYBBC..",
    ".CBBYYYYYYYYBBC.",
    ".CBBBBBBBBBBBBC.",
    ".CCCCCCCCCCCCCC.",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"C": hx("#b87c3e"), "B": hx("#fff6e3"), "Y": hx("#ffd442"), "G": hx("#6ac244")}))
FOOD_ICONS["chilled_soba_box"] = make_bento("#9e8c70", "#c2b093", "#8c7b60", "#5e503d", "#2c313d", "#6ec246", "#354a36")
FOOD_ICONS["nori_rice_cracker"] = auto_outline(grid([
    "................",
    "................",
    "....HHHHHHHH....",
    "...HMMMMMMMMH...",
    "..HMGGGGGGGGMH..",
    "..HMGGGGGGGGMH..",
    "..HMGGGGGGGGMH..",
    "..HMGGGGGGGGMH..",
    "..HMMDDDDDDMMH..",
    "...HMMMMMMMMH...",
    "....DDDDDDDD....",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"H": hx("#ffe094"), "M": hx("#d6963c"), "D": hx("#965c1e"), "G": hx("#27472a")}))
FOOD_ICONS["butter_potato_chips"] = auto_outline(grid([
    "................",
    "....RRRRRRRR....",
    "....YYYYYYYY....",
    "....RYYYYYYR....",
    "....RYHHHYYR....",
    "....RYHYYMYR....",
    "....RYYMMYYR....",
    "....RYHHHYYR....",
    "....RYYYYYYR....",
    "....RRRRRRRR....",
    "....YYYYYYYY....",
    "....RRRRRRRR....",
    "................",
    "................",
    "................",
    "................",
], {"R": hx("#e8462c"), "Y": hx("#ffcb38"), "H": hx("#fff2a6"), "M": hx("#d48a1c")}))
FOOD_ICONS["pudding_cup"] = auto_outline(grid([
    "................",
    "................",
    ".....BBBBBB.....",
    "....BBBBBBBB....",
    "....BYYYYYYB....",
    "...YYYYYYYYYY...",
    "...YYYYYYYYYY...",
    "...GGGGGGGGGG...",
    "...GGGGGGGGGG...",
    "....GGGGGGGG....",
    ".....GGGGGG.....",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"B": hx("#7a2c14"), "Y": hx("#ffde66"), "G": hx("#d4eef7")}))
FOOD_ICONS["maglev_sandwich_biscuit"] = auto_outline(grid([
    "................",
    "................",
    "...BBBBBBBBBB...",
    "..BHHHHHHHHHHB..",
    "..BBBBBBBBBBBB..",
    "..CCCCCCCCCCCC..",
    "..TTTTTTTTTTTT..",
    "..BBBBBBBBBBBB..",
    "..BMMMMMMMMMMB..",
    "...BBBBBBBBBB...",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"B": hx("#5b9bb8"), "H": hx("#9adcf0"), "M": hx("#396f8a"), "C": hx("#ffffff"), "T": hx("#80e8ff")}))
FOOD_ICONS["probiotic_drink"] = make_bottle("#e84359", "#ffffff", "#fff5ed", "#f7dfd0", "#e6c3b3", "#ff7585", "#ffffff")
FOOD_ICONS["yuzu_soda"] = make_bottle("#80d44e", "#ebfafc", "#f5ff8a", "#d9e838", "#9ec421", "#ffffff", "#75cc43")

# 4. East District (10)
FOOD_ICONS["ham_cheese_croissant"] = auto_outline(grid([
    "................",
    "................",
    ".....HHHHHH.....",
    "...HHMMMMMMHH...",
    "..HMMYPPPPYMMH..",
    ".HMMYYPPPPYYMMH.",
    ".HMMMDDDDDDMMMH.",
    "..DDDD....DDDD..",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"H": hx("#ffd478"), "M": hx("#cf7d2b"), "D": hx("#874416"), "Y": hx("#ffe859"), "P": hx("#f58ea1")}))
FOOD_ICONS["mushroom_toast"] = make_toast("#8f5529", "#f5dfba", "#e8c499", "#ba8556", "#6b4328")
FOOD_ICONS["strawberry_shortcake"] = auto_outline(grid([
    "................",
    "......RR........",
    ".....HRRM.......",
    "....WWWWWW......",
    "...WWWWWWWW.....",
    "...YYYYYYYY.....",
    "...RRRRRRRR.....",
    "...YYYYYYYY.....",
    "...WWWWWWWW.....",
    "...PPPPPPPP.....",
    "....PPPPPP......",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"R": hx("#e82c42"), "H": hx("#ff9199"), "M": hx("#a3142c"),
    "W": hx("#fffaf5"), "Y": hx("#ffde75"), "P": hx("#d6dde6")}))
FOOD_ICONS["matcha_roll"] = auto_outline(grid([
    "................",
    "................",
    "....GGGGGGGG....",
    "...GHHHHHHHHG...",
    "..GHGGGGGGGGHG..",
    "..GHGGWWWWGGHG..",
    "..GHGWGGGGWGHG..",
    "..GMMMWWWWMMMG..",
    "...GMMMMMMMMG...",
    "....DDDDDDDD....",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"G": hx("#6bb842"), "H": hx("#9ee362"), "M": hx("#468a2e"), "D": hx("#2a5923"), "W": hx("#fffaf0")}))
FOOD_ICONS["purple_sweet_potato_mont_blanc"] = auto_outline(grid([
    "................",
    ".......YY.......",
    "......PPPP......",
    ".....HPPPPN.....",
    "....HPPPPPPN....",
    "...HPPPPPPPPM...",
    "...MPPPPPPPPM...",
    "..MMMMMMMMMMMM..",
    "..CCCCCCCCCCCC..",
    "...DDDDDDDDDD...",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"Y": hx("#ffea80"), "H": hx("#da8cf2"), "P": hx("#a347cc"), "N": hx("#872fb0"),
    "M": hx("#651e8c"), "C": hx("#e8c384"), "D": hx("#966335")}))
FOOD_ICONS["caramel_waffle"] = auto_outline(grid([
    "................",
    "................",
    "...HHHHHHHHHH...",
    "..HMBMBMBMBMMH..",
    "..HBBBBBBBBBBH..",
    "..HMBMBMBMBMMH..",
    "..HBBBBBBBBBBH..",
    "..HMBMBMBMBMMH..",
    "...DDDDDDDDDD...",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"H": hx("#ffe085"), "M": hx("#e3a43b"), "B": hx("#a1591d"), "D": hx("#6e3610")}))
FOOD_ICONS["windmill_cookie"] = auto_outline(grid([
    "................",
    ".......HH.......",
    "......HMM.......",
    "...HH.HM.HH.....",
    "..HMM.HM.MMH....",
    "...MMHRRMHH.....",
    ".....RRRR.......",
    "...HHMRRM.HH....",
    "..HMMM.MM.MMH...",
    ".....MM..HMM....",
    "......MM........",
    ".......DD.......",
    "................",
    "................",
    "................",
    "................",
], {"H": hx("#fff0a8"), "M": hx("#d69f49"), "D": hx("#8f5a20"), "R": hx("#e64652")}))
FOOD_ICONS["iced_latte"] = make_iced_cup("#d69f6b", "#fffaf0", "#55b89e", "#ffffff", "#8f562e")
FOOD_ICONS["osmanthus_oolong"] = auto_outline(grid([
    "................",
    "....S.....S.....",
    ".....S...S......",
    "................",
    "...CCCCCCCCCC...",
    "..CTYYOYYOYYTC..",
    "..CTTTTTTTTTTC..",
    "..CCCCCCCCCCCC..",
    "...CCCCCCCCCC...",
    "....CCCCCCCC....",
    "....BBBBBBBB....",
    ".....BBBBBB.....",
    "................",
    "................",
    "................",
    "................",
], {"S": hx("#eef4f7"), "C": hx("#e6ece8"), "B": hx("#8c9993"),
    "T": hx("#d99936"), "Y": hx("#ffeb66"), "O": hx("#eb9b1c")}))
FOOD_ICONS["hojicha_milkshake"] = make_iced_cup("#bf8a62", "#fff5e8", "#d9664c", "#ffe6c9", "#78492d")

# 5. Airport (10)
FOOD_ICONS["black_pepper_beef_box"] = make_bento("#faf7eb", "#9c563b", "#6b3120", "#421c14", "#242830", "#211d24", "#70c443")
FOOD_ICONS["herb_chicken_pasta"] = make_noodles("#f2efe6", "#b8b4a8", "#ffd466", "#d49c36", "#f2bd80", "#4eb53e")
FOOD_ICONS["lemon_grilled_fish_rice"] = make_bento("#faf7eb", "#f2c66d", "#c78538", "#87501c", "#325870", "#fff04d", "#6ec244", fish=True)
FOOD_ICONS["roast_chicken_vegetable_wrap"] = auto_outline(grid([
    "................",
    "................",
    ".......HHH......",
    ".....HHMMGGH....",
    "....HMMRRGGMH...",
    "...HMMCCCCMMH...",
    "..HMMCCCCCCMH...",
    "..MMCCCCCCMM....",
    "...MMCCCCMM.....",
    "....DDDDDD......",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"H": hx("#ffe3a8"), "M": hx("#d49e58"), "C": hx("#b86430"),
    "G": hx("#62bd42"), "R": hx("#e84235"), "D": hx("#915e2a")}))
FOOD_ICONS["chickpea_salad_box"] = make_bowl("#88ad74", "#4d7041", "#9ee861", "#5ab83b", "#ffe39e", "#e84a3c", "#f5ce73", steam=False)
FOOD_ICONS["cheese_toast"] = make_toast("#a66730", "#faebd2", "#fff47a", "#ffc92b", "#d98816")
FOOD_ICONS["dried_fruit_nuts"] = auto_outline(grid([
    "................",
    "....BBBBBBBB....",
    "...BMMMMMMMMB...",
    "...BMHHHHHHMB...",
    "...BMYYRRYYMB...",
    "...BMRRYYRRMB...",
    "...BMNNYYNNMB...",
    "...BMMMMMMMBM...",
    "...BMMMMMMMMB...",
    "....DDDDDDDD....",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"B": hx("#d49d6a"), "M": hx("#b57a48"), "D": hx("#7a4a24"), "H": hx("#f7e3c8"),
    "Y": hx("#ffcb47"), "R": hx("#d93c4c"), "N": hx("#6e3f22")}))
FOOD_ICONS["freeze_dried_berry"] = auto_outline(grid([
    "................",
    "................",
    ".....RRR..PPP...",
    "....HRRRPHPPPM..",
    "....RRRRMPPPPM..",
    ".....MMM..DDD...",
    "...PPP..RRR.....",
    "..HPPPMHRRRM....",
    "..PPPPMRRRR.....",
    "...DDD..MMM.....",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
], {"R": hx("#e83856"), "H": hx("#ff99ad"), "M": hx("#991c3a"),
    "P": hx("#5e46b5"), "D": hx("#322270")}))
FOOD_ICONS["orange_electrolyte_water"] = make_bottle("#ff8c1a", "#ebfafc", "#ffd166", "#ff8e1c", "#cf520e", "#ffffff", "#ff7714")
FOOD_ICONS["cold_brew_green_tea"] = make_bottle("#4ea643", "#ebfafc", "#a3ed66", "#58b83d", "#2d7830", "#f5faed", "#72cf4a")

assert len(FOOD_ICONS) == 50, f"Expected 50 food icons, got {len(FOOD_ICONS)}"
for fid, img in FOOD_ICONS.items():
    img.save(TEX_CITY / f"{fid}.png", format="PNG")

# ---------------------------------------------------------------------------
# 2. Kitchen Station Textures, Blockstates, Models, Loot & Recipes
# ---------------------------------------------------------------------------
KITCHEN_SPRITES: dict[str, Image.Image] = {}

def make_kitchen_assets() -> None:
    # Prep board top & side
    oak0, oak1, oak2, oak3 = hx("#deb078"), hx("#c28e54"), hx("#996736"), hx("#664121")
    steel0, steel1, steel2 = hx("#e8eef2"), hx("#aebac4"), hx("#5c6875")

    pb_top = Image.new("RGBA", (16, 16), oak1)
    px = pb_top.load()
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                px[x, y] = oak3
            elif x in (1, 14) or y in (1, 14):
                px[x, y] = oak0
            elif y % 4 == 0:
                px[x, y] = oak2
            elif (x + y) % 5 == 0:
                px[x, y] = oak0
    # Embedded stainless knife blade + handle accent
    for x in range(4, 11):
        px[x, 5] = steel0
        px[x, 6] = steel1
    for x in range(11, 14):
        px[x, 5] = steel2
        px[x, 6] = steel2
    KITCHEN_SPRITES["prep_board_top"] = pb_top
    pb_top.save(TEX_BLOCK / "prep_board_top.png")

    pb_side = Image.new("RGBA", (16, 16), TRANSPARENT)
    spx = pb_side.load()
    for y in range(14, 16):
        for x in range(1, 15):
            spx[x, y] = oak1 if y == 14 else oak3
    KITCHEN_SPRITES["prep_board_side"] = pb_side
    pb_side.save(TEX_BLOCK / "prep_board_side.png")

    write_json(BLOCKSTATES / "prep_board.json", {
        "variants": {
            "facing=north": {"model": "academy:block/prep_board"},
            "facing=east":  {"model": "academy:block/prep_board", "y": 90},
            "facing=south": {"model": "academy:block/prep_board", "y": 180},
            "facing=west":  {"model": "academy:block/prep_board", "y": 270},
        }
    })
    write_json(MOD_BLOCK / "prep_board.json", {
        "textures": {"top": "academy:block/prep_board_top", "side": "academy:block/prep_board_side", "particle": "academy:block/prep_board_top"},
        "elements": [{
            "from": [1, 0, 1], "to": [15, 2, 15],
            "faces": {
                "up":    {"uv": [1, 1, 15, 15], "texture": "#top"},
                "down":  {"uv": [1, 1, 15, 15], "texture": "#top"},
                "north": {"uv": [1, 14, 15, 16], "texture": "#side"},
                "south": {"uv": [1, 14, 15, 16], "texture": "#side"},
                "west":  {"uv": [1, 14, 15, 16], "texture": "#side"},
                "east":  {"uv": [1, 14, 15, 16], "texture": "#side"},
            },
        }],
    })
    write_json(MOD_ITEM / "prep_board.json", {"parent": "academy:block/prep_board"})
    write_json(LOOT_BLOCKS / "prep_board.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}],
                   "entries": [{"type": "minecraft:item", "name": "academy:prep_board"}]}],
    })
    write_json(RECIPES / "prep_board.json", {
        "type": "minecraft:crafting_shaped",
        "category": "misc",
        "key": {"P": {"tag": "minecraft:planks"}, "I": {"item": "minecraft:iron_ingot"}},
        "pattern": ["PIP", "PPP"],
        "result": {"count": 1, "id": "academy:prep_board"},
    })

    # Induction Cooker textures
    c0, c1, c2 = hx("#e8eef2"), hx("#b8c4cf"), hx("#4e5966")
    glass_dark, glass_mid = hx("#1b2129"), hx("#28313d")
    coil_off, coil_lit, coil_hot = hx("#394657"), hx("#ff5b2b"), hx("#ffb84d")
    led_off, led_on = hx("#386578"), hx("#4ef2ff")

    for lit in (False, True):
        sfx = "_lit" if lit else ""
        top = Image.new("RGBA", (16, 16), c1)
        tpx = top.load()
        for y in range(16):
            for x in range(16):
                if x in (0, 15) or y in (0, 15):
                    tpx[x, y] = c2
                elif 2 <= x <= 13 and 2 <= y <= 13:
                    tpx[x, y] = glass_dark if (x + y) % 2 == 0 else glass_mid
        # Heating coil ring
        for x, y in [(6,5),(7,5),(8,5),(9,5),(5,6),(10,6),(5,7),(10,7),(5,8),(10,8),(5,9),(10,9),(6,10),(7,10),(8,10),(9,10)]:
            tpx[x, y] = coil_lit if lit else coil_off
        if lit:
            for x in (7, 8):
                for y in (7, 8):
                    tpx[x, y] = coil_hot
        KITCHEN_SPRITES[f"induction_cooker_top{sfx}"] = top
        top.save(TEX_BLOCK / f"induction_cooker_top{sfx}.png")

        front = Image.new("RGBA", (16, 16), c1)
        fpx = front.load()
        for x in range(16):
            fpx[x, 0] = c0; fpx[x, 1] = c0
            fpx[x, 15] = c2
        for y in range(3, 7):
            for x in range(2, 14):
                fpx[x, y] = glass_dark
        for x in range(4, 12):
            fpx[x, 4] = led_on if lit else led_off
        for y in range(9, 14):
            for x in range(3, 13):
                fpx[x, y] = c2 if y % 2 == 0 else c1
        KITCHEN_SPRITES[f"induction_cooker_front{sfx}"] = front
        front.save(TEX_BLOCK / f"induction_cooker_front{sfx}.png")

    side = Image.new("RGBA", (16, 16), c1)
    sd = side.load()
    for x in range(16):
        sd[x, 0] = c0; sd[x, 15] = c2
    for y in range(4, 12):
        sd[0, y] = c2; sd[15, y] = c2
        for x in range(3, 13):
            sd[x, y] = c0 if y == 4 else c1
    KITCHEN_SPRITES["induction_cooker_side"] = side
    side.save(TEX_BLOCK / "induction_cooker_side.png")

    bot = Image.new("RGBA", (16, 16), c2)
    KITCHEN_SPRITES["induction_cooker_bottom"] = bot
    bot.save(TEX_BLOCK / "induction_cooker_bottom.png")

    write_json(BLOCKSTATES / "induction_cooker.json", {
        "variants": {
            f"facing={f},lit={'true' if lit else 'false'}": {
                "model": f"academy:block/induction_cooker{'_lit' if lit else ''}",
                **({"y": rot} if rot else {}),
            }
            for f, rot in (("north", 0), ("east", 90), ("south", 180), ("west", 270))
            for lit in (False, True)
        }
    })
    for lit in (False, True):
        sfx = "_lit" if lit else ""
        write_json(MOD_BLOCK / f"induction_cooker{sfx}.json", {
            "parent": "minecraft:block/orientable_with_bottom",
            "textures": {
                "top": f"academy:block/induction_cooker_top{sfx}",
                "bottom": "academy:block/induction_cooker_bottom",
                "side": "academy:block/induction_cooker_side",
                "front": f"academy:block/induction_cooker_front{sfx}",
            },
        })
    write_json(MOD_ITEM / "induction_cooker.json", {"parent": "academy:block/induction_cooker"})
    write_json(LOOT_BLOCKS / "induction_cooker.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}],
                   "entries": [{"type": "minecraft:item", "name": "academy:induction_cooker"}]}],
    })
    write_json(RECIPES / "induction_cooker.json", {
        "type": "minecraft:crafting_shaped",
        "category": "misc",
        "key": {
            "I": {"item": "minecraft:iron_ingot"},
            "G": {"item": "minecraft:tinted_glass"},
            "C": {"item": "minecraft:copper_ingot"},
            "R": {"item": "minecraft:redstone"},
        },
        "pattern": ["IGI", "CRC", "III"],
        "result": {"count": 1, "id": "academy:induction_cooker"},
    })

make_kitchen_assets()

# ---------------------------------------------------------------------------
# 3. All 50 City Food Crafting Recipes
# ---------------------------------------------------------------------------
# Exact verified item IDs from vanilla MC 1.21.1 + academy crops/fruits
CITY_FOOD_RECIPES: dict[str, tuple[list[str], int]] = {
    # Canteen (10)
    "curry_chicken_rice":          (["academy:rice_panicle", "minecraft:cooked_chicken", "minecraft:carrot", "minecraft:potato", "academy:ginger"], 1),
    "teriyaki_chicken_bento":      (["academy:rice_panicle", "minecraft:cooked_chicken", "academy:soybean", "minecraft:sugar"], 1),
    "oyakodon":                    (["academy:rice_panicle", "minecraft:cooked_chicken", "minecraft:egg", "academy:scallion", "minecraft:bowl"], 1),
    "mushroom_beef_rice":          (["academy:rice_panicle", "minecraft:cooked_beef", "minecraft:brown_mushroom", "academy:scallion", "minecraft:bowl"], 1),
    "vegetable_tofu_rice":         (["academy:rice_panicle", "academy:soybean", "minecraft:carrot", "academy:scallion", "minecraft:bowl"], 1),
    "salted_mackerel_bento":       (["academy:rice_panicle", "minecraft:cooked_cod", "academy:ginger", "minecraft:dried_kelp"], 1),
    "tomato_egg_udon":             (["minecraft:wheat", "academy:tomato", "minecraft:egg", "academy:scallion", "minecraft:bowl"], 1),
    "cream_corn_soup":             (["academy:corn", "minecraft:milk_bucket", "minecraft:wheat", "minecraft:bowl"], 2),
    "campus_milk":                 (["minecraft:milk_bucket", "minecraft:sugar", "minecraft:glass_bottle"], 2),
    "training_barley_tea":         (["minecraft:wheat", "academy:tea_leaf", "minecraft:glass_bottle"], 2),

    # Food Street (10)
    "soy_sauce_ramen":             (["minecraft:wheat", "minecraft:cooked_porkchop", "minecraft:egg", "academy:soybean", "academy:scallion", "minecraft:bowl"], 1),
    "beef_yakisoba":               (["minecraft:wheat", "minecraft:cooked_beef", "academy:soybean", "academy:scallion", "minecraft:carrot"], 1),
    "fried_dumpling_set":          (["minecraft:wheat", "minecraft:cooked_porkchop", "academy:scallion", "academy:ginger"], 2),
    "takoyaki":                    (["minecraft:wheat", "minecraft:egg", "minecraft:ink_sac", "minecraft:dried_kelp", "academy:ginger"], 2),
    "scallion_chicken_skewer":     (["minecraft:cooked_chicken", "academy:scallion", "minecraft:stick"], 2),
    "soy_grilled_corn":            (["academy:corn", "academy:soybean", "minecraft:stick"], 1),
    "fried_tofu_rice_cake":        (["academy:soybean", "academy:rice_panicle", "minecraft:stick"], 2),
    "taiyaki":                     (["minecraft:wheat", "minecraft:egg", "minecraft:sugar", "academy:soybean"], 2),
    "kinako_dango":                (["academy:rice_panicle", "academy:soybean", "minecraft:sugar", "minecraft:stick"], 2),
    "ginger_soda":                 (["academy:ginger", "minecraft:sugar", "minecraft:glass_bottle"], 2),

    # West District (10)
    "salmon_onigiri":              (["academy:rice_panicle", "minecraft:cooked_salmon", "minecraft:dried_kelp"], 2),
    "ume_onigiri":                 (["academy:rice_panicle", "academy:plum", "minecraft:dried_kelp"], 2),
    "tamago_sandwich":             (["minecraft:bread", "minecraft:egg", "minecraft:egg", "minecraft:sugar"], 2),
    "chilled_soba_box":            (["academy:buckwheat", "academy:scallion", "minecraft:dried_kelp", "minecraft:ice"], 1),
    "nori_rice_cracker":           (["academy:rice_panicle", "minecraft:dried_kelp", "academy:soybean"], 2),
    "butter_potato_chips":         (["minecraft:baked_potato", "minecraft:milk_bucket", "minecraft:sugar"], 2),
    "pudding_cup":                 (["minecraft:egg", "minecraft:milk_bucket", "minecraft:sugar"], 2),
    "maglev_sandwich_biscuit":     (["minecraft:wheat", "minecraft:cocoa_beans", "minecraft:sugar", "minecraft:milk_bucket"], 2),
    "probiotic_drink":             (["minecraft:milk_bucket", "minecraft:sugar", "academy:lemon", "minecraft:glass_bottle"], 2),
    "yuzu_soda":                   (["academy:yuzu", "minecraft:sugar", "minecraft:glass_bottle"], 2),

    # East District (10)
    "ham_cheese_croissant":        (["minecraft:wheat", "minecraft:cooked_porkchop", "minecraft:milk_bucket", "minecraft:egg"], 2),
    "mushroom_toast":              (["minecraft:bread", "minecraft:brown_mushroom", "minecraft:red_mushroom", "minecraft:milk_bucket"], 2),
    "strawberry_shortcake":        (["minecraft:wheat", "minecraft:milk_bucket", "minecraft:sugar", "minecraft:egg", "academy:strawberry"], 1),
    "matcha_roll":                 (["minecraft:wheat", "minecraft:egg", "minecraft:milk_bucket", "minecraft:sugar", "academy:tea_leaf"], 2),
    "purple_sweet_potato_mont_blanc": (["academy:purple_sweet_potato", "minecraft:milk_bucket", "minecraft:sugar", "minecraft:wheat"], 2),
    "caramel_waffle":              (["minecraft:wheat", "minecraft:egg", "minecraft:sugar", "minecraft:milk_bucket"], 2),
    "windmill_cookie":             (["minecraft:wheat", "minecraft:sugar", "minecraft:sweet_berries"], 3),
    "iced_latte":                  (["academy:coffee_bean", "minecraft:milk_bucket", "minecraft:ice", "minecraft:glass_bottle"], 2),
    "osmanthus_oolong":            (["academy:tea_leaf", "academy:osmanthus_blossom", "minecraft:glass_bottle"], 2),
    "hojicha_milkshake":           (["academy:tea_leaf", "minecraft:milk_bucket", "minecraft:sugar", "minecraft:ice", "minecraft:glass_bottle"], 2),

    # Airport (10)
    "black_pepper_beef_box":       (["academy:rice_panicle", "minecraft:cooked_beef", "minecraft:carrot", "academy:soybean"], 1),
    "herb_chicken_pasta":          (["minecraft:wheat", "minecraft:cooked_chicken", "academy:tomato", "academy:scallion", "minecraft:bowl"], 1),
    "lemon_grilled_fish_rice":     (["academy:rice_panicle", "minecraft:cooked_salmon", "academy:lemon", "academy:scallion"], 1),
    "roast_chicken_vegetable_wrap":(["minecraft:wheat", "minecraft:cooked_chicken", "academy:tomato", "academy:corn"], 2),
    "chickpea_salad_box":          (["academy:chickpea", "academy:tomato", "academy:corn", "academy:lemon", "minecraft:bowl"], 1),
    "cheese_toast":                (["minecraft:bread", "minecraft:milk_bucket", "minecraft:egg"], 2),
    "dried_fruit_nuts":            (["academy:chickpea", "academy:plum", "minecraft:apple", "minecraft:sweet_berries"], 2),
    "freeze_dried_berry":          (["academy:strawberry", "minecraft:sweet_berries", "minecraft:sugar"], 2),
    "orange_electrolyte_water":    (["academy:orange", "minecraft:sugar", "minecraft:glass_bottle"], 2),
    "cold_brew_green_tea":         (["academy:tea_leaf", "minecraft:ice", "minecraft:glass_bottle"], 2),
}

assert len(CITY_FOOD_RECIPES) == 50, f"Expected 50 food recipes, got {len(CITY_FOOD_RECIPES)}"
for fid, (ings, out_count) in CITY_FOOD_RECIPES.items():
    assert fid in FOOD_ICONS, f"Recipe food id missing icon: {fid}"
    write_json(RECIPES / f"city_food_{fid}.json", {
        "type": "minecraft:crafting_shapeless",
        "category": "misc",
        "ingredients": [{"item": ing} for ing in ings],
        "result": {"count": out_count, "id": f"academy:{fid}"},
    })

# ---------------------------------------------------------------------------
# 4. Update zh_cn.json & en_us.json
# ---------------------------------------------------------------------------
ZH_EXTRA = {
    "block.academy.prep_board": "学园料理切配台",
    "academy.prep_board.hint": "手持刚收获的谷穗、作物或水果右键切配脱壳",
    "block.academy.induction_cooker": "学园智能电磁灶台",
    "academy.induction_cooker.cooking": "电磁灶台烹饪中：%d / %d tick（能量 %d）",
    "academy.induction_cooker.idle": "电磁灶台待机中（%d / %d 能量，右键放入生食/特产烹饪）",
    "academy.city_food.tip.cp": "回复 +%d CP 计算力",
    "academy.city_food.tip.overload": "缓解 -%d 过载",
}
EN_EXTRA = {
    "block.academy.prep_board": "Academy Prep Board",
    "academy.prep_board.hint": "Right-click with harvested panicles, crops, or fruits to prep",
    "block.academy.induction_cooker": "Academy Induction Cooker",
    "academy.induction_cooker.cooking": "Cooking: %d / %d ticks (Energy: %d)",
    "academy.induction_cooker.idle": "Induction Cooker Idle (%d / %d Energy — right-click with raw food to cook)",
    "academy.city_food.tip.cp": "+%d CP Recovery",
    "academy.city_food.tip.overload": "-%d Overload Relief",
}
for fname, extra in (("zh_cn.json", ZH_EXTRA), ("en_us.json", EN_EXTRA)):
    fpath = LANG_DIR / fname
    data = json.loads(fpath.read_text(encoding="utf-8"))
    data.update(extra)
    write_json(fpath, data)

# ---------------------------------------------------------------------------
# 5. Render 4x Visual QA Contact Sheet
# ---------------------------------------------------------------------------
all_entries = [(fid, img) for fid, img in FOOD_ICONS.items()] + list(KITCHEN_SPRITES.items())
cols = 10
rows_cnt = (len(all_entries) + cols - 1) // cols
cell_w, cell_h = 118, 92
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

qa_path = Path("/Volumes/Lenovo/tmp/city_foods_v2_icons_sheet.png")
qa_path.parent.mkdir(parents=True, exist_ok=True)
sheet.save(qa_path)
print(f"Generated 50 city food icons, {len(KITCHEN_SPRITES)} kitchen textures, and 52 crafting recipes. Sheet -> {qa_path}")
