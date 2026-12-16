package sk.vespal.zverolekar

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.util.UUID

/** Zoznam ambulancií, ktorý GitHub každý týždeň obnoví z OpenStreetMap. */
private const val DATA_URL =
    "https://raw.githubusercontent.com/sevcikjaroslav1-commits/Zverolekar/main/app/src/main/assets/vets.json"

val KRAJE = linkedMapOf(
    "BA" to "Bratislavský kraj", "TT" to "Trnavský kraj", "TN" to "Trenčiansky kraj", "NR" to "Nitriansky kraj",
    "ZA" to "Žilinský kraj", "BB" to "Banskobystrický kraj", "PO" to "Prešovský kraj", "KE" to "Košický kraj"
)

private val GENERIC = Regex("^Veterin[aá]rna ambulancia(?= \\S)", RegexOption.IGNORE_CASE)

class Vet(
    val id: String, private val rawName: String, val pos: Pos, val city: String, val street: String,
    val kraj: String, val phone: String, val web: String, val hours: Hours?, val hoursRaw: String, val emergency: Boolean, val unsure: Boolean
) {
    val name: String
        get() = rawName.ifEmpty { tr("Veterinárna ambulancia", "Vet clinic") + if (city.isNotEmpty()) " $city" else "" }
    val address: String
        get() = listOf(street, city).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { KRAJE[kraj] ?: "" }
    /** Kratší názov a mesto na začiatku, aby sa na karte neuseklo to dôležité. */
    val shortName: String get() = name.replace(GENERIC, "Vet. ambulancia")
    val cityFirst: String
        get() = listOf(city, street).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { KRAJE[kraj] ?: "" }
    val search: String by lazy { fold("$rawName $city $street veterinar") }
}

class Town(val name: String, val pos: Pos)

class Pet(val id: String, val name: String, val kind: String, val year: Int?, val photo: String?)

/** Celý stav aplikácie. Všetko sa ukladá iba v telefóne. */
object App {
    var vets by mutableStateOf<List<Vet>>(emptyList())
        private set
    var towns by mutableStateOf<List<Town>>(emptyList())
        private set
    var updated by mutableStateOf("")
        private set

    var contact = CONTACT_EMAIL
        private set

    var started by mutableStateOf(false)
        private set
    /** Stred hľadania: poloha z GPS alebo zvolené mesto. null = celé Slovensko. */
    var center by mutableStateOf<Pos?>(null)
    var centerName by mutableStateOf("")
    var fromGps by mutableStateOf(false)
    var locating by mutableStateOf(false)
    /** 20, 50, 100 alebo 0 = celé Slovensko. */
    var radius by mutableStateOf(20)
    var onlyOpen by mutableStateOf(false)
    var onlyEmergency by mutableStateOf(false)
    var detail by mutableStateOf<Vet?>(null)

    val favs = mutableStateListOf<String>()
    val pets = mutableStateListOf<Pet>()

