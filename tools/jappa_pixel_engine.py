"""
Modern Jappa / Farmer's Delight Pixel-Art Engine for Minecraft 1.21.1.
Implements:
- Physics-informed HSV Hue-Shifting ramps per physical material (foliage, matte rice/bread,
  crispy fried/baked crust, wet glossy glaze/berries, ceramic, dark lacquer, glass)
- Top-left directional lighting (eliminating pillow shading)
- Intentional pixel cluster breakup per material (no single-pixel noise, no plastic smoothness)
- True Selective Outlining (Sel-Out): sunlit top-left borders stay light/warm or borderless;
  recessed bottom-right borders take saturated, hue-shifted deep shadows (zero black ink)
- World blocks (crops/leaves) render borderless with deep internal AO pockets
- 128x128 4x4 physical 3D food atlas micro-texture enhancement preserving UV coordinates
"""
from __future__ import annotations

import colorsys
import math
import random
from typing import Sequence
from PIL import Image

TRANSPARENT = (0, 0, 0, 0)
LIGHT_DIR = (-0.58, -0.62, 0.52)  # Normalized top-left 45 deg key light
_LM = math.sqrt(sum(c * c for c in LIGHT_DIR))
L_VEC = (LIGHT_DIR[0] / _LM, LIGHT_DIR[1] / _LM, LIGHT_DIR[2] / _LM)


def clamp(v: float, lo: float = 0.0, hi: float = 1.0) -> float:
    return lo if v < lo else (hi if v > hi else v)


