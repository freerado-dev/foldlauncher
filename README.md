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
- **Presun orbu** – podržať orb → „Presunúť prstom po čiare“, ťahať, Hotovo. Funguje aj pre dočasné orby (Spotify, notifikácie, nákup).
- **Podržanie prázdneho miesta** – pridať orb s aplikáciou alebo priečinok, zoznam aplikácií, nastavenia.
- **Dvojité ťuknutie na jadro** – hlasový asistent.
- **Podržanie panelu, widgetu alebo lišty** – jeho vlastné nastavenia (čo zobrazuje, šírka, priehľadnosť, skrytie).
- **Rozostup orbov** – zvlášť pre vonkajší/vnútorný displej a na výšku/na šírku; orby môžu zasahovať aj nad panely.
- **Zmena veľkosti panelov a widgetov** (podrž panel → Zmeniť veľkosť) – voľne alebo prichytené k mriežke, zvlášť pre každý displej a orientáciu.
- **Potiahnutie nadol po paneli, widgete alebo lište** – systémový panel notifikácií.
- **Zoznam aplikácií** ako vo Fold Launcheri: zoznam s písmenami alebo mriežka, abecedný posuvník s vlnou (aj z ľavého okraja), naposledy použité, triedenie, skratky aplikácií, premenovanie a skrývanie.
- **Ťuknutie do lišty vyhľadávania** – zoznam všetkých aplikácií (iba takto, plocha nemá gesto na zoznam).
- **Nákupný zoznam** – orb s košíkom sa objaví, keď je v zozname položka. Položky číta z udalosti kalendára s názvom „Nákupný zoznam“ alebo „Orbit nákup“ (popis: položky po riadkoch alebo s čiarkou, „DM: sirup, čipsy“ pridá obchod) alebo sa dopíšu ručne; po vymazaní všetkých položiek sa udalosť z kalendára zmaže; prázdny zoznam sa otvorí podržaním prázdneho miesta.

## Rozloženie
- **Na šírku** (rozložený Fold): horná lišta, ľavý panel „Dnes“, guľa orbov v strede, pravý panel (poznámka, prehľad, log).
- **Na výšku**: úzky widget hore, guľa orbov v strede.
- Dole lišta posledných aplikácií a lišta vyhľadávania – každá sa dá vypnúť zvlášť.
- Každý panel a widget sa dá v nastaveniach vypnúť.