    private var loaded = false
    private fun sp(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun cache(ctx: Context) = File(ctx.filesDir, "vets.json")

    fun init(ctx: Context) {
        if (loaded) return
        loaded = true
        val sp = sp(ctx)
        started = sp.getBoolean("started", false)
        radius = sp.getInt("radius", 20)
        favs += sp.getString("favs", "")!!.split(',').filter { it.isNotEmpty() }
        runCatching {
            val a = JSONArray(sp.getString("pets", "[]"))
            for (i in 0 until a.length()) a.getJSONObject(i).let {
                pets += Pet(it.getString("id"), it.getString("n"), it.optString("k", "pes"),
                    it.optInt("y", 0).takeIf { y -> y > 0 }, it.optString("f", "").ifEmpty { null })
            }
        }
    }

    suspend fun load(ctx: Context) {
        if (vets.isEmpty()) {
            val d = withContext(Dispatchers.IO) {
                val own = runCatching { parse(ctx.assets.open("vets.json").bufferedReader().use { it.readText() }) }.getOrNull()
                val net = runCatching { cache(ctx).takeIf { it.exists() }?.let { parse(it.readText()) } }.getOrNull()
                if (net != null && (own == null || net.updated >= own.updated)) net else own
            }
            if (d != null) show(d)
        }
        refresh(ctx)
    }

    /** Raz denne skúsi stiahnuť novší zoznam; bez internetu ostáva uložený. */
    private suspend fun refresh(ctx: Context) {
        val sp = sp(ctx)
        if (System.currentTimeMillis() - sp.getLong("checked", 0) < 24 * 3600_000L) return
        val fresh = withContext(Dispatchers.IO) {
            runCatching {
                val c = URL(DATA_URL).openConnection() as HttpURLConnection
                c.connectTimeout = 10_000
                c.readTimeout = 20_000
                try {
                    if (c.responseCode != 200) return@runCatching null
                    val text = c.inputStream.bufferedReader().use { it.readText() }
                    val d = parse(text)
                    if (d.vets.size < 50 || d.vets.size < vets.size * 0.6) null
                    else {
                        val tmp = File(ctx.filesDir, "vets.tmp")
                        tmp.writeText(text)
                        tmp.renameTo(cache(ctx))
                        d
                    }
                } finally {
                    c.disconnect()
                }
            }.getOrNull()
        } ?: return
        sp.edit().putLong("checked", System.currentTimeMillis()).apply()
        if (fresh.updated > updated) show(fresh)
    }

    private class Parsed(val contact: String, val updated: String, val towns: List<Town>, val vets: List<Vet>)

    private fun show(d: Parsed) {
        updated = d.updated
        if ('@' in d.contact) contact = d.contact
        towns = d.towns
        vets = d.vets
    }

    private fun parse(text: String): Parsed {
        val o = JSONObject(text)
        val items = o.getJSONArray("items")
        val t = o.optJSONArray("towns") ?: JSONArray()
        return Parsed(
            o.optString("contact"),
            o.optString("updated"),
            (0 until t.length()).map { i -> t.getJSONArray(i).let { Town(it.getString(0), Pos(it.getDouble(1), it.getDouble(2))) } },
            (0 until items.length()).map { i ->
                items.getJSONObject(i).let {
                    val h = it.optString("h")
                    Vet(it.getString("id"), it.optString("n"), Pos(it.getDouble("la"), it.getDouble("lo")), it.optString("c"),
                        it.optString("a"), it.optString("k"), it.optString("p"), it.optString("w"),
                        runCatching { Hours.parse(h) }.getOrNull(), h, it.optInt("e") == 1, it.optInt("u") == 1)
                }
            }
        )
    }

    fun start(ctx: Context) {
        started = true
        sp(ctx).edit().putBoolean("started", true).apply()
    }

    fun pickRadius(ctx: Context, r: Int) {
        radius = r
        sp(ctx).edit().putInt("radius", r).apply()
    }

    fun moveTo(p: Pos, gps: Boolean, name: String? = null) {
        center = p
        fromGps = gps
        centerName = name ?: towns.minByOrNull { distKm(p, it.pos) }?.takeIf { distKm(p, it.pos) < 40 }?.name ?: ""
        if (radius == 0) radius = 20
    }

    fun wholeCountry() {
        center = null
        fromGps = false
    }

    fun dist(v: Vet): Double? = center?.let { distKm(it, v.pos) }

    /** Ambulancie na mape podľa okruhu a filtrov, najbližšie prvé. */
    fun visible(now: LocalDateTime): List<Vet> = sorted(vets.filter { v ->
        val d = dist(v)
        (d == null || radius == 0 || d <= radius) &&
            (!onlyEmergency || v.emergency) &&
            (!onlyOpen || v.hours?.at(now)?.state == Open.YES)
    })

    fun sorted(l: List<Vet>): List<Vet> {
        val c = center
        return if (c != null) l.sortedBy { distKm(c, it.pos) } else l.sortedBy { fold(it.city + " " + it.name) }
    }

    fun toggleFav(ctx: Context, id: String) {
        if (!favs.remove(id)) favs.add(id)
        sp(ctx).edit().putString("favs", favs.joinToString(",")).apply()
    }

    fun savePet(ctx: Context, p: Pet) {
        val i = pets.indexOfFirst { it.id == p.id }
        if (i >= 0) pets[i] = p else pets += p
        storePets(ctx)
    }

    fun removePet(ctx: Context, p: Pet) {
        pets.removeAll { it.id == p.id }
        p.photo?.let { File(it).delete() }
        storePets(ctx)
    }

    private fun storePets(ctx: Context) {
        val a = JSONArray()
        pets.forEach { a.put(JSONObject().put("id", it.id).put("n", it.name).put("k", it.kind).put("y", it.year ?: 0).put("f", it.photo ?: "")) }
        sp(ctx).edit().putString("pets", a.toString()).apply()
    }

    /** Zmenšená kópia fotky v súkromnom priečinku aplikácie. */
    suspend fun copyPhoto(ctx: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val full = if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    d.setTargetSampleSize((minOf(info.size.width, info.size.height) / 400).coerceAtLeast(1))
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(ctx.contentResolver, uri)
            }
            val s = minOf(full.width, full.height)
            val sq = Bitmap.createBitmap(full, (full.width - s) / 2, (full.height - s) / 2, s, s)
            val f = File(ctx.filesDir, "pet-${UUID.randomUUID()}.jpg")
            f.outputStream().use { Bitmap.createScaledBitmap(sq, 400, 400, true).compress(Bitmap.CompressFormat.JPEG, 88, it) }
            f.absolutePath
        }.getOrNull()
    }
}
