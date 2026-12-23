<picture><source media="(prefers-color-scheme: dark)" srcset=".github/assets/banner-dark.svg"><img src=".github/assets/banner-light.svg" width="100%" alt="Second Lock: swipe left from the handle on the right edge of the lock screen, and your own page slides in"></picture>

Second Lock adds a second page to the lock screen of an Android phone or tablet. Your normal lock screen stays as it is. While the device is locked, a small handle appears on the right edge. Swipe left from it and a full-screen page slides in over the lock screen. Swipe right to go back.

This repository is the base: it provides the page and the gestures, and shows a clock as a placeholder. Make your own copy and put whatever you want on the page.

<p><a href="#make-your-own-version"><picture><source media="(prefers-color-scheme: dark)" srcset=".github/assets/own-dark.svg"><img src=".github/assets/own-light.svg" height="44" alt="Make your own"></picture></a><a href="#build-and-install"><picture><source media="(prefers-color-scheme: dark)" srcset=".github/assets/build-dark.svg"><img src=".github/assets/build-light.svg" height="44" alt="Build and install"></picture></a><a href="#security"><picture><source media="(prefers-color-scheme: dark)" srcset=".github/assets/security-dark.svg"><img src=".github/assets/security-light.svg" height="44" alt="Security"></picture></a></p>

- Plain Kotlin and Android Views, no third-party libraries, no root
- Android 12 or newer (`minSdk` 31)
- No permissions besides the accessibility service

> [!NOTE]
> This is early work. The approach was proven with a prototype on a Samsung Galaxy A16 (Android 17, One UI). This cleaned-up version builds, but has not been tested on a device yet. Rotation and tablet support are untested.

## What could be on it

<p><picture><source media="(prefers-color-scheme: dark)" srcset=".github/assets/idea-list-dark.svg"><img src=".github/assets/idea-list-light.svg" width="33.33%" alt="An example page: a shopping list"></picture><picture><source media="(prefers-color-scheme: dark)" srcset=".github/assets/idea-departures-dark.svg"><img src=".github/assets/idea-departures-light.svg" width="33.33%" alt="An example page: the next departures"></picture><picture><source media="(prefers-color-scheme: dark)" srcset=".github/assets/idea-servers-dark.svg"><img src=".github/assets/idea-servers-light.svg" width="33.33%" alt="An example page: the status of your servers"></picture></p>

These are only ideas, and none of them is included. The page is a normal Android view, so it can show what an app can show. There is no keyboard on it, because it never takes focus.

## Build and install

You need JDK 17 or newer and the Android SDK with platform 37. Android Studio is not required.

```sh
export ANDROID_HOME=$HOME/Android/Sdk   # or put sdk.dir=... in local.properties
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Then open **Second Lock** on the device, tap **Open accessibility settings**, and turn the service
on. On Samsung devices it is listed under **Installed apps**.

If Android shows a **Restricted setting** warning, open the app's **App info** screen, tap **⋮**,
choose **Allow restricted settings**, and try again. This can happen when the APK was not installed
with `adb`.

## Make your own version

Clone this repository and push it to a new one. Unlike a GitHub fork of a public repository, your
copy can be private:

```sh
git clone https://github.com/TA2PWD/Second-Lock.git my-lock
cd my-lock
git remote rename origin base
gh repo create my-lock --private --source . --push
```

Then:

1. Change `applicationId` in [app/build.gradle.kts](app/build.gradle.kts), so that your version can
   be installed next to others. Leave `namespace` as it is.
2. Build your page in [PageContent.kt](app/src/main/kotlin/com/ta2pwd/secondlock/PageContent.kt).
   `createView` returns the page, and `onClosed` is where you cancel running work.
3. If the page loads data, add `<uses-permission android:name="android.permission.INTERNET" />` to
   the manifest. Make requests on a background thread, and show the last known data until they
   finish.

To get later changes from the base, run `git fetch base` and `git merge base/main`.

### Where things are

| File | What it does |
|---|---|
| `PageContent.kt` | What the page shows. The only Kotlin file you need to change. |
| `SecondPage.kt` | The page window: slide in, swipe to close, Close button, idle timeout |
| `EdgeStrip.kt` | The handle on the right edge, its size and color |
| `SecondLockService.kt` | Shows the handle while locked and removes everything on unlock |
| `MainActivity.kt` | Setup screen with the service status and event log |

## Behavior

- The handle appears only while the device is locked and the screen is on.
- The page stays open, with the screen on, until you close it or 30 seconds pass without a touch.
- The page and the handle are removed when the screen turns off, when the device is unlocked, and
  when the service stops.

## Security

- **Anyone holding the locked device can see and use your page.** Do not show anything there that
  you would not put on the lock screen itself.
- The app never unlocks, dismisses or bypasses the lock screen.
- The service subscribes to no accessibility events, cannot read the screen and does not filter
  keys. Its windows never take focus, so they cannot receive PIN or password input.
- If your version uses access tokens, do not commit them. Encrypt them on the device with a key from
  the Android Keystore, and never write them to the event log.

## Known limitations

- The service cannot tell when the PIN screen is showing, so the handle stays visible there. A touch
  on the 24dp strip at the right edge goes to the handle, not to the PIN screen.
- The handle can also appear above other screens shown while locked, such as the camera, an incoming
  call or the notification shade.
- If the page starts another app, that app stays behind the lock screen until you unlock.

## Troubleshooting

The setup screen shows the last 50 events. For the live log, run `adb logcat -s SecondLock`.

## License

[MIT](LICENSE)
