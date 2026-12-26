package `in`.livetv.app

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.util.Rational
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.Coil
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL

val Bg = Color(0xFF0A0A0C)
val Card = Color(0xFF16161A)
val Gold = Color(0xFFD9B36A)
val Silver = Color(0xFFD8DAE0)
val Muted = Color(0xFF9A9CA6)
val Ink = Color(0xFF1A1405)
const val AppVersionCode = 4
const val RemoteConfigUrl = "https://islam4all.in/luma-live-config.json"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Coil.setImageLoader(ImageLoader.Builder(this)
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.30).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("channel_logos")).maxSizeBytes(80L * 1024 * 1024).build() }
            .respectCacheHeaders(false).build())
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Bg, surface = Card, primary = Gold)) { App() }
        }
    }
}

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("livetv", Context.MODE_PRIVATE)
    fun favs(): Set<String> = p.getStringSet("favs", emptySet()) ?: emptySet()
    fun saveFavs(s: Set<String>) = p.edit().putStringSet("favs", s).apply()
    fun recent(): List<String> = (p.getString("recent", "") ?: "").split("\n").filter { it.isNotBlank() }
    fun saveRecent(l: List<String>) = p.edit().putString("recent", l.joinToString("\n")).apply()
    fun playlists(): List<Channel> = try {
        val arr = JSONArray(p.getString("playlists", "[]") ?: "[]"); val out = mutableListOf<Channel>()
        for (i in 0 until arr.length()) { val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name"); val url = o.optString("url")
            if (name.isNotBlank() && url.startsWith("http")) out.add(Channel(name, o.optString("cat", "Playlist").ifBlank { "Playlist" }, url, o.optString("logo", ""))) }
        out.distinctBy { it.url }
    } catch (e: Exception) { emptyList() }
    fun groups(): List<Pair<String, List<String>>> = try {
        val arr = JSONArray(p.getString("groups", "[]") ?: "[]"); val out = mutableListOf<Pair<String, List<String>>>()
        for (i in 0 until arr.length()) { val o = arr.optJSONObject(i) ?: continue; val u = o.optJSONArray("urls") ?: continue
            out.add(o.optString("name", "My Playlist") to List(u.length()) { u.optString(it) }.filter { it.isNotBlank() }) }
        out
    } catch (e: Exception) { emptyList() }
    fun saveGroups(g: List<Pair<String, List<String>>>) {
        val arr = JSONArray(); g.forEach { (n, urls) -> arr.put(JSONObject().put("name", n).put("urls", JSONArray(urls))) }
        p.edit().putString("groups", arr.toString()).apply()
    }
    fun savePlaylists(l: List<Channel>) {
        val arr = JSONArray()
        l.forEach { arr.put(JSONObject().put("name", it.name).put("cat", it.cat).put("url", it.url).put("logo", it.logo)) }
        p.edit().putString("playlists", arr.toString()).apply()
    }
}

data class RemoteConfig(val mode: String = "normal", val message: String = "",
                        val updateUrl: String = "", val minVersion: Int = 0)

suspend fun fetchRemoteConfig(): RemoteConfig = withContext(Dispatchers.IO) {
    try {
        val conn = URL("$RemoteConfigUrl?t=${System.currentTimeMillis()}").openConnection()
        conn.connectTimeout = 8000; conn.readTimeout = 8000
        conn.setRequestProperty("Cache-Control", "no-cache")
        val text = conn.getInputStream().bufferedReader().use { it.readText().take(20000) }
        val o = JSONObject(text)
        RemoteConfig(o.optString("mode", "normal").lowercase(), o.optString("message", ""),
            o.optString("updateUrl", ""), o.optInt("minVersion", 0))
    } catch (e: Exception) { RemoteConfig() } // fail-open: app always opens offline
}

enum class Tab { Home, Search, Favourites, Library }

