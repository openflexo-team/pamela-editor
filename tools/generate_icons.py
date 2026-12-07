#!/usr/bin/env python3
"""
Generate icons for the PAMELA Editor, Eclipse JDT style.

Icons produced:
  Eclipse-style (16x16 only, matching JDT conventions):
    Package_16x16.png
    Interface_16x16.png
    Method_16x16.png

  Custom PAMELA icons (16, 32, 64):
    Property_16x16.png  / Property_32x32.png  / Property_64x64.png
    PamelaModel_16x16.png / PamelaModel_32x32.png / PamelaModel_64x64.png

  With --app, only the application icon (the PamelaModel hexagon, rendered at 1024 px):
    Icons/PamelaEditor_128x128.png, _256x256.png, _512x512.png   window and dock icons (in the jar)
    src/main/packaging/PamelaEditor.png  (512, Linux installer)
    src/main/packaging/PamelaEditor.ico  (16..256, Windows installer)
    src/main/packaging/PamelaEditor.icns (16..1024, macOS installer; needs /usr/bin/iconutil, macOS only)

Needs Pillow:  python3 -m venv /tmp/venv && /tmp/venv/bin/pip install pillow && /tmp/venv/bin/python tools/generate_icons.py --app
"""

from PIL import Image, ImageDraw, ImageFont
import os
import math
import shutil
import subprocess
import sys
import tempfile

UI = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "pamela-editor-ui", "src", "main")
OUT = os.path.normpath(os.path.join(UI, "resources", "Icons"))
PACKAGING = os.path.normpath(os.path.join(UI, "packaging"))

# ---------------------------------------------------------------------------
# Colour palette (Eclipse JDT-inspired + PAMELA custom)
# ---------------------------------------------------------------------------
TRANSPARENT = (0, 0, 0, 0)

# Eclipse JDT colours
PKG_BODY    = (232, 196, 100, 255)   # warm yellow — folder body
PKG_BORDER  = (140, 100,  20, 255)   # darker brown border
PKG_SHADOW  = (180, 140,  50, 255)   # folder shadow / darker face
PKG_TAB     = (200, 165,  60, 255)   # folder tab

IFC_BG      = (110,  50, 175, 255)   # purple — interface marker
IFC_BORDER  = ( 70,  20, 130, 255)
IFC_FG      = (255, 255, 255, 255)   # white letter

MTH_BG      = (200,  35,  35, 255)   # red — method marker
MTH_BORDER  = (140,  10,  10, 255)
MTH_FG      = (255, 255, 255, 255)

# PAMELA property — teal/cyan (distinct from Eclipse field blue)
PROP_BG     = ( 20, 140, 160, 255)
PROP_BORDER = (  0,  90, 110, 255)
PROP_FG     = (255, 255, 255, 255)
PROP_AT     = (255, 230,  80, 255)   # yellow "@" glyph

# PAMELA model — orange/amber primary
PM_BG       = (230, 120,  20, 255)   # amber
PM_BORDER   = (160,  70,   5, 255)
PM_FG       = (255, 255, 255, 255)
PM_NODE     = ( 80, 160, 220, 255)   # blue nodes
PM_EDGE     = (200, 200, 200, 255)

# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

def new_img(size):
    return Image.new("RGBA", (size, size), TRANSPARENT)

def aa_circle(draw, cx, cy, r, fill, outline=None, lw=1):
    """Draw a filled circle with optional outline."""
    x0, y0 = cx - r, cy - r
    x1, y1 = cx + r, cy + r
    draw.ellipse([x0, y0, x1, y1], fill=fill, outline=outline, width=lw)

def rounded_rect(draw, x0, y0, x1, y1, r, fill, outline=None, lw=1):
    draw.rounded_rectangle([x0, y0, x1, y1], radius=r, fill=fill, outline=outline, width=lw)

def scale_coords(coords, factor):
    return [(x * factor, y * factor) for x, y in coords]

def save(img, name):
    path = os.path.join(OUT, name)
    img.save(path, "PNG")
    print(f"  wrote {path}")

