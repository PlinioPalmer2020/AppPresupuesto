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
- A single `MainViewModel` is shared by all screens. It exposes `uiState` (dashboard and category detail) and `annualReportState` (reports). Writes are fire-and-forget; the UI updates when Room re-emits.
- Navigation is a `NavHost` with string routes in `PresupuestoApp` (`MainActivity.kt`). It starts at `initial_setup` when no users exist, otherwise at `dashboard`.

### Data model

`Usuario` → `Ingreso`, and `Usuario` → `CategoriaPrincipal` → `Subcategoria` → `Gasto` / `PresupuestoMensual`. All foreign keys cascade on delete. The app supports several local users; the active one's id lives in DataStore, falling back to the first user.

- DAO inserts use `OnConflictStrategy.REPLACE`. Re-inserting an existing parent row deletes it first and cascades to its children, so use the `update*` methods for edits.
- User data must survive updates; there is no destructive fallback. When changing an entity, bump the version in `AppDatabase`, add a `Migration` in `Migrations.kt` and register it with `addMigrations`; without one the app crashes on open.
- Room exports each version's schema to `app/schemas/` during the build. Commit those files: they are the reference for writing migrations. Version 1 predates the export.
- `PresupuestoRepository.borrarTodosLosDatos()` is the full reset ("Borrar todos los datos" in the profile menu): it clears every table for all users plus the active user id. `PresupuestoApp` then returns to `initial_setup` by itself because no users remain.

### Budget rules

The calculations are pure companion functions of `MainViewModel` (`calculateCategoriaSummaries`, `calculateDineroRealDisponible`, `fechaParaMes`), covered by `BudgetMathTest`; `uiState` only combines them.

- Budgets are stored per subcategory and month in `PresupuestoMensualEntity`, not on `SubcategoriaEntity`. `mes` is a `"YYYY-MM"` string (`YearMonth.toString()`) and is compared lexicographically.
- A month with no budget row inherits the most recent earlier month's amount. This is resolved at read time; no row is created. Editing a past month's budget therefore also changes later months that inherit from it.
- Expenses and income store `fecha` as epoch millis; month boundaries are computed in the system time zone.
- `dineroRealDisponible` = all-time income − expenses from every other month − for the real calendar month, `max(presupuesto, gastado)` per subcategory. Budgeted money counts as already committed. It does not depend on the month being viewed.
- Status is `AGOTADO_O_EXCEDIDO` at `restante <= 0` and `AGOTANDOSE` at 25% or less remaining. Over-budget spending is allowed.
- Summaries don't carry the budget at subcategory level; it is derived as `restante + gastadoTotal`.
- `currentMes` is the month being viewed and edited, changed through `MonthSelector` (dashboard and category detail); `mesReal` is the calendar month, refreshed in `MainActivity.onResume`. New budgets, expenses and income go to `currentMes`; outside the real month, `fechaParaMes` picks the same day of that month (or its last day).
- Despite its name, `AnnualReportState` totals all months with activity, not a single year.

## Build notes

- Room's compiler runs through **kapt**, not KSP. `android.builtInKotlin=false` and `android.newDsl=false` in `gradle.properties` go with the explicitly applied `kotlin-android` plugin.
- Versions belong in `gradle/libs.versions.toml`.
