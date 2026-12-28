// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import de.rholab.stoerspiel.ui.screens.library.QuestionKind
import de.rholab.stoerspiel.nav.isWideWindow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalAccessibilityManager
import de.rholab.stoerspiel.data.undo.Undo
import de.rholab.stoerspiel.ui.components.DeletedMessage
import de.rholab.stoerspiel.ui.components.NotRestoredMessage
import androidx.compose.foundation.layout.padding
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import de.rholab.stoerspiel.ui.components.BOTTOM_BAR_HEIGHT
import de.rholab.stoerspiel.ui.components.ResultMessage
import android.content.Context
import de.rholab.stoerspiel.data.settings.chosenLanguage
import de.rholab.stoerspiel.data.settings.inLanguage
import de.rholab.stoerspiel.ui.screens.settings.AppLanguage
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.toArgb
import de.rholab.stoerspiel.ui.theme.Appearance
import de.rholab.stoerspiel.ui.theme.DarkColors
import de.rholab.stoerspiel.ui.theme.LightColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import android.Manifest
import android.app.NotificationManager
import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.rholab.stoerspiel.nav.DialogDim
import de.rholab.stoerspiel.nav.MainNavigation
import de.rholab.stoerspiel.ui.components.LocalDialogDim
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.exercise.ExerciseEditorAction
import de.rholab.stoerspiel.ui.screens.exercise.ExerciseEditorScreen
import de.rholab.stoerspiel.ui.screens.history.BackupAction
import de.rholab.stoerspiel.ui.screens.history.BackupSheet
import de.rholab.stoerspiel.ui.screens.history.LogAction
import de.rholab.stoerspiel.ui.screens.history.LogEntryAction
import de.rholab.stoerspiel.ui.screens.history.LogEntryScreen
import de.rholab.stoerspiel.ui.screens.history.LogScreen
import de.rholab.stoerspiel.ui.screens.history.text
import de.rholab.stoerspiel.ui.screens.history.ResultScreen
import de.rholab.stoerspiel.ui.screens.library.LibraryAction
import de.rholab.stoerspiel.ui.screens.library.LibraryScreen
import de.rholab.stoerspiel.ui.screens.onboarding.OnboardingAction
import de.rholab.stoerspiel.ui.screens.onboarding.OnboardingScreen
import de.rholab.stoerspiel.ui.screens.onboarding.StarterOfferDialog
import de.rholab.stoerspiel.ui.screens.plan.PlanEditorAction
import de.rholab.stoerspiel.ui.screens.plan.PlanEditorScreen
import de.rholab.stoerspiel.ui.screens.preview.PlanPreviewScreen
import de.rholab.stoerspiel.ui.screens.run.BackgroundSheet
import de.rholab.stoerspiel.ui.screens.run.RunScreen
import de.rholab.stoerspiel.ui.screens.schedule.ScheduleAction
import de.rholab.stoerspiel.ui.screens.schedule.ScheduleScreen
import de.rholab.stoerspiel.ui.screens.settings.SettingsAction
import de.rholab.stoerspiel.ui.screens.settings.SettingsScreen
import de.rholab.stoerspiel.ui.screens.scan.CameraAccess
import de.rholab.stoerspiel.ui.screens.scan.ScanAction
import de.rholab.stoerspiel.ui.screens.scan.ScanScreen
import de.rholab.stoerspiel.ui.screens.share.ImportAction
import de.rholab.stoerspiel.ui.screens.share.ImportScreen
import de.rholab.stoerspiel.ui.screens.share.ImportedMessage
import de.rholab.stoerspiel.ui.screens.share.QrShareAction
import de.rholab.stoerspiel.ui.screens.share.QrShareScreen
import de.rholab.stoerspiel.ui.screens.today.TodayAction
import de.rholab.stoerspiel.ui.screens.today.TodayScreen
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import de.rholab.stoerspiel.vm.DataFolderState
import de.rholab.stoerspiel.vm.DataFolderViewModel
import de.rholab.stoerspiel.vm.EditorEvent
import de.rholab.stoerspiel.vm.ExerciseEditorViewModel
import de.rholab.stoerspiel.vm.HistoryBackupViewModel
import de.rholab.stoerspiel.vm.HistoryViewModel
import de.rholab.stoerspiel.vm.ImportViewModel
import de.rholab.stoerspiel.vm.LibraryViewModel
import de.rholab.stoerspiel.vm.LogEntryViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import de.rholab.stoerspiel.data.importing.shareIntent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.Alignment
import de.rholab.stoerspiel.vm.PlanEditorViewModel
import de.rholab.stoerspiel.vm.PlanPreviewViewModel
import de.rholab.stoerspiel.vm.QrShareViewModel
import de.rholab.stoerspiel.vm.ScanViewModel
import de.rholab.stoerspiel.data.importing.offerFile
import de.rholab.stoerspiel.qr.QrCamera
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import de.rholab.stoerspiel.vm.ResultState
import de.rholab.stoerspiel.vm.ResultViewModel
import de.rholab.stoerspiel.vm.ScheduleViewModel
import de.rholab.stoerspiel.vm.SettingsViewModel
import de.rholab.stoerspiel.vm.StarterViewModel
import de.rholab.stoerspiel.vm.TodayViewModel
import de.rholab.stoerspiel.vm.TrainingEvent
import de.rholab.stoerspiel.vm.TrainingViewModel

