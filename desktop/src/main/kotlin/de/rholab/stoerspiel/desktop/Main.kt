// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import de.rholab.stoerspiel.ui.samples.BackupSamples
import de.rholab.stoerspiel.ui.samples.ComponentGallery
import de.rholab.stoerspiel.ui.samples.DiagramSamples
import de.rholab.stoerspiel.ui.samples.ExerciseEditorSamples
import de.rholab.stoerspiel.ui.samples.LibrarySamples
import de.rholab.stoerspiel.ui.samples.LogSamples
import de.rholab.stoerspiel.ui.samples.OnboardingSamples
import de.rholab.stoerspiel.ui.samples.PlanEditorSamples
import de.rholab.stoerspiel.ui.samples.PlanPreviewSamples
import de.rholab.stoerspiel.ui.samples.ShareSamples
import de.rholab.stoerspiel.ui.samples.ImportSamples
import de.rholab.stoerspiel.ui.screens.history.BackupSheet
import de.rholab.stoerspiel.ui.screens.history.LogEntryScreen
import de.rholab.stoerspiel.ui.screens.history.LogScreen
import de.rholab.stoerspiel.ui.screens.share.ImportScreen
import de.rholab.stoerspiel.ui.samples.ScanSamples
import de.rholab.stoerspiel.ui.screens.scan.ScanScreen
import de.rholab.stoerspiel.ui.screens.share.QrShareScreen
import de.rholab.stoerspiel.ui.samples.ResultSamples
import de.rholab.stoerspiel.ui.samples.RunSamples
import de.rholab.stoerspiel.ui.samples.ScheduleSamples
import de.rholab.stoerspiel.ui.samples.TodaySamples
import de.rholab.stoerspiel.ui.screens.builder.DiagramBuilderScreen
import de.rholab.stoerspiel.ui.screens.exercise.ExerciseEditorScreen
import de.rholab.stoerspiel.ui.screens.history.ResultScreen
import de.rholab.stoerspiel.ui.screens.library.LibraryScreen
import de.rholab.stoerspiel.ui.screens.onboarding.OnboardingScreen
import de.rholab.stoerspiel.ui.screens.onboarding.StarterOfferDialog
import de.rholab.stoerspiel.ui.screens.onboarding.StarterOfferUiState
import de.rholab.stoerspiel.ui.screens.plan.PlanEditorScreen
import de.rholab.stoerspiel.ui.screens.preview.PlanPreviewScreen
import de.rholab.stoerspiel.ui.screens.run.RunScreen
import de.rholab.stoerspiel.ui.screens.schedule.ScheduleScreen
import de.rholab.stoerspiel.ui.screens.today.TodayScreen
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import java.util.Locale

