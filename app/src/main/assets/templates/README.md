# Template images

Small pictures the app matches on the game screen. OpenCV template matching, grayscale.

| File | What it is |
| --- | --- |
| `tier_d.png` ... `tier_ss_plus.png` | the full tier label pill of each bounty tier, cut from the screenshots |
| `tier_a_revenge.png`, `tier_s_revenge.png` | the two-line Revenge label pills |
| `btn_join.png` | the orange Join button |
| `btn_ready.png` | the green Ready button in the party lobby |

## Sizes

All images are cut from screenshots that are **2048 px wide**. The app shrinks the captured screen to
**1024 px wide** and shrinks every image here by **0.5** before matching, so the sizes line up on any phone
(see `Config.MATCH_SCALE`). Tap points are mapped back to real screen pixels with the same factor.

## How these were made

`tools/render_placeholders.py` drew the 13 files above as **provisional renders** in the colours and sizes of
the game's labels, because the screenshot files were not in the build environment. They are enough to install
and try the app, but a real crop scores much better on a real phone.

To replace them with real crops, put the screenshots in a folder and run:

```
python3 tools/make_templates.py path/to/screenshots
```

The tool finds the light blue label pills and the orange / green buttons by colour, cuts them out and writes
them over the files in this folder. Then rebuild the APK.

## SS+ Revenge

There is no screenshot of **SS+ Revenge Bounty** yet, so there is no `tier_ss_plus_revenge.png` and the app never
detects that tier. The tier is still listed in the app, marked *waiting for an image*. To turn it on later:

1. Take a screenshot of the list with an SS+ Revenge card, add it to `tools/make_templates.py` (see `EXPECTED`).
2. Run the tool, or crop the pill by hand to `tier_ss_plus_revenge.png`.
3. Rebuild. The app picks it up with no code change, and the checkbox becomes active.
