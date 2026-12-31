package com.trilogy.workspace.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

data class ThemePreset(
    val key: String,
    val label: String,
    val bgRoot: Color,
    val bgSurface: Color,
    val bgCard: Color,
    val accent: Color,
    val accentBright: Color,
    val secondary: Color,
)

object TrilogyThemes {
    val presets = listOf(
        ThemePreset(
            key = "obsidian_maroon",
            label = "Obsidian Maroon",
            bgRoot = Color(0xFF0C0A0D),
            bgSurface = Color(0xFF151117),
            bgCard = Color(0xFF1C1620),
            accent = Color(0xFF7E1E3A),
            accentBright = Color(0xFFA62B4F),
            secondary = Color(0xFFD9B99B),
        ),
        ThemePreset(
            key = "midnight_blue",
            label = "Midnight Blue",
            bgRoot = Color(0xFF090D16),
            bgSurface = Color(0xFF111827),
            bgCard = Color(0xFF1B2436),
            accent = Color(0xFF1D4ED8),
            accentBright = Color(0xFF3B82F6),
            secondary = Color(0xFF93C5FD),
        ),
        ThemePreset(
            key = "forest_emerald",
            label = "Forest Emerald",
            bgRoot = Color(0xFF07110E),
            bgSurface = Color(0xFF0F1F1A),
            bgCard = Color(0xFF162C25),
            accent = Color(0xFF0F766E),
            accentBright = Color(0xFF14B8A6),
            secondary = Color(0xFF99F6E4),
        ),
        ThemePreset(
            key = "slate_graphite",
            label = "Slate Graphite",
            bgRoot = Color(0xFF0E0F12),
            bgSurface = Color(0xFF17191E),
            bgCard = Color(0xFF22252D),
            accent = Color(0xFF475569),
            accentBright = Color(0xFF64748B),
            secondary = Color(0xFFE2E8F0),
        ),
        ThemePreset(
            key = "rose_dusk",
            label = "Rose Dusk",
            bgRoot = Color(0xFF120A10),
            bgSurface = Color(0xFF1D121A),
            bgCard = Color(0xFF281924),
            accent = Color(0xFF9D174D),
            accentBright = Color(0xFFDB2777),
            secondary = Color(0xFFFBCFE8),
        ),
    )

    fun byKey(key: String): ThemePreset = presets.firstOrNull { it.key == key } ?: presets.first()
}

object TrilogyColors {
    var BgRoot by mutableStateOf(Color(0xFF0C0A0D))
    var BgSurface by mutableStateOf(Color(0xFF151117))
    var BgCard by mutableStateOf(Color(0xFF1C1620))
    val BgInput = Color(0xFF100D12)
    var Accent by mutableStateOf(Color(0xFF7E1E3A))
    var AccentBright by mutableStateOf(Color(0xFFA62B4F))
    var Secondary by mutableStateOf(Color(0xFFD9B99B))
    val TextPrimary = Color(0xFFF4EEF1)
    val TextMuted = Color(0xFFB3A6AF)
    val BorderSubtle = Color.White.copy(alpha = 0.08f)
    val BorderStrong = Color.White.copy(alpha = 0.14f)
    val Ok = Color(0xFF5DD39E)
    val Warn = Color(0xFFF5C542)
    val Danger = Color(0xFFF06C7A)

    // Trio Orbit 3D colors matching PC
    val PlanerRed = Color(0xFFE53935)
    val KeuanganOrange = Color(0xFFF97316)
    val CatatanYellow = Color(0xFFFACC15)

    fun applyPreset(preset: ThemePreset) {
        BgRoot = preset.bgRoot
        BgSurface = preset.bgSurface
        BgCard = preset.bgCard
        Accent = preset.accent
        AccentBright = preset.accentBright
        Secondary = preset.secondary
    }
}

@Composable
fun TrilogyTheme(
    presetKey: String = "obsidian_maroon",
    content: @Composable () -> Unit
) {
    val preset = TrilogyThemes.byKey(presetKey)
    TrilogyColors.applyPreset(preset)
    // Use high-contrast `secondary` as M3 `primary` so OutlinedButton, TextButton,
    // focused TextField labels, and Checkbox accents stay crisp (>= 7:1) on Dark OLED.
    // Explicit maroon `Button(containerColor = TrilogyColors.Accent)` keeps brand accent.
    val scheme = darkColorScheme(
        primary = preset.secondary,
        onPrimary = Color(0xFF181114),
        primaryContainer = preset.accent.copy(alpha = 0.55f),
        onPrimaryContainer = TrilogyColors.TextPrimary,
        secondary = preset.secondary,
        onSecondary = Color(0xFF181114),
        secondaryContainer = preset.accent.copy(alpha = 0.42f),
        onSecondaryContainer = TrilogyColors.TextPrimary,
        tertiary = preset.accentBright,
        onTertiary = TrilogyColors.TextPrimary,
        background = preset.bgRoot,
        onBackground = TrilogyColors.TextPrimary,
        surface = preset.bgSurface,
        onSurface = TrilogyColors.TextPrimary,
        surfaceVariant = preset.bgCard,
        onSurfaceVariant = TrilogyColors.TextMuted,
        outline = Color.White.copy(alpha = 0.16f),
        outlineVariant = Color.White.copy(alpha = 0.08f),
        error = TrilogyColors.Danger,
    )
    MaterialTheme(
        colorScheme = scheme,
        content = content
    )
}