private val previews: List<Pair<String, @Composable () -> Unit>> = listOf(
    "Ordnerwahl: erster Start" to { OnboardingScreen(OnboardingSamples.firstStart) {} },
    "Ordnerwahl: Ordner weg" to { OnboardingScreen(OnboardingSamples.folderUnavailable) {} },
    "Ordnerwahl: unbrauchbar" to { OnboardingScreen(OnboardingSamples.choiceFailed) {} },
    "Bibliothek: Übungen" to { LibraryScreen(LibrarySamples.exercises) {} },
    "Bibliothek: Filter offen" to { LibraryScreen(LibrarySamples.exercises.copy(filtersOpen = true)) {} },
    "Bibliothek: Pläne" to { LibraryScreen(LibrarySamples.plans) {} },
    "Bibliothek: viele Übungen" to { LibraryScreen(LibrarySamples.many) {} },
    "Bibliothek: leer" to { LibraryScreen(LibrarySamples.empty) {} },
    "Startset: Angebot" to { StarterOfferDialog(StarterOfferUiState()) {} },
    "Startset: fehlgeschlagen" to { StarterOfferDialog(StarterOfferUiState(failed = true)) {} },
    "Übungseditor: neu" to { ExerciseEditorScreen(ExerciseEditorSamples.new) {} },
    "Übungseditor: bestehend" to { ExerciseEditorScreen(ExerciseEditorSamples.existing) {} },
    "Übungseditor: Fehler" to { ExerciseEditorScreen(ExerciseEditorSamples.errors) {} },
    "Übungseditor: verworfene Felder" to { ExerciseEditorScreen(ExerciseEditorSamples.droppedFields) {} },
    "Übungseditor: Verwerfen?" to { ExerciseEditorScreen(ExerciseEditorSamples.discard) {} },
    "Bibliothek: Kopieren?" to { LibraryScreen(LibrarySamples.copying) {} },
    "Bibliothek: Löschen?" to { LibraryScreen(LibrarySamples.deletingUsed) {} },
    "Übungseditor: nicht gefunden" to { ExerciseEditorScreen(ExerciseEditorSamples.missing) {} },
    "Diagramm: leer" to { DiagramBuilderScreen(DiagramSamples.empty, {}) {} },
    "Diagramm: gezeichnet" to { DiagramBuilderScreen(DiagramSamples.drawn, {}) {} },
    "Diagramm: auswählen" to { DiagramBuilderScreen(DiagramSamples.selecting, {}) {} },
    "Diagramm: Pfeil-Fenster" to { DiagramBuilderScreen(DiagramSamples.arrowSheet, {}) {} },
    "Diagramm: Schlag-Fenster" to { DiagramBuilderScreen(DiagramSamples.strokeSheet, {}) {} },
    "Planeditor: neu" to { PlanEditorScreen(PlanEditorSamples.new) {} },
    "Planeditor: bestehend" to { PlanEditorScreen(PlanEditorSamples.existing) {} },
    "Planeditor: Übung fehlt" to { PlanEditorScreen(PlanEditorSamples.missingExercise) {} },
    "Planeditor: Pause am Ende" to { PlanEditorScreen(PlanEditorSamples.ignoredPause) {} },
    "Planeditor: Fehler" to { PlanEditorScreen(PlanEditorSamples.errors) {} },
    "Planeditor: Verwerfen?" to { PlanEditorScreen(PlanEditorSamples.discard) {} },
    "Planeditor: Übungen wählen" to { PlanEditorScreen(PlanEditorSamples.picking) {} },
    "Planeditor: Eintrag" to { PlanEditorScreen(PlanEditorSamples.entrySheet) {} },
    "Bibliothek: Plan löschen?" to { LibraryScreen(LibrarySamples.deletingPlan) {} },
    "Planeditor: nicht gefunden" to { PlanEditorScreen(PlanEditorSamples.missing) {} },
    "Wochenplan" to { ScheduleScreen(ScheduleSamples.week) {} },
    "Wochenplan: Auswahl" to { ScheduleScreen(ScheduleSamples.picking) {} },
    "Wochenplan: Datei fehlerhaft" to { ScheduleScreen(ScheduleSamples.invalid) {} },
    "Wochenplan: Ersetzen?" to { ScheduleScreen(ScheduleSamples.replace) {} },
    "Plan-Vorschau" to { PlanPreviewScreen(PlanPreviewSamples.basics, {}, {}, {}) },
    "QR scannen" to { ScanScreen(ScanSamples.parts, {}) {} },
    "Kamera abgelehnt" to { ScanScreen(ScanSamples.denied, {}) {} },
    "Import-Vorschau" to { ImportScreen(ImportSamples.conflicts) {} },
    "Import-Fehler" to { ImportScreen(ImportSamples.refused) {} },
    "QR teilen" to { QrShareScreen(ShareSamples.parts) {} },
    "QR teilen: zu groß" to { QrShareScreen(ShareSamples.tooLarge) {} },
    "Plan-Vorschau: Übung fehlt" to { PlanPreviewScreen(PlanPreviewSamples.missing, {}, {}, {}) },
    "Heute: Plan" to { TodayScreen(TodaySamples.due) {} },
    "Heute: Planauswahl" to { TodayScreen(TodaySamples.choose) {} },
    "Heute: Plan fehlt" to { TodayScreen(TodaySamples.missing) {} },
    "Heute: keine Pläne" to { TodayScreen(TodaySamples.noPlans) {} },
    "Training: läuft" to { RunScreen(RunSamples.running) {} },
    "Training: Countdown" to { RunScreen(RunSamples.countdown) {} },
    "Training: Pause" to { RunScreen(RunSamples.pause) {} },
    "Abschluss: geschafft" to { ResultScreen(ResultSamples.done) {} },
    "Abschluss: abgebrochen" to { ResultScreen(ResultSamples.aborted) {} },
    "Abschluss: Fehler" to { ResultScreen(ResultSamples.errors) {} },
    "Abschluss: nicht gespeichert" to { ResultScreen(ResultSamples.saveFailed) {} },
    "Abschluss: Verwerfen?" to { ResultScreen(ResultSamples.discard) {} },
    "Protokoll" to { LogScreen(LogSamples.filled) {} },
    "Protokoll: leer" to { LogScreen(LogSamples.empty) {} },
    "Protokoll: nicht lesbar" to { LogScreen(LogSamples.failed) {} },
    "Protokoll sichern" to { BackupSheet(BackupSamples.menu) {} },
    "Protokoll sichern: kein Training" to { BackupSheet(BackupSamples.empty) {} },
    "Protokoll sichern: Export läuft" to { BackupSheet(BackupSamples.exporting) {} },
    "Protokoll sichern: Export fehlgeschlagen" to { BackupSheet(BackupSamples.exportFailed) {} },
    "Protokoll sichern: Überschreiben?" to { BackupSheet(BackupSamples.replace) {} },
    "Protokoll sichern: Dateien" to { BackupSheet(BackupSamples.files) {} },
    "Protokoll sichern: keine Dateien" to { BackupSheet(BackupSamples.noFiles) {} },
    "Protokoll sichern: Ordner nicht lesbar" to { BackupSheet(BackupSamples.folderFailed) {} },
    "Protokoll sichern: Vorschau" to { BackupSheet(BackupSamples.preview) {} },
    "Protokoll sichern: viele Hinweise" to { BackupSheet(BackupSamples.previewWithWarnings) {} },
    "Protokoll sichern: nichts Neues" to { BackupSheet(BackupSamples.nothingNew) {} },
    "Protokoll sichern: Fehler in der Datei" to { BackupSheet(BackupSamples.refused) {} },
    "Protokoll: Training" to { LogEntryScreen(LogSamples.entry) {} },
    "Protokoll: Training abgebrochen" to { LogEntryScreen(LogSamples.aborted) {} },
    "Protokoll: Bearbeiten" to { LogEntryScreen(LogSamples.editing) {} },
    "Protokoll: Fehler im Feld" to { LogEntryScreen(LogSamples.editErrors) {} },
    "Protokoll: Verwerfen?" to { LogEntryScreen(LogSamples.discard) {} },
    "Protokoll: Löschen?" to { LogEntryScreen(LogSamples.deleting) {} },
    "Protokoll: Training nicht lesbar" to { LogEntryScreen(LogSamples.entryFailed) {} },
    "Komponenten" to { ComponentGallery() },
)

// Window size matches the Pixel 7a (android_app/ARCHITECTURE.md, :desktop).
fun main() = application {
    val state = rememberWindowState(size = DpSize(412.dp, 915.dp))
    Window(onCloseRequest = ::exitApplication, state = state, title = "Störspiel – Vorschau") {
        var selected by remember { mutableStateOf(0) }
        var dark by remember { mutableStateOf(false) }
        var german by remember { mutableStateOf(true) }
        MenuBar {
            Menu("Screen") {
                previews.forEachIndexed { index, (name, _) ->
                    RadioButtonItem(name, selected = index == selected) { selected = index }
                }
            }
            Menu("Ansicht") {
                CheckboxItem("Dunkel", checked = dark) { dark = it }
                CheckboxItem("Deutsch", checked = german) { german = it }
            }
        }
        // The string resources follow the default locale and are read again when the content is recreated.
        Locale.setDefault(if (german) Locale.GERMANY else Locale.ENGLISH)
        key(german) {
            StoerspielTheme(dark) {
                Surface(Modifier.fillMaxSize()) { previews[selected].second() }
            }
        }
    }
}
