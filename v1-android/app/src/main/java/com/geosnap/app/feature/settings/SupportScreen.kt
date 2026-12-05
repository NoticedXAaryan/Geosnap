package com.geosnap.app.feature.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.geosnap.app.BuildConfig
import com.geosnap.app.core.design.Banner
import com.geosnap.app.core.design.BannerTone
import com.geosnap.app.core.design.ButtonVariant
import com.geosnap.app.core.design.DetailScreen
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.GeoIconView
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.ListRow
import com.geosnap.app.core.design.LogoMark
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Section
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.design.springPress
import com.geosnap.app.core.media.Share

internal val SignalYellow = Color(0xFFFFE33B)
internal val Ink = Color(0xFF171914)

/** The brand mark with a small heart: used for Support everywhere. */
@Composable
internal fun SupportMark(size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size)) {
        LogoMark(size)
        Box(
            Modifier.align(Alignment.BottomEnd).offset(x = size * 0.12f, y = size * 0.12f).size(size * 0.46f).clip(CircleShape).background(Ink),
            contentAlignment = Alignment.Center,
        ) { GeoIconView(Icons.heartFilled, size * 0.26f, SignalYellow, filled = true) }
    }
}

/**
 * Optional support over UPI (Google Pay, PhonePe, Paytm…), plus free ways to help. No amounts pushed,
 * no nagging. If a UPI app refuses the request, the UPI ID can be copied to pay by hand.
 */
@Composable
fun SupportScreen(nav: NavHostController) {
    val context = LocalContext.current
    val c = Geo.c

    DetailScreen("Support GeoSnap", onBack = { nav.popBackStack() }, testTag = "support-screen") {
        Column(
            Modifier.fillMaxWidth().padding(top = Space.sm, bottom = Space.xl).clip(RoundedCornerShape(Radius.xl)).background(SignalYellow).padding(Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            SupportMark(76.dp)
            Spacer(Modifier.height(Space.xs))
            Text("Free forever. Built by one person.", style = Geo.t.title.copy(color = Ink), textAlign = TextAlign.Center)
            Text("No ads, no subscriptions, no tracking. If GeoSnap saves you time, you can chip in. It's completely optional.", style = Geo.t.body.copy(color = Ink.copy(alpha = .78f)), textAlign = TextAlign.Center)
        }

        if (Share.supportAvailable) {
            Section(title = "Chip in", footer = "Opens a secure payment page. Pay with UPI, card or net banking; GeoSnap never sees your payment details.") {
                Column(Modifier.padding(Space.lg)) {
                    GeoButton("Support GeoSnap", { Share.openSupport(context) }, icon = Icons.heartFilled, modifier = Modifier.fillMaxWidth(), testTag = "support-open")
                }
            }
        }

        Section(title = "Free ways to help") {
            ListRow("Share GeoSnap", "Send the download link to a friend", icon = Icons.share, onClick = { shareApp(context) }, testTag = "support-share")
            ListRow("Star it on GitHub", "Helps others find it", icon = Icons.github, onClick = { Share.openUrl(context, "https://github.com/NoticedXAaryan/Geosnap") }, testTag = "support-star")
            ListRow("Report a problem or idea", "Opens GitHub issues", icon = Icons.help, onClick = { Share.openUrl(context, "https://github.com/NoticedXAaryan/Geosnap/issues/new") }, last = true, testTag = "support-issue")
        }
        Text("Thank you for using GeoSnap.", style = Geo.t.caption, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = Space.lg))
    }
}

internal fun shareApp(context: Context) {
    val text = "GeoSnap: a free camera that stamps the real place, time and map on your photos. https://geospace.aaaryan.space/download/"
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share GeoSnap"))
}
