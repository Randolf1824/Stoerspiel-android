// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.library

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.library.LibrarySort
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.ui.components.AppDialog
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.DialogAction
import de.rholab.stoerspiel.ui.components.EmptyState
import de.rholab.stoerspiel.ui.components.MiniTable
import de.rholab.stoerspiel.ui.components.OutlineButton
import de.rholab.stoerspiel.ui.components.OutlineIconButton
import de.rholab.stoerspiel.ui.components.PlanRow
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.SearchField
import de.rholab.stoerspiel.ui.components.Segments
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.components.Tabs
import de.rholab.stoerspiel.ui.components.label
import de.rholab.stoerspiel.ui.components.outOfReach
import de.rholab.stoerspiel.ui.diagram.DiagramView
import de.rholab.stoerspiel.ui.icons.BinIcon
import de.rholab.stoerspiel.ui.icons.CloseIcon
import de.rholab.stoerspiel.ui.icons.CopyIcon
import de.rholab.stoerspiel.ui.icons.FilterIcon
import de.rholab.stoerspiel.ui.icons.PlusIcon
import de.rholab.stoerspiel.ui.icons.ReceiveIcon
import de.rholab.stoerspiel.ui.icons.ShareIcon
import de.rholab.stoerspiel.ui.icons.SortIcon
import de.rholab.stoerspiel.ui.icons.WarningIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.resources.copy_confirm
import de.rholab.stoerspiel.ui.resources.copy_text
import de.rholab.stoerspiel.ui.resources.copy_title
import de.rholab.stoerspiel.ui.resources.delete_confirm
import de.rholab.stoerspiel.ui.resources.delete_text
import de.rholab.stoerspiel.ui.resources.delete_title
import de.rholab.stoerspiel.ui.resources.delete_used
import de.rholab.stoerspiel.ui.resources.editor_cancel
import de.rholab.stoerspiel.ui.resources.editor_copy_suffix
import de.rholab.stoerspiel.ui.resources.empty_exercises
import de.rholab.stoerspiel.ui.resources.empty_filters
import de.rholab.stoerspiel.ui.resources.empty_search
import de.rholab.stoerspiel.ui.resources.empty_search_filters
import de.rholab.stoerspiel.ui.resources.library_clear_filters
import de.rholab.stoerspiel.ui.resources.library_copy
import de.rholab.stoerspiel.ui.resources.library_copy_failed
import de.rholab.stoerspiel.ui.resources.library_delete
import de.rholab.stoerspiel.ui.resources.library_delete_failed
import de.rholab.stoerspiel.ui.resources.library_share
import de.rholab.stoerspiel.ui.resources.plan_delete_days
import de.rholab.stoerspiel.ui.resources.plan_delete_failed
import de.rholab.stoerspiel.ui.resources.plan_delete_title
import de.rholab.stoerspiel.ui.resources.today_empty_text
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import kotlin.math.abs
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val SLIDE_MILLIS = 250

// Below this height, a phone held across, a header that stays would leave no room for the list (SPEC 6.1).
private val LOW_WINDOW = 480.dp

// A low window has room for heading, tabs and buttons on one line from this width on; larger type needs more.
private val ONE_LINE_WIDTH = 600.dp
private val ONE_LINE_WIDTH_PER_FONT_SCALE = 300.dp

// From here on the buttons of an exercise stand below its name, which would break within words beside them.
private const val LARGE_TEXT = 1.4f

