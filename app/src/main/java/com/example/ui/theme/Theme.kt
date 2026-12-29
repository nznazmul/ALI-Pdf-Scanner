package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

private val AliPdfLightColorScheme = lightColorScheme(
    primary = BrandBluePrimary,
    onPrimary = BrandBlueOnPrimary,
    primaryContainer = BrandBlueContainer,
    onPrimaryContainer = BrandBlueOnContainer,
    secondary = SlateSecondaryLight,
    onSecondary = SlateOnSecondaryLight,
    secondaryContainer = SlateSecondaryContainerLight,
    onSecondaryContainer = SlateOnSecondaryContainerLight,
    tertiary = CyanTertiaryLight,
    background = ScannerCanvasLight,
    onBackground = InkOnLight,
    surface = ScannerSurfaceLight,
    onSurface = InkOnLight,
    surfaceVariant = ScannerSurfaceVariantLight,
    onSurfaceVariant = MutedInkLight,
    surfaceContainerHigh = ScannerSurfaceHighLight,
    outline = ScannerOutlineLight,
    outlineVariant = ScannerOutlineVariantLight,
    error = ErrorRedLight
)

private val AliPdfDarkColorScheme = darkColorScheme(
    primary = SoftBluePrimaryDark,
    onPrimary = SoftBlueOnPrimaryDark,
    primaryContainer = SoftBlueContainerDark,
    onPrimaryContainer = SoftBlueOnContainerDark,
    secondary = CoolGraySecondaryDark,
    onSecondary = CoolGrayOnSecondaryDark,
    secondaryContainer = CoolGrayContainerDark,
    onSecondaryContainer = CoolGrayOnContainerDark,
    tertiary = CyanTertiaryDark,
    background = ScannerCanvasDark,
    onBackground = OffWhiteOnDark,
    surface = ScannerSurfaceDark,
    onSurface = OffWhiteOnDark,
    surfaceVariant = ScannerSurfaceVariantDark,
    onSurfaceVariant = MutedCoolGrayDark,
    surfaceContainerHigh = ScannerSurfaceHighDark,
    outline = ScannerOutlineDark,
    outlineVariant = ScannerOutlineVariantDark,
    error = ErrorRedDark
)

val AliPdfShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

data class AliPdfExtendedColors(
    val readerDesk: Color,
    val lockBadge: Color,
    val isDark: Boolean,
    val idCardBg: Color,
    val idCardFg: Color,
    val ocrBg: Color,
    val ocrFg: Color,
    val scanBg: Color,
    val scanFg: Color,
    val importBg: Color,
    val importFg: Color,
    val mergeBg: Color,
    val mergeFg: Color,
    val splitBg: Color,
    val splitFg: Color
)

val LocalAliPdfColors = staticCompositionLocalOf {
    AliPdfExtendedColors(
        readerDesk = ReaderDeskLight,
        lockBadge = LockBadgeLight,
        isDark = false,
        idCardBg = BadgeIdCardBgLight,
        idCardFg = BadgeIdCardFgLight,
        ocrBg = BadgeOcrBgLight,
        ocrFg = BadgeOcrFgLight,
        scanBg = BadgeScanBgLight,
        scanFg = BadgeScanFgLight,
        importBg = BadgeImportBgLight,
        importFg = BadgeImportFgLight,
        mergeBg = BadgeMergeBgLight,
        mergeFg = BadgeMergeFgLight,
        splitBg = BadgeSplitBgLight,
        splitFg = BadgeSplitFgLight
    )
}

enum class AppThemeMode { SYSTEM, LIGHT, DARK }

@Composable
fun AliPdfTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) AliPdfDarkColorScheme else AliPdfLightColorScheme
    val extended = if (isDark) {
        AliPdfExtendedColors(
            readerDesk = ReaderDeskDark,
            lockBadge = LockBadgeDark,
            isDark = true,
            idCardBg = BadgeIdCardBgDark,
            idCardFg = BadgeIdCardFgDark,
            ocrBg = BadgeOcrBgDark,
            ocrFg = BadgeOcrFgDark,
            scanBg = BadgeScanBgDark,
            scanFg = BadgeScanFgDark,
            importBg = BadgeImportBgDark,
            importFg = BadgeImportFgDark,
            mergeBg = BadgeMergeBgDark,
            mergeFg = BadgeMergeFgDark,
            splitBg = BadgeSplitBgDark,
            splitFg = BadgeSplitFgDark
        )
    } else {
        AliPdfExtendedColors(
            readerDesk = ReaderDeskLight,
            lockBadge = LockBadgeLight,
            isDark = false,
            idCardBg = BadgeIdCardBgLight,
            idCardFg = BadgeIdCardFgLight,
            ocrBg = BadgeOcrBgLight,
            ocrFg = BadgeOcrFgLight,
            scanBg = BadgeScanBgLight,
            scanFg = BadgeScanFgLight,
            importBg = BadgeImportBgLight,
            importFg = BadgeImportFgLight,
            mergeBg = BadgeMergeBgLight,
            mergeFg = BadgeMergeFgLight,
            splitBg = BadgeSplitBgLight,
            splitFg = BadgeSplitFgLight
        )
    }

    val configuration = LocalConfiguration.current
    val currentLocale = configuration.locales.get(0)
    val isBengali = currentLocale?.language == "bn"
    val typography = buildTypography(isBengali = isBengali)

    CompositionLocalProvider(LocalAliPdfColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = AliPdfShapes,
            content = content
        )
    }
}
