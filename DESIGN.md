# Routine Maker – Návrh riešenia

Vychádza zo [SPEC.md](SPEC.md). Odkazy v tvare **1.1** sú funkcie, **R1** rozhodnuté otázky, **O1** otvorené otázky a **K1.1-a** akceptačné kritériá zo špecifikácie. Pravidlá pre prácu na kóde a príkazy sú v [CLAUDE.md](CLAUDE.md).

Dokument je vstupom pre `/implement DESIGN.md <krok>` (kapitola 16).

---

## 1. Cieľ a rozsah

**Cieľ:** Android aplikácia, ktorá na základe geofencingu automaticky zaznamenáva návštevy miest a vyhodnocuje ich voči pravidlám používateľa (SPEC, funkcie 1.1 – 6.3).

**V rozsahu:** všetky funkcie 1.1 – 6.3, rozhodnuté otázky R1 – R15 a akceptačné kritériá zo SPEC.

**Mimo rozsahu:** všetko zo SPEC kapitoly 8.

**Otvorené otázky O1 – O5** sa implementujú podľa **návrhu riešenia** uvedeného v SPEC. Ak sa rozhodnutie zmení, najprv sa upraví SPEC, potom tento dokument.

## 2. Architektúra

Aplikácia má **jednu aktivitu** (Jetpack Compose) a architektúru **MVVM** s tromi vrstvami:

```mermaid
flowchart TB
    subgraph UI["UI vrstva"]
        S["Obrazovky (Compose)"] --> VM["ViewModely (StateFlow)"]
    end
    subgraph DOM["Doménová vrstva (čistý Kotlin)"]
        EV["RuleEvaluator"]
        WK["WeekCalculator"]
        RP["ReminderPolicy"]
        PV["PlaceValidator"]
    end
    subgraph DATA["Dátová vrstva"]
        PR["PlaceRepository"]
        VR["VisitRepository"]
        SR["SummaryRepository"]
        DB[("Room databáza")]
        DS[("DataStore")]
    end
    subgraph SYS["Systém Android"]
        GF["GeofencingClient"]
        AM["AlarmManager"]
        WM["WorkManager"]
    end

    VM --> PR & VR & SR
    VM --> SC["ScheduleCoordinator"]
    SR --> EV & WK
    SC --> SR & AS["AlarmScheduler"]
    SC --> RP
    PR & VR & SR --> DB
    VM --> DS
    PR -- registrácia zón --> GM["GeofenceManager"] --> GF
    GF -- ENTER / EXIT --> GR["GeofenceReceiver"] --> VR
    AS --> AM -- pripomienka, zhrnutie --> AR["AlarmReceiver"] --> NH["NotificationHelper"]
    WM -- denné uzavretie --> FW["DailyFinalizeWorker"] --> SC
    BR["BootReceiver"] --> PR & SC
```

**Rozhodnutia:**
- **Doménová logika je čistý Kotlin.** Doménové triedy pracujú s entitami a `java.time`, ale nepoužívajú `Context` ani Android API. Dajú sa preto testovať obyčajnými JVM unit testami.
- **Čas sa vždy berie z injektovaného `java.time.Clock`**, nikdy priamo cez `Instant.now()`. Testy si tak môžu nastaviť ľubovoľný čas.
- **Manuálna dependency injection** cez triedu `AppContainer`, ktorá vznikne v `Application`. Hilt by pri tejto veľkosti projektu pridal zbytočnú zložitosť.
- **Žiadny server:** všetky dáta sú v Room databáze, nastavenia v DataStore.
- **Dnešný deň sa počíta naživo** z návštev a pravidiel. **Uzavreté dni sa ukladajú** ako snímka do tabuľky `daily_result`, aby ich nezmenila neskoršia úprava pravidla (R10).

## 3. Štruktúra projektu

Android projekt je v koreni repozitára. Balík (`namespace` aj `applicationId`) je `sk.routinemaker`.

```
app/
├── schemas/                        exportované schémy Room (commitujú sa)
└── src/
    ├── main/java/sk/routinemaker/
    │   ├── RoutineMakerApp.kt      Application, vytvára AppContainer
    │   ├── AppContainer.kt         manuálna DI
    │   ├── MainActivity.kt         jediná aktivita, hostí navigáciu
    │   ├── RoutineConfig.kt        všetky konštanty zo SPEC (R1, R2, R11 – R14 …)
    │   │
    │   ├── data/
    │   │   ├── db/                 AppDatabase, Converters, *Entity, *Dao, PlaceWithRule, VisitWithPlace
    │   │   ├── repository/         PlaceRepository, VisitRepository, SummaryRepository
    │   │   └── prefs/              SettingsStore
    │   ├── domain/                 RuleEvaluator, WeekCalculator, ReminderPolicy,
    │   │                           PlaceValidator, RuleFormatter, doménové modely
    │   ├── location/               GeofenceManager, GeofenceReceiver
    │   ├── scheduling/             AlarmScheduler, AlarmReceiver, DailyFinalizeWorker, ScheduleCoordinator
    │   ├── notifications/          NotificationHelper
    │   ├── system/                 BootReceiver, PermissionChecker
    │   └── ui/
    │       ├── navigation/         NavGraph, Routes
    │       ├── theme/              Material 3 téma
    │       ├── components/         PermissionBanner, StatusChip …
    │       ├── onboarding/         OnboardingScreen + ViewModel
    │       ├── overview/           OverviewScreen (Dnes | Týždeň) + ViewModel
    │       ├── map/                MapScreen + ViewModel
    │       ├── places/             PlacesScreen, PlaceEditScreen + ViewModely
    │       └── history/            HistoryScreen + ViewModel
    ├── main/res/values/strings.xml všetky texty UI v slovenčine
    └── test/java/sk/routinemaker/  JVM unit testy (aj Robolectric)
gradle/libs.versions.toml           verzie podľa kapitoly 14
```

## 4. Dátový model

### 4.1 Prehľad

```mermaid
erDiagram
    PLACE ||--|| RULE : "má práve jedno"
    PLACE ||--o{ VISIT : "má"
    PLACE ||--o{ DAILY_RESULT : "má"

    PLACE {
        long id PK
        string name
        double latitude
        double longitude
        int radiusMeters
        long createdAt
    }
    RULE {
        long placeId PK, FK
        int arriveBefore "nullable, minúty od polnoci"
        int minDurationMinutes "nullable"
        string scheduleType "DAYS | WEEKLY_COUNT"
        int daysOfWeek "bitová maska"
        int timesPerWeek "nullable"
        bool reminderEnabled
        int reminderMinutesBefore
    }
    VISIT {
        long id PK
        long placeId FK
        long enteredAt
        long exitedAt "nullable = prebieha"
    }
    DAILY_RESULT {
        long placeId PK, FK
        string date PK
        string scheduleType
        bool scheduled
        bool qualified
        int weeklyTarget "nullable"
    }
```

Všetky cudzie kľúče majú `ON DELETE CASCADE`. Zmazanie miesta tak zmaže aj pravidlo, návštevy a výsledky (R15). Databáza má verziu **1** a `exportSchema = true`.

### 4.2 Uloženie typov (Converters)