@Composable
fun App() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var favs by remember { mutableStateOf(store.favs()) }
    var recent by remember { mutableStateOf(store.recent()) }
    var extra by remember { mutableStateOf(store.playlists()) }
    var groups by remember { mutableStateOf(store.groups().ifEmpty { if (extra.isEmpty()) emptyList() else listOf("My Playlist" to extra.map { it.url }) }) }
    var playing by remember { mutableStateOf<Channel?>(null) }
    var splash by remember { mutableStateOf(true) }
    var remote by remember { mutableStateOf<RemoteConfig?>(null) }
    var remoteTick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { delay(1200); splash = false }
    LaunchedEffect(remoteTick) { remote = fetchRemoteConfig() }
    val all = remember(extra) { (BuiltInChannels + extra).distinctBy { it.url } }
    if (splash) { SplashScreen(); return }
    val rc = remote
    if (rc != null && (rc.mode in listOf("maintenance", "server_off", "force_update") || rc.minVersion > AppVersionCode)) {
        GateScreen(rc) { remoteTick++ }
        return
    }
    fun toggleFav(c: Channel) { favs = if (c.url in favs) favs - c.url else favs + c.url; store.saveFavs(favs) }
    fun play(c: Channel) {
        recent = (listOf(c.url) + recent.filter { it != c.url }).take(20); store.saveRecent(recent); playing = c
    }
    fun pruneExtra(newGroups: List<Pair<String, List<String>>>) {
        val keep = newGroups.flatMap { it.second }.toSet()
        extra = extra.filter { it.url in keep }; store.savePlaylists(extra)
    }
    if (playing != null) {
        PlayerScreen(playing!!, playing!!.url in favs, { toggleFav(playing!!) },
            onNext = { val i = all.indexOfFirst { it.url == playing!!.url }; if (i >= 0) play(all[(i + 1) % all.size]) },
            onPrev = { val i = all.indexOfFirst { it.url == playing!!.url }; if (i >= 0) play(all[(i - 1 + all.size) % all.size]) }) { playing = null }
    } else {
        MainScreen(all, groups, favs, recent, ::toggleFav, ::play,
            onAdded = { added ->
                val known = extra.map { it.url }.toSet()
                extra = extra + added.filter { it.url !in known }; store.savePlaylists(extra)
                groups = groups + ("Playlist ${groups.size + 1}" to added.map { it.url }); store.saveGroups(groups)
            },
            onDeleteGroup = { idx ->
                groups = groups.filterIndexed { i, _ -> i != idx }; store.saveGroups(groups); pruneExtra(groups)
            },
            onRenameGroup = { idx, name ->
                groups = groups.mapIndexed { i, g -> if (i == idx) name to g.second else g }; store.saveGroups(groups)
            },
            onDeleteChannels = { idx, urls ->
                groups = groups.mapIndexed { i, g -> if (i == idx) g.first to g.second.filter { it !in urls } else g }
                store.saveGroups(groups); pruneExtra(groups)
            },
            onClearPlaylist = { extra = emptyList(); groups = emptyList(); store.savePlaylists(extra); store.saveGroups(groups) },
            onClearRecent = { recent = emptyList(); store.saveRecent(recent) })
    }
}

@Composable
fun Wordmark(size: Int = 24) {
    Text(buildAnnotatedString {
        withStyle(SpanStyle(color = Silver, fontWeight = FontWeight.Light)) { append("LUMA") }
        withStyle(SpanStyle(color = Gold, fontWeight = FontWeight.Light)) { append(" LIVE") }
    }, fontSize = size.sp, letterSpacing = 6.sp, maxLines = 1)
}

@Composable
fun SplashScreen() {
    Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.luma_logo), "LUMA LIVE",
                Modifier.size(180.dp).clip(RoundedCornerShape(42.dp)), contentScale = ContentScale.Fit)
            Spacer(Modifier.height(26.dp))
            Wordmark(30)
        }
    }
}

@Composable
fun GateScreen(rc: RemoteConfig, onRetry: () -> Unit) {
    val ctx = LocalContext.current
    val (title, fallback) = when {
        rc.mode == "maintenance" -> "Under Maintenance" to "LUMA LIVE is being polished. Please come back in a little while."
        rc.mode == "server_off" -> "Server Off" to "LUMA LIVE is offline right now. Please try again later."
        else -> "Update Required" to "A newer version of LUMA LIVE is ready. Please update to continue."
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF141318), Bg)))
        .statusBarsPadding().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.luma_logo), "LUMA LIVE",
                Modifier.size(120.dp).clip(RoundedCornerShape(32.dp)), contentScale = ContentScale.Fit)
            Spacer(Modifier.height(24.dp)); Wordmark(24)
            Spacer(Modifier.height(36.dp))
            Text(title, color = Color.White, fontSize = 28.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(rc.message.ifBlank { fallback }, color = Muted, fontSize = 15.sp, lineHeight = 22.sp)
            Spacer(Modifier.height(32.dp))
            if ((rc.mode == "force_update" || rc.minVersion > AppVersionCode) && rc.updateUrl.startsWith("http")) {
                Button(onClick = { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rc.updateUrl))) } catch (e: Exception) {} },
                    modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                    Text("Update Now", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Spacer(Modifier.height(12.dp))
            }
            OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(50),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .3f))) {
                Text("Try Again", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun MainScreen(all: List<Channel>, groups: List<Pair<String, List<String>>>, favs: Set<String>, recent: List<String>,
               onFav: (Channel) -> Unit, onPlay: (Channel) -> Unit, onAdded: (List<Channel>) -> Unit,
               onDeleteGroup: (Int) -> Unit, onRenameGroup: (Int, String) -> Unit,
               onDeleteChannels: (Int, Set<String>) -> Unit,
               onClearPlaylist: () -> Unit, onClearRecent: () -> Unit) {
    var tab by remember { mutableStateOf(Tab.Home) }
    val history = remember { mutableStateListOf<Tab>() }
    fun go(t: Tab) { if (t != tab) { history.add(tab); tab = t } }
    BackHandler(enabled = tab != Tab.Home) {
        tab = if (history.isNotEmpty()) history.removeAt(history.lastIndex) else Tab.Home
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF121116), Bg, Color(0xFF0D0C0A)))).statusBarsPadding()) {
        Column(Modifier.fillMaxSize().padding(bottom = 92.dp)) {
            when (tab) {
                Tab.Home -> HomeTab(all, favs, recent, onFav, onPlay, goSearch = { go(Tab.Search) })
                Tab.Search -> SearchTab(all, favs, onFav, onPlay)
                Tab.Favourites -> ChannelGridTab("Favourites",
                    all.filter { it.url in favs }, favs, onFav, onPlay, "No favourites yet")
                Tab.Library -> LibraryTab(all, groups, favs, recent, onPlay, onAdded, onDeleteGroup,
                    onRenameGroup, onDeleteChannels, onClearPlaylist, onClearRecent, goFav = { go(Tab.Favourites) })
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(18.dp, 0.dp, 18.dp, 18.dp).fillMaxWidth()
            .clip(RoundedCornerShape(28.dp)).background(Color(0xFF1A1A1F).copy(alpha = .97f))
            .border(1.dp, Color.White.copy(alpha = .09f), RoundedCornerShape(28.dp))
            .padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            DockItem(Icons.Filled.Home, "Home", tab == Tab.Home) { go(Tab.Home) }
            DockItem(Icons.Filled.Search, "Search", tab == Tab.Search) { go(Tab.Search) }
            DockItem(Icons.Filled.FavoriteBorder, "Favourites", tab == Tab.Favourites) { go(Tab.Favourites) }
            DockItem(Icons.Filled.GridView, "Library", tab == Tab.Library) { go(Tab.Library) }
        }
    }
}

