@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package fm.mrc.expensetracker.ui

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.domain.AppBackground
import fm.mrc.expensetracker.domain.AppearanceMode
import fm.mrc.expensetracker.domain.GradientDirection
import fm.mrc.expensetracker.domain.STRENGTH_RANGE
import fm.mrc.expensetracker.domain.TEXT_RANGE
import fm.mrc.expensetracker.domain.THEME_LOOKS
import fm.mrc.expensetracker.domain.ThemeLook
import fm.mrc.expensetracker.domain.BORDER_RANGE
import fm.mrc.expensetracker.domain.BackgroundPattern
import fm.mrc.expensetracker.domain.BackgroundStyle
import fm.mrc.expensetracker.domain.CORNER_RANGE
import fm.mrc.expensetracker.domain.ComponentStyle
import fm.mrc.expensetracker.domain.LayoutConfig
import fm.mrc.expensetracker.domain.NavStyle
import fm.mrc.expensetracker.domain.OPACITY_RANGE
import fm.mrc.expensetracker.domain.RowStyle
import fm.mrc.expensetracker.domain.SectionConfig
import fm.mrc.expensetracker.domain.SpacingDensity
import fm.mrc.expensetracker.domain.StartScreen
import fm.mrc.expensetracker.domain.StyledComponent
import fm.mrc.expensetracker.domain.ThemeConfig
import fm.mrc.expensetracker.domain.ThemePreset
import fm.mrc.expensetracker.domain.hexColor
import fm.mrc.expensetracker.domain.parseHexColor
import kotlin.math.roundToInt

private val accentSwatches = listOf(
    "Green" to 0xFF0B6E4F,
    "Blue" to 0xFF1565C0,
    "Purple" to 0xFF6A1B9A,
    "Red" to 0xFFC62828,
    "Orange" to 0xFFEF6C00,
    "Navy" to 0xFF2E3B4E,
    "Teal" to 0xFF00838F
)

private val cornerShapes = listOf("Sharp" to 8f, "Rounded" to 18f, "Pill" to 26f)

