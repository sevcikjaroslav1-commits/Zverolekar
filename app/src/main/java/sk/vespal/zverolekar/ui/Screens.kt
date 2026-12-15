package sk.vespal.zverolekar.ui

import java.time.LocalDateTime
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.rememberLazyListState
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sk.vespal.zverolekar.App
import sk.vespal.zverolekar.Device
import sk.vespal.zverolekar.Hours
import sk.vespal.zverolekar.KRAJE
import sk.vespal.zverolekar.Open
import sk.vespal.zverolekar.Pet
import sk.vespal.zverolekar.R
import sk.vespal.zverolekar.Vet
import sk.vespal.zverolekar.fold
import sk.vespal.zverolekar.tr
import java.time.LocalDate
import java.util.UUID

private val LIST_PADDING = PaddingValues(12.dp, 2.dp, 12.dp, 12.dp)

/** Všetky ambulancie na Slovensku, hľadanie bez GPS. */
@Composable
fun AllScreen() {
    val now by rememberNow()
    var q by rememberSaveable { mutableStateOf("") }
    var kraj by rememberSaveable { mutableStateOf("") }
    var abc by rememberSaveable { mutableStateOf(false) }
    val nearest = App.center != null && !abc
    val list = remember(App.vets, App.center, q, kraj, nearest) {
        val words = fold(q).split(' ').filter { it.isNotEmpty() }
        val found = App.vets.filter { v -> (kraj.isEmpty() || v.kraj == kraj) && words.all { it in v.search } }
        if (nearest) App.sorted(found) else found.sortedBy { fold(it.city + " " + it.name) }
    }
    val state = rememberLazyListState()
    LaunchedEffect(q, kraj, nearest) { state.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.background(C.Surface).statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 5.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title(tr("Všetky kliniky", "All clinics"))
                Text(
                    "${App.vets.size} " + tr("na Slovensku", "in Slovakia"), color = C.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End, modifier = Modifier.weight(1f)
                )
            }
            SearchField(q, tr("Hľadať mesto alebo názov", "Search town or name")) { q = it }
            Segments(listOf("" to tr("Všetky", "All")) + KRAJE.keys.map { it to it }, kraj, firstWeight = 1.75f, size = 13) { kraj = it }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                when {
                    kraj.isNotEmpty() -> KRAJE[kraj] + " · " + clinics(list.size)
                    q.isNotBlank() -> clinics(list.size)
                    nearest -> tr("Zoradené od najbližšej", "Nearest first")
                    else -> tr("Zoradené podľa miest", "Sorted by town")
                },
                color = C.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            if (App.center != null) {
                BigButton(
                    if (abc) tr("Od najbližšej", "Nearest first") else tr("Podľa miest", "By town"), Color(0xFFE3EAF3),
                    height = 36.dp, size = 13, textColor = C.Text
                ) { abc = !abc }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = LIST_PADDING, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (list.isEmpty() && App.vets.isNotEmpty()) item {
                Text(tr("Nič sa nenašlo.", "Nothing found."), color = C.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
            }
            items(list, key = { it.id }) { VetCard(it, now) }
        }
    }
}

@Composable
private fun SearchField(value: String, hint: String, onChange: (String) -> Unit) {
    val shape = RoundedCornerShape(11.dp)
    BasicTextField(
        value, onChange, Modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = true,
        textStyle = TextStyle(color = C.Text, fontSize = 16.sp), cursorBrush = SolidColor(C.Teal),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().height(46.dp).background(C.Field, shape).border(1.dp, C.Line, shape).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, tint = C.Muted, modifier = Modifier.size(21.dp))
                Box(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                    if (value.isEmpty()) Text(hint, color = C.Muted, fontSize = 16.sp, maxLines = 1)
                    field()
                }
                if (value.isNotEmpty()) Box(
                    Modifier.size(46.dp).clickable(role = Role.Button) { onChange("") }, contentAlignment = Alignment.Center
                ) { Icon(Icons.Rounded.Close, tr("Vymazať", "Clear"), tint = C.Muted, modifier = Modifier.size(20.dp)) }
            }
        }
    )
}

