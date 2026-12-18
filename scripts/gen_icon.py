#!/usr/bin/env python3
"""生成 DiKa 品牌图标（零第三方依赖）。

设计：圆角方形 + 对角三色渐变（紫 → 靛 → 青）+ 居中白色首字母 D。
与 Voxril 图标同源版式，保持同一产品家族的视觉语言。

每个尺寸都按矢量独立重绘（SDF 抗锯齿），而不是从 512 缩放，
所以小尺寸下笔画依然锐利。圆形图标版本用同一套几何画在圆形底上。

产出（相对仓库根目录）：
- app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png
- app/src/main/res/mipmap-{...}/ic_launcher_round.png
- app/src/main/ic_launcher-playstore.png  512x512（四周留白）
- website/public/assets/icon.png          512x512（与 Play 图标同源）
- website/public/favicon.svg              浏览器 favicon（矢量、满版）

可重复执行，直接覆盖旧图标。用法：python3 scripts/gen_icon.py
"""
import math
import os
import struct
import time
import zlib

CONTENT_RATIO = 1.0           # 启动器图标满版（圆角方形贴边）
STORE_CONTENT_RATIO = 0.922   # Play 商店 / 网站图标四周留白
CORNER_RATIO = 0.2255         # 圆角半径 / 内容边长
STROKE_RATIO = 0.088          # 笔画半宽 / 内容边长

# D 字形几何（以内容中心为原点，y 轴向下，按内容边长归一化）
STEM_X = -0.235
HALF_H = 0.235
BOWL_RX = 0.455

STOPS = [                     # 对角渐变色标（与 Voxril 同家族）
    (0.00, (124, 58, 237)),   # #7C3AED
    (0.55, (99, 102, 241)),   # #6366F1
    (1.00, (34, 211, 238)),   # #22D3EE
]

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")
PLAYSTORE_PNG = os.path.join(ROOT, "app", "src", "main", "ic_launcher-playstore.png")
WEBSITE_ICON = os.path.join(ROOT, "website", "public", "assets", "icon.png")
FAVICON_SVG = os.path.join(ROOT, "website", "public", "favicon.svg")

# Android mipmap 密度 → 像素边长
DENSITIES = [
    ("mdpi", 48),
    ("hdpi", 72),
    ("xhdpi", 96),
    ("xxhdpi", 144),
    ("xxxhdpi", 192),
]


def lerp(a: float, b: float, t: float) -> float:
    return a + (b - a) * t


def gradient(t: float):
    t = 0.0 if t < 0 else 1.0 if t > 1 else t
    for i in range(len(STOPS) - 1):
        t0, c0 = STOPS[i]
        t1, c1 = STOPS[i + 1]
        if t <= t1:
            u = 0.0 if t1 <= t0 else (t - t0) / (t1 - t0)
            return (lerp(c0[0], c1[0], u), lerp(c0[1], c1[1], u), lerp(c0[2], c1[2], u))
    return STOPS[-1][1]


def rounded_rect_sdf(px: float, py: float, half: float, r: float) -> float:
    qx = abs(px) - half + r
    qy = abs(py) - half + r
    ax = qx if qx > 0 else 0.0
    ay = qy if qy > 0 else 0.0
    return math.sqrt(ax * ax + ay * ay) + min(max(qx, qy), 0.0) - r


def d_sdf(px: float, py: float, content: float, stroke: float) -> float:
    """字母 D 的带符号距离：左竖笔 + 右半椭圆弧笔画，返回 <0 表示在笔画内。"""
    stem_x = STEM_X * content
    half_h = HALF_H * content
    rx = BOWL_RX * content

    # 竖笔（圆头胶囊）
    dx = abs(px - stem_x)
    dy = abs(py) - half_h
    if dy <= 0.0:
        d_stem = dx
    else:
        d_stem = math.sqrt(dx * dx + dy * dy)
    d_stem -= stroke

    # 右半椭圆弧（椭圆环的右半边）
    d_bowl = float("inf")
    if px >= stem_x:
        xr = px - stem_x
        r = math.sqrt((xr / rx) ** 2 + (py / half_h) ** 2)
        if r > 1e-9:
            gx = xr / (rx * rx) / r
            gy = py / (half_h * half_h) / r
            g = math.sqrt(gx * gx + gy * gy)
            d_bowl = abs(r - 1.0) / g - stroke

    return d_stem if d_stem < d_bowl else d_bowl


