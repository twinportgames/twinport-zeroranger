# Twinport ZeroRanger

An Android app that plays **ZeroRanger** (System Erasure) from **your own copy** of the game, using the [Butterscotch](https://github.com/ButterscotchRunner/Butterscotch) GameMaker runner. Part of the Twinport series of Android ports. It runs on handhelds with a controller and, on dual-screen devices such as the Retroid Pocket Duo, shows a companion screen on the second display. Structure and import code come from `twinport-voidstranger`.

- Package `io.github.twinportgames.zeroranger`, arm64 only, Android 11 or newer (minSdk 30).
- Licence: **AGPL-3.0** (see `LICENSE` and `NOTICE`). Butterscotch is AGPL-3.0, so this app is too; the full source of every build is this repository plus the patch series in `patches/butterscotch/`.
- **No game data is included or published.** You import the game from your own Steam install. No network permission, ads, billing, analytics or updater.

## First run: importing your game

1. Get the Windows Steam install of ZeroRanger onto the device (the folder, or a zip of it).
2. In the app tap **IMPORT FOLDER** (the folder that contains `data.win`) or **IMPORT ZIP**.
3. Needed: `data.win` and `options.ini`. Every other file next to `data.win` is copied too, which brings the loose `.ogg` music the game streams (about 137 MB in all). Windows programs (`.exe`, `.dll`) and every subfolder (`steamapps`, **`SAVEDATA`**) are skipped, so your Windows settings and saves never come along.
4. Every file is hashed while it is read, then read back from disk and hashed again; a mismatch stops the import (`COPY CORRUPT`). **VERIFY FILES** re-checks all MD5s later.
5. The data goes to the SD card's app folder when there is one, else internal storage. Saves, logs and settings stay internal.

Saves live in the app's private storage. **EXPORT SAVES** / **IMPORT SAVES** (launcher) and **SAVE EXPORT** (in-game menu) move them as one zip (ADR 0006).

**Stale controls file.** ZeroRanger keeps its controls in `SAVEDATA/SETUP2-2.zr`. A runner without `event_perform_object` makes the game write `undefined` for every key (dead controls; see `spikes/zr1-zeroranger-input` in the core repo). Before every launch the app deletes that file if it contains an `undefined` entry, so a save import or a copied Windows folder cannot revive the bug (`StaleSettings`, tested).

## Playing

- **Controller:** fed to the game as a real gamepad through Butterscotch's `GamepadRouter` (ADR 0014). No key translation.
- **Back button** (Android Back only) opens the in-app menu: Resume, Settings, Save export, Quit to launcher. Controller buttons, Select included, always go to the game (ADR 0015).
- **Settings** (launcher and in-game menu): *Touch controls* Auto/On/Off (the touch PAUSE button), *FPS counter*. There is no rotation setting: the controller mapping and the companion screen both follow the game's own screen rotation.
- **Single screen:** everything works with one display. The companion is a drawer opened with the CONTROLS tab at the top right.
- ZeroRanger is a vertical shooter drawn 320x480; on a landscape screen it is shown pillarboxed.

## Companion screen (v0.1)

A `Presentation` on display 2 (`FLAG_NOT_FOCUSABLE`, touch only, ADR 0015) in the game's native style (ADR 0012 native-style amendment): one 320x240 canvas (240x320 when turned) shown at a whole-number scale, drawn from the game's own sprites (its two fonts, menu emblem, HUD sprites, text-frame corners, weapon and ship icons) read at run time from the user's own `data.win` through patch 0018 and never stored. Mockups: `work/nm1/mockups/zeroranger_*_native.png` in the core repo.

- **Turns with the game:** on the companion display the whole screen is turned to match the game's own screen rotation (`tate_angle`, 0, 90, 180 or 270, read live). At 90 and 270 it is laid out on a portrait canvas with PAUSE and FPS stacked; at 180 it is upside down. It also has no touch targets: PAUSE stays with the game's own controls, and the FPS counter (a launcher or in-game-menu setting) is drawn small at the bottom centre when on. The single-screen drawer stays upright.
- **HUD copy** (below the title): the values ZeroRanger's own HUD draws, duplicated, in `LIVES`, `BOMBS` (dream stages), `MULTIPLIER` and `TIME` lines, with the owned weapons' icons. Hidden whenever no `controller_hud` instance exists (title, menus, cutscenes). The accent colour follows the game's `global.fb_fire`. See "HUD copy" for what is read.
- **Weapon icons** (see "Weapon icons") and the **chosen ship** (`global.player_ship[0]`, frame `player_ship - 1` of `spr_player_icons`, the icon the game's own HUD draws), shown only while the HUD exists.
- **Launcher and first run** use the same approach on the game's 240x320 portrait picture at 3x; the second display shows the logo and the file status. Before any game data exists the screens use only Twinport's own pixels and `ZrOwnFont`, an original font drawn for this project. D-pad and A choose in the launcher, touch works too.

### HUD copy

The user decided to **duplicate** the HUD on the companion screen, leaving the game's own HUD untouched (`docs/candidates.md` in the core repo, "Companion HUD (user, 2026-12-19)"). This is a recorded exception to the ADR 0012 amendment 3 ("move, don't duplicate", `docs/adr/0012-companion-style-and-spoiler-rules.md`): **ZeroRanger is the recorded exception**. Nothing in the game's drawing is patched; the values are read from the running game through the host queries of patches 0007, 0011 and 0013, about every 160 ms:

| Line | Source | Shown when |
|---|---|---|
| `LIVES n` | `global.player_lives[0]`; 2 in dream stages (`global.dreaming > 0`) | `controller_hud` exists and `global.entry_one == 1`; a negative count only if `global.determination == 1` (as the HUD) |
| `BOMBS n` | `controller_dream.bombs[0]` (host query `peekObjectArrayReal`, patch 0013) | dream stages only (`global.dreaming > 0`), as the HUD draws them, with `global.entry_one == 1` |
| `MULTIPLIER x1.0` | `global.multiplier_one` + 10, in tenths (+ 1, whole number, in dream stages) | `controller_hud` exists |
| `TIME m:ss.cc` | `global.timer_wave` (s), `global.timer_wave_frames` (the HUD's own formula) | `controller_hud` exists and `global.timer_wave_goal > 0` |

Score is not drawn by this HUD, so it is not read. Bombs are drawn by the game only in dream stages, from `controller_dream.bombs[0]` (an earlier build read `controller_hud.bombs` by mistake). The formatting is unit tested (`ZrHudTest`). Not yet checked in a stage: that the numbers match the on-screen HUD (user test step 10).

### Weapon icons

A row of the icons of the weapons player one owns, in the game's order, under the HUD lines. User decision: the **pickup icons**.

- **Ownership** follows the game's own `has_weapon` script: `global.gunb_one` is 1 or 2 for weapons 0 and 1, `gunc_one` for 2 and 3, `gund_one` for 4 and 5, and 0 for none (`ZrWeapons.owned`, tested). Nothing is listed while `global.dreaming > 0` (the game's rule), outside a stage, or without player one. No empty slots, no counts, no names.
- **Icon:** the pickup orb draws sprite 58 (`spr_powerups`, 16x17), frame `powerid * 2 + side`; weapon ids equal `powerid` (`powerup_balls_Step_0` sets `gunb/c/d_one` from `powerid` 0 to 5). The app uses frame `2 * weapon id`. Sprite numbers belong to the pinned build. Checked offline by drawing frames 0-11 from the game's own file: they are the six weapon glyphs (down arrow, spread, lock-on, charge, sword, drill) interleaved with a second glyph per pair.
- **Pixels from the user's own data:** the host query `copySpriteFrameRgba` (patch 0013) finds the frame's texture-page item, decodes the page's PNG on the CPU from the user's `data.win` (the renderer frees its copy after upload, and the GPU is never read back) and returns the frame's RGBA. The app turns it into a `Bitmap`, caches it in memory and draws it with nearest-neighbour at a whole-number scale. Nothing from the game is saved, committed or shipped.
- The icons keep the game's own colours; how they look next to the HUD lines is for the hands-on test (step 10).

### TATE controls

Naming describes the **device**. **ROTATE RIGHT** = you turned the handheld clockwise (right-hand controls along the bottom edge: left thumb on the right stick, right thumb on the face buttons). **ROTATE LEFT** = counter-clockwise.

| Physical (device frame) | Rotate right | Rotate left |
|---|---|---|
| stick / D-pad pushed device-left | game up | game down |
| device-up | game right | game left |
| device-right | game down | game up |
| device-down | game left | game right |
| face button south / east / west / north | acts as X / A / Y / B | acts as B / Y / A / X |

A fourth mode, **upside down** (both axes inverted, face buttons and D-pad by opposite position), is used when the game is set to 180.

- Both sticks are turned and the one pushed further drives the game's left stick (ZeroRanger reads only the left stick), so the right stick works as the movement stick when held sideways. The right stick is also passed on turned.
- Shoulders, triggers, Start and Select are not positional and are not changed.
- The rotation is applied in the app's input layer (`RotatingGamepadSink`, between `GamepadRouter` and the runner), with pure math in `core/ControlRotation.kt` (no Android or engine types, so core can absorb it). Changing the mode releases held buttons so none sticks.
- The face buttons assume Android's `BUTTON_A/B/X/Y` are the south/east/west/north buttons of the Duo. That is unconfirmed on this hardware (see test step 6).

### Following the game's screen rotation (always on)

The controller rotation and the companion's turn follow the game's own screen-orientation setting; there is no toggle and no manual mode.

- **Where the game stores it:** the global `global.tate_angle` (0, 90, 180 or 270; `change_orientation` cycles it, saved as `tate_angle` in the `[screen]` section of `SAVEDATA/SETUP2-2.zr`, loaded by `setup_open_ini` after the first-boot question). The app reads the live global each 10 frames through the new host query `peekGlobalReal` (patch 0011); no file parsing.
- **Mapping:** the game draws `application_surface` with `draw_surface_ext(..., tate_angle, ...)`, GameMaker angles turn counter-clockwise, so 90 means the picture is turned counter-clockwise and you hold the device **clockwise**: 90 = ROTATE RIGHT, 270 = ROTATE LEFT, 180 = upside down (controls inverted), 0 = OFF. The sign is derived from the code and not yet checked on hardware (test step 6).
- The game renders the rotation itself, so the main display is never rotated by the app.

## Game globals found (no companion use yet)

From the disassembly of the pinned build (`data.win` md5 `35b81746574fc70dfc6cc1b5665cfd67`), for a possible HUD copy:

- HUD object `controller_hud`, draws via `draw_hud_part(0 or 1)`: lives from `global.player_lives[0]` (shown as ship icons while `global.entry_one == 1`; dream stages force 2), the wave clock from `global.timer_wave` (seconds), `timer_wave_frames` and `time_bonus`, only while `global.timer_wave_goal > 0`, and the multiplier from `global.multiplier_one` through `draw_multiplier`. Score and best score are `global.score_one` and `global.hiscore_one`, but this HUD code does not draw them as text.
- Weapons: `global.gunb_one`, `gunc_one`, `gund_one` (values 1 or 2 per slot, `has_weapon(player, 0..5)`; the same for player two). They describe the **current loadout**, are ignored while `global.dreaming > 0`, and the game shows them as icons with **no name strings** anywhere in the HUD code.

## Building

Needs JDK 17, the Android SDK (platform 36, build-tools 36.0.0, CMake 3.22.1, **NDK 27.2.12479018**) and git.

```
scripts/fetch-butterscotch.sh   # clones Butterscotch at 9aa62ca and applies patches/butterscotch/*.patch into third_party/
scripts/build.sh                # ./gradlew test assembleDebug, through a space-free symlink
```

`scripts/build.sh` expects `$TWINPORT_TOOLCHAINS` (a folder holding `jdk17/` and `android-sdk-v1/`). The APK is `app/build/outputs/apk/debug/app-debug.apk`. Patches (`NOTICE`): V2 series 0001-0005, Void Stranger host queries 0006-0009, **0010** `event_perform_object` (ZeroRanger's controls need it), **0011** scalar host queries, **0012** `object_is_ancestor` bounds fix (found by a crash in play), **0013** object array element and sprite-frame pixels, **0014** Game End event on `game_end`, **0015** run a GML script by name (save on stop), **0016** `working_directory` is the save folder (ZeroRanger's saves otherwise went beside the game files).

A debuggable build accepts `adb shell am start -n io.github.twinportgames.zeroranger/.LauncherActivity --es import_dir <folder>` and `--ez autoplay true`; `scripts/push-staging.sh` pushes a file with per-chunk MD5 checks.

## Verified on the Retroid Pocket Duo (2026-12-19)

- Install, import of the user's own files (84 files, 137 MB, size and MD5 on the SD card), launch, rendering of the game on display 0, the companion on display 2 (screenshot above), the "following" state of the companion, quit and relaunch.
- The HUD block, the upside-down mode and the new probes were built and unit tested, not seen in a stage.
- The game boots to its own first-boot screen ("Do you wish to stay in full screen?"). The title needs a button press, which was not injected.
- 58 unit tests pass (`ControlRotationTest`, `RotatingGamepadSinkTest`, import and MD5, `StaleSettings`, settings).

**Not verified (needs hands):** controls with the rotation on, the face-button positions, "follow" against a changed game orientation, the title and play, and any HUD. A headless Mac run of the patched runner boots, passes the SE logo and reaches the name-entry screen without a fault, but could not get into a stage without a long scripted input.

## Steps for the user (nothing was injected; please do by hand)

The Duo's state was reset (fresh start, game files kept).

1. Open the app, tap PLAY. Answer the first-boot question (YES or NO), enter a name, reach the title. Check the title and menus: D-pad moves the cursor, A confirms, B backs out; the left stick untouched does nothing.
2. Start a stage. At rotation 0 the ship moves with the D-pad and left stick; the face buttons fire, bomb and focus as ZeroRanger's defaults say.
3. In the game's options, set the screen orientation (the game's own "rotate" entry in Screen) to turn the picture; hold the Duo sideways.
4. The companion on display 2 turns with the picture (90: portrait, stacked PAUSE and FPS; 180: upside down). The left thumb should move the ship with the right stick at 90; direction must match the picture. If it is mirrored, say so.
5. At 90, check the face buttons: the button now at the bottom should act as the game's A (the physical east button), the one on the right as B. Tell me if it differs.
6. Turn the game's orientation to 270, then 180, then 0: the companion and the controls follow each time. `adb logcat -s ZeroRanger` prints `game screen angle (global.tate_angle) = ...` whenever it changes.
7. Single screen (unplug or disable display 2): CONTROLS tab at the top right opens the same companion, upright.
8. Back menu > Save export, then launcher IMPORT SAVES. Quit to launcher, Play again.
9. HUD: in a stage the companion lists LIVES, MULTIPLIER and (while the wave clock runs) TIME; compare with the game's HUD and tell me any value that differs. At the title and in menus the block must be empty.
10. Weapon icons: collect weapon pickups in a stage; the icon of each owned weapon appears under the HUD lines (at most three, one per slot), none before you own one, none in dream stages. Tell me if an icon does not match the pickup you took.
11. Crash check: play several stages. Patch 0012 fixes the `object_is_ancestor` crash found in the first play session; tell me about any other crash.

## Test state backups

Test data written to the Duo during development was copied off with `run-as` and cleared (game files kept). Local only, not in the repo: `work/save-backups/io.github.twinportgames.zeroranger/<timestamp>/app-state.tar` in the core repo's working folder.

## Open questions

- **Weapon list:** not built. Ownership is `global.gunb/gunc/gund_one` (current loadout, see "Game globals found") but the HUD draws icons and no names exist; the options go to the user.
- The multiplier (`x1.0` outside dream stages) was checked against the game's HUD in stage 1; the dream-stage whole-number format comes from the disassembly and is unchecked.
- **Weapon icons:** the game's HUD itself draws none (only a ship icon, the form gauge, lives and, in dream stages, bombs); the icons shown are the pickup orb's, by the user's choice. How they sit next to the HUD lines is unchecked in a stage. The erasure pickup (`powerid` 255) is not one of the six `has_weapon` weapons and is not shown.

## Duo check (2026-12-22 fixes, not yet checked on the Duo)

- Duo check: the launcher toy ship leans toward its sideways movement (flick or drag left leans left, right leans right) and levels out once it stops.
- Duo check: the ZeroRanger logo on the companion card sits with equal space above and below in its box.
- Duo check: the companion's MULTIPLIER, LIVES, BOMBS and weapons follow the game within about a frame (before: up to ~0.5 s late); TIME updates about 10 times a second.
- Duo check: the chosen ship icon sits centred on its own row, with the weapon icons centred on the row below.
- Duo check: no orange artefact behind the first collected S (black backing under taken icons; cause not confirmed without a screenshot).
- Duo check: rotate the game to tate 90, 180 and 270: face buttons behave as unrotated at every angle; D-pad and stick still turn with the picture.
- Duo check: in a boss fight the companion hides TIME just as the top screen does (the game sets `global.timer_wave_active` to 0 there). TIME needs `timer_wave_goal` above 0, `controller_hud.multiplier_mode` not 2 or -2, and `timer_wave_active` equal to 1. Not mirrored: `global.difficulty`, which the disassembly of `controller_hud_Draw_0` tests as `difficulty < 0` (not `>= 0`).
- Duo check: the three focus modes (`adb shell settings get system screen_focus_lock` is 0 Auto, 1 locked top, 2 locked bottom; change it in the Retroid settings): in each, the pad drives the launcher menu and the game, also after a tap on the companion. Locked bottom: the companion window forwards the pad to the game, and the game does not pause. In tate 90, 180 and 270 the forwarded D-pad and stick still turn and the face buttons still pass through.
- Duo check: `adb shell dumpsys input | grep FocusedDisplayId` reads 0 after taps on the companion and on the lower screen's navigation bar (Auto and top-lock modes).
- Duo check: Home clears display 2 (no companion window left); coming back from Recents puts it back.
- Duo check: Play from the launcher shows no Cocoon flash on the lower screen between the launcher's companion and the game's.
- Duo check: the launcher's toy ship still answers touch on the companion after the window was rebuilt (Home and back, or Play and quit to the launcher).
- Duo check: random-dependent behaviour (the game's own random generator) still plays normally with the 64-bit bitwise operators; nothing crashes, and a failed requirement in `logs/latest.log` names the code entry, object and offset.

## Runner note

The runner's bitwise operators now work on 64-bit integers as GameMaker's do (patches 0020 and 0021, a native test in `tests/native/run_bitwise_test.sh` inside the Butterscotch checkout). Behaviour that depends on random numbers, or on any other bitwise arithmetic, may change slightly: it now matches the PC game.