@Composable
fun EmergencyScreen() {
    val ctx = LocalContext.current
    val now by rememberNow()
    // najprv pohotovosti, ktoré podľa hodín práve nemajú zatvorené
    val em = remember(App.vets, App.center, now) {
        App.sorted(App.vets.filter { it.emergency }).sortedBy { if (it.hours?.at(now)?.state == Open.NO) 1 else 0 }
    }
    val openNow = remember(App.vets, App.center, now) {
        App.sorted(App.vets.filter { !it.emergency && it.hours?.at(now)?.state == Open.YES && it.phone.isNotEmpty() }).take(15)
    }
    val ask = rememberLocationRequest(onDenied = { Device.locationDenied(ctx) })
    val near = if (App.center != null) em.firstOrNull() else null
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(C.Red).statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 3.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr("Pohotovosť", "Emergency"), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(tr("Najprv vždy zavolaj", "Always call first"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 10.dp, 12.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (near != null) item { NearestEmergency(near, now) }
            else if (App.center == null) item {
                BigButton(tr("Nájsť najbližšiu podľa polohy", "Find the nearest by location"), C.Red, Modifier.fillMaxWidth(), Icons.Rounded.NearMe, 50.dp, 16) { ask() }
            }
            val rest = if (near != null) em.drop(1) else em
            // najbližšie dve hneď, potom otvorené v okolí a až za nimi vzdialenejšie pohotovosti
            if (rest.isNotEmpty()) item { Section(tr("Ďalšie pohotovosti", "Other emergency clinics")) }
            items(rest.take(2), key = { it.id }) { VetCard(it, now, emergencyTag = false) }
            if (openNow.isNotEmpty()) item { Section(if (App.center != null) tr("Teraz otvorené v okolí", "Open now nearby") else tr("Teraz otvorené", "Open now")) }
            items(openNow, key = { it.id }) { VetCard(it, now) }
            if (rest.size > 2) item { Section(tr("Vzdialenejšie pohotovosti", "More distant emergency clinics")) }
            items(rest.drop(2), key = { it.id }) { VetCard(it, now, emergencyTag = false) }
            item {
                Text(
                    tr("Služby sa môžu zmeniť. Pred cestou si ich over telefonicky.", "Duty hours may change. Please call before you go."),
                    color = C.Muted, fontSize = 13.sp, modifier = Modifier.padding(4.dp)
                )
            }
        }
    }
}

@Composable
private fun NearestEmergency(v: Vet, now: LocalDateTime) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(C.Surface).border(2.dp, C.Red, shape).clickable { App.detail = v }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(R.drawable.pes_macka), null, Modifier.size(42.dp).background(C.Thumb, RoundedCornerShape(11.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(tr("Najbližšia pohotovosť", "Nearest emergency clinic"), color = C.Red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    v.name + if (v.city.isNotEmpty() && fold(v.city) !in fold(v.name)) ", ${v.city}" else "",
                    color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                StatusLine(v, now, emergencyTag = false)
            }
            App.dist(v)?.let { Text(km(it), color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (v.phone.isNotEmpty()) BigButton(tr("Zavolať hneď", "Call now"), C.Red, Modifier.weight(1.5f), Icons.Rounded.Call, 48.dp, 16) { Device.call(ctx, v) }
            BigButton(tr("Trasa", "Route"), C.Blue, Modifier.weight(1f), Icons.Rounded.NearMe, 48.dp, 16) { Device.navigate(ctx, v) }
        }
    }
}

@Composable
private fun Section(t: String) =
    Text(t, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp, top = 4.dp))

