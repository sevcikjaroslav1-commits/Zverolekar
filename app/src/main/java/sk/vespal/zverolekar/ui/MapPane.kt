package sk.vespal.zverolekar.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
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
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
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

private const val STYLE = "https://tiles.openfreemap.org/styles/liberty"
private const val VETS = "zvl-vets"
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
    var failed by remember { mutableStateOf(false) }

    val view = remember {
        MapView(ctx).also { v ->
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
                    val r = 14 * d
                    val hit = m.queryRenderedFeatures(RectF(p.x - r, p.y - r, p.x + r, p.y + r), VETS).firstOrNull()
                    val vet = hit?.getStringProperty("id")?.let { id -> shown.firstOrNull { it.id == id } }
                    if (vet != null) click(vet)
                    vet != null
                }
                m.setStyle(Style.Builder().fromUri(STYLE)) { s ->
                    prepare(ctx, s)
                    style = s
                }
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

    // Špendlíky: dve najbližšie ambulancie majú väčší so psíkom.
    LaunchedEffect(style, vets, center, radius) {
        val s = style ?: return@LaunchedEffect
        val near = if (center != null) vets.take(2).map { it.id } else emptyList()
        val f = vets.map { v ->
            Feature.fromGeometry(Point.fromLngLat(v.pos.lon, v.pos.lat)).apply {
                addStringProperty("id", v.id)
                addStringProperty("icon", (if (v.id in near) "pes" else "labka") + if (v.emergency) "-pohot" else "")
                addNumberProperty("order", (if (v.id in near) 1000.0 else 0.0) - v.pos.lat)
            }
        }
        s.getSourceAs<GeoJsonSource>(VETS)?.setGeoJson(FeatureCollection.fromFeatures(f))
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

private fun prepare(ctx: Context, s: Style) {
    s.addImage("labka", bitmap(ctx, R.drawable.pin_labka))
    s.addImage("labka-pohot", bitmap(ctx, R.drawable.pin_labka_pohot))
    s.addImage("pes", bitmap(ctx, R.drawable.pin_pes))
    s.addImage("pes-pohot", bitmap(ctx, R.drawable.pin_pes_pohot))
    s.addSource(GeoJsonSource(RING))
    s.addSource(GeoJsonSource(ME))
    s.addSource(GeoJsonSource(VETS))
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
    s.addLayer(
        SymbolLayer(VETS, VETS).withProperties(
            PropertyFactory.iconImage(Expression.get("icon")),
            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.symbolSortKey(Expression.get("order")),
            PropertyFactory.iconSize(
                Expression.interpolate(
                    Expression.linear(), Expression.zoom(),
                    Expression.stop(6, 0.5f), Expression.stop(8, 0.75f), Expression.stop(10, 1f)
                )
            )
        )
    )
}

private fun bitmap(ctx: Context, id: Int): Bitmap {
    val d = ContextCompat.getDrawable(ctx, id)!!
    val b = Bitmap.createBitmap(d.intrinsicWidth, d.intrinsicHeight, Bitmap.Config.ARGB_8888)
    d.setBounds(0, 0, b.width, b.height)
    d.draw(Canvas(b))
    return b
}
