package com.example.cinemaclient.ui.movie

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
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
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.cinemaclient.data.model.CinemaDto
import com.example.cinemaclient.data.model.MovieDto
import com.example.cinemaclient.data.model.SessionDto
import com.example.cinemaclient.ui.booking.SeatSelectionActivity
import com.example.cinemaclient.ui.map.CinemasMapActivity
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
                Box(Modifier.fillMaxSize()) {
                    MovieDetailScreen(
                        viewModel = viewModel,
                        onBackClick = { finish() },
                        onSessionClick = { session ->
                            val intent = Intent(this@MovieDetailActivity, SeatSelectionActivity::class.java).apply {
                                putExtra(SeatSelectionActivity.EXTRA_SESSION_ID, session.id)
                            }
                            startActivity(intent)
                        }
                    )
                }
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
    var showTrailerPlayer by rememberSaveable { mutableStateOf(false) }

    val successState = uiState as? MovieDetailUiState.Success
    val trailerUrl = successState?.movie?.trailerUrl
    val isTrailerVisible = showTrailerPlayer && !trailerUrl.isNullOrBlank()
    LaunchedEffect(successState?.ratingMessage) {
        successState?.ratingMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearRatingMessage()
        }
    }

    val titleText = successState?.movie?.title ?: "О фильме"

    Scaffold(
        modifier = if (isTrailerVisible) Modifier.clearAndSetSemantics {} else Modifier,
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
                                Spacer(modifier = Modifier.height(10.dp))

                                ScheduleDateStripCard(
                                    dateOptions = viewModel.dateOptions,
                                    selectedDate = state.selectedDate,
                                    onDateSelected = { viewModel.onDateSelected(it) }
                                )

                                Spacer(modifier = Modifier.height(10.dp))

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
                            val singleCinemaFallback = state.cinemas.singleOrNull()
                            val groupedByCinema = state.filteredSessions
                                .sortedBy { it.startTime }
                                .groupBy {
                                    it.cinemaName?.takeIf { name -> name.isNotBlank() }
                                        ?: singleCinemaFallback?.name
                                        ?: "Кинотеатр"
                                }
                                .entries
                                .toList()

                            items(groupedByCinema, key = { it.key }) { (cinemaName, cinemaSessions) ->
                                val matchedCinema = state.cinemas.firstOrNull {
                                    it.name.equals(cinemaName, ignoreCase = true)
                                } ?: singleCinemaFallback
                                CinemaSessionsSection(
                                    cinemaName = cinemaName,
                                    cinema = matchedCinema,
                                    sessions = cinemaSessions,
                                    showDateOnCard = state.selectedDate == null,
                                    onMarkerClick = { cinema ->
                                        val mapIntent = Intent(context, CinemasMapActivity::class.java).apply {
                                            if (cinema != null) {
                                                putExtra(CinemasMapActivity.EXTRA_CINEMA_ID, cinema.id)
                                                putExtra(CinemasMapActivity.EXTRA_CINEMA_NAME, cinema.name)
                                            } else {
                                                putExtra(CinemasMapActivity.EXTRA_CINEMA_NAME, cinemaName)
                                            }
                                        }
                                        context.startActivity(mapIntent)
                                    },
                                    onSessionClick = onSessionClick
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isTrailerVisible) {
        key(trailerUrl) {
            TrailerPlayer(
                title = successState.movie.title,
                trailerUrl = trailerUrl,
                onDismiss = { showTrailerPlayer = false }
            )
        }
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
private fun TrailerPlayer(
    title: String,
    trailerUrl: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var isLoading by remember { mutableStateOf(true) }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    fun clearCustomView() {
        customFullscreenView = null
        customViewCallback = null
    }

    fun exitCustomFullscreen() {
        val callback = customViewCallback
        clearCustomView()
        callback?.onCustomViewHidden()
    }

    val inFullscreen = isFullscreen || customFullscreenView != null
    val fillsWindow = inFullscreen ||
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    DisposableEffect(activity, inFullscreen) {
        if (activity == null || !inFullscreen) {
            onDispose {}
        } else {
            val previousOrientation = activity.requestedOrientation
            val insets = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            val previousBehavior = insets.systemBarsBehavior
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                insets.show(WindowInsetsCompat.Type.systemBars())
                insets.systemBarsBehavior = previousBehavior
                activity.requestedOrientation = previousOrientation
            }
        }
    }

    BackHandler {
        when {
            customFullscreenView != null -> exitCustomFullscreen()
            isFullscreen -> isFullscreen = false
            else -> onDismiss()
        }
    }

    // Keep the same WebView in the activity window while Android resizes it.
    Box(
        modifier = Modifier.fillMaxSize().semantics { paneTitle = title },
        contentAlignment = Alignment.Center
    ) {
        if (!fillsWindow) {
            Spacer(
                Modifier.matchParentSize()
                    .background(Color.Black.copy(alpha = 0.60f))
                    .clickable(interactionSource = null, indication = null, onClick = onDismiss)
            )
        }
        Surface(
            modifier = if (fillsWindow) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            },
            shape = RoundedCornerShape(if (fillsWindow) 0.dp else 16.dp),
            color = Color.Black
        ) {
            Box(modifier = if (fillsWindow) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
                Column(modifier = if (fillsWindow) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
                    if (!fillsWindow) {
                        Text(
                            text = title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }

                    Box(
                        modifier = if (fillsWindow) {
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    val cookieManager = CookieManager.getInstance()
                                    cookieManager.setAcceptCookie(true)
                                    cookieManager.setAcceptThirdPartyCookies(this, true)

                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.loadsImagesAutomatically = true
                                    settings.useWideViewPort = true
                                    settings.loadWithOverviewMode = true
                                    settings.mediaPlaybackRequiresUserGesture = false
                                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                    settings.userAgentString =
                                        "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

                                    webChromeClient = object : WebChromeClient() {
                                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                            if (view == null || customFullscreenView != null) {
                                                callback?.onCustomViewHidden()
                                                return
                                            }
                                            customFullscreenView = view
                                            customViewCallback = callback
                                        }

                                        override fun onHideCustomView() {
                                            clearCustomView()
                                        }
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageCommitVisible(view: WebView?, url: String?) {
                                            isLoading = false
                                        }
                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            isLoading = false
                                        }
                                    }
                                    if (trailerUrl.endsWith(".mp4", true) || trailerUrl.endsWith(".webm", true)) {
                                        val html = """
                                            <html><body style="margin:0;padding:0;background:#000;display:flex;align-items:center;justify-content:center;height:100vh;">
                                            <video width="100%" height="100%" controls autoplay playsinline src="$trailerUrl"></video>
                                            </body></html>
                                        """.trimIndent()
                                        loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                                    } else {
                                        val embedUrl = resolveEmbedUrl(trailerUrl)
                                        val html = """
                                            <!DOCTYPE html>
                                            <html>
                                            <head><meta name="viewport" content="width=device-width, initial-scale=1.0"></head>
                                            <body style="margin:0;padding:0;background:#000;overflow:hidden;">
                                            <iframe src="$embedUrl" width="100%" height="100%" style="position:fixed;top:0;left:0;width:100%;height:100%;border:0;" allow="autoplay; encrypted-media; fullscreen; picture-in-picture; screen-wake-lock;" frameborder="0" allowfullscreen></iframe>
                                            </body>
                                            </html>
                                        """.trimIndent()
                                        val baseOrigin = try {
                                            val u = Uri.parse(embedUrl)
                                            "${u.scheme}://${u.host}"
                                        } catch (_: Exception) {
                                            "https://vk.com"
                                        }
                                        loadDataWithBaseURL(baseOrigin, html, "text/html", "UTF-8", null)
                                    }
                                }
                            },
                            onRelease = { webView ->
                                exitCustomFullscreen()
                                webView.stopLoading()
                                webView.destroy()
                            },
                            update = {},
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White)
                        }
                    }

                    // Кнопки управления снизу
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = {
                            try {
                                val openUrl = extractIframeSrc(trailerUrl) ?: trailerUrl
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(openUrl)))
                            } catch (_: Exception) {
                                Toast.makeText(context, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Text("Открыть в браузере", color = MaterialTheme.colorScheme.primary)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { isFullscreen = !isFullscreen }) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    contentDescription = if (isFullscreen) "Свернуть" else "На весь экран",
                                    tint = Color.White
                                )
                            }
                            TextButton(onClick = onDismiss) {
                                Text("Закрыть", color = Color.White)
                            }
                        }
                    }
                }

                // Нативный полноэкранный оверлей из HTML5-плеера (onShowCustomView)
                customFullscreenView?.let { fsView ->
                    AndroidView(
                        factory = { FrameLayout(it) },
                        update = { container ->
                            if (fsView.parent !== container) {
                                container.removeAllViews()
                                (fsView.parent as? android.view.ViewGroup)?.removeView(fsView)
                                container.addView(
                                    fsView,
                                    FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                        FrameLayout.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }
                        },
                        onRelease = { it.removeAllViews() },
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .windowInsetsPadding(WindowInsets.displayCutout)
                    )
                }
            }
        }
    }
}