@Composable
fun DetailScreen(v: Vet) {
    val ctx = LocalContext.current
    val now by rememberNow()
    BackHandler { App.detail = null }
    Column(
        Modifier
            .fillMaxSize()
            .background(C.Bg)
            .pointerInput(Unit) {} // dotyky neprejdú na mapu pod detailom
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            Modifier.fillMaxWidth().background(C.Teal).statusBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            BigButton(tr("Späť", "Back"), C.TealDark, icon = Icons.AutoMirrored.Rounded.ArrowBack) { App.detail = null }
            Text(v.name, color = Color.White, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold)
            Text(listOfNotNull(v.address, KRAJE[v.kraj]).distinct().joinToString(" · "), color = Color.White, fontSize = 15.sp)
            StatusPills(v, now)
        }
        Column(Modifier.padding(15.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Actions(v, 54.dp, 17)
            Card {
                SelectionContainer {
                    Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Heading(tr("Kontakt", "Contact"))
                        val none = tr("neuvedené", "not listed")
                        Line(tr("Telefón", "Phone"), v.phone.ifEmpty { none })
                        Line(tr("Adresa", "Address"), v.address)
                        if (v.web.isEmpty()) Line("Web", none)
                        else Line("Web", v.web.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/'), C.Blue) { Device.web(ctx, v.web) }
                    }
                }
            }
            Card {
                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Heading(tr("Ordinačné hodiny", "Opening hours"))
                    val h = v.hours
                    when {
                        h == null && v.hoursRaw.isNotEmpty() -> Text(v.hoursRaw, color = C.Text, fontSize = 15.sp)
                        h == null -> Text(tr("Hodiny nepoznáme, over si ich telefonicky.", "Hours are unknown, please call to check."), color = C.Muted, fontSize = 15.sp)
                        h.nonstop -> Text(tr("Nonstop, 24 hodín denne", "Open 24 hours"), color = C.Text, fontSize = 15.sp)
                        else -> {
                            val names = if (sk.vespal.zverolekar.Lang.isEn) listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
                            else listOf("Pondelok", "Utorok", "Streda", "Štvrtok", "Piatok", "Sobota", "Nedeľa")
                            names.forEachIndexed { i, n ->
                                val r = h.ranges(i)
                                Line(
                                    n, if (r.isEmpty()) tr("zatvorené", "closed") else r.joinToString(", ") { Hours.hm(it.first) + " – " + Hours.hm(it.last) },
                                    bold = now.dayOfWeek.value - 1 == i
                                )
                            }
                        }
                    }
                }
            }
            val fav = v.id in App.favs
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(
                    if (fav) tr("Uložená", "Saved") else tr("Uložiť", "Save"), if (fav) C.Teal else C.Surface,
                    Modifier.weight(1f).border(1.dp, C.Teal, RoundedCornerShape(10.dp)), height = 48.dp, textColor = if (fav) Color.White else C.Teal
                ) { App.toggleFav(ctx, v.id) }
                BigButton(
                    tr("Nahlásiť chybu", "Report error"), C.Surface,
                    Modifier.weight(1f).border(1.dp, C.Line, RoundedCornerShape(10.dp)), height = 48.dp, textColor = C.Text
                ) { Device.report(ctx, v) }
            }
            Text(
                tr("Údaje: prispievatelia OpenStreetMap a Overture Maps. Pred cestou si ich over telefonicky.", "Data: OpenStreetMap contributors and Overture Maps. Please call before you go."),
                color = C.Muted, fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun Heading(t: String) = Text(t, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun Line(a: String, b: String, color: Color = C.Text, bold: Boolean = false, onClick: (() -> Unit)? = null) {
    val w = if (bold) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(a, color = if (bold) C.Text else C.Muted, fontSize = 15.sp, fontWeight = w)
        Text(b, color = color, fontSize = 15.sp, fontWeight = w, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
fun ProfileScreen() {
    val ctx = LocalContext.current
    var edit by remember { mutableStateOf<Pet?>(null) }
    val ask = rememberLocationRequest(onDenied = { Device.locationDenied(ctx) })
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Title(tr("Profil", "Profile"))
        Text(tr("Bez prihlásenia. Údaje ostávajú len v tvojom telefóne.", "No sign-in. Everything stays on your phone."), color = C.Muted, fontSize = 14.sp)
        Column(Modifier.fillMaxWidth().background(C.Teal, RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            if (App.pets.isEmpty()) Text(tr("Pridaj si svojho psa či mačku.", "Add your dog or cat."), color = Color.White, fontSize = 16.sp)
            App.pets.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().clickable { edit = p }, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    PetPhoto(p.photo, 72)
                    Column {
                        Text(p.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(kindName(p.kind) + (p.year?.let { ", " + age(it) } ?: ""), color = Color.White, fontSize = 15.sp)
                    }
                }
            }
            BigButton(tr("Pridať zvieratko", "Add a pet"), Color.White, Modifier.fillMaxWidth(), height = 46.dp, textColor = C.TealDark) {
                edit = Pet(UUID.randomUUID().toString(), "", "pes", null, null)
            }
        }
        Card {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Heading(tr("Uložené kliniky", "Saved clinics"))
                val favs = App.vets.filter { it.id in App.favs }
                if (favs.isEmpty()) Text(tr("Zatiaľ žiadne. Uložíš ich v detaile kliniky.", "None yet. Save them from a clinic page."), color = C.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
                favs.forEach { v -> MenuRow(v.name) { App.detail = v } }
            }
        }
        Card {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Heading(tr("Nastavenia", "Settings"))
                MenuRow(tr("Moja poloha", "My location"), if (App.fromGps) tr("zapnutá", "on") else tr("použiť GPS", "use GPS")) { ask() }
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Jazyk", "Language"), color = C.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    LangSwitch()
                }
                MenuRow(tr("Pridať chýbajúcu kliniku", "Add a missing clinic")) { Device.report(ctx, null) }
                MenuRow(tr("Ochrana súkromia", "Privacy policy")) {
                    Device.web(ctx, "https://github.com/sevcikjaroslav1-commits/Zverolekar/blob/main/PRIVACY.md")
                }
            }
        }
        Text(
            tr("Ambulancie a mapa: © prispievatelia OpenStreetMap (ODbL), Overture Maps Foundation, OpenMapTiles, OpenFreeMap.", "Clinics and map: © OpenStreetMap contributors (ODbL), Overture Maps Foundation, OpenMapTiles, OpenFreeMap.") +
                (if (App.updated.isNotEmpty()) "\n" + tr("Zoznam z ", "List from ") + date(App.updated) else "") + " · © VESPAL s. r. o.",
            color = C.Muted, fontSize = 13.sp, modifier = Modifier.clickable { Device.web(ctx, "https://www.openstreetmap.org/copyright") }
        )
    }
    edit?.let { p -> PetDialog(p) { edit = null } }
}

private fun date(iso: String): String = runCatching { LocalDate.parse(iso).let { "${it.dayOfMonth}. ${it.monthValue}. ${it.year}" } }.getOrDefault(iso)

private fun kindName(k: String) = when (k) {
    "macka" -> tr("Mačka", "Cat")
    "ine" -> tr("Iné", "Other")
    else -> tr("Pes", "Dog")
}

private fun age(year: Int): String {
    val n = (LocalDate.now().year - year).coerceAtLeast(0)
    return if (sk.vespal.zverolekar.Lang.isEn) "$n ${if (n == 1) "year" else "years"}" else "$n ${if (n == 1) "rok" else if (n in 2..4) "roky" else "rokov"}"
}

@Composable
private fun MenuRow(a: String, b: String = "", onClick: () -> Unit) {
    HorizontalDivider(color = C.Divider, modifier = Modifier.padding(top = 4.dp))
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 50.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(a, color = C.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (b.isNotEmpty()) Text(b, color = C.Blue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PetPhoto(path: String?, size: Int) {
    val bmp = remember(path) { path?.let { runCatching { BitmapFactory.decodeFile(it)?.asImageBitmap() }.getOrNull() } }
    val m = Modifier.size(size.dp).clip(CircleShape).background(C.Thumb)
    if (bmp != null) Image(bmp, null, m, contentScale = ContentScale.Crop)
    else Image(painterResource(R.drawable.pes_macka), null, m.padding((size / 8).dp))
}

@Composable
private fun PetDialog(p: Pet, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val known = App.pets.any { it.id == p.id }
    var name by remember(p.id) { mutableStateOf(p.name) }
    var kind by remember(p.id) { mutableStateOf(p.kind) }
    var year by remember(p.id) { mutableStateOf(p.year?.toString() ?: "") }
    var photo by remember(p.id) { mutableStateOf(p.photo) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { App.copyPhoto(ctx, uri)?.let { photo = it } }
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = C.Surface,
        title = { Text(if (known) tr("Upraviť", "Edit") else tr("Nové zvieratko", "New pet"), fontSize = 20.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.clickable(role = Role.Button) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PetPhoto(photo, 64)
                    Text(tr("Vybrať fotku", "Choose a photo"), color = C.Blue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedTextField(name, { name = it.take(30) }, singleLine = true, label = { Text(tr("Meno", "Name")) })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("pes", "macka", "ine").forEach { k ->
                        BigButton(kindName(k), if (kind == k) C.Teal else C.Soft, Modifier.weight(1f), textColor = if (kind == k) Color.White else C.Text) { kind = k }
                    }
                }
                OutlinedTextField(
                    year, { year = it.filter(Char::isDigit).take(4) }, singleLine = true,
                    label = { Text(tr("Rok narodenia", "Year of birth")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                App.savePet(ctx, Pet(p.id, name.trim(), kind, year.toIntOrNull()?.takeIf { it in 1970..LocalDate.now().year }, photo))
                onClose()
            }) { Text(tr("Uložiť", "Save")) }
        },
        dismissButton = {
            Row {
                if (known) TextButton({ App.removePet(ctx, p); onClose() }) { Text(tr("Odstrániť", "Delete"), color = C.Red) }
                TextButton(onClose) { Text(tr("Zrušiť", "Cancel")) }
            }
        }
    )
}
