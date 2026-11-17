#!/usr/bin/env python3
"""Generates launcher icons + UI glyph PNGs for Android Builder Pro (needs Pillow)."""
import os, math, sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res")
S = 4            # supersampling
N = 96 * S
W = (255, 255, 255, 255)
GOLD = (255, 196, 0, 255)
FB = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FM = "/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf"

def font(path, size):
    return ImageFont.truetype(path, int(size * S))

def new(size=N):
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    return im, ImageDraw.Draw(im)

def sc(v):
    return [x * S for x in v]

def rr(d, box, r, fill=None, outline=None, width=0):
    d.rounded_rectangle(sc(box), radius=r * S, fill=fill, outline=outline, width=int(width * S))

def line(d, pts, w, fill=W):
    d.line(sc([c for p in pts for c in p]), fill=fill, width=int(w * S), joint="curve")
    r = w * S / 2
    for (x, y) in (pts[0], pts[-1]):
        d.ellipse([x * S - r, y * S - r, x * S + r, y * S + r], fill=fill)

def text(d, s, cx, cy, fnt, fill=W):
    d.text((cx * S, cy * S), s, font=fnt, fill=fill, anchor="mm")

# ---------------------------------------------------------------- glyphs
def g_home(d, c=W):
    d.polygon(sc([48, 12, 90, 50, 78, 50, 78, 84, 18, 84, 18, 50, 6, 50]), fill=c)
    rr(d, [40, 56, 56, 84], 2, fill=(0, 0, 0, 0))

def g_folder(d, c=W):
    rr(d, [8, 22, 42, 40], 5, fill=c)
    rr(d, [8, 30, 88, 78], 8, fill=c)

def g_folder_plus(d, c=W):
    rr(d, [6, 18, 40, 36], 5, fill=c)
    rr(d, [6, 26, 90, 76], 8, fill=c)
    d.ellipse(sc([52, 50, 92, 90]), fill=(61, 123, 255, 255), outline=(255, 255, 255, 255), width=3 * S)
    line(d, [(72, 58), (72, 82)], 5)
    line(d, [(60, 70), (84, 70)], 5)

def g_star(d, c=W):
    pts = []
    for i in range(10):
        a = -math.pi / 2 + i * math.pi / 5
        r = 42 if i % 2 == 0 else 18
        pts += [48 + r * math.cos(a), 52 + r * math.sin(a)]
    d.polygon(sc(pts), fill=c)

def g_gear(d, c=W):
    for i in range(8):
        a = i * math.pi / 4
        cx, cy = 48 + 34 * math.cos(a), 48 + 34 * math.sin(a)
        pts = []
        for dx, dy in ((-8, -7), (8, -7), (8, 7), (-8, 7)):
            ca, sa = math.cos(a), math.sin(a)
            pts += [cx + dx * ca - dy * sa, cy + dx * sa + dy * ca]
        d.polygon(sc(pts), fill=c)
    d.ellipse(sc([18, 18, 78, 78]), fill=c)
    d.ellipse(sc([36, 36, 60, 60]), fill=(0, 0, 0, 0))

def g_robot(d, c=W):
    line(d, [(48, 12), (48, 24)], 4, c)
    d.ellipse(sc([43, 6, 53, 16]), fill=c)
    rr(d, [16, 24, 80, 72], 16, fill=c)
    rr(d, [8, 38, 16, 58], 4, fill=c)
    rr(d, [80, 38, 88, 58], 4, fill=c)
    d.ellipse(sc([28, 38, 42, 52]), fill=(0, 0, 0, 0))
    d.ellipse(sc([54, 38, 68, 52]), fill=(0, 0, 0, 0))
    rr(d, [34, 60, 62, 65], 2.5, fill=(0, 0, 0, 0))
    rr(d, [26, 76, 70, 90], 6, fill=c)

def g_rocket(d, c=W):
    d.polygon(sc([48, 6, 66, 28, 66, 66, 30, 66, 30, 28]), fill=c)
    d.polygon(sc([30, 44, 14, 70, 30, 66]), fill=c)
    d.polygon(sc([66, 44, 82, 70, 66, 66]), fill=c)
    d.ellipse(sc([39, 28, 57, 46]), fill=(0, 0, 0, 0))
    d.polygon(sc([36, 72, 60, 72, 48, 92]), fill=(255, 196, 0, 255))

