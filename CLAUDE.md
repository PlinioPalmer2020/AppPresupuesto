# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Presupuesto is an offline, single-module (`:app`) personal budgeting app for Android: Kotlin, Jetpack Compose (Material 3), Room, DataStore. Domain names, UI strings and comments are in Spanish; keep new code consistent with that. UI strings are hardcoded in composables, not in `strings.xml`.

## Commands

`java` may not be on PATH. If Gradle can't find a JDK, use Android Studio's:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
```

```powershell
.\gradlew.bat :app:assembleDebug            # build APK
.\gradlew.bat :app:installDebug             # install on a connected device/emulator
.\gradlew.bat :app:lintDebug                # Android lint
.\gradlew.bat :app:testDebugUnitTest        # JVM unit tests
.\gradlew.bat :app:testDebugUnitTest --tests "com.pliniopalmer.presupuesto.BudgetMathTest"   # one class (append .methodName for one test)
.\gradlew.bat :app:connectedDebugAndroidTest   # instrumented tests (needs a device)
```

`connectedDebugAndroidTest` can uninstall the app from the device afterwards, deleting its local data.

## Architecture

Room DAOs (`Flow`) + `UserPreferences` (DataStore) → `PresupuestoRepository` → `MainViewModel` → Compose screens.

- There is no DI framework: `MainActivity` builds the database, preferences and repository by hand and passes them through `MainViewModelFactory`.
- A single `MainViewModel` is shared by all screens. It exposes `uiState` (dashboard and category detail), `ahorrosState`, `prestamosState` and `estadisticasState` (statistics, `ReportScreen`). Writes are fire-and-forget; the UI updates when Room re-emits.
- Navigation is a `NavHost` with string routes in `PresupuestoApp` (`MainActivity.kt`). It starts at `initial_setup` when no users exist, otherwise at `dashboard`.

### Data model

`Usuario` → `Ingreso`, and `Usuario` → `CategoriaPrincipal` → `Subcategoria` → `Gasto` / `PresupuestoMensual`. These foreign keys cascade on delete. `Traspaso` moves money between two subcategories; its `origen_id`/`destino_id` are `SET NULL` on delete, and null means "Sin asignar", so deleting one fund leaves the other's balance intact. The app supports several local users; the active one's id lives in DataStore, falling back to the first user.

Savings and loans:

- A savings account (ahorro) is a `FONDO` subcategory inside the category flagged `es_ahorros`, one per user, created with the first one (an existing "Ahorros" category is adopted). `saldo_inicial` is what it already held: it adds to the balance without touching unassigned money.
- Deposits and withdrawals of an ahorro are `Traspaso` rows to/from null, with optional `descripcion` and `fecha`; ahorros have no `PresupuestoMensual` rows (`convertirGuardadoDeAhorros` turns them into traspasos).
- `Usuario` → `Persona` → `MovimientoPrestamo` (`PRESTAMO` / `PAGO`). `es_antiguo` rows only change the debt. Otherwise a loan leaves unassigned money and a payment creates a real `Ingreso`, linked by `ingreso_id`; deleting that income cascades to the payment.

- DAO inserts use `OnConflictStrategy.REPLACE`. Re-inserting an existing parent row deletes it first and cascades to its children, so use the `update*` methods for edits.
- User data must survive updates; there is no destructive fallback. When changing an entity, bump the version in `AppDatabase`, add a `Migration` in `Migrations.kt` and register it with `addMigrations`; without one the app crashes on open.
- Room exports each version's schema to `app/schemas/` during the build. Commit those files: they are the reference for writing migrations. Version 1 predates the export.
- `PresupuestoRepository.borrarTodosLosDatos()` is the full reset ("Borrar todos los datos" in the profile menu): it clears every table for all users plus the active user id. `PresupuestoApp` then returns to `initial_setup` by itself because no users remain.

### Budget rules

The calculations are pure companion functions of `MainViewModel` (`calculateCategoriaSummaries`, `calculateDineroRealDisponible`, `fechaParaMes`), covered by `BudgetMathTest`; `uiState` only combines them.

- Accounting identity: income + initial savings (`calculateAhorroInicial`) = spent + lent (`calculatePrestado`, new loans only, not net of payments) + set aside (`calculateApartado`) + unassigned (`dineroRealDisponible`, shown as "Sin asignar"). Unassigned is the residual, so the identity always holds; a negative value means more was spent or set aside than came in. `CuadreCard` shows it.
- `SubcategoriaEntity.tipo`: `MENSUAL` budgets repeat every month and leftovers return to unassigned; `FONDO` accumulates (initial balance + earlier balance + saved + transfers − spent), never inherits, and an exact zero is not an alert. Only funds take part in transfers. Mensuales render with `SubcategoryCard`, funds with `FondoCard`.
- Budgets are stored per subcategory and month in `PresupuestoMensualEntity`, not on `SubcategoriaEntity`. `mes` is a `"YYYY-MM"` string (`YearMonth.toString()`) and is compared lexicographically.
- For `MENSUAL`, a month with no budget row inherits the most recent earlier month's amount. This is resolved at read time; no row is created. Editing a past month's budget therefore also changes later months that inherit from it.
- Expenses and income store `fecha` as epoch millis; month boundaries are computed in the system time zone.
- `dineroRealDisponible` = all-time income + initial savings − all expenses − new loans − set aside, where set aside is, never below zero per subcategory, what is left of each `MENSUAL` budget in the real calendar month plus each fund's balance over all months, future ones included. It does not depend on the month being viewed.
- For `MENSUAL`, status is `AGOTADO_O_EXCEDIDO` at `restante <= 0` and `AGOTANDOSE` at 25% or less remaining. Over-budget spending is allowed.
- The budget at subcategory level is derived as `restante + gastadoTotal`; `asignadoMes` is only the row written for that exact month.
- `currentMes` is the month being viewed and edited, changed through `MonthSelector` (dashboard and category detail); `mesReal` is the calendar month, refreshed in `MainActivity.onResume`. New budgets, expenses and income go to `currentMes`; outside the real month, `fechaParaMes` picks the same day of that month (or its last day).
- The savings category is left out of the dashboard's monthly budget totals.

### Statistics

Pure functions too (`calculateEstadisticas`, `calculateProyeccionMes`, `calculateProyeccionAnio`), covered by `EstadisticasTest`. They take `hoy` as a parameter.

- `PeriodoEstadisticas` is a month or its whole year, independent of `currentMes`.
- What is left in a period = income − expenses − new loans. Money moved to savings is not subtracted, only reported (`ahorrado`).
- "Tu dinero hoy" (`FinancialOverview.dineroTotal`) = unassigned + set aside. What others owe is shown apart.
- Month projection: a `MENSUAL` with two or more expenses is extrapolated at its daily pace, one with a single expense (rent) counts as is, and one with none counts its budget. Funds, income and loans count only what is recorded. Nothing is projected before day 7.
- Year projection: closed months + current month + the closed months' average for each month left.
- A period in progress is compared with the previous one only up to the same date.

## Build notes

- Room's compiler runs through **kapt**, not KSP. `android.builtInKotlin=false` and `android.newDsl=false` in `gradle.properties` go with the explicitly applied `kotlin-android` plugin.
- Versions belong in `gradle/libs.versions.toml`.
