#!/usr/bin/env python3
"""Turns raw emulator screenshots (from the screenshots workflow) into Google Play store images.

    python3 store/make_store_images.py RAW_DIR OUT_DIR

Writes phone screenshots (1080x2160 portrait, 1920x1080 landscape) with captions and gesture annotations,
the 1024x500 feature graphic and the 512x512 app icon. Needs Pillow and the Inter + JetBrains Mono fonts
(paths below; override with SSHNELL_FONT_DIR / SSHNELL_MONO_FONT).
"""
import math
import os
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

INTER = os.environ.get("SSHNELL_FONT_DIR", "/usr/share/fonts/opentype/inter")
MONO = os.environ.get("SSHNELL_MONO_FONT", "/usr/share/fonts/truetype/jetbrains-mono/JetBrainsMono-Bold.ttf")

INK = (11, 15, 20)
INK2 = (18, 28, 36)
MINT = (79, 240, 180)
SKY = (122, 167, 255)
TEXT = (236, 242, 247)
MUTED = (150, 164, 178)


def font(weight, size):
    return ImageFont.truetype(os.path.join(INTER, f"Inter-{weight}.otf"), size)


def background(w, h):
    img = Image.new("RGB", (w, h), INK)
    glow = Image.new("RGB", (w, h), INK)
    d = ImageDraw.Draw(glow)
    d.ellipse((int(w * 0.45), int(-h * 0.25), int(w * 1.45), int(h * 0.45)), fill=(18, 70, 60))
    d.ellipse((int(-w * 0.6), int(h * 0.6), int(w * 0.5), int(h * 1.3)), fill=(22, 36, 72))
    glow = glow.filter(ImageFilter.GaussianBlur(min(w, h) // 5))
    return Image.blend(img, glow, 0.9)


def rounded(shot, radius):
    mask = Image.new("L", shot.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, shot.size[0] - 1, shot.size[1] - 1), radius, fill=255)
    out = Image.new("RGBA", shot.size)
    out.paste(shot, (0, 0), mask)
    return out


def paste_device(canvas, shot, box_w, box_h, x, y, radius=44):
    """Scales the screenshot into the box, rounds it, adds a bezel and shadow. Returns (x, y, scale)."""
    s = min(box_w / shot.width, box_h / shot.height)
    w, h = int(shot.width * s), int(shot.height * s)
    shot = shot.convert("RGB").resize((w, h), Image.LANCZOS)
    x += (box_w - w) // 2
    bezel = 14
    shadow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle((x - bezel, y - bezel + 24, x + w + bezel, y + h + bezel + 24), radius + bezel, fill=(0, 0, 0, 150))
    shadow = shadow.filter(ImageFilter.GaussianBlur(30))
    canvas.alpha_composite(shadow)
    d = ImageDraw.Draw(canvas)
    d.rounded_rectangle((x - bezel, y - bezel, x + w + bezel, y + h + bezel), radius + bezel, fill=(30, 36, 44), outline=(60, 70, 82), width=3)
    canvas.alpha_composite(rounded(shot, radius), (x, y))
    return x, y, s


def caption(d, w, y, title, sub, title_size=76, sub_size=38, x=None, align="center", max_w=None):
    max_w = max_w or w - 120
    tf, sf = font("Bold", title_size), font("Regular", sub_size)
    lines = wrap(d, title, tf, max_w)
    for line in lines:
        tw = d.textlength(line, font=tf)
        d.text(((w - tw) / 2 if align == "center" else x, y), line, font=tf, fill=TEXT)
        y += int(title_size * 1.18)
    y += 14
    for line in wrap(d, sub, sf, max_w):
        tw = d.textlength(line, font=sf)
        d.text(((w - tw) / 2 if align == "center" else x, y), line, font=sf, fill=MUTED)
        y += int(sub_size * 1.4)
    return y


def wrap(d, text, f, max_w):
    words, lines, cur = text.split(), [], ""
    for word in words:
        t = (cur + " " + word).strip()
        if d.textlength(t, font=f) <= max_w:
            cur = t
        else:
            lines.append(cur)
            cur = word
    if cur:
        lines.append(cur)
    return lines


def clean_status_bar(img):
    """Repaints the Android status bar with a fixed 9:41 clock and full signal/battery icons, so every image
    matches (the emulator's demo mode doesn't always stick)."""
    img = img.convert("RGBA")
    w, h = img.size
    portrait = h > w
    y0, y1 = (30, 106) if portrait else (12, 62)
    bg = img.getpixel((w // 2, 6))
    d = ImageDraw.Draw(img)
    d.rectangle((0, y0, w, y1), fill=bg)
    lum = sum(bg[:3]) / 3
    fg = (20, 24, 30, 255) if lum > 128 else (236, 242, 247, 255)
    cy = (y0 + y1) // 2
    x_clock = 58 if portrait else 170
    f = font("Medium", 38 if portrait else 32)
    d.text((x_clock, cy), "9:41", font=f, fill=fg, anchor="lm")
    x = (w - 58) if portrait else (w - 80)
    # battery
    bw, bh = 22, 38
    d.rounded_rectangle((x - bw, cy - bh // 2, x, cy + bh // 2), 4, fill=fg)
    d.rectangle((x - bw + 6, cy - bh // 2 - 4, x - 6, cy - bh // 2), fill=fg)
    x -= bw + 22
    # cell signal
    d.polygon([(x, cy - 18), (x, cy + 18), (x - 36, cy + 18)], fill=fg)
    x -= 36 + 22
    # wifi
    for i, r in enumerate((30, 21, 12)):
        d.pieslice((x - 2 * 30 + (30 - r), cy + 16 - r, x - (30 - r), cy + 16 + r), 225, 315, fill=fg if i == 2 else None, outline=fg, width=6 if i < 2 else 1)
    return img


# ---- Gesture annotations (drawn in screenshot pixel coordinates, then mapped onto the canvas) -----------

def finger(layer, cx, cy, r=46):
    d = ImageDraw.Draw(layer)
    d.ellipse((cx - r - 14, cy - r - 14, cx + r + 14, cy + r + 14), fill=(255, 255, 255, 40))
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=(255, 255, 255, 150), outline=(255, 255, 255, 230), width=4)


def arrow(layer, x1, y1, x2, y2, color=MINT + (235,), width=12, head=34):
    d = ImageDraw.Draw(layer)
    d.line((x1, y1, x2, y2), fill=color, width=width)
    a = math.atan2(y2 - y1, x2 - x1)
    p1 = (x2 + head * math.cos(a), y2 + head * math.sin(a))
    p2 = (x2 + head * math.cos(a + 2.4), y2 + head * math.sin(a + 2.4))
    p3 = (x2 + head * math.cos(a - 2.4), y2 + head * math.sin(a - 2.4))
    d.polygon([p1, p2, p3], fill=color)


def chip(layer, cx, cy, text, size=40):
    d = ImageDraw.Draw(layer)
    f = font("SemiBold", size)
    tw = d.textlength(text, font=f)
    pad_x, h = 30, size + 30
    box = (cx - tw / 2 - pad_x, cy - h / 2, cx + tw / 2 + pad_x, cy + h / 2)
    d.rounded_rectangle(box, h / 2, fill=MINT + (245,))
    d.text((cx - tw / 2, cy - size / 2 - 6), text, font=f, fill=INK)


def gesture_overlay(size, kind):
    """Returns an RGBA layer the size of the raw screenshot with the gesture drawn on it."""
    w, h = size
    layer = Image.new("RGBA", size, (0, 0, 0, 0))
    cy = int(h * 0.42)
    if kind == "swipe_tabs":
        for dx in (-70, 70):
            finger(layer, int(w * 0.62) + dx, cy)
        arrow(layer, int(w * 0.78), cy + 120, int(w * 0.30), cy + 120)
        chip(layer, w // 2, cy + 240, "Two-finger swipe: next tab")
    elif kind == "swipe_history":
        cy = int(h * 0.52)
        for dx in (-70, 70):
            finger(layer, int(w * 0.5) + dx, cy + 80)
        arrow(layer, int(w * 0.80), cy + 220, int(w * 0.80), cy - 120)
        arrow(layer, int(w * 0.20), cy - 120, int(w * 0.20), cy + 220)
        chip(layer, w // 2, cy + 300, "Two-finger swipe: shell history")
    elif kind == "two_finger_tap":
        cy = int(h * 0.68)
        for dx in (-70, 70):
            finger(layer, int(w * 0.5) + dx, cy)
        chip(layer, w // 2, cy + 150, "Two-finger tap = Esc")
        chip(layer, w // 2, cy + 260, "Double tap = Tab · Pinch = zoom", size=34)
    return layer


# ---- Compositions ---------------------------------------------------------------------------------------

def portrait(raw, title, sub, overlay=None, out=None):
    W, H = 1080, 2160
    canvas = background(W, H).convert("RGBA")
    d = ImageDraw.Draw(canvas)
    y = caption(d, W, 110, title, sub)
    shot = clean_status_bar(Image.open(raw))
    if overlay:
        shot.alpha_composite(gesture_overlay(shot.size, overlay))
    top = max(y + 50, 430)
    paste_device(canvas, shot, W - 220, H - top - 60, 110, top)
    canvas.convert("RGB").save(out, optimize=True)


def landscape(raw, title, sub, out):
    W, H = 1920, 1080
    canvas = background(W, H).convert("RGBA")
    d = ImageDraw.Draw(canvas)
    caption(d, W, 50, title, sub, title_size=60, sub_size=32)
    shot = clean_status_bar(Image.open(raw))
    paste_device(canvas, shot, W - 240, H - 260, 120, 225, radius=36)
    canvas.convert("RGB").save(out, optimize=True)


def trio(raws, title, sub, out):
    W, H = 1080, 2160
    canvas = background(W, H).convert("RGBA")
    d = ImageDraw.Draw(canvas)
    y = caption(d, W, 110, title, sub)
    top = max(y + 80, 440)
    bw = 500
    positions = [(30, top + 190), (550, top + 190), (290, top)]  # back-left, back-right, front-centre
    for raw, (x, yy) in zip(raws, positions):
        paste_device(canvas, clean_status_bar(Image.open(raw)), bw, int(bw * 2400 / 1080), x, yy, radius=34)
    canvas.convert("RGB").save(out, optimize=True)


def icon(out, size=512):
    s = 4 * size
    img = Image.new("RGB", (s, s), INK)
    d = ImageDraw.Draw(img)
    k = s / 108
    d.polygon([(0, 78 * k), (108 * k, 52 * k), (108 * k, 108 * k), (0, 108 * k)], fill=INK2)
    # The adaptive-icon foreground is drawn for a 72dp safe zone; enlarge it a little for the flat Play icon.
    z, c = 1.25, 54
    def p(x, y):
        return ((c + (x - c) * z) * k, (c + (y - c) * z) * k)
    w = int(7 * z * k)
    pts = [p(33, 41), p(46, 54), p(33, 67)]
    d.line(pts, fill=MINT, width=w, joint="curve")
    for (x, y) in (pts[0], pts[2]):
        d.ellipse((x - w / 2, y - w / 2, x + w / 2, y + w / 2), fill=MINT)
    d.polygon([p(66, 30), p(51, 57), p(61, 57), p(55, 78), p(74, 49), p(64, 49), p(71, 30)], fill=MINT)
    img.resize((size, size), Image.LANCZOS).save(out)


def feature_graphic(raw_terminal, out):
    W, H = 1024, 500
    canvas = background(W, H).convert("RGBA")
    ic = Image.new("RGBA", (512, 512))
    icon("/tmp/_sshnell_icon.png")
    ic = rounded(Image.open("/tmp/_sshnell_icon.png").convert("RGB").resize((132, 132), Image.LANCZOS), 30)
    canvas.alpha_composite(ic, (64, 92))
    d = ImageDraw.Draw(canvas)
    d.text((64, 248), "SSHnell", font=font("Bold", 84), fill=TEXT)
    d.text((68, 350), "SSH, schnell.", font=ImageFont.truetype(MONO, 34), fill=MINT)
    d.text((68, 400), "Private · open source · no tracking", font=font("Regular", 28), fill=MUTED)
    shot = clean_status_bar(Image.open(raw_terminal))
    # Phone peeking in from the right, cropped by the frame.
    s = 560 / shot.width
    phone = shot.resize((560, int(shot.height * s)), Image.LANCZOS)
    phone = rounded(phone, 40)
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(layer).rounded_rectangle((548, 46, 548 + 560 + 24, 46 + phone.height + 24), 52, fill=(30, 36, 44, 255), outline=(60, 70, 82, 255), width=3)
    layer.alpha_composite(phone, (560, 58))
    rot = layer.rotate(-8, resample=Image.BICUBIC, center=(800, 300))
    canvas.alpha_composite(rot)
    canvas.convert("RGB").save(out, optimize=True)


def main():
    raw, out = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)
    r = lambda n: os.path.join(raw, n + ".png")
    o = lambda n: os.path.join(out, n)
    have = lambda *names: all(os.path.exists(r(n)) for n in names)

    jobs = [
        ("01_hosts", "All your servers, one tap away", "Keys, passwords and jump hosts, encrypted on your phone. Zero data collected.", None),
        ("03_htop", "A real terminal", "htop, vim and tmux in full colour. Swipe with two fingers to switch tabs.", "swipe_tabs"),
        ("06_keyboard_shortcuts", "The keys your keyboard forgot", "Esc, Tab, Ctrl, arrows and your pinned commands, right above the keyboard.", None),
        ("05_tabs_autocomplete", "Autocomplete from your history", "Suggestions as you type. Two-finger swipe up or down for shell history.", "swipe_history"),
        ("12_widgets_home", "Your servers on the home screen", "A live server monitor and one-tap commands, right in widgets.", None),
        ("04_vim", "Gestures made for the terminal", "Two-finger tap for Esc, double tap for Tab, pinch to zoom.", "two_finger_tap"),
    ]
    n = 1
    for name, title, sub, overlay in jobs:
        if have(name):
            portrait(r(name), title, sub, overlay, o(f"phone_{n:02d}_{name[3:]}.png"))
            n += 1
    if have("09_light_theme", "10_settings_themes", "03_htop"):
        trio([r("10_settings_themes"), r("03_htop"), r("09_light_theme")], "Light or dark, your call", "Six hand-tuned themes for the app and the terminal.", o(f"phone_{n:02d}_themes.png"))
        n += 1
    if have("08_split_landscape"):
        landscape(r("08_split_landscape"), "Split screen on big screens", "Two sessions side by side on tablets, foldables and in landscape.", o(f"phone_{n:02d}_split_landscape.png"))
    icon(o("icon_512.png"))
    if have("03_htop"):
        feature_graphic(r("03_htop"), o("feature_graphic_1024x500.png"))


if __name__ == "__main__":
    main()
