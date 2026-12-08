# STVR archív pre Android TV (neoficiálny) – kostra aplikácie

Samostatná aplikácia pre Android TV / Google TV, ktorá robí to isté ako doplnok
[`plugin.video.stvr`](../plugin.video.stvr/README.md), ale bez Kodi.
Je to **prvá verzia (kostra)**: prehliadanie a prehrávanie funguje, pohodlné funkcie z doplnku
ešte chýbajú (pozri [Čo chýba](#čo-chýba)).

> Aplikácia nie je oficiálna a nie je nijako spojená so STVR. Používa rovnaké verejné
> rozhranie ako web stvr.sk. Obsah je dostupný len zo Slovenska a aplikácia geoblokáciu
> neobchádza.

## Čo vie

* **Naživo**: 7 kanálov s práve vysielaným programom. Prehráva sa master do 1080p (`stvN.smil`),
  ak na serveri nefunguje, tak master z webu (do 480p). Rovnako ako v doplnku.
* **Žánre** a podžánre, relácie v mriežke so stránkovaním (*Ďalšie…*)
* **Relácia**: epizódy (najnovšie hore) s dátumom, popisom, obrázkom a dátumom „dostupné do“
* **Hľadať** relácie s archívom
* **Prehrávač** Media3/ExoPlayer: HLS s adaptívnou kvalitou, slovenské titulky (WebVTT, zapínajú sa
  tlačidlom CC), pamätá si pozíciu rozpozeranej epizódy

## Čo chýba

Funkcie doplnku, ktoré ešte nie sú v aplikácii. Rozhranie pre všetky je už v module `core`:

| Funkcia | V `core` |
|---|---|
| A–Z, Kanály, Pre deti, Európska tvorba | `StvrClient.filteredGroups()`, `shows(path, filters)` |
| Kalendár | `StvrClient.calendar()`, `dayEpisodes()` |
| Dĺžka epizód v zozname | `StvrClient.duration()` |
| Pozrieť neskôr, história hľadania | (ukladanie v aplikácii, napr. DataStore) |
| Nastavenia (max. kvalita, titulky) | `StvrParsers.pickVariant()` alebo `TrackSelectionParameters` |
| „Pokračovať v pozeraní“ na domovskej obrazovke Android TV | (Watch Next API) |

## Štruktúra

```
stvr-android-tv/
├── core/   čistý Kotlin/JVM (bez Androidu): prepis resources/lib/api.py
│   ├── Parsers.kt     parsery HTML/JSON/HLS (StvrParsers)
│   ├── StvrClient.kt  HTTP klient a medzipamäť
│   └── Models.kt      dátové triedy a výnimky
└── app/    aplikácia pre Android TV (Compose for TV, Media3 ExoPlayer, Coil)
    ├── MainActivity.kt          navigácia
    ├── ui/                      obrazovky Domov, Žáner, Relácia, Hľadať
    └── player/PlayerActivity.kt prehrávač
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
```

Bez Android Studia treba povedať Gradlu, kde je SDK: `ANDROID_HOME=/cesta/k/sdk` alebo súbor
`local.properties` s riadkom `sdk.dir=/cesta/k/sdk`.

Release sa zatiaľ podpisuje ladiacim kľúčom, takže je určený len na inštaláciu bokom (sideload).

Hotový APK zostaví aj GitHub Actions (workflow *Android TV*) pri každej zmene v tomto priečinku.
Stiahne sa z behu workflowu v časti *Artifacts*.

## Inštalácia na televízor

Aplikácia nie je v Google Play, inštaluje sa bokom:

* **adb** (Nastavenia → Systém → Informácie → 7× kliknúť na *Zostava* → Možnosti pre vývojárov →
  Ladenie cez sieť): `adb connect <IP televízora>` a potom `adb install app-release.apk`
* alebo aplikáciou **Downloader** / **Send Files to TV**: v nastaveniach televízora treba tejto
  aplikácii povoliť *Inštalovať neznáme aplikácie*.

Aplikácia potrebuje Android 6.0 alebo novší (Android TV, Google TV, Chromecast s Google TV).

## Licencia

[GPL-2.0-or-later](../LICENSE.txt)