@Composable
fun DockItem(icon: ImageVector, label: String, sel: Boolean, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { onClick() }.padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, label, tint = if (sel) Gold else Muted, modifier = Modifier.size(23.dp))
        Text(label, color = if (sel) Gold else Muted, fontSize = 11.sp,
            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun ScreenTitle(title: String) {
    Text(title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Serif, modifier = Modifier.padding(20.dp, 18.dp, 20.dp, 12.dp))
}

val PopularNames = listOf("Aaj Tak", "ABP News", "NDTV India", "Zee News", "DD National", "Dangal TV",
    "Shemaroo TV", "Bhojpuri Cinema", "B4U Kadak", "MyTime Movie Network", "9X Tashan", "Mastiii",
    "Zoom", "The Jungle Book", "Mr Bean Animated", "Epic Kids", "DD Sports", "Aastha",
    "ABP Majha", "TV9 Telugu", "PTC Punjabi")

@OptIn(ExperimentalFoundationApi::class, UnstableApi::class)
@Composable
fun HomeTab(all: List<Channel>, favs: Set<String>, recent: List<String>,
            onFav: (Channel) -> Unit, onPlay: (Channel) -> Unit, goSearch: () -> Unit) {
    // Most popular channel of each kind, rotating. Category name is never shown on the card.
    val featured = remember(all) {
        listOf("News" to "Aaj Tak", "Movies" to "Bhojpuri Cinema", "Hindi" to "Dangal TV",
            "Kids" to "The Jungle Book", "Music" to "9X Tashan")
            .mapNotNull { (cat, name) -> all.firstOrNull { it.name == name } ?: all.firstOrNull { it.cat == cat } }
            .distinctBy { it.url }
    }
    val popular = remember(all) {
        PopularNames.mapNotNull { n -> all.firstOrNull { it.name == n } }.distinctBy { it.url }
    }
    val continueWatching = remember(all, recent) { recent.mapNotNull { u -> all.firstOrNull { it.url == u } }.take(10) }
    val pagerState = rememberPagerState(pageCount = { featured.size })
    LaunchedEffect(pagerState, featured.size) {
        while (true) {
            delay(7000)
            if (!pagerState.isScrollInProgress && featured.size > 1)
                pagerState.animateScrollToPage((pagerState.currentPage + 1) % featured.size)
        }
    }
    // One muted preview player for the visible Live Now card only.
    val ctx = LocalContext.current
    var previewFailed by remember { mutableStateOf<Set<String>>(emptySet()) }
    val previewPlayer = remember {
        ExoPlayer.Builder(ctx).build().apply {
            volume = 0f; playWhenReady = true
            addListener(object : Player.Listener {
                override fun onPlayerError(e: androidx.media3.common.PlaybackException) {
                    currentMediaItem?.localConfiguration?.uri?.toString()?.let { previewFailed = previewFailed + it }
                }
            })
        }
    }
    val current = featured.getOrNull(pagerState.currentPage)
    LaunchedEffect(current?.url) {
        if (current != null && current.url !in previewFailed) {
            previewPlayer.setMediaItem(MediaItem.fromUri(current.url)); previewPlayer.prepare(); previewPlayer.play()
        }
    }
    DisposableEffect(Unit) { onDispose { previewPlayer.release() } }

    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 20.dp)) {
        item(span = { GridItemSpan(3) }) {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.luma_logo), "LUMA LIVE",
                    Modifier.size(46.dp).clip(RoundedCornerShape(14.dp))
                        .border(1.dp, Gold.copy(alpha = .45f), RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Fit)
                Spacer(Modifier.width(14.dp))
                Box(Modifier.weight(1f)) { Wordmark(23) }
                Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = .06f))
                    .border(1.dp, Color.White.copy(alpha = .14f), CircleShape).clickable { goSearch() },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Search, "Search", tint = Silver, modifier = Modifier.size(21.dp))
                }
            }
        }
        if (featured.isNotEmpty()) item(span = { GridItemSpan(3) }) {
            Column {
                HorizontalPager(pagerState, Modifier.fillMaxWidth().height(212.dp)) { page ->
                    val c = featured[page]
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF1B2436), Color(0xFF10131C), Color(0xFF0B0B0E))))
                        .border(1.dp, Gold.copy(alpha = .30f), RoundedCornerShape(24.dp))
                        .clickable { onPlay(c) }) {
                        if (page == pagerState.currentPage && c.url !in previewFailed) {
                            AndroidView(factory = { PlayerView(it).apply {
                                    player = previewPlayer; useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                } }, modifier = Modifier.fillMaxSize())
                        } else {
                            Skyline()
                            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.CenterEnd) {
                                Box(Modifier.size(110.dp), contentAlignment = Alignment.Center) { LogoImage(c) }
                            }
                        }
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = .55f)))))
                        Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFFF4B3E)))
                                Spacer(Modifier.width(8.dp))
                                Text("LIVE NOW", color = Gold, fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(c.name, color = Color.White, fontSize = 34.sp, fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(Modifier.align(Alignment.TopEnd).padding(16.dp).size(52.dp).clip(CircleShape)
                            .background(Gold).clickable { onPlay(c) }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.PlayArrow, "Play", tint = Ink, modifier = Modifier.size(30.dp))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    featured.forEachIndexed { i, _ ->
                        Box(Modifier.padding(horizontal = 3.dp).height(3.dp)
                            .width(if (i == pagerState.currentPage) 26.dp else 12.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (i == pagerState.currentPage) Gold else Color.White.copy(alpha = .25f)))
                    }
                }
            }
        }
        if (continueWatching.isNotEmpty()) {
            item(span = { GridItemSpan(3) }) {
                Text("Continue Watching", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
                    modifier = Modifier.padding(top = 14.dp, bottom = 2.dp))
            }
            item(span = { GridItemSpan(3) }) {
                Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    continueWatching.forEach { c ->
                        Box(Modifier.width(150.dp).height(86.dp).clip(RoundedCornerShape(16.dp)).background(Card)
                            .border(1.dp, Gold.copy(alpha = .25f), RoundedCornerShape(16.dp))
                            .clickable { onPlay(c) }.padding(12.dp)) {
                            Column {
                                Box(Modifier.fillMaxWidth().height(38.dp), contentAlignment = Alignment.CenterStart) { LogoImage(c) }
                                Spacer(Modifier.height(4.dp))
                                Text(c.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(3) }) {
            Text("Popular Channels", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
                modifier = Modifier.padding(top = 16.dp, bottom = 2.dp))
        }
        itemsIndexed(popular, key = { _, c -> c.url }, contentType = { _, _ -> "channel" }) { _, c ->
            ChannelCard(c, c.url in favs, { onFav(c) }) { onPlay(c) }
        }
    }
}

@Composable
fun Skyline() {
    Canvas(Modifier.fillMaxSize()) {
        val base = size.height
        val widths = listOf(.10f, .07f, .12f, .08f, .14f, .07f, .11f, .09f, .13f, .09f)
        val heights = listOf(.34f, .52f, .28f, .62f, .40f, .56f, .30f, .48f, .36f, .58f)
        var x = 0f
        widths.forEachIndexed { i, w ->
            val bw = size.width * w; val bh = size.height * heights[i]
            drawRect(Color.Black.copy(alpha = .45f), Offset(x, base - bh), Size(bw, bh))
            x += bw
        }
        // lit windows
        var seed = 7
        repeat(90) {
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            val px = (seed % 1000) / 1000f * size.width
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            val py = size.height * .55f + (seed % 1000) / 1000f * size.height * .40f
            drawCircle(Gold.copy(alpha = .5f), 1.6f, Offset(px, py))
        }
    }
}

@Composable
fun SearchTab(all: List<Channel>, favs: Set<String>, onFav: (Channel) -> Unit, onPlay: (Channel) -> Unit) {
    var query by remember { mutableStateOf("") }
    var debounced by remember { mutableStateOf("") }
    var openCat by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) { delay(250); debounced = query.trim() }
    BackHandler(enabled = openCat != null) { openCat = null }
    val categories = remember(all) {
        val order = listOf("News", "Hindi", "Movies", "Music", "Kids", "Regional", "Sports", "Devotional")
        val grouped = all.groupBy { it.cat }
        (order.filter { it in grouped } + grouped.keys.filter { it !in order }.sorted())
            .map { it to (grouped[it]?.size ?: 0) }
    }
    val results = remember(all, debounced) {
        if (debounced.isBlank()) emptyList()
        else all.filter { it.name.contains(debounced, true) }
    }
    Column(Modifier.fillMaxSize()) {
        if (openCat == null) ScreenTitle("Search")
        else Row(Modifier.padding(4.dp, 12.dp, 20.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { openCat = null }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
            }
            Text(openCat!!, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
        }
        OutlinedTextField(query, { query = it; if (it.isNotBlank()) openCat = null },
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
            placeholder = { Text("Search channels", color = Muted) },
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = Muted) },
            trailingIcon = if (query.isNotEmpty()) {
                { IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Clear", tint = Muted) } }
            } else null,
            singleLine = true, shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Gold,
                unfocusedBorderColor = Color.White.copy(alpha = .15f),
                focusedContainerColor = Card, unfocusedContainerColor = Card,
                focusedTextColor = Color.White, unfocusedTextColor = Color.White))
        when {
            debounced.isNotBlank() ->
                if (results.isEmpty()) EmptyText("No channels found") else ChannelGrid(results, favs, onFav, onPlay)
            openCat != null -> ChannelGrid(all.filter { it.cat == openCat }, favs, onFav, onPlay)
            else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 20.dp)) {
                items(categories, key = { it.first }) { (cat, count) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card)
                        .border(1.dp, Color.White.copy(alpha = .07f), RoundedCornerShape(18.dp))
                        .clickable { openCat = cat }.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(cat, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        Text("$count", color = Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Muted)
                    }
                }
            }
        }
    }
}

