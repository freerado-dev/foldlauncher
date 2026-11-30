# Orbit Launcher

Animovaný launcher v štýle HUD pre Samsung Galaxy Z Fold (Kotlin + Jetpack Compose) – vetva `orbit`.
Fold Launcher na vetve `main` zostáva nezmenený; Orbit má iné ID aplikácie, takže môžu byť nainštalované oba.

## Stiahnutie
Každý push na vetvu `orbit` zostaví APK:
https://github.com/freerado-dev/foldlauncher/releases/download/orbit/OrbitLauncher.apk

## Ovládanie
- **Ťahanie prstom po strede** – otáča 3D guľu orbov (aj s orbmi vzadu), po pustení sa točí ďalej so zotrvačnosťou.
- **Ťuknutie na orb** – spustí aplikáciu, alebo otvorí okno priečinka so svietiacimi bublinami.
- **Podržanie orbu** – upraviť (názov, farba, animácia), posunúť, odstrániť.
- **Podržanie prázdneho miesta** – pridať orb s aplikáciou alebo priečinok, zoznam aplikácií, nastavenia.
- **Ťuknutie na jadro** – hlasový asistent.
- **Podržanie panelu, widgetu alebo lišty** – jeho vlastné nastavenia (čo zobrazuje, šírka, priehľadnosť, skrytie).
- **Rozostup orbov** v nastaveniach zväčší guľu – orby môžu zasahovať aj nad bočné panely.
- **Ťuknutie do lišty vyhľadávania** – zoznam všetkých aplikácií (iba takto, plocha nemá gesto na zoznam).

## Rozloženie
- **Na šírku** (rozložený Fold): horná lišta, ľavý panel „Dnes“, guľa orbov v strede, pravý panel (poznámka, prehľad, log).
- **Na výšku**: úzky widget hore, guľa orbov v strede.
- Dole lišta posledných aplikácií a lišta vyhľadávania – každá sa dá vypnúť zvlášť.
- Každý panel a widget sa dá v nastaveniach vypnúť.
