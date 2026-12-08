package sk.tvadovic.stvr.tv.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import sk.tvadovic.stvr.tv.SavedEpisode

/** Okraj obsahu od ľavej hrany obrazovky (zarovnanie náhľadu a riadkov). */
val ScreenPadding = 48.dp

private val CardShape = RoundedCornerShape(10.dp)

/** Čo sa zobrazuje v hornom náhľade pre práve vybranú položku. */
data class HeroInfo(
    val label: String = "",
    val title: String = "",
    val meta: String = "",
    val plot: String = "",
    val image: String = "",
    val live: Boolean = false,
)

// ------------------------------------------------------------- pozadie ---

/**
 * Veľký obrázok vybranej položky v pravom hornom rohu, plynulo zatmavený
 * do pozadia doľava a dole (ako na domovskej obrazovke Google TV).
 */
@Composable
fun Backdrop(image: String, modifier: Modifier = Modifier) {
    val bg = StvrColors.Background
    Box(modifier.fillMaxSize().background(bg)) {
        Crossfade(
            targetState = image,
            animationSpec = tween(500),
            modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth(0.70f).fillMaxHeight(0.78f),
            label = "backdrop",
        ) { url ->
            if (url.isNotEmpty()) {
                Box(Modifier.fillMaxSize()) {
                    UrlImage(url, Modifier.fillMaxSize(), crossfade = false)
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.horizontalGradient(0f to bg, 0.45f to bg.copy(alpha = 0.55f), 1f to Color.Transparent),
                        ),
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(0.35f to Color.Transparent, 1f to bg),
                        ),
                    )
                }
            }
        }
    }
}

/** Text náhľadu: štítok, názov, údaje a popis vybranej položky. */
@Composable
fun HeroText(
    hero: HeroInfo,
    modifier: Modifier = Modifier,
    height: Dp = 168.dp,
    titleLines: Int = 2,
    plotLines: Int = 3,
) {
    Column(
        modifier.padding(start = ScreenPadding).height(height).fillMaxWidth(0.55f),
        verticalArrangement = Arrangement.Bottom,
    ) {
        if (hero.label.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hero.live) {
                    LiveBadge()
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    hero.label.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (hero.live) StvrColors.TextPrimary else StvrColors.Primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
        }
        Text(
            hero.title,
            style = MaterialTheme.typography.displaySmall,
            color = StvrColors.TextPrimary,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (hero.meta.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(hero.meta, style = MaterialTheme.typography.bodyMedium, color = StvrColors.TextSecondary, maxLines = 1)
        }
        if (hero.plot.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                hero.plot,
                style = MaterialTheme.typography.bodyMedium,
                color = StvrColors.TextSecondary,
                maxLines = plotLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun LiveBadge() {
    Text(
        "NAŽIVO",
        style = MaterialTheme.typography.labelLarge,
        color = Color.White,
        modifier = Modifier
            .background(StvrColors.Live, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

// ------------------------------------------------------------ obrázky ---

/**
 * Náhrada obrázkov z internetu pre snímky obrazoviek v testoch (Paparazzi nemá sieť).
 * V aplikácii je null a obrázky načítava Coil.
 */
val LocalFakeImages = staticCompositionLocalOf<((String) -> Painter)?> { null }

/** Obrázok z URL, orezaný na rozmer. */
@Composable
fun UrlImage(url: String, modifier: Modifier = Modifier, crossfade: Boolean = true) {
    val fake = LocalFakeImages.current
    if (fake != null) {
        Image(fake(url), contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(crossfade).build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    }
}

// --------------------------------------------------------------- karty ---

/** Obrázok s náhradou (farebná plocha s názvom), keď obrázok chýba. */
@Composable
fun CardImage(image: String, fallbackTitle: String, modifier: Modifier = Modifier) {
    Box(modifier.background(StvrColors.SurfaceVariant)) {
        if (image.isEmpty()) {
            Placeholder(fallbackTitle)
        } else {
            UrlImage(image, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun BoxScope.Placeholder(title: String) {
    val accent = StvrColors.accentFor(title)
    Box(
        Modifier.matchParentSize().background(
            Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.35f), StvrColors.Surface)),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(12.dp),
        )
    }
}

/**
 * Karta 16:9 s výrazným stavom výberu (zväčšenie a biely rámik) a textom pod ňou.
 * [onFocus] sa volá, keď kartu vyberie ovládač (aktualizuje náhľad hore).
 */
@Composable
fun MediaCard(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    width: Dp = 228.dp,
    onFocus: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    cardModifier: Modifier = Modifier,
    image: @Composable BoxScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier.then(if (width == Dp.Unspecified) Modifier.fillMaxWidth() else Modifier.width(width))) {
        Card(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = cardModifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocus()
                },
            shape = CardDefaults.shape(CardShape),
            colors = CardDefaults.colors(containerColor = StvrColors.SurfaceVariant),
            scale = CardDefaults.scale(focusedScale = 1.06f),
            border = CardDefaults.border(
                focusedBorder = Border(BorderStroke(3.dp, StvrColors.Focus), shape = CardShape),
            ),
        ) {
            Box(Modifier.fillMaxSize().clip(CardShape), content = image)
        }
        if (title.isNotEmpty()) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (focused) StvrColors.TextPrimary else StvrColors.TextSecondary,
                fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp, start = 2.dp),
            )
        }
        if (subtitle.isNotEmpty()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = StvrColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp, start = 2.dp),
            )
        }
    }
}

/**
 * Karta relácie. [modifier] patrí samotnej karte (napr. focusRequester).
 * Dlhé stlačenie OK ([onLongClick]) pridá/odoberie reláciu z obľúbených, [favorite] ukáže hviezdičku.
 */
@Composable
fun ShowCard(
    title: String,
    image: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocus: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    favorite: Boolean = false,
    width: Dp = 228.dp,
    subtitle: String = "",
) {
    MediaCard(
        title = title, subtitle = subtitle, onClick = onClick, onFocus = onFocus, width = width,
        onLongClick = onLongClick, cardModifier = modifier,
    ) {
        CardImage(image, title, Modifier.fillMaxSize())
        if (favorite) FavoriteBadge(Modifier.align(Alignment.TopEnd).padding(8.dp))
    }
}

/** Hviezdička na karte obľúbenej relácie. */
@Composable
fun FavoriteBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(28.dp)
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50)),
        contentAlignment = Alignment.Center,
    ) {
        Text("★", color = StvrColors.Favorite, style = MaterialTheme.typography.titleSmall)
    }
}

