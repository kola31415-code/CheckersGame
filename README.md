# CheckersGame

Offline Android app for Russian checkers. This is an independent implementation, not a copy of the referenced app's code or artwork.

## Features
- Play against the computer or another person on one device.
- Nine local AI difficulty levels.
- Choose white or black; white moves first.
- Editable rules for new games: mandatory capture, backward capture by men, Turkish-strike blocking, promotion continuation and maximum-capture selection.
- Each saved game keeps the rule set it started with.
- Move hints, move history, undo and automatic local save.
- Three board palettes and a dark green dialog theme.
- Statistics count games against the computer only. Local two-player games are excluded.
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

## Note about existing statistics
Previous versions mixed local two-player and computer games, so the first run after this update resets old totals. From this version onward only computer games are counted.

## Current scope
The computer opponent is a lightweight local search engine, not a tournament-strength engine. Online play, clocks, sound and a full game replay screen are not included yet.
