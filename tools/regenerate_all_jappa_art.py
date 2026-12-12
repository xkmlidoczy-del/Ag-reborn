#!/Volumes/Lenovo/ACA_0.81.2/.venv/bin/python
"""
Regenerate all Stage 2 & Stage 3 sprites to modern Jappa / Farmer's Delight standard:
- 48 crop stage textures (borderless botanical silhouettes, directional hue-shifted lighting)
- 12 fruit leaf / sapling textures (organic foliage puffs, zero grid repetition)
- 30 agri seeds/produce/fruits item sprites (Sel-Out, matte vs glossy material contrast)
- Hydroponic planter, Prep board, Induction cooker block faces
- 50 asymmetrical bespoke City Food 2D icons (breaking container borders, varied vessels)
- 50 physical 3D food atlas micro-texture enhancements (preserving UV layout)
- Side-by-side Before vs After visual comparison sheet & full QA contact sheets
"""
from __future__ import annotations

import math
from pathlib import Path
from PIL import Image, ImageDraw

from jappa_pixel_engine import (
    JappaCanvas, TRANSPARENT, hex_to_rgb, make_ramp, upgrade_physical_atlas
)

ROOT = Path("/Volumes/Lenovo/ACA_0.81.2/work/gemini_domain_remake_20261128/repo")
ASSETS = ROOT / "source/src/main/resources/assets/academy"
TEX_BLOCK = ASSETS / "textures/block"
TEX_ITEM = ASSETS / "textures/item"
TEX_CITY = ASSETS / "textures/items/city"
TEX_PHYS = TEX_CITY / "physical"

# Rich natural Jappa material palette ramps
R_LEAF     = make_ramp("#4f9e3e", "FOLIAGE")
R_LEAF_DK  = make_ramp("#367d39", "FOLIAGE")
R_LEAF_LG  = make_ramp("#72bf49", "FOLIAGE")
R_LEAF_BLU = make_ramp("#518f5c", "FOLIAGE")
R_STEM     = make_ramp("#6b4c30", "WOOD")
R_SOIL     = make_ramp("#664631", "WOOD")
R_RED_STEM = make_ramp("#a65148", "BERRY_GLOSS")

R_RICE_GRN = make_ramp("#6cb543", "FOLIAGE")
R_GOLD_EAR = make_ramp("#dfb042", "CRISPY_BAKED")
R_WATER_BS = make_ramp("#589bc4", "GLASS_LIQUID")

R_CORN_YEL = make_ramp("#f0c03c", "CRISPY_BAKED")
R_TOMATO   = make_ramp("#d93b2b", "BERRY_GLOSS")
R_BERRY    = make_ramp("#de2f48", "BERRY_GLOSS")
R_PURPLE   = make_ramp("#8c3da6", "BERRY_GLOSS")
R_GINGER   = make_ramp("#cfa055", "CRISPY_BAKED")
R_CHICKPEA = make_ramp("#d9b473", "CRISPY_BAKED")
R_COFFEE   = make_ramp("#754229", "CRISPY_BAKED")
R_CHERRY_R = make_ramp("#bf2a2a", "BERRY_GLOSS")
R_CITRUS_O = make_ramp("#eb8623", "BERRY_GLOSS")
R_YUZU_Y   = make_ramp("#edc73b", "CRISPY_BAKED")
R_LEMON_Y  = make_ramp("#f2dc46", "CRISPY_BAKED")
R_OSMAN    = make_ramp("#f5ca47", "CRISPY_BAKED")
R_PLUM_G   = make_ramp("#7cc447", "FOLIAGE")

R_WHITE_RC = make_ramp("#f0eadc", "RICE_MATTE")
R_CREAM    = make_ramp("#faf2e1", "RICE_MATTE")
R_BREAD    = make_ramp("#d6984d", "CRISPY_BAKED")
R_PASTRY   = make_ramp("#e0aa57", "CRISPY_BAKED")
R_CHOC     = make_ramp("#5c3524", "WARM_FOOD")
R_CARAMEL  = make_ramp("#a85822", "BERRY_GLOSS")
R_CURRY    = make_ramp("#c77822", "BERRY_GLOSS")
R_KATSU    = make_ramp("#d18832", "CRISPY_BAKED")
R_TERIYAKI = make_ramp("#8f3f21", "BERRY_GLOSS")
R_BEEF     = make_ramp("#7a442d", "WARM_FOOD")
R_SALMON   = make_ramp("#eb7d5b", "BERRY_GLOSS")
R_FISH_SK  = make_ramp("#6b8fa6", "CERAMIC")
R_FISH_MT  = make_ramp("#ebdcc3", "RICE_MATTE")
R_EGG_Y    = make_ramp("#f2c238", "BERRY_GLOSS")
R_SOBA     = make_ramp("#9c8a72", "WARM_FOOD")
R_NOODLE   = make_ramp("#ebc96c", "CRISPY_BAKED")
R_MATCHA   = make_ramp("#6cb046", "FOLIAGE")

R_LACQUER  = make_ramp("#2b303d", "LACQUER")
R_LACQ_RED = make_ramp("#852c29", "LACQUER")
R_CER_WHT  = make_ramp("#d4d8de", "CERAMIC")
R_CER_BLU  = make_ramp("#476082", "CERAMIC")
R_CER_TER  = make_ramp("#b5503a", "BERRY_GLOSS")
R_WOOD_B   = make_ramp("#b07843", "WOOD")
R_NORI     = make_ramp("#29452e", "FOLIAGE")


def steam_wisp(c: JappaCanvas, x: int, y: int) -> None:
    col = (240, 245, 250, 150)
    col2 = (232, 238, 245, 95)
    c.set(x, y, col, outlineable=False)
    c.set(x + 1, y - 1, col2, outlineable=False)


