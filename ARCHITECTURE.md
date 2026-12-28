# ARCHITECTURE (Android-App)

Ergänzt `SPEC.md` um das *Wie*; bei Widerspruch gilt `SPEC.md`. Entscheidungen mit Begründung:
`.claude/docs/ADR/README.md`. Hier steht, was sich nicht aus dem Code allein ergibt.

## Module
`:app → :ui → :core` und `:desktop → :ui → :core` ([ADR 0003](../.claude/docs/ADR/0003-vier-module.md)). `testdata/` im Stammordner nutzen die
Tests (und später die Web-App).

### :core (reines Kotlin/JVM)
- Alles von außen geht durch `security.SafeImporter`; `JsonParser` und `Validator` sind `internal`, damit kein anderes
  Modul daran vorbei einlesen kann. Das Entpacken mit Grenze liegt in `share`.
- Das Protokoll-Modell liegt in `model`, weil `Document` versiegelt ist; die Logik dazu in `history`.
- Uhr, Datum und `uuid` kommen als Parameter (`schedule`, `sequencer`, `history`).
- `Issue.code` ist ein sprachneutraler Schlüssel; die Übersetzung passiert in `:ui`.
- Der Export des Protokolls macht einen Probelauf durch den `SafeImporter`.

### :ui (Compose Multiplatform)
- `theme` bildet `.claude/docs/design-system/tokens.json` 1:1 ab.
- Jeder Screen ist `XScreen(state: XUiState, onAction: (XAction) -> Unit)`; `samples` liefert Zustände für
  Desktop-Vorschau und UI-Tests.

### :app (Android)
- `data.storage.DocumentTreeStore`: Je Ordner gibt es genau einen Store ([ADR 0016](../.claude/docs/ADR/0016-ein-store-je-ordner.md)). In `history/` entstehen die
  Dateinamen aus einem `LocalDate`, nie aus Text; `interruptedTarget` erkennt dort nur diese beiden Namen mit gültigem
  Datum, die `id`-Regel gilt dort nicht. `find` sucht die Datei eines `WriteTarget`, weil `list` nur `.json` nennt.
- `data.repo`: `HistoryRepository` hängt nicht am Datenordner; Export und Import bekommen den Store übergeben. Der
  Export schreibt beide Dateien oder stellt den vorigen Stand wieder her.
- `data.importing`: Durch die `ImportSession` gehen nur Ergebnisse des `SafeImporter`. `offerFile` und `readHistory`
  nehmen nur `content://`; das Protokoll geht nicht durch die `ImportSession`. Geteilt wird nur aus `cache/share/`.
- `data.db`: Room ([ADR 0017](../.claude/docs/ADR/0017-protokoll-in-room.md)).
- `data.undo.UndoSession` lebt in der App, nicht in einer Seite.
- `nav`: ab 840 × 480 dp Navigation links und Liste neben der Seite (SPEC 6.11).
- `run`: `TrainingService` besitzt Sequencer, Wake Lock, `ToneEngine` und Benachrichtigung; `TrainingSession` ist die
  Brücke zur UI; `SessionSnapshotStore` hält den Stand und danach das wartende Ergebnis.
- `res/values*/strings.xml`: nur, was Android selbst braucht (App-Name, Benachrichtigung). Alles andere in `:ui`.
- Dateizugriff nur über `DocumentTreeStore`; IO auf `Dispatchers.IO`.

### :desktop (nur Entwicklung)
- `main()` öffnet ein Fenster in Handy-Größe (412 × 915 dp, Pixel 7a) mit einer Screen-Auswahl.
- Zeigt jeden Screen mit Zuständen aus `:ui/samples`, umschaltbar hell/dunkel und de/en.
- Start mit Hot Reload: `./gradlew :desktop:hotRun`.
- Darf nichts enthalten, was die Android-App braucht. Wird in CI gebaut, aber nicht veröffentlicht.

## Datenfluss

```
SAF-Ordner ──read──▶ DocumentTreeStore ──bytes──▶ :core SafeImporter (json.parse) ──▶ Modell + Issues
                                                                      │
                                                     LibraryRepository (StateFlow)
                                                                      │
                                                     ViewModels (:app) ──XUiState──▶ Screens (:ui)
Speichern: Modell ──▶ :core json.emit(File) ──▶ DocumentTreeStore.write (atomar: temp-Datei, dann umbenennen, falls Provider es unterstützt; sonst direkt überschreiben)
```

Neu einlesen: beim Start und bei `ON_START` der Activity. Vergleich über `lastModified` + Größe, nur geänderte Dateien werden neu geparst. `schedule.json` wird dabei mitgelesen; die Startseite berechnet „heute“ bei jedem `ON_START` neu.

