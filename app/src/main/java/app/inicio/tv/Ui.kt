package app.inicio.tv

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.util.Locale
import java.time.format.DateTimeFormatter

private val Glass = Color(0x24FFFFFF)
private val Dim = Color(0x99FFFFFF)
private val TileShape = RoundedCornerShape(14.dp)
private const val TILE_W = 208
private const val TILE_H = 117
private const val SIDE = 56

@OptIn(ExperimentalFoundationApi::class)
private val Glide = object : BringIntoViewSpec {
    @Deprecated("Kept for the foundation version in use")
    override val scrollAnimationSpec = spring<Float>(dampingRatio = 0.92f, stiffness = Spring.StiffnessMediumLow)

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val trailing = offset + size - containerSize
        return when {
            offset < 0f -> offset
            trailing > 0f -> trailing
            else -> 0f
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InicioTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides Glide, content = content)
    }
}

/** From one screen to the other: a fade with a slight zoom, as tvOS does. */
@Composable
fun ScreenTransition(screen: Screen, content: @Composable (Screen) -> Unit) {
    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            val into = targetState == Screen.AllApps
            (fadeIn(tween(260)) + scaleIn(tween(320), initialScale = if (into) 1.04f else 0.96f)) togetherWith
                (fadeOut(tween(180)) + scaleOut(tween(260), targetScale = if (into) 0.96f else 1.04f))
        },
        label = "screen",
    ) { content(it) }
}

/** What the top of the home screen says: the focused tile's name and a line below it. */
private data class Hero(val title: String, val subtitle: String, val tint: Color)

