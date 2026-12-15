package sk.vespal.zverolekar.ui

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.platform.LocalContext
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
else "$n ${if (n == 1) "klinika" else if (n in 2..4) "kliniky" else "kliník"}"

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

/** Nízka karta: vzdialenosť vľavo, údaje v strede, Volať a Trasa vpravo. */
@Composable
fun VetCard(v: Vet, now: LocalDateTime, emergencyTag: Boolean = true) {
    val ctx = LocalContext.current
    Card {
        Row(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .clickable { App.detail = v }
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.width(46.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Image(petPicture(), null, Modifier.size(38.dp).background(C.Thumb, RoundedCornerShape(10.dp)))
                App.dist(v)?.let { Text(km(it), color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(v.shortName, color = C.Text, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                StatusLine(v, now, emergencyTag = emergencyTag)
                Text(v.cityFirst, color = C.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                when {
                    v.phone.isNotEmpty() -> MiniAction(Icons.Rounded.Call, tr("Volať", "Call"), C.Green) { Device.call(ctx, v) }
                    v.web.isNotEmpty() -> MiniAction(Icons.Rounded.Language, "Web", C.Teal) { Device.web(ctx, v.web) }
                    else -> MiniAction(Icons.Rounded.Call, tr("Bez tel.", "No tel."), C.Soft, C.Muted, null)
                }
                MiniAction(Icons.Rounded.NearMe, tr("Trasa", "Route"), C.Blue) { Device.navigate(ctx, v) }
            }
        }
    }
}

@Composable
private fun MiniAction(icon: ImageVector, label: String, bg: Color, fg: Color = Color.White, onClick: (() -> Unit)?) {
    Column(
        Modifier
            .clip(RoundedCornerShape(11.dp))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .size(width = 45.dp, height = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

/** „Otvorené do 17:00“ a podobne, v jednom riadku s farebnou bodkou. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusLine(v: Vet, now: LocalDateTime, emergencyTag: Boolean = true) {
    val st = v.hours?.at(now)
    val (text, fg, dot) = when (st?.state) {
        Open.YES -> Triple(st.until?.let { tr("Otvorené do ", "Open until ") + Hours.hm(it) } ?: tr("Nonstop 24/7", "Open 24/7"), C.GreenText, Color(0xFF1FAE7E))
        Open.NO -> Triple(tr("Zatvorené", "Closed"), C.Muted, Color(0xFF8A95A2))
        else -> Triple(tr("Hodiny neuvedené", "Hours unknown"), C.Muted, Color(0xFFC3CAD3))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(dot, CircleShape))
            Text(" $text", color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        if (emergencyTag && v.emergency) Tag(tr("Pohotovosť", "Emergency"), C.RedSoft, C.RedText)
        if (v.unsure) Tag(tr("Over telefonicky", "Call to check"), Color(0xFFFFF0D6), Color(0xFF7A4B00))
    }
}

@Composable
private fun Tag(t: String, bg: Color, fg: Color) = Text(
    t, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
    modifier = Modifier.background(bg, RoundedCornerShape(7.dp)).padding(horizontal = 6.dp, vertical = 1.dp)
)

/** Rad tlačidiel, z ktorých je vybrané jedno. */
@Composable
fun <T> Segments(items: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, firstWeight: Float = 1f, size: Int = 14, onPick: (T) -> Unit) {
    Row(
        modifier.fillMaxWidth().background(Color(0xFFE9EEF5), RoundedCornerShape(11.dp)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items.forEachIndexed { i, (value, label) ->
            val on = value == selected
            Box(
                Modifier
                    .weight(if (i == 0) firstWeight else 1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (on) C.Teal else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onPick(value) }
                    .height(38.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = if (on) Color.White else C.Text, fontSize = size.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

private var petBitmap: ImageBitmap? = null

/** Psík s mačkou nakreslený raz a použitý na všetkých kartách (plynulejšie posúvanie). */
@Composable
fun petPicture(): ImageBitmap {
    val ctx = LocalContext.current
    return petBitmap ?: ContextCompat.getDrawable(ctx, R.drawable.pes_macka)!!
        .toBitmap((ctx.resources.displayMetrics.density * 64).toInt(), (ctx.resources.displayMetrics.density * 64).toInt())
        .asImageBitmap().also { petBitmap = it }
}

@Composable
fun Title(text: String) = Text(text, color = C.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
