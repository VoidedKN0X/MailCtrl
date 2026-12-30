package com.vknxworks.mailctrl.ui.message

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.SystemClock
import android.text.Html
import android.text.style.URLSpan
import android.view.ContextThemeWrapper
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.vknxworks.mailctrl.R
import com.vknxworks.mailctrl.mail.CID
import com.vknxworks.mailctrl.mail.cidNames
import com.vknxworks.mailctrl.ui.theme.CtrlColors
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Makes an HTML message safe to show:
 * - pictures inside the message (cid:) become the data that was downloaded with it;
 * - a Content-Security-Policy allows no scripts, frames, forms or plugins at all, and nothing from the internet
 *   unless [remote] (pictures, styles and fonts only, even then);
 * - a light page style keeps text readable and pictures within the screen;
 * - with [dark], the whole message is shown with its colours turned around (light text on a dark page) and its
 *   pictures turned back, so they look as they were. Done with a style only: still no scripts;
 * - no drawings (SVG) and none of the styles in [COSTLY]: a few kilobytes of them can keep the phone busy for ever.
 *   A message that hides such a thing behind odd spelling, or gives one style thousands of values, is shown without
 *   its own styles and pictures.
 */
fun prepareHtml(whole: String, inlineImages: Map<String, String>, remote: Boolean, dark: Boolean = false): String {
    val photos = ArrayList<String>()
    val html = withoutPhotos(whole, photos)
    val hides = ENDLESS.containsMatchIn(html) || hidesCostly(html)
    // Marks the app's own styles; a new one each time, so that a message can't know it.
    val ours = UUID.randomUUID().toString()
    // A <meta http-equiv="refresh"> would make the page try to go somewhere by itself: it's removed.
    val calm = META_REFRESH.replace(html, "").replace(SVG_TAG, "$1x-svg").replace(SVG_DATA, "data:,").replace(COSTLY, "$1$NOT")
    val withInline = CID.replace(calm) { m ->
        cidNames(m.groupValues[1]).firstNotNullOfOrNull { name -> inlineImages[name]?.takeUnless { SVG_DATA.containsMatchIn(it.take(64)) } } ?: "data:,"
    }
    val net = if (remote) " https: http:" else ""
    val own = if (hides) "img-src 'none'; style-src 'nonce-$ours'" else "img-src data:$net; style-src 'unsafe-inline'$net"
    val csp = "default-src 'none'; $own; font-src data:$net; " +
        "script-src 'none'; object-src 'none'; frame-src 'none'; child-src 'none'; form-action 'none'; base-uri 'none'; media-src 'none'; connect-src 'none'"
    val head = """
        <!doctype html>
        <meta charset="utf-8">
        <meta http-equiv="Content-Security-Policy" content="$csp">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <meta name="referrer" content="no-referrer">
        <style nonce="$ours">
          html, body { margin: 0; padding: 0; background: #ffffff; color: #111111; }
          body { padding: 14px 16px; font-family: sans-serif; font-size: 15px; line-height: 1.45; overflow-wrap: anywhere; word-wrap: break-word; }
          img { max-width: 100% !important; height: auto !important; }
          pre { white-space: pre-wrap; }
          blockquote { margin: 0 0 0 8px; padding-left: 10px; border-left: 3px solid #cccccc; color: #444444; }
          a { color: #5b2fc9; }
        </style>
    """.trimIndent()
    return head + (if (dark) "\n" + darkStyle(ours) else "") + "\n" + withPhotos(withInline, photos)
}

/**
 * [html] without the photos written into it, which are nothing but letters and can be megabytes; they go to [photos].
 * Each leaves its beginning, its last letters and a mark no message can hold.
 * (Letter by letter: Android's own search for patterns takes seconds for this, or gives up.)
 */
fun withoutPhotos(html: String, photos: MutableList<String>): String {
    val text = html.replace(MARK, ' ')
    val out = StringBuilder()
    var from = 0
    var at = text.indexOf(BASE64, ignoreCase = true)
    while (at >= 0) {
        val start = at + BASE64.length
        var end = start
        while (end < text.length && (isPhotoLetter(text[end]) || text[end] == '\r' || text[end] == '\n')) end++
        // The last letters stay: they could be the name of a style, which has a ":" or "=" after it.
        var left = PHOTO_END
        var cut = end
        while (cut > start && left > 0) if (isPhotoLetter(text[--cut])) left--
        if (cut > start && PHOTO.containsMatchIn(text.substring(maxOf(from, at - 60), at))) {
            photos += text.substring(start, cut)
            out.append(text, from, start).append(MARK)
            from = cut
        }
        at = text.indexOf(BASE64, maxOf(end, start), ignoreCase = true)
    }
    return if (from == 0) text else out.append(text, from, text.length).toString()
}

