# Routine Maker

Android aplikácia (Kotlin, Jetpack Compose), ktorá cez geofencing automaticky zaznamenáva návštevy miest a vyhodnocuje ich voči rutine používateľa.

## Dokumenty

| Súbor | Čo obsahuje |
|---|---|
| [SPEC.md](SPEC.md) | **Čo** má aplikácia robiť: funkcie, rozhodnuté otázky R1 – R15, akceptačné kritériá K… |
| [DESIGN.md](DESIGN.md) | **Ako** sa to postaví: dátový model, signatúry, toky, verzie, poradie implementácie |
| [plan.md](plan.md) | Initiative, epicy, user stories |
| [project.md](project.md) | Problém, používatelia, MVP, non-goals |

**Poradie autority:** SPEC > DESIGN > kód. Agent **nemení** SPEC.md ani DESIGN.md. Ak niečo v nich chýba, odporuje si alebo sa nedá implementovať, **zastaví sa a opýta sa**, nič si nedomýšľa.

## Stav projektu

Kód sa implementuje po krokoch z DESIGN.md, kapitola 16:

```
/implement DESIGN.md <číslo kroku>
```

Pred krokom 1 musí človek vytvoriť projekt v Android Studio (predpoklad v DESIGN.md, kapitola 16). Pred každým spustením `/implement` musí byť pracovný strom čistý (všetko commitnuté).

### Otvorené body z predchádzajúcich krokov

Tieto body vyplynuli z kontroly kroku 4 a musia sa splniť v uvedených krokoch:

- **Krok 5:** V `MainActivity.checkPermissions()` je vetva pre prechod `trackingReady` z `false` na `true` zatiaľ prázdna (iba komentár). Krok 5 do nej musí doplniť volanie `PlaceRepository.reRegisterAll()` (K6.3-b, DESIGN.md kapitola 11).
- **Kroky 5 a 6:** `SettingsStore` smie v aplikácii existovať iba raz. Dva objekty nad tým istým súborom by DataStore zhodil s výnimkou. `BootReceiver`, `DailyFinalizeWorker` aj všetok ďalší kód preto musia použiť `(applicationContext as RoutineMakerApp).container.settings`. Nikdy nesmú volať `SettingsStore(context)` samy. Výnimkou sú iba testy.

## Príkazy

Spúšťajú sa z koreňa repozitára. V Git Bash `./gradlew`, v PowerShell `.\gradlew.bat`.

| Účel | Príkaz |
|---|---|
| Build | `./gradlew assembleDebug` |
| Všetky unit testy | `./gradlew testDebugUnitTest` |
| Jedna testovacia trieda | `./gradlew testDebugUnitTest --tests "sk.routinemaker.domain.RuleEvaluatorTest"` |
| Lint | `./gradlew lintDebug` |
| Inštalácia do emulátora/telefónu | `./gradlew installDebug` |
| Čistý build | `./gradlew clean assembleDebug` |

Podmienka „hotovo“ pre každý krok: build, unit testy aj lint prechádzajú (DESIGN.md, kapitola 16).

### Manuálne testovanie v emulátore

| Účel | Príkaz |
|---|---|
| Nastaviť polohu (pozor: najprv **dĺžka**, potom šírka) | `adb emu geo fix 17.1077 48.1486` |
| Reštart emulátora (K3.2-a) | `adb reboot` |
| Odobrať povolenie (K6.3-a) | `adb shell pm revoke sk.routinemaker android.permission.ACCESS_BACKGROUND_LOCATION` |
| Naplánované alarmy aplikácie | `adb shell dumpsys alarm \| grep sk.routinemaker` |
| Spustiť denné uzavretie hneď | `adb shell cmd jobscheduler run -f sk.routinemaker <job-id>` (ID z `adb shell dumpsys jobscheduler \| grep sk.routinemaker`) |
| Logy aplikácie | `adb logcat --pid=$(adb shell pidof sk.routinemaker)` |

Geofence udalosť môže v emulátore prísť až o niekoľko minút. Pri testovaní treba polohu nastaviť a chvíľu počkať. Ak udalosti neprichádzajú, pomôže raz otvoriť Google Maps v emulátore, aby sa aktivovala služba polohy.

## Verzie

Pevné verzie sú v DESIGN.md, kapitola 14, a v `gradle/libs.versions.toml`. Kľúčové: JDK 17, AGP 8.11.1, Kotlin 2.2.0, `compileSdk`/`targetSdk` 36, `minSdk` 29. Verzie sa **nemenia ani nepridávajú nové závislosti** bez zmeny DESIGN.md.

## Konvencie

- Balík `sk.routinemaker`, štruktúra podľa DESIGN.md, kapitola 3.
- Identifikátory v kóde anglicky. **Texty UI iba v `res/values/strings.xml`, po slovensky.** Výnimka: `RuleFormatter` (DESIGN.md 5.3).
- Dátum a čas v UI aj v notifikáciách **vždy po slovensky a v 24-hodinovom formáte**, bez ohľadu na jazyk telefónu (SPEC, nefunkčné požiadavky). Nepoužívať `DateTimeFormatter.ofLocalized…` ani `DateFormat` podľa jazyka zariadenia. Použiť `DateTimeFormatter.ofPattern(…, Locale.forLanguageTag("sk-SK"))`, napr. `H:mm`, `d. M. yyyy`, `EEEE d. MMMM yyyy`.
- Verejné signatúry presne podľa DESIGN.md, kapitola 5.
- Čas **vždy** z injektovaného `java.time.Clock`, nikdy `Instant.now()`, `LocalDate.now()` ani `System.currentTimeMillis()` v doméne a repozitároch.
- Všetky čísla zo SPEC (5 min, 10 min, 150 m, 21:00 …) iba v `RoutineConfig`, nikde inde ako „magické čísla“.
- Doména (`domain/`) nepoužíva `Context` ani Android API.
- Testy: trieda `<Trieda>Test`, názov testu začína ID kritéria, napr. `` `K4_1_a arrival 7_40 leave 8_30 is fulfilled` ``. Testy sa nevypínajú ani nemažú.
- Formát kódu: oficiálny Kotlin style (Android Studio predvolený).

## Tajomstvá

`MAPS_API_KEY` je iba v `local.properties` (je v `.gitignore`). Nikdy ho necommitovať ani nevypisovať. V repozitári je iba `local.defaults.properties` so zástupnou hodnotou.

## Git

- Jeden krok z DESIGN.md = jeden commit, správa: `Krok N: <názov kroku>`.
- Agent necommituje, nepushuje ani nemerguje bez výslovnej žiadosti človeka.
