package com.newstar.live

import android.graphics.Color as AndroidColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalContext

private data class NativePalette(
    val background: String,
    val surface: String,
    val foreground: String,
    val muted: String,
    val accent: String
)

private val nativePalettes = mapOf(
    "dark" to NativePalette("#080808", "#171717", "#ffffff", "#aaaaaa", "#fe2c55"),
    "light" to NativePalette("#f4f6fa", "#ffffff", "#171923", "#5d6472", "#d92350"),
    "ocean" to NativePalette("#071923", "#102b3a", "#f4fbff", "#a8c1cc", "#25b8d0"),
    "forest" to NativePalette("#101b14", "#1b2b20", "#f4fff6", "#afc5b3", "#39a96b"),
    "sunset" to NativePalette("#21130e", "#3b2118", "#fff4ed", "#d9a88d", "#ff874d"),
    "purple" to NativePalette("#160e28", "#281943", "#f7f0ff", "#c2addb", "#b58cff"),
    "rose" to NativePalette("#260f1b", "#3b1b2b", "#fff1f6", "#d9a9bc", "#ff6f9e"),
    "crimson" to NativePalette("#210b10", "#39131d", "#fff1f3", "#d7a1aa", "#ff405d"),
    "gold" to NativePalette("#211b0b", "#382d12", "#fff8df", "#d5c28a", "#e9b949"),
    "teal" to NativePalette("#08201e", "#103532", "#eafffb", "#a1cbc4", "#26c6b5"),
    "cyan" to NativePalette("#071c27", "#103344", "#edfbff", "#a6cbd8", "#48d5f5"),
    "indigo" to NativePalette("#10132c", "#1b2250", "#f0f2ff", "#aeb6df", "#7d8cff"),
    "lavender" to NativePalette("#1d1730", "#30264a", "#f8f2ff", "#c8b8df", "#c2a0ff"),
    "mint" to NativePalette("#0d211b", "#18372c", "#edfff6", "#add2bf", "#62d6a2"),
    "emerald" to NativePalette("#071d16", "#103526", "#edfff6", "#a3cbb7", "#28c985"),
    "ruby" to NativePalette("#220c1c", "#3b1530", "#fff0fa", "#d7a5c6", "#f34e9b"),
    "amber" to NativePalette("#211608", "#3b2810", "#fff6e8", "#d6bd91", "#ffb02e"),
    "coral" to NativePalette("#24120f", "#3c211c", "#fff3ef", "#d9aaa0", "#ff806e"),
    "slate" to NativePalette("#111820", "#202b36", "#f3f6fa", "#aebbc8", "#8ba8c4"),
    "coffee" to NativePalette("#1b120d", "#302117", "#fff5ec", "#c9ae98", "#c58b5a"),
    "plum" to NativePalette("#1e1021", "#351d39", "#fff1ff", "#c7a9cb", "#c17acb"),
    "sakura" to NativePalette("#27151d", "#432632", "#fff3f7", "#d9b2c0", "#ff91b8"),
    "neon" to NativePalette("#080d16", "#121d2b", "#f4ffff", "#a5c2c7", "#4dffdb"),
    "sand" to NativePalette("#211d14", "#383124", "#fff9e9", "#d1c4a4", "#d8a85d"),
    "aurora" to NativePalette("#0c1720", "#192b38", "#f2ffff", "#a8c7d0", "#7ee0c3"),
    "ice" to NativePalette("#071c2a", "#102f45", "#e4f7ff", "#e4f7ff", "#8ad8ff"),
    "berry" to NativePalette("#240d20", "#401638", "#fff0fa", "#fff0fa", "#f05cae"),
    "cobalt" to NativePalette("#09162e", "#142b52", "#eef5ff", "#eef5ff", "#5595ff"),
    "jade" to NativePalette("#09221d", "#164137", "#eafff4", "#eafff4", "#55d6a2"),
    "mango" to NativePalette("#28180a", "#493016", "#fff6e8", "#fff6e8", "#ffb84d"),
    "orchid" to NativePalette("#21112c", "#3b2050", "#fbf0ff", "#fbf0ff", "#d58bff"),
    "lagoon" to NativePalette("#062326", "#104148", "#e9ffff", "#e9ffff", "#3bd6d0"),
    "copper" to NativePalette("#24150f", "#42281d", "#fff3e9", "#fff3e9", "#d98a5b"),
    "peacock" to NativePalette("#071d25", "#123c49", "#effcff", "#effcff", "#36c4c9"),
    "cherry" to NativePalette("#280d18", "#48172b", "#fff0f4", "#fff0f4", "#ff547a"),
    "periwinkle" to NativePalette("#171a36", "#292f5a", "#f2f2ff", "#f2f2ff", "#9ca8ff"),
    "olive" to NativePalette("#1b1d0d", "#34391a", "#f8ffe9", "#f8ffe9", "#b7c95b"),
    "glacier" to NativePalette("#0c2028", "#1b3a49", "#effcff", "#effcff", "#79d9ef"),
    "magenta" to NativePalette("#260d26", "#451544", "#fff0ff", "#fff0ff", "#f05ce8"),
    "citrus" to NativePalette("#20200a", "#3c3c12", "#fbffe8", "#fbffe8", "#d2dc4d"),
    "steel" to NativePalette("#101c29", "#23394d", "#f0f7ff", "#f0f7ff", "#83b8df"),
    "wine" to NativePalette("#230d18", "#401827", "#fff0f5", "#fff0f5", "#d85b85"),
    "seafoam" to NativePalette("#0b211d", "#194036", "#edfff8", "#edfff8", "#78d9b6"),
    "tangerine" to NativePalette("#28150b", "#4a2915", "#fff4e8", "#fff4e8", "#ff914d"),
    "amethyst" to NativePalette("#1b102d", "#352052", "#f8f1ff", "#f8f1ff", "#b18aff"),
    "petrol" to NativePalette("#071d20", "#12383b", "#edffff", "#edffff", "#4fc1b8"),
    "flamingo" to NativePalette("#28121b", "#48212f", "#fff2f5", "#fff2f5", "#ff8fa8"),
    "denim" to NativePalette("#101a2a", "#203650", "#f0f6ff", "#f0f6ff", "#78a9e8"),
    "pistachio" to NativePalette("#152015", "#293d28", "#f4fff0", "#f4fff0", "#9ccf83"),
    "cosmic" to NativePalette("#111022", "#262044", "#f7f2ff", "#f7f2ff", "#aa92ff")
)

