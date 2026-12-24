# Twinport ZeroRanger

Twinport ZeroRanger plays **ZeroRanger** (System Erasure) on Android from **your own copy** of the game. It runs the game with the open-source [Butterscotch](https://github.com/ButterscotchRunner/Butterscotch) GameMaker runner, with native gamepad support, and shows a touch-only companion screen (the game's HUD values, weapon icons and ship) on dual-screen handhelds such as the Retroid Pocket Duo. The companion turns with the game's own screen rotation. It is part of the Twinport series of Android ports.

The app contains no game data. The game comes from your own Steam install and never leaves your device. The app has no network access, ads, billing, analytics or updater, and its only permission is `REORDER_TASKS` (it keeps its game window in front of the handheld's launcher).

*ZeroRanger is a game by System Erasure. This project is not affiliated with or endorsed by System Erasure or Butterscotch. Please buy the game.*

## Install

[![Add Twinport ZeroRanger to Obtainium](docs/badge_obtainium.png)](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522io.github.twinportgames.zeroranger%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Ftwinportgames%252Ftwinport-zeroranger%2522%252C%2522author%2522%253A%2522twinportgames%2522%252C%2522name%2522%253A%2522Twinport%2520ZeroRanger%2522%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522%255Etwinport%255C%255C%255C%255C-zeroranger-%255B0-9%255D%255B0-9.%255D%252A%255C%255C%255C%255C.apk%2524%255C%2522%257D%2522%257D)

Or download `twinport-zeroranger-0.1.0.apk` from the [releases page](https://github.com/twinportgames/twinport-zeroranger/releases) and install it. Releases are signed with one Twinport key, so each one installs over the last and keeps your saves. There is no in-app updater yet: use Obtainium, or install the new APK over the old one.

Requirements: an arm64 Android device, Android 11 or newer. Tested on the Retroid Pocket Duo.

## You need your own Steam copy

The app contains no game data. You need your own copy of ZeroRanger on Steam: Steam app 809020, the Windows build (`data.win` MD5 `35b81746574fc70dfc6cc1b5665cfd67`).

1. Get the game's folder from your PC (the one that holds `data.win`) onto the device, as a folder or a zip. Put it somewhere the Android file picker can open, such as `Download` or a new folder on the SD card.
2. Open the app and tap **IMPORT FOLDER** (pick the folder that contains `data.win`) or **IMPORT ZIP**.
3. The app copies `data.win`, `options.ini` and the loose `.ogg` music next to them (about 137 MB). Windows programs and the `steamapps` folder are never copied.
4. Every file is hashed while it is read and again from disk; if anything is wrong the import stops. **VERIFY FILES** in the launcher re-checks later.
5. Tap **PLAY**.

About 140 MB of free space is needed for the game data (it goes to the SD card when there is one). Saves, settings and notes live in the app's private storage: **EXPORT SAVES** in the launcher writes them to a zip, **IMPORT SAVES** restores one.

## Playing

- **Controller:** passed to the game as a real gamepad through Butterscotch's `GamepadRouter`, so ZeroRanger shows its own controller prompts (ADR 0014). No key translation. In the launcher the D-pad moves, A chooses and B goes back; touch works too.
- **Android Back button:** opens the app menu (Resume, Settings, Save export, To launcher). Controller buttons, Select included, always go to the game (ADR 0015).
- **Settings:** an optional FPS counter. There is no rotation setting: the controls and the companion follow the game's own screen rotation.
- **Single screen:** everything works with one display; the companion becomes a drawer over the game.
- ZeroRanger is a vertical shooter drawn 320x480; on a landscape screen it is shown pillarboxed.
- **Stale controls file.** ZeroRanger keeps its controls in `SAVEDATA/SETUP2-2.zr`. A runner without `event_perform_object` makes the game write `undefined` for every key (dead controls). Before every launch the app deletes that file if it contains an `undefined` entry, so a save import or a copied Windows folder cannot give you dead controls.

## Companion screen

On a dual-screen handheld the second display shows a touch-only companion in the game's native style, drawn from the game's own sprites read from your `data.win` at run time (nothing is stored). It shows nothing the game itself would not show, with one recorded exception: ZeroRanger's HUD values are duplicated here, the game's own HUD stays untouched (ADR 0012, ZeroRanger only).

- **HUD copy:** `LIVES`, `BOMBS` (dream stages), `MULTIPLIER` (only while the game's own HUD shows it; it leaves for bosses) and `TIME` (the boss time, or the wave clock of White Vanilla, whenever the top screen shows one), the owned weapons' icons, the stage's collectible slots and your chosen ship. It is blank at the title, in menus and in cutscenes.
- **Song title:** the track's title stays under the HUD for as long as the track plays. It is the text of the game's own BGM popup, kept after the popup closes (`????` for a track the game still hides), and it follows the game's BGM display option and music volume: when the game would not name the track, the companion does not either.
- **Flashes:** while the game draws one on the top screen, the companion draws it too, in the game's own art: the mini-boss `ALERT` band with its two lines, the boss `WARNING` (columns, then the band with the boss title), and the two lines typed after a mini-boss. `LIVES` and `TIME` stay; the multiplier leaves under the `ALERT` as it does in the game.
- **Boss bar:** in a boss fight the game's boss bar is drawn under the top row, built as the game builds it (two halves that drain towards the centre through three colours). While the game hides its multiplier, the ship, weapons and collectibles sit in the middle of the emblem.
- **Paused:** while the game is paused (its own pause menu, or this app's Back menu) the HUD is drawn at half brightness under the game's own word `PAUSE` in its pause-title letters. The pause menu itself is not copied. The companion has no touch targets at any time.
- **It turns with the game.** The companion follows the game's own screen rotation (`global.tate_angle`: 0, 90, 180 or 270), read live, with no setting.
- **Launcher:** the second display shows the logo, the file status and a toy ship you can flick.

## TATE controls

Held sideways (the game's own screen rotation set to 90 or 270), the D-pad and both sticks turn with the picture, and the stick pushed further drives the game. Upside down (180) both axes are inverted. Face buttons, shoulders, triggers, Start and Select are never remapped: set them in the game's own menu. The rotation is applied in the app's input layer (`RotatingGamepadSink`, with the maths in `core/ControlRotation.kt`).

## Building

Needs JDK 17, the Android SDK (platform 36, build-tools 36.0.0, CMake 3.22.1, **NDK 27.2.12479018**) and git.

```
scripts/fetch-butterscotch.sh   # clones Butterscotch at the commit named in NOTICE and applies patches/butterscotch/*.patch into third_party/
scripts/build.sh                # ./gradlew test assembleDebug, through a space-free symlink
```

`scripts/build.sh` expects `$TWINPORT_TOOLCHAINS` (a folder holding `jdk17/` and `android-sdk-v1/`). The APK is `app/build/outputs/apk/debug/app-debug.apk`. A debuggable build accepts `adb shell am start -n io.github.twinportgames.zeroranger/.LauncherActivity --es import_dir <folder>` and `--ez autoplay true`; `scripts/push-staging.sh` pushes a file with per-chunk MD5 checks.

## Runner note

The runner's bitwise operators work on 64-bit integers as GameMaker's do (patch 0020, a native test in `tests/native/run_bitwise_test.sh` inside the Butterscotch checkout), and a failed requirement logs the game code that was running (patch 0021). Behaviour that depends on random numbers may change slightly: it now matches the PC game.

## Licences in the app

The app is licensed under the **GNU Affero General Public License, version 3** (see `LICENSE`), because Butterscotch is. The complete corresponding source is this repository plus the Butterscotch commit named in `NOTICE`; `scripts/fetch-butterscotch.sh` fetches it and applies `patches/butterscotch/`. The licence texts of the third-party code inside the app are shown in the launcher under **LICENSES** and are in `app/src/main/assets/licenses.txt`.

## AI disclosure

This project's code, documentation and companion designs were written largely with AI coding assistants (Anthropic's Claude), directed, tested on real hardware and approved by a human maintainer. No game assets are included or generated; game content is read from your own copy at run time.

## Credits

- **ZeroRanger** by System Erasure (not included).
- **Butterscotch** by the Butterscotch authors, the GameMaker runner this app is built on (AGPL-3.0). Our patches to it are in `patches/butterscotch/`.
- The "Get it on Obtainium" badge (`docs/badge_obtainium.png`) is from [Obtainium](https://github.com/ImranR98/Obtainium) by ImranR98 and contributors, GPL-3.0, unmodified. This project is not affiliated with Obtainium.
- Twinport: the app, the launcher, the import and save tools, the companion screen and the pixel font (original work).