def hex_to_rgb(h: str) -> tuple[int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def hsv_to_rgba(h: float, s: float, v: float, a: int = 255) -> tuple[int, int, int, int]:
    r, g, b = colorsys.hsv_to_rgb(h % 1.0, clamp(s), clamp(v))
    return (int(round(r * 255)), int(round(g * 255)), int(round(b * 255)), a)


def lerp_hue(h0: float, h1: float, t: float) -> float:
    """Shortest-arc circular hue interpolation (0..1)."""
    d = ((h1 - h0 + 0.5) % 1.0) - 0.5
    return (h0 + d * t) % 1.0


def make_ramp(base_hex: str, kind: str = "WARM_FOOD") -> list[tuple[int, int, int, int]]:
    """
    Generate a 5-stop hue-shifted palette ramp [deep_shadow, mid_shadow, midtone, highlight, specular].
    Hue shifts naturally per physical material so textures never look dead-gray or plastic.
    """
    r, g, b = hex_to_rgb(base_hex)
    h, s, v = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)

    if kind == "FOLIAGE":
        # Shadows skew cool teal/blue-green; highlights skew warm yellow-green with lower sat
        h_sh = lerp_hue(h, 0.48, 0.42)
        h_hi = lerp_hue(h, 0.22, 0.40)
        return [
            hsv_to_rgba(h_sh, clamp(s * 1.15, 0.25, 0.85), clamp(v * 0.34, 0.14, 0.35)),
            hsv_to_rgba(lerp_hue(h, h_sh, 0.55), clamp(s * 1.06, 0.22, 0.85), clamp(v * 0.56, 0.26, 0.55)),
            hsv_to_rgba(h, clamp(s * 0.92, 0.20, 0.80), clamp(v * 0.82, 0.42, 0.78)),
            hsv_to_rgba(h_hi, clamp(s * 0.76, 0.18, 0.72), clamp(v * 1.05, 0.68, 0.92)),
            hsv_to_rgba(lerp_hue(h_hi, 0.16, 0.45), clamp(s * 0.52, 0.14, 0.55), clamp(v * 1.18, 0.82, 0.98)),
        ]
    elif kind == "BERRY_GLOSS":
        # Reds/purples: shadow shifts deep burgundy/plum; specular can pop warm cream-white
        h_sh = lerp_hue(h, 0.86, 0.45)
        h_hi = lerp_hue(h, 0.06, 0.35)
        return [
            hsv_to_rgba(h_sh, clamp(s * 1.10, 0.35, 0.92), clamp(v * 0.30, 0.14, 0.32)),
            hsv_to_rgba(lerp_hue(h, h_sh, 0.55), clamp(s * 1.04, 0.30, 0.90), clamp(v * 0.55, 0.28, 0.54)),
            hsv_to_rgba(h, clamp(s * 0.90, 0.25, 0.86), clamp(v * 0.86, 0.48, 0.82)),
            hsv_to_rgba(h_hi, clamp(s * 0.68, 0.18, 0.72), clamp(v * 1.06, 0.74, 0.94)),
            hsv_to_rgba(0.08, 0.16, 0.98),
        ]
    elif kind == "CRISPY_BAKED":
        # Bread, fried cutlets, golden corn: warm honey highlight, deep roasted mahogany/rust shadow
        h_sh = lerp_hue(h, 0.03, 0.48)
        h_hi = lerp_hue(h, 0.13, 0.38)
        return [
            hsv_to_rgba(h_sh, clamp(s * 1.12, 0.30, 0.88), clamp(v * 0.32, 0.16, 0.34)),
            hsv_to_rgba(lerp_hue(h, h_sh, 0.55), clamp(s * 1.05, 0.28, 0.84), clamp(v * 0.54, 0.30, 0.56)),
            hsv_to_rgba(h, clamp(s * 0.88, 0.22, 0.78), clamp(v * 0.82, 0.50, 0.80)),
            hsv_to_rgba(h_hi, clamp(s * 0.62, 0.15, 0.65), clamp(v * 1.02, 0.74, 0.93)),
            hsv_to_rgba(0.11, clamp(s * 0.35, 0.10, 0.42), 0.96),
        ]
    elif kind == "RICE_MATTE":
        # Fluffy matte rice, cream, tofu, parchment: cool sage-slate shadows, creamy warm highlights (NO stark #fff!)
        h_sh = lerp_hue(h, 0.60, 0.45)
        h_hi = lerp_hue(h, 0.12, 0.50)
        return [
            hsv_to_rgba(h_sh, clamp(max(s, 0.12) * 1.35, 0.10, 0.32), clamp(v * 0.54, 0.38, 0.56)),
            hsv_to_rgba(h_sh, clamp(max(s, 0.09) * 1.25, 0.08, 0.26), clamp(v * 0.72, 0.56, 0.74)),
            hsv_to_rgba(h_hi, clamp(max(s, 0.06) * 0.95, 0.04, 0.18), clamp(v * 0.88, 0.76, 0.89)),
            hsv_to_rgba(0.11, 0.06, 0.95),
            hsv_to_rgba(0.11, 0.03, 0.97),
        ]
    elif kind == "CERAMIC":
        # Ceramic bowls/plates: cool periwinkle/teal ambient shadow, soft glaze rim
        h_sh = lerp_hue(h, 0.62, 0.42)
        h_hi = lerp_hue(h, 0.14, 0.28)
        return [
            hsv_to_rgba(h_sh, clamp(max(s, 0.14) * 1.25, 0.12, 0.55), clamp(v * 0.34, 0.16, 0.38)),
            hsv_to_rgba(h_sh, clamp(max(s, 0.10) * 1.10, 0.10, 0.48), clamp(v * 0.58, 0.34, 0.60)),
            hsv_to_rgba(h, clamp(s * 0.85, 0.06, 0.45), clamp(v * 0.82, 0.56, 0.82)),
            hsv_to_rgba(h_hi, clamp(s * 0.55, 0.04, 0.35), clamp(v * 1.00, 0.78, 0.93)),
            hsv_to_rgba(0.54, 0.08, 0.98),
        ]
    elif kind == "LACQUER":
        # Dark slate/indigo/charcoal lacquerware bento boxes with blue-violet cool bounce
        h_sh = lerp_hue(h if s > 0.08 else 0.64, 0.66, 0.5)
        return [
            hsv_to_rgba(h_sh, clamp(max(s, 0.18), 0.16, 0.45), 0.14),
            hsv_to_rgba(h_sh, clamp(max(s, 0.16), 0.14, 0.40), 0.23),
            hsv_to_rgba(h_sh, clamp(max(s, 0.12), 0.10, 0.34), 0.32),
            hsv_to_rgba(lerp_hue(h_sh, 0.56, 0.4), clamp(max(s, 0.10), 0.08, 0.28), 0.44),
            hsv_to_rgba(0.55, 0.12, 0.62),
        ]
    elif kind == "GLASS_LIQUID":
        # Clear bottles/cups: teal-tinted glass shadows, bright liquid core, crisp specular reflection strip
        h_sh = lerp_hue(h, 0.54, 0.35)
        h_hi = lerp_hue(h, 0.14, 0.30)
        return [
            hsv_to_rgba(h_sh, clamp(s * 1.08, 0.25, 0.88), clamp(v * 0.34, 0.18, 0.38)),
            hsv_to_rgba(lerp_hue(h, h_sh, 0.5), clamp(s * 0.98, 0.22, 0.85), clamp(v * 0.58, 0.36, 0.58)),
            hsv_to_rgba(h, clamp(s * 0.86, 0.18, 0.78), clamp(v * 0.86, 0.58, 0.84)),
            hsv_to_rgba(h_hi, clamp(s * 0.58, 0.12, 0.60), clamp(v * 1.04, 0.80, 0.95)),
            hsv_to_rgba(0.52, 0.10, 0.99),
        ]
    elif kind == "WOOD":
        # Skewers, boards, stems: rich warm chestnut shadow
        h_sh = lerp_hue(h, 0.03, 0.5)
        h_hi = lerp_hue(h, 0.11, 0.35)
        return [
            hsv_to_rgba(h_sh, clamp(s * 1.15, 0.28, 0.75), clamp(v * 0.30, 0.14, 0.30)),
            hsv_to_rgba(lerp_hue(h, h_sh, 0.5), clamp(s * 1.05, 0.25, 0.70), clamp(v * 0.52, 0.26, 0.50)),
            hsv_to_rgba(h, clamp(s * 0.90, 0.20, 0.62), clamp(v * 0.76, 0.45, 0.74)),
            hsv_to_rgba(h_hi, clamp(s * 0.70, 0.16, 0.50), clamp(v * 0.96, 0.66, 0.86)),
            hsv_to_rgba(0.11, 0.22, 0.92),
        ]
    else:  # WARM_FOOD default
        h_sh = lerp_hue(h, 0.94, 0.40) if h < 0.25 or h > 0.75 else lerp_hue(h, 0.58, 0.35)
        h_hi = lerp_hue(h, 0.12, 0.35)
        return [
            hsv_to_rgba(h_sh, clamp(s * 1.12, 0.26, 0.88), clamp(v * 0.32, 0.15, 0.34)),
            hsv_to_rgba(lerp_hue(h, h_sh, 0.55), clamp(s * 1.04, 0.24, 0.84), clamp(v * 0.56, 0.28, 0.56)),
            hsv_to_rgba(h, clamp(s * 0.88, 0.20, 0.78), clamp(v * 0.82, 0.46, 0.80)),
            hsv_to_rgba(h_hi, clamp(s * 0.65, 0.14, 0.66), clamp(v * 1.02, 0.72, 0.92)),
            hsv_to_rgba(0.11, clamp(s * 0.28, 0.08, 0.38), 0.96),
        ]


