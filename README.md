# Routine Maker

Android aplikácia, ktorá automaticky sleduje, či dodržiavaš svoje rutiny. Na mape si označíš miesta (posilňovňa, škola, knižnica), nastavíš pravidlá, napríklad „pred 8:00, aspoň 45 minút, Po – Pi“, a aplikácia podľa polohy sama zaznamenáva návštevy a vyhodnocuje ich.

## Funkcie

- **Miesta na mape:** dlhým podržaním pridáš miesto s názvom a polomerom zóny (najviac 100 miest).
- **Pravidlá:** čas príchodu, minimálna dĺžka pobytu, konkrétne dni v týždni (plán A) alebo počet návštev za týždeň (plán B).
- **Automatické zaznamenávanie:** geofencing zapisuje príchody a odchody aj vtedy, keď je aplikácia zatvorená.
- **Prehľad:** stav pravidiel na dnes a týždenná úspešnosť v percentách.
- **História:** všetky návštevy podľa dní.
- **Notifikácie:** pripomienka pred časom príchodu, ak ešte nie si na mieste, a denné zhrnutie o 21:00.

Všetky údaje zostávajú v telefóne. Aplikácia nemá účet ani server.

## Požiadavky

- Android 10 (API 29) alebo novší, so službami Google Play.
- Na vývoj: JDK 17, Android SDK 36. Gradle wrapper si zvyšok stiahne sám.
- Kľúč pre Google Maps SDK for Android.

## Zostavenie

1. Naklonuj repozitár:
   ```
   git clone https://github.com/Marek-Malina/routine-maker.git
   ```
2. Do súboru `local.properties` v koreni projektu pridaj kľúč (súbor sa necommituje):
   ```
   MAPS_API_KEY=tvoj_kluc
   ```
   Bez kľúča aplikácia funguje, ale mapa je sivá.
3. Zostav a nainštaluj (telefón pripojený cez USB s ladením cez USB, alebo spustený emulátor):
   ```
   ./gradlew installDebug
   ```
   Vo Windows PowerShell `.\gradlew.bat installDebug`.

Ďalšie príkazy (testy, lint, testovanie v emulátore) sú v [CLAUDE.md](CLAUDE.md).

## Povolenia

Pri prvom spustení ťa aplikácia prevedie povoleniami:

| Povolenie | Prečo |
|---|---|
| Poloha – **Povoliť vždy** | Bez polohy na pozadí sa návštevy nezaznamenajú. Na Android 11+ sa nastavuje v systémových nastaveniach aplikácie. |
| Notifikácie | Pripomienky a denné zhrnutie. |
| Budíky a pripomienky | Aby pripomienky a zhrnutie prišli presne načas. Bez neho sa môžu oneskoriť; aplikácia na to upozorní bannerom na Prehľade. |

## Vypnutie optimalizácie batérie

Niektorí výrobcovia agresívne obmedzujú aplikácie na pozadí. Návštevy sa potom zapíšu oneskorene, skrátene alebo vôbec. Ak to pozoruješ, povoľ aplikácii beh na pozadí:

| Telefón | Postup |
|---|---|
| **Všetky (Android)** | Nastavenia → Aplikácie → Routine Maker → Batéria → **Bez obmedzení** |
| **Samsung** | Nastavenia → Starostlivosť o batériu → Limity používania na pozadí → aplikáciu odober zo zoznamu **Uspané** a **Hlboko uspané** aplikácie. Prípadne ju pridaj do **Nikdy neuspávané aplikácie**. |
| **Xiaomi / Redmi / POCO** | Nastavenia → Aplikácie → Spravovať aplikácie → Routine Maker → Šetrič batérie → **Bez obmedzení**. Zapni aj **Automatické spúšťanie**. |
| **Huawei / Honor** | Nastavenia → Batéria → Spúšťanie aplikácií → Routine Maker → vypni automatickú správu a zapni všetky tri prepínače. |
| **OnePlus / OPPO / realme** | Nastavenia → Batéria → Optimalizácia batérie → Routine Maker → **Neoptimalizovať**. |

Presné názvy položiek sa líšia podľa verzie systému. Pre konkrétny model pomôže web [dontkillmyapp.com](https://dontkillmyapp.com).

Na vypnutom telefóne alebo pri vypnutej polohe aplikácia nič nezaznamená a deň sa vyhodnotí ako nesplnený.

## Ako to funguje

- **Architektúra:** Kotlin, Jetpack Compose (Material 3), MVVM, jedna aktivita, ručné DI (`AppContainer`).
- **Dáta:** Room (miesta, pravidlá, návštevy, denné výsledky), DataStore (nastavenia).
- **Na pozadí:**
  - Geofencing API (vstup a odchod zo zóny),
  - WorkManager (denné uzavretie dní),
  - AlarmManager (pripomienky a zhrnutie),
  - `BootReceiver` (obnova zón a alarmov po reštarte).

Podrobnosti:

- [project.md](project.md) – zámer a rozsah MVP,
- [SPEC.md](SPEC.md) – špecifikácia, pravidlá a akceptačné kritériá,
- [DESIGN.md](DESIGN.md) – návrh riešenia, rozhrania a toky,
- [plan.md](plan.md) – plán práce.

## Testy

```
./gradlew testDebugUnitTest
```

Unit testy pokrývajú vyhodnocovanie pravidiel, týždennú úspešnosť, pripomienky, plánovanie alarmov a repozitáre. Testy nepotrebujú Maps kľúč ani zariadenie.