| Typ v Kotline | Uložené v SQLite | Poznámka |
|---|---|---|
| `Instant` | `INTEGER` epoch millis (UTC) | `createdAt`, `enteredAt`, `exitedAt` |
| `LocalDate` | `TEXT` ISO `2026-10-20` | Lexikálne poradie = časové poradie. |
| `LocalTime` | `INTEGER` minúty od polnoci | `arriveBefore`, napr. 8:00 = 480 |
| `Set<DayOfWeek>` | `INTEGER` bitová maska | Po = bit 0 … Ne = bit 6 |
| `ScheduleType` | `TEXT` názov enumu | Room ho podporuje natívne. |

Dni a časy sa počítajú v **časovej zóne telefónu** (`ZoneId` z `Clock`), týždeň začína **pondelkom**.

### 4.3 Entity

```kotlin
enum class ScheduleType { DAYS, WEEKLY_COUNT }   // plán A, plán B (R6)

@Entity(tableName = "place")
data class PlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,                              // neprázdny (K1.1-b)
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int = RoutineConfig.RADIUS_DEFAULT,   // R13
    val createdAt: Instant,
)

@Entity(
    tableName = "rule",
    foreignKeys = [ForeignKey(entity = PlaceEntity::class, parentColumns = ["id"],
                              childColumns = ["placeId"], onDelete = ForeignKey.CASCADE)],
)
data class RuleEntity(
    @PrimaryKey val placeId: Long,
    val arriveBefore: LocalTime?,                  // null = bez času (R4)
    val minDurationMinutes: Int?,                  // null = bez dĺžky (R4)
    val scheduleType: ScheduleType,
    val daysOfWeek: Set<DayOfWeek>,                // plán A, neprázdne
    val timesPerWeek: Int?,                        // plán B, 1 – 7
    val reminderEnabled: Boolean = true,
    val reminderMinutesBefore: Int = RoutineConfig.REMINDER_DEFAULT_MINUTES,
)

@Entity(
    tableName = "visit",
    foreignKeys = [ForeignKey(entity = PlaceEntity::class, parentColumns = ["id"],
                              childColumns = ["placeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("placeId"), Index("enteredAt")],
)
data class VisitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val placeId: Long,
    val enteredAt: Instant,
    val exitedAt: Instant?,                        // null = prebieha; max. jedna otvorená na miesto
)

@Entity(
    tableName = "daily_result",
    primaryKeys = ["placeId", "date"],
    foreignKeys = [ForeignKey(entity = PlaceEntity::class, parentColumns = ["id"],
                              childColumns = ["placeId"], onDelete = ForeignKey.CASCADE)],
)
data class DailyResultEntity(
    val placeId: Long,
    val date: LocalDate,
    val scheduleType: ScheduleType,                // kópia z pravidla v ten deň
    val scheduled: Boolean,                        // plán A: vybraný deň; plán B: vždy false
    val qualified: Boolean,                        // existovala platná návšteva (R5, R7)
    val weeklyTarget: Int?,                        // kópia timesPerWeek (plán B)
)

data class PlaceWithRule(
    @Embedded val place: PlaceEntity,
    @Relation(parentColumn = "id", entityColumn = "placeId") val rule: RuleEntity,
)

data class VisitWithPlace(
    @Embedded val visit: VisitEntity,
    val placeName: String,
)
```

### 4.4 DataStore (nastavenia)

| Kľúč | Typ | Účel |
|---|---|---|
| `onboardingCompleted` | Boolean | Onboarding iba pri prvom spustení (K6.1-a). |
| `lastFinalizedDate` | String (ISO) | Posledný uzavretý deň, slúži na dobehnutie vynechaných dní. |

## 5. Rozhrania (signatúry)

Signatúry sú záväzné. Implementácia ich môže rozšíriť iba o súkromné (`private`) pomocné funkcie. Ak treba verejné rozhranie zmeniť, najprv sa upraví tento dokument.

**Kapitola 5 popisuje konečný stav po kroku 7.** Niektoré triedy vznikajú postupne, pretože ich závislosti pribúdajú až v neskorších krokoch (kapitola 16). Pre ne platí táto tabuľka. Parameter alebo funkcia, ktorá podľa tabuľky ešte nemá existovať, **nie je odchýlka, ak chýba**. Je odchýlkou, ak pribudne skôr. Všetky ostatné triedy majú od kroku, v ktorom vznikajú, rovno konečnú signatúru.

| Trieda | Vzniká v kroku | Stav po vzniku | Doplní sa v kroku 5 | Doplní sa v kroku 6 | Doplní sa v kroku 7 |
|---|---|---|---|---|---|
| `PlaceRepository` | 2 | konštruktor `(db, clock)`. Funkcie `observePlaces`, `getPlace`, `canAddPlace`, `savePlace`, `deletePlace` bez práce so zónami. | parametre `geofenceManager`, `visitRepository`, funkcia `reRegisterAll()`. `savePlace` registruje zónu a volá `closeOpen`, `deletePlace` odregistruje zónu. | – | parameter `alarmScheduler`, `deletePlace` volá `cancelReminder` |
| `BootReceiver` | 5 | volá iba `reRegisterAll()` | – | volá aj `catchUp()` | – |
| `ScheduleCoordinator` | 6 | konštruktor bez `alarmScheduler`. Iba `catchUp()`, ktorý robí `finalizeUpTo(včera)`. | – | – | parameter `alarmScheduler`, funkcia `rescheduleToday()`, `catchUp()` volá aj `rescheduleToday()` a `scheduleDailySummary()` |
| `PlaceEditViewModel.save()` | 2 | uloží cez `PlaceRepository` | – | – | po uložení volá `rescheduleToday()` |
| `OverviewViewModel` | 4 | stav `permissions`, akcia `refreshPermissions()` (banner) | – | stav `today`, `week`, `weekStart`, akcie `previousWeek()`, `nextWeek()` | – |
| `PermissionStatus` | 4 | polia `fineLocation`, `backgroundLocation`, `notifications`, `locationEnabled` | – | – | pole `exactAlarms` |

### 5.1 Konštanty

```kotlin
object RoutineConfig {
    val MIN_VISIT: Duration = Duration.ofMinutes(5)              // R1
    val MERGE_WINDOW: Duration = Duration.ofMinutes(10)          // R2
    const val RADIUS_MIN = 100                                   // R13
    const val RADIUS_MAX = 500
    const val RADIUS_DEFAULT = 150
    const val MAX_PLACES = 100                                   // R14
    const val MIN_DURATION_MIN = 5                               // K2.2-a
    const val MIN_DURATION_MAX = 600
    const val TIMES_PER_WEEK_MIN = 1                             // K2.3-a
    const val TIMES_PER_WEEK_MAX = 7
    const val REMINDER_MIN_MINUTES = 5                           // R11
    const val REMINDER_MAX_MINUTES = 120
    const val REMINDER_DEFAULT_MINUTES = 30
    val DAILY_SUMMARY_TIME: LocalTime = LocalTime.of(21, 0)      // R12
    val ALARM_WINDOW: Duration = Duration.ofMinutes(10)          // 6.5, náhrada bez presných alarmov
    val FORGOTTEN_VISIT_CLOSE: LocalTime = LocalTime.of(23, 59)  // O2
}
```

