// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.settings

import de.rholab.stoerspiel.ui.components.feltToggle
import de.rholab.stoerspiel.ui.components.asHeading
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.audio.SoundStyle
import de.rholab.stoerspiel.core.audio.Sounds
import de.rholab.stoerspiel.core.audio.Tone
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.AppSwitch
import de.rholab.stoerspiel.ui.components.PlanRow
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.Segments
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.icons.CheckIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.exercise.StepButton
import de.rholab.stoerspiel.ui.theme.Appearance
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The language of the app (SPEC 6.10); `tag` is `null` if the system decides. */
enum class AppLanguage(val tag: String?) {
    SYSTEM(null), GERMAN("de"), ENGLISH("en")
}

/** SPEC 6.5: the countdown lasts 3 to 30 s. */
private const val COUNTDOWN_MIN = 3
private const val COUNTDOWN_MAX = 30

/** The settings of the training (SPEC 5.4, 6.5). */
data class SettingsUiState(
    val countdown: Boolean = true,
    val countdownSeconds: Int = 5,
    val warning: Boolean = true,
    val alarmSounds: Boolean = false,
    val keepScreenOn: Boolean = true,
    val sounds: Sounds = Sounds(),
    val appearance: Appearance = Appearance.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val version: String = "",
)

sealed interface SettingsAction {
    /** The user wants to pick another data folder (SPEC 5.1). */
    data object ChangeFolder : SettingsAction

    data object OpenSchedule : SettingsAction

    data class Theme(val appearance: Appearance) : SettingsAction

    data class Language(val language: AppLanguage) : SettingsAction

    data class Countdown(val on: Boolean) : SettingsAction

    /** One second more or less. */
    data class CountdownStep(val seconds: Int) : SettingsAction

    data class Warning(val on: Boolean) : SettingsAction

    data class AlarmSounds(val on: Boolean) : SettingsAction

    data class KeepScreenOn(val on: Boolean) : SettingsAction

    /** Chooses the sound of an event and plays it. */
    data class Sound(val tone: Tone, val style: SoundStyle) : SettingsAction

    /** The hint about the battery optimisation and the notifications, again. */
    data object Background : SettingsAction

    /** The example exercises once more (SPEC 6.9). */
    data object AddExamples : SettingsAction

    /** Export or import the training log (SPEC 5.2). */
    data object BackUpLog : SettingsAction
}

/** SPEC 6.10 */
@Composable
fun SettingsScreen(state: SettingsUiState = SettingsUiState(), onAction: (SettingsAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(start = dimensions.space6, end = dimensions.space6, top = dimensions.pageTop)
            .padding(bottom = dimensions.space6),
    ) {
        Text(
            stringResource(Res.string.nav_settings),
            Modifier.asHeading(),
            style = StoerspielTheme.typography.display,
        )
        Heading(Res.string.settings_training)
        Toggle(Res.string.settings_countdown, null, state.countdown) { onAction(SettingsAction.Countdown(it)) }
        if (state.countdown) CountdownTime(state.countdownSeconds, onAction)
        Toggle(Res.string.settings_warning, Res.string.settings_warning_meta, state.warning) {
            onAction(SettingsAction.Warning(it))
        }
        Toggle(Res.string.settings_alarm, Res.string.settings_alarm_meta, state.alarmSounds) {
            onAction(SettingsAction.AlarmSounds(it))
        }
        SoundRow(state.sounds, onAction)
        Toggle(Res.string.settings_screen_on, Res.string.settings_screen_on_meta, state.keepScreenOn) {
            onAction(SettingsAction.KeepScreenOn(it))
        }
        PlanRow(
            title = stringResource(Res.string.settings_background),
            meta = stringResource(Res.string.settings_background_meta),
            onClick = { onAction(SettingsAction.Background) },
        )
        Heading(Res.string.settings_appearance)
        Segments(
            Appearance.entries.map { stringResource(it.label) },
            state.appearance.ordinal,
            { onAction(SettingsAction.Theme(Appearance.entries[it])) },
            Modifier.padding(vertical = dimensions.space2),
        )
        LanguageRow(state.language, onAction)
        Heading(Res.string.settings_data)
        PlanRow(
            title = stringResource(Res.string.schedule_title),
            meta = stringResource(Res.string.settings_schedule_meta),
            onClick = { onAction(SettingsAction.OpenSchedule) },
        )
        PlanRow(
            title = stringResource(Res.string.settings_data_folder),
            meta = stringResource(Res.string.settings_data_folder_meta),
            onClick = { onAction(SettingsAction.ChangeFolder) },
        )
        PlanRow(
            title = stringResource(Res.string.backup_title),
            meta = stringResource(Res.string.backup_settings_meta),
            onClick = { onAction(SettingsAction.BackUpLog) },
        )
        PlanRow(
            title = stringResource(Res.string.settings_examples),
            meta = stringResource(Res.string.settings_examples_meta),
            onClick = { onAction(SettingsAction.AddExamples) },
        )
        Heading(Res.string.settings_about)
        About(state.version)
    }
}

private val AppLanguage.label: StringResource
    get() = when (this) {
        AppLanguage.SYSTEM -> Res.string.language_system
        AppLanguage.GERMAN -> Res.string.language_german
        AppLanguage.ENGLISH -> Res.string.language_english
    }