def g_java(d, c=W):
    for x in (34, 48, 62):
        line(d, [(x, 8), (x + 5, 16), (x - 4, 24), (x + 2, 32)], 3.5, c)
    d.polygon(sc([16, 40, 70, 40, 64, 80, 22, 80]), fill=c)
    d.arc(sc([58, 46, 86, 72]), 270, 100, fill=c, width=6 * S)
    rr(d, [12, 84, 76, 90], 3, fill=c)

def g_text(d, s, size=64, f=FB, c=W, dy=0):
    text(d, s, 48, 50 + dy, font(f, size), c)

def g_back(d, c=W):
    line(d, [(58, 16), (26, 48), (58, 80)], 9, c)

def g_up(d, c=W):
    line(d, [(48, 78), (48, 20)], 8, c)
    line(d, [(24, 42), (48, 18), (72, 42)], 8, c)

def g_play(d, c=W):
    d.polygon(sc([26, 12, 26, 84, 82, 48]), fill=c)

def g_undo(d, c=W, flip=False):
    d.arc(sc([20, 28, 84, 84]), 200, 20, fill=c, width=8 * S)
    d.polygon(sc([10, 46, 36, 18, 40, 52]), fill=c)
    return flip

def g_redo(d, c=W):
    im, dd = new()
    g_undo(dd, c)
    im = im.transpose(Image.FLIP_LEFT_RIGHT)
    d._image.paste(im, (0, 0), im)

def g_save(d, c=W):
    d.polygon(sc([12, 10, 72, 10, 86, 24, 86, 86, 12, 86]), fill=c)
    rr(d, [26, 10, 58, 32], 2, fill=(0, 0, 0, 0))
    rr(d, [46, 14, 54, 28], 1, fill=c)
    rr(d, [24, 48, 74, 86], 3, fill=(0, 0, 0, 0))
    rr(d, [32, 58, 66, 62], 2, fill=c)
    rr(d, [32, 68, 58, 72], 2, fill=c)

def g_search(d, c=W):
    d.ellipse(sc([12, 12, 64, 64]), outline=c, width=8 * S)
    line(d, [(56, 56), (84, 84)], 10, c)

def g_add(d, c=W):
    line(d, [(48, 14), (48, 82)], 10, c)
    line(d, [(14, 48), (82, 48)], 10, c)

def g_more(d, c=W):
    for y in (18, 48, 78):
        d.ellipse(sc([40, y - 8, 56, y + 8]), fill=c)

def g_copy(d, c=W):
    rr(d, [10, 10, 58, 66], 6, outline=c, width=7)
    rr(d, [34, 30, 86, 88], 6, fill=c)

def g_paste(d, c=W):
    rr(d, [14, 18, 82, 88], 8, fill=c)
    rr(d, [32, 8, 64, 28], 5, fill=(0, 0, 0, 0))
    rr(d, [36, 10, 60, 24], 4, fill=c)
    for y in (46, 60, 74):
        rr(d, [28, y, 68, y + 6], 3, fill=(0, 0, 0, 0))

def g_format(d, c=W):
    for y, x2 in ((18, 84), (34, 60), (50, 84), (66, 48), (82, 72)):
        line(d, [(12, y), (x2, y)], 6, c)

def g_crown(d, c=GOLD):
    d.polygon(sc([10, 30, 30, 50, 48, 14, 66, 50, 86, 30, 78, 76, 18, 76]), fill=c)
    rr(d, [18, 78, 78, 88], 4, fill=c)
    for x, y in ((10, 28), (48, 12), (86, 28)):
        d.ellipse(sc([x - 6, y - 6, x + 6, y + 6]), fill=c)

def g_check(d, c=W):
    line(d, [(18, 50), (40, 72), (80, 24)], 11, c)

def g_share(d, c=W):
    pts = [(74, 20), (22, 48), (74, 76)]
    line(d, [pts[0], pts[1], pts[2]], 5, c)
    for x, y in pts:
        d.ellipse(sc([x - 13, y - 13, x + 13, y + 13]), fill=c)

