package com.example.cinemaclient.ui.map

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.cinemaclient.data.model.CinemaDto
import com.example.cinemaclient.ui.theme.CinemaClientTheme
import com.google.gson.Gson
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class CinemasMapActivity : ComponentActivity() {

    private val viewModel: CinemasMapViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            CinemaClientTheme {
                CinemasMapScreen(
                    viewModel = viewModel,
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
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var focusedCinema by remember { mutableStateOf<CinemaDto?>(null) }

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
                        Column(modifier = Modifier.fillMaxSize()) {
                            CinemasLeafletMap(
                                cinemas = state.cinemas,
                                focusedCinema = focusedCinema,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1.1f)
                            )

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
                                            .clickable { focusedCinema = cinema },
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun CinemasLeafletMap(
    cinemas: List<CinemaDto>,
    focusedCinema: CinemaDto?,
    modifier: Modifier = Modifier
) {
    val cinemasJson = remember(cinemas) { Gson().toJson(cinemas) }
    val html = remember(cinemasJson) {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
          <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
          <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
          <style>html, body, #map { height: 100%; margin: 0; padding: 0; }</style>
        </head>
        <body>
          <div id="map"></div>
          <script>
            const cinemas = $cinemasJson;
            const first = cinemas[0] || { latitude: 55.751244, longitude: 37.618423 };
            const map = L.map('map').setView([first.latitude, first.longitude], 13);
            L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
              attribution: '&copy; OpenStreetMap'
            }).addTo(map);
            const markers = [];
            cinemas.forEach(c => {
              const m = L.marker([c.latitude, c.longitude]).addTo(map)
                .bindPopup('<b>' + c.name + '</b><br/>' + c.address);
              markers.push(m);
            });
            if (markers.length > 1) {
              const group = new L.featureGroup(markers);
              map.fitBounds(group.getBounds().pad(0.2));
            }
            window.focusCinema = function(lat, lon) {
              map.setView([lat, lon], 16);
            };
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(focusedCinema) {
        focusedCinema?.let { c ->
            webViewRef?.evaluateJavascript("window.focusCinema(${c.latitude}, ${c.longitude});", null)
        }
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                webViewClient = WebViewClient()
                loadDataWithBaseURL("https://unpkg.com", html, "text/html", "UTF-8", null)
                webViewRef = this
            }
        },
        modifier = modifier
    )
}

private fun openInYandexMaps(context: android.content.Context, lat: Double, lon: Double) {
    val yandexAppUri = Uri.parse("yandexmaps://maps.yandex.ru/?pt=$lon,$lat&z=16&l=map")
    val appIntent = Intent(Intent.ACTION_VIEW, yandexAppUri)
    try {
        context.startActivity(appIntent)
    } catch (e: Exception) {
        val webUri = Uri.parse("https://yandex.ru/maps/?pt=$lon,$lat&z=16&l=map")
        context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
    }
}