### 5.2 DAO

```kotlin
@Dao
interface PlaceDao {
    @Transaction @Query("SELECT * FROM place ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<PlaceWithRule>>

    @Transaction @Query("SELECT * FROM place ORDER BY name COLLATE NOCASE")
    suspend fun getAll(): List<PlaceWithRule>

    @Transaction @Query("SELECT * FROM place WHERE id = :id")
    suspend fun getById(id: Long): PlaceWithRule?

    @Query("SELECT COUNT(*) FROM place")
    suspend fun count(): Int

    @Insert suspend fun insertPlace(place: PlaceEntity): Long
    @Update suspend fun updatePlace(place: PlaceEntity)
    @Upsert suspend fun upsertRule(rule: RuleEntity)

    @Query("DELETE FROM place WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface VisitDao {
    @Query("SELECT * FROM visit WHERE placeId = :placeId AND exitedAt IS NULL LIMIT 1")
    suspend fun getOpen(placeId: Long): VisitEntity?

    @Query("SELECT * FROM visit WHERE placeId = :placeId ORDER BY enteredAt DESC LIMIT 1")
    suspend fun getLast(placeId: Long): VisitEntity?

    @Query("SELECT * FROM visit WHERE placeId = :placeId AND enteredAt >= :from AND enteredAt < :to ORDER BY enteredAt")
    suspend fun getForPlaceBetween(placeId: Long, from: Instant, to: Instant): List<VisitEntity>

    @Query("SELECT * FROM visit WHERE enteredAt >= :from AND enteredAt < :to ORDER BY enteredAt")
    fun observeBetween(from: Instant, to: Instant): Flow<List<VisitEntity>>

    @Query("""SELECT visit.*, place.name AS placeName FROM visit
              JOIN place ON place.id = visit.placeId
              WHERE enteredAt >= :from AND enteredAt < :to ORDER BY enteredAt DESC""")
    fun observeWithPlaceBetween(from: Instant, to: Instant): Flow<List<VisitWithPlace>>

    @Query("SELECT * FROM visit WHERE exitedAt IS NULL AND enteredAt < :before")
    suspend fun getOpenStartedBefore(before: Instant): List<VisitEntity>

    @Insert suspend fun insert(visit: VisitEntity): Long
    @Update suspend fun update(visit: VisitEntity)
    @Delete suspend fun delete(visit: VisitEntity)
}

@Dao
interface DailyResultDao {
    @Upsert suspend fun upsertAll(results: List<DailyResultEntity>)

    @Query("SELECT * FROM daily_result WHERE date >= :from AND date <= :to")
    fun observeBetween(from: LocalDate, to: LocalDate): Flow<List<DailyResultEntity>>

    @Query("SELECT * FROM daily_result WHERE date >= :from AND date <= :to")
    suspend fun getBetween(from: LocalDate, to: LocalDate): List<DailyResultEntity>
}

@Database(entities = [PlaceEntity::class, RuleEntity::class, VisitEntity::class, DailyResultEntity::class],
          version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun placeDao(): PlaceDao
    abstract fun visitDao(): VisitDao
    abstract fun dailyResultDao(): DailyResultDao
}
```

### 5.3 Doména (čistý Kotlin)

```kotlin
enum class DayStatus { FULFILLED, PENDING, MISSED, NOT_SCHEDULED }   // R8

data class DayEvaluation(val status: DayStatus, val qualified: Boolean)

object RuleEvaluator {
    /** R5. Príchod presne v čase arriveBefore sa ráta ako včas. Dĺžka prebiehajúcej návštevy = now − enteredAt. */
    fun isQualifying(rule: RuleEntity, visit: VisitEntity, now: Instant, zone: ZoneId): Boolean

    /**
     * R3 – R8, algoritmus v kapitole 7.
     * [visitsThatDay] = návštevy miesta, ktoré začali v deň [date].
     */
    fun evaluate(rule: RuleEntity, date: LocalDate, visitsThatDay: List<VisitEntity>,
                 now: Instant, zone: ZoneId): DayEvaluation
}

data class PlaceWeek(
    val placeId: Long,
    val placeName: String,
    val days: Map<LocalDate, DayStatus>,   // Po – Ne, pre bodky v UI
    val fulfilled: Int,
    val required: Int,
) {
    val percent: Int? get() = if (required == 0) null else (fulfilled * 100.0 / required).roundToInt()
}

data class WeekSummary(
    val weekStart: LocalDate,
    val places: List<PlaceWeek>,
    val totalPercent: Int?,                // null, ak nič nie je požadované
)

object WeekCalculator {
    /** Pondelok týždňa, do ktorého patrí [date]. */
    fun weekStartOf(date: LocalDate): LocalDate

    /**
     * R9. [results] obsahuje uzavreté dni z DB a pre dnešok výsledok vypočítaný naživo,
     * [todayStatuses] sú dnešné stavy (kvôli pravidlu „dnešok iba ak je rozhodnutý“).
     */
    fun summarize(weekStart: LocalDate, today: LocalDate, places: List<PlaceWithRule>,
                  results: List<DailyResultEntity>, todayStatuses: Map<Long, DayStatus>,
                  zone: ZoneId): WeekSummary
}

object ReminderPolicy {
    /** R11. Čas pripomienky v deň [date], alebo null, ak sa v ten deň nepripomína. */
    fun reminderTime(rule: RuleEntity, date: LocalDate, qualifiedDaysThisWeek: Int): LocalTime?

    /** R11. Kontrola tesne pred zobrazením notifikácie. */
    fun shouldNotify(rule: RuleEntity, date: LocalDate, qualifiedDaysThisWeek: Int,
                     today: DayEvaluation, isInside: Boolean): Boolean
}

enum class ValidationError {
    NAME_BLANK, RADIUS_OUT_OF_RANGE, MIN_DURATION_OUT_OF_RANGE, NO_DAYS_SELECTED,
    TIMES_PER_WEEK_OUT_OF_RANGE, REMINDER_OUT_OF_RANGE,
}

object PlaceValidator {
    /** K1.1-b, K1.2-a, K2.2-a, K2.3-a, R11. Prázdna množina = dá sa uložiť. */
    fun validate(place: PlaceEntity, rule: RuleEntity): Set<ValidationError>
}

object RuleFormatter {
    /** K1.3-a, napr. „pred 8:00 · 45 min · Po, St, Pi“ alebo „3× týždenne“. */
    fun summary(rule: RuleEntity): String
}
```

`RuleFormatter` je jediná doménová trieda s textami. Skratky dní a formát sú v nej pevne po slovensky, aby sa dala testovať bez `Context`.

### 5.4 Repozitáre

