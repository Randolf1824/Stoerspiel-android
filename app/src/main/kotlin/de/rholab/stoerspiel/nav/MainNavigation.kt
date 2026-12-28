// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.nav

import androidx.compose.runtime.SideEffect
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import de.rholab.stoerspiel.ui.components.NavigationRail
import de.rholab.stoerspiel.ui.components.NothingOpen
import kotlinx.coroutines.delay
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.rholab.stoerspiel.ui.components.BottomNavigation
import de.rholab.stoerspiel.ui.components.MainTab
import de.rholab.stoerspiel.ui.components.outOfReach
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

enum class SlideDirection { FROM_LEFT, FROM_RIGHT }

/** A page further right comes in from the right, a page further left from the left (design-projekt.md, Bewegung). */
internal fun slideDirection(from: MainTab, to: MainTab) =
    if (to.ordinal > from.ordinal) SlideDirection.FROM_RIGHT else SlideDirection.FROM_LEFT

/** What the pages of the tabs can ask the navigation to do. */
class MainActions(
    val openExercise: (id: String) -> Unit,
    val newExercise: () -> Unit,
    val shareExercise: (id: String) -> Unit,
    val sharePlan: (id: String) -> Unit,
    val openPlan: (id: String) -> Unit,
    val newPlan: () -> Unit,
    val openSchedule: () -> Unit,
    val previewPlan: (id: String) -> Unit,
    val scan: () -> Unit,
    val startTraining: (id: String) -> Unit,
    val openLogEntry: (uuid: String) -> Unit,
    /** An exercise or plan was deleted in the list: its page beside it closes without asking (SPEC 6.11). */
    val closeDeleted: (id: String, plan: Boolean) -> Unit,
    /** The same as a tap on the tab "Today". */
    val showToday: () -> Unit,
)

// Which editor is open; kept over a rotation. An id cannot contain ":" so the two kinds cannot be mixed up.
private const val NEW_EXERCISE = "new"
private const val EXERCISE_PREFIX = "exercise:"
private const val NEW_PLAN = "plan-new"
private const val PLAN_PREFIX = "plan:"
private const val SCHEDULE = "schedule"
private const val PREVIEW_PREFIX = "preview:"
private const val SHARE_PREFIX = "share:"
private const val SHARE_EXERCISE_PREFIX = "share-exercise:"
private const val LOG_ENTRY_PREFIX = "log:"
private const val SCAN = "scan"

// Details of a plan, its editor, an exercise of it, the codes of that exercise.
private const val DEPTH = 4

// SPEC 6.11: from this size on the list and its page stand side by side.
private val WIDE_WIDTH = 840.dp
private val WIDE_HEIGHT = 480.dp
private val LIST_WIDTH = 420.dp

// 560 dp of text and its margins.
private val PAGE_WIDTH = 608.dp

// A page that does not leave at once asks something first; then what was tapped is forgotten.
private const val LEAVE_STEPS = 3
private const val LEAVE_STEP_MILLIS = 150L

/** Whether the window is large enough for the navigation at the left and a list beside its page (SPEC 6.11). */
@Composable
internal fun isWideWindow(): Boolean {
    val window = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { window.width >= WIDE_WIDTH.toPx() && window.height >= WIDE_HEIGHT.toPx() }
}

/** The tabs whose page stands beside their list in a wide window. */
private val MainTab.hasList get() = this == MainTab.LIBRARY || this == MainTab.LOG

/**
 * Gives every open editor its own store for its ViewModel and empties it when the editor is closed. A reopened editor
 * therefore starts fresh, while a rotation keeps what was typed.
 */
internal class EditorStores : ViewModel() {
    private val stores = HashMap<String, ViewModelStore>()

    fun owner(key: String): ViewModelStoreOwner {
        val store = stores.getOrPut(key) { ViewModelStore() }
        return object : ViewModelStoreOwner {
            override val viewModelStore = store
        }
    }

    fun release(key: String) {
        stores.remove(key)?.clear()
    }

    override fun onCleared() {
        stores.values.forEach { it.clear() }
        stores.clear()
    }
}

/**
 * The places of the app (SPEC 6.0): the main page behind the bottom navigation, and the pages that lie over it without
 * the bottom navigation and slide in from the right. Such pages lie on each other, so that going back leads to the one
 * before, with everything in it that is not saved.
 *
 * Everything that is built is built before it moves, and moving only shifts finished pages (like the Android home
 * screen). The tabs are built once and only moved. An editor is built outside the screen first and starts to slide in
 * with the next frame; building it during the movement made the movement stutter. The tabs stay under the editor,
 * so closing it is instant and the page is as it was (scroll position, search text).
 *
 * @param planPreview `edit` and `start` open the plan editor and the training above the details
 * @param startTraining starts the training of a plan; it is no page of the navigation, which would be restored after a
 *   death of the process and start again
 * @param exerciseEditor `id` is `null` for a new exercise; `close` leaves the editor
 * @param planEditor `id` is `null` for a new plan; `close` leaves the editor; `openExercise` opens the editor of
 *   an exercise above the plan, which stays as it is and is there again afterwards
 * @param logEntry the page of one training of the [log]
 */
