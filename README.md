# CheckersGame

Offline Android checkers game. No ads, network permissions or online services.

## Features
- Two players on one device
- Local computer opponent
- 8×8 board, kings, mandatory captures and chained captures
- Russian-language interface
- New game

## Build
Open the project in Android Studio with JDK 17 and Android SDK 35. Sync Gradle and build the app. Android Gradle Plugin 8.7.3 requires Gradle 8.9.

## Current limitations
The computer uses a simple move selection strategy. Full tournament draw rules, difficulty levels, undo, saved games and polished graphics are not yet implemented. Capture handling removes pieces immediately, so some edge cases differ from official Russian checkers rules. This is an independent implementation, not a copy of the referenced app.