@Composable
fun ChannelGridTab(title: String, list: List<Channel>, favs: Set<String>,
                   onFav: (Channel) -> Unit, onPlay: (Channel) -> Unit, empty: String) {
    Column(Modifier.fillMaxSize()) {
        ScreenTitle(title)
        if (list.isEmpty()) EmptyText(empty) else ChannelGrid(list, favs, onFav, onPlay)
    }
}

@Composable fun EmptyText(t: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(t, color = Muted, fontSize = 16.sp) }
}

@Composable
fun ChannelGrid(list: List<Channel>, favs: Set<String>, onFav: (Channel) -> Unit, onPlay: (Channel) -> Unit) {
    val deduped = remember(list) { list.distinctBy { it.url } }
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp)) {
        itemsIndexed(deduped, key = { _, c -> c.url }, contentType = { _, _ -> "channel" }) { _, c ->
            ChannelCard(c, c.url in favs, { onFav(c) }) { onPlay(c) }
        }
    }
}

@Composable
fun ChannelCard(c: Channel, fav: Boolean, onFav: () -> Unit, onPlay: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Card.copy(alpha = .92f))
        .border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(18.dp))
        .clickable { onPlay() }.padding(12.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(58.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF2A2416), Color(0xFF1C1C22))))
                .border(1.dp, Gold.copy(alpha = .22f), RoundedCornerShape(16.dp)).padding(7.dp),
                contentAlignment = Alignment.Center) { LogoImage(c) }
            Spacer(Modifier.height(8.dp))
            Text(c.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(c.cat.uppercase(), color = Muted, fontSize = 9.sp, letterSpacing = 2.sp, maxLines = 1)
        }
        IconButton(onClick = onFav, modifier = Modifier.align(Alignment.TopEnd).size(28.dp)) {
            Icon(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, null,
                tint = if (fav) Gold else Muted.copy(alpha = .55f), modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
fun LogoImage(c: Channel) {
    if (c.logo.isBlank()) {
        Text(c.name.filter { it.isLetterOrDigit() }.take(3).uppercase(), color = Gold,
            fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, maxLines = 1)
    } else {
        val ctx = LocalContext.current
        AsyncImage(
            model = ImageRequest.Builder(ctx).data(c.logo)
                .memoryCacheKey(c.logo).diskCacheKey(c.logo)
                .memoryCachePolicy(CachePolicy.ENABLED).diskCachePolicy(CachePolicy.ENABLED)
                .crossfade(false).allowHardware(true).size(240, 240).build(),
            contentDescription = c.name,
            modifier = Modifier.fillMaxSize().padding(2.dp),
            contentScale = ContentScale.Fit)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryTab(all: List<Channel>, groups: List<Pair<String, List<String>>>, favs: Set<String>, recent: List<String>,
               onPlay: (Channel) -> Unit, onAdded: (List<Channel>) -> Unit, onDeleteGroup: (Int) -> Unit,
               onRenameGroup: (Int, String) -> Unit, onDeleteChannels: (Int, Set<String>) -> Unit,
               onClearPlaylist: () -> Unit, onClearRecent: () -> Unit, goFav: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var showLink by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showRecent by remember { mutableStateOf(false) }
    var openIdx by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { busy = true; msg = ""
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    try { parseM3u(ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: "") }
                    catch (e: Exception) { emptyList() }
                }
                busy = false
                if (result.isEmpty()) msg = "No channels found in this file."
                else { onAdded(result); msg = "${result.size} channels added." }
            }
        }
    }
    BackHandler(enabled = openIdx != null || showRecent) { openIdx = null; showRecent = false }
    if (openIdx != null && openIdx!! in groups.indices) {
        PlaylistDetail(all, groups[openIdx!!], onPlay,
            onBack = { openIdx = null },
            onRename = { onRenameGroup(openIdx!!, it) },
            onDeletePlaylist = { onDeleteGroup(openIdx!!); openIdx = null },
            onDeleteChannels = { onDeleteChannels(openIdx!!, it) })
        return
    }
    if (showRecent) {
        val list = recent.mapNotNull { u -> all.firstOrNull { it.url == u } }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(4.dp, 12.dp, 20.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showRecent = false }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                }
                Text("Recently Watched", color = Color.White, fontSize = 24.sp,
                    fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
            }
            if (list.isEmpty()) EmptyText("Nothing watched yet")
            else ChannelGrid(list, favs, {}, onPlay)
        }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("Library")
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF2E2511), Card)))
            .border(1.dp, Gold.copy(alpha = .35f), RoundedCornerShape(24.dp)).padding(20.dp)) {
            Text("Add your playlist", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Choose an M3U file from your phone or paste a playlist link.",
                color = Silver, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
            Button(onClick = { filePicker.launch(arrayOf("*/*")) }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                Text("Choose M3U File", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { showLink = true }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(50),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .35f))) {
                Text("Paste Playlist Link", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            if (busy) CircularProgressIndicator(color = Gold, modifier = Modifier.padding(top = 12.dp))
            if (msg.isNotBlank()) Text(msg, color = Gold, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
        }
        Spacer(Modifier.height(14.dp))
        if (groups.isEmpty()) LibraryRow(Icons.Filled.GridView, "My Playlist", "No imported playlist", "0") {}
        groups.forEachIndexed { idx, (name, urls) ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).clip(RoundedCornerShape(20.dp))
                .background(Card).border(1.dp, Color.White.copy(alpha = .07f), RoundedCornerShape(20.dp))
                .clickable { openIdx = idx }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Gold.copy(alpha = .14f)),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.GridView, null, tint = Gold, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Imported playlist", color = Muted, fontSize = 12.sp)
                }
                Text("${urls.size}", color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Muted)
            }
        }
        LibraryRow(Icons.Filled.FavoriteBorder, "Favourites", "Your saved channels", "${favs.size}") { goFav() }
        LibraryRow(Icons.Filled.History, "Recently Watched", "Continue watching", "${recent.size}") { showRecent = true }
        LibraryRow(Icons.Filled.Settings, "Settings", "History and playlists", "›") { showSettings = true }
        Spacer(Modifier.height(20.dp))
    }
    if (showLink) LinkDialog({ showLink = false }) { added ->
        onAdded(added); showLink = false; msg = "${added.size} channels added."
    }
    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }, containerColor = Color(0xFF141418)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 36.dp)) {
                Text("Settings", color = Color.White, fontSize = 26.sp,
                    fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                Text("LUMA LIVE 4.0.0", color = Muted, fontSize = 12.sp, letterSpacing = 2.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))
                SettingsRow(Icons.Filled.History, "Clear watch history") { onClearRecent(); showSettings = false }
                SettingsRow(Icons.Filled.Delete, "Remove imported playlists") { onClearPlaylist(); showSettings = false }
            }
        }
    }
}