/** Exercises and plans of the data folder (SPEC 6.1), after the library screen of the design system. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(state: LibraryUiState, onAction: (LibraryAction) -> Unit) =
    LibraryScreen(state, keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0, onAction)

/** With the keyboard as a parameter: a test cannot open one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryScreen(state: LibraryUiState, keyboardOpen: Boolean, onAction: (LibraryAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    var receiving by remember { mutableStateOf(false) }
    // The window, not the room that is left: the keyboard must not rearrange the page while something is typed.
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val low = window.height > 0 && with(density) { window.height.toDp() } < LOW_WINDOW
    val oneLine = low && with(density) {
        window.width.toDp() >= ONE_LINE_WIDTH + ONE_LINE_WIDTH_PER_FONT_SCALE * (fontScale - 1f).coerceAtLeast(0f)
    }
    // Above the keyboard of a low window there is room for the search field only if the heading steps back.
    val typing = low && keyboardOpen
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = if (typing) 0.dp else dimensions.pageTop),
    ) {
        val title = @Composable { modifier: Modifier ->
            Text(
                stringResource(Res.string.library_title),
                modifier.semantics { heading() },
                style = StoerspielTheme.typography.title,
                maxLines = 1,
            )
        }
        val buttons = @Composable {
            if (state.status == LibraryStatus.READY) {
                val exercises = state.tab == LibraryTab.EXERCISES
                OutlineIconButton(
                    ReceiveIcon,
                    stringResource(Res.string.import_receive),
                    { receiving = true },
                    Modifier.padding(end = dimensions.space3),
                )
                OutlineIconButton(
                    PlusIcon,
                    stringResource(if (exercises) Res.string.library_new_exercise else Res.string.library_new_plan),
                    { onAction(if (exercises) LibraryAction.NewExercise else LibraryAction.NewPlan) },
                )
            }
        }
        val tabs = @Composable { modifier: Modifier ->
            Tabs(
                labels = LibraryTab.entries.map {
                    stringResource(
                        when (it) {
                            LibraryTab.EXERCISES -> Res.string.library_tab_exercises
                            LibraryTab.PLANS -> Res.string.library_tab_plans
                        },
                    )
                },
                selected = state.tab.ordinal,
                onSelect = { onAction(LibraryAction.SelectTab(LibraryTab.entries[it])) },
                modifier = modifier,
            )
        }
        if (!typing) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = dimensions.space6),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (oneLine) {
                    title(Modifier)
                    tabs(Modifier.weight(1f).padding(horizontal = dimensions.space4))
                } else {
                    title(Modifier.weight(1f))
                }
                buttons()
            }
            if (!oneLine) tabs(Modifier.padding(top = dimensions.space4))
        }
        when (state.status) {
            LibraryStatus.LOADING -> Unit
            LibraryStatus.FAILED -> Warning(stringResource(Res.string.library_failed))
            LibraryStatus.READY -> {
                // Above the list, so that it is seen wherever the list is scrolled to.
                if (state.tab == LibraryTab.EXERCISES) state.failure?.let { Failure(it) }
                Lists(state, low, onAction)
            }
        }
    }
    if (state.status == LibraryStatus.READY && state.filtersOpen) {
        FilterSheet(state, onAction)
    }
    QuestionDialog(state.question, onAction)
    if (receiving) ReceiveSheet({ receiving = false }, onAction)
}

/** The two ways a plan of somebody else comes in. */
@Composable
private fun ReceiveSheet(onDismiss: () -> Unit, onAction: (LibraryAction) -> Unit) {
    AppSheet(onDismiss = onDismiss) { closer ->
        SheetHeader(stringResource(Res.string.import_receive))
        for ((label, action) in listOf(
            Res.string.import_scan to LibraryAction.ScanPlan,
            Res.string.import_open_file to LibraryAction.OpenPlanFile,
        )) {
            HorizontalDivider(color = StoerspielTheme.colors.rule)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .clickable(null, RowPressIndication, role = Role.Button) { closer.close { onAction(action) } },
                contentAlignment = Alignment.CenterStart,
            ) { Text(stringResource(label), style = StoerspielTheme.typography.body) }
        }
    }
}

/**
 * The lists of both tabs lie side by side and slide with the tab indicator (design-projekt.md, Bewegung); both are
 * built, so that nothing is built during the movement. The one out of sight is out of reach.
 */
@Composable
private fun Lists(state: LibraryUiState, low: Boolean, onAction: (LibraryAction) -> Unit) {
    // Both fields show the same text; it is kept here so that the hidden one does not hold an old text.
    var query by remember { mutableStateOf(state.query) }
    val position by animateFloatAsState(
        state.tab.ordinal.toFloat(),
        tween(SLIDE_MILLIS, easing = LinearOutSlowInEasing),
    )
    Box(Modifier.fillMaxSize()) {
        for (tab in LibraryTab.entries) {
            val offset = tab.ordinal - position
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { translationX = offset * size.width }
                    .outOfReach(abs(offset) >= 1f),
            ) {
                Entries(state.copy(tab = tab), query, { query = it }, low, onAction)
            }
        }
    }
}

private fun LibraryUiState.filtered() = categories.isNotEmpty() || playStyles.isNotEmpty() || rubbers.isNotEmpty()

