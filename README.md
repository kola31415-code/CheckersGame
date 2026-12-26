# CheckersGame

Offline Android app for Russian checkers. This is an independent implementation, not a copy of the referenced app's code or artwork.

## Features
- Play against the computer or another person on one device.
- Nine local AI difficulty levels, from beginner to champion.
- Choose white or black; white moves first.
- Russian-checkers rules: mandatory captures, backward captures by men, flying kings, promotion during a capture sequence, and the Turkish-strike rule.
- Move hints with a highlighted destination.
- Move history with coordinate notation.
- Undo moves and continue a saved game after closing the app.
- Three board palettes: Forest, Classic and Blue.
- Threefold-position repetition draw detection.
- No ads, analytics SDKs, network permissions or online services.

## Build
Open the project in Android Studio with JDK 17 and Android SDK 35. The project uses Android Gradle Plugin 8.7.3 and Gradle 8.9.

Run unit tests:
```bash
gradle testDebugUnitTest
```

Build the debug APK:
```bash
gradle assembleDebug
```

GitHub Actions runs the unit tests and creates a debug APK on pushes and pull requests. The APK is uploaded as a workflow artifact.

## Current scope
The computer opponent is a lightweight local search engine, not a tournament-strength engine. Online play, clocks, sound and a full game replay screen are not included yet.
