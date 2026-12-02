package fm.mrc.expensetracker.ui.theme

import androidx.compose.ui.graphics.Color

// Refined fintech palette: deep emerald primary, slate secondary, warm amber tertiary
val Emerald80 = Color(0xFF82D9B3)
val Emerald40 = Color(0xFF0B6E4F)
val EmeraldContainerLight = Color(0xFFD3F4E5)
val EmeraldContainerDark = Color(0xFF005138)

val Slate80 = Color(0xFFB8C9C2)
val Slate40 = Color(0xFF4A635B)
val SlateContainerLight = Color(0xFFD5E8E0)
val SlateContainerDark = Color(0xFF334B44)

val Amber80 = Color(0xFFF3C68F)
val Amber40 = Color(0xFF8C5319)
val AmberContainerLight = Color(0xFFFFDFB8)
val AmberContainerDark = Color(0xFF6B3C06)

val TransferBlueLight = Color(0xFF1565C0)
val TransferBlueDark = Color(0xFF90CAF9)

fun transferColor(dark: Boolean): Color = if (dark) TransferBlueDark else TransferBlueLight

val SurfaceLight = Color(0xFFF7FAF8)
val SurfaceContainerLight = Color(0xFFEDF2EF)
val SurfaceDark = Color(0xFF0F1512)
val SurfaceContainerDark = Color(0xFF19211D)