/**
 * Karta živého kanála: obrázok programu, štítok NAŽIVO, názov kanála a priebeh programu.
 * [progress] je 0–1, alebo null mimo vysielania.
 */
@Composable
fun LiveCard(
    channel: String,
    program: String,
    time: String,
    image: String,
    progress: Float?,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MediaCard(title = program, subtitle = time, onClick = onClick, onFocus = onFocus, cardModifier = modifier) {
        CardImage(image, channel, Modifier.fillMaxSize())
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)),
            ),
        )
        Box(Modifier.align(Alignment.TopStart).padding(8.dp)) { LiveBadge() }
        Text(
            channel,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 12.dp),
        )
        if (progress != null) ProgressBar(progress, StvrColors.Live, Modifier.align(Alignment.BottomStart))
    }
}

/** Tenký pásik priebehu na spodnom okraji karty, [progress] 0–1. */
@Composable
fun ProgressBar(progress: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.25f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(color))
    }
}

/**
 * Karta uloženej epizódy (Pokračovať v pozeraní, Pozrieť neskôr): názov relácie,
 * dátum vysielania a priebeh pozerania.
 */
@Composable
fun EpisodeCard(
    episode: SavedEpisode,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MediaCard(
        title = episode.showTitle.ifEmpty { episode.title },
        subtitle = listOf(formatDate(episode.date), episode.title.takeIf { it != episode.showTitle }.orEmpty())
            .filter { it.isNotEmpty() }.joinToString("  ·  "),
        onClick = onClick,
        onFocus = onFocus,
        onLongClick = onLongClick,
        cardModifier = modifier,
    ) {
        CardImage(episode.image, episode.showTitle, Modifier.fillMaxSize())
        episode.progress?.let { ProgressBar(it, StvrColors.Primary, Modifier.align(Alignment.BottomStart)) }
    }
}

