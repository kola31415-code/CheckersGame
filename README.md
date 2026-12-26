# CheckersGame

Offline Android app for Russian checkers. This is an independent implementation, not a copy of the referenced app's code or artwork.

## Features
- Play against the computer or another person on one device.
- Three local AI levels: easy (random legal move), medium and hard (alpha-beta search).
- Choose to play as white or black. White always moves first.
- Russian-checkers movement: mandatory captures, backward captures by men, flying kings and multi-capture sequences.
- Undo: one move in local two-player mode; in computer mode, undo the latest player/computer exchange where possible.
- Automatic local save and a Continue option.
- No ads, analytics SDKs, network permissions or online services.

## Build
Open the project in Android Studio with JDK 17 and Android SDK 35. The project uses Android Gradle Plugin 8.7.3 and Gradle 8.9. Sync Gradle and build the debug APK.

A GitHub Actions workflow also builds the debug APK after pushes and allows a manual build from the Actions tab. The APK is uploaded as a workflow artifact.

## Current scope
The computer opponent is a lightweight local search engine, not a tournament-strength engine. Online play, clocks, sound, draw-claim rules and polished accessibility support are not included yet.
