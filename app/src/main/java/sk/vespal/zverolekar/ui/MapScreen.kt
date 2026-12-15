package sk.vespal.zverolekar.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sk.vespal.zverolekar.App
import sk.vespal.zverolekar.Device
import sk.vespal.zverolekar.R
import sk.vespal.zverolekar.fold
import sk.vespal.zverolekar.tr
import kotlin.math.roundToInt

private val STEPS = listOf(20, 50, 100, 0)

@Composable
fun MapScreen() {
    val ctx = LocalContext.current
    val now by rememberNow()
    var picking by remember { mutableStateOf(false) }
    val center = App.center
    val radius = if (center == null) 0 else App.radius
    val vets = remember(App.vets, center, radius, App.onlyOpen, App.onlyEmergency, now) { App.visible(now) }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .background(C.Surface)
                .statusBarsPadding()
                .padding(start = 15.dp, end = 15.dp, top = 8.dp, bottom = 11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (center == null) tr("Celé Slovensko", "All of Slovakia") else tr("Veterinári v okolí", "Vets nearby"),
                    color = C.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1
                )
                SkFlag(Modifier.padding(start = 8.dp))
                Box(Modifier.weight(1f))
                Image(painterResource(R.drawable.logo), null, Modifier.height(40.dp).width(33.dp))
                Text(" Zverolekár", color = C.Teal, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            LocationRow { picking = true }
        }
        Box(Modifier.fillMaxWidth().weight(0.95f)) {
            MapPane(vets, center, radius, App.fromGps, { App.detail = it }, Modifier.fillMaxSize())
            RadiusBox(
                radius, Modifier.align(Alignment.TopEnd).padding(12.dp)
            ) { r ->
                if (r == 0 && center == null) return@RadiusBox
                App.pickRadius(ctx, r)
                if (center == null) picking = true
            }
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 26.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Chip(tr("Otvorené teraz", "Open now"), App.onlyOpen, C.Accent) { App.onlyOpen = it }
                Chip(tr("Pohotovosť", "Emergency"), App.onlyEmergency, Color(0xFFDC4040)) { App.onlyEmergency = it }
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(15.dp, 12.dp, 15.dp, 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    clinics(vets.size) + if (radius > 0) tr(" do $radius km", " within $radius km") else "",
                    color = C.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                )
            }
            if (vets.isEmpty() && App.vets.isNotEmpty()) item { Empty(radius) }
            items(vets, key = { it.id }) { VetCard(it, now) }
        }
    }
    if (picking) PlaceDialog { picking = false }
}

@Composable
private fun Empty(radius: Int) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (App.onlyOpen || App.onlyEmergency) tr("S týmto filtrom sa nič nenašlo. Pri mnohých ambulanciách nepoznáme ordinačné hodiny.", "Nothing matches this filter. Many clinics have no listed hours.")
            else tr("V tomto okruhu žiadnu ambulanciu nepoznáme.", "We know of no clinic in this radius."),
            color = C.Muted, fontSize = 15.sp, textAlign = TextAlign.Center
        )
        if (App.onlyOpen || App.onlyEmergency) {
            BigButton(tr("Vypnúť filter", "Clear filter"), C.Teal, Modifier.width(220.dp)) { App.onlyOpen = false; App.onlyEmergency = false }
        } else if (radius in 1..99) {
            val next = if (radius == 20) 50 else 100
            BigButton(tr("Hľadať do $next km", "Search within $next km"), C.Teal, Modifier.width(220.dp)) { App.pickRadius(ctx, next) }
        }
    }
}