def g_install(d, c=W):
    line(d, [(48, 10), (48, 58)], 9, c)
    line(d, [(24, 36), (48, 60), (72, 36)], 9, c)
    rr(d, [14, 72, 82, 84], 5, fill=c)

def g_refresh(d, c=W):
    d.arc(sc([14, 14, 82, 82]), 40, 330, fill=c, width=9 * S)
    d.polygon(sc([66, 8, 90, 30, 60, 38]), fill=c)

def g_fullscreen(d, c=W):
    for (x, y, dx, dy) in ((14, 14, 1, 1), (82, 14, -1, 1), (14, 82, 1, -1), (82, 82, -1, -1)):
        line(d, [(x + dx * 24, y), (x, y), (x, y + dy * 24)], 8, c)

def g_send(d, c=W):
    d.polygon(sc([10, 12, 88, 48, 10, 84, 22, 48]), fill=c)
    d.polygon(sc([22, 48, 56, 48, 22, 44]), fill=(0, 0, 0, 0))

def g_trash(d, c=W):
    rr(d, [12, 18, 84, 28], 4, fill=c)
    rr(d, [34, 8, 62, 22], 4, fill=c)
    d.polygon(sc([20, 32, 76, 32, 70, 88, 26, 88]), fill=c)
    for x in (36, 48, 60):
        line(d, [(x, 42), (x, 78)], 4, (0, 0, 0, 0))

def g_edit(d, c=W):
    d.polygon(sc([58, 12, 84, 38, 36, 86, 10, 86, 10, 60]), fill=c)
    line(d, [(52, 18), (78, 44)], 5, (0, 0, 0, 0))

def g_zip(d, c=W):
    rr(d, [12, 14, 84, 84], 8, fill=c)
    for i, y in enumerate(range(18, 70, 10)):
        rr(d, [42 + (6 if i % 2 else 0), y, 50 + (6 if i % 2 else 0), y + 6], 1, fill=(0, 0, 0, 0))
    rr(d, [38, 66, 58, 82], 4, fill=(0, 0, 0, 0))

def g_file(d, c=W):
    d.polygon(sc([20, 8, 58, 8, 78, 28, 78, 88, 20, 88]), fill=c)
    d.polygon(sc([58, 8, 58, 28, 78, 28]), fill=(0, 0, 0, 90))
    for y in (46, 58, 70):
        rr(d, [30, y, 66, y + 5], 2, fill=(0, 0, 0, 0))

def g_menu(d, c=W):
    for y in (22, 48, 74):
        line(d, [(14, y), (82, y)], 8, c)

def g_eye(d, c=W):
    d.ellipse(sc([6, 24, 90, 72]), fill=c)
    d.ellipse(sc([30, 28, 66, 68]), fill=(0, 0, 0, 0))
    d.ellipse(sc([38, 34, 58, 62]), fill=c)

def g_attach(d, c=W):
    line(d, [(66, 30), (34, 62), (44, 72), (80, 36), (62, 14), (22, 54), (36, 82)], 6, c)

def g_close(d, c=W):
    line(d, [(18, 18), (78, 78)], 10, c)
    line(d, [(78, 18), (18, 78)], 10, c)

def g_globe(d, c=W):
    d.ellipse(sc([10, 10, 86, 86]), outline=c, width=6 * S)
    d.ellipse(sc([30, 10, 66, 86]), outline=c, width=5 * S)
    line(d, [(10, 48), (86, 48)], 5, c)
    line(d, [(18, 28), (78, 28)], 4, c)
    line(d, [(18, 68), (78, 68)], 4, c)

def g_lock(d, c=W):
    d.arc(sc([26, 8, 70, 52]), 180, 360, fill=c, width=8 * S)
    rr(d, [16, 40, 80, 88], 8, fill=c)
    d.ellipse(sc([41, 54, 55, 68]), fill=(0, 0, 0, 0))
    rr(d, [45, 62, 51, 76], 2, fill=(0, 0, 0, 0))

