# Ompoly-Tecső 3 – Android

Az [Ompoly-Tecső 3](https://ompolytecso.hu) asztali program Android-változata.
Első körben a főoldal YouTube-részét hozza: **keresés, stream (hang és videó), letöltés**.

## Technológia

- Kotlin + Jetpack Compose
- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) – YouTube-kinyerés (GPLv3)
- Media3 ExoPlayer + MediaSessionService – háttérlejátszás, zárolt képernyő, Bluetooth
- WorkManager – folytatható letöltés (Music/Ompoly-Tecso 3, Movies/Ompoly-Tecso 3)
- MP3: LAME 3.100 (NDK), 128 / 192 / 256 / 320 kbps; ID3 cím, előadó, borító

## Fordítás

A GitHub Actions minden `main`-re küldött változásnál lefordítja a debug APK-t.
A kész fájl az **Actions** fülön, a futás alján, az *Artifacts* résznél tölthető le.

## Licenc

GNU General Public License v3.0 – lásd a [LICENSE](LICENSE) fájlt.

## Felhasznált összetevők

- Inter betűtípus – SIL Open Font License 1.1 (rsms.me/inter)
- DSEG7 és DSEG14 szegmenses betűtípusok (Keshikan) – SIL Open Font License 1.1
- Day Of The Tentacle betűtípus (Jenny Barck, 1997) – a Credits címsoraihoz
- A Credits zenéje: The Secret of Monkey Island – The Carnival (Michael Z. Land, © 1990 LucasArts), GM-átirat: Quest Studios, a GeneralUser GS hangtárral (S. Christian Collins) kikeverve
- LAME 3.100 MP3-kódoló – GNU LGPL (lame.sourceforge.net)