```kotlin
class PlaceLimitReachedException : Exception()

class PlaceRepository(
    private val db: AppDatabase,
    private val geofenceManager: GeofenceManager,
    private val alarmScheduler: AlarmScheduler,
    private val visitRepository: VisitRepository,
    private val clock: Clock,
) {
    fun observePlaces(): Flow<List<PlaceWithRule>>
    suspend fun getPlace(id: Long): PlaceWithRule?
    suspend fun canAddPlace(): Boolean                         // R14

    /**
     * Nové miesto (place.id == 0) alebo úprava. Place + rule v jednej transakcii,
     * potom registrácia zóny. Ak sa zmenila poloha alebo polomer, najprv
     * visitRepository.closeOpen(placeId). Pri novom mieste nad limitom PlaceLimitReachedException.
     * @return id miesta
     */
    suspend fun savePlace(place: PlaceEntity, rule: RuleEntity): Long

    /** Odregistruje zónu, zruší pripomienku, zmaže miesto (kaskáda, R15). */
    suspend fun deletePlace(id: Long)

    /** Odstráni a znova pridá všetky zóny (reštart, udelenie povolenia). */
    suspend fun reRegisterAll(): Result<Unit>
}

class VisitRepository(private val dao: VisitDao, private val clock: Clock) {
    /** Kapitola 6.2: ignoruje duplicitu, zlúči do MERGE_WINDOW (R2), inak vytvorí návštevu. */
    suspend fun onEnter(placeId: Long, at: Instant)

    /** Kapitola 6.2: uzavrie otvorenú návštevu, kratšiu ako MIN_VISIT zmaže (R1). */
    suspend fun onExit(placeId: Long, at: Instant)

    /**
     * Uzavrie prípadnú otvorenú návštevu časom clock.instant(), napr. pri zmene zóny.
     * Rovnako ako onExit: ak je kratšia ako MIN_VISIT, zmaže ju (R1).
     */
    suspend fun closeOpen(placeId: Long)

    /**
     * O2: otvorené návštevy, ktoré začali v deň [date] alebo skôr, uzavrie o FORGOTTEN_VISIT_CLOSE dňa začiatku.
     * R1 sa tu neuplatňuje (návšteva sa nemaže). Platí aj pre návštevu, ktorá ešte trvá cez polnoc –
     * uzavrie sa o 23:59 dňa začiatku a pokračovanie po polnoci sa nezapíše. Je to zámer.
     */
    suspend fun closeForgotten(date: LocalDate)

    suspend fun isInside(placeId: Long): Boolean
    fun observeHistory(from: LocalDate, to: LocalDate): Flow<List<VisitWithPlace>>
}

data class TodayItem(
    val place: PlaceEntity,
    val rule: RuleEntity,
    val evaluation: DayEvaluation,
    val qualifiedDaysThisWeek: Int,        // pre plán B „2 / 3“
    val isInside: Boolean,                 // „práve tu“
)

class SummaryRepository(
    private val db: AppDatabase,
    private val visitRepository: VisitRepository,          // tá istá inštancia z AppContainer
    private val settings: SettingsStore,
    private val clock: Clock,
) {
    /** 4.1. Počíta sa naživo a prepočítava sa aj každú minútu (ticker), lebo stav závisí od času. */
    fun observeToday(): Flow<List<TodayItem>>
    suspend fun getToday(): List<TodayItem>

    /** 4.2. Uzavreté dni z daily_result + dnešok naživo, cez WeekCalculator. */
    fun observeWeek(weekStart: LocalDate): Flow<WeekSummary>

    /** Platné dni miesta v týždni dňa [date] vrátane dneška. */
    suspend fun qualifiedDaysThisWeek(placeId: Long, date: LocalDate): Int

    /** Kapitola 6.4: uzavrie všetky dni od lastFinalizedDate + 1 po [date] vrátane. Idempotentné. */
    suspend fun finalizeUpTo(date: LocalDate)
}
```

### 5.5 Systémové služby

```kotlin
class SettingsStore(context: Context) {
    val onboardingCompleted: Flow<Boolean>
    suspend fun setOnboardingCompleted()
    suspend fun getLastFinalizedDate(): LocalDate?
    suspend fun setLastFinalizedDate(date: LocalDate)
}

data class PermissionStatus(
    val fineLocation: Boolean,
    val backgroundLocation: Boolean,
    val notifications: Boolean,            // na Android < 13 vždy true
    val locationEnabled: Boolean,          // poloha telefónu zapnutá
    val exactAlarms: Boolean,              // AlarmManager.canScheduleExactAlarms(); na Android < 12 vždy true
) {
    val trackingReady: Boolean get() = fineLocation && backgroundLocation && locationEnabled
}

class PermissionChecker(private val context: Context) {
    fun current(): PermissionStatus
}

class GeofenceManager(private val context: Context) {
    suspend fun register(place: PlaceEntity): Result<Unit>   // ENTER | EXIT, initialTrigger ENTER, NEVER_EXPIRE
    suspend fun unregister(placeId: Long)
    suspend fun replaceAll(places: List<PlaceEntity>): Result<Unit>

    companion object {
        fun requestId(placeId: Long): String = "place-$placeId"
        fun placeIdOf(requestId: String): Long?
    }
}

class AlarmScheduler(private val context: Context, private val clock: Clock) {
    fun scheduleReminder(placeId: Long, at: ZonedDateTime)   // kapitola 6.5, requestCode = placeId
    fun cancelReminder(placeId: Long)
    fun scheduleDailySummary()                               // najbližšie DAILY_SUMMARY_TIME, kapitola 6.5
}

class ScheduleCoordinator(
    private val placeRepository: PlaceRepository,
    private val summaryRepository: SummaryRepository,
    private val alarmScheduler: AlarmScheduler,
    private val settings: SettingsStore,
    private val clock: Clock,
) {
    /** Pre každé miesto zruší a podľa ReminderPolicy.reminderTime znova nastaví dnešnú pripomienku. */
    suspend fun rescheduleToday()

    /** finalizeUpTo(včera) + rescheduleToday() + scheduleDailySummary(). Pri štarte, po reštarte, z workera. */
    suspend fun catchUp()
}

class NotificationHelper(private val context: Context) {
    fun createChannels()                                     // „reminders“, „summaries“
    fun showReminder(place: PlaceEntity, arriveBefore: LocalTime)
    fun showDailySummary(fulfilled: Int, total: Int)          // total == 0 → „Dnes nič naplánované“
}
```

### 5.6 Komponenty v manifeste

| Komponent | Typ | Intent / spúšťač | Čo urobí |
|---|---|---|---|
| `GeofenceReceiver` | BroadcastReceiver (nie exportovaný) | PendingIntent z `GeofenceManager` | Cez `goAsync()` zavolá `onEnter` / `onExit` s časom z `triggeringLocation.time`. |
| `AlarmReceiver` | BroadcastReceiver (nie exportovaný) | `sk.routinemaker.action.REMINDER` (extra `placeId`), `sk.routinemaker.action.DAILY_SUMMARY` | Overí `ReminderPolicy.shouldNotify` a zobrazí pripomienku, alebo zobrazí zhrnutie a naplánuje ďalšie. |
| `BootReceiver` | BroadcastReceiver (exportovaný) | `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED` | `reRegisterAll()` + `catchUp()`. |
| `DailyFinalizeWorker` | CoroutineWorker | Unikátna periodická práca `daily-finalize`, 24 h, `KEEP` | `catchUp()`. |

### 5.7 ViewModely