def g_info(d, c=W):
    d.ellipse(sc([8, 8, 88, 88]), fill=c)
    d.ellipse(sc([41, 20, 55, 34]), fill=(0, 0, 0, 0))
    rr(d, [42, 40, 54, 74], 4, fill=(0, 0, 0, 0))

def g_user(d, c=W):
    d.ellipse(sc([28, 8, 68, 48]), fill=c)
    d.pieslice(sc([10, 54, 86, 130]), 180, 360, fill=c)

def g_calc(d, c=W):
    rr(d, [16, 6, 80, 90], 10, fill=c)
    rr(d, [24, 14, 72, 30], 3, fill=(0, 0, 0, 0))
    for r in range(3):
        for k in range(3):
            d.ellipse(sc([26 + k * 17, 40 + r * 15, 38 + k * 17, 52 + r * 15]), fill=(0, 0, 0, 0))

def g_weather(d, c=W):
    d.ellipse(sc([46, 6, 86, 46]), fill=GOLD)
    d.ellipse(sc([10, 40, 46, 76]), fill=c)
    d.ellipse(sc([30, 30, 70, 76]), fill=c)
    d.ellipse(sc([52, 44, 88, 76]), fill=c)
    rr(d, [20, 56, 80, 76], 9, fill=c)

def g_notes(d, c=W):
    rr(d, [14, 8, 82, 88], 8, fill=c)
    for y in (26, 42, 58):
        rr(d, [26, y, 70, y + 6], 3, fill=(0, 0, 0, 0))
    rr(d, [26, 72, 50, 78], 3, fill=(0, 0, 0, 0))

def g_video(d, c=W):
    rr(d, [6, 20, 90, 76], 14, fill=(255, 40, 40, 255))
    d.polygon(sc([38, 34, 38, 62, 64, 48]), fill=c)

def g_android(d, c=W):
    d.pieslice(sc([16, 20, 80, 84]), 180, 360, fill=c)
    d.ellipse(sc([32, 40, 42, 50]), fill=(0, 0, 0, 0))
    d.ellipse(sc([54, 40, 64, 50]), fill=(0, 0, 0, 0))
    line(d, [(28, 28), (20, 14)], 4, c)
    line(d, [(68, 28), (76, 14)], 4, c)
    rr(d, [16, 56, 80, 88], 8, fill=c)

def g_layout(d, c=W):
    rr(d, [8, 12, 88, 84], 8, outline=c, width=6)
    rr(d, [8, 12, 88, 32], 6, fill=c)
    rr(d, [18, 44, 44, 74], 3, fill=c)
    rr(d, [52, 44, 78, 52], 3, fill=c)
    rr(d, [52, 60, 78, 68], 3, fill=c)

def g_key(d, c=W):
    d.ellipse(sc([8, 28, 52, 72]), fill=c)
    d.ellipse(sc([22, 42, 38, 58]), fill=(0, 0, 0, 0))
    rr(d, [48, 44, 90, 56], 3, fill=c)
    rr(d, [70, 56, 80, 70], 2, fill=c)

def g_moon(d, c=W):
    d.ellipse(sc([10, 10, 86, 86]), fill=c)
    d.ellipse(sc([34, 2, 100, 68]), fill=(0, 0, 0, 0))

def g_folderopen(d, c=W):
    g_folder(d, c)

def g_game(d, c=W):
    rr(d, [6, 26, 90, 72], 22, fill=c)
    rr(d, [22, 42, 44, 50], 2, fill=(0, 0, 0, 0))
    rr(d, [29, 35, 37, 57], 2, fill=(0, 0, 0, 0))
    d.ellipse(sc([58, 36, 68, 46]), fill=(0, 0, 0, 0))
    d.ellipse(sc([70, 46, 80, 56]), fill=(0, 0, 0, 0))

