# Orbit Launcher

Animovaný launcher v štýle HUD pre Samsung Galaxy Z Fold (Kotlin + Jetpack Compose) – vetva `orbit`.
Fold Launcher na vetve `main` zostáva nezmenený; Orbit má iné ID aplikácie, takže môžu byť nainštalované oba.

## Stiahnutie
Každý push na vetvu `orbit` zostaví APK:
https://github.com/freerado-dev/foldlauncher/releases/download/orbit/OrbitLauncher.apk

## Ovládanie
- **Ťuknutie na orb** – spustí aplikáciu, alebo otvorí okno priečinka so svietiacimi bublinami.
- **Podržanie orbu** – upraviť (názov, farba, animácia), posunúť, odstrániť.
- **Podržanie prázdneho miesta** – pridať orb s aplikáciou alebo priečinok, nastavenia.
- **Potiahnutie nahor** – zoznam všetkých aplikácií vybehne zdola za prstom; **nadol** – notifikácie.
- **Ťuknutie na jadro** – zoznam aplikácií.

## Rozloženie
- **Na šírku** (rozložený Fold): horná lišta, ľavý panel „Dnes“, orby v strede, pravý panel (poznámka, prehľad, log), spodná lišta s vyhľadávaním.
- **Na výšku**: úzky widget hore, orby v strede, úzky widget dole.
- Každý panel a widget sa dá v nastaveniach vypnúť.