def render(size: int, round_shape=False, content_ratio=CONTENT_RATIO) -> bytearray:
    # 内容区域占画布 content_ratio，四周留白
    content = size * content_ratio
    pad = (size - content) / 2.0
    center = size / 2.0
    half = content / 2.0
    radius = CORNER_RATIO * content
    stroke = STROKE_RATIO * content

    # 顶部柔光中心
    lx, ly = 0.0, -0.30 * content
    light_r = 0.95 * content

    rows = bytearray()
    px_scale = 1.0 / (2.0 * (content - 1))
    inv_content = 1.0 / content

    for y in range(size):
        rows.append(0)  # PNG filter type: None
        cy = y + 0.5 - center
        yn = ((y + 0.5) - pad) * inv_content
        yn = 0.0 if yn < 0.0 else 1.0 if yn > 1.0 else yn
        for x in range(size):
            cx = x + 0.5 - center

            if round_shape:
                sd = math.hypot(cx, cy) - (half - 0.5)
            else:
                sd = rounded_rect_sdf(cx, cy, half - 0.5, radius)
            acov = 0.5 - sd
            if acov <= 0.0:
                rows.extend((0, 0, 0, 0))
                continue
            if acov > 1.0:
                acov = 1.0

            # 对角渐变（按内容区域归一化）
            r, g, b = gradient((x - pad + y - pad) * px_scale)

            # 左上柔光（提升高级质感）
            dx = cx - lx
            dy = cy - ly
            light = 1.0 - math.sqrt(dx * dx + dy * dy) / light_r
            if light > 0.0:
                light = light * light * 0.16
                r += (255.0 - r) * light
                g += (255.0 - g) * light
                b += (255.0 - b) * light

            # 字母 D（白色 → 底部略偏淡紫，避免死白）
            d = d_sdf(cx, cy, content, stroke)
            dcov = 0.5 - d
            if dcov > 0.0:
                if dcov > 1.0:
                    dcov = 1.0
                vr = lerp(255.0, 226.0, yn)
                vg = lerp(255.0, 232.0, yn)
                vb = 255.0
                r = r * (1.0 - dcov) + vr * dcov
                g = g * (1.0 - dcov) + vg * dcov
                b = b * (1.0 - dcov) + vb * dcov

            rows.extend((
                int(r + 0.5) if r < 255 else 255,
                int(g + 0.5) if g < 255 else 255,
                int(b + 0.5) if b < 255 else 255,
                int(acov * 255.0 + 0.5),
            ))
    return rows


def png_bytes(size: int, raw: bytes) -> bytes:
    def chunk(tag: bytes, data: bytes) -> bytes:
        return (struct.pack(">I", len(data)) + tag + data
                + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF))

    ihdr = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", ihdr)
            + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
            + chunk(b"IEND", b""))


def write_png(path: str, size: int, raw: bytes) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png_bytes(size, raw))


def write_favicon_svg(path: str) -> None:
    """输出浏览器 favicon（矢量），与 PNG 图标同一套几何参数。

    满版不留意白——浏览器标签页本身很小，留白会让图形缩得看不清。
    """
    view = 64.0
    center = view / 2.0
    radius = CORNER_RATIO * view
    stroke = 2.0 * STROKE_RATIO * view
    stem_x = center + STEM_X * view
    top_y = center - HALF_H * view
    bottom_y = center + HALF_H * view
    rx = BOWL_RX * view
    ry = HALF_H * view
    stops = "\n".join(
        '      <stop offset="{:.2f}" stop-color="#{:02X}{:02X}{:02X}"/>'.format(off, *rgb)
        for off, rgb in STOPS
    )
    svg = f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {view:g} {view:g}" fill="none">
  <!-- 由 scripts/gen_icon.py 生成，与打包图标同源，请勿手改 -->
  <defs>
    <linearGradient id="dika-g" x1="0" y1="0" x2="{view:g}" y2="{view:g}" gradientUnits="userSpaceOnUse">
{stops}
    </linearGradient>
  </defs>
  <rect width="{view:g}" height="{view:g}" rx="{radius:.2f}" fill="url(#dika-g)"/>
  <path d="M{stem_x:.2f} {top_y:.2f} L{stem_x:.2f} {bottom_y:.2f}" stroke="#FFFFFF" stroke-width="{stroke:.2f}" stroke-linecap="round"/>
  <path d="M{stem_x:.2f} {top_y:.2f} A{rx:.2f} {ry:.2f} 0 0 1 {stem_x:.2f} {bottom_y:.2f}" stroke="#FFFFFF" stroke-width="{stroke:.2f}" stroke-linecap="round"/>
</svg>
"""
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(svg)


def main() -> None:
    t0 = time.time()
    for density, size in DENSITIES:
        base = os.path.join(RES, f"mipmap-{density}")
        write_png(os.path.join(base, "ic_launcher.png"), size, render(size))
        write_png(os.path.join(base, "ic_launcher_round.png"), size, render(size, round_shape=True))
    print(f"[icon] 已生成 {len(DENSITIES)} 套 mipmap 图标 用时 {time.time() - t0:.1f}s")

    store = 512
    raw_store = render(store, content_ratio=STORE_CONTENT_RATIO)
    write_png(PLAYSTORE_PNG, store, raw_store)
    print(f"[icon] 已生成 {PLAYSTORE_PNG} ({store}x{store})")

    write_png(WEBSITE_ICON, store, raw_store)
    print(f"[icon] 已生成 {WEBSITE_ICON} ({store}x{store})")

    write_favicon_svg(FAVICON_SVG)
    print(f"[icon] 已生成 {FAVICON_SVG}")


if __name__ == "__main__":
    main()
