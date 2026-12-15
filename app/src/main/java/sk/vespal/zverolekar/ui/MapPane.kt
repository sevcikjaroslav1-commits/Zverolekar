package sk.vespal.zverolekar.ui

import android.content.Context
import android.graphics.Bitmap
import android.view.Gravity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import sk.vespal.zverolekar.Pos
import sk.vespal.zverolekar.R
import sk.vespal.zverolekar.Vet
import sk.vespal.zverolekar.ring
import sk.vespal.zverolekar.tr
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

private const val STYLE = "https://tiles.openfreemap.org/styles/liberty"
private const val RING = "zvl-ring"
private const val ME = "zvl-me"
private val SLOVAKIA: LatLngBounds =
    LatLngBounds.Builder().include(LatLng(47.73, 16.83)).include(LatLng(49.62, 22.57)).build()

/** Mapa so špendlíkmi, okruhom a mojou polohou. */
@Composable
fun MapPane(vets: List<Vet>, center: Pos?, radius: Int, gps: Boolean, onVet: (Vet) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val click by rememberUpdatedState(onVet)
    val shown by rememberUpdatedState(vets)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }

    val view = remember {
        // textureMode: mapa sa kreslí spolu so špendlíkmi, pri posúvaní sa nerozchádzajú
        MapView(ctx, MapLibreMapOptions.createFromAttributes(ctx).textureMode(true)).also { v ->
            v.onCreate(null)
            v.addOnDidFailLoadingMapListener { failed = true }
            v.addOnDidFinishLoadingStyleListener { failed = false }
            v.getMapAsync { m ->
                val d = ctx.resources.displayMetrics.density
                m.uiSettings.apply {
                    isRotateGesturesEnabled = false
                    isTiltGesturesEnabled = false
                    isCompassEnabled = false
                    isLogoEnabled = false
                    attributionGravity = Gravity.BOTTOM or Gravity.END
                    setAttributionMargins(0, 0, (6 * d).toInt(), (4 * d).toInt())
                }
                m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(48.7, 19.6), 6.0))
                m.addOnMapClickListener { at ->
                    val p = m.projection.toScreenLocation(at)
                    val w = Screen.of(m, d)
                    // prst mieri na hlavičku špendlíka, tá je kúsok nad miestom
                    val vet = w?.let { scr ->
                        shown.map { v -> scr.at(v.pos).let { o -> v to hypot(o.x - p.x, o.y - 18 * d * scr.size - p.y) } }
                            .filter { it.second < 26 * d }.minByOrNull { it.second }?.first
                    }
                    if (vet != null) click(vet)
                    vet != null
                }
                m.setStyle(Style.Builder().fromUri(STYLE)) { s ->
                    prepare(s)
                    style = s
                }
                m.addOnCameraMoveListener { tick++ }
                m.addOnCameraIdleListener { tick++ }
                map = m
            }
        }
    }

    DisposableEffect(owner) {
        var started = false
        var resumed = false
        fun start() { if (!started) { started = true; view.onStart() } }
        fun resume() { if (!resumed) { resumed = true; view.onResume() } }
        fun pause() { if (resumed) { resumed = false; view.onPause() } }
        fun stop() { if (started) { started = false; view.onStop() } }
        val o = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> start()
                Lifecycle.Event.ON_RESUME -> resume()
                Lifecycle.Event.ON_PAUSE -> pause()
                Lifecycle.Event.ON_STOP -> stop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(o)
        onDispose {
            owner.lifecycle.removeObserver(o)
            pause()
            stop()
            view.onDestroy()
        }
    }

    LaunchedEffect(style, center, radius, gps) {
        val s = style ?: return@LaunchedEffect
        val circle = if (center != null && radius > 0) {
            listOf(Feature.fromGeometry(Polygon.fromLngLats(listOf(ring(center, radius.toDouble()).map { Point.fromLngLat(it.lon, it.lat) }))))
        } else emptyList()
        s.getSourceAs<GeoJsonSource>(RING)?.setGeoJson(FeatureCollection.fromFeatures(circle))
        val me = if (center != null) listOf(Feature.fromGeometry(Point.fromLngLat(center.lon, center.lat))) else emptyList()
        s.getSourceAs<GeoJsonSource>(ME)?.setGeoJson(FeatureCollection.fromFeatures(me))
    }

    LaunchedEffect(map, center, radius) {
        val m = map ?: return@LaunchedEffect
        val d = ctx.resources.displayMetrics.density
        fun px(dp: Int) = (dp * d).toInt()
        val b = if (center != null && radius > 0) {
            LatLngBounds.Builder().apply { ring(center, radius.toDouble()).forEach { include(LatLng(it.lat, it.lon)) } }.build()
        } else SLOVAKIA
        // Počkaj, kým má mapa rozmery, inak by sa záber vypočítal zle.
        view.post {
            if (view.width > 0 && view.height > 0) {
                m.easeCamera(CameraUpdateFactory.newLatLngBounds(b, px(8), px(34), px(8), px(34)), 600)
            }
        }
    }

    Box(modifier) {
        AndroidView({ view }, Modifier.matchParentSize())
        // Špendlíky kreslí aplikácia sama. Dve najbližšie ambulancie majú väčší so psíkom.
        val pins = remember { listOf(R.drawable.pin_labka, R.drawable.pin_labka_pohot, R.drawable.pin_pes, R.drawable.pin_pes_pohot).map { bitmap(ctx, it).asImageBitmap() } }
        val order = remember(vets, center) {
            val near = if (center != null) vets.take(2).toSet() else emptySet()
            vets.sortedWith(compareBy({ it in near }, { -it.pos.lat })).map { it to ((if (it in near) 2 else 0) + if (it.emergency) 1 else 0) }
        }
        Canvas(Modifier.matchParentSize().clipToBounds()) {
            @Suppress("UNUSED_EXPRESSION") tick
            val scr = map?.let { Screen.of(it, density) } ?: return@Canvas
            for ((v, kind) in order) {
                val o = scr.at(v.pos)
                val img = pins[kind]
                val w = img.width * scr.size
                val h = img.height * scr.size
                if (o.x < -w || o.y < 0 || o.x > size.width + w || o.y > size.height + h) continue
                drawImage(
                    img, dstOffset = IntOffset((o.x - w / 2).roundToInt(), (o.y - h).roundToInt()),
                    dstSize = IntSize(w.roundToInt(), h.roundToInt()), filterQuality = FilterQuality.Medium
                )
            }
        }
        if (failed && style == null) {
            Text(
                tr("Mapa potrebuje internet.\nZoznam nižšie funguje aj bez neho.", "The map needs internet.\nThe list below works offline."),
                color = C.Text, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(C.Surface, RoundedCornerShape(12.dp))
                    .padding(14.dp)
            )
        }
    }
}