@Composable
fun ThemeCustomizationCard(
    theme: ThemeConfig,
    onChange: (ThemeConfig) -> Unit,
    onPickImage: (StyledComponent, Uri) -> Unit
) {
    var advanced by rememberSaveable { mutableStateOf(false) }
    var component by rememberSaveable { mutableStateOf(StyledComponent.SUMMARY) }
    // Saved, because the phone may close the app's screen while the picker is open.
    var picking by rememberSaveable { mutableStateOf(StyledComponent.SUMMARY) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickImage(picking, uri)
    }
    val tapHaptic = rememberTapHaptic()
    val wallpaperAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val usingWallpaper = wallpaperAvailable && theme.dynamicColor

    ExpandingCard(
        title = "Theme & Appearance",
        summary = (THEME_LOOKS.firstOrNull { it.matches(theme) }?.name
            ?: if (usingWallpaper) "Wallpaper colours" else theme.preset.label) +
            " · " + theme.mode.label
    ) {
        Segments(listOf(false, true), advanced, { if (it) "Advanced" else "Basic" }) { advanced = it }

        StylePreview(if (advanced) component else StyledComponent.SUMMARY)
        Text(
            "Changes are saved and apply to the whole app right away.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!advanced) {
            Group("Ready-made looks") {
                LooksGallery(theme) { onChange(it.applyTo(theme)) }
            }
            Group("Mode") {
                Segments(AppearanceMode.values().toList(), theme.mode, { it.label }) {
                    onChange(theme.copy(mode = it))
                }
            }
            if (wallpaperAvailable) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Wallpaper colours", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Use colours from your phone's wallpaper instead of a preset.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = theme.dynamicColor,
                        onCheckedChange = {
                            tapHaptic()
                            onChange(theme.copy(dynamicColor = it))
                        }
                    )
                }
            }
            Group("Colour preset") {
                Chips(
                    ThemePreset.values().toList(),
                    selected = { !usingWallpaper && it == theme.preset },
                    label = { it.label },
                    icon = {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(Color(it.seed)))
                    }
                    // Picking a preset turns wallpaper colours off, so the choice is seen.
                ) { onChange(theme.copy(preset = it, dynamicColor = false)) }
            }
            Group("Card corners") {
                Chips(cornerShapes, { it.second == theme.corner }, { it.first }) {
                    onChange(theme.copy(corner = it.second))
                }
            }
            AppBackdropControls(theme, onChange)
        } else {
            val style = theme.style(component)
            fun set(changed: ComponentStyle) = onChange(theme.with(component, changed))

            Group("Part to style") {
                Chips(StyledComponent.values().toList(), { it == component }, { it.label }) {
                    component = it
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Group("${component.label}: background") {
                Chips(BackgroundStyle.values().toList(), { it == style.background }, { it.label }) {
                    set(style.copy(background = it))
                }
            }
            if (style.background == BackgroundStyle.IMAGE) {
                Group("Pattern or image") {
                    Chips(
                        BackgroundPattern.values().toList(),
                        selected = { it == style.pattern },
                        label = { if (it == BackgroundPattern.PHOTO) "${it.label}…" else it.label }
                    ) {
                        if (it == BackgroundPattern.PHOTO) {
                            // The style changes only once a picture has been chosen.
                            picking = component
                            picker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        } else {
                            set(style.copy(pattern = it, image = null))
                        }
                    }
                }
            }
            AccentPicker("${component.label}: accent colour", style.accent) { set(style.copy(accent = it)) }
            if (style.background == BackgroundStyle.GRADIENT) {
                Group("${component.label}: gradient direction") {
                    Chips(GradientDirection.values().toList(), { it == style.direction }, { it.label }) {
                        set(style.copy(direction = it))
                    }
                }
                AccentPicker("${component.label}: gradient end colour", style.accent2) { set(style.copy(accent2 = it)) }
                LabelledSlider(
                    "Gradient strength",
                    "${(style.strength * 100).roundToInt()}%",
                    style.strength,
                    STRENGTH_RANGE
                ) { set(style.copy(strength = it)) }
            }
            LabelledSlider(
                "Background opacity",
                "${(style.opacity * 100).roundToInt()}%",
                style.opacity,
                OPACITY_RANGE
            ) { set(style.copy(opacity = it)) }
            LabelledSlider(
                "Border thickness",
                style.border?.let { "%.1f dp".format(it) } ?: "Default",
                style.border ?: 1f,
                BORDER_RANGE
            ) { set(style.copy(border = it)) }
            LabelledSlider(
                "Card corner roundness (all cards)",
                "${theme.corner.roundToInt()} dp",
                theme.corner,
                CORNER_RANGE
            ) { onChange(theme.copy(corner = it.roundToInt().toFloat())) }
            if (style != ComponentStyle()) {
                TextButton(onClick = {
                    tapHaptic()
                    set(ComponentStyle())
                }) { Text("Reset ${component.label.lowercase()}") }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Text("Whole app", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            AppBackdropControls(theme, onChange)
            LabelledSlider(
                "Text size",
                "${(theme.textScale * 100).roundToInt()}%",
                theme.textScale,
                TEXT_RANGE
            ) { onChange(theme.copy(textScale = (it * 20).roundToInt() / 20f)) }
        }

        ResetButton("Reset theme") { onChange(ThemeConfig()) }
    }
}

@Composable
private fun AccentPicker(title: String, accent: Long?, onPick: (Long?) -> Unit) {
    val tapHaptic = rememberTapHaptic()
    // What is being typed, kept even while it is not yet a colour. Follows the swatches.
    var typed by remember(title, accent) { mutableStateOf(accent?.let(::hexColor).orEmpty()) }
    Group(title) {
        FilterChip(
            selected = accent == null,
            onClick = {
                tapHaptic()
                onPick(null)
            },
            label = { Text("Follow theme") },
            shape = RoundedCornerShape(12.dp)
        )
        FlowRow {
            accentSwatches.forEach { (name, value) ->
                val chosen = accent == value
                // A 48 dp target around a smaller dot.
                Box(
                    Modifier
                        .size(48.dp)
                        .selectable(selected = chosen, role = Role.RadioButton) {
                            tapHaptic()
                            onPick(value)
                        }
                        .semantics { contentDescription = "$name accent" },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(value))
                            .then(
                                if (chosen) {
                                    Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (chosen) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
        val invalid = typed.isNotEmpty() && parseHexColor(typed) == null
        OutlinedTextField(
            value = typed,
            onValueChange = { text ->
                typed = text.take(7)
                parseHexColor(typed)?.let(onPick)
            },
            label = { Text("Or type a colour, like #1565C0") },
            isError = invalid,
            supportingText = if (invalid) {
                { Text("Use # followed by 6 digits or letters A–F.") }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** A sample of one part, drawn by the same code as the real one. */
@Composable
private fun StylePreview(component: StyledComponent) {
    val shape = when (component) {
        StyledComponent.NAV_BAR -> RoundedCornerShape(50)
        else -> cardShape(18.dp)
    }
    val onContainer = component == StyledComponent.SUMMARY || component == StyledComponent.FAB
    val ink = if (onContainer) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Preview: ${component.label}", style = MaterialTheme.typography.labelMedium)
        Box(
            Modifier
                .then(if (component == StyledComponent.FAB) Modifier else Modifier.fillMaxWidth())
                .componentBackground(
                    component,
                    shape,
                    defaultBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                )
                .padding(16.dp)
        ) {
            when (component) {
                StyledComponent.SUMMARY -> Column {
                    Text("Total balance", style = MaterialTheme.typography.titleSmall, color = ink)
                    Text(
                        "₹14,250.00",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = ink
                    )
                }
                StyledComponent.ROWS -> Row(Modifier.fillMaxWidth()) {
                    Text("Groceries", style = MaterialTheme.typography.titleMedium, color = ink,
                        modifier = Modifier.weight(1f))
                    Text("−₹450.00", style = MaterialTheme.typography.titleMedium, color = expenseColor())
                }
                StyledComponent.TOP_BAR ->
                    Text("Expense Tracker", style = MaterialTheme.typography.titleLarge, color = ink)
                StyledComponent.NAV_BAR -> Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(Icons.Default.Home, Icons.Default.Star, Icons.Default.Add).forEach {
                        Icon(it, contentDescription = null, tint = ink)
                    }
                }
                StyledComponent.FAB -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = ink)
                    Text("Add", style = MaterialTheme.typography.labelLarge, color = ink)
                }
                StyledComponent.CHARTS -> Column {
                    Text("Spending by category", style = MaterialTheme.typography.titleSmall, color = ink)
                    Spacer(Modifier.height(8.dp))
                    AmountBar(value = 62, max = 100, color = chartSpend())
                    AmountBar(value = 85, max = 100, color = chartIncome())
                }
            }
        }
    }
}

@Composable
fun LayoutCustomizationCard(layout: LayoutConfig, onChange: (LayoutConfig) -> Unit) {
    val shown = layout.sections.count { it.visible }
    ExpandingCard(
        title = "App & Component Layout",
        summary = "${layout.nav.label} · ${layout.density.label} · " +
            "$shown of ${layout.sections.size} Home sections shown"
    ) {
        Group("Navigation") {
            Chips(NavStyle.values().toList(), { it == layout.nav }, { it.label }) {
                onChange(layout.copy(nav = it))
            }
        }
        Group("Start screen (next time you open the app)") {
            Chips(StartScreen.values().toList(), { it == layout.start }, { it.label }) {
                onChange(layout.copy(start = it))
            }
        }
        Group("Spacing") {
            Segments(SpacingDensity.values().toList(), layout.density, { it.label }) {
                onChange(layout.copy(density = it))
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        Text("Home sections", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "Total balance always stays at the top. Search and filters stay under History.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        listOf(false to "Above History", true to "Under History").forEach { (inHistory, heading) ->
            Text(heading, style = MaterialTheme.typography.labelLarge)
            val group = layout.sections.filter { it.section.inHistory == inHistory }
            group.forEachIndexed { index, config ->
                SectionRow(
                    config = config,
                    canMoveUp = index > 0,
                    canMoveDown = index < group.lastIndex,
                    onMove = { onChange(layout.move(config.section, it)) },
                    onChange = { onChange(layout.update(it)) }
                )
            }
        }
        Group("Transaction list (always shown)") {
            Chips(RowStyle.values().toList(), { it == layout.rows }, { it.label }) {
                onChange(layout.copy(rows = it))
            }
        }
        ResetButton("Reset layout") { onChange(LayoutConfig()) }
    }
}

@Composable
private fun SectionRow(
    config: SectionConfig,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onChange: (SectionConfig) -> Unit
) {
    val tapHaptic = rememberTapHaptic()
    val name = config.section.label
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton(
                    onClick = {
                        tapHaptic()
                        onMove(-1)
                    },
                    enabled = canMoveUp
                ) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move $name up") }
                IconButton(
                    onClick = {
                        tapHaptic()
                        onMove(1)
                    },
                    enabled = canMoveDown
                ) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move $name down") }
                Switch(
                    checked = config.visible,
                    onCheckedChange = {
                        tapHaptic()
                        onChange(config.copy(visible = it))
                    },
                    modifier = Modifier.semantics { contentDescription = "Show $name" }
                )
            }
            if (config.visible) {
                val choices = config.section.variants.indices.toList()
                Chips(choices, { it == config.variant }, { config.section.variants[it] }) {
                    onChange(config.copy(variant = it))
                }
            }
        }
    }
}

@Composable
private fun ExpandingCard(title: String, summary: String, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val tapHaptic = rememberTapHaptic()
    Surface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = null
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        tapHaptic()
                        expanded = !expanded
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand"
                )
            }
            if (expanded) content()
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        content()
    }
}

@Composable
private fun <T> Chips(
    options: List<T>,
    selected: (T) -> Boolean,
    label: (T) -> String,
    icon: (@Composable (T) -> Unit)? = null,
    onPick: (T) -> Unit
) {
    val tapHaptic = rememberTapHaptic()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = selected(option),
                onClick = {
                    tapHaptic()
                    onPick(option)
                },
                label = { Text(label(option)) },
                leadingIcon = icon?.let { { it(option) } },
                shape = RoundedCornerShape(12.dp)
            )
        }
    }
}

