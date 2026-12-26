# Bounty Join

A small Android helper for **AFK Journey** (`com.pandadagames.ninja.global`). It watches the chat tab
**Team Recruitment** and taps **Join** on the bounty tiers you tick, then taps **Ready** in the party lobby.
The fight plays itself; the app does not touch it.

Standalone app. No other project's code and no other game's logic is in here.

- Package: `com.itus.bountyjoin`
- Android 8.0 or newer (`minSdk 26`), built for landscape play
- Kotlin, OpenCV template matching, MediaProjection screen capture, accessibility taps, floating panel

## Build

**Android Studio** (easiest): open this folder, let it sync, then *Build > Build App Bundle(s) / APK(s) > Build APK(s)*.
The APK lands in `app/build/outputs/apk/debug/app-debug.apk`.

**Command line** (needs JDK 17, Gradle 8.9 and an Android SDK with platform 34):

```
gradle wrapper --gradle-version 8.9   # once, adds the gradlew scripts to the repo
./gradlew assembleDebug              # debug APK
./gradlew assembleRelease            # release APK, signed with the debug key
```

OpenCV 4.10 comes from Maven Central by itself. There is no CI workflow in this repo on purpose: you build the
APK yourself.

## Use

1. Install the APK and open **Bounty Join**.
2. Allow **display over other apps** (the floating panel).
3. Turn on **Bounty Join** in *Settings > Accessibility*. Android 13+: if the switch is greyed out, open
   *App info > ⋮ > Allow restricted settings* first.
4. Tick the bounties you want on the home screen (or later in the floating panel).
5. Press **Start scanning**, allow screen capture, then bring AFK Journey to the front.
6. In the game open **Chat > Team Recruitment** so the bounty list is scrolling, and keep the phone in landscape.
7. Press **Start** in the floating panel. The status line shows what it last saw and what it tapped.
   **Stop** ends it, **–** shrinks the panel to a small bubble, **✕** closes it.

What it does while running:

- looks at the screen about 5 times a second;
- reads the tier label of each card in the list and keeps only the ticked tiers;
- taps the **Join** of that same card (the Join button is looked up inside the card, not at a fixed screen spot);
- when the party lobby appears it taps **Ready** once (again if the lobby is still there 2.5 s later), then waits;
- when the lobby closes (fight starts) it goes back to watching the list and never taps during the fight;
- keeps a 4 s cooldown per card and blocks a card for good after two taps, so it does not spam.

## Permissions, in plain words

| Permission | Why |
| --- | --- |
| Screen capture (MediaProjection) | to read the bounty labels and the Ready button. Android asks every time you press Start. Frames stay in memory on the phone. |
| Accessibility service | only to send taps. It reads no text and no screen content. |
| Display over other apps | the floating panel with the tier list and Start/Stop. |

## Where the template images live

`app/src/main/assets/templates/`

| File | What |
| --- | --- |
| `tier_d.png`, `tier_c.png`, `tier_b.png`, `tier_a.png`, `tier_a_plus.png`, `tier_s.png`, `tier_s_plus.png`, `tier_ss.png`, `tier_ss_plus.png` | one tier label pill each |
| `tier_a_revenge.png`, `tier_s_revenge.png` | the two-line Revenge pills |
| `btn_join.png` | orange Join button |
| `btn_ready.png` | green Ready button |
| `README.md` | notes for these files |

**SS+ Revenge Bounty has no image yet.** There is no `tier_ss_plus_revenge.png`, so that tier is shown in the app
as *waiting for an image* and is never detected. The code already knows the tier (`Tiers.all`), so dropping the
image in that folder turns it on with no code change.

### Provisional images - please re-crop

The 13 images in that folder are currently **renders**, not crops: the screenshot files were not available in the
build environment. They were drawn by `tools/render_placeholders.py` in the game's colours and sizes, which is
enough to install the app and see it work, but a real crop scores much better.

To replace them with real crops, put the screenshots in a folder and run:

```
pip install pillow numpy opencv-python-headless
python3 tools/make_templates.py path/to/screenshots --check
```

The tool finds the light blue label pills, the orange Join button and the green Ready button by colour, cuts them
out, writes them into `app/src/main/assets/templates/`, and prints the match score of every template on every
screenshot frame (use `--check`). Rebuild afterwards.

### Why images are 2048 px wide and captures are 1024 px

The screenshots are 2048 px wide, so the images carry that size. Phone screens differ, so nothing in the app is in
raw screen pixels:

1. each captured frame is scaled to a **fixed 2048 px width** for reading labels, and to **1024 px width** for
   quick searching (`Config.REF_WIDTH` and `Config.MATCH_WIDTH`);
2. template images are shrunk by the same factor (`Config.MATCH_SCALE` = 0.5) before matching, so they are the same
   size as the frame content;
3. match points are mapped back to real screen pixels with the same scale, so taps land in the right place on any
   phone, and on any screen density, without new images.

## Tuning

All numbers are in `app/src/main/java/com/itus/bountyjoin/Config.kt`. The important ones:

| Setting | What it does |
| --- | --- |
| `LABEL_SCORE`, `LABEL_MARGIN` | how sure the app must be about a tier, and how far the best tier must lead the second best |
| `CANDIDATE_SCORE` | the low bar used only to find places that might hold a label |
| `JOIN_SCORE`, `READY_SCORE` | how sure the app must be about the Join and Ready buttons |
| `LIST_X0..LIST_Y1` | where the Team Recruitment list is, as fractions of the screen |
| `CYCLE_MS` | time between two looks at the screen (200 ms) |
| `TAP_COOLDOWN_MS` | how long a card is left alone after a Join tap |

The status line always shows the score it got, for example `Tapped Join on SS+ Bounty (0.94)` or
`Saw S Bounty (0.81)`. If it sees a wrong tier, raise `LABEL_SCORE` or `LABEL_MARGIN`; if it misses cards, lower
them a little.

Every tier label looks almost like every other one ("D Bounty", "S Bounty", "SS Bounty"), so the app does not
trust a single score: it finds label pills first, then matches **all** tier images around that pill and takes the
winner. That is why the tier in the status line is right even when two tiers look alike.

## Notes and limits

- The app only works while the phone shows the game in landscape with the Team Recruitment list open.
- If the game changes its chat layout, the list area (`LIST_*` in `Config.kt`) and the images may need updating.
- Bounties fill up fast; joining is a race, and a slow phone may still lose some.
- Unofficial helper, made for fun between friends. Automating the game may break its rules, so use it at your own
  risk. AFK Journey and all its art belong to its publisher; this repo only contains small images needed to find
  the buttons, plus images drawn by `tools/render_placeholders.py`.
