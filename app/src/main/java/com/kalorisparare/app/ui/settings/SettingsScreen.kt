package com.kalorisparare.app.ui.settings

import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.kalorisparare.app.ui.appColors
import com.kalorisparare.app.data.AppColor
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.data.ThemeChoice
import com.kalorisparare.app.domain.Counting
import com.kalorisparare.app.data.LanguageChoice
import com.kalorisparare.app.ui.common.BackHeader

@get:StringRes
private val ThemeChoice.label: Int
    get() = when (this) {
        ThemeChoice.SYSTEM -> R.string.theme_system
        ThemeChoice.LIGHT -> R.string.theme_light
        ThemeChoice.DARK -> R.string.theme_dark
    }

@Composable
fun SettingsScreen(
    state: SettingsState,
    onTheme: (ThemeChoice) -> Unit,
    onBack: () -> Unit,
    onFeverTest: ((Boolean) -> Unit)? = null,
    onVersionTap: () -> Unit = {},
    onColor: (AppColor) -> Unit = {},
    onLanguage: (LanguageChoice) -> Unit = {},
    onCounting: (Counting) -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.settings), onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionTitle(R.string.counting)
            val points = state.counting == Counting.POINTS
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(points, role = Role.Switch) { onCounting(if (it) Counting.POINTS else Counting.CALORIES) }
                    .testTag("points_mode")
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(stringResource(R.string.points_mode), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.points_mode_help),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = points, onCheckedChange = null)
            }
            SectionTitle(R.string.theme)
            Choices(ThemeChoice.entries, state.theme, { it.label }, onTheme)
            SectionTitle(R.string.color)
            ColorChoices(state.color, onColor)
            SectionTitle(R.string.language)
            Choices(LanguageChoice.entries, state.language, { it.label }, onLanguage)
            if (state.failed) {
                Text(
                    stringResource(R.string.could_not_save),
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (onFeverTest != null) {
                HorizontalDivider(Modifier.padding(top = 8.dp))
                SectionTitle(R.string.developer)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(state.feverTest, role = Role.Switch, onValueChange = onFeverTest)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 16.dp)) {
                        Text(stringResource(R.string.fever_test), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.fever_test_help),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = state.feverTest, onCheckedChange = null)
                }
            }

            HorizontalDivider(Modifier.padding(top = 8.dp))
            SectionTitle(R.string.about)
            // Seven taps here unlock the developer's part. Nothing shows that it can be pressed.
            Box(Modifier.pointerInput(onVersionTap) { detectTapGestures { onVersionTap() } }) {
                About(R.string.about_version_title, stringResource(R.string.about_version, appVersion()))
            }
            About(R.string.about_privacy_title, stringResource(R.string.about_privacy))
            About(R.string.about_points_title, stringResource(R.string.about_points))
            About(
                R.string.about_sources_title,
                stringResource(R.string.about_food_sources),
                stringResource(R.string.about_goal_source),
                stringResource(R.string.activities_source),
            )
            About(
                R.string.about_licenses_title,
                stringResource(R.string.about_licenses_intro),
                stringResource(R.string.about_licenses_parts),
                stringResource(R.string.about_licenses_where),
            )
        }
    }
}

// A language is named in itself, so that it can be found by someone who does not read the one that shows.
@get:StringRes
private val LanguageChoice.label: Int
    get() = when (this) {
        LanguageChoice.SYSTEM -> R.string.language_system
        LanguageChoice.SWEDISH -> R.string.language_swedish
        LanguageChoice.ENGLISH -> R.string.language_english
    }

/** One row with a round mark for each choice, of which [chosen] is marked. */
@Composable
private fun <T> Choices(choices: List<T>, chosen: T?, label: (T) -> Int, onChoice: (T) -> Unit) {
    Column(Modifier.selectableGroup()) {
        choices.forEach { choice ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .selectable(chosen == choice, role = Role.RadioButton) { onChoice(choice) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = chosen == choice, onClick = null)
                Text(
                    stringResource(label(choice)),
                    Modifier.padding(start = 16.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

@get:StringRes
private val AppColor.label: Int
    get() = when (this) {
        AppColor.GREEN -> R.string.color_green
        AppColor.RED -> R.string.color_red
        AppColor.ORANGE -> R.string.color_orange
        AppColor.PINK -> R.string.color_pink
        AppColor.PURPLE -> R.string.color_purple
        AppColor.BLUE -> R.string.color_blue
    }

/** One round sample for each colour, in the theme that shows now, with its name under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorChoices(chosen: AppColor?, onColor: (AppColor) -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AppColor.entries.forEach { color ->
            val sample = remember(color, dark) { appColors(color, dark) }
            Column(
                Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .selectable(chosen == color, role = Role.RadioButton) { onColor(color) }
                    .testTag("color_${color.name}")
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(48.dp)
                        .background(sample.primary, CircleShape)
                        .then(
                            if (chosen == color) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            else Modifier,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (chosen == color) Icon(Icons.Default.Check, contentDescription = null, tint = sample.onPrimary)
                }
                Text(
                    stringResource(color.label),
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(@StringRes title: Int) {
    Text(
        stringResource(title),
        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun About(@StringRes title: Int, vararg paragraphs: String) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        paragraphs.forEach {
            Text(
                it,
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The version as the user sees it in Android's settings and in the store. */
@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
}