# ---------------------------------------------------------------------------
# 1. 12 Botanical Crops (4 stages each, ZERO black outlines, bespoke silhouettes)
# ---------------------------------------------------------------------------
def build_crops() -> dict[str, Image.Image]:
    out: dict[str, Image.Image] = {}

    # 1) RICE: paddy reflection base -> slender reeds -> arching golden panicles
    for st in range(4):
        c = JappaCanvas()
        # Subtle water ripple glint at base on all paddy stages
        c.set(4, 15, R_WATER_BS[2], False); c.set(5, 15, R_WATER_BS[3], False)
        c.set(10, 15, R_WATER_BS[2], False); c.set(11, 15, R_WATER_BS[1], False)
        if st == 0:
            for bx in (4, 8, 12):
                c.bezier((bx, 15), (bx - 0.5, 13), (bx - 1, 10), R_RICE_GRN, width=0.6, outlineable=False)
                c.bezier((bx, 15), (bx + 0.6, 13), (bx + 1.2, 11), R_LEAF_LG, width=0.5, outlineable=False)
        elif st == 1:
            for i, bx in enumerate((3.5, 7.5, 11.5)):
                c.bezier((bx, 15), (bx - 1, 10), (bx - 2.2, 6.5), R_RICE_GRN, width=0.75, outlineable=False)
                c.bezier((bx + 0.5, 15), (bx + 1.4, 10), (bx + 2.2, 7.5), R_LEAF, width=0.7, outlineable=False)
                c.set(int(bx), 13 - i, R_LEAF[0], False)
        elif st == 2:
            for bx in (3.5, 8.0, 12.0):
                c.bezier((bx, 15), (bx, 9), (bx - 1.5, 3.5), R_LEAF, width=0.8, outlineable=False)
                c.bezier((bx, 12), (bx - 2.2, 8), (bx - 3.0, 5.5), R_RICE_GRN, width=0.7, outlineable=False)
                c.bezier((bx + 0.4, 11), (bx + 2.2, 8), (bx + 2.8, 5.0), R_LEAF_LG, width=0.7, outlineable=False)
        else:
            # Heavy golden drooping rice heads breaking top corners cleanly
            for i, bx in enumerate((4.0, 8.2, 12.2)):
                c.bezier((bx, 15), (bx - 0.5, 10), (bx - 2.5, 6), R_LEAF, width=0.75, outlineable=False)
                c.bezier((bx + 0.3, 14), (bx + 2.0, 9), (bx + 2.5, 7), R_LEAF_DK, width=0.7, outlineable=False)
                # Arching golden rice stalk + heavy grain clusters
                dir_x = -1 if i % 2 == 0 else 1
                c.bezier((bx, 15), (bx, 6), (bx + dir_x * 2.8, 2.2), R_LEAF_LG, width=0.8, outlineable=False)
                ex, ey = bx + dir_x * 2.8, 2.2
                c.ellipsoid(ex, ey, 1.8, 1.3, R_GOLD_EAR, "CRISPY", seed=10 + i, angle_deg=dir_x * 28, outlineable=False)
                c.ellipsoid(ex + dir_x * 1.1, ey + 1.8, 1.3, 1.1, R_GOLD_EAR, "CRISPY", seed=20 + i, outlineable=False)
        out[f"rice_stage{st}"] = c.to_image()

    # 2) SOYBEAN: broad leafy bush -> blossoms -> fuzzy plump green pods
    for st in range(4):
        c = JappaCanvas()
        if st == 0:
            c.bezier((8, 15), (7.5, 13), (7.5, 11), R_LEAF, 0.7, outlineable=False)
            c.leaf_puff(5.5, 11.2, 1.7, 1.1, R_LEAF_LG, seed=21, pockets=False)
            c.leaf_puff(10.0, 11.4, 1.6, 1.1, R_LEAF, seed=22, pockets=False)
        elif st == 1:
            c.bezier((8, 15), (8, 11), (8, 8), R_LEAF_DK, 0.75, outlineable=False)
            c.leaf_puff(5.2, 9.5, 2.5, 1.7, R_LEAF, seed=23)
            c.leaf_puff(10.6, 9.8, 2.4, 1.6, R_LEAF_LG, seed=24)
            c.leaf_puff(7.8, 7.6, 2.2, 1.5, R_LEAF_LG, seed=25)
        else:
            c.bezier((8, 15), (7.5, 10), (7.8, 5.5), R_LEAF_DK, 0.8, outlineable=False)
            c.leaf_puff(5.0, 8.8, 2.8, 2.2, R_LEAF, seed=26)
            c.leaf_puff(10.8, 8.4, 2.8, 2.1, R_LEAF_DK, seed=27)
            c.leaf_puff(8.0, 5.6, 3.0, 2.2, R_LEAF_LG, seed=28)
            if st == 2:
                for fx, fy in ((5, 7), (9, 5), (11, 8)):
                    c.set(fx, fy, (240, 226, 250, 255), False)
                    c.set(fx + 1, fy, (206, 178, 232, 255), False)
            else:
                for i, (px, py, ang) in enumerate(((4.8, 9.8, 25), (8.2, 8.2, -15), (10.6, 10.2, -25), (6.5, 5.5, 18))):
                    c.ellipsoid(px, py, 1.7, 0.9, R_LEAF_LG, "GLOSSY", seed=30 + i, angle_deg=ang, outlineable=False, allow_spec=True)
        out[f"soybean_stage{st}"] = c.to_image()

    # 3) CORN: sturdy stalk + sweeping blades + tassel + golden ears
    for st in range(4):
        c = JappaCanvas()
        if st == 0:
            c.bezier((8, 15), (8, 12), (8, 9.5), R_LEAF_LG, 0.85, outlineable=False)
            c.bezier((8, 12), (5.5, 10), (4.5, 9.5), R_LEAF, 0.65, outlineable=False)
            c.bezier((8, 12), (10.5, 10), (11.5, 10), R_LEAF_DK, 0.65, outlineable=False)
        elif st == 1:
            c.bezier((8, 15), (8, 9), (8, 5), R_LEAF, 0.9, outlineable=False)
            c.bezier((8, 11), (4.5, 8.5), (2.2, 9.5), R_LEAF_LG, 0.75, outlineable=False)
            c.bezier((8, 10), (11.5, 7.5), (13.8, 9.0), R_LEAF, 0.75, outlineable=False)
            c.bezier((8, 7), (5.2, 5.5), (3.5, 6.0), R_LEAF_LG, 0.65, outlineable=False)
        else:
            # Tall stalk + sweeping blades + feathery tassel at top
            c.bezier((8, 15), (7.8, 8), (8.0, 2.5), R_LEAF, 1.0, outlineable=False)
            c.bezier((8, 13), (3.8, 10), (1.5, 12.2), R_LEAF_DK, 0.85, outlineable=False)
            c.bezier((8, 11), (12.2, 8.5), (14.5, 11.0), R_LEAF, 0.85, outlineable=False)
            c.bezier((8, 8), (3.6, 5.5), (1.8, 7.5), R_LEAF_LG, 0.8, outlineable=False)
            c.bezier((8, 6.5), (12.0, 4.5), (14.0, 6.5), R_LEAF_LG, 0.75, outlineable=False)
            # Tassel crown
            c.bezier((8, 3), (6.5, 1.2), (5.2, 1.5), R_GOLD_EAR, 0.6, outlineable=False)
            c.bezier((8, 3), (9.5, 1.2), (10.8, 1.6), R_GOLD_EAR, 0.6, outlineable=False)
            c.set(8, 1, R_GOLD_EAR[3], False)
            if st == 3:
                c.ellipsoid(6.0, 8.2, 1.3, 2.3, R_CORN_YEL, "CRISPY", seed=41, angle_deg=-18, outlineable=False)
                c.ellipsoid(10.2, 6.2, 1.2, 2.2, R_CORN_YEL, "CRISPY", seed=42, angle_deg=20, outlineable=False)
                # Silky corn husks hugging cob base
                c.bezier((6.8, 10.2), (5.4, 9.2), (4.8, 7.8), R_LEAF_LG, 0.6, outlineable=False)
                c.bezier((9.4, 8.2), (10.8, 7.2), (11.2, 5.8), R_LEAF, 0.6, outlineable=False)
        out[f"corn_stage{st}"] = c.to_image()

    # 4) TOMATO: wooden stake + sprawling leafy clusters + glossy scarlet tomatoes
    for st in range(4):
        c = JappaCanvas()
        if st >= 1:
            # Vertical rustic wooden stake
            for y in range(2 if st >= 2 else 6, 16):
                c.set(9, y, R_STEM[2 if y % 3 else 1], False)
        if st == 0:
            c.bezier((7, 15), (7, 13), (6.5, 11), R_LEAF, 0.7, outlineable=False)
            c.leaf_puff(5.2, 11.4, 1.6, 1.0, R_LEAF_LG, seed=51, pockets=False)
            c.leaf_puff(8.8, 11.8, 1.5, 1.0, R_LEAF, seed=52, pockets=False)
        elif st == 1:
            c.leaf_puff(6.5, 10.5, 2.6, 1.8, R_LEAF, seed=53)
            c.leaf_puff(10.2, 9.2, 2.1, 1.5, R_LEAF_LG, seed=54)
            c.leaf_puff(7.2, 7.8, 2.0, 1.5, R_LEAF_LG, seed=55)
        else:
            c.leaf_puff(5.2, 9.5, 2.9, 2.3, R_LEAF_DK, seed=56)
            c.leaf_puff(10.6, 8.5, 2.8, 2.2, R_LEAF, seed=57)
            c.leaf_puff(7.8, 5.4, 3.2, 2.4, R_LEAF_LG, seed=58)
            c.leaf_puff(8.2, 11.8, 2.6, 1.6, R_LEAF_DK, seed=59)
            if st == 2:
                for fx, fy in ((5, 6), (10, 5), (6, 9)):
                    c.set(fx, fy, R_CORN_YEL[3], False); c.set(fx + 1, fy, R_CORN_YEL[2], False)
            else:
                for i, (tx, ty, tr) in enumerate(((4.8, 8.8, 1.6), (10.5, 7.6, 1.5), (7.6, 11.4, 1.4))):
                    c.ellipsoid(tx, ty, tr, tr * 0.9, R_TOMATO, "GLOSSY", seed=60 + i, outlineable=False, allow_spec=True)
                    c.set(int(tx), int(ty - 1), R_LEAF_LG[2], False)
        out[f"tomato_stage{st}"] = c.to_image()

    # 5) SCALLION: slender chives rising with smooth warm-white root base -> tubular green tips
    R_SC_WHT = make_ramp("#eef2e4", "RICE_MATTE")
    for st in range(4):
        c = JappaCanvas()
        cnt = st + 2
        xs = [4.0, 7.0, 10.0, 12.0, 5.5][:cnt]
        for i, bx in enumerate(xs):
            top_y = max(1.5, 11.5 - st * 2.8 + (i % 2) * 1.4)
            mid_y = (15 + top_y) / 2
            lean = -1.2 if i % 2 == 0 else 1.2
            # Lower white sheath
            c.bezier((bx, 15.5), (bx + lean * 0.2, 13.5), (bx + lean * 0.4, 12.2), R_SC_WHT, width=0.75, outlineable=False)
            # Upper tubular green blade
            c.bezier((bx + lean * 0.4, 12.2), (bx + lean * 0.6, mid_y), (bx + lean, top_y),
                     R_LEAF_LG if i % 2 == 0 else R_LEAF, width=0.65, outlineable=False)
            if st == 3 and i in (1, 2):
                # Delicate white flower pompom tip on mature stalks
                c.ellipsoid(bx + lean, top_y, 1.1, 1.0, R_CREAM, "MATTE", seed=70 + i, outlineable=False)
        out[f"scallion_stage{st}"] = c.to_image()

    # 6) BUCKWHEAT: signature reddish stems, heart foliage, delicate white florets -> triangular russet grains
    for st in range(4):
        c = JappaCanvas()
        if st == 0:
            c.bezier((8, 15), (7.5, 13), (7.5, 11), R_RED_STEM, 0.7, outlineable=False)
            c.leaf_puff(5.5, 11.2, 1.6, 1.1, R_LEAF_LG, seed=80, pockets=False)
            c.leaf_puff(10.0, 11.5, 1.5, 1.0, R_LEAF, seed=81, pockets=False)
        else:
            c.bezier((8, 15), (7, 10.5), (5.5, 6), R_RED_STEM, 0.75, outlineable=False)
            c.bezier((8, 14.5), (9.5, 10), (11, 6.5), R_RED_STEM, 0.75, outlineable=False)
            c.leaf_puff(5.4, 9.8, 2.2, 1.6, R_LEAF, seed=82)
            c.leaf_puff(10.4, 9.5, 2.2, 1.6, R_LEAF_LG, seed=83)
            if st >= 2:
                c.leaf_puff(7.8, 7.2, 2.3, 1.6, R_LEAF_DK, seed=84)
                top_ramp = R_CREAM if st == 2 else R_GINGER
                for i, (tx, ty) in enumerate(((4.8, 5.0), (8.2, 4.2), (11.4, 5.2))):
                    c.ellipsoid(tx, ty, 1.5, 1.2, top_ramp, "MATTE" if st == 2 else "CRISPY", seed=85 + i, outlineable=False)
        out[f"buckwheat_stage{st}"] = c.to_image()

    # 7) PURPLE SWEET POTATO: creeping heart-shaped leaves & peeking violet root tubers
    for st in range(4):
        c = JappaCanvas()
        if st == 0:
            c.leaf_puff(6, 13, 1.7, 1.1, R_LEAF_LG, seed=90, pockets=False)
            c.leaf_puff(10, 13.5, 1.6, 1.0, R_LEAF, seed=91, pockets=False)
        elif st == 1:
            c.leaf_puff(5.0, 12.2, 2.4, 1.5, R_LEAF, seed=92)
            c.leaf_puff(10.5, 12.4, 2.4, 1.5, R_LEAF_LG, seed=93)
            c.leaf_puff(8.0, 10.8, 2.2, 1.4, R_LEAF_LG, seed=94)
        else:
            c.leaf_puff(4.2, 10.2, 2.8, 1.8, R_LEAF, seed=95)
            c.leaf_puff(11.4, 10.4, 2.7, 1.8, R_LEAF_DK, seed=96)
            c.leaf_puff(8.0, 8.2, 3.2, 2.0, R_LEAF_LG, seed=97)
            c.bezier((4, 11.5), (7.5, 13.5), (12, 11.5), R_RED_STEM, 0.65, outlineable=False)
            if st == 3:
                c.ellipsoid(5.8, 14.0, 2.1, 1.3, R_PURPLE, "MATTE", seed=98, angle_deg=-15, outlineable=False)
                c.ellipsoid(10.4, 14.2, 1.9, 1.2, R_PURPLE, "MATTE", seed=99, angle_deg=18, outlineable=False)
        out[f"purple_sweet_potato_stage{st}"] = c.to_image()

    # 8) CHICKPEA: airy fern-like compound foliage -> creamy blossoms -> tan rounded pods
    for st in range(4):
        c = JappaCanvas()
        if st == 0:
            c.leaf_puff(6, 12.5, 1.5, 1.1, R_LEAF_LG, seed=101, pockets=False)
            c.leaf_puff(10, 12.5, 1.5, 1.1, R_LEAF_BLU, seed=102, pockets=False)
        else:
            for bx in (5.0, 8.0, 11.0):
                c.bezier((bx, 15), (bx, 10), (bx + (bx - 8) * 0.4, 6.0 if st >= 2 else 9.0), R_LEAF_DK, 0.65, outlineable=False)
            c.leaf_puff(4.8, 9.2, 2.2, 1.6, R_LEAF_BLU, seed=103)
            c.leaf_puff(11.0, 9.0, 2.2, 1.6, R_LEAF_LG, seed=104)
            c.leaf_puff(8.0, 6.6, 2.6, 1.9, R_LEAF, seed=105)
            if st == 2:
                for fx, fy in ((5, 7), (9, 6), (11, 8)):
                    c.set(fx, fy, R_CREAM[3], False)
            elif st == 3:
                for i, (px, py) in enumerate(((4.5, 9.8), (8.0, 8.5), (11.2, 9.6))):
                    c.ellipsoid(px, py, 1.5, 1.1, R_CHICKPEA, "CRISPY", seed=106 + i, outlineable=False)
        out[f"chickpea_stage{st}"] = c.to_image()

    # 9) STRAWBERRY: compact serrated rosette + crisp white petals -> ruby berries with warm seeds
    for st in range(4):
        c = JappaCanvas()
        if st == 0:
            c.leaf_puff(5.5, 13.0, 1.8, 1.1, R_LEAF_LG, seed=110, pockets=False)
            c.leaf_puff(10.0, 13.2, 1.7, 1.0, R_LEAF, seed=111, pockets=False)
        elif st == 1:
            c.leaf_puff(5.2, 11.4, 2.4, 1.7, R_LEAF, seed=112)
            c.leaf_puff(10.6, 11.6, 2.3, 1.6, R_LEAF_DK, seed=113)
            c.leaf_puff(8.0, 9.8, 2.4, 1.6, R_LEAF_LG, seed=114)
        else:
            c.leaf_puff(4.8, 10.6, 2.8, 2.1, R_LEAF_DK, seed=115)
            c.leaf_puff(11.0, 10.4, 2.8, 2.0, R_LEAF, seed=116)
            c.leaf_puff(8.0, 8.0, 3.0, 2.1, R_LEAF_LG, seed=117)
            if st == 2:
                for fx, fy in ((4, 9), (8, 7), (11, 10)):
                    c.set(fx, fy, R_CREAM[4], False); c.set(fx + 1, fy, R_CORN_YEL[3], False)
            else:
                for i, (bx, by) in enumerate(((4.5, 11.8), (8.0, 11.5), (11.2, 11.8))):
                    c.ellipsoid(bx, by, 1.5, 1.7, R_BERRY, "GLOSSY", seed=120 + i, outlineable=False, allow_spec=True)
                    c.set(int(bx), int(by + 0.4), R_CORN_YEL[3], False)
        out[f"strawberry_stage{st}"] = c.to_image()

    # 10) TEA BUSH: dark emerald woody hedge with bright sunlit yellow-green new tea tips
    for st in range(4):
        c = JappaCanvas()
        if st == 0:
            c.bezier((8, 15), (8, 13), (8, 11), R_STEM, 0.7, outlineable=False)
            c.leaf_puff(6.2, 11.2, 1.5, 1.0, R_LEAF_LG, seed=130, pockets=False)
            c.leaf_puff(9.8, 11.4, 1.4, 1.0, R_LEAF, seed=131, pockets=False)
        elif st == 1:
            c.bezier((8, 15), (8, 12), (8, 9.5), R_STEM, 0.8, outlineable=False)
            c.leaf_puff(5.5, 10.5, 2.4, 1.7, R_LEAF_DK, seed=132)
            c.leaf_puff(10.5, 10.5, 2.3, 1.7, R_LEAF, seed=133)
            c.leaf_puff(8.0, 8.2, 2.5, 1.8, R_LEAF_LG, seed=134)
        else:
            c.bezier((7, 15), (7.5, 12.5), (7.2, 10), R_STEM, 0.85, outlineable=False)
            c.bezier((9.5, 15), (9.0, 12.5), (9.2, 10), R_STEM, 0.8, outlineable=False)
            c.leaf_puff(4.8, 9.6, 2.8, 2.2, R_LEAF_DK, seed=135)
            c.leaf_puff(11.0, 9.4, 2.8, 2.2, R_LEAF_DK, seed=136)
            c.leaf_puff(8.0, 7.6, 3.4, 2.4, R_LEAF, seed=137)
            if st == 3:
                # Fresh vibrant chartreuse-jade tea buds crowning top of bush
                for i, (tx, ty) in enumerate(((4.2, 7.0), (7.5, 5.2), (10.8, 6.8), (6.0, 6.2))):
                    c.leaf_puff(tx, ty, 1.5, 1.1, R_RICE_GRN, seed=140 + i, pockets=False)
        out[f"tea_bush_stage{st}"] = c.to_image()

    # 11) COFFEE BUSH: glossy deep-green canopy -> jasmine blossoms -> rich crimson cherries
    for st in range(4):
        c = JappaCanvas()
        if st == 0:
            c.bezier((8, 15), (8, 12.5), (8, 10.5), R_STEM, 0.75, outlineable=False)
            c.leaf_puff(5.8, 10.8, 1.7, 1.1, R_LEAF, seed=150, pockets=False)
            c.leaf_puff(10.2, 10.8, 1.7, 1.1, R_LEAF_DK, seed=151, pockets=False)
        elif st == 1:
            c.bezier((8, 15), (8, 11.5), (8, 8.5), R_STEM, 0.85, outlineable=False)
            c.leaf_puff(5.2, 10.0, 2.5, 1.8, R_LEAF_DK, seed=152)
            c.leaf_puff(10.8, 9.8, 2.4, 1.8, R_LEAF, seed=153)
            c.leaf_puff(8.0, 7.5, 2.6, 1.8, R_LEAF, seed=154)
        else:
            c.bezier((8, 15), (8, 11), (8, 7), R_STEM, 0.9, outlineable=False)
            c.leaf_puff(4.8, 9.4, 2.9, 2.3, R_LEAF_DK, seed=155)
            c.leaf_puff(11.0, 9.0, 2.8, 2.3, R_LEAF_DK, seed=156)
            c.leaf_puff(8.0, 6.4, 3.2, 2.5, R_LEAF, seed=157)
            if st == 2:
                for fx, fy in ((4, 8), (8, 5), (11, 7), (6, 10)):
                    c.set(fx, fy, R_CREAM[4], False); c.set(fx, fy + 1, R_CREAM[2], False)
            else:
                for i, (cx, cy) in enumerate(((4.8, 8.8), (7.6, 6.5), (10.8, 8.2), (6.5, 10.2), (9.5, 10.0))):
                    c.ellipsoid(cx, cy, 1.1, 1.1, R_CHERRY_R, "GLOSSY", seed=160 + i, outlineable=False, allow_spec=True)
        out[f"coffee_bush_stage{st}"] = c.to_image()

    # 12) GINGER: reed-like green stalks sprouting from golden knobby rhizome
    for st in range(4):
        c = JappaCanvas()
        if st >= 2:
            c.ellipsoid(6.0, 14.3, 2.0, 1.2, R_GINGER, "CRISPY", seed=170, angle_deg=-10, outlineable=False)
            c.ellipsoid(9.6, 14.4, 1.8, 1.1, R_GINGER, "CRISPY", seed=171, angle_deg=14, outlineable=False)
        cnt = st + 2
        xs = [4.5, 7.5, 10.5, 6.0, 9.5][:cnt]
        for i, bx in enumerate(xs):
            top_y = max(2.2, 11.8 - st * 2.5 + (i % 2) * 1.4)
            lean = -1.3 if i % 2 == 0 else 1.4
            c.bezier((bx, 14.8), (bx + lean * 0.4, (14.8 + top_y) / 2), (bx + lean, top_y),
                     R_LEAF_LG if i % 2 == 0 else R_LEAF, width=0.72, outlineable=False)
        out[f"ginger_stage{st}"] = c.to_image()

    for name, img in out.items():
        img.save(TEX_BLOCK / f"{name}.png", format="PNG")
    return out