@Composable
fun SettingsRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(16.dp))
        .background(Card).border(1.dp, Color.White.copy(alpha = .07f), RoundedCornerShape(16.dp))
        .clickable { onClick() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Gold, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistDetail(all: List<Channel>, group: Pair<String, List<String>>, onPlay: (Channel) -> Unit,
                   onBack: () -> Unit, onRename: (String) -> Unit,
                   onDeletePlaylist: () -> Unit, onDeleteChannels: (Set<String>) -> Unit) {
    val channels = remember(all, group) { group.second.mapNotNull { u -> all.firstOrNull { it.url == u } } }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showRename by remember { mutableStateOf(false) }
    var confirmDeletePlaylist by remember { mutableStateOf(false) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    BackHandler(enabled = selecting) { selecting = false; selected = emptySet() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(4.dp, 12.dp, 12.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (selecting) { selecting = false; selected = emptySet() } else onBack() }) {
                Icon(if (selecting) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack,
                    "Back", tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(if (selecting) "${selected.size} selected" else group.first, color = Color.White,
                    fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!selecting) Text("${channels.size} channels", color = Muted, fontSize = 12.sp)
            }
            if (selecting) {
                TextButton(onClick = {
                    selected = if (selected.size == channels.size) emptySet() else channels.map { it.url }.toSet()
                }) { Text(if (selected.size == channels.size) "None" else "All", color = Gold) }
                IconButton(onClick = { if (selected.isNotEmpty()) confirmDeleteSelected = true }) {
                    Icon(Icons.Filled.Delete, "Delete selected",
                        tint = if (selected.isEmpty()) Muted else Color(0xFFFF6B5E))
                }
            } else {
                IconButton(onClick = { showRename = true }) {
                    Icon(Icons.Filled.Edit, "Rename playlist", tint = Gold)
                }
                IconButton(onClick = { selecting = true }) {
                    Icon(Icons.Filled.Checklist, "Select channels", tint = Silver)
                }
                IconButton(onClick = { confirmDeletePlaylist = true }) {
                    Icon(Icons.Filled.Delete, "Delete playlist", tint = Color(0xFFFF6B5E))
                }
            }
        }
        if (!selecting) Text("Long-press a channel to select many.",
            color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        if (channels.isEmpty()) EmptyText("No channels in this playlist")
        else LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 10.dp)) {
            items(channels, key = { it.url }) { c ->
                val isSel = c.url in selected
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(if (isSel) Gold.copy(alpha = .14f) else Card)
                    .border(1.dp, if (isSel) Gold.copy(alpha = .6f) else Color.White.copy(alpha = .07f),
                        RoundedCornerShape(16.dp))
                    .combinedClickable(
                        onClick = {
                            if (selecting) selected = if (isSel) selected - c.url else selected + c.url
                            else onPlay(c)
                        },
                        onLongClick = { selecting = true; selected = selected + c.url })
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) {
                        Checkbox(isSel, { selected = if (isSel) selected - c.url else selected + c.url },
                            colors = CheckboxDefaults.colors(checkedColor = Gold, checkmarkColor = Ink))
                    }
                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E1E24)).padding(5.dp),
                        contentAlignment = Alignment.Center) { LogoImage(c) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.cat, color = Muted, fontSize = 12.sp, maxLines = 1)
                    }
                    if (!selecting) IconButton(onClick = { onDeleteChannels(setOf(c.url)) }) {
                        Icon(Icons.Filled.Delete, "Delete channel", tint = Muted.copy(alpha = .8f),
                            modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
    if (showRename) {
        var name by remember { mutableStateOf(group.first) }
        AlertDialog(onDismissRequest = { showRename = false }, containerColor = Card,
            title = { Text("Rename playlist", color = Color.White) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Gold,
                    unfocusedBorderColor = Color.White.copy(alpha = .2f),
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White)) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
                onRename(name.trim()); showRename = false
            }) { Text("Save", color = Gold, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("Cancel", color = Muted) } })
    }
    if (confirmDeletePlaylist) AlertDialog(onDismissRequest = { confirmDeletePlaylist = false }, containerColor = Card,
        title = { Text("Delete playlist?", color = Color.White) },
        text = { Text("“${group.first}” and its channels will be removed from the app.", color = Muted) },
        confirmButton = { TextButton(onClick = { confirmDeletePlaylist = false; onDeletePlaylist() }) {
            Text("Delete", color = Color(0xFFFF6B5E), fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { confirmDeletePlaylist = false }) { Text("Cancel", color = Muted) } })
    if (confirmDeleteSelected) AlertDialog(onDismissRequest = { confirmDeleteSelected = false }, containerColor = Card,
        title = { Text("Delete ${selected.size} channels?", color = Color.White) },
        text = { Text("The selected channels will be removed from this playlist.", color = Muted) },
        confirmButton = { TextButton(onClick = {
            onDeleteChannels(selected); selected = emptySet(); selecting = false; confirmDeleteSelected = false
        }) { Text("Delete", color = Color(0xFFFF6B5E), fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { confirmDeleteSelected = false }) { Text("Cancel", color = Muted) } })
}

@Composable
fun LibraryRow(icon: ImageVector, title: String, sub: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).clip(RoundedCornerShape(20.dp))
        .background(Card).border(1.dp, Color.White.copy(alpha = .07f), RoundedCornerShape(20.dp))
        .clickable { onClick() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Gold.copy(alpha = .14f)),
            contentAlignment = Alignment.Center) { Icon(icon, null, tint = Gold, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = Muted, fontSize = 12.sp)
        }
        Text(value, color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun LinkDialog(onDismiss: () -> Unit, onAdded: (List<Channel>) -> Unit) {
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    AlertDialog(onDismissRequest = onDismiss, containerColor = Card,
        title = { Text("Paste Playlist Link", color = Color.White) },
        text = { Column {
            OutlinedTextField(url, { url = it }, placeholder = { Text("M3U playlist URL", color = Muted) },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Gold,
                    unfocusedBorderColor = Color.White.copy(alpha = .2f),
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White))
            if (error.isNotBlank()) Text(error, color = Color(0xFFFF6B5E), fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp))
            if (busy) CircularProgressIndicator(color = Gold, modifier = Modifier.padding(top = 12.dp))
        } },
        confirmButton = { TextButton(enabled = !busy && url.isNotBlank(), onClick = {
            busy = true; error = ""
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    try { val u = url.trim()
                        if (!u.startsWith("https://") && !u.startsWith("http://")) emptyList()
                        else { val conn = URL(u).openConnection(); conn.connectTimeout = 15000; conn.readTimeout = 20000
                            parseM3u(conn.getInputStream().bufferedReader().use { it.readText().take(8_000_000) }) }
                    } catch (e: Exception) { emptyList() }
                }
                busy = false
                if (result.isEmpty()) error = "Playlist could not be loaded. Please check the link." else onAdded(result)
            }
        }) { Text("Add", color = Gold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Muted) } })
}