# ---------------------------------------------------------------------------
# Eclipse Package icon — 16x16
# Classic JDT: tan folder shape, slightly 3-D look
# ---------------------------------------------------------------------------
def make_package_16():
    img = new_img(16)
    d = ImageDraw.Draw(img)

    # Folder body (main face)
    rounded_rect(d, 1, 4, 14, 14, 1, PKG_BODY, PKG_BORDER, 1)

    # Folder tab (top-left bump)
    d.polygon([(1,4),(1,2),(5,2),(6,4)], fill=PKG_TAB)
    d.line([(1,2),(5,2),(6,4)], fill=PKG_BORDER, width=1)

    # Interior highlight — horizontal lines suggesting "package contents"
    for y in (7, 9, 11):
        d.line([(3, y), (12, y)], fill=PKG_SHADOW, width=1)

    save(img, "Package_16x16.png")

# ---------------------------------------------------------------------------
# Eclipse Interface icon — 16x16
# Classic JDT: purple square with white "I" (thin, serif-like)
# ---------------------------------------------------------------------------
def make_interface_16():
    img = new_img(16)
    d = ImageDraw.Draw(img)

    # Purple rounded square
    rounded_rect(d, 1, 1, 14, 14, 2, IFC_BG, IFC_BORDER, 1)

    # White "I" — top bar, stem, bottom bar (bold, clearly readable at 16px)
    d.line([(5, 4), (10, 4)],  fill=IFC_FG, width=2)   # top bar
    d.line([(7, 4), (7, 11)],  fill=IFC_FG, width=2)   # stem (centre x=7)
    d.line([(5, 11),(10, 11)], fill=IFC_FG, width=2)   # bottom bar

    save(img, "Interface_16x16.png")

# ---------------------------------------------------------------------------
# Abstract Interface icon — 16x16
# Same as Interface but background lightened to signal "abstract / incomplete".
# ---------------------------------------------------------------------------
def make_interface_abstract_16():
    img = new_img(16)
    d = ImageDraw.Draw(img)

    # Lighter purple (desaturated) for the abstract variant
    abs_bg     = (155,  90, 195, 255)
    abs_border = ( 95,  45, 140, 255)

    rounded_rect(d, 1, 1, 14, 14, 2, abs_bg, abs_border, 1)

    # Italic-style "I": shifted 1 px right at top, 1 px left at bottom
    d.line([(6, 4), (11, 4)],  fill=IFC_FG, width=2)   # top bar (shifted right)
    d.line([(8, 4), (6, 11)],  fill=IFC_FG, width=2)   # slanted stem
    d.line([(4, 11),(9, 11)],  fill=IFC_FG, width=2)   # bottom bar (shifted left)

    save(img, "InterfaceAbstract_16x16.png")

# ---------------------------------------------------------------------------
# Eclipse Class icon — 16x16
# Classic JDT: green rounded square with white "C"
# Used for SourceImplementationClass.
# ---------------------------------------------------------------------------
def make_class_16():
    img = new_img(16)
    d = ImageDraw.Draw(img)

    cls_bg     = ( 60, 160,  60, 255)
    cls_border = ( 25, 100,  25, 255)
    cls_fg     = (255, 255, 255, 255)

    rounded_rect(d, 1, 1, 14, 14, 2, cls_bg, cls_border, 1)

    # White "C" — arc-like: top bar, left stem, bottom bar
    d.line([(9,  4), (5,  4)], fill=cls_fg, width=2)   # top
    d.line([(4,  4), (4, 11)], fill=cls_fg, width=2)   # left stem
    d.line([(5, 11), (9, 11)], fill=cls_fg, width=2)   # bottom
    # small inner top-right serifs for the C opening
    d.point((9, 5), fill=cls_fg)
    d.point((9, 10), fill=cls_fg)

    save(img, "Class_16x16.png")

