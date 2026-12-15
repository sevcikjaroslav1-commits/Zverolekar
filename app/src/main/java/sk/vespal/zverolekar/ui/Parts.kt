package sk.vespal.zverolekar.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import sk.vespal.zverolekar.App
import sk.vespal.zverolekar.Device
import sk.vespal.zverolekar.Hours
import sk.vespal.zverolekar.Lang
import sk.vespal.zverolekar.Open
import sk.vespal.zverolekar.R
import sk.vespal.zverolekar.Vet
import sk.vespal.zverolekar.tr
import java.time.LocalDateTime

/** Aktuálny čas, obnovuje sa každú pol minútu (kvôli „Otvorené“). */
@Composable
fun rememberNow(): State<LocalDateTime> = produceState(LocalDateTime.now()) {
    while (true) {
        delay(30_000)
        value = LocalDateTime.now()
    }
}

fun km(d: Double): String = if (d < 10) "%.1f km".format(Lang.locale, d) else "%.0f km".format(Lang.locale, d)

fun clinics(n: Int): String = if (Lang.isEn) "$n ${if (n == 1) "clinic" else "clinics"}"
else "$n ${if (n == 1) "ambulancia" else if (n in 2..4) "ambulancie" else "ambulancií"}"

@Composable
fun Pill(text: String, bg: Color, fg: Color) {
    Text(
        text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        modifier = Modifier
            .background(bg, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusPills(v: Vet, now: LocalDateTime) {
    val st = v.hours?.at(now)
    val dist = App.dist(v)?.let { " • " + km(it) } ?: ""
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        when (st?.state) {
            Open.YES -> Pill(
                (st.until?.let { tr("Otvorené do ", "Open until ") + Hours.hm(it) } ?: tr("Otvorené nonstop", "Open 24/7")) + dist,
                C.GreenSoft, C.GreenText
            )
            Open.NO -> Pill(tr("Zatvorené", "Closed") + dist, C.Grey, C.Muted)
            else -> Pill(tr("Hodiny neuvedené", "Hours unknown") + dist, C.Grey, C.Muted)
        }
        if (v.emergency) Pill(if (v.hours?.nonstop == true) tr("Pohotovosť 24/7", "Emergency 24/7") else tr("Pohotovosť", "Emergency"), C.RedSoft, C.RedText)
        if (v.unsure) Pill(tr("Over telefonicky", "Call to check"), Color(0xFFFFF0D6), Color(0xFF7A4B00))
    }
}

@Composable
fun BigButton(
    text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null,
    height: Dp = 44.dp, size: Int = 15, textColor: Color = Color.White, onClick: () -> Unit
) {
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = height)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, null, tint = textColor, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(text, color = textColor, fontSize = size.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Zavolať (alebo web, keď telefón nepoznáme) + Navigovať. */
@Composable
fun Actions(v: Vet, height: Dp = 44.dp, size: Int = 15) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CallButton(v, height, size)
        BigButton(tr("Navigovať", "Navigate"), C.Blue, Modifier.weight(1f), Icons.Rounded.NearMe, height, size) { Device.navigate(ctx, v) }
    }
}

@Composable
private fun RowScope.CallButton(v: Vet, height: Dp, size: Int) {
    val ctx = LocalContext.current
    when {
        v.phone.isNotEmpty() ->
            BigButton(tr("Zavolať", "Call"), C.Green, Modifier.weight(1f), Icons.Rounded.Call, height, size) { Device.call(ctx, v) }
        v.web.isNotEmpty() ->
            BigButton(tr("Web", "Website"), C.Teal, Modifier.weight(1f), Icons.Rounded.Language, height, size) { Device.web(ctx, v.web) }
        else -> Box(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(C.Soft)
                .heightIn(min = height),
            contentAlignment = Alignment.Center
        ) { Text(tr("Bez telefónu", "No phone"), color = C.Muted, fontSize = 14.sp) }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .fillMaxWidth()
            .shadow(2.dp, shape)
            .background(C.Surface, shape)
    ) { content() }
}

@Composable
fun VetCard(v: Vet, now: LocalDateTime) {
    Card {
        Row(
            Modifier
                .clickable { App.detail = v }
                .padding(13.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painterResource(R.drawable.pes_macka), null,
                Modifier
                    .size(62.dp)
                    .background(C.Thumb, RoundedCornerShape(10.dp))
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(v.name, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                StatusPills(v, now)
                Text(v.address, color = C.Muted, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(1.dp))
                Actions(v)
            }
        }
    }
}

@Composable
fun Title(text: String) = Text(text, color = C.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