private fun isPhotoLetter(c: Char) = c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '+' || c == '/'

private fun withPhotos(html: String, photos: List<String>): String {
    if (photos.isEmpty()) return html
    val out = StringBuilder(html.length + photos.sumOf { it.length })
    html.split(MARK).forEachIndexed { i, piece -> out.append(if (i == 0) "" else photos[i - 1]).append(piece) }
    return out.toString()
}

/** A character that stands for nothing in any text. */
private const val MARK = '\uFFFF'

private const val BASE64 = "base64,"
private const val PHOTO_END = 40

/** What stands before the letters of a picture inside a message, one that isn't a drawing. */
private val PHOTO = Regex("""(?i)data:\s*image/(?!svg)[a-z0-9.+-]{1,20};\s*$""")

/**
 * Dark messages: the message's own box (body) is drawn with every colour inverted and the hue turned back, so
 * white becomes black, dark text becomes light and colours keep their tint; pictures and videos get the same
 * filter once more, which puts them back as they were. The page behind it is black.
 */
private fun darkStyle(ours: String) = """
    <style nonce="$ours">
      html { background: #000000 !important; }
      body { background-color: #ffffff; filter: invert(1) hue-rotate(180deg); }
      img, video, picture, svg, object, embed { filter: invert(1) hue-rotate(180deg); }
      picture img { filter: none; }
    </style>
""".trimIndent()

/** A message's page made ready to show, or why there is none. */
sealed interface Ready {
    data class Page(val html: String) : Ready
    data object TooLarge : Ready
    data object TooSlow : Ready
}

/** [prepareHtml] away from the screen. [again]: the person asked once more, so it may take longer. */
suspend fun preparedHtml(html: String, inlineImages: Map<String, String>, remote: Boolean, dark: Boolean, again: Boolean): Ready {
    // Not a child of this: what doesn't come in time isn't waited for.
    val page = CoroutineScope(Dispatchers.Default).async {
        // (Photos don't count. A message has 6 MB of text at most: MessageReader.)
        if (html.length > HTML_MAX && withoutPhotos(html, ArrayList()).length > HTML_MAX) return@async Ready.TooLarge
        runCatching { Ready.Page(prepareHtml(html, inlineImages, remote, dark)) }.getOrDefault(Ready.TooLarge)
    }
    return withTimeoutOrNull(if (again) 10_000 else 3_000) { page.await() } ?: Ready.TooSlow
}

private const val HTML_MAX = 3_000_000

/** An SVG element: its name can only be written out like this. Under another name it draws nothing, and its text stays. */
private val SVG_TAG = Regex("""(?i)(</?)svg(?=[\s/>])""")

/** An SVG picture inside the message. */
private val SVG_DATA = Regex("""(?i)data:\s*image/svg\+xml[^"'\s)>]*""")

/**
 * Styles that make everything inside them be drawn once more, so that a few of them inside each other never end. Only
 * where a style can begin: in a link ("?q=filter:…") the same words stay as they are.
 */
private val COSTLY = Regex(
    """(?i)(?=[-mfbc])(?<=^|[\s;{}"']|\*/|style=)((?:-webkit-)?(?:mask(?:-image|-border|-border-source|-box-image|-box-image-source)?|filter|backdrop-filter|clip-path|box-reflect))(?=\s*+(?::|/\*))""",
)

/** One style with a very long value: a shadow or a background made of thousands. (Pictures have a ";" before they begin.) */
private val ENDLESS = Regex("""[a-zA-Z]\s*:[^;:{}"'<>]{4000}""")

/** After a style's name it makes it another, unknown one. It can't be seen, as such a word may also stand in the text. */
private const val NOT = "\u2060"