@Composable
fun MainNavigation(
    today: @Composable (MainActions) -> Unit,
    library: @Composable (MainActions) -> Unit,
    settings: @Composable (MainActions) -> Unit,
    exerciseEditor: @Composable (id: String?, close: () -> Unit, share: (String) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    planEditor: @Composable (id: String?, close: () -> Unit, openExercise: (String) -> Unit) -> Unit = { _, _, _ -> },
    scheduleEditor: @Composable (close: () -> Unit) -> Unit = {},
    planPreview: @Composable (
        id: String,
        close: () -> Unit,
        edit: (String) -> Unit,
        start: (String) -> Unit,
        share: (String) -> Unit,
    ) -> Unit = { _, _, _, _, _ -> },
    qrShare: @Composable (id: String, close: () -> Unit) -> Unit = { _, _ -> },
    exerciseShare: @Composable (id: String, close: () -> Unit) -> Unit = { _, _ -> },
    scanner: @Composable (close: () -> Unit) -> Unit = {},
    startTraining: (id: String) -> Unit = {},
    log: @Composable (MainActions) -> Unit = {},
    logEntry: @Composable (uuid: String, close: () -> Unit) -> Unit = { _, _ -> },
) {
    // The keys of the open pages, the lowest first, one per line; an id cannot contain a line break.
    var open by rememberSaveable { mutableStateOf("") }
    fun pages() = if (open.isEmpty()) emptyList() else open.split('\n')
    fun show(keys: List<String>) {
        open = keys.joinToString("\n")
    }
    // 0 = page outside the screen, 1 = in place. Pages that come back after a rotation are in place.
    val progress = remember {
        val restored = pages().size
        List(DEPTH) { Animatable(if (it < restored) 1f else 0f) }
    }
    val scope = rememberCoroutineScope()
    val start = rememberUpdatedState(startTraining)
    val tabs = rememberTabsState()
    val wide = isWideWindow()
    val beside = wide && tabs.selected.hasList
    val paneNow = rememberUpdatedState(beside)
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    // What replaces the page beside the list, once that has left.
    var replacement by remember { mutableStateOf<(() -> Unit)?>(null) }
    var closing by remember { mutableStateOf(false) }
    val depth = pages().size
    LaunchedEffect(replacement, depth) {
        if (replacement == null || depth == 0) return@LaunchedEffect
        // Pressed like "Back". Something inside the page may close first (the drawing, a list to choose from); a page
        // with unsaved changes asks and stays, then what was tapped is forgotten.
        repeat(LEAVE_STEPS) {
            back?.onBackPressed()
            delay(LEAVE_STEP_MILLIS)
            if (closing) return@LaunchedEffect
        }
        replacement = null
    }

    fun leaveFor(next: () -> Unit) {
        closing = false
        replacement = next
    }
    // `close` is declared below the actions.
    val closeKey = remember { mutableStateOf<(String) -> Unit>({}) }
    val actions = remember {
        // From a tab only while nothing lies over it, so that two quick taps open one page.
        fun open(key: String) {
            val keys = pages()
            if (keys.isEmpty()) {
                show(listOf(key))
            } else if (paneNow.value && keys.first() != key) {
                leaveFor { show(listOf(key)) }
            }
        }
        MainActions(
            openExercise = { id -> open(EXERCISE_PREFIX + id) },
            newExercise = { open(NEW_EXERCISE) },
            shareExercise = { id -> open(SHARE_EXERCISE_PREFIX + id) },
            sharePlan = { id -> open(SHARE_PREFIX + id) },
            openPlan = { id -> open(PLAN_PREFIX + id) },
            newPlan = { open(NEW_PLAN) },
            openSchedule = { open(SCHEDULE) },
            previewPlan = { id -> open(PREVIEW_PREFIX + id) },
            startTraining = { id -> start.value(id) },
            closeDeleted = { id, plan -> closeKey.value((if (plan) PLAN_PREFIX else EXERCISE_PREFIX) + id) },
            scan = { open(SCAN) },
            openLogEntry = { uuid -> open(LOG_ENTRY_PREFIX + uuid) },
            showToday = { if (pages().isEmpty()) tabs.select(MainTab.TODAY) },
        )
    }
    val stores = viewModel<EditorStores>(factory = viewModelFactory { initializer { EditorStores() } })

    /** Opens a page over [parent], if that is still the top one. */
    fun push(parent: String, key: String) {
        val keys = pages()
        if (keys.lastOrNull() == parent && keys.size < DEPTH) show(keys + key)
    }

    /** Closes the page with [key] and what lies over it; a second call for the same page changes nothing. */
    fun close(key: String) {
        val at = pages().indexOf(key)
        if (at < 0) return
        closing = true
        scope.launch {
            progress[at].animateTo(0f, tween(SLIDE_MILLIS, easing = LinearOutSlowInEasing))
            val keys = pages()
            if (keys.getOrNull(at) != key) return@launch
            keys.drop(at).forEach(stores::release)
            progress.drop(at + 1).forEach { it.snapTo(0f) }
            show(keys.take(at))
            closing = false
            val next = replacement
            if (at == 0 && next != null) {
                replacement = null
                next()
            }
        }
    }

    SideEffect { closeKey.value = ::close }

    fun selectTab(tab: MainTab) {
        if (pages().isEmpty()) tabs.select(tab) else if (tab != tabs.selected) leaveFor { tabs.select(tab) }
    }

    val keys = pages()
    // Where the pane beside the list begins: after the navigation and the list.
    var railWidth by remember { mutableIntStateOf(0) }
    val paneStart = with(LocalDensity.current) { railWidth.toDp() } + LIST_WIDTH
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                // Beside the list a page covers nothing of the tabs, which stay where they are and usable.
                .graphicsLayer { translationX = if (beside) 0f else -progress[0].value * size.width / 3 }
                .outOfReach(keys.isNotEmpty() && !beside) { !beside && keys.isNotEmpty() && progress[0].value == 1f },
        ) {
            Tabs(
                tabs,
                wide,
                ::selectTab,
                { railWidth = it },
                { today(actions) },
                { library(actions) },
                { log(actions) },
                { settings(actions) },
                backEnabled = keys.isEmpty(),
            )
        }
        Box(
            Modifier.fillMaxSize()
                .then(if (beside) Modifier.padding(start = paneStart).clipToBounds() else Modifier),
        ) {
            keys.forEachIndexed { index, page ->
                key(page) {
                    SlideIn(page, progress[index])
                    EditorLayer(
                    page,
                    stores,
                    progress[index],
                    progress.getOrNull(index + 1),
                    index < keys.lastIndex,
                    if (beside) Modifier.widthIn(max = PAGE_WIDTH) else Modifier,
                ) {
                        // Before the content: a page that handles the back button itself (it may ask first) wins.
                        BackHandler { close(page) }
                        val back = { close(page) }
                        val id = page.substringAfter(':')
                        when {
                            page.startsWith(PREVIEW_PREFIX) -> planPreview(
                                id,
                                back,
                                { push(page, PLAN_PREFIX + it) },
                                { startTraining(it) },
                                { push(page, SHARE_PREFIX + it) },
                            )
                            page.startsWith(SHARE_PREFIX) -> qrShare(id, back)
                            page.startsWith(SHARE_EXERCISE_PREFIX) -> exerciseShare(id, back)
                            page.startsWith(LOG_ENTRY_PREFIX) -> logEntry(id, back)
                            page == SCHEDULE -> scheduleEditor(back)
                            page == SCAN -> scanner(back)
                            page == NEW_PLAN -> planEditor(null, back) { push(page, EXERCISE_PREFIX + it) }
                            page.startsWith(PLAN_PREFIX) -> planEditor(id, back) { push(page, EXERCISE_PREFIX + it) }
                            else -> exerciseEditor(exerciseId(page), back) { push(page, SHARE_EXERCISE_PREFIX + it) }
                        }
                    }
                }
            }
        }
    }
}