/** Štítok na karte epizódy v Pozrieť neskôr. */
@Composable
fun WatchLaterBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .background(StvrColors.Primary, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Dlaždica žánru: farebný prechod a názov. */
@Composable
fun GenreTile(title: String, onClick: () -> Unit, onFocus: () -> Unit = {}, width: Dp = 180.dp) {
    MediaCard(title = "", onClick = onClick, onFocus = onFocus, width = width) {
        val accent = StvrColors.accentFor(title)
        Box(
            Modifier.matchParentSize().background(
                Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.55f), Color(0xFF11131A))),
            ),
            contentAlignment = Alignment.BottomStart,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 2,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

/** Karta na konci riadku alebo mriežky: „Zobraziť všetko“ alebo načítanie ďalšej stránky. */
@Composable
fun MoreCard(text: String, onClick: () -> Unit, width: Dp = 228.dp, onFocus: () -> Unit = {}) {
    MediaCard(title = "", onClick = onClick, onFocus = onFocus, width = width) {
        Box(Modifier.matchParentSize().background(StvrColors.Surface), contentAlignment = Alignment.Center) {
            Text("$text  →", style = MaterialTheme.typography.titleSmall, color = StvrColors.TextPrimary)
        }
    }
}

// ---------------------------------------------------------------- focus ---

/**
 * FocusRequester pre položku, ktorá má byť vybraná po otvorení obrazovky.
 * Položky lazy zoznamov vznikajú až pri rozložení, preto sa výber skúša niekoľko snímok,
 * kým [ready] je true (napr. keď sú načítané dáta).
 */
@Composable
fun rememberInitialFocus(ready: Boolean = true): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        repeat(30) {
            val result = runCatching { requester.requestFocus() }
            if (result.isSuccess && result.getOrNull() != false) return@LaunchedEffect
            withFrameNanos { }
        }
    }
    return requester
}

// --------------------------------------------------------------- riadky ---

/**
 * Posúvanie zoznamu za vybranou položkou ako na Google TV: vybraný riadok (mriežka)
 * sa zarovná [pivot] od horného okraja, takže je vidieť celý aj s nadpisom.
 */
@OptIn(ExperimentalFoundationApi::class)
class PivotBringIntoViewSpec(private val pivot: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        offset - pivot
}

/** Vodorovné posúvanie: vybraná karta ostane celá viditeľná a [padding] od okraja. */
@OptIn(ExperimentalFoundationApi::class)
class PaddedBringIntoViewSpec(private val padding: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val start = offset - padding
        val end = offset + size - (containerSize - padding)
        return when {
            start < 0 -> start
            end > 0 -> minOf(end, start)
            else -> 0f
        }
    }
}

/** Zoznam alebo mriežka, ktorá vybraný riadok posunie [pivot] od horného okraja. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PivotScrolling(pivot: Dp, content: @Composable () -> Unit) {
    val px = with(LocalDensity.current) { pivot.toPx() }
    val spec = remember(px) { PivotBringIntoViewSpec(px) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

/** Riadok s nadpisom a vodorovne posúvateľnými kartami. */
@OptIn(ExperimentalFoundationApi::class)
fun LazyListScope.cardRow(key: String, title: String, content: LazyListScope.() -> Unit) {
    item(key = key) {
        Column(Modifier.padding(bottom = 8.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = StvrColors.TextPrimary,
                modifier = Modifier.padding(start = ScreenPadding, bottom = 2.dp),
            )
            val px = with(LocalDensity.current) { (ScreenPadding - 8.dp).toPx() }
            val spec = remember(px) { PaddedBringIntoViewSpec(px) }
            CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    content = content,
                )
            }
        }
    }
}

/** Vodorovný rad štítkov ([Chip]) zarovnaný s obsahom, vybraný štítok ostane celý viditeľný. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChipRow(content: LazyListScope.() -> Unit) {
    val px = with(LocalDensity.current) { (ScreenPadding - 8.dp).toPx() }
    val spec = remember(px) { PaddedBringIntoViewSpec(px) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/** Malé tlačidlo-štítok (podžánre, dni kalendára, písmená). [selected] ho zvýrazní modrou. */
@Composable
fun Chip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false) {
    androidx.tv.material3.Surface(
        onClick = onClick,
        modifier = modifier,
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = if (selected) StvrColors.Primary else StvrColors.SurfaceVariant,
            contentColor = if (selected) Color.White else StvrColors.TextPrimary,
            focusedContainerColor = StvrColors.TextPrimary,
            focusedContentColor = StvrColors.Background,
        ),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.widthIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            textAlign = TextAlign.Center,
        )
    }
}