private fun extractIframeSrc(raw: String): String? {
    if (!raw.contains("<iframe", ignoreCase = true)) return null
    val srcRegex = Regex("""src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    return srcRegex.find(raw)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")
}

private fun resolveEmbedUrl(rawInput: String): String {
    // Если вставлен готовый HTML <iframe> (например, из VK «Экспортировать») — извлекаем src как есть (со всеми hash-параметрами)
    extractIframeSrc(rawInput)?.let { return it }

    val rawUrl = rawInput.trim()

    // VK Видео: https://vkvideo.ru/video-73702592_456239608 или https://vk.com/... или https://vk.ru/...
    val vkRegex = Regex("""(?:vk\.com|vk\.ru|vkvideo\.ru)/video(-?\d+)_(\d+)""")
    vkRegex.find(rawUrl)?.let { match ->
        val (oid, id) = match.destructured
        return "https://vk.com/video_ext.php?oid=$oid&id=$id&hd=2"
    }

    // RuTube: https://rutube.ru/video/<id>/
    val rutubeRegex = Regex("""rutube\.ru/video/([a-zA-Z0-9]+)""")
    rutubeRegex.find(rawUrl)?.let { match ->
        val (id) = match.destructured
        return "https://rutube.ru/play/embed/$id"
    }

    // YouTube
    val ytRegex = Regex("""(?:youtube\.com/watch\?v=|youtu\.be/|youtube\.com/shorts/)([a-zA-Z0-9_-]+)""")
    ytRegex.find(rawUrl)?.let { match ->
        val (id) = match.destructured
        return "https://www.youtube.com/embed/$id?autoplay=1&playsinline=1"
    }

    return rawUrl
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
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(movie.posterUrl)
                        .size(600, 900)
                        .crossfade(true)
                        .build(),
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

private val ScheduleCyan = Color(0xFF06D6E8)

@Composable
private fun ScheduleDateStripCard(
    dateOptions: List<DateOption>,
    selectedDate: String?,
    onDateSelected: (String?) -> Unit
) {
    val activeMonth = dateOptions
        .firstOrNull { it.apiDate == selectedDate }?.monthName
        ?: dateOptions.firstOrNull()?.monthName
        ?: ""

    Surface(
        color = Color(0xFF09090B),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = activeMonth,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                val isAllDays = selectedDate == null
                Surface(
                    color = if (isAllDays) ScheduleCyan else Color(0xFF1C1C20),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onDateSelected(null) }
                ) {
                    Text(
                        text = "Все дни",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isAllDays) Color.Black else Color(0xFF9E9EA4),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(dateOptions, key = { it.apiDate }) { option ->
                    val isSelected = selectedDate == option.apiDate
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onDateSelected(option.apiDate) }
                    ) {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) ScheduleCyan else Color.Transparent)
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = option.dayOfWeek,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isSelected) Color.Black else Color(0xFF8E8E93)
                                )
                                Text(
                                    text = option.dayOfMonth,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.Black else Color(0xFFA0A0A6)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(5.dp))

                        Box(
                            modifier = Modifier
                                .width(26.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isSelected) ScheduleCyan else Color.Transparent)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemaSessionsSection(
    cinemaName: String,
    cinema: CinemaDto?,
    sessions: List<SessionDto>,
    showDateOnCard: Boolean,
    onMarkerClick: (CinemaDto?) -> Unit,
    onSessionClick: (SessionDto) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cinemaName,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (!cinema?.address.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = cinema!!.address,
                        fontSize = 13.sp,
                        color = Color(0xFF8E8E93),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(onClick = { onMarkerClick(cinema) }) {
                Icon(
                    imageVector = Icons.Outlined.LocationOn,
                    contentDescription = "Показать на карте",
                    tint = ScheduleCyan,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(sessions, key = { it.id }) { session ->
                SessionTileCard(
                    session = session,
                    showDateOnCard = showDateOnCard,
                    onClick = { onSessionClick(session) }
                )
            }
        }
    }
}

@Composable
private fun SessionTileCard(
    session: SessionDto,
    showDateOnCard: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = Color(0xFF151518),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .widthIn(min = 112.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = formatSessionTime(session.startTime),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = session.hallName,
                fontSize = 12.sp,
                color = Color(0xFF8E8E93),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showDateOnCard) {
                Text(
                    text = formatSessionDate(session.startTime),
                    fontSize = 11.sp,
                    color = Color(0xFF6E6E73)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "от ${session.price.toInt()} ₽",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFB5B5BC)
            )

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                color = Color(0xFF3A3A3E),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = session.format,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFD5D5DA),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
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