# ---------------------------------------------------------------------------
# 2. Fruit Trees: Organic Leaves + Asymmetric Branching Saplings
# ---------------------------------------------------------------------------
def build_trees() -> dict[str, Image.Image]:
    out: dict[str, Image.Image] = {}
    tree_defs = {
        "citrus":    (make_ramp("#469939", "FOLIAGE"), R_CITRUS_O, "fruit"),
        "osmanthus": (make_ramp("#55a140", "FOLIAGE"), R_OSMAN, "blossom"),
        "plum":      (make_ramp("#3f8f3b", "FOLIAGE"), R_PLUM_G, "fruit"),
    }
    for tid, (l_ramp, f_ramp, f_kind) in tree_defs.items():
        # Sapling (each with unique crown lean + Sel-Out)
        s = JappaCanvas()
        lean = -0.8 if tid == "citrus" else (0.7 if tid == "osmanthus" else -0.3)
        s.bezier((8, 14.5), (8 + lean * 0.4, 11), (8 + lean, 6.5), R_STEM, width=1.1, outlineable=True)
        s.bezier((8, 10), (5.5, 8.5), (4.8, 7.0), R_STEM, width=0.7, outlineable=True)
        s.bezier((8, 9.5), (10.8, 8.0), (11.5, 6.8), R_STEM, width=0.7, outlineable=True)
        s.ellipsoid(5.2, 6.4, 2.6, 2.2, l_ramp, "FOLIAGE", seed=201)
        s.ellipsoid(10.8, 6.2, 2.6, 2.2, l_ramp, "FOLIAGE", seed=202)
        s.ellipsoid(8.0 + lean, 4.4, 3.2, 2.6, l_ramp, "FOLIAGE", seed=203)
        s.apply_sel_out()
        sap_img = s.to_image()
        sap_img.save(TEX_BLOCK / f"{tid}_sapling.png", format="PNG")
        sap_img.save(TEX_ITEM / f"{tid}_sapling.png", format="PNG")
        out[f"{tid}_sapling"] = sap_img

        # 3-stage cutout leaves (airy negative space gaps + hue-shifted directional clusters)
        for st in (0, 1, 2):
            lc = JappaCanvas()
            puffs = [
                (2.5, 2.5, 2.5, 2.2), (7.8, 2.2, 2.7, 2.3), (13.0, 2.8, 2.4, 2.1),
                (3.8, 7.5, 2.8, 2.4), (9.5, 7.0, 2.8, 2.4), (13.8, 8.0, 2.1, 2.1),
                (2.2, 12.6, 2.3, 2.3), (7.5, 12.2, 2.8, 2.3), (12.8, 12.6, 2.6, 2.2),
            ]
            for pi, (px, py, rx, ry) in enumerate(puffs):
                lc.leaf_puff(px, py, rx, ry, l_ramp, seed=300 + st * 17 + pi)
            if st == 1:
                for fx, fy in ((3, 3), (10, 6), (5, 11), (13, 13)):
                    lc.set(fx, fy, R_CREAM[3], False); lc.set(fx + 1, fy, l_ramp[3], False)
            elif st == 2:
                spots = [(3.0, 3.2), (10.5, 5.2), (5.5, 11.2), (12.8, 12.4)]
                if f_kind == "blossom":
                    spots += [(7.8, 2.2), (2.2, 8.2), (9.0, 9.4)]
                    for si, (fx, fy) in enumerate(spots):
                        lc.ellipsoid(fx, fy, 1.3, 1.1, f_ramp, "MATTE", seed=350 + si, outlineable=False)
                else:
                    for si, (fx, fy) in enumerate(spots):
                        lc.ellipsoid(fx, fy, 1.5, 1.4, f_ramp, "GLOSSY", seed=360 + si, outlineable=False, allow_spec=True)
            l_img = lc.to_image()
            l_img.save(TEX_BLOCK / f"{tid}_leaves_stage{st}.png", format="PNG")
            out[f"{tid}_leaves_stage{st}"] = l_img

    return out