private const val SNACKBAR_MILLIS = 4000L

// Providers often know no better type for a .json file than these.
private val JSON_TYPES = arrayOf("application/json", "application/octet-stream")

class MainActivity : ComponentActivity() {
    private val dataFolder: DataFolderViewModel by viewModels { (application as StoerspielApp).container.viewModels }

    private val library: LibraryViewModel by viewModels { (application as StoerspielApp).container.viewModels }

    private val today: TodayViewModel by viewModels { (application as StoerspielApp).container.viewModels }

    private val starter: StarterViewModel by viewModels { (application as StoerspielApp).container.viewModels }

    private val preferences: SettingsViewModel by viewModels { (application as StoerspielApp).container.viewModels }

    private val training: TrainingViewModel by viewModels { (application as StoerspielApp).container.viewModels }

    private val log: HistoryViewModel by viewModels { (application as StoerspielApp).container.viewModels }

    private val backup: HistoryBackupViewModel by viewModels { (application as StoerspielApp).container.viewModels }

    private val results: ResultViewModel by viewModels { (application as StoerspielApp).container.viewModels }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        training.notifications(notificationsAllowed())
    }

    private val planPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val imports = (application as StoerspielApp).container.imports
        if (uri != null) lifecycleScope.launch { imports.offerFile(contentResolver, uri) }
    }

    private fun openPlanFile() = planPicker.launch(JSON_TYPES)

    private val logPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backup.picked(uri)
    }

    private val importer: ImportViewModel by viewModels { (application as StoerspielApp).container.viewModels }

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        dataFolder.folderChosen(it)
    }

    /** The language this activity is built in. */
    private var language = AppLanguage.SYSTEM

    override fun attachBaseContext(newBase: Context) {
        language = newBase.chosenLanguage()
        super.attachBaseContext(newBase.inLanguage(language))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = (application as StoerspielApp).container.settings
        // Read before the first picture, which must not flash in the wrong colours; the file is tiny.
        var chosen = runBlocking { settings.appearance.first() }
        show(chosen)
        lifecycleScope.launch {
            settings.language.first { it != language }
            // The view models hold texts and dates in the old language; what the user typed is saved apart.
            viewModelStore.clear()
            recreate()
        }
        setContent {
            val appearance by settings.appearance.collectAsStateWithLifecycle(chosen)
            val dark = appearance.isDark(isSystemInDarkTheme())
            LaunchedEffect(appearance) {
                if (appearance != chosen) {
                    chosen = appearance
                    show(appearance)
                }
            }
            StoerspielTheme(dark) {
                CompositionLocalProvider(LocalDialogDim provides { amount -> DialogDim(amount) }) {
                    Surface(Modifier.fillMaxSize()) { Content() }
                }
            }
        }
    }

    /** What the window and the system bars show of [appearance]; the screens get it from the theme. */
    private fun show(appearance: Appearance) {
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val dark = appearance.isDark(night == Configuration.UI_MODE_NIGHT_YES)
        val bars = if (dark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(bars, bars)
        window.setBackgroundDrawable(ColorDrawable((if (dark) DarkColors else LightColors).bg.toArgb()))
        rememberForTheStart(appearance)
    }

    /**
     * The window of the start is drawn by Android before the app runs, so Android has to know the choice. Where that
     * changes the colours, Android builds the activity anew. Before Android 12 it cannot be told; there the theme turns
     * the window of the start off.
     */
    private fun rememberForTheStart(appearance: Appearance) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val night = when (appearance) {
            Appearance.LIGHT -> UiModeManager.MODE_NIGHT_NO
            Appearance.DARK -> UiModeManager.MODE_NIGHT_YES
            Appearance.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
        }
        getSystemService(UiModeManager::class.java).setApplicationNightMode(night)
    }

    // The folder can disappear or lose its permission while the app is in the background (SPEC 5.1).
    override fun onStart() {
        super.onStart()
        dataFolder.refresh()
        // Files may have changed from outside, for example through Syncthing.
        library.refresh()
        // The day may have changed (SPEC 6.0).
        today.refresh()
        log.refresh()
        training.notifications(notificationsAllowed())
    }

    private fun notificationsAllowed() = getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    /** Asks for the permission, or leads to the settings where Android does not ask any more. */
    private fun allowNotifications() {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shouldShowRequestPermissionRationale(permission)) {
            notificationPermission.launch(permission)
        } else {
            openNotificationSettings()
        }
    }

    private fun openNotificationSettings() {
        startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
        )
    }

    private fun openBatterySettings() {
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            // Some devices have no such page.
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    /**
     * A result that waits covers everything (SPEC 6.7). What was open before stays below it; if it waits from the
     * start, nothing is built yet, also because a later page would get "Back" before the form.
     */
    @Composable
    private fun Content() {
        val current by results.state.collectAsStateWithLifecycle()
        val result = current
        // Nothing flashes up before it is known.
        if (result == ResultState.Loading) return
        val covered = result is ResultState.Form
        var opened by remember { mutableStateOf(!covered) }
        if (!covered && !opened) SideEffect { opened = true }
        if (opened) {
            Pages(covered)
            Training(covered)
        }
        if (result is ResultState.Form) {
            BackHandler { moveTaskToBack(true) }
            ResultScreen(result.screen, results::onAction)
        }
    }

    @Composable
    private fun Pages(covered: Boolean) {
        val state by dataFolder.state.collectAsStateWithLifecycle()
        when (val current = state) {
            DataFolderState.Loading -> Unit
            is DataFolderState.Setup -> OnboardingScreen(current.screen) { action ->
                when (action) {
                    OnboardingAction.ChooseFolder -> folderPicker.launch(null)
                }
            }
            is DataFolderState.Ready -> Main(current.folder, covered)
        }
    }

    /** The timer lies over everything else, which stays as it is underneath. */
    @Composable
    private fun Training(covered: Boolean) {
        val screen by training.screen.collectAsStateWithLifecycle()
        val keepOn by training.keepScreenOn.collectAsStateWithLifecycle()
        DisposableEffect(keepOn) {
            if (keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
        LaunchedEffect(training) {
            training.events.collect { event ->
                when (event) {
                    TrainingEvent.AskNotifications ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsAllowed()) {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    TrainingEvent.AllowNotifications -> allowNotifications()
                }
            }
        }
        val hint by training.hintOpen.collectAsStateWithLifecycle()
        if (hint && !covered) {
            BackgroundSheet(
                starting = true,
                onBattery = ::openBatterySettings,
                onNotifications = ::openNotificationSettings,
                onContinue = training::continueStart,
                onDismiss = training::dismissHint,
            )
        }
        val current = screen?.takeUnless { covered } ?: return
        // Leaving does not end a training; it goes on in the background.
        BackHandler { moveTaskToBack(true) }
        RunScreen(current, training::onAction)
    }

    @Composable
    private fun Main(folder: Uri, covered: Boolean) {
        LaunchedEffect(folder) {
            library.open(folder)
            today.open(folder)
            starter.open(folder)
            importer.open(folder)
            backup.open(folder)
        }
        MainNavigation(
            today = { navigation ->
                val state by today.state.collectAsStateWithLifecycle()
                val resume by training.resume.collectAsStateWithLifecycle()
                TodayScreen(state.copy(resume = resume)) { action ->
                    when (action) {
                        is TodayAction.Start -> navigation.startTraining(action.id)
                        TodayAction.Resume -> training.resumeInterrupted()
                        TodayAction.EndResume -> training.endInterrupted()
                        is TodayAction.Preview -> navigation.previewPlan(action.id)
                        TodayAction.OpenSchedule -> navigation.openSchedule()
                        TodayAction.NewPlan -> navigation.newPlan()
                        TodayAction.ScanPlan -> navigation.scan()
                    }
                }
            },
            library = { navigation ->
                val state by library.state.collectAsStateWithLifecycle()
                LibraryScreen(state) { action ->
                    when (action) {
                        is LibraryAction.OpenExercise -> navigation.openExercise(action.id)
                        LibraryAction.NewExercise -> navigation.newExercise()
                        is LibraryAction.ShareExercise -> navigation.shareExercise(action.id)
                        is LibraryAction.SharePlan -> navigation.sharePlan(action.id)
                        is LibraryAction.OpenPlan -> navigation.openPlan(action.id)
                        LibraryAction.NewPlan -> navigation.newPlan()
                        LibraryAction.ScanPlan -> navigation.scan()
                        LibraryAction.OpenPlanFile -> openPlanFile()
                        LibraryAction.ConfirmDelete -> {
                            state.question?.let {
                                navigation.closeDeleted(it.id, it.kind == QuestionKind.DELETE_PLAN)
                            }
                            library.onAction(action)
                        }
                        else -> library.onAction(action)
                    }
                }
            },
            settings = { navigation ->
                val state by preferences.state.collectAsStateWithLifecycle()
                var background by rememberSaveable { mutableStateOf(false) }
                if (background) {
                    BackgroundSheet(
                        starting = false,
                        onBattery = ::openBatterySettings,
                        onNotifications = ::openNotificationSettings,
                        onContinue = {},
                        onDismiss = { background = false },
                    )
                }
                SettingsScreen(state) { action ->
                    when (action) {
                        SettingsAction.ChangeFolder -> folderPicker.launch(null)
                        SettingsAction.OpenSchedule -> navigation.openSchedule()
                        SettingsAction.Background -> background = true
                        SettingsAction.AddExamples -> importer.addExamples()
                        SettingsAction.BackUpLog -> backup.show()
                        else -> preferences.onAction(action)
                    }
                }
            },
            exerciseEditor = { id, close, share -> ExerciseEditor(folder, id, close, share) },
            planEditor = { id, close, openExercise -> PlanEditor(folder, id, close, openExercise) },
            scheduleEditor = { close -> ScheduleEditor(folder, close) },
            planPreview = { id, close, edit, start, share -> PlanPreview(folder, id, close, edit, start, share) },
            qrShare = { id, close -> QrShare(folder, id, close) },
            exerciseShare = { id, close -> QrShare(folder, id, close, exercise = true) },
            scanner = { close -> Scanner(close) },
            startTraining = { id -> training.start(folder, id) },
            log = { navigation ->
                val state by log.state.collectAsStateWithLifecycle()
                LogScreen(state) { action ->
                    when (action) {
                        is LogAction.Open -> navigation.openLogEntry(action.uuid)
                        LogAction.Retry -> log.retry()
                        LogAction.BackUp -> backup.show()
                        LogAction.ShowToday -> navigation.showToday()
                    }
                }
            },
            logEntry = { uuid, close -> LogEntry(uuid, close, covered) },
        )
        // Dialogs are windows of their own and would lie over the form. An import waits until it is gone.
        if (covered) return
        val offer by starter.state.collectAsStateWithLifecycle()
        StarterOfferDialog(offer, starter::onAction)
        Import()
        Backup()
        Undoing()
    }

    /** The offer to take a deletion back, above whichever page is shown (SPEC 6.1). */
    @Composable
    private fun Undoing() {
        val undo = (application as StoerspielApp).container.undo
        val offer by undo.offer.collectAsStateWithLifecycle()
        offer?.let { deleted ->
            // A later deletion has its own time.
            key(deleted) {
                Passing({ undo.expired(deleted) }, withAction = true) { modifier, visible ->
                    DeletedMessage(
                        deleted.name,
                        deleted.kind == Undo.Kind.TRAINING,
                        { undo.take(deleted) },
                        modifier,
                        visible,
                    )
                }
            }
        }
        val failed by undo.failed.collectAsStateWithLifecycle()
        failed?.let { name ->
            Passing(undo::failureSeen) { modifier, visible -> NotRestoredMessage(name, modifier, visible) }
        }
    }

    /** Export and import of the training log, opened from its tab and from the settings (SPEC 5.2). */
    @Composable
    private fun Backup() {
        val sheet by backup.state.collectAsStateWithLifecycle()
        val preview by importer.state.collectAsStateWithLifecycle()
        val run by training.screen.collectAsStateWithLifecycle()
        // The sheet is a window of its own and would lie over the preview of a plan or the timer.
        if (preview != null || run != null) return
        BackupSheet(sheet) { action ->
            if (action == BackupAction.PickFile) logPicker.launch(JSON_TYPES) else backup.onAction(action)
        }
        val message by backup.message.collectAsStateWithLifecycle()
        message?.let { result ->
            val text = result.text()
            Passing(backup::seen) { modifier, visible -> ResultMessage(text, modifier, visible) }
        }
    }

    /** The result of an import or export is said by a Snackbar, never by a dialog (design system, Popups). */
    @Composable
    private fun Passing(
        seen: () -> Unit,
        withAction: Boolean = false,
        message: @Composable (Modifier, Boolean) -> Unit,
    ) {
        var visible by remember { mutableStateOf(true) }
        // Whoever needs more time to read and to act gets it, as set in the system.
        val millis = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
            SNACKBAR_MILLIS,
            containsText = true,
            containsControls = withAction,
        ) ?: SNACKBAR_MILLIS
        LaunchedEffect(Unit) {
            delay(millis)
            // It leaves before it is taken away.
            visible = false
            delay(StoerspielMotion.SNACK_OUT_MILLIS.toLong())
            seen()
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            // Above the navigation or the button bar of the page below (design system, Meldung).
            // Above the navigation, which a wide window has at the left.
            val bar = if (isWideWindow()) 0.dp else BOTTOM_BAR_HEIGHT
            message(Modifier.navigationBarsPadding().padding(bottom = bar), visible)
        }
    }

    /** The preview of an import lies over the pages, which stay as they are underneath. */
    @Composable
    private fun Import() {
        val preview by importer.state.collectAsStateWithLifecycle()
        preview?.let { state ->
            BackHandler { importer.onAction(ImportAction.Close) }
            Surface(Modifier.fillMaxSize()) { ImportScreen(state, importer::onAction) }
        }
        val imported by importer.imported.collectAsStateWithLifecycle()
        if (imported) Passing(importer::seen) { modifier, visible -> ImportedMessage(modifier, visible) }
    }

    @Composable
    private fun ExerciseEditor(folder: Uri, id: String?, close: () -> Unit, share: (String) -> Unit) {
        val container = (application as StoerspielApp).container
        // Scoped to the navigation entry, so that every visit starts with a fresh editor.
        val editor = viewModel<ExerciseEditorViewModel>(factory = container.exerciseEditorFactory(folder, id))
        val state by editor.state.collectAsStateWithLifecycle()
        LaunchedEffect(editor) {
            editor.events.collect { event ->
                when (event) {
                    EditorEvent.Close -> close()
                }
            }
        }
        BackHandler { editor.onAction(ExerciseEditorAction.Back) }
        ExerciseEditorScreen(state) { action ->
            // Only offered for a saved exercise, which has an id.
            if (action == ExerciseEditorAction.Share) id?.let(share) else editor.onAction(action)
        }
    }

    @Composable
    private fun PlanPreview(
        folder: Uri,
        id: String,
        close: () -> Unit,
        edit: (String) -> Unit,
        start: (String) -> Unit,
        share: (String) -> Unit,
    ) {
        val container = (application as StoerspielApp).container
        val preview = viewModel<PlanPreviewViewModel>(factory = container.planPreviewFactory(folder, id))
        val state by preview.state.collectAsStateWithLifecycle()
        // A plan that is gone from the folder meanwhile has no details any more.
        var there by remember { mutableStateOf(false) }
        LaunchedEffect(state.status) {
            if (state.status == EditorStatus.READY) there = true
            if (state.status == EditorStatus.MISSING && there) close()
        }
        PlanPreviewScreen(
            state,
            onBack = close,
            onStart = { start(preview.currentId) },
            onEdit = { edit(preview.currentId) },
            onShare = { share(preview.currentId) },
        )
    }

    @Composable
    private fun LogEntry(uuid: String, close: () -> Unit, covered: Boolean) {
        val container = (application as StoerspielApp).container
        // Scoped to the page, so that every visit starts anew.
        val model = viewModel<LogEntryViewModel>(factory = container.logEntryFactory(uuid, log))
        val state by model.state.collectAsStateWithLifecycle()
        LaunchedEffect(state.closed) { if (state.closed) close() }
        BackHandler { model.onAction(LogEntryAction.Back) }
        // Its questions are windows of their own and would lie over the form.
        LogEntryScreen(if (covered) state.withoutQuestions() else state, model::onAction)
    }

    @Composable
    private fun Scanner(close: () -> Unit) {
        val container = (application as StoerspielApp).container
        val model = viewModel<ScanViewModel>(factory = container.scanFactory())
        val state by model.state.collectAsStateWithLifecycle()
        fun granted() = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        var access by remember { mutableStateOf(if (granted()) CameraAccess.GRANTED else CameraAccess.ASK) }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            access = if (it) CameraAccess.GRANTED else CameraAccess.DENIED
        }
        // Asked for when scanning, not before (SPEC §7).
        LaunchedEffect(Unit) { if (access == CameraAccess.ASK) permission.launch(Manifest.permission.CAMERA) }
        // It may have been allowed in the settings of Android meanwhile.
        LifecycleResumeEffect(Unit) {
            if (granted() && access != CameraAccess.NONE) access = CameraAccess.GRANTED
            onPauseOrDispose {}
        }
        LaunchedEffect(state.done) { if (state.done) close() }
        ScanScreen(
            state.copy(access = access),
            { action ->
                when (action) {
                    ScanAction.Cancel -> close()
                    ScanAction.Allow -> permission.launch(Manifest.permission.CAMERA)
                    ScanAction.OpenSettings -> startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$packageName"),
                        ),
                    )
                    ScanAction.OpenFile -> {
                        close()
                        openPlanFile()
                    }
                    ScanAction.Restart -> model.onAction(action)
                }
            },
        ) { QrCamera(model::onCode, { access = CameraAccess.NONE }, it) }
    }

    @Composable
    private fun QrShare(folder: Uri, id: String, close: () -> Unit, exercise: Boolean = false) {
        val container = (application as StoerspielApp).container
        val model = viewModel<QrShareViewModel>(factory = container.qrShareFactory(folder, id, exercise))
        // It may lie above the exercise editor, which handles back itself.
        BackHandler { close() }
        val state by model.state.collectAsStateWithLifecycle()
        // As bright as the screen gets, and on as long as the codes are shown (SPEC 6.6).
        DisposableEffect(Unit) {
            fun brightness(value: Float) {
                window.attributes = window.attributes.apply { screenBrightness = value }
            }
            brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL)
            window.decorView.keepScreenOn = true
            onDispose {
                brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
                window.decorView.keepScreenOn = false
            }
        }
        val scope = rememberCoroutineScope()
        QrShareScreen(state) { action ->
            when (action) {
                QrShareAction.Close -> close()
                QrShareAction.ShareFile -> scope.launch {
                    val intent = withContext(Dispatchers.IO) { model.file()?.let { shareIntent(applicationContext, it) } }
                    intent?.let(::startActivity)
                }
                else -> model.onAction(action)
            }
        }
    }

    @Composable
    private fun ScheduleEditor(folder: Uri, close: () -> Unit) {
        val container = (application as StoerspielApp).container
        val editor = viewModel<ScheduleViewModel>(factory = container.scheduleFactory(folder))
        val state by editor.state.collectAsStateWithLifecycle()
        LaunchedEffect(editor) {
            editor.events.collect { event -> if (event == EditorEvent.Close) close() }
        }
        BackHandler { editor.onAction(ScheduleAction.Back) }
        ScheduleScreen(state, editor::onAction)
    }

    @Composable
    private fun PlanEditor(folder: Uri, id: String?, close: () -> Unit, openExercise: (String) -> Unit) {
        val container = (application as StoerspielApp).container
        // Scoped to the navigation entry, so that every visit starts with a fresh editor.
        val editor = viewModel<PlanEditorViewModel>(factory = container.planEditorFactory(folder, id))
        val state by editor.state.collectAsStateWithLifecycle()
        LaunchedEffect(editor) {
            editor.events.collect { event -> if (event == EditorEvent.Close) close() }
        }
        BackHandler { editor.onAction(PlanEditorAction.Back) }
        PlanEditorScreen(state) { action ->
            when (action) {
                is PlanEditorAction.OpenExercise -> openExercise(action.id)
                else -> editor.onAction(action)
            }
        }
    }
}