fun parseM3u(text: String): List<Channel> {
    val out = mutableListOf<Channel>(); var name = ""; var logo = ""; var group = "Playlist"
    for (line in text.lines()) { val l = line.trim()
        when {
            l.startsWith("#EXTINF") -> {
                name = l.substringAfterLast(",").trim()
                logo = Regex("""tvg-logo="([^"]*)"""").find(l)?.groupValues?.get(1) ?: ""
                group = Regex("""group-title="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { "Playlist" } ?: "Playlist"
            }
            l.startsWith("http") -> { if (name.isNotBlank()) out.add(Channel(name, group, l, logo)); name = ""; logo = "" }
        }
        if (out.size >= 2000) break
    }
    return out.distinctBy { it.url }
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(c: Channel, fav: Boolean, onFav: () -> Unit,
                 onNext: () -> Unit = {}, onPrev: () -> Unit = {}, onBack: () -> Unit) {
    val ctx = LocalContext.current; val activity = ctx as Activity
    var error by remember(c.url) { mutableStateOf("") }
    var buffering by remember(c.url) { mutableStateOf(true) }
    var isPlaying by remember(c.url) { mutableStateOf(true) }
    var qualities by remember(c.url) { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    var showQuality by remember { mutableStateOf(false) }
    var selectedQ by remember(c.url) { mutableStateOf("Auto") }
    var controls by remember { mutableStateOf(true) }
    var fill by remember { mutableStateOf(true) }
    val trackSelector = remember(c.url) { DefaultTrackSelector(ctx) }
    val player = remember(c.url) {
        ExoPlayer.Builder(ctx).setTrackSelector(trackSelector).build().apply {
            setMediaItem(MediaItem.fromUri(c.url)); playWhenReady = true; prepare()
            addListener(object : Player.Listener {
                override fun onPlayerError(e: androidx.media3.common.PlaybackException) {
                    error = "This channel is not playing right now. Please try again."; buffering = false
                }
                override fun onIsPlayingChanged(playingNow: Boolean) { isPlaying = playingNow }
                override fun onPlaybackStateChanged(state: Int) {
                    buffering = state == Player.STATE_BUFFERING
                    if (state == Player.STATE_READY) {
                        val heights = mutableSetOf<Int>()
                        currentTracks.groups.forEach { g -> for (i in 0 until g.length) {
                            val h = g.getTrackFormat(i).height; if (h > 0) heights.add(h) } }
                        qualities = heights.sortedDescending().map { "${it}p" to it }
                    }
                }
            })
        }
    }
    DisposableEffect(c.url) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose { player.release(); activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowInsetsControllerCompat(activity.window, activity.window.decorView).show(WindowInsetsCompat.Type.systemBars()) }
    }
    LaunchedEffect(controls, showQuality, isPlaying) {
        if (controls && !showQuality && isPlaying) { delay(3000); controls = false }
    }
    BackHandler { onBack() }
    Box(Modifier.fillMaxSize().background(Color.Black)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { controls = !controls }) {
        AndroidView(factory = { PlayerView(it).apply {
                this.player = player; useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            } },
            update = { it.resizeMode = if (fill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT },
            modifier = Modifier.fillMaxSize())
        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(110.dp).align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .72f), Color.Transparent))))
                Box(Modifier.fillMaxWidth().height(120.dp).align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .72f)))))
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp).align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically) {
                    ThinIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back") { onBack() }
                    Spacer(Modifier.width(12.dp))
                    Text(c.name, color = Color.White, fontSize = 19.sp, fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .border(1.dp, Gold.copy(alpha = .7f), RoundedCornerShape(50))
                            .padding(horizontal = 11.dp, vertical = 5.dp)) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFFF4B3E)))
                        Spacer(Modifier.width(7.dp))
                        Text("LIVE", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    }
                }
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                    ThinIconButton(Icons.Filled.SkipPrevious, "Previous channel", 54) { onPrev() }
                    Box(Modifier.size(68.dp).clip(CircleShape)
                        .border(1.dp, Color.White.copy(alpha = .55f), CircleShape)
                        .background(Color.Black.copy(alpha = .35f))
                        .clickable { if (player.isPlaying) player.pause() else player.play() },
                        contentAlignment = Alignment.Center) {
                        Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            if (isPlaying) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    ThinIconButton(Icons.Filled.SkipNext, "Next channel", 54) { onNext() }
                }
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(30.dp), verticalAlignment = Alignment.CenterVertically) {
                    ControlLabel(selectedQ, "Quality") { showQuality = true }
                    ControlIcon(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        "Favourite", if (fav) Gold else Color.White) { onFav() }
                    ControlLabel(if (fill) "Fill" else "Fit", "Screen size") { fill = !fill }
                    ControlIcon(Icons.Filled.PictureInPictureAlt, "Picture in picture", Color.White) {
                        try { activity.enterPictureInPictureMode(
                            PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()) }
                        catch (e: Exception) {}
                    }
                }
            }
        }
        if (buffering && error.isBlank()) CircularProgressIndicator(color = Gold, modifier = Modifier.align(Alignment.Center))
        if (error.isNotBlank()) Column(Modifier.align(Alignment.Center).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(error, color = Color.White, fontSize = 16.sp)
            Spacer(Modifier.height(14.dp))
            Button(onClick = { error = ""; buffering = true
                player.setMediaItem(MediaItem.fromUri(c.url)); player.prepare(); player.play() },
                colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                Text("Retry", color = Ink, fontWeight = FontWeight.Bold)
            }
        }
        DropdownMenu(showQuality, { showQuality = false },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 70.dp)) {
            DropdownMenuItem(text = { Text("Auto" + if (selectedQ == "Auto") "  ✓" else "") }, onClick = {
                selectedQ = "Auto"; showQuality = false
                trackSelector.setParameters(trackSelector.buildUponParameters()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE).setMinVideoSize(0, 0))
            })
            qualities.forEach { (label, height) ->
                DropdownMenuItem(text = { Text(label + if (selectedQ == label) "  ✓" else "") }, onClick = {
                    selectedQ = label; showQuality = false
                    trackSelector.setParameters(trackSelector.buildUponParameters()
                        .setMaxVideoSize(Int.MAX_VALUE, height).setMinVideoSize(0, height))
                })
            }
        }
    }
}

@Composable
fun ThinIconButton(icon: ImageVector, label: String, size: Int = 42, onClick: () -> Unit) {
    Box(Modifier.size(size.dp).clip(CircleShape)
        .border(1.dp, Color.White.copy(alpha = .45f), CircleShape)
        .background(Color.Black.copy(alpha = .30f)).clickable { onClick() },
        contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size((size * 0.52f).dp))
    }
}

@Composable
fun ControlIcon(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { onClick() }
        .padding(horizontal = 8.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(23.dp))
        Text(label.substringBefore(" "), color = Silver, fontSize = 10.sp, letterSpacing = 1.sp)
    }
}

@Composable
fun ControlLabel(value: String, label: String, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { onClick() }
        .padding(horizontal = 8.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = Silver, fontSize = 10.sp, letterSpacing = 1.sp)
    }
}
