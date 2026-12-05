package com.geosnap.app.core.design

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geosnap.app.R

/** Ionicons, the same icon font the v0 prototype used (components/Icon.tsx), so icons match 1:1. */
val Ionicons = FontFamily(Font(R.font.ionicons))

/** An outline glyph and its filled form (active tab, selected state). */
data class GeoIcon(val outline: String, val filled: String)

private fun g(cp: Int) = String(Character.toChars(cp))

/** Generated from v0 components/Icon.tsx + the Ionicons glyph map. */
object Icons {
    val camera = GeoIcon(g(0xF1DC), g(0xF1DB))
    val gallery = GeoIcon(g(0xF392), g(0xF391))
    val calendar = GeoIcon(g(0xF1D6), g(0xF1CF))
    val map = GeoIcon(g(0xF443), g(0xF442))
    val settings = GeoIcon(g(0xF56C), g(0xF56B))
    val flashOff = GeoIcon(g(0xF318), g(0xF318))
    val flashOn = GeoIcon(g(0xF316), g(0xF316))
    val flashAuto = GeoIcon(g(0xF31A), g(0xF31A))
    val flip = GeoIcon(g(0xF1DE), g(0xF1DE))
    val pin = GeoIcon(g(0xF3C5), g(0xF3C4))
    val pinOff = GeoIcon(g(0xF470), g(0xF470))
    val search = GeoIcon(g(0xF563), g(0xF563))
    val close = GeoIcon(g(0xF24A), g(0xF24A))
    val check = GeoIcon(g(0xF21D), g(0xF21D))
    val edit = GeoIcon(g(0xF293), g(0xF293))
    val share = GeoIcon(g(0xF572), g(0xF572))
    val trash = GeoIcon(g(0xF5F6), g(0xF5F6))
    val play = GeoIcon(g(0xF4C6), g(0xF4C6))
    val video = GeoIcon(g(0xF611), g(0xF60D))
    val chevronRight = GeoIcon(g(0xF23B), g(0xF23B))
    val chevronDown = GeoIcon(g(0xF232), g(0xF232))
    val chevronUp = GeoIcon(g(0xF241), g(0xF241))
    val back = GeoIcon(g(0xF229), g(0xF229))
    val arrow = GeoIcon(g(0xF133), g(0xF133))
    val export = GeoIcon(g(0xF2B4), g(0xF2B4))
    val external = GeoIcon(g(0xF488), g(0xF488))
    val heart = GeoIcon(g(0xF377), g(0xF377))
    val info = GeoIcon(g(0xF399), g(0xF399))
    val note = GeoIcon(g(0xF2B4), g(0xF2B4))
    val eyeOff = GeoIcon(g(0xF2E8), g(0xF2E8))
    val globe = GeoIcon(g(0xF350), g(0xF350))
    val refresh = GeoIcon(g(0xF518), g(0xF518))
    val timer = GeoIcon(g(0xF5E1), g(0xF5E1))
    val timerOff = GeoIcon(g(0xF5E1), g(0xF5E1))
    val grid = GeoIcon(g(0xF356), g(0xF356))
    val gridOff = GeoIcon(g(0xF593), g(0xF593))
    val stamp = GeoIcon(g(0xF4EB), g(0xF4EA))
    val stampOff = GeoIcon(g(0xF4EB), g(0xF4EB))
    val checkCircle = GeoIcon(g(0xF21E), g(0xF21E))
    val circle = GeoIcon(g(0xF2CC), g(0xF2CC))
    val palette = GeoIcon(g(0xF27E), g(0xF27E))
    val photo = GeoIcon(g(0xF38F), g(0xF38E))
    val more = GeoIcon(g(0xF2CE), g(0xF2CE))
    val torchOn = GeoIcon(g(0xF31C), g(0xF31C))
    val torchOff = GeoIcon(g(0xF31D), g(0xF31D))
    val tune = GeoIcon(g(0xF48B), g(0xF48B))
    val mic = GeoIcon(g(0xF45E), g(0xF45E))
    val lock = GeoIcon(g(0xF3C8), g(0xF3C8))
    val aspect = GeoIcon(g(0xF296), g(0xF296))
    val sparkles = GeoIcon(g(0xF58D), g(0xF58D))
    val layers = GeoIcon(g(0xF3B0), g(0xF3B0))
    val zoomIn = GeoIcon(g(0xF107), g(0xF103))
    val pause = GeoIcon(g(0xF497), g(0xF493))
    val sun = GeoIcon(g(0xF5AE), g(0xF5AD))
    val lockClosed = GeoIcon(g(0xF3C7), g(0xF3C7))
    val zoomOut = GeoIcon(g(0xF524), g(0xF520))
    val locate = GeoIcon(g(0xF3C2), g(0xF3C1))
    val aperture = GeoIcon(g(0xF11F), g(0xF11F))
    val contrast = GeoIcon(g(0xF28D), g(0xF28D))
    val scan = GeoIcon(g(0xF55A), g(0xF55A))
    val albums = GeoIcon(g(0xF110), g(0xF110))
    val sunny = GeoIcon(g(0xF5AE), g(0xF5AE))
    val partlySunny = GeoIcon(g(0xF491), g(0xF491))
    val cloud = GeoIcon(g(0xF25D), g(0xF25D))
    val rain = GeoIcon(g(0xF509), g(0xF509))
    val storm = GeoIcon(g(0xF5D8), g(0xF5D8))
    val snow = GeoIcon(g(0xF58A), g(0xF58A))
    val water = GeoIcon(g(0xF62F), g(0xF62F))
    val wind = GeoIcon(g(0xF590), g(0xF590))
    val thermometer = GeoIcon(g(0xF5CF), g(0xF5CF))
    val download = GeoIcon(g(0xF2BA), g(0xF2B9))
    val cloudDownload = GeoIcon(g(0xF258), g(0xF257))
    val document = GeoIcon(g(0xF2B4), g(0xF2B3))
    val help = GeoIcon(g(0xF37E), g(0xF37D))
    val heartFilled = GeoIcon(g(0xF377), g(0xF36A))
    val shield = GeoIcon(g(0xF579), g(0xF578))
    val phone = GeoIcon(g(0xF4B5), g(0xF4B4))
    val github = GeoIcon(g(0xF3F3), g(0xF3F3))
    val folder = GeoIcon(g(0xF329), g(0xF325))
    val moon = GeoIcon(g(0xF461), g(0xF461))
    val hand = GeoIcon(g(0xF35C), g(0xF35C))
    val upgrade = GeoIcon(g(0xF147), g(0xF146))
}

@Composable
fun GeoIconView(icon: GeoIcon, size: Dp = 22.dp, color: Color = Geo.c.text, filled: Boolean = false, contentDescription: String? = null, modifier: Modifier = Modifier) {
    val sem = if (contentDescription == null) Modifier.clearAndSetSemantics { } else Modifier.clearAndSetSemantics { this.contentDescription = contentDescription }
    Text(
        text = if (filled) icon.filled else icon.outline,
        modifier = modifier.size(size).then(sem),
        style = TextStyle(fontFamily = Ionicons, fontSize = (size.value * 0.92f).sp, lineHeight = size.value.sp, color = color, textAlign = TextAlign.Center),
    )
}