@Composable
private fun Entries(
    state: LibraryUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    low: Boolean,
    onAction: (LibraryAction) -> Unit,
) {
    val dimensions = StoerspielTheme.dimensions
    val exercises = state.tab == LibraryTab.EXERCISES
    val broken = if (exercises) state.brokenExercises else state.brokenPlans
    val count = if (exercises) state.exercises.size else state.plans.size
    val filtered = exercises && state.filtered()
    val narrowed = state.query.isNotEmpty() || filtered
    val largeText = LocalDensity.current.fontScale >= LARGE_TEXT

    val header = @Composable { modifier: Modifier ->
        Column(modifier) {
            Row(
                Modifier.padding(top = dimensions.space5),
                horizontalArrangement = Arrangement.spacedBy(dimensions.space2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchField(
                    value = query,
                    hint = stringResource(
                        if (exercises) Res.string.library_search_exercises else Res.string.library_search_plans,
                    ),
                    onValueChange = {
                        onQueryChange(it)
                        onAction(LibraryAction.Search(it))
                    },
                    modifier = Modifier.weight(1f),
                )
                // Plans have nothing to filter; their order is chosen with the sort button below.
                if (exercises) {
                    OutlineIconButton(
                        FilterIcon,
                        stringResource(Res.string.library_filter),
                        { onAction(LibraryAction.ToggleFilters) },
                    )
                }
            }
            if (filtered) {
                ActiveFilters(
                    state.categories,
                    state.playStyles,
                    state.rubbers,
                    onCategory = { onAction(LibraryAction.ToggleCategory(it)) },
                    onPlayStyle = { onAction(LibraryAction.TogglePlayStyle(it)) },
                    onRubber = { onAction(LibraryAction.ToggleRubber(it)) },
                    onClear = { onAction(LibraryAction.ClearFilters) },
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = dimensions.space3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    pluralStringResource(
                        if (exercises) Res.plurals.library_exercise_count else Res.plurals.library_plan_count,
                        count,
                        count,
                    ),
                    Modifier.weight(1f),
                    style = StoerspielTheme.typography.meta,
                    color = StoerspielTheme.colors.mute,
                )
                SortButton(stringResource(state.sort.label)) { onAction(LibraryAction.ToggleFilters) }
            }
            HorizontalDivider(color = StoerspielTheme.colors.rule)
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Search, filters and order stay; only the list below them scrolls, except in a low window (SPEC 6.1).
        if (!low) header(Modifier.padding(horizontal = dimensions.space6))
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(horizontal = dimensions.space6)) {
            if (low) item(key = "header") { header(Modifier) }
            items(broken) { BrokenEntry(it) }
            if (exercises) {
                items(state.exercises) { row ->
                    val buttons = @Composable { ExerciseButtons(row, onAction) }
                    PlanRow(
                        title = row.name,
                        meta = stringResource(row.category.label) + " · " + row.duration,
                        onClick = { onAction(LibraryAction.OpenExercise(row.id)) },
                        // The category is written beside its icon, so the icon needs no description.
                        metaIcon = row.category.icon,
                        leading = {
                            DiagramView(row.diagram ?: NoDiagram, Modifier.size(40.dp, 56.dp), detail = false)
                        },
                        trailing = buttons.takeUnless { largeText },
                        details = buttons.takeIf { largeText },
                    )
                }
            } else {
                items(state.plans) { row ->
                    val buttons = @Composable { PlanButtons(row, onAction) }
                    PlanRow(
                        title = row.name,
                        meta = stringResource(Res.string.library_entries, row.entries),
                        onClick = { onAction(LibraryAction.OpenPlan(row.id)) },
                        leading = { MiniTable() },
                        trailing = buttons.takeUnless { largeText },
                        details = {
                            if (row.missing > 0) {
                                Warning(stringResource(Res.string.library_missing, row.missing), inset = false)
                            }
                            if (largeText) buttons()
                        },
                    )
                }
            }
            if (count == 0 && (narrowed || broken.isEmpty())) {
                item {
                    val title = when {
                        narrowed -> Res.string.library_no_match
                        exercises -> Res.string.library_no_exercises
                        else -> Res.string.library_no_plans
                    }
                    val text = when {
                        state.query.isNotEmpty() && filtered -> stringResource(Res.string.empty_search_filters, state.query)
                        state.query.isNotEmpty() -> stringResource(Res.string.empty_search, state.query)
                        narrowed -> stringResource(Res.string.empty_filters)
                        exercises -> stringResource(Res.string.empty_exercises)
                        else -> stringResource(Res.string.today_empty_text)
                    }
                    EmptyState(stringResource(title), Modifier.padding(vertical = dimensions.space5), text) {
                        if (filtered) {
                            OutlineButton(
                                stringResource(Res.string.library_clear_filters),
                                CloseIcon,
                                { onAction(LibraryAction.ClearFilters) },
                                Modifier.fillMaxWidth().padding(top = dimensions.space3),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Failure(failure: LibraryFailure) {
    val message = when (failure) {
        LibraryFailure.COPY -> Res.string.library_copy_failed
        LibraryFailure.DELETE -> Res.string.library_delete_failed
        LibraryFailure.DELETE_PLAN -> Res.string.plan_delete_failed
    }
    Box(Modifier.padding(start = StoerspielTheme.dimensions.space6, top = StoerspielTheme.dimensions.space3)) {
        Warning(stringResource(message), inset = false)
    }
}

/**
 * Share, copy and delete for an exercise; the last two ask first (SPEC 6.1). Tapping them does not open the exercise.
 */
@Composable
private fun ExerciseButtons(row: ExerciseRow, onAction: (LibraryAction) -> Unit) = RowButtons {
    SmallIconButton(ShareIcon, stringResource(Res.string.library_share, row.name)) {
        onAction(LibraryAction.ShareExercise(row.id))
    }
    SmallIconButton(CopyIcon, stringResource(Res.string.library_copy, row.name)) {
        onAction(LibraryAction.AskCopy(row.id))
    }
    SmallIconButton(BinIcon, stringResource(Res.string.library_delete, row.name)) {
        onAction(LibraryAction.AskDelete(row.id))
    }
}

/** Share and delete for a plan; only the latter asks first (SPEC 6.1). */
@Composable
private fun PlanButtons(row: PlanRow, onAction: (LibraryAction) -> Unit) = RowButtons {
    // A plan with a missing exercise cannot be sent (SPEC 4.7).
    if (row.missing == 0) {
        SmallIconButton(ShareIcon, stringResource(Res.string.library_share, row.name)) {
            onAction(LibraryAction.SharePlan(row.id))
        }
    }
    SmallIconButton(BinIcon, stringResource(Res.string.library_delete, row.name)) {
        onAction(LibraryAction.AskDeletePlan(row.id))
    }
}

@Composable
private fun RowButtons(buttons: @Composable RowScope.() -> Unit) {
    // The targets are wider than their symbols. They reach over the gap before them and into the page margin, so that
    // the name and the category keep their room.
    val overlap = StoerspielTheme.dimensions.space3
    Row(
        Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val side = overlap.roundToPx()
            layout(placeable.width - 2 * side, placeable.height) { placeable.place(-side, 0) }
        },
        content = buttons,
    )
}

/** A small symbol without a border, in a target of full size. */
@Composable
private fun SmallIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(StoerspielTheme.dimensions.touchMin).clip(StoerspielTheme.shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, Modifier.size(20.dp), StoerspielTheme.colors.mute)
    }
}

@Composable
private fun QuestionDialog(question: LibraryQuestion?, onAction: (LibraryAction) -> Unit) {
    // The dialog fades out after the answer; its texts stay until it is gone.
    var last by remember { mutableStateOf(question) }
    if (question != null) last = question
    val shown = last ?: return
    val delete = shown.kind != QuestionKind.COPY
    val ofPlan = shown.kind == QuestionKind.DELETE_PLAN
    val days = shown.days.map { stringResource(it.label) }.joinToString(", ")
    val suffix = stringResource(Res.string.editor_copy_suffix)
    val dismiss = { onAction(LibraryAction.DismissQuestion) }
    AppDialog(
        visible = question != null,
        title = stringResource(
            when (shown.kind) {
                QuestionKind.COPY -> Res.string.copy_title
                QuestionKind.DELETE -> Res.string.delete_title
                QuestionKind.DELETE_PLAN -> Res.string.plan_delete_title
            },
        ),
        onDismissRequest = dismiss,
        confirm = DialogAction(
            stringResource(if (delete) Res.string.delete_confirm else Res.string.copy_confirm),
            { onAction(if (delete) LibraryAction.ConfirmDelete else LibraryAction.ConfirmCopy(suffix)) },
            haptic = if (delete) HapticFeedbackType.Reject else null,
        ),
        dismiss = DialogAction(stringResource(Res.string.editor_cancel), dismiss),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3)) {
                if (delete) {
                    Text(stringResource(Res.string.delete_text, shown.name))
                    if (ofPlan && shown.days.isNotEmpty()) {
                        Warning(stringResource(Res.string.plan_delete_days, days), inset = false)
                    }
                    if (shown.usedByPlans.isNotEmpty()) {
                        Warning(
                            stringResource(Res.string.delete_used, shown.usedByPlans.joinToString(", ")),
                            inset = false,
                        )
                    }
                } else {
                    Text(stringResource(Res.string.copy_text, "${shown.name} $suffix"))
                }
            }
        },
    )
}

/** The order of the list; a tap opens the sheet where it is chosen. */
@Composable
private fun SortButton(label: String, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = StoerspielTheme.dimensions.touchMin).clip(StoerspielTheme.shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = StoerspielTheme.dimensions.space2),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(SortIcon, contentDescription = null, Modifier.size(18.dp))
        Text(label, style = StoerspielTheme.typography.bodySmall)
    }
}

/**
 * Filter and order in a sheet (design system, library filter). A filter takes effect at once, so that the button
 * can say how many exercises match; the button and every other way out close the sheet.
 */
@Composable
private fun FilterSheet(state: LibraryUiState, onAction: (LibraryAction) -> Unit) {
    val exercises = state.tab == LibraryTab.EXERCISES
    AppSheet(onDismiss = { onAction(LibraryAction.ToggleFilters) }) { closer ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (exercises) Res.string.library_filter else Res.string.library_sort),
                Modifier.weight(1f),
                style = StoerspielTheme.typography.section,
            )
            if (exercises && state.filtered()) {
                Box(
                    Modifier.heightIn(min = StoerspielTheme.dimensions.touchMin).clip(StoerspielTheme.shape)
                        .clickable(role = Role.Button) { onAction(LibraryAction.ClearFilters) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(Res.string.library_reset),
                        style = StoerspielTheme.typography.bodySmall,
                        color = StoerspielTheme.colors.mute,
                        textDecoration = TextDecoration.Underline,
                    )
                }
            }
        }
        if (exercises) {
            FilterGroups(
                state.categories,
                state.playStyles,
                state.rubbers,
                onCategory = { onAction(LibraryAction.ToggleCategory(it)) },
                onPlayStyle = { onAction(LibraryAction.TogglePlayStyle(it)) },
                onRubber = { onAction(LibraryAction.ToggleRubber(it)) },
            )
            Text(
                stringResource(Res.string.library_filter_hint),
                Modifier.padding(top = StoerspielTheme.dimensions.space3),
                style = StoerspielTheme.typography.meta,
                color = StoerspielTheme.colors.mute,
            )
            GroupTitle(Res.string.library_sort)
        }
        // Plans have no category to sort by.
        val orders = LibrarySort.entries.filter { exercises || it != LibrarySort.CATEGORY }
        Segments(
            orders.map { stringResource(it.label) },
            orders.indexOf(state.sort),
            { onAction(LibraryAction.SortBy(orders[it])) },
            Modifier.padding(top = if (exercises) 0.dp else StoerspielTheme.dimensions.space4),
        )
        PrimaryButton(
            if (exercises) {
                pluralStringResource(Res.plurals.library_show_exercises, state.exercises.size, state.exercises.size)
            } else {
                stringResource(Res.string.editor_done)
            },
            { closer.close {} },
            Modifier.fillMaxWidth().padding(top = StoerspielTheme.dimensions.space6),
        )
    }
}

