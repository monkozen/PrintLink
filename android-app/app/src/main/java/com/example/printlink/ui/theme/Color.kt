package com.example.printlink.ui.theme

import androidx.compose.ui.graphics.Color

val PrintLinkBlue = Color(0xFF1768FF)
val PrintLinkDeepBlue = Color(0xFF123CBD)
val PrintLinkAzure = Color(0xFF0A95FF)
val PrintLinkPressed = Color(0xFF1254D6)
val PrintLinkSuccessAccent = Color(0xFF12B76A)
val PrintLinkDangerAccent = Color(0xFFD92D20)
val HeaderWhite = Color.White
val HeaderGradient = listOf(PrintLinkDeepBlue, PrintLinkBlue, PrintLinkAzure)

data class ServiceDeskPalette(
    val canvas: Color, val card: Color, val inset: Color, val border: Color,
    val ink: Color, val secondary: Color, val muted: Color,
    val primary: Color, val onPrimary: Color, val pressed: Color,
    val badge: Color, val badgeInk: Color, val track: Color,
    val success: Color, val successContainer: Color,
    val danger: Color, val dangerContainer: Color,
    val warning: Color, val warningContainer: Color,
    val docx: Color, val docxContainer: Color
)

val LightDeskColors = ServiceDeskPalette(
    canvas = Color(0xFFF5F8FF), card = Color.White,
    inset = Color(0xFFEEF4FF), border = Color(0xFFD6E4FA),
    ink = Color(0xFF183153), secondary = Color(0xFF4A6484),
    muted = Color(0xFF738BA8),
    primary = PrintLinkBlue, onPrimary = Color.White, pressed = PrintLinkPressed,
    badge = Color(0xFFDCE8FF), badgeInk = PrintLinkDeepBlue,
    track = Color(0xFFE2ECFF),
    success = Color(0xFF087843), successContainer = Color(0xFFECFDF3),
    danger = Color(0xFFB42318), dangerContainer = Color(0xFFFEF3F2),
    warning = Color(0xFF805500), warningContainer = Color(0xFFFFF3D8),
    docx = Color(0xFF1747B7), docxContainer = Color(0xFFDCE8FF)
)

val DarkDeskColors = ServiceDeskPalette(
    canvas = Color(0xFF0B1F37), card = Color(0xFF152846),
    inset = Color(0xFF1D3555), border = Color(0xFF3C567A),
    ink = Color(0xFFF1F5FF), secondary = Color(0xFFCBD9EE),
    muted = Color(0xFFA9BDD8),
    primary = Color(0xFF91B8FF), onPrimary = Color(0xFF002A63),
    pressed = Color(0xFFB4CDFF), badge = Color(0xFF243F71),
    badgeInk = Color(0xFFE3EDFF), track = Color(0xFF304969),
    success = Color(0xFF6BE8A8), successContainer = Color(0xFF123C32),
    danger = Color(0xFFFFB4AB), dangerContainer = Color(0xFF482B35),
    warning = Color(0xFFFFD27A), warningContainer = Color(0xFF46361E),
    docx = Color(0xFFB6D0FF), docxContainer = Color(0xFF243F71)
)
