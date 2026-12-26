#!/usr/bin/env python3
"""Cuts the template images out of Ayo's AFK Journey screenshots.

Usage:
    python3 tools/make_templates.py <folder with the screenshots> [--check] [--out <folder>]

The tool finds things by colour, not by hand-typed boxes:
  * tier labels  = light blue rounded pills in the left chat list
  * Join button  = orange rounded rectangle in the list (the top "Filter Opened" banner is ignored: too wide)
  * Ready button = bright green rounded rectangle in the party lobby screenshot

Frames are resized to 2048 px wide first, which is the "reference" size the app assumes (Config.REF_WIDTH).

Files expected (any name that contains the key is fine):
    1_stack...  top: B Bounty, C Bounty       bottom: C Bounty, A Bounty
    2_stack...  top: D Bounty                 bottom: S Bounty
    3_stack...  top: SS Bounty                bottom: S+ Bounty
    4_stack...  top: A Bounty, SS+ Bounty     bottom: A+ Bounty
    5_bounties  A Revenge Bounty, S Revenge Bounty
    6_party...  the party lobby with the Ready button

Needs: pillow, numpy, opencv-python-headless
"""
import argparse
import os
import sys

import cv2
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_OUT = os.path.join(HERE, "..", "app", "src", "main", "assets", "templates")

REF_W = 2048

# Which tiers are on each screenshot frame, in top-to-bottom order.
# key: part of the file name -> {frame index: [tier ids]}
EXPECTED = {
    "1_stack": {0: ["b", "c"], 1: ["c", "a"]},
    "2_stack": {0: ["d"], 1: ["s"]},
    "3_stack": {0: ["ss"], 1: ["s_plus"]},
    "4_stack": {0: ["a", "ss_plus"], 1: ["a_plus"]},
    "5_bounties": {0: ["a_revenge", "s_revenge"]},
}


def load_frames(path):
    img = Image.open(path).convert("RGB")
    w, h = img.size
    if w != REF_W:
        img = img.resize((REF_W, round(h * REF_W / w)), Image.LANCZOS)
    w, h = img.size
    if h > w * 1.15:
        # two screenshots stacked in one file
        half = h // 2
        return [img.crop((0, 0, w, half)), img.crop((0, half, w, h))]
    return [img]


def components(mask, min_area):
    """Bounding boxes (x, y, w, h) of blobs in a boolean mask."""
    m = (mask.astype(np.uint8)) * 255
    count, labels, stats, _ = cv2.connectedComponentsWithStats(m, 8)
    boxes = []
    for i in range(1, count):
        x, y, w, h, area = stats[i]
        if area >= min_area:
            boxes.append((int(x), int(y), int(w), int(h)))
    return boxes


def detect_pills(frame):
    """Light blue tier label pills in the left half."""
    a = np.asarray(frame).astype(np.int16)
    r, g, b = a[:, :, 0], a[:, :, 1], a[:, :, 2]
    mask = (r > 150) & (r < 215) & (g > 175) & (g < 238) & (b > 195) & (b < 252) & (b > r + 12)
    h, w = mask.shape
    mask[:, int(w * 0.52):] = False
    mask[: int(h * 0.05), :] = False
    out = []
    for (x, y, bw, bh) in components(mask, (w * 0.02) * (h * 0.02)):
        if bh < h * 0.03 or bh > h * 0.14:
            continue
        if bw < w * 0.12 or bw > w * 0.30:
            continue
        if bw / bh < 2.2:
            continue
        out.append((x, y, bw, bh))
    out.sort(key=lambda box: box[1])
    return out


def detect_join(frame):
    """The orange Join button: the biggest orange blob that is not the filter banner."""
    a = np.asarray(frame).astype(np.int16)
    r, g, b = a[:, :, 0], a[:, :, 1], a[:, :, 2]
    mask = (r > 205) & (g > 125) & (g < 205) & (b < 115)
    h, w = mask.shape
    mask[:, int(w * 0.55):] = False
    best = None
    for (x, y, bw, bh) in components(mask, (w * 0.02) * (h * 0.01)):
        if bw > w * 0.20 or bh > h * 0.10 or bh < h * 0.02:
            continue
        if bw / bh < 2.5 or bw / bh > 8:
            continue
        if best is None or bw * bh > best[2] * best[3]:
            best = (x, y, bw, bh)
    return best