internal data class Native3dPalette(val key: String, val label: String, val top: String, val bottom: String)

internal val native3dPalettes = listOf(
    Native3dPalette("ruby", "1 · Ruby", "#25101a", "#64233d"),
    Native3dPalette("ocean", "2 · Ocean", "#071d2b", "#14506b"),
    Native3dPalette("emerald", "3 · Emerald", "#09231b", "#176344"),
    Native3dPalette("violet", "4 · Violet", "#1a1230", "#49306f"),
    Native3dPalette("amber", "5 · Amber", "#2a1b0b", "#75501d"),
    Native3dPalette("rose", "6 · Rose", "#2a101d", "#71324c"),
    Native3dPalette("arctic", "7 · Arctic", "#0b202b", "#286078"),
    Native3dPalette("jade", "8 · Jade", "#0d251e", "#28614b"),
    Native3dPalette("cobalt", "9 · Cobalt", "#0b1832", "#254e88"),
    Native3dPalette("coral", "10 · Coral", "#2b1714", "#754236"),
    Native3dPalette("plum", "11 · Plum", "#211329", "#5b3569"),
    Native3dPalette("teal", "12 · Teal", "#092522", "#1e625c"),
    Native3dPalette("sapphire", "13 · Sapphire", "#0a1730", "#244b83"),
    Native3dPalette("copper", "14 · Copper", "#28170f", "#70452d"),
    Native3dPalette("lavender", "15 · Lavender", "#1d1730", "#58447c"),
    Native3dPalette("mint", "16 · Mint", "#10271f", "#35785e"),
    Native3dPalette("crimson", "17 · Crimson", "#280e16", "#74243c"),
    Native3dPalette("sky", "18 · Sky", "#102536", "#39799a"),
    Native3dPalette("gold", "19 · Gold", "#2b210d", "#806022"),
    Native3dPalette("berry", "20 · Berry", "#291024", "#702b59"),
    Native3dPalette("indigo", "21 · Indigo", "#11152f", "#353d79"),
    Native3dPalette("lime", "22 · Lime", "#1c260e", "#526b27"),
    Native3dPalette("ice", "23 · Ice", "#102632", "#3d7b91"),
    Native3dPalette("magenta", "24 · Magenta", "#28102a", "#71366f"),
    Native3dPalette("sand", "25 · Sand", "#2a2115", "#766044"),
    Native3dPalette("forest", "26 · Forest", "#0d2118", "#28563c"),
    Native3dPalette("sunset", "27 · Sunset", "#2a1710", "#80462d"),
    Native3dPalette("peacock", "28 · Peacock", "#0b2229", "#23606a"),
    Native3dPalette("orchid", "29 · Orchid", "#24132d", "#654276"),
    Native3dPalette("steel", "30 · Steel", "#18232e", "#4c6479"),
    Native3dPalette("cherry", "31 · Cherry", "#2b101b", "#7d3046"),
    Native3dPalette("lagoon", "32 · Lagoon", "#08252a", "#1e6670"),
    Native3dPalette("mango", "33 · Mango", "#2b1b0c", "#87511f"),
    Native3dPalette("periwinkle", "34 · Periwinkle", "#1b1e38", "#4a5685"),
    Native3dPalette("olive", "35 · Olive", "#20210f", "#5c6127"),
    Native3dPalette("glacier", "36 · Glacier", "#102832", "#397d8b"),
    Native3dPalette("wine", "37 · Wine", "#29101a", "#6e2d42"),
    Native3dPalette("seafoam", "38 · Seafoam", "#102720", "#3c7964"),
    Native3dPalette("tangerine", "39 · Tangerine", "#2c180d", "#8a4c22"),
    Native3dPalette("amethyst", "40 · Amethyst", "#20142f", "#65458a"),
    Native3dPalette("petrol", "41 · Petrol", "#0b2225", "#286166"),
    Native3dPalette("flamingo", "42 · Flamingo", "#2b151e", "#804252"),
    Native3dPalette("denim", "43 · Denim", "#121f32", "#385a83"),
    Native3dPalette("pistachio", "44 · Pistachio", "#182619", "#4a7142"),
    Native3dPalette("cosmic", "45 · Cosmic", "#17132d", "#4a3978"),
    Native3dPalette("aurora", "46 · Aurora", "#0d2029", "#326d71"),
    Native3dPalette("smoke", "47 · Smoke", "#202630", "#515e70"),
    Native3dPalette("midnight", "48 · Midnight", "#080f20", "#26395f"),
    Native3dPalette("pearl", "49 · Pearl", "#222832", "#65798b"),
    Native3dPalette("obsidian", "50 · Obsidian", "#101319", "#343b49")
)

