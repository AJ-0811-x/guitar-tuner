# AJ's Guitar Tuner

A simple guitar tuner for Android. It listens through the microphone and tells you to tighten, loosen, or that the string is in tune.

- Works offline. No internet permission, no ads, no account.
- Nothing is recorded or saved. The microphone is used only to find the pitch while the app is open.
- More than 40 built-in tunings (Standard, Drop D, Open G, DADGAD and more), plus your own custom tunings and favourites.
- English and Hindi.
- Android 6 (API 23) and newer.

## Where things are

- `app/src/main/java/com/freetuner/guitar/Tuning.kt`: the built-in tunings. Add a line to add a tuning.
- `Pitch.kt`: finds the note. `MainActivity.kt`: the screen. `Audio.kt`: microphone and reference sound.
- `app/src/main/res/values*/strings.xml`: the words. Copy `values-hi` to add a language.

## Build

You need a recent JDK (17 or newer), the Android SDK (platform 36) and Gradle 9.

1. Create `local.properties` in the project root with your SDK path, for example `sdk.dir=/path/to/Android/sdk`. Android Studio does this for you when you open the project.
2. Run:

```
gradle testDebugUnitTest assembleDebug
```

The debug app is `app/build/outputs/apk/debug/app-debug.apk`. Install it on a phone to try it.

`StoreScreenshots.kt` in the tests folder makes the screenshots for the store page. It writes them to `app/build/store`.

## Release build

`gradle bundleRelease` makes `app/build/outputs/bundle/release/app-release.aab`. To sign it, put `upload.jks` and a `key.properties` file with a `password=` line in a folder called `guitar-tuner-key` next to this project. Without that folder the release is built unsigned. Never commit the key. Raise `versionCode` in `app/build.gradle.kts` for every Google Play upload.

## License

MIT. See `LICENSE`.