def darken_for_selout(rgba: tuple[int, int, int, int], factor: float, sat_boost: float = 1.18) -> tuple[int, int, int, int]:
    """Hue-shift an internal pixel into an organic Sel-Out edge color (shifts darks cool/burgundy)."""
    r, g, b, _ = rgba
    h, s, v = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
    # Shift hue toward cool navy/slate (0.64) for greens/whites/blues, or burgundy (0.94) for warm reds/yellows
    target_h = 0.94 if (h < 0.17 or h > 0.78) else 0.56
    h2 = lerp_hue(h, target_h, 0.32)
    s2 = clamp(max(s, 0.18) * sat_boost, 0.16, 0.86)
    v2 = clamp(v * factor, 0.13, 0.62)
    return hsv_to_rgba(h2, s2, v2, 255)


class JappaCanvas:
    """Directional 16x16 pixel-art canvas with material ramps, organic cluster noise, and Sel-Out."""

    def __init__(self, w: int = 16, h: int = 16) -> None:
        self.w = w
        self.h = h
        self.px: list[list[tuple[int, int, int, int]]] = [[TRANSPARENT] * w for _ in range(h)]
        # Store whether a pixel is allowed to cast a strong dark Sel-Out border (False for steam/soft highlights)
        self.outline_mask: list[list[bool]] = [[False] * w for _ in range(h)]

    def in_bounds(self, x: int, y: int) -> bool:
        return 0 <= x < self.w and 0 <= y < self.h

    def set(self, x: int, y: int, col: tuple[int, int, int, int], outlineable: bool = True) -> None:
        if self.in_bounds(x, y) and col[3] > 0:
            self.px[y][x] = col
            if outlineable:
                self.outline_mask[y][x] = True

    def get(self, x: int, y: int) -> tuple[int, int, int, int]:
        return self.px[y][x] if self.in_bounds(x, y) else TRANSPARENT

    def dot_spec(self, x: int, y: int, ramp: Sequence[tuple[int, int, int, int]]) -> None:
        self.set(x, y, ramp[4])

    def _cluster_jitter(self, x: int, y: int, seed: int, scale: float) -> float:
        """Deterministic 2x1 / L-shaped pixel cluster jitter (avoids salt-and-pepper single-pixel noise)."""
        cx = x // 2 if (y + seed) % 2 == 0 else (x + 1) // 2
        cy = y // 2
        n = ((cx * 73856093) ^ (cy * 19349663) ^ (seed * 83492791)) & 0xffff
        return ((n / 65535.0) - 0.5) * scale

    def ellipsoid(
        self,
        cx: float,
        cy: float,
        rx: float,
        ry: float,
        ramp: Sequence[tuple[int, int, int, int]],
        material: str = "MATTE",
        seed: int = 1,
        angle_deg: float = 0.0,
        outlineable: bool = True,
        allow_spec: bool = False,
    ) -> None:
        rad = math.radians(angle_deg)
        ca, sa = math.cos(rad), math.sin(rad)
        jitter_scale = {
            "MATTE": 0.22,
            "RICE": 0.30,
            "CRISPY": 0.34,
            "GLOSSY": 0.08,
            "FOLIAGE": 0.28,
        }.get(material, 0.18)

        for y in range(self.h):
            for x in range(self.w):
                dx0 = (x + 0.5 - cx)
                dy0 = (y + 0.5 - cy)
                dx = (dx0 * ca + dy0 * sa) / max(0.25, rx)
                dy = (-dx0 * sa + dy0 * ca) / max(0.25, ry)
                r2 = dx * dx + dy * dy
                edge_break = self._cluster_jitter(x, y, seed + 17, 0.22 if material in ("CRISPY", "FOLIAGE") else 0.05)
                if r2 > 1.0 + edge_break:
                    continue

                nz = math.sqrt(max(0.02, 1.0 - min(0.98, r2)))
                ndotl = dx * L_VEC[0] + dy * L_VEC[1] + nz * L_VEC[2]
                # Asymmetric top-left directional term + organic micro-cluster
                val = ndotl + self._cluster_jitter(x, y, seed, jitter_scale)

                if material == "RICE":
                    # Crispy fluffy rice grains (2x1 stepped light/mid clusters, no stark white plastic dot)
                    idx = 0 if val < 0.06 else (1 if val < 0.34 else (2 if val < 0.62 else 3))
                elif material == "CRISPY":
                    # Toasted golden surface with deep crevice pockets
                    idx = 0 if val < 0.14 else (1 if val < 0.38 else (2 if val < 0.64 else 3))
                elif material == "GLOSSY":
                    # Rich juicy depth + crisp specular dot ONLY on peak light facing angle
                    if allow_spec and val > 0.86 and r2 < 0.55:
                        idx = 4
                    elif val > 0.64:
                        idx = 3
                    elif val > 0.30:
                        idx = 2
                    elif val > 0.04:
                        idx = 1
                    else:
                        idx = 0
                else:
                    idx = 0 if val < 0.08 else (1 if val < 0.34 else (2 if val < 0.64 else 3))
                    if allow_spec and val > 0.88:
                        idx = 4
                self.set(x, y, ramp[idx], outlineable=outlineable)

    def rounded_box(
        self,
        cx: float,
        cy: float,
        hx: float,
        hy: float,
        radius: float,
        ramp: Sequence[tuple[int, int, int, int]],
        material: str = "MATTE",
        seed: int = 1,
        angle_deg: float = 0.0,
        outlineable: bool = True,
        allow_spec: bool = False,
    ) -> None:
        """Draw a softly beveled rounded rectangle/plate with directional top-left lighting."""
        rad = math.radians(angle_deg)
        ca, sa = math.cos(rad), math.sin(rad)
        jitter_scale = 0.24 if material in ("RICE", "CRISPY", "MATTE") else 0.12
        for y in range(self.h):
            for x in range(self.w):
                dx0 = (x + 0.5 - cx)
                dy0 = (y + 0.5 - cy)
                lx = dx0 * ca + dy0 * sa
                ly = -dx0 * sa + dy0 * ca
                # Rounded-box signed distance
                qx = abs(lx) - max(0.1, hx - radius)
                qy = abs(ly) - max(0.1, hy - radius)
                sd = math.hypot(max(qx, 0.0), max(qy, 0.0)) + min(max(qx, qy), 0.0) - radius
                if sd > 0.15:
                    continue
                # Estimate surface bevel normal near edge + global slope
                nx = clamp(lx / max(0.5, hx) * 0.72, -0.85, 0.85)
                ny = clamp(ly / max(0.5, hy) * 0.72, -0.85, 0.85)
                nz = math.sqrt(max(0.12, 1.0 - min(0.88, nx * nx + ny * ny)))
                ndotl = nx * L_VEC[0] + ny * L_VEC[1] + nz * L_VEC[2]
                val = ndotl + self._cluster_jitter(x, y, seed, jitter_scale)
                # Edge lip bevel highlight on top/left, cast shadow on bottom/right
                if -0.9 <= sd <= 0.15:
                    val += 0.24 * (-(lx / max(1.0, hx)) * 0.45 - (ly / max(1.0, hy)) * 0.55)
                if allow_spec and val > 0.84:
                    idx = 4
                elif val > 0.58:
                    idx = 3
                elif val > 0.28:
                    idx = 2
                elif val > 0.02:
                    idx = 1
                else:
                    idx = 0
                self.set(x, y, ramp[idx], outlineable=outlineable)

    def triangle(
        self,
        p0: tuple[float, float],
        p1: tuple[float, float],
        p2: tuple[float, float],
        ramp: Sequence[tuple[int, int, int, int]],
        material: str = "MATTE",
        seed: int = 1,
        outlineable: bool = True,
    ) -> None:
        """Draw a softly shaded triangle (e.g. rice onigiri, sandwich slice, pizza) with directional light."""
        cx = (p0[0] + p1[0] + p2[0]) / 3.0
        cy = (p0[1] + p1[1] + p2[1]) / 3.0
        def sign(px, py, a, b):
            return (px - b[0]) * (a[1] - b[1]) - (a[0] - b[0]) * (py - b[1])
        for y in range(self.h):
            for x in range(self.w):
                px, py = x + 0.5, y + 0.5
                d1 = sign(px, py, p0, p1)
                d2 = sign(px, py, p1, p2)
                d3 = sign(px, py, p2, p0)
                has_neg = (d1 < 0) or (d2 < 0) or (d3 < 0)
                has_pos = (d1 > 0) or (d2 > 0) or (d3 > 0)
                if has_neg and has_pos:
                    continue
                nx = clamp((px - cx) / 5.0, -0.7, 0.7)
                ny = clamp((py - cy) / 5.0, -0.7, 0.7)
                nz = math.sqrt(max(0.2, 1.0 - min(0.8, nx * nx + ny * ny)))
                val = nx * L_VEC[0] + ny * L_VEC[1] + nz * L_VEC[2] + self._cluster_jitter(x, y, seed, 0.24)
                idx = 3 if val > 0.54 else (2 if val > 0.24 else (1 if val > 0.0 else 0))
                self.set(x, y, ramp[idx], outlineable=outlineable)

    def bezier(
        self,
        p0: tuple[float, float],
        p1: tuple[float, float],
        p2: tuple[float, float],
        ramp: Sequence[tuple[int, int, int, int]],
        width: float = 0.85,
        steps: int = 28,
        outlineable: bool = True,
    ) -> None:
        """Draw an organic curved stalk, leaf blade, or skewer with directional top-left tone."""
        for i in range(steps + 1):
            t = i / steps
            mt = 1.0 - t
            fx = mt * mt * p0[0] + 2 * mt * t * p1[0] + t * t * p2[0]
            fy = mt * mt * p0[1] + 2 * mt * t * p1[1] + t * t * p2[1]
            # Tangent for normal estimation
            tx = 2 * mt * (p1[0] - p0[0]) + 2 * t * (p2[0] - p1[0])
            ty = 2 * mt * (p1[1] - p0[1]) + 2 * t * (p2[1] - p1[1])
            tm = max(0.01, math.hypot(tx, ty))
            # Normal pointing upward/left gets highlight
            light_score = (-ty / tm) * (-0.5) + (tx / tm) * (-0.5)
            idx = 3 if (t > 0.72 or light_score > 0.15) else (2 if t > 0.3 else 1)
            for oy in (-1, 0, 1):
                for ox in (-1, 0, 1):
                    px_x, px_y = int(round(fx + ox)), int(round(fy + oy))
                    if math.hypot(px_x + 0.5 - fx, px_y + 0.5 - fy) <= width:
                        sub_idx = max(0, idx - 1) if (ox > 0 or oy > 0) and width > 0.9 else idx
                        self.set(px_x, px_y, ramp[sub_idx], outlineable=outlineable)

    def leaf_puff(
        self,
        cx: float,
        cy: float,
        rx: float,
        ry: float,
        ramp: Sequence[tuple[int, int, int, int]],
        seed: int = 1,
        pockets: bool = True,
    ) -> None:
        """Draw an organic Slynyrd foliage cluster with zero outline and dark negative-space crevices."""
        rng = random.Random(seed)
        self.ellipsoid(cx, cy, rx, ry, ramp, material="FOLIAGE", seed=seed, outlineable=False)
        if pockets and rx >= 2.2:
            # Add 1-2 deep AO crevice dots in lower-right interior to carve leaf depth
            ax = int(round(cx + rx * 0.25))
            ay = int(round(cy + ry * 0.28))
            if self.in_bounds(ax, ay) and self.px[ay][ax][3] > 0:
                self.px[ay][ax] = ramp[0]
            tx = int(round(cx - rx * 0.35 + rng.uniform(-0.3, 0.3)))
            ty = int(round(cy - ry * 0.35))
            if self.in_bounds(tx, ty) and self.px[ty][tx][3] > 0:
                self.px[ty][tx] = ramp[3]

    def apply_sel_out(self) -> None:
        """
        True Jappa Selective Outlining (Sel-Out) for items:
        - Never paint uniform black!
        - Top-left outer edges stay softly shaded (factor ~0.64) so sunlight spills across edges.
        - Bottom-right outer edges get deeper saturated hue-shifted shadow (factor ~0.40) for grounding.
        - Leaves soft steam / unoutlineable pixels completely borderless!
        """
        out_px = [row[:] for row in self.px]
        for y in range(self.h):
            for x in range(self.w):
                if self.px[y][x][3] > 0:
                    continue
                nbr_cols = []
                # Track direction to interior object: if neighbor is at (+x or +y), we are on top-left of object
                bias_tl = 0
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if self.in_bounds(nx, ny) and self.px[ny][nx][3] > 0 and self.outline_mask[ny][nx]:
                        nbr_cols.append(self.px[ny][nx])
                        bias_tl += dx + dy
                if not nbr_cols:
                    continue
                avg_r = sum(c[0] for c in nbr_cols) // len(nbr_cols)
                avg_g = sum(c[1] for c in nbr_cols) // len(nbr_cols)
                avg_b = sum(c[2] for c in nbr_cols) // len(nbr_cols)
                # bias_tl > 0 means interior object lies right/below this outline pixel -> top-left sunlit rim!
                factor = 0.62 if bias_tl > 0 else (0.50 if bias_tl == 0 else 0.38)
                out_px[y][x] = darken_for_selout((avg_r, avg_g, avg_b, 255), factor=factor)
        self.px = out_px

    def to_image(self) -> Image.Image:
        img = Image.new("RGBA", (self.w, self.h), TRANSPARENT)
        p = img.load()
        for y in range(self.h):
            for x in range(self.w):
                p[x, y] = self.px[y][x]
        return img