private fun nativeColor(value: String): Color = Color(AndroidColor.parseColor(value))

internal fun nativeThemeAccent(key: String): String = nativePalettes[key]?.accent ?: "#fe2c55"

private fun safeNativeTextScale(value: String?): Float {
    val parsed = value?.toFloatOrNull()
    return if (parsed != null && parsed.isFinite() && parsed > 0f) {
        parsed.coerceIn(0.8f, 1.4f)
    } else {
        1f
    }
}

@Composable
fun NewStarNativeTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("newstar_preferences", android.content.Context.MODE_PRIVATE)
    }
    var selected by remember { mutableStateOf(prefs.getString("theme", "dark") ?: "dark") }
    var selected3d by remember { mutableStateOf(prefs.getString("threeDColor", "none") ?: "none") }
    var textScale by remember { mutableStateOf(safeNativeTextScale(prefs.getString("textScale", "1"))) }
    var highContrast by remember { mutableStateOf(prefs.getBoolean("highContrast", false)) }

    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "theme") selected = prefs.getString("theme", "dark") ?: "dark"
            if (key == "threeDColor") selected3d = prefs.getString("threeDColor", "none") ?: "none"
            if (key == "textScale") textScale = safeNativeTextScale(prefs.getString("textScale", "1"))
            if (key == "highContrast") highContrast = prefs.getBoolean("highContrast", false)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val basePalette = nativePalettes[selected] ?: nativePalettes.getValue("dark")
    // High contrast changes text/background contrast, but must never erase the
    // accent selected in Main Settings. Keep the user's theme color across the app.
    val textPalette = basePalette.copy(foreground = basePalette.accent, muted = basePalette.accent)
    val palette = if (highContrast) {
        if (selected == "light") textPalette.copy(foreground = "#000000", muted = "#222222")
        else textPalette.copy(background = "#000000", foreground = "#ffffff", muted = "#ffffff")
    } else textPalette
    val threeD = native3dPalettes.firstOrNull { it.key == selected3d }
    val gradientTopTarget = nativeColor(threeD?.top ?: palette.background)
    val gradientBottomTarget = nativeColor(threeD?.bottom ?: palette.surface)
    val gradientTop by animateColorAsState(gradientTopTarget, tween(650), label = "new-star-3d-top")
    val gradientBottom by animateColorAsState(gradientBottomTarget, tween(850), label = "new-star-3d-bottom")
    val colors = if (selected == "light") {
        lightColorScheme(
            primary = nativeColor(palette.accent),
            secondary = nativeColor(palette.accent),
            background = gradientTop,
            surface = gradientBottom,
            onBackground = nativeColor(palette.foreground),
            onSurface = nativeColor(palette.foreground),
            onPrimary = Color.White,
            onSecondary = Color.White
        )
    } else {
        darkColorScheme(
            primary = nativeColor(palette.accent),
            secondary = nativeColor(palette.accent),
            background = gradientTop,
            surface = gradientBottom,
            onBackground = nativeColor(palette.foreground),
            onSurface = nativeColor(palette.foreground),
            onPrimary = Color.Black,
            onSecondary = Color.Black
        )
    }
    val density = LocalDensity.current
    // Respect Android's accessibility font setting and multiply it by New Star's in-app scale.
    val effectiveFontScale = (density.fontScale * safeNativeTextScale(textScale.toString())).coerceIn(0.75f, 2f)
    CompositionLocalProvider(LocalDensity provides Density(density.density, effectiveFontScale)) {
        MaterialTheme(colorScheme = colors) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(gradientTop, gradientBottom)))) {
                content()
            }
        }
    }
}


/**
 * Shared colors for every editable field in New Star.
 * Entered text and cursor follow the selected app accent; labels and borders
 * remain readable against the current theme surface.
 */
@Composable
fun newStarTextFieldColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.primary,
    unfocusedTextColor = MaterialTheme.colorScheme.primary,
    disabledTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
)