| ViewModel | Vstupy | Stav (StateFlow) | Akcie |
|---|---|---|---|
| `OnboardingViewModel` | – | `step: Int`, `permissions: PermissionStatus` | `next()`, `refreshPermissions()`, `finish()` |
| `OverviewViewModel` | – | `today: List<TodayItem>`, `week: WeekSummary`, `weekStart: LocalDate`, `permissions: PermissionStatus` | `previousWeek()`, `nextWeek()`, `refreshPermissions()` |
| `MapViewModel` | – | `places: List<PlaceWithRule>`, `canAddPlace: Boolean` | – |
| `PlacesViewModel` | – | `places: List<Pair<PlaceWithRule, String>>` (miesto + `RuleFormatter.summary`) | – |
| `PlaceEditViewModel` | `placeId: Long?` alebo `lat`, `lng` | `form: PlaceForm`, `errors: Set<ValidationError>`, `saved: Boolean` | `update(form)`, `save()`, `delete()` |
| `HistoryViewModel` | – | `days: List<Pair<LocalDate, List<VisitWithPlace>>>` | `loadOlder()` (po 14 dňoch) |

`PlaceForm` je dátová trieda so všetkými poľami formulára. `save()` z nej vytvorí `PlaceEntity` + `RuleEntity`, zavolá `PlaceValidator`, `PlaceRepository.savePlace()` a nakoniec `ScheduleCoordinator.rescheduleToday()`.

## 6. Kľúčové toky

### 6.1 Pridanie miesta (1.1, 1.2, 2.x)

```mermaid
sequenceDiagram
    actor U as Používateľ
    participant M as MapScreen
    participant E as PlaceEditViewModel
    participant R as PlaceRepository
    participant G as GeofenceManager
    participant C as ScheduleCoordinator

    U->>M: dlhé podržanie na mape
    M->>E: otvor formulár (lat, lng)
    U->>E: názov, polomer, pravidlo
    E->>E: PlaceValidator.validate
    E->>R: savePlace(place, rule)
    R->>R: insert place + rule (transakcia)
    R->>G: register(place)
    E->>C: rescheduleToday()
    E-->>M: späť, nová značka a kruh
```

### 6.2 Vstup do zóny a odchod zo zóny (3.1, R1, R2)

**`onEnter(placeId, at)`:**
1. Ak má miesto otvorenú návštevu → koniec (duplicitná udalosť).
2. Ak posledná návšteva skončila a `at − exitedAt ≤ MERGE_WINDOW` → `exitedAt = null` (R2).
3. Inak sa vloží nová návšteva `enteredAt = at`.

**`onExit(placeId, at)`:**
1. Ak miesto nemá otvorenú návštevu → koniec.
2. `exitedAt = at`.
3. Ak `exitedAt − enteredAt < MIN_VISIT` → návšteva sa zmaže (R1).

Ako `at` sa použije čas polohy z udalosti, nie čas spracovania. Oneskorené doručenie tak neskreslí dĺžku pobytu.

### 6.3 Reštart telefónu a aktualizácia aplikácie (3.2)

Systém po reštarte zabudne zóny aj alarmy. `BootReceiver` preto zavolá `PlaceRepository.reRegisterAll()` a `ScheduleCoordinator.catchUp()`.

### 6.4 Denné uzavretie (4.1, 4.2, R10, O2)

`ScheduleCoordinator.catchUp()` volajú `DailyFinalizeWorker` (raz denne), `MainActivity` pri štarte a `BootReceiver`. `finalizeUpTo(včera)`:

1. `from = lastFinalizedDate + 1` (ak chýba, deň vytvorenia najstaršieho miesta).
2. Pre každý deň `D` od `from` po `včera`:
   1. `VisitRepository.closeForgotten(D)` (O2),
   2. pre každé miesto vytvoreného najneskôr v deň `D`: `RuleEvaluator.evaluate(...)` → `DailyResultEntity`,
   3. `upsertAll` a `setLastFinalizedDate(D)`.

Operácia je idempotentná. Vďaka dobiehaniu nevadí, ak sa worker oneskorí alebo bol telefón vypnutý.

**Zmena plánu počas týždňa (napr. z A na B).** Každý uzavretý deň má v `DailyResultEntity` vlastnú kópiu typu plánu a cieľa (R10). `WeekCalculator` preto hodnotí každý deň podľa pravidla, ktoré v ten deň platilo: dni s plánom A sa pripočítajú do „naplánované / splnené“ (R9, plán A), dni s plánom B do počtu platných návštev a k požadovaným sa pripočíta posledný známy týždenný cieľ (dnešné pravidlo, inak posledný uložený `weeklyTarget`).

### 6.5 Pripomienka (5.1, 5.2, R11)

1. `rescheduleToday()` pre každé miesto zruší starý alarm. Ak `ReminderPolicy.reminderTime(...)` vráti čas, ktorý dnes ešte neuplynul, nastaví nový.
2. Spôsob nastavenia alarmu (platí pre pripomienky aj zhrnutie):
   - ak `AlarmManager.canScheduleExactAlarms()` (povolenie „Budíky a pripomienky“, `SCHEDULE_EXACT_ALARM`) → `setExactAndAllowWhileIdle(RTC_WAKEUP, at)`. Príde presne aj v úspornom režime,
   - inak → `setWindow(RTC_WAKEUP, at, ALARM_WINDOW)`, okno 10 minút. Mimo úsporného režimu príde do 10 minút, v úspornom režime sa môže oneskoriť. Aplikácia v tom prípade ukáže banner (kapitola 11).
   - **Nepoužíva sa `setAndAllowWhileIdle`.** Overené v kroku 7: systém mu dáva okno až 75 % času do alarmu, najviac 1 hodinu (zhrnutie o 21:00 prišlo o 22:00, pripomienka prišla až po čase príchodu a už sa nezobrazila). To porušuje K4.3-a a K5.1-a.
   - `USE_EXACT_ALARM` sa nepoužíva, Google Play ho povoľuje iba budíkom a kalendárom.
3. `AlarmReceiver` znova overí `ReminderPolicy.shouldNotify(...)` (používateľ mohol medzitým prísť) a až potom zobrazí notifikáciu.
4. Pripomienka, ktorej čas by vyšiel pred polnocou toho dňa (napr. príchod 0:10 a pripomienka 30 minút vopred), sa nenastaví (`reminderTime` vráti `null`). Je to zámer.
5. Keď používateľ udelí `SCHEDULE_EXACT_ALARM`, `MainActivity` pri `ON_RESUME` zistí zmenu `exactAlarms` z `false` na `true` a zavolá `ScheduleCoordinator.catchUp()`, ktorý alarmy nastaví znova, už presne.

### 6.6 Denné zhrnutie (4.3, R12)

Alarm na `DAILY_SUMMARY_TIME` (spôsob nastavenia podľa 6.5). `AlarmReceiver` najprv naplánuje alarm na ďalší deň, potom zavolá `SummaryRepository.getToday()`. Ak neexistuje žiadne miesto, nezobrazí nič (R12). Inak ako `total` ráta položky so stavom iným ako `NOT_SCHEDULED`, ako `fulfilled` tie so stavom `FULFILLED` a zobrazí „Dnes X z Y ✓“, pri `total == 0` „Dnes nič naplánované“.

