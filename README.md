# CheckersGame

Offline Android app for Russian checkers. This is an independent implementation, not a copy of the referenced app's code or artwork.

## Features
- Play against the computer or another person on one device.
- Nine local AI difficulty levels with explicit, tested search-depth progression.
- Choose white or black from illustrated checker-piece cards; white moves first.
- Editable rules for new games: mandatory capture, backward capture by men, Turkish-strike blocking, promotion continuation and maximum-capture selection.
- Each saved game keeps the rule set it started with.
- Move hints, move history, undo and automatic local save, with an option to leave without saving.
- Smooth 245 ms checker movement animation, brighter neon-green glow, and a distinct capture pulse with input cooldown.
- Separate move and capture sound effects with a sharper two-part capture cue and a persistent sound setting.
- Live remaining-piece counters for both sides in computer and local two-player games.
- Four board palettes, including a black-and-white board matching the launcher artwork.
- High-contrast black-and-white interface with neon-green primary controls, edge highlights and animated glow.
- Statistics are stored separately for each of the nine computer difficulty levels. Local two-player games are excluded.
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
Older versions stored one aggregate total without recording the AI difficulty. Those totals cannot be split accurately, so the first run with this version clears the aggregate counters once. New computer-game results are stored independently for levels 1–9.

## Current scope
The computer opponent is a lightweight local search engine, not a tournament-strength engine. Online play, clocks and a full game replay screen are not included yet.