# ---------------------------------------------------------------------------
# 3. 30 Agri Item Sprites (Seeds, Produce, Fruits)
# ---------------------------------------------------------------------------
def build_agri_items() -> dict[str, Image.Image]:
    out: dict[str, Image.Image] = {}

    def save_it(name: str, c: JappaCanvas) -> None:
        c.apply_sel_out()
        img = c.to_image()
        img.save(TEX_ITEM / f"{name}.png", format="PNG")
        out[name] = img

    # Rice panicle
    c = JappaCanvas()
    c.bezier((4, 13), (8, 9), (12, 4), R_LEAF_LG, width=0.75)
    for i, (px, py) in enumerate(((11.2, 4.0), (9.5, 5.8), (7.8, 7.6), (12.0, 6.2), (10.0, 8.2))):
        c.ellipsoid(px, py, 1.6, 1.0, R_GOLD_EAR, "CRISPY", seed=400 + i, angle_deg=-35)
    save_it("rice_panicle", c)

    # Soybean
    c = JappaCanvas()
    c.ellipsoid(9.2, 5.8, 3.8, 1.8, R_RICE_GRN, "GLOSSY", seed=410, angle_deg=-25, allow_spec=True)
    c.ellipsoid(7.2, 10.2, 3.8, 1.8, R_LEAF_LG, "GLOSSY", seed=411, angle_deg=-15, allow_spec=True)
    for bx, by in ((7.6, 6.2), (10.0, 5.2), (5.8, 10.6), (8.4, 9.8)):
        c.set(int(bx), int(by), R_RICE_GRN[3])
    save_it("soybean", c)

    # Sweet Corn
    c = JappaCanvas()
    c.ellipsoid(8.0, 7.4, 2.5, 4.4, R_CORN_YEL, "CRISPY", seed=420, angle_deg=18)
    c.bezier((5.2, 12.8), (4.2, 10.0), (4.8, 6.5), R_LEAF_LG, width=0.95)
    c.bezier((10.5, 13.0), (11.5, 10.2), (10.8, 7.0), R_LEAF, width=0.95)
    c.ellipsoid(8.0, 12.2, 2.4, 1.4, R_LEAF_DK, "FOLIAGE", seed=421)
    save_it("corn", c)

    # Tomato
    c = JappaCanvas()
    c.ellipsoid(8.0, 8.6, 4.6, 4.0, R_TOMATO, "GLOSSY", seed=430, allow_spec=True)
    c.bezier((8.0, 5.2), (6.0, 4.2), (4.8, 4.8), R_LEAF_LG, width=0.7)
    c.bezier((8.0, 5.2), (10.0, 4.2), (11.4, 4.8), R_LEAF, width=0.7)
    c.set(8, 3, R_LEAF[1]); c.set(8, 4, R_LEAF_LG[2])
    save_it("tomato", c)

    # Scallion
    c = JappaCanvas()
    c.bezier((3.5, 12.8), (5.5, 10.5), (7.5, 8.5), make_ramp("#eef2e4", "RICE_MATTE"), width=1.15)
    c.bezier((7.5, 8.5), (10.0, 6.0), (12.6, 3.2), R_LEAF_LG, width=0.95)
    c.bezier((4.8, 13.2), (7.2, 11.2), (13.2, 5.2), R_LEAF, width=0.8)
    save_it("scallion", c)

    # Buckwheat
    c = JappaCanvas()
    c.bezier((8, 13.5), (7.5, 9), (6, 5), R_RED_STEM, 0.75)
    c.bezier((8, 12.5), (9.5, 9), (10.8, 5.5), R_RED_STEM, 0.7)
    for i, (bx, by) in enumerate(((5.5, 5.0), (8.2, 4.0), (10.8, 5.5), (4.8, 8.0))):
        c.ellipsoid(bx, by, 1.6, 1.4, R_GINGER, "CRISPY", seed=440 + i)
    save_it("buckwheat", c)

    # Purple Sweet Potato
    c = JappaCanvas()
    c.ellipsoid(8.2, 8.2, 4.8, 2.6, R_PURPLE, "MATTE", seed=450, angle_deg=-30)
    # Sliced warm golden interior reveal at tip
    c.ellipsoid(5.2, 10.6, 1.5, 1.3, R_CREAM, "RICE", seed=451)
    save_it("purple_sweet_potato", c)

    # Chickpea
    c = JappaCanvas()
    for i, (cx, cy) in enumerate(((6.0, 6.2), (10.2, 6.8), (7.5, 10.2))):
        c.ellipsoid(cx, cy, 2.3, 2.0, R_CHICKPEA, "CRISPY", seed=460 + i, angle_deg=i * 25)
    save_it("chickpea", c)

    # Strawberry
    c = JappaCanvas()
    c.ellipsoid(8.0, 8.8, 4.0, 4.4, R_BERRY, "GLOSSY", seed=470, allow_spec=True)
    for sx, sy in ((6, 8), (9, 7), (7, 10), (10, 10), (8, 12)):
        c.set(sx, sy, R_CORN_YEL[3])
    c.leaf_puff(8.0, 4.6, 2.8, 1.2, R_LEAF_LG, seed=471, pockets=False)
    save_it("strawberry", c)

    # Tea Leaf
    c = JappaCanvas()
    c.bezier((6.5, 12.5), (8.0, 10.0), (9.5, 7.0), R_STEM, width=0.75)
    c.ellipsoid(5.6, 7.6, 2.8, 1.8, R_RICE_GRN, "GLOSSY", seed=480, angle_deg=-25, allow_spec=True)
    c.ellipsoid(10.0, 5.8, 3.0, 1.9, R_LEAF_LG, "GLOSSY", seed=481, angle_deg=20, allow_spec=True)
    save_it("tea_leaf", c)

    # Coffee Bean
    c = JappaCanvas()
    c.ellipsoid(5.8, 6.6, 2.6, 3.2, R_COFFEE, "CRISPY", seed=490, angle_deg=-15)
    c.ellipsoid(10.2, 9.2, 2.6, 3.2, R_COFFEE, "CRISPY", seed=491, angle_deg=18)
    for y in range(5, 9):
        c.set(6, y, R_COFFEE[0])
    for y in range(7, 11):
        c.set(10, y, R_COFFEE[0])
    save_it("coffee_bean", c)

    # Ginger
    c = JappaCanvas()
    c.ellipsoid(8.2, 8.6, 4.0, 2.3, R_GINGER, "CRISPY", seed=500, angle_deg=-18)
    c.ellipsoid(6.0, 6.2, 1.8, 2.2, R_GINGER, "CRISPY", seed=501, angle_deg=-35)
    c.ellipsoid(11.4, 9.8, 1.7, 1.8, R_GINGER, "CRISPY", seed=502, angle_deg=20)
    save_it("ginger", c)

    # Fruits (Yuzu, Orange, Lemon, Osmanthus Blossom, Plum)
    c = JappaCanvas()
    c.ellipsoid(8.0, 8.6, 4.4, 4.0, R_YUZU_Y, "GLOSSY", seed=510, allow_spec=True)
    c.ellipsoid(7.8, 4.8, 1.2, 0.9, R_YUZU_Y, "GLOSSY", seed=511)
    c.leaf_puff(9.8, 4.2, 1.8, 0.9, R_LEAF_LG, seed=512, pockets=False)
    save_it("yuzu", c)

    c = JappaCanvas()
    c.ellipsoid(8.0, 8.4, 4.4, 4.2, R_CITRUS_O, "GLOSSY", seed=520, allow_spec=True)
    c.leaf_puff(9.2, 4.0, 2.0, 1.0, R_LEAF, seed=521, pockets=False)
    save_it("orange", c)

    c = JappaCanvas()
    c.ellipsoid(8.0, 8.4, 4.6, 3.1, R_LEMON_Y, "GLOSSY", seed=530, angle_deg=-22, allow_spec=True)
    c.set(4, 10, R_LEMON_Y[2]); c.set(12, 6, R_LEMON_Y[3])
    c.leaf_puff(9.8, 4.8, 1.6, 0.9, R_LEAF_LG, seed=531, pockets=False)
    save_it("lemon", c)

    c = JappaCanvas()
    c.bezier((6.5, 13), (8, 9.5), (9.5, 6), R_STEM, width=0.75)
    c.leaf_puff(5.5, 10.5, 2.0, 1.2, R_LEAF, seed=540, pockets=False)
    for i, (fx, fy) in enumerate(((5.8, 5.2), (10.0, 4.8), (8.4, 7.6), (11.2, 8.5))):
        c.ellipsoid(fx, fy, 1.7, 1.5, R_OSMAN, "MATTE", seed=541 + i)
        c.set(int(fx), int(fy), R_CITRUS_O[3])
    save_it("osmanthus_blossom", c)

    c = JappaCanvas()
    c.ellipsoid(8.0, 8.6, 4.0, 4.1, R_PLUM_G, "GLOSSY", seed=550, allow_spec=True)
    c.set(8, 5, R_PLUM_G[0])
    c.leaf_puff(9.6, 4.2, 1.7, 0.9, R_LEAF_DK, seed=551, pockets=False)
    save_it("plum", c)

    # 10 Seeds (organic, clean hue-shifted grain/seed silhouettes)
    SEED_DEFS = {
        "rice_seeds":        (R_GOLD_EAR, "CRISPY", 3),
        "soybean_seeds":     (make_ramp("#d9cf82", "CRISPY_BAKED"), "MATTE", 3),
        "corn_seeds":        (R_CORN_YEL, "GLOSSY", 4),
        "tomato_seeds":      (make_ramp("#e8cf8e", "CRISPY_BAKED"), "MATTE", 4),
        "scallion_seeds":    (make_ramp("#525866", "LACQUER"), "MATTE", 4),
        "buckwheat_seeds":   (R_GINGER, "CRISPY", 3),
        "chickpea_seeds":    (R_CHICKPEA, "CRISPY", 3),
        "strawberry_seeds":  (make_ramp("#e0994f", "CRISPY_BAKED"), "MATTE", 4),
        "tea_seeds":         (R_STEM, "MATTE", 3),
        "coffee_seeds":      (make_ramp("#a6c478", "FOLIAGE"), "GLOSSY", 3),
    }
    for s_idx, (sid, (sramp, smat, scnt)) in enumerate(SEED_DEFS.items()):
        c = JappaCanvas()
        coords = [(5.2, 5.5), (10.4, 6.2), (6.5, 10.6), (11.0, 10.8)][:scnt]
        for k, (sx, sy) in enumerate(coords):
            c.ellipsoid(sx, sy, 1.8 if scnt == 3 else 1.5, 1.4, sramp, smat,
                        seed=600 + s_idx * 10 + k, angle_deg=(k * 37) % 180)
        save_it(sid, c)

    return out