## 7. Algoritmus vyhodnotenia dňa (RuleEvaluator.evaluate)

Vstup: pravidlo, deň `D`, návštevy miesta začínajúce v deň `D` (R3), `now`, `zone`.

1. `qualified` = existuje návšteva, pre ktorú platí `isQualifying` (R5). Ráta sa najviac jedna (R7).
2. **Plán B:** `qualified` → `FULFILLED`, inak `NOT_SCHEDULED` (R8).
3. **Plán A**, `D` nie je v `daysOfWeek` → `NOT_SCHEDULED`.
4. **Plán A**, `qualified` → `FULFILLED`.
5. **Plán A**, `PENDING`, ak platí aspoň jedno:
   - existuje prebiehajúca návšteva, ktorá splnila podmienku času príchodu a dobieha jej iba dĺžka,
   - `arriveBefore` je nastavené a `now` je pred `D` + `arriveBefore`,
   - `arriveBefore` nie je nastavené a `now` je pred koncom dňa `D`.
6. Inak → `MISSED`.

Mapovanie uložených dní na stav pre bodky v týždni: plán A `scheduled && qualified` → `FULFILLED`, `scheduled && !qualified` → `MISSED`, `!scheduled` → `NOT_SCHEDULED`. Plán B `qualified` → `FULFILLED`, inak `NOT_SCHEDULED`.

## 8. Práca na pozadí

| Čo | Mechanizmus | Kedy | Prečo tento mechanizmus |
|---|---|---|---|
| Zaznamenávanie návštev | Geofencing API → `GeofenceReceiver` | Pri vstupe do zóny a odchode | Systém sleduje polohu úsporne, aplikácia nemusí bežať. |
| Uzavretie dní | WorkManager, periodicky 24 h | Krátko po polnoci a pri spustení aplikácie | Nezáleží na presnom čase, dôležité je, že sa to stane. |
| Pripomienky | AlarmManager (`setExactAndAllowWhileIdle`, bez povolenia `setWindow`, kapitola 6.5) | Pred časom príchodu | Viazané na konkrétny čas, SPEC vyžaduje ± 15 min. |
| Denné zhrnutie | AlarmManager (ako pripomienky) | 21:00 | Viazané na konkrétny čas, SPEC vyžaduje ± 15 min. |
| Obnova po reštarte | `BootReceiver` | `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED` | Systém po reštarte zabudne zóny aj alarmy. |

## 9. Notifikácie

| Kanál | Dôležitosť | Obsah | Kliknutie otvorí |
|---|---|---|---|
| `reminders` – „Pripomienky“ | vysoká | nadpis = názov miesta, text „Príchod do 8:00 – ešte tam nie si“ | detail miesta |
| `summaries` – „Zhrnutia“ | predvolená | nadpis „Denné zhrnutie“, text „Dnes 2 z 3 ✓“, pri `total == 0` „Dnes nič naplánované“ | obrazovku Dnes |

Názov miesta sa nevkladá do vety s predložkou („v Gym“), lebo by mal nesprávny pád.

ID notifikácie pripomienky = `placeId`, takže nová pripomienka pre to isté miesto nahradí starú. Zhrnutie má pevné ID `0`.

## 10. Obrazovky a navigácia

Navigácia používa Navigation Compose s **textovými trasami** (bez kotlinx-serialization):

| Trasa | Obrazovka |
|---|---|
| `onboarding` | Onboarding |
| `overview` | Prehľad (Dnes / Týždeň) – štartovacia, ak je onboarding hotový |
| `map` | Mapa |
| `places` | Miesta |
| `history` | História |
| `place/edit?placeId={placeId}&lat={lat}&lng={lng}` | Úprava miesta (nové: `lat` + `lng`, existujúce: `placeId`) |

```mermaid
flowchart LR
    ON["Onboarding<br/>(iba prvé spustenie)"] --> OV
    subgraph BN["Spodná navigácia"]
        OV["Prehľad<br/>(Dnes | Týždeň)"]
        MAP["Mapa"]
        PL["Miesta"]
        HI["História"]
    end
    MAP -- dlhé podržanie --> ED["Úprava miesta<br/>+ pravidlo"]
    MAP -- klik na značku --> ED
    PL -- klik --> ED
    PL -- tlačidlo + --> MAP
    OV -- klik na pravidlo --> ED
```

| Obrazovka | Funkcie | Obsah |
|---|---|---|
| **Onboarding** | 6.1, 6.2 | 4 kroky: čo aplikácia robí → poloha → poloha na pozadí → notifikácie. Každý krok sa dá preskočiť. |
| **Prehľad – Dnes** | 4.1, 6.3 | Karty pravidiel so stavom, pri pláne B „2 / 3“, „práve tu“. Banner, ak `!trackingReady`. |
| **Prehľad – Týždeň** | 4.2 | Pre každé miesto 7 bodiek Po – Ne a percento, hore celkové percento. Šípky na iné týždne. |
| **Mapa** | 1.1, 1.2 | Značky a kruhy zón. Kamera na aktuálnu polohu, ak je povolená, inak na Slovensko (48.67, 19.70). |
| **Miesta** | 1.3 | Zoznam s názvom a `RuleFormatter.summary` (K1.3-a). |
| **Úprava miesta** | 1.2, 1.4, 2.1 – 2.3, 5.2 | Malá mapa s kruhom, názov, posuvník polomeru, čas príchodu, min. dĺžka, plán A/B, pripomienka, Zmazať s potvrdením. |
| **História** | 3.3 | Návštevy podľa dní, najnovšie hore, „práve tu“ pri prebiehajúcej. |

## 11. Povolenia

| Povolenie | Na čo | Kedy sa žiada |
|---|---|---|
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | poloha, mapa | Onboarding, krok 2 |
| `ACCESS_BACKGROUND_LOCATION` | geofencing na pozadí | Onboarding, krok 3 – presmerovanie do nastavení (Android 11+) |
| `POST_NOTIFICATIONS` | pripomienky a zhrnutia | Onboarding, krok 4 (Android 13+) |
| `SCHEDULE_EXACT_ALARM` | presné pripomienky a zhrnutie (6.5) | Android 12+: v manifeste. Na Android 14+ je pri novej inštalácii vypnuté, používateľ ho zapne cez banner na Prehľade (`Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM`). |
| `RECEIVE_BOOT_COMPLETED` | obnova po reštarte | iba v manifeste |
| `INTERNET` | mapové podklady | iba v manifeste |

`MainActivity` pri každom `ON_RESUME` zavolá `PermissionChecker.current()`:
- ak je `trackingReady == true` a predchádzajúci známy stav bol `false` **alebo ešte žiadny** (prvá kontrola po spustení), zavolá `PlaceRepository.reRegisterAll()` (K6.3-b). Pri prvej kontrole sa tak zóny obnovia aj vtedy, ak ich systém medzičasom zahodil,
- ak `exactAlarms` prejde z `false` na `true`, zavolá `ScheduleCoordinator.catchUp()` (6.5).

Prehľad zobrazí banner „Pripomienky môžu meškať – povoľ Budíky a pripomienky“ s tlačidlom do nastavení, ak `!exactAlarms`. Banner o polohe (`!trackingReady`) má prednosť, ak chýbajú obe.