def detect_ready(frame):
    """The bright green Ready button."""
    a = np.asarray(frame).astype(np.int16)
    r, g, b = a[:, :, 0], a[:, :, 1], a[:, :, 2]
    mask = (g > 185) & (r > 105) & (r < 215) & (b < 120)
    best = None
    for (x, y, bw, bh) in components(mask, 500):
        if bw < 60 or bh < 25 or bw / bh < 2.0:
            continue
        if best is None or bw * bh > best[2] * best[3]:
            best = (x, y, bw, bh)
    return best


def crop(frame, box, pad=3):
    x, y, w, h = box
    fw, fh = frame.size
    return frame.crop((max(0, x - pad), max(0, y - pad), min(fw, x + w + pad), min(fh, y + h + pad)))


def save(img, out_dir, name):
    os.makedirs(out_dir, exist_ok=True)
    path = os.path.join(out_dir, name)
    img.save(path)
    print("  wrote %-24s %dx%d" % (name, img.size[0], img.size[1]))
    return path


def find_file(folder, key):
    for name in sorted(os.listdir(folder)):
        if key in name and name.lower().endswith((".png", ".jpg", ".jpeg", ".webp")):
            return os.path.join(folder, name)
    return None


def make(folder, out_dir):
    for key, frames_expected in EXPECTED.items():
        path = find_file(folder, key)
        if not path:
            print("!! no file with '%s' in its name, skipped" % key)
            continue
        print(os.path.basename(path))
        frames = load_frames(path)
        for index, tiers in frames_expected.items():
            if index >= len(frames):
                print("  frame %d is missing" % index)
                continue
            frame = frames[index]
            pills = detect_pills(frame)
            # a card cut off at the top of the frame gives no usable label: keep the last ones
            if len(pills) > len(tiers):
                pills = pills[-len(tiers):]
            if len(pills) < len(tiers):
                print("  frame %d: found %d pills, expected %d. Crop by hand if this is wrong."
                      % (index, len(pills), len(tiers)))
            for tier, box in zip(tiers, pills):
                save(crop(frame, box), out_dir, "tier_%s.png" % tier)
            join = detect_join(frame)
            if join:
                save(crop(frame, join), out_dir, "btn_join.png")

    path = find_file(folder, "6_party")
    if path:
        print(os.path.basename(path))
        frame = load_frames(path)[0]
        ready = detect_ready(frame)
        if ready:
            save(crop(frame, ready, 4), out_dir, "btn_ready.png")
        else:
            print("  Ready button not found by colour")
    else:
        print("!! no party lobby screenshot, btn_ready.png unchanged")


def check(folder, out_dir):
    """Score every template against every screenshot frame, to pick thresholds."""
    print("\nBest match score of each template on each frame (1.00 = perfect):")
    frames = []
    for name in sorted(os.listdir(folder)):
        if not name.lower().endswith((".png", ".jpg", ".jpeg", ".webp")):
            continue
        for i, frame in enumerate(load_frames(os.path.join(folder, name))):
            gray = cv2.cvtColor(np.asarray(frame), cv2.COLOR_RGB2GRAY)
            frames.append(("%s#%d" % (name[:22], i), gray))
    for file in sorted(os.listdir(out_dir)):
        if not file.endswith(".png"):
            continue
        tpl = cv2.imread(os.path.join(out_dir, file), cv2.IMREAD_GRAYSCALE)
        if tpl is None:
            continue
        row = []
        for name, gray in frames:
            if gray.shape[0] < tpl.shape[0] or gray.shape[1] < tpl.shape[1]:
                continue
            res = cv2.matchTemplate(gray, tpl, cv2.TM_CCOEFF_NORMED)
            row.append("%s %.2f" % (name, float(res.max())))
        print("%-22s %s" % (file, " | ".join(row)))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("folder", help="folder with Ayo's screenshots")
    ap.add_argument("--out", default=DEFAULT_OUT, help="where to write the template PNGs")
    ap.add_argument("--check", action="store_true", help="also print match scores of the templates")
    args = ap.parse_args()
    make(args.folder, args.out)
    if args.check:
        check(args.folder, args.out)
    print("\nDone. Rebuild the APK to use the new images.")


if __name__ == "__main__":
    sys.exit(main())