# ---------------------------------------------------------------------------
# 4. Hydroponic Planter & Kitchen Stations (matte composite + oak bevels)
# ---------------------------------------------------------------------------
def build_stations() -> dict[str, Image.Image]:
    out: dict[str, Image.Image] = {}
    R_COMP = make_ramp("#cfd9e0", "CERAMIC")
    R_CYAN = make_ramp("#38d6f0", "GLASS_LIQUID")
    R_COIL = make_ramp("#e85a2c", "BERRY_GLOSS")

    for lit in (False, True):
        sfx = "_lit" if lit else ""
        # Hydroponic Planter side & top
        side = Image.new("RGBA", (16, 16), R_COMP[2])
        spx = side.load()
        for x in range(16):
            spx[x, 0] = R_COMP[4]; spx[x, 1] = R_COMP[3]
            spx[x, 14] = R_COMP[1]; spx[x, 15] = R_COMP[0]
        for y in range(2, 14):
            spx[0, y] = R_COMP[3] if y < 8 else R_COMP[1]
            spx[15, y] = R_COMP[1] if y < 8 else R_COMP[0]
        for y in range(4, 12):
            for x in range(2, 14):
                spx[x, y] = R_LACQUER[1] if x > 8 or y > 8 else R_LACQUER[2]
        for x in range(3, 13):
            spx[x, 6] = R_CYAN[4] if lit else R_CER_BLU[2]
            spx[x, 7] = R_CYAN[3] if lit else R_CER_BLU[1]
            spx[x, 8] = R_CYAN[2] if lit else R_CER_BLU[0]
            spx[x, 9] = R_LEAF_LG[2] if (x % 2 == 0 and lit) else R_LACQUER[0]
        side.save(TEX_BLOCK / f"hydroponic_planter_side{sfx}.png")
        out[f"hydroponic_planter_side{sfx}"] = side

        top = Image.new("RGBA", (16, 16), R_COMP[3])
        tpx = top.load()
        for y in range(16):
            for x in range(16):
                if x == 0 or y == 0: tpx[x, y] = R_COMP[4]
                elif x == 15 or y == 15: tpx[x, y] = R_COMP[0]
                elif x in (1, 14) or y in (1, 14): tpx[x, y] = R_COMP[2]
                elif x in (2, 13) or y in (2, 13): tpx[x, y] = R_CYAN[4 if lit else 1]
                else:
                    tpx[x, y] = R_LACQUER[0 if (x + y) % 3 == 0 else 1]
                    if lit and x in (5, 10) and y in (5, 10):
                        tpx[x, y] = R_CYAN[4]
        top.save(TEX_BLOCK / f"hydroponic_planter_top{sfx}.png")
        out[f"hydroponic_planter_top{sfx}"] = top

    bot = Image.new("RGBA", (16, 16), R_COMP[1])
    bpx = bot.load()
    for y in range(2, 14):
        for x in range(2, 14):
            bpx[x, y] = R_LACQUER[1 if (x + y) % 2 == 0 else 0]
    bot.save(TEX_BLOCK / "hydroponic_planter_bottom.png")
    out["hydroponic_planter_bottom"] = bot

    # Prep Board top & side (beveled oak woodgrain + forged chef knife)
    pb_top = Image.new("RGBA", (16, 16), R_WOOD_B[2])
    ppx = pb_top.load()
    for y in range(16):
        for x in range(16):
            if x == 0 or y == 0: ppx[x, y] = R_WOOD_B[3]
            elif x == 15 or y == 15: ppx[x, y] = R_WOOD_B[0]
            elif (y % 4 == 0 and (x + y) % 3 != 0): ppx[x, y] = R_WOOD_B[1]
            elif (x + y * 2) % 7 == 0: ppx[x, y] = R_WOOD_B[3]
    for x in range(4, 11):
        ppx[x, 5] = R_CER_WHT[4]; ppx[x, 6] = R_CER_WHT[2]
    for x in range(11, 14):
        ppx[x, 5] = R_LACQUER[1]; ppx[x, 6] = R_LACQUER[0]
    pb_top.save(TEX_BLOCK / "prep_board_top.png")
    out["prep_board_top"] = pb_top

    pb_side = Image.new("RGBA", (16, 16), TRANSPARENT)
    spx = pb_side.load()
    for x in range(1, 15):
        spx[x, 14] = R_WOOD_B[2]; spx[x, 15] = R_WOOD_B[0]
    pb_side.save(TEX_BLOCK / "prep_board_side.png")
    out["prep_board_side"] = pb_side

    # Induction Cooker
    for lit in (False, True):
        sfx = "_lit" if lit else ""
        top = Image.new("RGBA", (16, 16), R_COMP[2])
        tpx = top.load()
        for y in range(16):
            for x in range(16):
                if x == 0 or y == 0: tpx[x, y] = R_COMP[4]
                elif x == 15 or y == 15: tpx[x, y] = R_COMP[0]
                elif 2 <= x <= 13 and 2 <= y <= 13:
                    tpx[x, y] = R_LACQUER[0 if (x + y) % 2 == 0 else 1]
        for x, y in [(6,5),(7,5),(8,5),(9,5),(5,6),(10,6),(5,7),(10,7),(5,8),(10,8),(5,9),(10,9),(6,10),(7,10),(8,10),(9,10)]:
            tpx[x, y] = R_COIL[3 if lit else 0] if lit else R_LACQUER[3]
        if lit:
            for x in (7, 8):
                for y in (7, 8):
                    tpx[x, y] = R_COIL[4]
        top.save(TEX_BLOCK / f"induction_cooker_top{sfx}.png")
        out[f"induction_cooker_top{sfx}"] = top

        front = Image.new("RGBA", (16, 16), R_COMP[2])
        fpx = front.load()
        for x in range(16):
            fpx[x, 0] = R_COMP[4]; fpx[x, 1] = R_COMP[3]; fpx[x, 15] = R_COMP[0]
        for y in range(3, 7):
            for x in range(2, 14):
                fpx[x, y] = R_LACQUER[0]
        for x in range(4, 12):
            fpx[x, 4] = R_CYAN[4] if lit else R_CER_BLU[1]
        for y in range(9, 14):
            for x in range(3, 13):
                fpx[x, y] = R_COMP[1 if y % 2 == 0 else 2]
        front.save(TEX_BLOCK / f"induction_cooker_front{sfx}.png")
        out[f"induction_cooker_front{sfx}"] = front

    ic_side = Image.new("RGBA", (16, 16), R_COMP[2])
    spx = ic_side.load()
    for x in range(16):
        spx[x, 0] = R_COMP[4]; spx[x, 15] = R_COMP[0]
    for y in range(4, 12):
        for x in range(3, 13):
            spx[x, y] = R_COMP[3 if y == 4 else 1]
    ic_side.save(TEX_BLOCK / "induction_cooker_side.png")
    out["induction_cooker_side"] = ic_side

    ic_bot = Image.new("RGBA", (16, 16), R_COMP[0])
    ic_bot.save(TEX_BLOCK / "induction_cooker_bottom.png")
    out["induction_cooker_bottom"] = ic_bot

    return out