/** Prepočet zemepisnej polohy na bod obrazovky (mapa sa neotáča ani nenakláňa). */
private class Screen(private val ox: Float, private val oy: Float, private val mx: Double, private val my: Double, private val k: Double, val size: Float) {
    fun at(p: Pos) = Offset((ox + (x(p.lon) - mx) * k).toFloat(), (oy + (y(p.lat) - my) * k).toFloat())

    companion object {
        private fun x(lon: Double) = lon / 360 + 0.5
        private fun y(lat: Double) = 0.5 - ln(tan(PI / 4 + lat * PI / 360)) / (2 * PI)

        fun of(m: MapLibreMap, density: Float): Screen? {
            val c = m.cameraPosition
            val t = c.target ?: return null
            val o = m.projection.toScreenLocation(t)
            val size = ((c.zoom - 6) / 4 * 0.5 + 0.5).coerceIn(0.5, 1.0).toFloat()
            return Screen(o.x, o.y, x(t.longitude), y(t.latitude), 512.0 * 2.0.pow(c.zoom) * density, size)
        }
    }
}

private fun prepare(s: Style) {
    s.addSource(GeoJsonSource(RING))
    s.addSource(GeoJsonSource(ME))
    s.addLayer(FillLayer(RING, RING).withProperties(PropertyFactory.fillColor("#2b78e0"), PropertyFactory.fillOpacity(0.06f)))
    s.addLayer(
        LineLayer("$RING-line", RING).withProperties(
            PropertyFactory.lineColor("#2b78e0"), PropertyFactory.lineOpacity(0.5f), PropertyFactory.lineWidth(1.5f)
        )
    )
    s.addLayer(
        CircleLayer("$ME-halo", ME).withProperties(
            PropertyFactory.circleColor("#2b7de9"), PropertyFactory.circleOpacity(0.25f), PropertyFactory.circleRadius(17f)
        )
    )
    s.addLayer(
        CircleLayer(ME, ME).withProperties(
            PropertyFactory.circleColor("#2b7de9"), PropertyFactory.circleRadius(7f),
            PropertyFactory.circleStrokeColor("#ffffff"), PropertyFactory.circleStrokeWidth(2f)
        )
    )
}

private fun bitmap(ctx: Context, id: Int): Bitmap {
    val d = ContextCompat.getDrawable(ctx, id)!!
    val b = Bitmap.createBitmap(d.intrinsicWidth, d.intrinsicHeight, Bitmap.Config.ARGB_8888)
    d.setBounds(0, 0, b.width, b.height)
    d.draw(android.graphics.Canvas(b))
    return b
}
