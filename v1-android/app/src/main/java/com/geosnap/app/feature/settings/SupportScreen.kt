package com.geosnap.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.geosnap.app.core.design.Banner
import com.geosnap.app.core.design.BannerTone
import com.geosnap.app.core.design.DetailScreen
import com.geosnap.app.core.design.Geo
import com.geosnap.app.core.design.GeoButton
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.design.LogoMark
import com.geosnap.app.core.design.Radius
import com.geosnap.app.core.design.Space
import com.geosnap.app.core.design.springPress
import com.geosnap.app.core.media.Share

/**
 * Optional support over UPI (Google Pay, PhonePe, Paytm…). Low-key: no amounts pushed, no nagging,
 * and the receiving address never appears in the app; the UPI app shows it on its own confirm screen.
 */
@Composable
fun SupportScreen(nav: NavHostController) {
    val context = LocalContext.current
    val c = Geo.c
    var amount by remember { mutableStateOf<Int?>(null) }
    var noApp by remember { mutableStateOf(false) }

    DetailScreen("Support GeoSnap", onBack = { nav.popBackStack() }, testTag = "support-screen") {
        Column(Modifier.fillMaxWidth().padding(top = Space.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.geosnap.app.R.drawable.support_geo), contentDescription = null, modifier = Modifier.height(104.dp))
            Text("Enjoying GeoSnap?", style = Geo.t.display, textAlign = TextAlign.Center)
            Text(
                "GeoSnap is free, with no ads or subscriptions, and it always will be. If it saves you time, you can chip in. It's completely optional.",
                style = Geo.t.body.copy(color = c.textMuted), textAlign = TextAlign.Center,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                listOf(29, 49, 99, null).forEach { a ->
                    val on = amount == a
                    Box(
                        Modifier.weight(1f).height(48.dp).springPress(onClick = { amount = a }, role = Role.RadioButton, label = a?.let { "₹$it" } ?: "Any amount")
                            .clip(RoundedCornerShape(Radius.lg)).background(if (on) c.primary else c.surface)
                            .border(0.5.dp, if (on) c.primary else c.border, RoundedCornerShape(Radius.lg))
                            .testTag("support-amount-${a ?: "any"}").semantics { stateDescription = if (on) "Selected" else "" },
                        contentAlignment = Alignment.Center,
                    ) { Text(a?.let { "₹$it" } ?: "Any", style = Geo.t.label.copy(fontSize = 15.sp, color = if (on) c.onPrimary else c.text)) }
                }
            }
            GeoButton(
                "Support with UPI", { noApp = !Share.supportUpi(context, amount) },
                icon = Icons.external, modifier = Modifier.fillMaxWidth(), enabled = Share.supportAvailable, testTag = "support-open",
            )
            if (!Share.supportAvailable) Banner("UPI is unavailable in this build.", BannerTone.Info)
            if (noApp) Banner("No UPI app found. Install Google Pay, PhonePe or Paytm to support.", BannerTone.Info)
            Text("Opens your UPI app (Google Pay, PhonePe, Paytm…) to confirm. GeoSnap never sees your payment details.", style = Geo.t.caption, textAlign = TextAlign.Center)
            Spacer(Modifier.height(Space.lg))
        }
    }
}