# ---------------------------------------------------------------------------
# 5. All 50 Bespoke Jappa-Style City Food Icons (asymmetrical & material-accurate)
# ---------------------------------------------------------------------------
def build_city_foods() -> dict[str, Image.Image]:
    out: dict[str, Image.Image] = {}

    def bento_dish(box_ramp, rice_pos, main_fn, garn_pos=(2.8, 12.2)) -> JappaCanvas:
        c = JappaCanvas()
        # Wide rounded-square lacquer tray filling canvas with natural depth & rim bevel
        c.rounded_box(8.0, 8.6, 6.2, 4.9, 1.6, box_ramp, "MATTE", seed=700, angle_deg=-4)
        c.rounded_box(8.0, 8.2, 5.4, 4.1, 1.2, box_ramp, "MATTE", seed=701, angle_deg=-4)
        # Generous fluffy matte rice bed on left side
        rx, ry = rice_pos
        c.rounded_box(rx, ry, 2.3, 3.0, 1.0, R_WHITE_RC, "RICE", seed=702, angle_deg=-4)
        c.set(int(rx), int(ry - 1), (46, 52, 64, 255))
        c.set(int(rx - 1), int(ry + 1), (46, 52, 64, 255))
        # Main glaze/fried entrée filling right compartment cleanly
        main_fn(c)
        # Fresh green shiso / garnish leaf breaking lower-left border!
        gx, gy = garn_pos
        c.leaf_puff(gx, gy, 1.6, 1.2, R_LEAF_LG, seed=703, pockets=False)
        return c

    def bowl_dish(bowl_ramp, rice_under, top_fn, steam=True) -> JappaCanvas:
        c = JappaCanvas()
        # Outer ceramic bowl body
        c.ellipsoid(8.0, 10.6, 5.2, 3.3, bowl_ramp, "GLOSSY", seed=710)
        # Rim & interior rim shadow
        c.ellipsoid(8.0, 8.0, 5.8, 2.6, R_CREAM if bowl_ramp == R_CER_WHT else bowl_ramp, "MATTE", seed=711)
        if rice_under:
            c.ellipsoid(8.0, 7.6, 4.6, 2.0, R_WHITE_RC, "RICE", seed=712)
        top_fn(c)
        if steam:
            steam_wisp(c, 5, 3); steam_wisp(c, 10, 2)
        return c

    def noodle_dish(bowl_ramp, broth_ramp, noodle_ramp, top_fn, chopsticks=True) -> JappaCanvas:
        c = JappaCanvas()
        c.ellipsoid(8.0, 10.8, 5.2, 3.2, bowl_ramp, "GLOSSY", seed=720)
        c.ellipsoid(8.0, 8.2, 5.7, 2.5, bowl_ramp, "MATTE", seed=721)
        c.ellipsoid(8.0, 7.9, 4.8, 1.9, broth_ramp, "GLOSSY", seed=722, allow_spec=True)
        # Textured wavy noodle mound
        c.ellipsoid(7.5, 7.3, 3.4, 1.6, noodle_ramp, "CRISPY", seed=723)
        top_fn(c)
        if chopsticks:
            # Angled bamboo chopsticks breaking upper-right silhouette!
            c.bezier((7.5, 5.0), (10.5, 3.2), (13.8, 1.8), R_WOOD_B, width=0.55)
            c.bezier((8.5, 5.8), (11.5, 4.2), (14.4, 3.0), R_WOOD_B, width=0.55)
        steam_wisp(c, 4, 3)
        return c

    def bottle_drink(shape_kind: str, liq_ramp, cap_ramp, label_ramp, ice_or_garn: str | None = None) -> JappaCanvas:
        c = JappaCanvas()
        if shape_kind == "carton":
            # Milk carton with pitched gable top
            c.ellipsoid(8.0, 9.6, 3.8, 4.2, R_WHITE_RC, "MATTE", seed=730)
            c.ellipsoid(8.0, 4.6, 3.2, 1.8, R_WHITE_RC, "MATTE", seed=731)
            c.ellipsoid(8.0, 9.2, 3.6, 2.0, liq_ramp, "GLOSSY", seed=732, allow_spec=True)
            c.set(6, 5, R_CER_BLU[3]); c.set(10, 5, R_CER_BLU[1])
        elif shape_kind == "tall_tea":
            # Tall slender tea/electrolyte bottle
            c.ellipsoid(8.0, 9.6, 3.3, 4.4, liq_ramp, "GLASS_LIQUID", seed=733, allow_spec=True)
            c.ellipsoid(8.0, 4.8, 1.8, 1.8, liq_ramp, "GLASS_LIQUID", seed=734)
            c.ellipsoid(8.0, 2.6, 1.6, 0.9, cap_ramp, "MATTE", seed=735)
            c.ellipsoid(8.0, 9.6, 3.1, 1.8, label_ramp, "MATTE", seed=736)
        elif shape_kind == "soda":
            # Classic glass soda bottle with bubbly shoulder specular
            c.ellipsoid(8.0, 10.2, 3.5, 3.8, liq_ramp, "GLASS_LIQUID", seed=737, allow_spec=True)
            c.ellipsoid(8.0, 5.2, 1.7, 2.4, liq_ramp, "GLASS_LIQUID", seed=738)
            c.ellipsoid(8.0, 2.4, 1.4, 0.8, cap_ramp, "MATTE", seed=739)
            c.ellipsoid(8.0, 10.2, 2.6, 1.4, label_ramp, "MATTE", seed=740)
            c.set(6, 7, (238, 250, 255, 255))
        elif shape_kind == "probiotic":
            # Cute chubby waisted probiotic yogurt bottle
            c.ellipsoid(8.0, 10.6, 3.6, 3.2, liq_ramp, "GLOSSY", seed=741, allow_spec=True)
            c.ellipsoid(8.0, 6.2, 2.5, 1.8, liq_ramp, "MATTE", seed=742)
            c.ellipsoid(8.0, 3.4, 2.2, 1.0, cap_ramp, "BERRY_GLOSS", seed=743)
            c.ellipsoid(8.0, 10.4, 3.4, 1.2, label_ramp, "MATTE", seed=744)
        elif shape_kind == "iced_cup":
            # Domed cafe cup with angled straw & cream swirl
            c.ellipsoid(8.0, 10.4, 3.6, 3.6, liq_ramp, "GLASS_LIQUID", seed=745)
            c.ellipsoid(8.0, 5.8, 3.8, 2.2, R_CREAM, "RICE", seed=746)
            c.bezier((8.5, 5.2), (10.2, 3.0), (11.6, 1.4), cap_ramp, width=0.65)
            if ice_or_garn == "mocha":
                c.ellipsoid(8.0, 11.4, 3.1, 1.8, R_CHOC, "GLOSSY", seed=747)
        else:  # teacup
            c.ellipsoid(8.0, 10.0, 4.6, 3.2, R_CER_WHT, "GLOSSY", seed=748)
            c.ellipsoid(8.0, 7.6, 4.8, 2.0, liq_ramp, "GLASS_LIQUID", seed=749, allow_spec=True)
            c.set(6, 7, R_OSMAN[3]); c.set(9, 8, R_OSMAN[2]); c.set(8, 7, R_OSMAN[4])
            steam_wisp(c, 5, 3); steam_wisp(c, 10, 3)
        return c

    # 1. Canteen (10)
    def save_fd(fid: str, c: JappaCanvas) -> None:
        c.apply_sel_out()
        img = c.to_image()
        img.save(TEX_CITY / f"{fid}.png", format="PNG")
        out[fid] = img

    save_fd("curry_chicken_rice", bento_dish(R_LACQUER, (5.2, 8.2), lambda c: (
        c.rounded_box(10.5, 8.3, 2.8, 3.0, 0.9, R_CURRY, "GLOSSY", seed=1, angle_deg=-4, allow_spec=True),
        c.rounded_box(10.4, 7.6, 2.2, 1.4, 0.6, R_KATSU, "CRISPY", seed=2, angle_deg=-15)
    )))
    save_fd("teriyaki_chicken_bento", bento_dish(R_LACQ_RED, (5.2, 8.2), lambda c: (
        c.rounded_box(10.4, 8.3, 2.8, 2.9, 0.9, R_TERIYAKI, "GLOSSY", seed=3, angle_deg=-4, allow_spec=True),
        c.ellipsoid(10.6, 5.8, 1.3, 1.0, R_EGG_Y, "MATTE", seed=4)
    )))
    save_fd("oyakodon", bowl_dish(R_CER_TER, True, lambda c: (
        c.ellipsoid(8.0, 6.8, 3.6, 1.8, R_EGG_Y, "GLOSSY", seed=5, allow_spec=True),
        c.ellipsoid(7.0, 6.8, 1.6, 1.2, R_KATSU, "CRISPY", seed=6),
        c.leaf_puff(9.8, 6.0, 1.4, 0.9, R_LEAF_LG, seed=7, pockets=False)
    )))
    save_fd("mushroom_beef_rice", bowl_dish(R_CER_BLU, True, lambda c: (
        c.ellipsoid(8.0, 6.8, 3.6, 1.8, R_BEEF, "WARM_FOOD", seed=8, allow_spec=True),
        c.ellipsoid(6.0, 6.6, 1.5, 1.1, R_CHICKPEA, "MATTE", seed=9),
        c.leaf_puff(10.2, 6.4, 1.3, 0.8, R_LEAF, seed=10, pockets=False)
    )))
    save_fd("vegetable_tofu_rice", bowl_dish(R_LEAF_DK, True, lambda c: (
        c.ellipsoid(6.5, 6.8, 1.8, 1.3, R_CREAM, "MATTE", seed=11),
        c.ellipsoid(9.8, 6.8, 1.6, 1.2, R_CITRUS_O, "GLOSSY", seed=12),
        c.leaf_puff(8.0, 5.8, 2.2, 1.2, R_LEAF_LG, seed=13, pockets=False)
    )))
    save_fd("salted_mackerel_bento", bento_dish(R_CER_BLU, (5.0, 8.2), lambda c: (
        c.rounded_box(10.5, 8.4, 2.9, 1.6, 0.8, R_FISH_SK, "GLOSSY", seed=14, angle_deg=-22, allow_spec=True),
        c.rounded_box(10.6, 8.8, 2.1, 0.9, 0.5, R_FISH_MT, "MATTE", seed=15, angle_deg=-22),
        c.ellipsoid(12.2, 5.8, 1.2, 1.0, R_LEMON_Y, "GLOSSY", seed=16)
    )))
    save_fd("tomato_egg_udon", noodle_dish(R_CER_TER, R_CURRY, R_WHITE_RC, lambda c: (
        c.ellipsoid(5.5, 6.8, 1.8, 1.3, R_TOMATO, "GLOSSY", seed=17, allow_spec=True),
        c.ellipsoid(9.8, 7.0, 1.9, 1.3, R_EGG_Y, "MATTE", seed=18),
        c.leaf_puff(7.8, 6.0, 1.4, 0.9, R_LEAF_LG, seed=19, pockets=False)
    )))
    save_fd("cream_corn_soup", bowl_dish(R_CER_WHT, False, lambda c: (
        c.ellipsoid(8.0, 7.4, 4.4, 1.8, R_CORN_YEL, "GLOSSY", seed=20, allow_spec=True),
        c.ellipsoid(7.5, 7.2, 2.2, 0.9, R_CREAM, "RICE", seed=21),
        c.leaf_puff(9.5, 7.0, 1.0, 0.6, R_LEAF_LG, seed=22, pockets=False)
    )))
    save_fd("campus_milk", bottle_drink("carton", make_ramp("#4a96e0", "GLASS_LIQUID"), R_CER_BLU, R_CER_WHT))
    save_fd("training_barley_tea", bottle_drink("tall_tea", make_ramp("#8c4d1b", "GLASS_LIQUID"), R_STEM, R_CREAM))

    # 2. Food Street (10)
    save_fd("soy_sauce_ramen", noodle_dish(R_LACQUER, R_BEEF, R_NOODLE, lambda c: (
        c.ellipsoid(5.4, 6.4, 1.7, 1.2, R_KATSU, "CRISPY", seed=23),
        c.ellipsoid(10.0, 6.6, 1.5, 1.2, R_CREAM, "MATTE", seed=24),
        c.set(10, 6, R_EGG_Y[3]),
        c.ellipsoid(3.8, 5.2, 1.3, 1.8, R_NORI, "MATTE", seed=25)  # Nori sheet breaking rim!
    )))
    save_fd("beef_yakisoba", noodle_dish(R_LACQ_RED, R_CHOC, R_KATSU, lambda c: (
        c.ellipsoid(6.0, 6.8, 2.0, 1.3, R_BEEF, "WARM_FOOD", seed=26),
        c.leaf_puff(9.6, 6.4, 1.8, 1.1, R_LEAF_LG, seed=27, pockets=False),
        c.set(7, 5, R_TOMATO[3])  # pickled red ginger on top!
    ), chopsticks=False))
    c = JappaCanvas()
    c.ellipsoid(8.0, 9.8, 5.6, 3.0, R_CER_WHT, "GLOSSY", seed=28)
    for i, dx in enumerate((-2.4, 0.0, 2.4)):
        c.ellipsoid(8.0 + dx, 7.8, 1.9, 1.4, R_PASTRY, "CRISPY", seed=29 + i, angle_deg=-20)
    c.leaf_puff(3.4, 10.4, 1.4, 1.0, R_LEAF_LG, seed=32, pockets=False)
    save_fd("fried_dumpling_set", c)

    c = JappaCanvas()
    c.ellipsoid(8.0, 10.0, 5.6, 2.6, R_WOOD_B, "WOOD", seed=33)
    for i, tx in enumerate((5.4, 8.0, 10.6)):
        c.ellipsoid(tx, 7.6, 1.7, 1.6, R_PASTRY, "CRISPY", seed=34 + i)
        c.ellipsoid(tx, 6.8, 1.1, 0.7, R_CARAMEL, "GLOSSY", seed=37 + i, allow_spec=True)
    c.set(7, 6, R_LEAF_LG[2]); c.set(9, 6, R_LEAF_LG[3])
    save_fd("takoyaki", c)

    c = JappaCanvas()
    c.bezier((2.5, 13.5), (8.0, 8.0), (13.0, 3.0), R_WOOD_B, width=0.6)
    c.ellipsoid(11.4, 4.6, 1.8, 1.5, R_KATSU, "CRISPY", seed=40, angle_deg=-40, allow_spec=True)
    c.leaf_puff(9.2, 6.8, 1.5, 1.2, R_LEAF_LG, seed=41, pockets=False)
    c.ellipsoid(7.0, 9.0, 1.8, 1.5, R_TERIYAKI, "GLOSSY", seed=42, angle_deg=-40, allow_spec=True)
    save_fd("scallion_chicken_skewer", c)

    c = JappaCanvas()
    c.bezier((2.8, 13.2), (5.0, 11.0), (7.0, 9.0), R_WOOD_B, width=0.75)
    c.ellipsoid(9.2, 6.8, 3.8, 2.1, R_CORN_YEL, "CRISPY", seed=43, angle_deg=-42)
    c.ellipsoid(8.4, 7.6, 2.2, 1.3, R_CARAMEL, "GLOSSY", seed=44, angle_deg=-42, allow_spec=True)
    save_fd("soy_grilled_corn", c)

    c = JappaCanvas()
    c.bezier((8.0, 14.5), (8.0, 10.5), (8.0, 4.5), R_WOOD_B, width=0.6)
    c.ellipsoid(8.0, 5.0, 2.8, 1.8, R_PASTRY, "CRISPY", seed=45)
    c.ellipsoid(8.0, 9.0, 2.5, 1.6, R_WHITE_RC, "RICE", seed=46)
    save_fd("fried_tofu_rice_cake", c)

    c = JappaCanvas()
    c.ellipsoid(9.0, 8.0, 4.4, 2.9, R_PASTRY, "CRISPY", seed=47, angle_deg=-12)
    c.triangle((5.6, 8.4), (2.2, 6.6), (2.6, 11.4), R_PASTRY, "CRISPY", seed=48)
    c.ellipsoid(9.2, 8.0, 1.8, 1.1, R_TERIYAKI, "GLOSSY", seed=49)
    c.set(11, 7, R_CHOC[0])
    save_fd("taiyaki", c)

    c = JappaCanvas()
    c.bezier((8.0, 14.5), (8.0, 9.0), (8.0, 3.0), R_WOOD_B, width=0.55)
    c.ellipsoid(8.0, 4.0, 1.8, 1.6, R_BERRY, "MATTE", seed=50)
    c.ellipsoid(8.0, 7.2, 1.8, 1.6, R_CREAM, "RICE", seed=51)
    c.ellipsoid(8.0, 10.4, 1.8, 1.6, R_MATCHA, "MATTE", seed=52)
    save_fd("kinako_dango", c)

    save_fd("ginger_soda", bottle_drink("soda", R_GINGER, R_GINGER, R_CREAM))

    # 3. West District (10)
    def onigiri(fill_ramp) -> JappaCanvas:
        cnv = JappaCanvas()
        cnv.triangle((8.0, 3.0), (2.5, 13.0), (13.5, 13.0), R_WHITE_RC, "RICE", seed=53)
        cnv.rounded_box(8.0, 11.5, 2.6, 1.6, 0.4, R_NORI, "MATTE", seed=55)
        cnv.ellipsoid(8.0, 5.8, 1.4, 1.4, fill_ramp, "GLOSSY", seed=56, allow_spec=True)
        return cnv
    save_fd("salmon_onigiri", onigiri(R_SALMON))
    save_fd("ume_onigiri", onigiri(R_BERRY))

    c = JappaCanvas()
    c.triangle((7.5, 4.2), (2.5, 11.8), (13.6, 10.6), R_CREAM, "RICE", seed=57)
    c.triangle((8.2, 5.2), (4.0, 11.2), (12.8, 10.0), R_EGG_Y, "GLOSSY", seed=58)
    c.leaf_puff(5.5, 9.8, 1.7, 0.9, R_LEAF_LG, seed=59, pockets=False)
    save_fd("tamago_sandwich", c)

    save_fd("chilled_soba_box", bento_dish(R_LACQUER, (5.2, 8.2), lambda c: (
        c.rounded_box(10.6, 8.3, 2.9, 2.9, 0.8, R_SOBA, "MATTE", seed=60, angle_deg=-4),
        c.ellipsoid(12.2, 5.6, 1.3, 1.2, R_CER_BLU, "GLOSSY", seed=61)
    )))

    c = JappaCanvas()
    c.rounded_box(8.0, 8.2, 4.2, 3.8, 1.1, R_BREAD, "CRISPY", seed=62, angle_deg=8)
    c.rounded_box(8.0, 9.6, 2.4, 2.3, 0.4, R_NORI, "MATTE", seed=63, angle_deg=8)
    save_fd("nori_rice_cracker", c)

    c = JappaCanvas()
    R_CHIP_BAG = make_ramp("#cf3d2c", "BERRY_GLOSS")
    c.rounded_box(7.2, 8.6, 3.4, 4.5, 0.7, R_CHIP_BAG, "GLOSSY", seed=64)
    c.rounded_box(7.2, 8.4, 2.6, 1.8, 0.4, R_CORN_YEL, "CRISPY", seed=65)
    c.ellipsoid(11.6, 10.8, 2.2, 1.4, R_CORN_YEL, "CRISPY", seed=66, angle_deg=-25)
    save_fd("butter_potato_chips", c)

    c = JappaCanvas()
    c.ellipsoid(8.0, 10.6, 3.8, 2.6, R_CER_WHT, "GLASS_LIQUID", seed=66, allow_spec=True)
    c.ellipsoid(8.0, 7.6, 3.2, 2.2, R_EGG_Y, "GLOSSY", seed=67, allow_spec=True)
    c.ellipsoid(8.0, 5.8, 2.7, 1.1, R_CARAMEL, "GLOSSY", seed=68, allow_spec=True)
    save_fd("pudding_cup", c)

    c = JappaCanvas()
    c.ellipsoid(8.0, 6.8, 4.8, 2.0, make_ramp("#5297b5", "CERAMIC"), "CRISPY", seed=69)
    c.ellipsoid(8.0, 8.6, 4.4, 1.0, R_CREAM, "RICE", seed=70)
    c.ellipsoid(8.0, 10.2, 4.8, 2.0, make_ramp("#5297b5", "CERAMIC"), "CRISPY", seed=71)
    save_fd("maglev_sandwich_biscuit", c)

    save_fd("probiotic_drink", bottle_drink("probiotic", R_CREAM, R_BERRY, make_ramp("#f29aa8", "BERRY_GLOSS")))
    save_fd("yuzu_soda", bottle_drink("soda", R_YUZU_Y, R_LEAF_LG, R_CREAM))

    # 4. East District (10)
    c = JappaCanvas()
    c.bezier((3.6, 10.6), (8.0, 5.2), (12.4, 10.6), R_PASTRY, width=2.1)
    c.ellipsoid(8.0, 8.2, 2.2, 1.4, R_SALMON, "MATTE", seed=73)
    c.ellipsoid(8.4, 9.4, 2.2, 0.9, R_CORN_YEL, "GLOSSY", seed=74, allow_spec=True)
    save_fd("ham_cheese_croissant", c)

    c = JappaCanvas()
    c.rounded_box(8.0, 6.2, 4.6, 2.2, 1.8, R_BREAD, "CRISPY", seed=75)
    c.rounded_box(8.0, 9.2, 4.0, 3.2, 0.8, R_BREAD, "CRISPY", seed=751)
    c.rounded_box(8.0, 8.4, 3.0, 2.4, 0.7, R_CREAM, "RICE", seed=76)
    c.ellipsoid(6.8, 7.6, 1.3, 1.0, R_BEEF, "WARM_FOOD", seed=77)
    c.ellipsoid(9.5, 8.8, 1.3, 1.0, R_CHICKPEA, "MATTE", seed=78)
    save_fd("mushroom_toast", c)

    c = JappaCanvas()
    c.ellipsoid(8.0, 10.6, 4.6, 2.0, R_CER_WHT, "GLOSSY", seed=79)
    c.ellipsoid(8.0, 8.2, 3.8, 2.6, R_CREAM, "RICE", seed=80)
    c.ellipsoid(8.0, 8.6, 3.4, 0.8, R_BERRY, "GLOSSY", seed=81)
    c.ellipsoid(8.0, 4.2, 1.6, 1.8, R_BERRY, "GLOSSY", seed=82, allow_spec=True)  # strawberry crowning above rim!
    c.leaf_puff(9.4, 3.2, 1.1, 0.6, R_LEAF_LG, seed=83, pockets=False)
    save_fd("strawberry_shortcake", c)

    c = JappaCanvas()
    c.ellipsoid(8.0, 8.6, 4.4, 3.4, R_MATCHA, "MATTE", seed=84, angle_deg=-10)
    c.ellipsoid(8.2, 8.6, 2.4, 1.8, R_CREAM, "RICE", seed=85)
    c.ellipsoid(8.2, 8.6, 1.0, 0.8, R_MATCHA, "MATTE", seed=86)
    save_fd("matcha_roll", c)

    c = JappaCanvas()
    c.ellipsoid(8.0, 10.6, 4.6, 2.0, R_BREAD, "CRISPY", seed=87)
    c.ellipsoid(8.0, 7.8, 4.0, 2.8, R_PURPLE, "MATTE", seed=88)
    c.ellipsoid(8.0, 5.4, 2.4, 1.6, R_PURPLE, "GLOSSY", seed=89)
    c.set(8, 3, R_CORN_YEL[3]); c.set(7, 4, R_CORN_YEL[2])
    save_fd("purple_sweet_potato_mont_blanc", c)

    c = JappaCanvas()
    c.rounded_box(8.0, 8.6, 4.4, 3.6, 0.8, R_BREAD, "CRISPY", seed=90, angle_deg=-5)
    for gx in (5, 8, 11):
        for gy in (6, 9, 11):
            c.set(gx, gy, R_CARAMEL[0])
    c.ellipsoid(9.0, 7.0, 2.0, 1.4, R_CARAMEL, "GLOSSY", seed=91, allow_spec=True)
    save_fd("caramel_waffle", c)

    c = JappaCanvas()
    for i, ang in enumerate((15, 105, 195, 285)):
        px = 8.0 + math.cos(math.radians(ang)) * 3.1
        py = 8.0 + math.sin(math.radians(ang)) * 3.1
        c.rounded_box(px, py, 2.1, 1.3, 0.5, R_PASTRY, "CRISPY", seed=92 + i, angle_deg=ang + 25)
    c.ellipsoid(8.0, 8.0, 1.6, 1.6, R_BERRY, "GLOSSY", seed=96, allow_spec=True)
    save_fd("windmill_cookie", c)

    save_fd("iced_latte", bottle_drink("iced_cup", make_ramp("#bd8352", "GLASS_LIQUID"), make_ramp("#47a896", "FOLIAGE"), R_CREAM, "mocha"))
    save_fd("osmanthus_oolong", bottle_drink("teacup", R_CURRY, R_OSMAN, R_CREAM))
    save_fd("hojicha_milkshake", bottle_drink("iced_cup", R_BEEF, R_TOMATO, R_CREAM))

    # 5. Airport (10)
    save_fd("black_pepper_beef_box", bento_dish(R_LACQUER, (5.0, 8.2), lambda c: (
        c.rounded_box(10.6, 8.3, 2.8, 3.0, 0.9, R_BEEF, "WARM_FOOD", seed=97, angle_deg=-4, allow_spec=True),
        c.set(10, 7, R_LACQUER[0]), c.set(11, 9, R_LACQUER[0]), c.set(9, 9, R_LACQUER[0])
    )))
    save_fd("herb_chicken_pasta", noodle_dish(R_CER_WHT, R_CURRY, R_NOODLE, lambda c: (
        c.ellipsoid(7.5, 6.8, 2.2, 1.4, R_KATSU, "CRISPY", seed=98),
        c.leaf_puff(9.8, 6.0, 1.6, 1.0, R_LEAF_LG, seed=99, pockets=False)
    )))
    save_fd("lemon_grilled_fish_rice", bento_dish(R_CER_BLU, (5.2, 8.2), lambda c: (
        c.rounded_box(10.5, 8.4, 2.9, 1.7, 0.8, R_KATSU, "CRISPY", seed=100, angle_deg=-20, allow_spec=True),
        c.ellipsoid(12.0, 5.6, 1.5, 1.2, R_LEMON_Y, "GLOSSY", seed=101, allow_spec=True)
    )))

    c = JappaCanvas()
    c.ellipsoid(8.0, 8.6, 4.8, 2.8, R_BREAD, "CRISPY", seed=102, angle_deg=-35)
    c.leaf_puff(10.4, 5.4, 2.0, 1.5, R_LEAF_LG, seed=103, pockets=False)
    c.ellipsoid(9.2, 6.4, 1.5, 1.2, R_TOMATO, "GLOSSY", seed=104, allow_spec=True)
    save_fd("roast_chicken_vegetable_wrap", c)

    save_fd("chickpea_salad_box", bowl_dish(R_LEAF_DK, False, lambda c: (
        c.leaf_puff(8.0, 7.0, 3.8, 1.8, R_LEAF_LG, seed=105, pockets=False),
        c.ellipsoid(6.0, 6.8, 1.4, 1.1, R_TOMATO, "GLOSSY", seed=106, allow_spec=True),
        c.ellipsoid(10.0, 7.0, 1.4, 1.1, R_CHICKPEA, "MATTE", seed=107)
    ), steam=False))

    c = JappaCanvas()
    c.rounded_box(8.0, 6.2, 4.6, 2.2, 1.8, R_BREAD, "CRISPY", seed=108)
    c.rounded_box(8.0, 9.2, 4.0, 3.2, 0.8, R_BREAD, "CRISPY", seed=1081)
    c.rounded_box(8.0, 8.4, 3.0, 2.3, 0.7, R_CORN_YEL, "GLOSSY", seed=109, allow_spec=True)
    save_fd("cheese_toast", c)

    c = JappaCanvas()
    c.rounded_box(8.0, 8.8, 3.8, 4.2, 0.8, R_WOOD_B, "MATTE", seed=110)
    c.ellipsoid(6.8, 7.6, 1.5, 1.2, R_BERRY, "GLOSSY", seed=111)
    c.ellipsoid(9.6, 8.4, 1.5, 1.2, R_CHICKPEA, "CRISPY", seed=112)
    c.ellipsoid(8.0, 10.6, 1.6, 1.1, R_BEEF, "MATTE", seed=113)
    save_fd("dried_fruit_nuts", c)

    c = JappaCanvas()
    for i, (bx, by, ramp) in enumerate(((5.6, 6.8, R_BERRY), (10.2, 6.2, R_PURPLE), (8.0, 10.0, R_BERRY), (11.2, 9.8, R_TOMATO))):
        c.ellipsoid(bx, by, 2.1, 1.8, ramp, "MATTE", seed=114 + i)
    save_fd("freeze_dried_berry", c)

    save_fd("orange_electrolyte_water", bottle_drink("tall_tea", R_CITRUS_O, R_CITRUS_O, R_CREAM))
    save_fd("cold_brew_green_tea", bottle_drink("tall_tea", R_LEAF_LG, R_LEAF_DK, R_CREAM))

    return out