ICONS = {
    "ic_home": g_home, "ic_folder": g_folder, "ic_folder_plus": g_folder_plus, "ic_star": g_star,
    "ic_gear": g_gear, "ic_robot": g_robot, "ic_rocket": g_rocket, "ic_java": g_java,
    "ic_kotlin": lambda d: g_text(d, "K", 74), "ic_xml": lambda d: g_text(d, "</>", 40, FM),
    "ic_html": lambda d: g_text(d, "5", 74), "ic_css": lambda d: g_text(d, "3", 74),
    "ic_js": lambda d: g_text(d, "JS", 52),
    "ic_back": g_back, "ic_up": g_up, "ic_play": g_play, "ic_undo": g_undo, "ic_redo": g_redo,
    "ic_save": g_save, "ic_search": g_search, "ic_add": g_add, "ic_more": g_more, "ic_copy": g_copy,
    "ic_paste": g_paste, "ic_format": g_format, "ic_crown": g_crown, "ic_check": g_check,
    "ic_share": g_share, "ic_install": g_install, "ic_refresh": g_refresh, "ic_fullscreen": g_fullscreen,
    "ic_send": g_send, "ic_trash": g_trash, "ic_edit": g_edit, "ic_zip": g_zip, "ic_file": g_file,
    "ic_menu": g_menu, "ic_eye": g_eye, "ic_attach": g_attach, "ic_close": g_close, "ic_globe": g_globe,
    "ic_lock": g_lock, "ic_info": g_info, "ic_user": g_user, "ic_calc": g_calc, "ic_weather": g_weather,
    "ic_notes": g_notes, "ic_video": g_video, "ic_android": g_android, "ic_layout": g_layout,
    "ic_key": g_key, "ic_moon": g_moon, "ic_gradle": lambda d: g_text(d, "G", 74), "ic_chevron": lambda d: line(d, [(34, 16), (66, 48), (34, 80)], 9),
}

def save_icon(name, fn, out_dir):
    im, d = new()
    fn(d)
    im = im.resize((96, 96), Image.LANCZOS)
    im.save(os.path.join(out_dir, name + ".png"))

# ---------------------------------------------------------------- mascot / launcher
def mascot(d, ox, oy, k, crown=True, screen=True):
    """Draws the Android-bot in a 100x110 unit box at (ox,oy) with scale k."""
    def P(x, y):
        return (ox + x * k, oy + y * k)
    def B(x1, y1, x2, y2):
        return [ox + x1 * k, oy + y1 * k, ox + x2 * k, oy + y2 * k]
    G = (61, 220, 132, 255)
    GD = (36, 170, 98, 255)
    def rrect(box, r, fill):
        d.rounded_rectangle(B(*box), radius=r * k, fill=fill)
    # antennas
    for (x1, y1, x2, y2) in ((30, 24, 22, 10), (70, 24, 78, 10)):
        a, b = P(x1, y1), P(x2, y2)
        d.line([a, b], fill=G, width=int(3 * k))
        d.ellipse([b[0] - 1.6 * k, b[1] - 1.6 * k, b[0] + 1.6 * k, b[1] + 1.6 * k], fill=G)
    rrect((8, 54, 19, 82), 5.5, G); rrect((81, 54, 92, 82), 5.5, G)
    rrect((33, 82, 45, 102), 6, G); rrect((55, 82, 67, 102), 6, G)
    rrect((22, 54, 78, 90), 9, G)
    d.pieslice(B(22, 20, 78, 76), 180, 360, fill=G)
    # shading
    d.pieslice(B(22, 20, 78, 76), 180, 360, outline=GD, width=max(1, int(1.2 * k)))
    for ex in (38, 62):
        c = P(ex, 38)
        d.ellipse([c[0] - 3.4 * k, c[1] - 3.4 * k, c[0] + 3.4 * k, c[1] + 3.4 * k], fill=(255, 255, 255, 255))
    if screen:
        rrect((30, 58, 70, 84), 5, (10, 16, 40, 255))
        f = ImageFont.truetype(FM, max(8, int(15 * k)))
        c = P(50, 71)
        d.text(c, "</>", font=f, fill=(34, 211, 238, 255), anchor="mm")
    if crown:
        pts = [(36, 22), (36, 9), (43, 15), (50, 4), (57, 15), (64, 9), (64, 22)]
        d.polygon([P(x, y) for x, y in pts], fill=GOLD, outline=(255, 150, 0, 255))
        for (x, y) in ((36, 8), (50, 3), (64, 8)):
            c = P(x, y)
            d.ellipse([c[0] - 2.2 * k, c[1] - 2.2 * k, c[0] + 2.2 * k, c[1] + 2.2 * k], fill=(255, 232, 120, 255))