def upgrade_physical_atlas(img: Image.Image, seed: int = 1) -> Image.Image:
    """
    Upgrade a 128x128 4x4 physical 3D food atlas preserving exact UV cell boundaries.
    Replaces flat smooth gradients with hue-shifted directional pixel clusters matching each cell's material.
    """
    src = img.convert("RGBA")
    w, h = src.size
    if w != 128 or h != 128:
        return src
    px = src.load()
    rng = random.Random(seed)

    for row in range(4):
        for col in range(4):
            x0, y0 = col * 32, row * 32
            # Compute cell mean RGB
            rs, gs, bs = [], [], []
            for yy in range(y0, y0 + 32):
                for xx in range(x0, x0 + 32):
                    r, g, b, a = px[xx, yy]
                    if a > 0:
                        rs.append(r); gs.append(g); bs.append(b)
            if not rs:
                continue
            mr, mg, mb = sum(rs) / len(rs), sum(gs) / len(gs), sum(bs) / len(bs)
            hue, sat, val = colorsys.rgb_to_hsv(mr / 255.0, mg / 255.0, mb / 255.0)

            # Classify material by hue/sat/val
            is_rice = sat < 0.18 and val > 0.78
            is_dark_vessel = val < 0.40
            is_green = 0.20 <= hue <= 0.46 and sat >= 0.22
            is_warm_crispy = (hue < 0.16 or hue > 0.90) and sat >= 0.24 and not is_dark_vessel

            # Apply crisp 2x2 pixel-art cluster grid subtle texture inside 32x32 cell
            cell_seed = seed * 31 + row * 7 + col * 13
            for by in range(0, 32, 2):
                for bx in range(0, 32, 2):
                    n = ((bx * 374761393) ^ (by * 668265263) ^ (cell_seed * 1274126177)) & 0xffff
                    t = (n / 65535.0) - 0.5  # -0.5 .. +0.5
                    # Directional micro-bevel near UV tile top/left vs bottom/right edge
                    edge_bias = 0.0
                    if by < 2 or bx < 2:
                        edge_bias = 0.04
                    elif by >= 30 or bx >= 30:
                        edge_bias = -0.05

                    if is_rice:
                        # Distinct fluffy matte rice grains (2x2 staggered clusters)
                        dv = (0.045 if t > 0.15 else (-0.055 if t < -0.18 else 0.0)) + edge_bias
                        dh = -0.02 if dv > 0 else 0.48
                        s_mod = 0.85 if dv > 0 else 1.35
                    elif is_green:
                        # Organic vegetable leaf veins & clusters
                        dv = (0.06 if t > 0.12 else (-0.07 if t < -0.16 else 0.0)) + edge_bias
                        dh = 0.22 if dv > 0 else 0.48
                        s_mod = 0.82 if dv > 0 else 1.15
                    elif is_warm_crispy:
                        # Crispy katsu / noodle / roasted sear
                        dv = (0.07 if t > 0.14 else (-0.085 if t < -0.16 else 0.0)) + edge_bias
                        dh = 0.12 if dv > 0 else 0.02
                        s_mod = 0.78 if dv > 0 else 1.14
                    elif is_dark_vessel:
                        # Matte-glaze bento lacquer / stoneware sheen
                        dv = (0.035 if t > 0.2 else (-0.035 if t < -0.2 else 0.0)) + edge_bias
                        dh = 0.62
                        s_mod = 1.08
                    else:
                        dv = (0.04 if t > 0.16 else (-0.045 if t < -0.16 else 0.0)) + edge_bias
                        dh = 0.14 if dv > 0 else 0.60
                        s_mod = 0.90 if dv > 0 else 1.12

                    for sy in range(2):
                        for sx in range(2):
                            xx, yy = x0 + bx + sx, y0 + by + sy
                            r, g, b, a = px[xx, yy]
                            if a == 0:
                                continue
                            ph, ps, pv = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
                            nh = lerp_hue(ph, dh, 0.16 if abs(dv) > 0.02 else 0.04)
                            ns = clamp(ps * s_mod)
                            nv = clamp(pv + dv)
                            # Keep slight natural variation inside 2x2 grain
                            if sx == 1 and sy == 1 and abs(dv) > 0.04:
                                nv = clamp(nv - 0.02)
                            px[xx, yy] = hsv_to_rgba(nh, ns, nv, a)
    return src
