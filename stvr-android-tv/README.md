# STVR archív pre Android TV (neoficiálny)

Samostatná aplikácia pre Android TV / Google TV, ktorá robí to isté ako doplnok
[`plugin.video.stvr`](../plugin.video.stvr/README.md), ale bez Kodi. Vie takmer všetko
čo doplnok, niekoľko drobností ešte chýba (pozri [Čo chýba](#čo-chýba)).

> Aplikácia nie je oficiálna a nie je nijako spojená so STVR. Používa rovnaké verejné
> rozhranie ako web stvr.sk. Obsah je dostupný len zo Slovenska a aplikácia geoblokáciu
> neobchádza.

## Čo vie

Vzhľad v štýle domovskej obrazovky Google TV: hore veľký náhľad práve vybranej položky
(obrázok, názov, čas vysielania, popis), pod ním riadky kariet.

* **Domov**: Pokračovať v pozeraní, Naživo, Pozrieť neskôr, Obľúbené, Odporúčame a ukážky
  z každého žánru (ako úvod archívu na webe), na konci dlaždice všetkých žánrov
* **Naživo**: 7 kanálov s práve vysielaným programom a jeho priebehom. Prehráva sa master do 1080p
  (`stvN.smil`), ak na serveri nefunguje, tak master z webu (do 480p). Rovnako ako v doplnku.
* **Žánre** a podžánre, relácie v mriežke so stránkovaním (*Ďalšie…*)
* **Kalendár**: dni mesiaca s vysielaním v archíve (Dnes, Včera, Po 7. 12. …, na konci staršie
  mesiace) a všetky epizódy vybraného dňa podľa času vysielania
* **A–Z, Kanály** (Jednotka, Dvojka, :24, Šport), **Pre deti** a **Európska tvorba**: relácie
  po žánroch ako na webe, *Zobraziť všetko* otvorí celý žáner s rovnakým filtrom.
  Všetko je hore na domove vedľa *Hľadať*.
* **Relácia**: epizódy (najnovšie hore) v mriežke, pri vybranej epizóde dátum, popis, HD, titulky
  a dátum „dostupné do“
* **Hľadať** relácie s archívom
* **Obľúbené relácie**: tlačidlo *Pridať do obľúbených* na obrazovke relácie alebo dlhé stlačenie OK
  na ktorejkoľvek karte relácie. Obľúbené sú na domove hneď pod *Naživo* a označené hviezdičkou,
  ukladajú sa v televízore.
* **Pozrieť neskôr** pre jednotlivé epizódy: dlhé stlačenie OK na epizóde (na obrazovke relácie
  ju označí štítok *NESKÔR*). Pozretá epizóda (do konca) zo zoznamu sama zmizne, rovnako ako
  epizóda, ktorej v archíve vypršala dostupnosť.
* **Pokračovať v pozeraní**: rozpozerané epizódy s priebehom, naposledy pozerané prvé.
  Dlhým stlačením OK sa epizóda zo zoznamu odstráni.
* **Domovská obrazovka televízora**: rozpozerané epizódy a Pozrieť neskôr sa pridávajú do riadku
  *Play Next* / *Pokračovať v pozeraní* (Watch Next API, Android 8+), epizóda sa odtiaľ spustí
  priamo v prehrávači (`stvr://archive/<id>`). Či ich riadok ukáže, rozhoduje systém televízora:
  klasická domovská obrazovka Android TV áno, Google TV ich nemusí zobraziť aplikácii mimo Google Play.* **Prehrávač** Media3/ExoPlayer: HLS s adaptívnou kvalitou, slovenské titulky (WebVTT, zapínajú sa
  tlačidlom CC), pokračuje tam, kde sa epizóda naposledy zastavila

## Čo chýba

Funkcie doplnku, ktoré ešte nie sú v aplikácii:

| Funkcia | V `core` |
|---|---|
| Dĺžka epizód v zozname | `StvrClient.duration()` |
| História hľadania | (ukladanie ako `Favorites.kt`) |
| Nastavenia (max. kvalita, titulky) | `StvrParsers.pickVariant()` alebo `TrackSelectionParameters` |

## Štruktúra

```
stvr-android-tv/
├── core/   čistý Kotlin/JVM (bez Androidu): prepis resources/lib/api.py
│   ├── Parsers.kt     parsery HTML/JSON/HLS (StvrParsers)
│   ├── StvrClient.kt  HTTP klient a medzipamäť
│   └── Models.kt      dátové triedy a výnimky
└── app/    aplikácia pre Android TV (Compose for TV, Media3 ExoPlayer, Coil)
    ├── MainActivity.kt          navigácia
    ├── Favorites.kt, SavedEpisode.kt  obľúbené, Pozrieť neskôr, Pokračovať v pozeraní
    ├── Library.kt, WatchNext.kt  zmeny zoznamov a riadok na domovskej obrazovke TV
    ├── ui/Theme.kt, Components.kt  farby, karty, náhľad, pozadie
    ├── ui/*Screen.kt            obrazovky Domov, Žáner, Relácia, Hľadať, Kalendár, Výber (A–Z…)
    ├── player/PlayerActivity.kt prehrávač
    └── src/test/…/ScreenshotTest.kt  snímky obrazoviek
```

`core` je priamy prepis `api.py` a jeho testy (`core/src/test`) používajú tie isté uložené
odpovede ako testy doplnku (`../tests/fixtures`). **Keď STVR zmení web, treba opraviť
`api.py` aj `Parsers.kt`.** Popis rozhrania je v [`docs/API.md`](../plugin.video.stvr/docs/API.md).

## Zostavenie

Potrebné: JDK 17 alebo novší a Android SDK (platforma 36). Najjednoduchšie je otvoriť priečinok
`stvr-android-tv` v Android Studiu. Z príkazového riadka:

```bash
cd stvr-android-tv
./gradlew :core:test          # testy parserov (stačí JDK, Android SDK netreba)
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
./gradlew :app:recordRoborazziDebug   # snímky obrazoviek do app/build/outputs/roborazzi/
```

Snímky obrazoviek (Roborazzi + Robolectric, televízor 1080p) sa kreslia z uložených odpovedí
STVR v `../tests/fixtures`, obrázky z internetu v nich nahrádzajú farebné prechody.
Hodia sa na kontrolu vzhľadu bez televízora a emulátora.

Bez Android Studia treba povedať Gradlu, kde je SDK: `ANDROID_HOME=/cesta/k/sdk` alebo súbor
`local.properties` s riadkom `sdk.dir=/cesta/k/sdk`.

Release sa zatiaľ podpisuje ladiacim kľúčom, takže je určený len na inštaláciu bokom (sideload).

Hotový APK a snímky obrazoviek zostaví aj GitHub Actions (workflow *Android TV*) pri každej
zmene v tomto priečinku. Stiahnu sa z behu workflowu v časti *Artifacts*.

## Inštalácia na televízor

Aplikácia nie je v Google Play, inštaluje sa bokom:

* **adb** (Nastavenia → Systém → Informácie → 7× kliknúť na *Zostava* → Možnosti pre vývojárov →
  Ladenie cez sieť): `adb connect <IP televízora>` a potom `adb install app-release.apk`
* alebo aplikáciou **Downloader** / **Send Files to TV**: v nastaveniach televízora treba tejto
  aplikácii povoliť *Inštalovať neznáme aplikácie*.

Aplikácia potrebuje Android 6.0 alebo novší (Android TV, Google TV, Chromecast s Google TV).

## Licencia

[GPL-2.0-or-later](../LICENSE.txt)