# ---------------------------------------------------------------------------
# Eclipse Method icon — 16x16
# Classic JDT: red circle with white triangle (▶) — "execute" metaphor
# ---------------------------------------------------------------------------
def make_method_16():
    img = new_img(16)
    d = ImageDraw.Draw(img)

    # Red filled circle
    aa_circle(d, 8, 8, 6, MTH_BG, MTH_BORDER, 1)

    # White play triangle (▶) pointing right
    d.polygon([(5,5),(5,11),(11,8)], fill=MTH_FG)

    save(img, "Method_16x16.png")

# ---------------------------------------------------------------------------
# Property icon — 16 / 32 / 64
#
# Design: teal rounded rectangle with:
#   - white "P" letter (bold)
#   - small yellow "@" superscript (top-right corner) — signals annotation
#
# The "@" distinguishes a PAMELA property (@Getter) from a plain Java field.
# ---------------------------------------------------------------------------

def make_property(size):
    img = new_img(size)
    d = ImageDraw.Draw(img)
    s = size / 16  # scale factor relative to 16px reference

    pad  = max(1, round(1 * s))
    r    = max(2, round(2 * s))
    bw   = max(1, round(1 * s))

    # Teal rounded rectangle body
    rounded_rect(d,
                 pad, pad, size - pad - 1, size - pad - 1,
                 r, PROP_BG, PROP_BORDER, bw)

    # --- White "P" letter (hand-drawn pixel strokes, scaled) ---
    # Reference design at 16px:
    #   stem  : x=4, y=3..12  (width 2)
    #   top    : x=4..9, y=3  (width 2)
    #   middle : x=4..9, y=7  (width 2)
    #   curve right side: x=9, y=3..7 (filled)
    p = round(4 * s)   # left x of stem
    pw = max(2, round(2 * s))   # stem width
    t  = round(3 * s)   # top y
    m  = round(7 * s)   # middle y
    b  = round(12 * s)  # bottom y
    cr = round(9 * s)   # right edge of bowl

    # Stem
    d.rectangle([p, t, p + pw - 1, b], fill=PROP_FG)
    # Top bar
    d.rectangle([p, t, cr, t + pw - 1], fill=PROP_FG)
    # Middle bar
    d.rectangle([p, m, cr, m + pw - 1], fill=PROP_FG)
    # Right side of bowl (vertical bar connecting top and middle)
    d.rectangle([cr - pw + 1, t, cr, m + pw - 1], fill=PROP_FG)

    # --- Yellow "@" in top-right corner ---
    # At 16px: a tiny "@" occupying a ~4x4 zone at (10,2)
    at_size = max(4, round(4 * s))
    at_x = size - pad - at_size - round(1 * s)
    at_y = pad + round(1 * s)

    # Draw a mini "@": outer ring + inner "a" — simplified as circle + dot
    aw = at_size
    ah = at_size
    # Outer circle
    d.ellipse([at_x, at_y, at_x + aw, at_y + ah],
              outline=PROP_AT, width=max(1, round(1 * s)))
    # Inner dot  (tiny "a" nucleus)
    inner = max(1, round(1 * s))
    cx_at = at_x + aw // 2
    cy_at = at_y + ah // 2
    d.ellipse([cx_at - inner, cy_at - inner, cx_at + inner, cy_at + inner],
              fill=PROP_AT)
    # Tail of "@" — short horizontal stroke to the right
    tail_y = cy_at + inner
    d.line([(cx_at + inner, tail_y),
            (at_x + aw - max(1, round(1*s)), tail_y)],
           fill=PROP_AT, width=max(1, round(1*s)))

    save(img, f"Property_{size}x{size}.png")

# ---------------------------------------------------------------------------
# PamelaModel icon — 16 / 32 / 64
#
# Design: flat-top hexagon (amber/orange), rendered at 512×512 then
# downscaled with LANCZOS for anti-aliasing.
#
# Visual elements:
#   - Flat-top hexagon with a 2-tone lighting effect (bright top-left face,
#     darker bottom face) to suggest depth without a real gradient.
#   - Bold white "P" with a true semicircular bowl (drawn with pieslice).
#   - At 32/64: 3 small blue "entity" dots at 3 alternating hexagon vertices,
#     connected by thin white lines — the meta-model graph, contained inside.
# ---------------------------------------------------------------------------