## 12. Hraničné stavy

| Situácia | Správanie |
|---|---|
| Chýba poloha na pozadí | `register` vráti chybu, miesto sa uloží, zobrazí sa banner. Dni sa vyhodnocujú normálne, teda ako nesplnené (O1). |
| Dosiahnutý limit 100 miest | `canAddPlace() == false`: dlhé podržanie na mape zobrazí Snackbar s vysvetlením (R14). |
| Registrácia zóny zlyhá (napr. vypnutá poloha) | Miesto sa uloží, chyba sa zaloguje. Opätovná registrácia prebehne pri `trackingReady`. |
| Úprava polohy alebo polomeru počas prebiehajúcej návštevy | `closeOpen(placeId)` a nová registrácia s `initialTrigger = ENTER`. Ak je používateľ stále v zóne, príde ENTER do 10 minút a zlúčením (R2) návšteva pokračuje. |
| Zmena časovej zóny alebo letný čas | Ukladá sa UTC, deň sa určuje až pri vyhodnotení v aktuálnej zóne. |
| Bez internetu | Mapa nezobrazí podklady, ostatné funguje. |
| Chýba Maps API kľúč | Mapa je sivá, ostatné funguje. Unit testy kľúč nepotrebujú. |

## 13. Riziká

| Riziko | Dopad | Zmiernenie |
|---|---|---|
| Geofence udalosti chodia oneskorene alebo vôbec (úspora batérie u Xiaomi, Samsung, Huawei) | Chýbajúce alebo skrátené návštevy | Zlúčenie R2, čas z polohy udalosti (6.2), overenie na reálnom telefóne v kroku 5. Návod na vypnutie optimalizácie batérie v README. |
| Používateľ nepovolí „Povoliť vždy“ | Aplikácia nič nezaznamená | Onboarding s vysvetlením (6.1), trvalý banner (6.3). |
| Chyby v práci s časom (polnoc, letný čas, týždeň) | Nesprávne vyhodnotenie | Injektovaný `Clock`, všetka logika v čistých triedach s unit testami na hraničné časy. |
| Alarmy oneskorené úsporným režimom | Pripomienka alebo zhrnutie príde neskôr, pripomienka sa môže úplne vynechať | Presné alarmy s povolením `SCHEDULE_EXACT_ALARM`, bez neho `setWindow` s 10-minútovým oknom a banner (6.5, 11). |
| Zmena schémy databázy počas vývoja | Pád aplikácie po aktualizácii | Schéma sa exportuje. Kým aplikácia nie je vydaná, zmena schémy = zvýšenie verzie + odinštalovanie na zariadení. |
| Nekompatibilné verzie knižníc | Projekt sa nezostaví | Pevné verzie v kapitole 14, mení sa iba vedome a naraz. |

## 14. Verzie a konfigurácia

Pevné verzie pre `gradle/libs.versions.toml`. Mení sa iba vedome, naraz v tomto dokumente aj v `libs.versions.toml`.

