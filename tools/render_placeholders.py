#!/usr/bin/env python3
"""Draws the provisional template images that ship in app/src/main/assets/templates.

These are RENDERS, not crops: the screenshot files were not available when the app was made, so the
small images are drawn to the same size and colours as the game's tier labels, Join button and Ready
button. They are good enough to try the app, but real crops score better. Run
`python3 tools/make_templates.py <screenshot folder>` to replace them with real crops.

Geometry is in "reference pixels" (2048 px wide screenshots), like the app expects.
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "app", "src", "main", "assets", "templates")

# Level 1 colour and shape guesses taken from the screenshots.
PILL_FILL = (184, 210, 232)
PILL_TEXT = (32, 48, 72)
JOIN_FILL = (250, 178, 52)
JOIN_TEXT = (40, 30, 10)
READY_FILL = (170, 232, 50)
READY_TEXT = (255, 255, 255)

PILL_H = 46
LINE_H = 34
PAD_X = 13
RADIUS = 9

FONT_CANDIDATES = [
    os.path.join(HERE, "DejaVuSans-Bold.ttf"),
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
    "C:/Windows/Fonts/arialbd.ttf",
]


def font(size):
    for path in FONT_CANDIDATES:
        if os.path.exists(path):
            return ImageFont.truetype(path, size)
    raise SystemExit("No bold font found. Put DejaVuSans-Bold.ttf next to this script.")


# tier id -> label lines (the game writes "A Revenge Bounty" on two lines)
TIERS = [
    ("d", ["D Bounty"]),
    ("c", ["C Bounty"]),
    ("b", ["B Bounty"]),
    ("a", ["A Bounty"]),
    ("a_plus", ["A+ Bounty"]),
    ("s", ["S Bounty"]),
    ("s_plus", ["S+ Bounty"]),
    ("ss", ["SS Bounty"]),
    ("ss_plus", ["SS+ Bounty"]),
    ("a_revenge", ["A Revenge", "Bounty"]),
    ("s_revenge", ["S Revenge", "Bounty"]),
]


def draw_pill(lines):
    f = font(LINE_H - 6 if len(lines) == 1 else 24)
    probe = ImageDraw.Draw(Image.new("RGB", (1, 1)))
    widths = [probe.textbbox((0, 0), line, font=f)[2] for line in lines]
    text_w = max(widths)
    height = PILL_H if len(lines) == 1 else PILL_H + 26
    width = text_w + PAD_X * 2
    img = Image.new("RGB", (width, height), (255, 255, 255))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([0, 0, width - 1, height - 1], radius=RADIUS, fill=PILL_FILL)
    if len(lines) == 1:
        d.text(((width - widths[0]) / 2, height / 2), lines[0], font=f, fill=PILL_TEXT, anchor="lm")
    else:
        for i, line in enumerate(lines):
            d.text((PAD_X, height / 2 + (i - 0.5) * 26), line, font=f, fill=PILL_TEXT, anchor="lm")
    return img


def draw_button(text, fill, text_color, width, height, size):
    f = font(size)
    img = Image.new("RGB", (width, height), (255, 255, 255))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([0, 0, width - 1, height - 1], radius=RADIUS + 3, fill=fill)
    d.text((width / 2, height / 2), text, font=f, fill=text_color, anchor="mm")
    return img


def main():
    os.makedirs(OUT, exist_ok=True)
    for tier_id, lines in TIERS:
        path = os.path.join(OUT, "tier_%s.png" % tier_id)
        draw_pill(lines).save(path)
        print("wrote", path)

    draw_button("Join", JOIN_FILL, JOIN_TEXT, 246, 52, 26).save(os.path.join(OUT, "btn_join.png"))
    print("wrote btn_join.png")
    draw_button("Ready", READY_FILL, READY_TEXT, 300, 72, 36).save(os.path.join(OUT, "btn_ready.png"))
    print("wrote btn_ready.png")
    print("SS+ Revenge has no image yet, so none is written for it.")


if __name__ == "__main__":
    sys.exit(main())