@Composable
private fun BrokenEntry(row: BrokenRow) {
    val problem = row.problem
    val lines = if (problem == null) {
        listOf(stringResource(Res.string.library_unreadable))
    } else {
        val line = problem.line
        val column = problem.column
        val position = if (line != null && column != null) {
            stringResource(Res.string.library_position, line, column)
        } else {
            null
        }
        listOfNotNull(
            fileMessage(problem.code, problem.args),
            listOfNotNull(position, problem.path.ifEmpty { null }, problem.code).joinToString(" · "),
            if (problem.more > 0) stringResource(Res.string.library_more_errors, problem.more) else null,
        )
    }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(vertical = StoerspielTheme.dimensions.space3),
            horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2),
        ) {
            Icon(WarningIcon, contentDescription = stringResource(Res.string.library_broken))
            Column {
                Text(row.fileName, style = StoerspielTheme.typography.body)
                for (line in lines) Text(line, style = StoerspielTheme.typography.meta)
            }
        }
        HorizontalDivider(color = StoerspielTheme.colors.rule)
    }
}

@Composable
private fun Warning(message: String, inset: Boolean = true) {
    Row(
        modifier = if (inset) Modifier.padding(StoerspielTheme.dimensions.space6) else Modifier,
        horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2),
    ) {
        Icon(WarningIcon, contentDescription = null)
        Text(message)
    }
}

/** One object for all exercises without a drawing, so that their thumbnail is worked out once. */
private val NoDiagram = Diagram()