def hex_points(cx, cy, r, angle_offset=30):
    """
    Regular hexagon vertices. angle_offset=30 gives a flat-top hexagon
    (flat horizontal edges at top and bottom).
    """
    pts = []
    for i in range(6):
        a = math.radians(60 * i + angle_offset)
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts

def render_pamela_model(MASTER=512):
    """Render the hexagon at MASTER size (the 16/32/64 icons were produced from 512)."""
    img = Image.new("RGBA", (MASTER, MASTER), TRANSPARENT)
    d = ImageDraw.Draw(img)

    cx = MASTER / 2
    cy = MASTER / 2
    r_hex = MASTER * 0.44      # hex fills ~88% of canvas

    pts = hex_points(cx, cy, r_hex)

    # ---- Base hexagon fill ----
    d.polygon(pts, fill=PM_BG)

    # ---- Lighting: top-left "lit face" overlay ----
    # The flat-top hexagon has 6 faces. Top face = vertices 0,1 ; upper-left = 1,2 etc.
    # We lighten the top and upper-left faces with a semi-transparent white wedge.
    lit_pts = [
        (cx, cy),               # centre
        pts[0],                 # top-right vertex
        pts[1],                 # top-left vertex
        pts[2],                 # left vertex
    ]
    overlay = Image.new("RGBA", (MASTER, MASTER), (0, 0, 0, 0))
    od = ImageDraw.Draw(overlay)
    od.polygon(lit_pts, fill=(255, 255, 255, 55))   # ~22% white
    img = Image.alpha_composite(img, overlay)
    d = ImageDraw.Draw(img)

    # ---- Shadow: bottom face ----
    shadow_pts = [
        (cx, cy),
        pts[3],   # bottom-left vertex
        pts[4],   # bottom vertex (well, for flat-top: lowest point is between 3&4)
        pts[5],   # bottom-right
    ]
    overlay2 = Image.new("RGBA", (MASTER, MASTER), (0, 0, 0, 0))
    od2 = ImageDraw.Draw(overlay2)
    od2.polygon(shadow_pts, fill=(0, 0, 0, 40))
    img = Image.alpha_composite(img, overlay2)
    d = ImageDraw.Draw(img)

    # ---- Hexagon outline ----
    d.polygon(pts, outline=PM_BORDER, width=round(MASTER * 0.022))

    # (no nodes — keep the icon clean and simple)

    # ---- "P" letter — drawn via a grayscale mask to handle the inner cutout
    # cleanly (avoids painting PM_BG on top of the lit hexagon face).
    #
    # Geometry (at MASTER=512):
    #   stem left  : cx - 80 = 176
    #   stem right : cx - 30 = 226   (stem width = 50 px)
    #   stem top   : cy - 135 = 121
    #   stem bottom: cy + 135 = 391  (P height = 270 px)
    #   bowl cx    : 226             (= stem right edge)
    #   bowl cy    : 121 + 95 = 216  (= stem top + outer radius)
    #   bowl outer r: 95 px
    #   bowl inner r: 47 px          (stroke thickness = 48 px)
    # Visual centre of whole glyph: x ≈ 248, y = 256 — very close to hex centre.
    # ---------------------------------------------------------------------------

    M = MASTER   # shorthand

    # Proportional coordinates
    stem_x0  = round(cx - M * 0.156)   # 176
    stem_x1  = round(cx - M * 0.059)   # 226
    stem_y0  = round(cy - M * 0.264)   # 121
    stem_y1  = round(cy + M * 0.264)   # 391
    bowl_cx  = stem_x1                 # 226
    bowl_or  = round(M * 0.186)        # outer radius 95
    bowl_ir  = round(M * 0.092)        # inner radius 47  (stroke ≈ 48 px)
    bowl_cy  = stem_y0 + bowl_or       # top of P + outer radius

    # Build the P as a greyscale mask:  255 = paint white, 0 = keep hex bg
    p_mask = Image.new("L", (M, M), 0)
    pm = ImageDraw.Draw(p_mask)

    # 1. Stem
    pm.rectangle([stem_x0, stem_y0, stem_x1, stem_y1], fill=255)

    # 2. Outer bowl (right-side half-disc, start=-90→90 in PIL clockwise)
    bx0, by0 = bowl_cx - bowl_or, bowl_cy - bowl_or
    bx1, by1 = bowl_cx + bowl_or, bowl_cy + bowl_or
    pm.pieslice([bx0, by0, bx1, by1], start=-90, end=90, fill=255)

    # 3. Inner cutout — erase (fill=0) so the hex background shows through
    ix0, iy0 = bowl_cx - bowl_ir, bowl_cy - bowl_ir
    ix1, iy1 = bowl_cx + bowl_ir, bowl_cy + bowl_ir
    pm.pieslice([ix0, iy0, ix1, iy1], start=-90, end=90, fill=0)

    # 4. The pieslice stops at x=bowl_cx on the left, but we need the stem to
    #    remain solid at x=stem_x0..stem_x1.  Re-stamp the stem so it isn't
    #    accidentally erased by the inner cutout at the junction pixels.
    pm.rectangle([stem_x0, stem_y0, stem_x1, stem_y1], fill=255)

    # Paste white through the mask onto the hexagon image
    white_layer = Image.new("RGBA", (M, M), (255, 255, 255, 255))
    img.paste(white_layer, mask=p_mask)

    return img