def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(len(a)))

def launcher(size=512):
    im = Image.new("RGBA", (size, size), (0, 0, 0, 255))
    px = im.load()
    top, bot = (28, 36, 100), (8, 12, 34)
    for y in range(size):
        c = lerp(top, bot, y / (size - 1)) + (255,)
        for x in range(size):
            px[x, y] = c
    # glow
    glow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse([size * 0.1, size * 0.1, size * 0.9, size * 0.9], fill=(90, 80, 255, 150))
    glow = glow.filter(ImageFilter.GaussianBlur(size * 0.07))
    im = Image.alpha_composite(im, glow)
    d = ImageDraw.Draw(im)
    # neon ring (blue -> purple)
    box = [size * 0.1, size * 0.1, size * 0.9, size * 0.9]
    for i in range(360):
        t = abs(i - 180) / 180.0
        col = lerp((34, 211, 238), (160, 90, 255), t) + (255,)
        d.arc(box, i - 90, i - 88, fill=col, width=max(2, int(size * 0.018)))
    k = size / 150.0
    mascot(d, size * 0.5 - 50 * k, size * 0.5 - 56 * k, k)
    return im

def tile_icon(name, fn, c1, c2, out_dir):
    size = 96 * S
    tile = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = Image.new("RGBA", (size, size))
    g = ImageDraw.Draw(px)
    for y in range(size):
        g.line([(0, y), (size, y)], fill=lerp(c1, c2, y / size) + (255,))
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, size - 1, size - 1], radius=22 * S, fill=255)
    tile.paste(px, (0, 0), mask)
    gl, gd = new()
    fn(gd)
    gl = gl.resize((int(size * 0.62), int(size * 0.62)), Image.LANCZOS)
    tile.paste(gl, ((size - gl.width) // 2, (size - gl.height) // 2), gl)
    tile.resize((96, 96), Image.LANCZOS).save(os.path.join(out_dir, name + ".png"))

TILES = {
    "tpl_calc": (g_calc, (61, 123, 255), (30, 70, 200)),
    "tpl_login": (g_user, (124, 77, 255), (80, 40, 200)),
    "tpl_youtube": (g_video, (255, 90, 90), (200, 30, 40)),
    "tpl_notes": (g_notes, (255, 167, 38), (230, 110, 10)),
    "tpl_todo": (g_check, (46, 219, 91), (20, 150, 60)),
    "tpl_weather": (g_weather, (34, 170, 238), (30, 90, 200)),
    "tpl_webview": (g_globe, (34, 211, 238), (20, 120, 200)),
    "tpl_game": (g_game, (236, 64, 122), (136, 14, 200)),
    "tpl_custom": (g_android, (61, 220, 132), (20, 140, 90)),
    "tpl_html": (lambda d: g_text(d, "</>", 40, FM), (255, 112, 67), (210, 60, 30)),
    "tpl_landing": (g_layout, (186, 104, 200), (110, 50, 190)),
}

def main():
    dr = os.path.join(RES, "drawable-xhdpi")
    os.makedirs(dr, exist_ok=True)
    for n, fn in ICONS.items():
        save_icon(n, fn, dr)
    for n, (fn, c1, c2) in TILES.items():
        tile_icon(n, fn, c1, c2, dr)
    big = launcher(1024)
    for dens, px in (("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)):
        d_ = os.path.join(RES, "mipmap-" + dens)
        os.makedirs(d_, exist_ok=True)
        big.resize((px, px), Image.LANCZOS).convert("RGBA").save(os.path.join(d_, "ic_launcher.png"))
    docs = os.path.join(RES, "..", "..", "..", "..", "docs")
    os.makedirs(docs, exist_ok=True)
    big.resize((512, 512), Image.LANCZOS).save(os.path.join(docs, "ic_launcher_512.png"))
    # splash/mascot standalone preview
    print("icons:", len(ICONS), "tiles:", len(TILES))

if __name__ == "__main__":
    main()
