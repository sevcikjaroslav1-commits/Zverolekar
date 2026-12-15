package sk.vespal.zverolekar

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat

/** Kontakt na nahlásenie chyby. Kým je prázdny, hlásenie ide cez poznámku v OpenStreetMap. */
const val CONTACT_EMAIL = ""

val LOCATION_PERMISSIONS =
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

object Device {
    fun hasLocation(ctx: Context): Boolean = LOCATION_PERMISSIONS.any {
        ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
    }

    fun locationOn(ctx: Context): Boolean =
        LocationManagerCompat.isLocationEnabled(ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager)

    /** Najprv rýchla posledná poloha, potom presnejšia. Poloha sa nikam neposiela. */
    @SuppressLint("MissingPermission")
    fun locate(ctx: Context) {
        if (!hasLocation(ctx) || App.locating) return
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val fine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val providers = lm.getProviders(true).filter {
            it != LocationManager.PASSIVE_PROVIDER && (fine || it != LocationManager.GPS_PROVIDER)
        }
        if (providers.isEmpty()) {
            toast(ctx, tr("Poloha v telefóne je vypnutá", "Location is turned off"))
            return
        }
        var best: Location? = null
        fun use(l: Location?) {
            if (l == null) return
            val b = best
            if (b != null && l.accuracy > b.accuracy && l.time - b.time < 120_000) return
            best = l
            App.moveTo(Pos(l.latitude, l.longitude), gps = true)
        }
        providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time < 15 * 60_000 }
            .minByOrNull { it.accuracy }?.let { use(it) }

        App.locating = true
        val cancel = CancellationSignal()
        val handler = Handler(Looper.getMainLooper())
        var waiting = providers.size
        val finish = Runnable {
            if (App.locating) {
                App.locating = false
                cancel.cancel()
                if (best == null) toast(ctx, tr("Polohu sa nepodarilo zistiť", "Could not get your location"))
            }
        }
        handler.postDelayed(finish, 20_000)
        for (p in providers) {
            runCatching {
                LocationManagerCompat.getCurrentLocation(lm, p, cancel, ContextCompat.getMainExecutor(ctx)) { l: Location? ->
                    if (App.locating) {
                        use(l)
                        waiting--
                        if (waiting <= 0 || (l != null && l.accuracy < 200)) {
                            handler.removeCallbacks(finish)
                            finish.run()
                        }
                    }
                }
            }.onFailure {
                waiting--
                if (waiting <= 0) { handler.removeCallbacks(finish); finish.run() }
            }
        }
    }

    fun call(ctx: Context, v: Vet) = open(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:${v.phone}")))

    fun navigate(ctx: Context, v: Vet) = open(
        ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${v.pos.lat},${v.pos.lon}"))
    )

    fun web(ctx: Context, url: String) = open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    fun report(ctx: Context, v: Vet?) {
        val c = v?.pos ?: App.center ?: Pos(48.7, 19.5)
        if (CONTACT_EMAIL.isEmpty()) {
            web(ctx, "https://www.openstreetmap.org/note/new#map=${if (v != null) 18 else 14}/${c.lat}/${c.lon}")
            return
        }
        val subject = if (v != null) "Zverolekár: oprava – ${v.name} (${v.id})" else "Zverolekár: chýbajúca ambulancia"
        val body = if (v != null) "${v.name}\n${v.address}\n\nČo je nesprávne:\n" else "Názov:\nAdresa:\nTelefón:\nOrdinačné hodiny:\n"
        open(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$CONTACT_EMAIL?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")))
    }

    fun locationDenied(ctx: Context) = toast(
        ctx, tr("Poloha je zakázaná. Povolíš ju v nastaveniach telefónu pri aplikácii Zverolekár.", "Location is blocked. Allow it for Zverolekár in phone settings.")
    )

    fun openSettings(ctx: Context) = open(
        ctx, Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
    )

    fun openLocationSettings(ctx: Context) = open(ctx, Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))

    private fun open(ctx: Context, i: Intent) {
        try {
            ctx.startActivity(i)
        } catch (e: ActivityNotFoundException) {
            toast(ctx, tr("V telefóne chýba aplikácia na túto akciu", "No app can open this"))
        }
    }

    private fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
}
