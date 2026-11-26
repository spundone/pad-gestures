# Pad Gestures

iPad-style 3, 4 and 5-finger gestures that work anywhere on an Android tablet (built for the
Galaxy Tab S9). No root is needed. It uses [Shizuku](https://shizuku.rikka.app/) to get shell-level access.

## How it works

Normal apps can't see touches outside their own window. Pad Gestures runs a small service
through Shizuku as the `shell` user. That service:

1. finds the touchscreen with `getevent -lp`,
2. reads raw multitouch events from `/dev/input/eventN` (read-only, so apps still get every touch),
3. recognises 3/4/5-finger taps, swipes, pinches and spreads, then
4. performs the mapped action by injecting keys (Home, Recents, Ctrl+C…) or calling system services (recent tasks, status bar).

The service keeps running as a Shizuku daemon after you close the app.

## Default gestures (iPadOS-like)

| Gesture | Action |
|---|---|
| 3-finger pinch / spread | Copy / Paste |
| 3-finger swipe left / right | Undo / Redo |
| 4 or 5-finger swipe up | Recent apps |
| 4 or 5-finger pinch in | Home |
| 4 or 5-finger swipe right / left | Previous / next app (walks through app history like iPad) |
| 4-finger swipe down | Notifications |
| 5-finger swipe down | Quick settings |

You can remap all 21 gestures in the app. Other actions include Back, Screenshot, Cut, Select all, Play/pause, Assistant and Lock.

## Setup on the tablet

1. Install **Shizuku** (Play Store or GitHub) and start it with Wireless debugging
   (Settings → Developer options → Wireless debugging). You need to start it again after each reboot.
2. Install `app/build/outputs/apk/debug/app-debug.apk`.
3. Open Pad Gestures, tap **Grant permission**, then turn on **Enable gestures**.
4. Try a gesture. "Last gesture" shows what was detected.

## Limitations

- Gestures fire once each, not as continuous animations like iPad's interactive home swipe.
- The app under your fingers still receives the touches, because Android has no way to steal them without root.
- If swipe directions come out rotated on your device, change "Rotate the touch axis".

## Build and debug

```sh
./gradlew testDebugUnitTest assembleDebug
# Run the gesture service straight from adb, without Shizuku ("dry" only logs, "frames" dumps touches):
adb push app/build/outputs/apk/debug/app-debug.apk /data/local/tmp/pg.apk
adb shell CLASSPATH=/data/local/tmp/pg.apk app_process /system/bin com.spandan.padgestures.shell.DebugMain dry
```