private val ENTITY = Regex("""(?i)&(?:#(\d{1,9})|#x([0-9a-f]{1,8})|(colon|tab|newline|semi|plus|sol|bsol|ast));?""")
private val NAMED = mapOf("colon" to ":", "tab" to "\t", "newline" to "\n", "semi" to ";", "plus" to "+", "sol" to "/", "bsol" to "\\", "ast" to "*")
private val CSS_ESCAPE = Regex("""\\(?:([0-9a-fA-F]{1,6})\s?|(.))""")
private val BREAKS = Regex("[\t\r\n]")

/** Whether there are more of these once letters written as numbers are read: nobody writes them so without a reason. */
private fun hidesCostly(html: String): Boolean {
    val entities = ENTITY.replace(html) { m ->
        val (dec, hex, name) = m.destructured
        (if (name.isEmpty()) letter(dec.toIntOrNull() ?: hex.toLongOrNull(16)?.toInt()) else NAMED[name.lowercase()]).orEmpty()
    }
    val plain = CSS_ESCAPE.replace(entities) { m -> letter(m.groupValues[1].toIntOrNull(16)) ?: m.groupValues[2] }
    // (An address may also have line breaks anywhere.)
    return COSTLY.findAll(plain).count() > COSTLY.findAll(html).count() || SVG_DATA.findAll(BREAKS.replace(plain, "")).count() > SVG_DATA.findAll(html).count()
}

private fun letter(code: Int?): String? = code?.takeIf { it in 1..0x10FFFF }?.let { String(Character.toChars(it)) }

/** <meta http-equiv="refresh" …>, which redirects the page without a tap. */
private val META_REFRESH = Regex("""(?is)<meta[^>]*http-equiv\s*=\s*["']?\s*refresh[^>]*>""")

/**
 * A WebView that can't run scripts, open files, reach other apps' content or (unless allowed) the internet, and
 * never navigates itself: every link tap goes to [onLink], which asks before opening it in the browser.
 *
 * A message can still be made so that the web view is never done drawing it. So while it is on the screen ([seen]) the
 * web view is asked for a sign of life; without one for [PATIENCE] its process is ended, and [instead] shows its text.
 */
@Composable
fun HtmlView(html: String, remote: Boolean, onLink: (String) -> Unit, modifier: Modifier = Modifier, dark: Boolean = false, seen: Boolean = true, instead: @Composable () -> Unit) {
    val link = rememberUpdatedState(onLink)
    // What the WebView shows now, so it only loads again when the page or the internet setting changes.
    val loaded = remember { arrayOfNulls<Pair<String, Boolean>>(1) }
    // Read on WebView's own background thread (shouldInterceptRequest), so not the view's tag.
    val allowNetwork = remember { AtomicBoolean(false) }
    // The page whose renderer crashed or was stopped by Android (a huge or broken message). Without handling
    // that, Android closes the whole app. The dead WebView is dropped and a notice is shown in its place.
    val crashed = remember { mutableStateOf<String?>(null) }
    val me = remember(html, remote) { LivePage() }
    if (crashed.value == html) {
        NoLayout(modifier, onRetry = { crashed.value = null; me.rounds = 0 }, instead)
        return
    }
    key(me.round.intValue) {
        LiveView(html, remote, link, modifier, dark, seen, me, loaded, allowNetwork) { crashed.value = it }
    }
}

/** One page of a message in its web view, as [WebProcess] knows it. */
private class LivePage {
    /** Goes up when the page is loaded once more, in a new web view. */
    val round = mutableIntStateOf(0)
    var rounds = 0

    /** It has been asked for a sign of life; it has given one with everything loaded. */
    var asked = false
    var answered = false
    var finished = false

    /** Loads only when no other page does, so that it's clear which one never ends. */
    var alone = false
    var hasTurn = false

    /** How high it was when it lost its process, and in a window how wide: kept, or what you read would jump to the top. */
    var height = 0
    var window = 0
}

/**
 * All web views of an app share one process: one page that never ends stops the others too, and when the process is ended
 * they are gone as well. So this finds out which page it was, and lets the others load again. (Main thread only.)
 */
private object WebProcess {
    val pages = HashSet<LivePage>()
    val turn = Mutex()
    private var guilty: Set<LivePage> = emptySet()
    private var endedAt = Long.MIN_VALUE / 2

    /** A page was left before it gave a sign of life: it may still be what keeps the process busy. */
    var leftBusy = false