/** The id of the exercise the key stands for; `null` for a new exercise. */
private fun exerciseId(key: String) =
    if (key.startsWith(EXERCISE_PREFIX)) key.removePrefix(EXERCISE_PREFIX) else null

/** Built outside the screen; two frames later (so that the building is over) the page slides in. */
@Composable
private fun SlideIn(key: String?, progress: Animatable<Float, *>) {
    LaunchedEffect(key) {
        if (key != null && progress.value == 0f) {
            withFrameNanos { }
            withFrameNanos { }
            progress.animateTo(1f, tween(SLIDE_MILLIS, easing = LinearOutSlowInEasing))
        }
    }
}

/**
 * One editor over what lies below it, with its own ViewModel store.
 *
 * @param covered how far the layer above has come in; this one gives way by a third, like the tabs
 * @param hidden another editor lies above, so this one is out of reach of a screen reader
 */
@Composable
private fun EditorLayer(
    key: String,
    stores: EditorStores,
    progress: Animatable<Float, *>,
    covered: Animatable<Float, *>? = null,
    hidden: Boolean = false,
    width: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                translationX = (1f - progress.value - (covered?.value ?: 0f) / 3) * size.width
            }
            .background(StoerspielTheme.colors.bg)
            // A touch on an empty spot must not reach the buttons of what lies below.
            .pointerInput(Unit) {}
            .outOfReach(hidden) { hidden && covered?.value == 1f },
    ) {
        key(key) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides stores.owner(key)) {
                Box(width) { content() }
            }
        }
    }
}