| Položka | Verzia |
|---|---|
| JDK (Gradle) | 17 |
| Gradle wrapper | 8.14.3 |
| Android Gradle Plugin | 8.11.1 |
| Kotlin (+ Compose compiler plugin) | 2.2.0 |
| KSP | 2.2.0-2.0.2 |
| `compileSdk` / `targetSdk` / `minSdk` | 36 / 36 / 29 |
| Compose BOM (`androidx.compose:compose-bom`) | 2025.06.00 |
| `androidx.core:core-ktx` | 1.16.0 |
| `androidx.activity:activity-compose` | 1.10.1 |
| `androidx.lifecycle:lifecycle-*` (runtime-compose, viewmodel-compose) | 2.9.1 |
| `androidx.navigation:navigation-compose` | 2.9.0 |
| `androidx.room:room-runtime`, `room-ktx`, `room-compiler` | 2.7.2 |
| `androidx.work:work-runtime-ktx` | 2.10.2 |
| `androidx.datastore:datastore-preferences` | 1.1.7 |
| `com.google.android.gms:play-services-location` | 21.3.0 |
| `com.google.maps.android:maps-compose` | 6.6.0 |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` / `-test` | 1.10.2 |
| Secrets Gradle Plugin (`com.google.android.libraries.mapsplatform.secrets-gradle-plugin`) | 2.0.1 |
| `junit:junit` | 4.13.2 |
| `org.robolectric:robolectric` | 4.14.1 (testy s `@Config(sdk = [34])`) |
| `androidx.test:core-ktx` / `androidx.test.ext:junit-ktx` | 1.6.1 / 1.2.1 |

**Maps API kľúč** je v `local.properties` ako `MAPS_API_KEY=...` a necommituje sa. V repozitári je `local.defaults.properties` s `MAPS_API_KEY=DEFAULT_API_KEY`, aby sa projekt zostavil aj bez kľúča.

## 15. Testovanie

Názvy testov začínajú ID kritéria, napr. `` `K4_1_a arrival 7_40 leave 8_30 is fulfilled` ``. Verifikátor tak vidí, ktoré kritérium test pokrýva.

| Testovacia trieda | Typ | Pokrýva |
|---|---|---|
| `PlaceValidatorTest` | JVM | K1.1-b, K1.2-a, K2.1-a, K2.2-a, K2.3-a, R11 (rozsah minút) |
| `RuleFormatterTest` | JVM | K1.3-a |
| `RuleEvaluatorTest` | JVM | K4.1-a – e, R1 – R8, hraničné časy (presne 8:00, polnoc) |
| `WeekCalculatorTest` | JVM | K4.2-a – c, R9 (rozpracovaný týždeň, dni pred vytvorením miesta) |
| `ReminderPolicyTest` | JVM | K5.1-b, K5.1-c, K5.2-a |
| `PlaceDaoTest` | Robolectric + in-memory Room | uloženie a načítanie, kaskádové mazanie (R15) |
| `VisitRepositoryTest` | Robolectric + in-memory Room | K3.1-c, K3.1-d, duplicitný ENTER, EXIT bez otvorenej návštevy, O2 |
| `SummaryRepositoryTest` | Robolectric + in-memory Room | K2.3-b, R10, dobehnutie vynechaných dní, idempotencia |

Kritériá, ktoré závisia od systému (geofencing, reštart, povolenia, notifikácie), sa overujú **manuálne v emulátore**. Postup a príkazy sú v CLAUDE.md.

## 16. Poradie implementácie

**Predpoklad pred krokom 1 (robí človek):** v Android Studio vytvoriť projekt *Empty Activity* s názvom `RoutineMaker`, balíkom `sk.routinemaker`, `minSdk` 29 a Kotlin DSL v koreni repozitára. Vznikne tak Gradle wrapper. Do `local.properties` doplniť `MAPS_API_KEY` a commitnúť.

**Spoločná podmienka „hotovo“ pre každý krok:**
- `./gradlew assembleDebug` skončí úspešne,
- `./gradlew testDebugUnitTest` skončí úspešne a žiadny test nie je vypnutý,
- `./gradlew lintDebug` nehlási chyby (`error`),
- zmeny sú iba v súboroch, ktoré krok uvádza, plus ich testy,
- všetky texty UI sú v `strings.xml` po slovensky.

### Krok 1 – Kostra

**Obsah:** `libs.versions.toml` podľa kapitoly 14, pluginy (KSP, Compose, Secrets), `RoutineConfig`, `RoutineMakerApp`, `AppContainer`, celý `data/db` (entity, `Converters`, DAO, `AppDatabase`), téma, `NavGraph` so spodnou navigáciou a prázdnymi obrazovkami Prehľad, Mapa, Miesta, História.

**Hotovo, keď:**
- `PlaceDaoTest` prechádza (uloženie, načítanie `PlaceWithRule`, kaskádové mazanie),
- v `app/schemas/sk.routinemaker.data.db.AppDatabase/1.json` je exportovaná schéma so 4 tabuľkami,
- `./gradlew installDebug` → aplikácia sa spustí na obrazovke Prehľad a dá sa prepínať medzi 4 záložkami.

### Krok 2 – Miesta (1.1 – 1.4)

**Obsah:** `PlaceValidator` (časť pre miesto), `PlaceRepository` bez volaní `GeofenceManager` a `AlarmScheduler` (doplnia sa v krokoch 5 a 7), `MapScreen`, `PlacesScreen`, `PlaceEditScreen` (názov, polomer, kruh, zmazanie) s ViewModelmi. Pravidlo sa zatiaľ ukladá s predvolenými hodnotami (plán A, Po – Pi, bez času a dĺžky).

**Hotovo, keď:**
- `PlaceValidatorTest` pokrýva K1.1-b a K1.2-a a prechádza,
- manuálne v emulátore sú splnené K1.1-a, K1.1-b, K1.2-a, K1.2-b, K1.4-b,
- miesto pridané cez mapu je v zozname Miesta.

### Krok 3 – Pravidlá (2.1 – 2.3)

**Obsah:** zvyšok `PlaceValidator`, `RuleFormatter`, sekcia pravidla v `PlaceEditScreen` (čas príchodu, min. dĺžka, plán A/B, nastavenie pripomienky – zatiaľ sa iba ukladá), popis pravidla v zozname Miesta.

**Hotovo, keď:**
- `PlaceValidatorTest` pokrýva K2.1-a, K2.2-a, K2.3-a a rozsah minút pripomienky,
- `RuleFormatterTest` pokrýva K1.3-a (plán A s časom aj bez, plán B),
- manuálne: po uložení a znovuotvorení miesta sú všetky hodnoty pravidla zachované.

### Krok 4 – Povolenia (6.1 – 6.3)

**Obsah:** `SettingsStore`, `PermissionChecker`, `OnboardingScreen` (4 kroky), `PermissionBanner` na Prehľade, štartovacia trasa podľa `onboardingCompleted`, kontrola v `ON_RESUME`.

**Hotovo, keď:**
- manuálne v emulátore sú splnené K6.1-a, K6.2-a, K6.2-b, K6.3-a,
- pri odmietnutí všetkých povolení aplikácia nespadne a dá sa používať (mapa bez polohy, banner viditeľný),
- `adb shell pm revoke sk.routinemaker android.permission.ACCESS_BACKGROUND_LOCATION` a návrat do aplikácie → banner sa objaví.

### Krok 5 – Zaznamenávanie (3.1 – 3.3)

**Obsah:** `VisitRepository`, `GeofenceManager`, `GeofenceReceiver`, `BootReceiver` (zatiaľ iba `reRegisterAll()`), volania `GeofenceManager` a `closeOpen` v `PlaceRepository`, `reRegisterAll()` pri `trackingReady` (K6.3-b), `HistoryScreen`.

**Hotovo, keď:**
- `VisitRepositoryTest` pokrýva K3.1-c, K3.1-d, duplicitný ENTER, EXIT bez otvorenej návštevy a `closeForgotten` (O2),
- manuálne v emulátore (polohy cez `adb emu geo fix`) sú splnené K3.1-a, K3.1-b, K3.1-e, K3.2-a, K3.3-a,
- človek overil zaznamenanie aspoň jednej reálnej návštevy na fyzickom telefóne.

### Krok 6 – Vyhodnotenie (4.1, 4.2)

**Obsah:** `RuleEvaluator`, `WeekCalculator`, `SummaryRepository`, `ScheduleCoordinator.catchUp()` (zatiaľ bez alarmov), `DailyFinalizeWorker` (zaradí ho `RoutineMakerApp.onCreate`), volanie `catchUp()` z `MainActivity` a `BootReceiver`, `OverviewScreen` so záložkami Dnes a Týždeň.

**Hotovo, keď:**
- `RuleEvaluatorTest` pokrýva K4.1-a – e a hraničné časy,
- `WeekCalculatorTest` pokrýva K4.2-a – c,
- `SummaryRepositoryTest` pokrýva K2.3-b, R10, dobehnutie 3 vynechaných dní a idempotenciu,
- manuálne: po simulovanej návšteve sa na obrazovke Dnes zmení stav z *Čaká* na *Splnené* bez reštartu aplikácie.

### Krok 7 – Notifikácie (4.3, 5.1, 5.2)

**Obsah:** `NotificationHelper` (kanály sa vytvárajú v `RoutineMakerApp`), `ReminderPolicy`, `AlarmScheduler`, `AlarmReceiver`, `ScheduleCoordinator.rescheduleToday()` a doplnenie alarmov do `catchUp()`, volanie `rescheduleToday()` po uložení miesta, `cancelReminder` pri zmazaní, otvorenie správnej obrazovky po kliknutí na notifikáciu, presné alarmy a banner `exactAlarms` (6.5, 11).

**Dorovnanie skorších krokov** (DESIGN sa zmenil po ich dokončení, robí sa v kroku 7):
- `VisitRepository.closeOpen` zmaže návštevu kratšiu ako `MIN_VISIT` (R1, 5.4),
- `MainActivity` volá `reRegisterAll()` aj pri prvej kontrole, ak je `trackingReady == true` (11),
- `SummaryRepository` dostáva `VisitRepository` v konštruktore a nevytvára si vlastnú inštanciu (5.4).

**Hotovo, keď:**
- `ReminderPolicyTest` pokrýva K5.1-b, K5.1-c, K5.2-a,
- `AlarmSchedulerTest` overuje voľbu `setExactAndAllowWhileIdle` / `setWindow` podľa `canScheduleExactAlarms()`, `VisitRepositoryTest` overuje R1 pri `closeOpen`,
- v emulátore s udeleným `SCHEDULE_EXACT_ALARM` ukazuje `adb shell dumpsys alarm` pri alarmoch `sk.routinemaker` `window=0`,
- manuálne v emulátore: pravidlo s časom príchodu o 10 minút a pripomienkou 5 minút vopred → pripomienka príde (K5.1-a). Po simulovanom vstupe do zóny nepríde (K5.1-b),
- manuálne: čas emulátora nastavený na 20:55 → do 21:15 príde denné zhrnutie a klik otvorí obrazovku Dnes (K4.3-a),
- po `adb reboot` sú pripomienky aj zhrnutie znova naplánované (`adb shell dumpsys alarm | grep sk.routinemaker`).