    /** Ends the process because [page] gave no sign of life; [sure]: it's that one. */
    fun end(web: WebView, page: LivePage, sure: Boolean) {
        // (Also one out of sight, which is never asked: it loads too.)
        val silent = pages.filter { !it.answered }
        guilty = when {
            sure -> setOf(page)
            // Another one may be the first to notice it.
            pages.any { it.hasTurn } -> pages.filter { it.hasTurn }.toSet()
            leftBusy -> emptySet()
            silent.size == 1 -> silent.toSet()
            pages.size == 1 -> setOf(page)
            else -> emptySet()
        }
        // Not known: from now on one after the other.
        if (guilty.isEmpty()) pages.forEach { it.alone = true }
        leftBusy = false
        endedAt = SystemClock.elapsedRealtime()
        web.webViewRenderProcess?.terminate()
    }

    /** Whether [page], now without a process, did nothing wrong and may load again. */
    fun innocent(page: LivePage): Boolean = SystemClock.elapsedRealtime() - endedAt < 5_000 && page !in guilty && page.rounds < 3
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LiveView(
    html: String, remote: Boolean, link: State<(String) -> Unit>, modifier: Modifier, dark: Boolean, seen: Boolean,
    me: LivePage, loaded: Array<Pair<String, Boolean>?>, allowNetwork: AtomicBoolean, onGone: (String) -> Unit,
) {
    val view = remember { mutableStateOf<WebView?>(null) }
    // The web view stays when its page is loaded anew (pictures let in, dark mode): what it reports is about this one.
    val now = rememberUpdatedState(me)
    // Asked, and no answer yet; and when that was.
    val waiting = remember { mutableStateOf(true) }
    val asked = remember { longArrayOf(Long.MAX_VALUE) }
    val width = LocalWindowInfo.current.containerSize.width
    val window = rememberUpdatedState(width)
    val least = if (me.window == width) with(LocalDensity.current) { me.height.toDp() } else 0.dp
    val here = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    fun load(web: WebView) {
        val page = html to remote
        if (loaded[0] == page) return
        loaded[0] = page
        me.finished = false
        me.answered = false
        allowNetwork.set(remote)
        web.settings.blockNetworkImage = !remote
        web.settings.blockNetworkLoads = !remote
        // What shows before the page is drawn, and around it: no white flash in dark mode.
        web.setBackgroundColor(if (dark) Color.BLACK else Color.WHITE)
        web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    }
    if (here && seen) {
        LaunchedEffect(view.value, html, remote) {
            val web = view.value ?: return@LaunchedEffect
            // False: no sign of life. onRenderProcessGone does the rest.
            suspend fun alive(): Boolean {
                val done = me.finished
                waiting.value = true
                asked[0] = SystemClock.elapsedRealtime()
                me.asked = true
                if (withTimeoutOrNull(PATIENCE) { web.drawn() } == null) {
                    WebProcess.end(web, me, sure = false)
                    return false
                }
                waiting.value = false
                if (done) me.answered = true
                return true
            }
            if (me.alone) {
                WebProcess.turn.withLock {
                    me.hasTurn = true
                    try {
                        load(web)
                        // (A picture from the internet may take long: that keeps nobody waiting.)
                        val until = SystemClock.elapsedRealtime() + PATIENCE / 2
                        while (!me.answered && SystemClock.elapsedRealtime() < until) {
                            if (!alive()) return@LaunchedEffect
                            delay(200)
                        }
                    } finally {
                        me.hasTurn = false
                    }
                }
            }
            while (alive()) delay(if (me.answered) ASK_AGAIN else ASK_AGAIN / 5)
        }
    }
    DisposableEffect(me) {
        WebProcess.pages += me
        onDispose { WebProcess.pages -= me }
    }
    AndroidView(
        // While the page fades out Android draws it in a layer, and with a web view that doesn't answer in there its own
        // drawing code can end the app.
        modifier = modifier.heightIn(min = least).drawWithContent { if (here || !waiting.value) drawContent() },
        factory = { ctx ->
            // The page is always light, and turned around by this app in dark mode: a message must not turn around too.
            WebView(ContextThemeWrapper(ctx, android.R.style.Theme_DeviceDefault_Light)).apply {
                view.value = this
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                // (Also while it waits for its turn to load.)
                setBackgroundColor(if (dark) Color.BLACK else Color.WHITE)
                isVerticalScrollBarEnabled = false
                settings.apply {
                    javaScriptEnabled = false
                    javaScriptCanOpenWindowsAutomatically = false
                    allowFileAccess = false
                    allowContentAccess = false
                    domStorageEnabled = false
                    setGeolocationEnabled(false)
                    setSupportMultipleWindows(false)
                    // No look-ups of links with an online service while you read.
                    safeBrowsingEnabled = false
                    mediaPlaybackRequiresUserGesture = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    loadsImagesAutomatically = true
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    textZoom = 100
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    // Nothing from the internet until update() says it's allowed.
                    blockNetworkImage = true
                    blockNetworkLoads = true
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val url = request?.url?.toString() ?: return true
                        // Only a real tap asks to open a link; anything the page does by itself is just dropped.
                        if (request.hasGesture()) link.value(url)
                        return true
                    }

                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                        val scheme = request?.url?.scheme?.lowercase()
                        // Belt and braces next to blockNetworkLoads: nothing from the internet unless allowed.
                        val allowed = when (scheme) {
                            "data" -> true
                            "http", "https" -> allowNetwork.get()
                            else -> false
                        }
                        return if (allowed) null else WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        now.value.finished = true
                    }

                    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                        // This view can't be used again: remember which page it was, so it leaves the screen
                        // (and is destroyed in onRelease) and a new view loads the page if you tap Retry, or at once
                        // if it only shared the process with another page that never ended.
                        val page = loaded[0]?.first ?: ""
                        loaded[0] = null
                        val it = now.value
                        if (WebProcess.innocent(it)) {
                            it.height = view?.height ?: 0
                            it.window = window.value
                            it.rounds++
                            it.asked = false
                            it.answered = false
                            it.round.intValue++
                        } else {
                            onGone(page)
                        }
                        // Handled: Android would close the app otherwise.
                        return true
                    }
                }
            }
        },
        update = { view -> if (!me.alone) load(view) },
        onRelease = {
            // One that is still busy would keep the processor busy too. (Not at once: all web views share one process.)
            if (waiting.value && me.asked && loaded[0] != null) {
                if (SystemClock.elapsedRealtime() - asked[0] > BUSY) WebProcess.end(it, me, sure = true) else WebProcess.leftBusy = true
            }
            it.destroy()
        },
    )
}

