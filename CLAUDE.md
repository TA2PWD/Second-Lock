# Second Lock

Android app that adds a second, self-designed page to the lock screen. The normal lock screen stays
unchanged. While the device is locked, a handle on the right edge opens a full-screen page above it.

This repository is the **base**. People clone it into their own repository (a "version") and put
their content on the page. Setup and usage are in [README.md](README.md); this file holds the rules,
limits and direction for changing the code.

## Commands

```sh
./gradlew assembleDebug lintDebug     # must pass with no lint errors or new warnings
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -s SecondLock
```

There are no automated tests yet. Window, gesture and lock behavior can only be checked on a device.

## Structure

`SecondLockService` decides *when* windows exist, `EdgeStrip` and `SecondPage` own *one window
each*, and `PageContent` decides *what* is shown. Keep it that way:

- Only `SecondLockService` reads the lock and screen state.
- Only `EdgeStrip` and `SecondPage` call `addView`, `updateViewLayout` or `removeView`.
- `PageContent` knows nothing about windows, gestures or the lock state. It has two entry points:
  `createView(context)` and `onClosed()`.

## Hard rules

Do not break these, even when a feature would be easier without them. If a request needs it, stop
and ask.

1. Never unlock, dismiss or bypass the lock screen, and never draw anything that imitates it or asks
   for a PIN, pattern or password.
2. Keep the accessibility service minimal: no event types, `canRetrieveWindowContent="false"`, no key
   filtering, no gestures performed for the user.
3. Both windows stay `FLAG_NOT_FOCUSABLE`.
4. No window may outlive the locked state. Removal on screen off, on unlock, by the watchdog, on
   idle timeout and on service stop must all keep working.
5. A failure in the page content must not leave a window stuck or crash the service.
6. Never commit tokens or keys, and never write tokens or page content to `EventLog`.
7. The base has no permissions and no third-party dependencies. A version may add what it needs.

## Limits of the approach

These come from Android, not from missing code. Do not promise features that need them.

- **Everything on the page is public** to whoever holds the locked device, and so is every button.
- **No keyboard input.** The windows take no focus, so text fields do not work. Enter text in
  `MainActivity`, show it on the page.
- **Other apps stay behind the lock screen.** The page can start one, but the user sees it only after
  unlocking.
- **The PIN screen cannot be detected** without reading the screen, so the handle stays visible there
  and takes touches in its 24dp strip. The same goes for the camera, calls and notifications shown
  while locked.
- **The user must turn the service on by hand**, and Android may require "Allow restricted settings"
  first.
- **Google Play is not a target.** Its policy restricts accessibility services used for other
  purposes. The app is distributed as source and APK.

## Platform facts that are easy to get wrong

Found on a Galaxy A16 (SM-A165F, Android 17) with the prototype.

- `ACTION_USER_PRESENT` is sent by SystemUI, not by the system uid. A receiver registered with
  `RECEIVER_NOT_EXPORTED` never gets it.
- The lock screen turns the display off after about 6 seconds, regardless of the user's timeout
  setting. `FLAG_KEEP_SCREEN_ON` on the page prevents this.
- `isKeyguardLocked` can lag behind `ACTION_SCREEN_ON`, so it is checked several times.
- The window manager must come from the service's own context, or overlay windows are rejected.
- Resize the strip with `updateViewLayout`. Removing and adding it puts it above an open page.
- Network requests work while locked, also in forced Doze (one try each). Long real Doze, battery
  saver and mobile data are untested.
- Some touches on the page were cancelled by the system about 40 ms after they started. The cause is
  unknown. The strip is excluded from system gestures; the page is not.

## How it should grow

**Base or version?** A change belongs in the base only if every version would want it, whatever its
page shows: lock handling, gestures, tablets, accessibility, security fixes. Anything about specific
content or services belongs in a version.

**Keep merges easy.** Versions pull changes with `git merge base/main`. In a version, put new code in
new files and change only `PageContent.kt`, the manifest, `applicationId` and resources. In the base,
do not change `createView` and `onClosed` without a strong reason, because every version depends on
them.

**Order of work for the base**

1. Test this version on a phone and a tablet, including rotation, and update the status in the README.
2. Fix what that finds, then make the repository public.
3. After that, add to the base only what a real version turned out to need.

**When a version loads data**

- `createView` runs during the drag. Show the last known data at once, with its age, then refresh on
  a background thread. Ignore results that arrive after `onClosed()`.
- Refresh when the page opens. Do not poll in the background without a clear need; it costs battery.
- Show offline, expired token and rate limit as separate states, not as an empty list.
- Use read-only tokens with the narrowest scope. Enter them in `MainActivity` and encrypt them with an
  Android Keystore key. The key must not require an unlocked device, or the page cannot read it.
- Let the user hide sensitive content from the page.

## Testing on a device

State what was tested, on which device and Android version. Never report device behavior as working
because the code compiles. After changing the service, the strip or the page, check:

1. The handle appears when the screen turns on while locked, and not while unlocked.
2. The page opens with a long drag and with a flick, and slides back after a short, slow drag.
3. The page closes by swipe, by Close, and after 30 seconds without a touch.
4. Screen off, PIN unlock, and face or fingerprint unlock with the page open leave no window behind:
   `adb shell dumpsys window windows | grep SecondLock` prints nothing.
5. The PIN can be entered normally while the handle is visible.
6. On a tablet, the same holds in both orientations, and after rotating with the page open.

## Conventions

- English for code, comments, commits and docs. UI text goes in `values/strings.xml` and
  `values-tr/strings.xml`, always both.
- Conventional Commits, for example `fix(strip): resize after rotation`.
- Commit or push only when the user asks.
- Comments explain why, not what.
- Update README.md when behavior, limits or setup change.
