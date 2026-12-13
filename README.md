# Ompoly-Tecső 3 – Android

Az [Ompoly-Tecső 3](https://ompolytecso.hu) asztali program Android-változata.
Első körben a főoldal YouTube-részét hozza: **keresés, stream (hang és videó), letöltés**.

## Technológia

- Kotlin + Jetpack Compose
- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) – YouTube-kinyerés (GPLv3)
- Media3 ExoPlayer + MediaSessionService – háttérlejátszás, zárolt képernyő, Bluetooth
- WorkManager – folytatható letöltés (Zene/Ompoly-Tecso 3, Filmek/Ompoly-Tecso 3)

## Fordítás

A GitHub Actions minden `main`-re küldött változásnál lefordítja a debug APK-t.
A kész fájl az **Actions** fülön, a futás alján, az *Artifacts* résznél tölthető le.

## Licenc

GNU General Public License v3.0 – lásd a [LICENSE](LICENSE) fájlt.

## Felhasznált összetevők

- Inter betűtípus – SIL Open Font License 1.1 (rsms.me/inter)