/** In place of a message's layout: why, and its text. */
@Composable
fun NoLayout(modifier: Modifier, onRetry: (() -> Unit)?, instead: @Composable () -> Unit) {
    Column(modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(stringResource(R.string.html_crashed), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
        if (onRetry != null) TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        Spacer(Modifier.height(8.dp))
        instead()
    }
}

/** Comes back once what is loaded now has been drawn. */
private suspend fun WebView.drawn() = suspendCancellableCoroutine { c ->
    postVisualStateCallback(0, object : WebView.VisualStateCallback() {
        override fun onComplete(requestId: Long) {
            if (c.isActive) c.resume(Unit)
        }
    })
}

/** A large newsletter on an old phone needs a second or two for its first answer; only what never ends needs this long. */
private const val PATIENCE = 20_000L
private const val ASK_AGAIN = 5_000L
private const val BUSY = 3_000L

/** The words of a message's HTML with the addresses of its links, for when its layout can't be shown. */
fun htmlWords(html: String): String {
    val page = Html.fromHtml(html.take(WORDS_MAX).replace(NO_WORDS, " "), Html.FROM_HTML_MODE_COMPACT)
    val out = StringBuilder(page)
    for (link in page.getSpans(0, page.length, URLSpan::class.java).sortedByDescending(page::getSpanEnd)) {
        val url = link.url.orEmpty().removePrefix("mailto:")
        val (from, to) = page.getSpanStart(link) to page.getSpanEnd(link)
        if (LINK.matches(link.url.orEmpty()) && url !in page.substring(from, to)) out.insert(to, " $url ")
    }
    return out.toString().replace("\uFFFC", "").replace(EMPTY_LINES, "\n\n").trim()
}

private const val WORDS_MAX = 300_000
private val LINK = Regex("(?i)(https?|mailto):.*")
private val EMPTY_LINES = Regex("\\n\\s*\\n")

/** Parts of a page that are never read. */
private val NO_WORDS = Regex("""(?is)<(style|title|script)\b.*?(?:</\1\s*>|\z)|<!--.*?(?:-->|\z)""")