@Composable
fun HomeScreen(
    apps: List<TvApp>,
    favorites: List<String>,
    inputs: List<TvInput>,
    homeToken: Int,
    onOpen: (TvApp) -> Unit,
    onOpenInput: (TvInput) -> Unit,
    onAllApps: () -> Unit,
    onSettings: (String) -> Unit,
    onAppInfo: (TvApp) -> Unit,
    onFavoritesChange: (List<String>) -> Unit,
) {
    val byPackage = remember(apps) { apps.associateBy { it.packageName } }
    val shown = favorites.mapNotNull { byPackage[it] }
    var hero by remember { mutableStateOf(Hero("", "", Color(0xFF1C1C22))) }
    var moving by remember { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<TvApp?>(null) }
    var focusedKey by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    val rowState = rememberLazyListState()

    // On start and on every Home press, back to the first favourite
    LaunchedEffect(homeToken, shown.isNotEmpty()) {
        if (shown.isEmpty()) return@LaunchedEffect
        moving = null
        rowState.scrollToItem(0)
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }

    fun move(pkg: String, by: Int) {
        val order = shown.map { it.packageName }.toMutableList()
        val from = order.indexOf(pkg)
        val to = from + by
        if (from < 0 || to !in order.indices) return
        order.add(to, order.removeAt(from))
        // Favourites not installed right now keep their place at the end
        onFavoritesChange(order + favorites.filter { it !in order })
    }

    Backdrop(hero.tint) {
        Column(Modifier.fillMaxSize()) {
            TopBar(onSettings)
            Column(
                Modifier
                    .padding(start = SIDE.dp, end = SIDE.dp)
                    .height(112.dp),
                verticalArrangement = Arrangement.Bottom,
            ) {
                AnimatedContent(
                    targetState = hero.title,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) },
                    label = "hero",
                ) { title ->
                    Text(
                        title,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    if (moving != null) "Mueve con ◀ ▶ · OK para terminar" else hero.subtitle,
                    fontSize = 18.sp,
                    color = Dim,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            LazyRow(
                state = rowState,
                contentPadding = PaddingValues(start = SIDE.dp, end = SIDE.dp, top = 18.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(30.dp),
                modifier = Modifier.onPreviewKeyEvent { event ->
                    val pkg = moving ?: return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.DirectionLeft -> move(pkg, -1)
                            Key.DirectionRight -> move(pkg, 1)
                            Key.DirectionCenter, Key.Enter, Key.Back, Key.Escape -> moving = null
                            else -> {}
                        }
                    }
                    true
                },
            ) {
                items(shown, key = { it.packageName }) { app ->
                    val index = shown.indexOf(app)
                    Column(Modifier.alpha(if (moving != null && moving != app.packageName) 0.5f else 1f)) {
                        AppTile(
                            app = app,
                            lifted = moving == app.packageName,
                            modifier = (if (index == 0) Modifier.focusRequester(first) else Modifier)
                                .onFocusChanged {
                                    if (it.isFocused) {
                                        hero = Hero(app.label, "Favoritas", app.tint)
                                        focusedKey = app.packageName
                                    } else if (focusedKey == app.packageName) {
                                        focusedKey = null
                                    }
                                },
                            onClick = { onOpen(app) },
                            onLongClick = { menuFor = app },
                        )
                        TileName(app.label, TILE_W, focusedKey == app.packageName)
                    }
                }
                item(key = "all") {
                    Column {
                        GlassTile(
                            width = TILE_W,
                            height = TILE_H,
                            modifier = (if (shown.isEmpty()) Modifier.focusRequester(first) else Modifier)
                                .onFocusChanged {
                                    if (it.isFocused) {
                                        hero = Hero("Todas las apps", "${apps.size} apps", Color(0xFF26262E))
                                        focusedKey = "all"
                                    } else if (focusedKey == "all") {
                                        focusedKey = null
                                    }
                                },
                            onClick = onAllApps,
                        ) {
                            Icon(painterResource(R.drawable.ic_apps), null, Modifier.size(40.dp), tint = Color.White)
                        }
                        TileName("Todas las apps", TILE_W, focusedKey == "all")
                    }
                }
            }
            if (inputs.isNotEmpty()) {
                Text(
                    "Entradas",
                    fontSize = 16.sp,
                    color = Dim,
                    modifier = Modifier.padding(start = SIDE.dp, top = 8.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = SIDE.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    items(inputs, key = { it.id }) { input ->
                        val state = if (input.connected) "Conectado" else "Sin señal"
                        GlassTile(
                            width = 150,
                            height = 84,
                            modifier = Modifier.onFocusChanged {
                                if (it.isFocused) hero = Hero(input.label, "Entrada · $state", Color(0xFF22262E))
                            },
                            onClick = { onOpenInput(input) },
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    painterResource(R.drawable.ic_input), null, Modifier.size(26.dp),
                                    tint = if (input.connected) Color.White else Dim,
                                )
                                Text(input.label, fontSize = 15.sp, color = Color.White, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    menuFor?.let { app ->
        AppMenu(
            app = app,
            onDismiss = { menuFor = null },
            onMove = { moving = app.packageName; menuFor = null },
            onRemove = { onFavoritesChange(favorites - app.packageName); menuFor = null },
            onInfo = { onAppInfo(app); menuFor = null },
        )
    }
}

@Composable
fun AllAppsScreen(
    apps: List<TvApp>,
    favorites: List<String>,
    onOpen: (TvApp) -> Unit,
    onToggleFavorite: (TvApp) -> Unit,
) {
    val first = remember { FocusRequester() }
    var focused by remember { mutableStateOf<TvApp?>(null) }
    LaunchedEffect(apps.isNotEmpty()) {
        if (apps.isEmpty()) return@LaunchedEffect
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    Backdrop(focused?.tint ?: Color(0xFF1C1C22)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.padding(start = SIDE.dp, end = SIDE.dp, top = 36.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text("Apps", fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Spacer(Modifier.width(20.dp))
                Text(
                    "Mantén OK pulsado para añadir o quitar de favoritas",
                    fontSize = 15.sp,
                    color = Dim,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(horizontal = SIDE.dp, vertical = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(30.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(apps, key = { it.packageName }) { app ->
                    Column {
                        AppTile(
                            app = app,
                            fill = true,
                            modifier = (if (app == apps.first()) Modifier.focusRequester(first) else Modifier)
                                .onFocusChanged { if (it.isFocused) focused = app },
                            onClick = { onOpen(app) },
                            onLongClick = { onToggleFavorite(app) },
                        )
                        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (app.packageName in favorites) {
                                Icon(Icons.Filled.Star, null, Modifier.size(14.dp), tint = Color(0xFFFFD60A))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                app.label,
                                fontSize = 14.sp,
                                color = if (focused == app) Color.White else Dim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The background: the focused app's colour fading into black, as it changes. */
@Composable
private fun Backdrop(tint: Color, content: @Composable () -> Unit) {
    val top by animateColorAsState(lerp(tint, Color.Black, 0.55f), tween(450), label = "backdrop")
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(top, Color(0xFF050507)), endY = 900f))
    ) { content() }
}

@Composable
private fun TopBar(onSettings: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = SIDE.dp, end = SIDE.dp, top = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.weight(1f))
        RoundButton(onClick = { onSettings(Settings.ACTION_WIFI_SETTINGS) }) {
            Icon(painterResource(R.drawable.ic_wifi), "Wi-Fi", Modifier.size(20.dp), tint = it)
        }
        Spacer(Modifier.width(14.dp))
        // Android TV has no Bluetooth page of its own to open: this is its "pair a remote or accessory"
        RoundButton(onClick = { onSettings("com.google.android.intent.action.CONNECT_INPUT") }) {
            Icon(painterResource(R.drawable.ic_bluetooth), "Bluetooth", Modifier.size(20.dp), tint = it)
        }
        Spacer(Modifier.width(14.dp))
        RoundButton(onClick = { onSettings(Settings.ACTION_SETTINGS) }) {
            Icon(Icons.Filled.Settings, "Ajustes", Modifier.size(20.dp), tint = it)
        }
        Spacer(Modifier.width(26.dp))
        Clock()
    }
}

private val Spanish = Locale("es", "ES")
private val TimeFormat = DateTimeFormatter.ofPattern("HH:mm")
private val DateFormat = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", Spanish)

@Composable
private fun Clock() {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            // Wakes once a minute, on the minute
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    Column(horizontalAlignment = Alignment.End) {
        Text(now.format(TimeFormat), fontSize = 26.sp, color = Color.White)
        Text(now.format(DateFormat), fontSize = 13.sp, color = Dim)
    }
}

/** A tile's name, under it, shown only while it is focused (it fades in and out). */
@Composable
private fun TileName(name: String, width: Int, shown: Boolean) {
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(if (shown) 220 else 120), label = "name")
    Text(
        name,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width.dp)
            .padding(top = 14.dp, start = 4.dp)
            .alpha(alpha),
    )
}

@Composable
private fun RoundButton(onClick: () -> Unit, content: @Composable (Color) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(40.dp)
            .onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Glass,
            focusedContainerColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            content(if (focused) Color.Black else Color.White)
        }
    }
}

/** An app as a 16:9 tile that lifts when focused. */
@Composable
private fun AppTile(
    app: TvApp,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
    lifted: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val size = if (fill) Modifier.fillMaxWidth().height(TILE_H.dp) else Modifier.size(TILE_W.dp, TILE_H.dp)
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.then(size),
        shape = ClickableSurfaceDefaults.shape(TileShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = lerp(app.tint, Color.Black, 0.35f),
            focusedContainerColor = lerp(app.tint, Color.Black, 0.2f),
        ),
        scale = ClickableSurfaceDefaults.scale(scale = if (lifted) 1.12f else 1f, focusedScale = 1.12f),
        border = ClickableSurfaceDefaults.border(
            border = if (lifted) Border(BorderStroke(3.dp, Color.White), shape = TileShape) else Border.None,
            focusedBorder = if (lifted) Border(BorderStroke(3.dp, Color.White), shape = TileShape) else Border.None,
        ),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Color.Black.copy(alpha = 0.6f), 18.dp)),
    ) {
        when {
            app.banner != null -> Image(app.banner, app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            app.icon != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Image(app.icon, app.label, Modifier.size(64.dp))
            }
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(app.label, color = Color.White, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun GlassTile(
    width: Int,
    height: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(width.dp, height.dp),
        shape = ClickableSurfaceDefaults.shape(TileShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Glass,
            focusedContainerColor = Color(0x44FFFFFF),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Color.Black.copy(alpha = 0.6f), 16.dp)),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun AppMenu(
    app: TvApp,
    onDismiss: () -> Unit,
    onMove: () -> Unit,
    onRemove: () -> Unit,
    onInfo: () -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(360.dp)
                .background(Color(0xF21C1C22), RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                app.label,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.padding(start = 10.dp, bottom = 6.dp),
            )
            MenuItem("Mover", onMove, Modifier.focusRequester(first))
            MenuItem("Quitar de favoritas", onRemove)
            MenuItem("Información de la app", onInfo)
            MenuItem("Cancelar", onDismiss)
        }
    }
}

@Composable
private fun MenuItem(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
            Text(label, fontSize = 17.sp, color = if (focused) Color.Black else Color.White)
        }
    }
}