Früher Teilstand beim ersten Einlesen: [ADR 0020](../.claude/docs/ADR/0020-frueher-teilstand.md).

## Sequencer

```kotlin
sealed interface Phase {
  val entry: Int
  val durationMs: Long
  data class Countdown(...) : Phase
  data class Run(..., val player: Player /* A|B */) : Phase
  data class Pause(...) : Phase
}
```
- `TrainingService` ruft `tick(elapsedRealtime)` auf; der Sequencer liefert Zustand + Ereignisse (`PhaseStarted`, `CountdownBeep`, `RunStarted`, `Warning`, `PlayerSwitched`, `ExerciseEnded`, `PlanFinished`), die der `ToneEngine` abspielt.
- Aktive Zeit pro Übung wird im Sequencer gezählt (für das Protokoll). Er sagt auch je Eintrag, ob alle Spielphasen bis zum Ende gelaufen sind; daraus folgt `skipped` (SPEC 6.7). `SequencerState.skipped` allein reicht nicht, weil es beim Abbruch die laufende und die nicht erreichten Übungen nicht enthält.

## Hintergrundbetrieb

```
UI (Timer-Screen) ──Intent/Binder──▶ TrainingService (foreground, mediaPlayback)
        ▲                                 │  Sequencer.tick() alle ~100 ms (Handler, Hauptthread)
        │                                 │  PARTIAL_WAKE_LOCK solange RUN/COUNTDOWN/PAUSE-Phase läuft
        └──── TrainingSession.state ◀─────┤  ToneEngine spielt Ereignisse
                 (StateFlow)              │  Notification: Chronometer-Countdown + Aktionen
                                          └─ SessionSnapshotStore (DataStore) bei Phasenwechsel, Pause und alle 5 s
```

- Start: `startForegroundService` → innerhalb von 5 s `startForeground(id, notification, FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)`. Start nur aus der sichtbaren UI (Android-Vorgabe für Foreground Services).
- Die Benachrichtigung wird nur bei Phasenwechsel und Pause/Weiter aktualisiert. Die Restzeit zählt der System-Chronometer (`setUsesChronometer(true)`, `setChronometerCountDown(true)`, `setWhen(phaseEndWallClock)`).
- Notification-Aktionen sind `PendingIntent`s an den Service (`ACTION_PAUSE`, `ACTION_RESUME`, `ACTION_SKIP`, `ACTION_STOP`).
- Die Logik dazu steht ohne Android in `TrainingController`. Alles läuft auf dem Hauptthread; ein Takt kostet fast nichts, und so braucht der Sequencer keine Synchronisation.
- Der Stand für die Wiederaufnahme enthält den Plan mit seinen Übungen als kompaktes Bundle und wird über den `SafeImporter` zurückgelesen.
- Abbruch: Zeit bis jetzt zählen, Ergebnis bilden und ablegen, Wake Lock freigeben, `stopForeground(STOP_FOREGROUND_REMOVE)`, `stopSelf()`. Am Planende wird das Ergebnis sofort abgelegt, der Service endet aber erst nach dem letzten Ton (3 s), weil Android 17 Töne aus dem Hintergrund stumm schaltet. „Beenden“ in diesen 3 s ändert am Ergebnis nichts mehr. Der Service beendet sich erst, wenn das Ergebnis geschrieben ist.
- **Zeitzone:** [ADR 0019](../.claude/docs/ADR/0019-zeitzone-beim-start.md).
- **Wartendes Ergebnis:** [ADR 0018](../.claude/docs/ADR/0018-wartendes-ergebnis.md).
- Kein `AlarmManager`: [ADR 0009](../.claude/docs/ADR/0009-wakelock-statt-alarmmanager.md).

## Build
- Alle Versionen gepinnt in `gradle/libs.versions.toml`, mit Quelle als Kommentar. AGP, Gradle, Kotlin und Compose
  Multiplatform nur passend zueinander ändern (offizielle Release Notes prüfen).
- JDK 21 zum Bauen; JVM-Target 17 für `:core`/`:ui`/`:app`, `:desktop` ≤ 21 (JetBrains Runtime 21 für Hot Reload).
- `compileSdk = 37.1` ist eine Vorgabe von Compose Multiplatform 1.13.
- In `:app` kein separates `kotlin-android`-Plugin (AGP 9 bringt Kotlin mit) und kein zweiter, abweichender Compose-BOM.
- Repositories nur `google()`, `mavenCentral()`, `gradlePluginPortal()`.
- CI: `.gitea/workflows/ci.yml` (SETUP.md §7). Instrumentationstests laufen nur lokal ([ADR 0014](../.claude/docs/ADR/0014-instrumentationstests-lokal.md)).

## Web-Version (später)
[ADR 0015](../.claude/docs/ADR/0015-web-eigene-implementierung.md).
