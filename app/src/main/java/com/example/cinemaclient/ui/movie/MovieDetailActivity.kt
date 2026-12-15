package com.example.cinemaclient.ui.movie

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.cinemaclient.data.model.MovieDto
import com.example.cinemaclient.data.model.SessionDto
import com.example.cinemaclient.ui.booking.SeatSelectionActivity
import com.example.cinemaclient.ui.theme.CinemaClientTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MovieDetailActivity : ComponentActivity() {

    companion object {
        const val EXTRA_MOVIE_ID = "extra_movie_id"
    }

    private val viewModel: MovieDetailViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val movieId = intent.getLongExtra(EXTRA_MOVIE_ID, -1L)
        if (movieId == -1L) {
            finish()
            return
        }

        viewModel.loadMovieDetails(movieId)

        setContent {
            CinemaClientTheme {
                MovieDetailScreen(
                    viewModel = viewModel,
                    onBackClick = { finish() },
                    onSessionClick = { session ->
                        val intent = Intent(this, SeatSelectionActivity::class.java).apply {
                            putExtra(SeatSelectionActivity.EXTRA_SESSION_ID, session.id)
                        }
                        startActivity(intent)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MovieDetailScreen(
    viewModel: MovieDetailViewModel,
    onBackClick: () -> Unit,
    onSessionClick: (SessionDto) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showTrailerPlayer by remember { mutableStateOf(false) }

    val successState = uiState as? MovieDetailUiState.Success
    LaunchedEffect(successState?.ratingMessage) {
        successState?.ratingMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearRatingMessage()
        }
    }

    val titleText = successState?.movie?.title ?: "О фильме"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titleText, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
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
                is MovieDetailUiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                is MovieDetailUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(state.message, color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = onBackClick) {
                            Text("Назад")
                        }
                    }
                }

                is MovieDetailUiState.Success -> {
                    val formats = listOf("2D", "3D", "IMAX")

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item {
                            MovieHeaderSection(movie = state.movie)
                        }

                        item {
                            MovieRatingSection(
                                averageRating = state.movie.averageRating,
                                ratingCount = state.movie.ratingCount ?: 0L,
                                userScore = state.userScore,
                                onRate = { score -> viewModel.rateMovie(score) }
                            )
                        }

                        if (!state.movie.trailerUrl.isNullOrBlank()) {
                            item {
                                OutlinedButton(
                                    onClick = { showTrailerPlayer = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Смотреть трейлер")
                                }
                            }
                        }

                        if (!state.movie.description.isNullOrBlank()) {
                            item {
                                Column {
                                    Text(
                                        text = "Описание",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = state.movie.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        item {
                            Column {
                                Text(
                                    text = "Расписание сеансов",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(viewModel.dateOptions) { option ->
                                        FilterChip(
                                            selected = state.selectedDate == option.apiDate,
                                            onClick = { viewModel.onDateSelected(option.apiDate) },
                                            label = { Text(option.label) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item {
                                        FilterChip(
                                            selected = state.selectedFormat == null,
                                            onClick = { viewModel.onFormatSelected(null) },
                                            label = { Text("Все форматы") }
                                        )
                                    }
                                    items(formats) { fmt ->
                                        FilterChip(
                                            selected = state.selectedFormat == fmt,
                                            onClick = { viewModel.onFormatSelected(fmt) },
                                            label = { Text(fmt) }
                                        )
                                    }
                                }
                            }
                        }

                        if (state.isSessionsLoading) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        } else if (state.filteredSessions.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                ) {
                                    Text(
                                        text = "На выбранную дату или формат сеансы не найдены",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        } else {
                            items(state.filteredSessions, key = { it.id }) { session ->
                                SessionItemCard(
                                    session = session,
                                    onClick = { onSessionClick(session) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTrailerPlayer && successState?.movie?.trailerUrl != null) {
        TrailerPlayerDialog(
            title = successState.movie.title,
            trailerUrl = successState.movie.trailerUrl,
            onDismiss = { showTrailerPlayer = false }
        )
    }
}

@Composable
private fun MovieRatingSection(
    averageRating: Double?,
    ratingCount: Long,
    userScore: Int?,
    onRate: (Int) -> Unit
) {
    val activeStars = userScore ?: averageRating?.let { kotlin.math.round(it).toInt() } ?: 0

    Column {
        Text(
            text = "Оценка фильма",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (star in 1..5) {
                Icon(
                    imageVector = if (star <= activeStars) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Оценка $star",
                    tint = if (star <= activeStars) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(30.dp)
                        .clickable { onRate(star) }
                        .padding(end = 2.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (ratingCount == 0L || averageRating == null) {
                Text(
                    text = "Будьте первым, кто поставит оценку",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = String.format(java.util.Locale.US, "%.1f (%d)", averageRating, ratingCount),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TrailerPlayerDialog(
    title: String,
    trailerUrl: String,
    onDismiss: () -> Unit
) {
    val embedHtml = remember(trailerUrl) { buildTrailerHtml(trailerUrl) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.Black
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) {
                        Text("Закрыть", color = Color.White)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                ) {
                    var webViewRef by remember { mutableStateOf<WebView?>(null) }
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                webChromeClient = WebChromeClient()
                                webViewClient = WebViewClient()
                                loadDataWithBaseURL("https://www.youtube.com", embedHtml, "text/html", "UTF-8", null)
                                webViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    DisposableEffect(Unit) {
                        onDispose {
                            webViewRef?.destroy()
                        }
                    }
                }
            }
        }
    }
}

private fun buildTrailerHtml(url: String): String {
    val ytId = extractYouTubeId(url)
    return if (ytId != null) {
        """
        <html><body style="margin:0;padding:0;background:#000;">
        <iframe width="100%" height="100%" src="https://www.youtube.com/embed/$ytId?autoplay=1&playsinline=1"
        frameborder="0" allow="autoplay; encrypted-media; fullscreen" allowfullscreen></iframe>
        </body></html>
        """.trimIndent()
    } else if (url.endsWith(".mp4", true) || url.endsWith(".webm", true)) {
        """
        <html><body style="margin:0;padding:0;background:#000;display:flex;align-items:center;justify-content:center;height:100vh;">
        <video width="100%" height="100%" controls autoplay playsinline src="$url"></video>
        </body></html>
        """.trimIndent()
    } else {
        """
        <html><body style="margin:0;padding:0;background:#000;">
        <iframe width="100%" height="100%" src="$url" frameborder="0" allowfullscreen></iframe>
        </body></html>
        """.trimIndent()
    }
}

private fun extractYouTubeId(url: String): String? {
    return try {
        val uri = Uri.parse(url)
        when {
            uri.host?.contains("youtu.be") == true -> uri.lastPathSegment
            uri.path?.contains("/shorts/") == true -> uri.lastPathSegment
            uri.path?.contains("/embed/") == true -> uri.lastPathSegment
            else -> uri.getQueryParameter("v")
        }
    } catch (e: Exception) {
        null
    }
}

@Composable
private fun MovieHeaderSection(movie: MovieDto) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(width = 120.dp, height = 175.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!movie.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = movie.posterUrl,
                    contentDescription = movie.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val hasRating = movie.averageRating != null && movie.averageRating > 0
            Surface(
                color = if (hasRating) Color(0xFF2E7D32) else Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            ) {
                Text(
                    text = if (hasRating) String.format(java.util.Locale.US, "%.1f", movie.averageRating) else "★ —",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            if (!movie.ageRating.isNullOrBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = movie.ageRating,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = movie.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!movie.ageRating.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = movie.ageRating,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "${movie.duration} мин",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!movie.genres.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = movie.genres.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (!movie.releaseDate.isNullOrBlank() || !movie.endDate.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Прокат: ${movie.releaseDate ?: "?"} — ${movie.endDate ?: "?"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionItemCard(session: SessionDto, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = formatSessionTime(session.startTime),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                val placeLabel = if (!session.cinemaName.isNullOrBlank()) {
                    "${session.cinemaName} • ${session.hallName}"
                } else {
                    session.hallName
                }
                Text(
                    text = "${formatSessionDate(session.startTime)} • $placeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = session.format,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = "${session.price.toInt()} ₽",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

private fun formatSessionTime(isoDateTime: String): String {
    return if (isoDateTime.length >= 16 && isoDateTime.contains('T')) {
        isoDateTime.substring(11, 16)
    } else {
        isoDateTime
    }
}

private fun formatSessionDate(isoDateTime: String): String {
    return if (isoDateTime.length >= 10) {
        val parts = isoDateTime.substring(0, 10).split("-")
        if (parts.size == 3) "${parts[2]}.${parts[1]}" else isoDateTime.substring(0, 10)
    } else {
        ""
    }
}
