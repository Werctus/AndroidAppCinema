package com.example.cinemaclient.ui.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.cinemaclient.data.model.CinemaDto
import com.example.cinemaclient.ui.theme.CinemaClientTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.MapTileProviderBase
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.infowindow.InfoWindow
import java.io.File

// Use the application User-Agent and a cache key separate from the old Mapnik responses.
private val openStreetMapTiles = XYTileSource(
    "OpenStreetMap", 0, 19, 256, ".png",
    arrayOf("https://tile.openstreetmap.org/"),
    "© OpenStreetMap contributors",
    TileSourcePolicy(
        2,
        TileSourcePolicy.FLAG_NO_BULK or TileSourcePolicy.FLAG_NO_PREVENTIVE or
            TileSourcePolicy.FLAG_USER_AGENT_MEANINGFUL
    )
)

@AndroidEntryPoint
class CinemasMapActivity : ComponentActivity() {

    companion object {
        const val EXTRA_CINEMA_ID = "extra_cinema_id"
        const val EXTRA_CINEMA_NAME = "extra_cinema_name"
    }

    private val viewModel: CinemasMapViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialCinemaId = intent.getLongExtra(EXTRA_CINEMA_ID, -1L).takeIf { it != -1L }
        val initialCinemaName = intent.getStringExtra(EXTRA_CINEMA_NAME)

        setContent {
            CinemaClientTheme {
                CinemasMapScreen(
                    viewModel = viewModel,
                    initialCinemaId = initialCinemaId,
                    initialCinemaName = initialCinemaName,
                    onBackClick = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinemasMapScreen(
    viewModel: CinemasMapViewModel,
    initialCinemaId: Long? = null,
    initialCinemaName: String? = null,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var selectedCinemaId by rememberSaveable { mutableStateOf<Long?>(null) }
    var mapAttempt by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Кинотеатры на карте", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.loadCinemas() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (val state = uiState) {
                is CinemasMapUiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                is CinemasMapUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(state.message, color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { viewModel.loadCinemas() }) {
                            Text("Повторить")
                        }
                    }
                }

                is CinemasMapUiState.Success -> {
                    if (state.cinemas.isEmpty()) {
                        Text(
                            text = "Кинотеатры пока не добавлены",
                            modifier = Modifier.align(Alignment.Center),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val focusedCinema = state.cinemas.firstOrNull { it.id == selectedCinemaId }
                            ?: state.cinemas.firstOrNull { it.id == initialCinemaId }
                            ?: state.cinemas.firstOrNull { it.name.equals(initialCinemaName, ignoreCase = true) }
                        Column(modifier = Modifier.fillMaxSize()) {
                            key(state.cinemas, mapAttempt) {
                                CinemasTileMap(
                                    cinemas = state.cinemas,
                                    focusedCinema = focusedCinema,
                                    onRetry = { mapAttempt++ },
                                    modifier = Modifier.fillMaxWidth().weight(1.1f)
                                )
                            }

                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(state.cinemas, key = { it.id }) { cinema ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedCinemaId = cinema.id },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = cinema.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Default.LocationOn,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp),
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = cinema.address,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            OutlinedButton(
                                                onClick = {
                                                    openInYandexMaps(context, cinema.latitude, cinema.longitude)
                                                }
                                            ) {
                                                Text("Яндекс.Карты")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemasTileMap(
    cinemas: List<CinemaDto>,
    focusedCinema: CinemaDto?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var mapView by remember { mutableStateOf<MapView?>(null) }
    val markers = remember { mutableMapOf<Long, Marker>() }
    var tilesLoaded by remember { mutableStateOf(false) }
    var tileLoadTimedOut by remember { mutableStateOf(false) }
    val tileHandler = remember {
        Handler(Looper.getMainLooper()) { message ->
            if (message.what == MapTileProviderBase.MAPTILE_SUCCESS_ID) tilesLoaded = true
            true
        }
    }

    LaunchedEffect(tilesLoaded) {
        if (!tilesLoaded) {
            delay(10_000)
            tileLoadTimedOut = true
        }
    }

    LaunchedEffect(mapView, focusedCinema) {
        val map = mapView ?: return@LaunchedEffect
        val cinema = focusedCinema ?: return@LaunchedEffect
        map.controller.setZoom(16.5)
        map.controller.animateTo(GeoPoint(cinema.latitude, cinema.longitude))
        InfoWindow.closeAllInfoWindowsOn(map)
        markers[cinema.id]?.showInfoWindow()
    }

    DisposableEffect(lifecycle, mapView) {
        val map = mapView
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> map?.onResume()
                Lifecycle.Event.ON_PAUSE -> map?.onPause()
                else -> Unit
            }
        }
        if (map != null) lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    Box(modifier = modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                Configuration.getInstance().apply {
                    load(ctx.applicationContext, ctx.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
                    // Override shared-storage paths persisted by older installs.
                    val mapDirectory = File(ctx.filesDir, "osmdroid")
                    osmdroidBasePath = mapDirectory
                    osmdroidTileCache = File(mapDirectory, "tiles").apply { mkdirs() }
                    val version = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
                    userAgentValue = "CinemaClient/${version ?: "1.0"} (${ctx.packageName})"
                }

                MapView(ctx).apply {
                    setDestroyMode(false)
                    setTileSource(openStreetMapTiles)
                    setMultiTouchControls(true)
                    val center = focusedCinema ?: cinemas.first()
                    controller.setZoom(if (focusedCinema == null) 13.5 else 16.5)
                    controller.setCenter(GeoPoint(center.latitude, center.longitude))
                    tileProvider.tileRequestCompleteHandlers.add(tileHandler)

                    cinemas.forEach { cinema ->
                        val marker = Marker(this).apply {
                            position = GeoPoint(cinema.latitude, cinema.longitude)
                            title = cinema.name
                            snippet = cinema.address
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        }
                        markers[cinema.id] = marker
                        overlays.add(marker)
                    }
                    overlays.add(CopyrightOverlay(ctx))
                    mapView = this
                }
            },
            onRelease = { map ->
                map.tileProvider.tileRequestCompleteHandlers.remove(tileHandler)
                tileHandler.removeCallbacksAndMessages(null)
                map.onPause()
                map.onDetach()
            },
            update = {},
            modifier = Modifier.fillMaxSize()
        )

        if (!tilesLoaded) {
            if (tileLoadTimedOut) {
                Surface(shape = RoundedCornerShape(12.dp), tonalElevation = 4.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Не удалось загрузить карту")
                        TextButton(onClick = onRetry) { Text("Повторить") }
                    }
                }
            } else {
                CircularProgressIndicator()
            }
        }
    }
}

private fun openInYandexMaps(context: Context, lat: Double, lon: Double) {
    val yandexAppUri = Uri.parse("yandexmaps://maps.yandex.ru/?pt=$lon,$lat&z=16&l=map")
    val appIntent = Intent(Intent.ACTION_VIEW, yandexAppUri)
    try {
        context.startActivity(appIntent)
    } catch (_: ActivityNotFoundException) {
        val webUri = Uri.parse("https://yandex.ru/maps/?pt=$lon,$lat&z=16&l=map")
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Не удалось открыть Яндекс Карты", Toast.LENGTH_SHORT).show()
        }
    }
}