/** One choice closes the sheet (design-projekt.md, Formulare und Auswahl). */
@Composable
private fun LanguageRow(chosen: AppLanguage, onAction: (SettingsAction) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    PlanRow(
        title = stringResource(Res.string.settings_language),
        meta = stringResource(chosen.label),
        onClick = { open = true },
    )
    if (!open) return
    AppSheet(onDismiss = { open = false }) {
        SheetHeader(stringResource(Res.string.settings_language))
        for (language in AppLanguage.entries) {
            ChoiceRow(stringResource(language.label), chosen == language) {
                open = false
                onAction(SettingsAction.Language(language))
            }
        }
    }
}

private val Appearance.label: StringResource
    get() = when (this) {
        Appearance.LIGHT -> Res.string.appearance_light
        Appearance.DARK -> Res.string.appearance_dark
        Appearance.SYSTEM -> Res.string.appearance_system
    }

private val Tone.label: StringResource
    get() = when (this) {
        Tone.COUNTDOWN -> Res.string.tone_countdown
        Tone.START -> Res.string.tone_start
        Tone.WARNING -> Res.string.tone_warning
        Tone.SWITCH -> Res.string.tone_switch
        Tone.EXERCISE_END -> Res.string.tone_exercise_end
        Tone.PLAN_END -> Res.string.tone_plan_end
    }

private val SoundStyle.label: StringResource
    get() = when (this) {
        SoundStyle.CLASSIC -> Res.string.sound_classic
        SoundStyle.BELL -> Res.string.sound_bell
        SoundStyle.WOOD -> Res.string.sound_wood
        SoundStyle.WHISTLE -> Res.string.sound_whistle
        SoundStyle.HORN -> Res.string.sound_horn
    }

/** One row on the page; its sheet lists the events, and behind each of them the sounds. */
@Composable
private fun SoundRow(sounds: Sounds, onAction: (SettingsAction) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    PlanRow(
        title = stringResource(Res.string.settings_sounds),
        meta = stringResource(Res.string.settings_sounds_meta),
        onClick = { open = true },
    )
    if (!open) return
    var event by rememberSaveable { mutableStateOf<Tone?>(null) }
    AppSheet(onDismiss = { open = false }) {
        val tone = event
        if (tone == null) {
            SheetHeader(stringResource(Res.string.settings_sounds))
            for (entry in Tone.entries) {
                PlanRow(
                    title = stringResource(entry.label),
                    meta = stringResource(sounds.of(entry).label),
                    onClick = { event = entry },
                )
            }
        } else {
            SoundChoice(tone, sounds.of(tone), onAction) { event = null }
        }
    }
}

/** Stays open after a tap, so that the sounds can be compared. */
@Composable
private fun SoundChoice(tone: Tone, chosen: SoundStyle, onAction: (SettingsAction) -> Unit, done: () -> Unit) {
    SheetHeader(stringResource(tone.label), meta = stringResource(Res.string.sound_hint))
    for (style in SoundStyle.entries) {
        ChoiceRow(stringResource(style.label), chosen == style) { onAction(SettingsAction.Sound(tone, style)) }
    }
    PrimaryButton(
        stringResource(Res.string.run_done),
        done,
        Modifier.fillMaxWidth().padding(top = StoerspielTheme.dimensions.space4),
    )
}

/** One of several in a sheet. */
@Composable
private fun ChoiceRow(label: String, chosen: Boolean, onClick: () -> Unit) {
    HorizontalDivider(color = StoerspielTheme.colors.rule)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .selectable(chosen, null, RowPressIndication, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = StoerspielTheme.typography.body)
        if (chosen) Icon(CheckIcon, contentDescription = null)
    }
}

@Composable
private fun Heading(text: StringResource) = Text(
    stringResource(text),
    Modifier.padding(top = StoerspielTheme.dimensions.space9, bottom = StoerspielTheme.dimensions.space2).asHeading(),
    style = StoerspielTheme.typography.section,
)

@Composable
private fun Toggle(title: StringResource, meta: StringResource?, on: Boolean, onChange: (Boolean) -> Unit) {
    HorizontalDivider(color = StoerspielTheme.colors.rule)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .toggleable(on, null, RowPressIndication, role = Role.Switch, onValueChange = feltToggle(onChange))
            .padding(vertical = StoerspielTheme.dimensions.space2),
        horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = StoerspielTheme.typography.body)
            if (meta != null) {
                Text(
                    stringResource(meta),
                    style = StoerspielTheme.typography.bodySmall,
                    color = StoerspielTheme.colors.mute,
                )
            }
        }
        AppSwitch(on)
    }
}

@Composable
private fun CountdownTime(seconds: Int, onAction: (SettingsAction) -> Unit) {
    HorizontalDivider(color = StoerspielTheme.colors.rule)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp),
        horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.settings_countdown_time),
            Modifier.weight(1f),
            style = StoerspielTheme.typography.body,
        )
        StepButton("−", stringResource(Res.string.settings_countdown_less), enabled = seconds > COUNTDOWN_MIN) {
            onAction(SettingsAction.CountdownStep(-1))
        }
        Text(
            stringResource(Res.string.settings_seconds, seconds),
            Modifier.widthIn(min = 64.dp),
            textAlign = TextAlign.Center,
            style = StoerspielTheme.typography.counter,
        )
        StepButton("+", stringResource(Res.string.settings_countdown_more), enabled = seconds < COUNTDOWN_MAX) {
            onAction(SettingsAction.CountdownStep(1))
        }
    }
}