@Composable
private fun LocationRow(onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(C.Field)
            .border(1.dp, C.Line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 46.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        if (App.locating) CircularProgressIndicator(Modifier.size(20.dp), color = C.Accent, strokeWidth = 2.dp)
        else Icon(Icons.Rounded.MyLocation, null, tint = C.Muted, modifier = Modifier.size(20.dp))
        val around = tr("okolie", "nearby")
        Text(
            buildAnnotatedString {
                append(
                    when {
                        App.center == null && App.locating -> tr("Zisťujem polohu…", "Finding your location…")
                        App.center == null -> tr("Vyber polohu alebo mesto", "Choose location or town")
                        App.fromGps -> tr("Moja poloha: ", "My location: ")
                        else -> tr("Mesto: ", "Town: ")
                    }
                )
                if (App.center != null) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(if (App.centerName.isEmpty()) "GPS" else "${App.centerName} & $around")
                }
            },
            color = C.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        Icon(Icons.Rounded.ChevronRight, null, tint = C.Muted)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RadiusBox(radius: Int, modifier: Modifier, onPick: (Int) -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val label = tr("Okruh: ", "Radius: ")
    fun name(r: Int) = if (r == 0) tr("celé SR", "all") else "$r km"
    var pos by remember(radius) { mutableStateOf(STEPS.indexOf(radius).coerceAtLeast(0).toFloat()) }
    val current = name(STEPS[pos.roundToInt().coerceIn(0, 3)])
    Column(
        modifier
            .width(176.dp)
            .shadow(3.dp, shape)
            .background(C.Surface, shape)
            .padding(start = 12.dp, end = 12.dp, top = 8.dp)
    ) {
        Text(
            buildAnnotatedString {
                append(label)
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(current) }
            },
            color = C.Text, fontSize = 14.sp
        )
        Slider(
            value = pos,
            onValueChange = { pos = it },
            onValueChangeFinished = {
                val i = pos.roundToInt().coerceIn(0, 3)
                pos = i.toFloat()
                onPick(STEPS[i])
                if (App.center == null) pos = 3f // bez polohy okruh nemá stred
            },
            valueRange = 0f..3f,
            steps = 2,
            thumb = { Box(Modifier.size(22.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape).border(2.dp, C.Accent, CircleShape)) },
            track = { s ->
                SliderDefaults.Track(
                    sliderState = s, modifier = Modifier.height(5.dp), thumbTrackGapSize = 0.dp, drawStopIndicator = null,
                    colors = SliderDefaults.colors(
                        activeTrackColor = C.Accent, inactiveTrackColor = Color(0xFFD5DAEA),
                        activeTickColor = Color.White, inactiveTickColor = C.Accent
                    )
                )
            },
            modifier = Modifier.height(40.dp).semantics { contentDescription = label + current }
        )
    }
}

@Composable
private fun Chip(text: String, on: Boolean, dot: Color, onChange: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .shadow(3.dp, shape)
            .clip(shape)
            .background(if (on) C.Teal else C.Surface)
            .toggleable(on, role = Role.Checkbox, onValueChange = onChange)
            .height(40.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(10.dp).background(if (on) Color.White else dot, CircleShape))
        Text(text, color = if (on) Color.White else C.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Voľba stredu hľadania: GPS, celé Slovensko alebo mesto. */
@Composable
private fun PlaceDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var denied by remember { mutableStateOf(false) }
    val ask = rememberLocationRequest(onClose) { denied = true }
    val towns = remember(q, App.towns) { if (q.isBlank()) emptyList() else fold(q.trim()).let { f -> App.towns.filter { fold(it.name).startsWith(f) } + App.towns.filter { f in fold(it.name) && !fold(it.name).startsWith(f) } }.take(30) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = C.Surface,
        confirmButton = { TextButton(onClose) { Text(tr("Zavrieť", "Close")) } },
        title = { Text(tr("Kde hľadať?", "Where to search?"), fontSize = 20.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Choice(Icons.Rounded.MyLocation, tr("Moja poloha (GPS)", "My location (GPS)")) { ask() }
                if (denied) {
                    Text(
                        tr("Poloha je zakázaná. Povolíš ju v nastaveniach aplikácie.", "Location is blocked. Allow it in app settings."),
                        color = C.RedText, fontSize = 14.sp
                    )
                    TextButton({ Device.openSettings(ctx) }) { Text(tr("Otvoriť nastavenia", "Open settings")) }
                }
                Choice(Icons.Rounded.Public, tr("Celé Slovensko", "All of Slovakia")) { App.wholeCountry(); onClose() }
                OutlinedTextField(
                    q, { q = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(tr("Alebo napíš mesto", "Or type a town")) }
                )
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(towns) { t ->
                        Text(
                            t.name, color = C.Text, fontSize = 16.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { App.moveTo(t.pos, gps = false, name = t.name); onClose() }
                                .padding(vertical = 13.dp, horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun Choice(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(C.Soft)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 50.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = C.Teal)
        Text(text, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}