def make_pamela_model(out_size):
    # ---- Downscale to target size with LANCZOS ----
    result = render_pamela_model().resize((out_size, out_size), Image.LANCZOS)
    save(result, f"PamelaModel_{out_size}x{out_size}.png")

# ---------------------------------------------------------------------------
# Application icon: the PamelaModel hexagon, for the window, the dock and the installers
# ---------------------------------------------------------------------------

def make_application_icons():
    master = render_pamela_model(1024)
    def sized(sz):
        return master if sz == 1024 else master.resize((sz, sz), Image.LANCZOS)

    for sz in (128, 256, 512):
        save(sized(sz), f"PamelaEditor_{sz}x{sz}.png")

    os.makedirs(PACKAGING, exist_ok=True)
    png = os.path.join(PACKAGING, "PamelaEditor.png")
    sized(512).save(png, "PNG")
    print(f"  wrote {png}")

    ico = os.path.join(PACKAGING, "PamelaEditor.ico")
    sized(256).save(ico, "ICO", sizes=[(s, s) for s in (16, 24, 32, 48, 64, 128, 256)])
    print(f"  wrote {ico}")

    iconutil = shutil.which("iconutil")
    if iconutil is None:
        print("  iconutil not found (macOS only): PamelaEditor.icns not regenerated")
        return
    with tempfile.TemporaryDirectory() as tmp:
        iconset = os.path.join(tmp, "PamelaEditor.iconset")
        os.makedirs(iconset)
        for sz in (16, 32, 128, 256, 512):
            sized(sz).save(os.path.join(iconset, f"icon_{sz}x{sz}.png"), "PNG")
            sized(sz * 2).save(os.path.join(iconset, f"icon_{sz}x{sz}@2x.png"), "PNG")
        icns = os.path.join(PACKAGING, "PamelaEditor.icns")
        subprocess.run([iconutil, "-c", "icns", iconset, "-o", icns], check=True)
        print(f"  wrote {icns}")

# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------
if __name__ == "__main__":
    if "--app" in sys.argv:
        print("Generating the application icons...")
        make_application_icons()
        print("Done.")
        sys.exit(0)

    print("Generating Eclipse-style icons (16x16)...")
    make_package_16()
    make_interface_16()
    make_interface_abstract_16()
    make_class_16()
    make_method_16()

    print("Generating Property icons...")
    for sz in (16, 32, 64):
        make_property(sz)

    print("Generating PamelaModel icons...")
    for sz in (16, 32, 64):
        make_pamela_model(sz)

    print("Done.")