# ---------------------------------------------------------------------------
# Run generation & upgrade all 50 physical 3D atlases + create QA compare sheets
# ---------------------------------------------------------------------------
crop_imgs = build_crops()
tree_imgs = build_trees()
item_imgs = build_agri_items()
station_imgs = build_stations()
food_imgs = build_city_foods()

import subprocess as _sp
_sp.run(["git", "-C", str(ROOT), "checkout", "HEAD", "--", "source/src/main/resources/assets/academy/textures/items/city/physical"], check=True)
phys_files = sorted(TEX_PHYS.glob("*.png"))
for idx, pf in enumerate(phys_files):
    upgraded = upgrade_physical_atlas(Image.open(pf), seed=idx + 1)
    upgraded.save(pf, format="PNG")

def make_sheet(entries: list[tuple[str, Image.Image]], path: Path, cols: int = 10) -> None:
    rows_cnt = (len(entries) + cols - 1) // cols
    cw, ch = 116, 90
    sheet = Image.new("RGBA", (cols * cw + 16, rows_cnt * ch + 16), (34, 38, 46, 255))
    draw = ImageDraw.Draw(sheet)
    for i, (lbl, sp) in enumerate(entries):
        r, c = divmod(i, cols)
        x0, y0 = 8 + c * cw, 8 + r * ch
        draw.rectangle([x0 + 2, y0 + 2, x0 + cw - 4, y0 + ch - 4], fill=(48, 53, 62, 255), outline=(72, 80, 94, 255))
        sheet.alpha_composite(sp.resize((64, 64), Image.Resampling.NEAREST), (x0 + (cw - 64) // 2, y0 + 4))
        draw.text((x0 + 6, y0 + 72), lbl[:17], fill=(230, 236, 242, 255))
    sheet.save(path)

make_sheet(list(crop_imgs.items()) + list(tree_imgs.items()) + list(item_imgs.items()) + list(station_imgs.items()),
           Path("/Volumes/Lenovo/tmp/jappa_crops_v2_sheet.png"))
make_sheet(list(food_imgs.items()), Path("/Volumes/Lenovo/tmp/jappa_foods_v2_sheet.png"))

# Before vs After side-by-side comparison sheet
BEFORE_DIR = Path("/Volumes/Lenovo/tmp/jappa_before_sample")
pairs = [
    ("curry_chicken_rice", BEFORE_DIR / "curry_chicken_rice.png", TEX_CITY / "curry_chicken_rice.png"),
    ("soy_sauce_ramen", BEFORE_DIR / "soy_sauce_ramen.png", TEX_CITY / "soy_sauce_ramen.png"),
    ("strawberry_shortcake", BEFORE_DIR / "strawberry_shortcake.png", TEX_CITY / "strawberry_shortcake.png"),
    ("iced_latte", BEFORE_DIR / "iced_latte.png", TEX_CITY / "iced_latte.png"),
    ("rice_stage3", BEFORE_DIR / "rice_stage3.png", TEX_BLOCK / "rice_stage3.png"),
    ("corn_stage3", BEFORE_DIR / "corn_stage3.png", TEX_BLOCK / "corn_stage3.png"),
    ("tomato_stage3", BEFORE_DIR / "tomato_stage3.png", TEX_BLOCK / "tomato_stage3.png"),
    ("citrus_leaves_s2", BEFORE_DIR / "citrus_leaves_stage2.png", TEX_BLOCK / "citrus_leaves_stage2.png"),
    ("3d_atlas_curry", BEFORE_DIR / "physical_curry_chicken_rice.png", TEX_PHYS / "curry_chicken_rice.png"),
]
cmp = Image.new("RGBA", (3 * 256, 3 * 160), (26, 30, 36, 255))
cdraw = ImageDraw.Draw(cmp)
for i, (lbl, bp, ap) in enumerate(pairs):
    r, col = divmod(i, 3)
    x0, y0 = col * 256 + 8, r * 160 + 8
    cdraw.rectangle([x0, y0, x0 + 240, y0 + 144], fill=(42, 46, 54, 255), outline=(74, 82, 96, 255))
    cdraw.text((x0 + 8, y0 + 6), f"{lbl}  (Before -> Jappa After)", fill=(235, 242, 248, 255))
    bim = Image.open(bp).convert("RGBA").resize((96, 96), Image.Resampling.NEAREST)
    aim = Image.open(ap).convert("RGBA").resize((96, 96), Image.Resampling.NEAREST)
    cmp.alpha_composite(bim, (x0 + 14, y0 + 34))
    cmp.alpha_composite(aim, (x0 + 130, y0 + 34))
cmp.save("/Volumes/Lenovo/tmp/jappa_before_after_compare.png")

print(f"Jappa overhaul complete: {len(crop_imgs)} crops, {len(tree_imgs)} trees, {len(item_imgs)} agri items, {len(station_imgs)} stations, {len(food_imgs)} foods, {len(phys_files)} 3D atlases.")