@Composable
private fun <T> Segments(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    val tapHaptic = rememberTapHaptic()
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = {
                    tapHaptic()
                    onPick(option)
                },
                shape = SegmentedButtonDefaults.itemShape(index, options.size)
            ) { Text(label(option)) }
        }
    }
}

@Composable
private fun LabelledSlider(
    title: String,
    value: String,
    position: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.bodySmall)
            Text(value, style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = position,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.semantics { contentDescription = title }
        )
    }
}

@Composable
private fun ResetButton(text: String, onClick: () -> Unit) {
    val tapHaptic = rememberTapHaptic()
    TextButton(onClick = {
        tapHaptic()
        onClick()
    }) {
        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text)
    }
}

/** Background, gradient colour and pure black, shared by the basic and advanced views. */
@Composable
private fun AppBackdropControls(theme: ThemeConfig, onChange: (ThemeConfig) -> Unit) {
    val tapHaptic = rememberTapHaptic()
    Group("App background") {
        Segments(AppBackground.values().toList(), theme.appBackground, { it.label }) {
            onChange(theme.copy(appBackground = it))
        }
    }
    AccentPicker("Gradient end colour (all gradients)", theme.gradientEnd) { onChange(theme.copy(gradientEnd = it)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text("Pure black in dark mode", style = MaterialTheme.typography.titleSmall)
            Text(
                "True black surfaces. Saves battery on OLED screens.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = theme.amoled, onCheckedChange = { tapHaptic(); onChange(theme.copy(amoled = it)) })
    }
}

/** A row of ready-made looks. Tapping one applies it, keeping the light or dark choice. */
@Composable
private fun LooksGallery(theme: ThemeConfig, onPick: (ThemeLook) -> Unit) {
    val tapHaptic = rememberTapHaptic()
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        THEME_LOOKS.forEach { look ->
            val chosen = look.matches(theme)
            val seed = Color(look.theme.preset.seed)
            val end = look.theme.gradientEnd?.let { Color(it) }
            val dark = look.mode == AppearanceMode.DARK
            val fill = when {
                end != null -> Brush.linearGradient(listOf(seed, end))
                else -> Brush.linearGradient(listOf(seed, Color(seed.value).copy(alpha = 0.75f)))
            }
            Column(
                Modifier
                    .width(112.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .selectable(selected = chosen, role = Role.RadioButton) { tapHaptic(); onPick(look) }
                    .then(
                        if (chosen) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
                        else Modifier
                    )
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(8.dp)
                    .semantics { contentDescription = "${look.name} look. ${look.blurb}" },
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (dark) Brush.linearGradient(listOf(Color.Black, seed.copy(alpha = 0.6f))) else fill)
                ) {
                    // A little card, to show how the colour sits on a surface.
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .width(46.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (end != null || dark) fill else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.6f))))
                    )
                }
                Text(look.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Text(
                    if (look.gradient) "Gradient" else "Solid",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