/** Which page of the tabs is in view, and the movement between two of them. */
private class TabsState(selected: MutableState<MainTab>, private val scope: CoroutineScope) {
    var selected by selected
        private set
    var leaving by mutableStateOf<MainTab?>(null)
        private set
    var direction by mutableStateOf(SlideDirection.FROM_RIGHT)
        private set
    val progress = Animatable(1f)

    fun select(tab: MainTab) {
        if (tab == selected) return
        leaving = selected
        direction = slideDirection(selected, tab)
        selected = tab
        scope.launch {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(SLIDE_MILLIS, easing = LinearOutSlowInEasing))
            leaving = null
        }
    }
}

@Composable
private fun rememberTabsState(): TabsState {
    val selected = rememberSaveable { mutableStateOf(MainTab.TODAY) }
    val scope = rememberCoroutineScope()
    return remember { TabsState(selected, scope) }
}

@Composable
private fun Tabs(
    state: TabsState,
    wide: Boolean,
    onSelect: (MainTab) -> Unit,
    onRailWidth: (Int) -> Unit,
    today: @Composable () -> Unit,
    library: @Composable () -> Unit,
    log: @Composable () -> Unit,
    settings: @Composable () -> Unit,
    backEnabled: Boolean,
) {
    val selected = state.selected
    val leaving = state.leaving

    // The pages that are not shown are built right after the first frame, not at the first tap.
    var warmedUp by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        warmedUp = true
    }

    BackHandler(enabled = backEnabled && selected != MainTab.TODAY) { state.select(MainTab.TODAY) }

    Row(Modifier.fillMaxSize()) {
      if (wide) NavigationRail(selected, onSelect, Modifier.onSizeChanged { onRailWidth(it.width) })
      Column(Modifier.weight(1f).fillMaxHeight()) {
        // The pages that are not shown wait beside this area; they must not reach over the navigation at the left,
        // where they would be drawn and take its taps.
        Box(Modifier.weight(1f).fillMaxSize().clipToBounds()) {
            if (wide && selected.hasList) NothingOpen(Modifier.padding(start = LIST_WIDTH))
            for (tab in MainTab.entries) {
                val shown = tab == selected || tab == leaving
                if (!shown && !warmedUp) continue
                Box(
                    Modifier.fillMaxSize()
                        .layout { measurable, constraints ->
                            val list = wide && tab.hasList
                            val width = if (list) minOf(LIST_WIDTH.roundToPx(), constraints.maxWidth) else null
                            val placeable = measurable.measure(
                                width?.let { constraints.copy(minWidth = it, maxWidth = it) } ?: constraints,
                            )
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.placeWithLayer(0, 0) {
                                    val position = offset(tab, selected, leaving, state.direction, state.progress.value)
                                    translationX = position * constraints.maxWidth
                                }
                            }
                        }
                        // A page can be wider inside than the screen (the two lists of the library lie side by
                        // side); what is beyond its own edge must not show on the neighbouring page. After the
                        // layout above, so that the clip moves with the page.
                        .clipToBounds()
                        // The other pages are out of sight.
                        .outOfReach(tab != selected) { !shown },
                ) {
                    when (tab) {
                        MainTab.TODAY -> today()
                        MainTab.LIBRARY -> library()
                        MainTab.LOG -> log()
                        MainTab.SETTINGS -> settings()
                    }
                }
            }
        }
        if (!wide) BottomNavigation(selected, onSelect)
      }
    }
}

/** Position of a page in widths of the screen: 0 is in view, 1 is one screen to the right. */
private fun offset(
    tab: MainTab,
    selected: MainTab,
    leaving: MainTab?,
    direction: SlideDirection,
    progress: Float,
): Float {
    val side = if (direction == SlideDirection.FROM_RIGHT) 1f else -1f
    return when (tab) {
        selected -> side * (1f - progress)
        leaving -> -side * progress
        // Out of sight, on the side it would come from.
        else -> if (tab.ordinal > selected.ordinal) 1f else -1f
    }
}
