package dev.galih.vidriftplayer.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.galih.vidriftplayer.data.EmbedParseResult
import dev.galih.vidriftplayer.data.EmbedUrlParser
import dev.galih.vidriftplayer.data.MediaKind
import dev.galih.vidriftplayer.data.PlaybackSession
import dev.galih.vidriftplayer.data.PlaybackTarget
import dev.galih.vidriftplayer.data.PlaybackUrls
import dev.galih.vidriftplayer.data.PlayerEvent
import dev.galih.vidriftplayer.data.WatchRepository
import dev.galih.vidriftplayer.data.encodeQueryValue
import org.json.JSONObject

/**
 * Full-screen host for the Vidrift iframe.
 *
 * The WebView loads a small local asset page from an HTTPS origin. That page
 * embeds the Vidrift player and forwards its postMessage events to native code
 * through a WebMessageListener scoped to the local origin only. The untrusted
 * iframe never gets a JavaScript bridge object.
 */
class PlayerActivity : ComponentActivity() {

    private var webView: WebView? = null
    private var session: PlaybackSession? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var leaving = false
    private var remoteFirst = false
    private var playerPaused: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        // Android TV reports UI_MODE_TYPE_TELEVISION. Generic TV boxes sometimes
        // boot in normal UI mode, so a missing touchscreen also opts into remote keys.
        val isTelevision =
            (resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
                Configuration.UI_MODE_TYPE_TELEVISION
        remoteFirst = isTelevision ||
            !packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)

        val target = readTarget() ?: run {
            Toast.makeText(this, "This player link is not valid.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val initialKey = intent.getStringExtra(EXTRA_INITIAL_KEY)?.takeIf { it.isNotBlank() }
            ?: target.knownKey
        val resumeAt = intent.getDoubleExtra(EXTRA_RESUME_AT, 0.0)
            .takeIf { it.isFinite() && it > 0.0 } ?: 0.0

        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            Toast.makeText(
                this,
                "Please update Android System WebView to use the player.",
                Toast.LENGTH_LONG
            ).show()
            finish()
            return
        }

        val repository = WatchRepository(this)
        val initialDuration = initialKey?.let { repository.find(it)?.duration } ?: 0.0
        session = PlaybackSession(
            store = repository,
            initialBaseUrl = target.baseUrl,
            initialTitle = target.title,
            initialSubtitle = target.subtitle,
            kind = target.kind,
            initialKey = initialKey,
            initialDuration = initialDuration
        )

        configureWindow()

        val player = buildWebView()
        webView = player
        setContentView(player)

        val playbackUrl = PlaybackUrls.forPlayer(target.baseUrl)
        val pageUrl = buildString {
            append("https://").append(APP_HOST).append("/assets/player.html")
            append("?src=").append(encodeQueryValue(playbackUrl))
            if (resumeAt > 0.0) append("&resume=").append(resumeAt)
        }
        player.loadUrl(pageUrl)
        player.requestFocus()

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    leavePlayer()
                }
            }
        )

        hideSystemBars()
    }

    private fun readTarget(): PlaybackTarget? {
        val baseUrl = intent.getStringExtra(EXTRA_BASE_URL) ?: return null
        val kind = intent.getStringExtra(EXTRA_KIND)
            ?.let { value -> runCatching { MediaKind.valueOf(value) }.getOrNull() }
            ?: return null
        val parsed = EmbedUrlParser.parse(baseUrl)
        if (parsed !is EmbedParseResult.Success) return null
        val season = intent.getIntExtra(EXTRA_SEASON, -1).takeIf { it >= 0 }
        val episode = intent.getIntExtra(EXTRA_EPISODE, -1).takeIf { it >= 0 }
        return PlaybackTarget(
            baseUrl = parsed.target.baseUrl,
            title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: parsed.target.title,
            subtitle = intent.getStringExtra(EXTRA_SUBTITLE)?.takeIf { it.isNotBlank() } ?: parsed.target.subtitle,
            kind = kind,
            externalId = intent.getStringExtra(EXTRA_EXTERNAL_ID) ?: parsed.target.externalId,
            season = season,
            episode = episode,
            knownKey = parsed.target.knownKey
        )
    }

    private fun configureWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildWebView(): WebView {
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            WebView.setWebContentsDebuggingEnabled(true)
        }

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        val view = PlayerWebView(this).apply {
            setBackgroundColor(Color.BLACK)
            overScrollMode = WebView.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            isFocusable = true
            isFocusableInTouchMode = true

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                @Suppress("DEPRECATION")
                mediaPlaybackRequiresUserGesture = false
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = WebSettings.LOAD_DEFAULT
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
                textZoom = 100
            }

            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val url = request?.url ?: return null
                    return assetLoader.shouldInterceptRequest(url)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val requestUrl = request?.url ?: return false
                    if (requestUrl.host.equals(APP_HOST, ignoreCase = true)) return false
                    if (request.isForMainFrame) {
                        openExternally(requestUrl)
                        return true
                    }
                    return false
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        Toast.makeText(
                            this@PlayerActivity,
                            "The player could not be loaded.",
                            Toast.LENGTH_LONG
                        ).show()
                        finish()
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    Toast.makeText(
                        this@PlayerActivity,
                        "The player stopped unexpectedly. Please open it again.",
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                    return true
                }
            }
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(view, true)
        }

        // onCreate already refused to open the player without this feature; the
        // guard here also keeps the static API contract explicit.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            // Only frames whose origin matches APP_ORIGIN receive this bridge
            // object. The cross-origin Vidrift iframe therefore never sees it.
            WebViewCompat.addWebMessageListener(
                view,
                BRIDGE_NAME,
                setOf(APP_ORIGIN),
                object : WebViewCompat.WebMessageListener {
                    override fun onPostMessage(
                        webView: WebView,
                        message: WebMessageCompat,
                        sourceOrigin: Uri,
                        isMainFrame: Boolean,
                        replyProxy: JavaScriptReplyProxy
                    ) {
                        if (!isMainFrame) return
                        if (sourceOrigin.toString() != APP_ORIGIN) return
                        handleBridgeMessage(message.data ?: return)
                    }
                }
            )
        }
        return view
    }

    private fun handleBridgeMessage(raw: String) {
        if (isFinishing || isDestroyed) return
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return
        when (root.optString("kind")) {
            "page-error" -> {
                val message = root.optString("message", "This player link could not be loaded.")
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                finish()
            }

            "player-event" -> {
                val eventJson = root.optJSONObject("event") ?: return
                val event = runCatching { PlayerEvent.fromJson(eventJson) }.getOrNull() ?: return
                when (event.type) {
                    "vidrift:paused", "vidrift:ended" -> playerPaused = true
                    "vidrift:unpaused" -> playerPaused = false
                    "vidrift:state" -> event.paused?.let { playerPaused = it }
                }
                val shouldClose = session?.onEvent(event) ?: false
                if (shouldClose) finish()
            }
        }
    }

    /**
     * On TV boxes WebView would otherwise swallow D-pad events. The focused
     * PlayerWebView intercepts the remote mapping before its own handling; all
     * other keys (Back, Up/Down, volume, mouse clicks) keep their normal path.
     */
    private inner class PlayerWebView(context: Context) : WebView(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (remoteFirst) {
                val action = RemoteKeys.action(event.keyCode, event.action, event.repeatCount)
                if (action != null) {
                    if (event.action == KeyEvent.ACTION_DOWN) executeRemoteAction(action)
                    return true
                }
            }
            return super.dispatchKeyEvent(event)
        }
    }

    private fun executeRemoteAction(action: RemoteAction) {
        when (action) {
            RemoteAction.TogglePlayback -> togglePlayback()
            RemoteAction.Consume -> Unit
            is RemoteAction.Send -> sendPlayerCommand(action.type, action.fieldsJson)
        }
    }

    private fun togglePlayback() {
        // Assume the opposite state right away so quick double-presses stay in sync
        // even before the iframe's next paused/unpaused event comes back.
        val shouldPause = playerPaused != true
        playerPaused = shouldPause
        sendPlayerCommand(if (shouldPause) "vidrift:pause" else "vidrift:play")
    }

    private fun sendPlayerCommand(type: String, fieldsJson: String = "{}") {
        if (type != "vidrift:play" && type != "vidrift:pause" && type != "vidrift:skip") return
        webView?.evaluateJavascript(
            "window.vidRiftCommand && window.vidRiftCommand('$type', $fieldsJson);",
            null
        )
    }

    private fun openExternally(uri: Uri) {
        if (uri.scheme != "http" && uri.scheme != "https") return
        runCatching {
            startActivity(
                Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
            )
        }
    }

    /**
     * The in-player back arrow sends `vidrift:exit`, which closes immediately.
     * For the system Back gesture, ask the player to pause first so the exact
     * paused time is reported before the activity closes.
     */
    private fun leavePlayer() {
        if (leaving || isFinishing) return
        leaving = true
        webView?.evaluateJavascript("window.vidRiftPause && window.vidRiftPause();", null)
        mainHandler.postDelayed(
            {
                if (!isFinishing && !isDestroyed) finish()
            },
            EXIT_GRACE_MS
        )
    }

    override fun onStart() {
        super.onStart()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        webView?.let {
            it.onResume()
            it.resumeTimers()
        }
        hideSystemBars()
    }

    override fun onStop() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        webView?.let {
            it.onPause()
            it.pauseTimers()
        }
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        webView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.stopLoading()
            view.destroy()
        }
        webView = null
        session = null
        super.onDestroy()
    }

    companion object {
        private const val APP_HOST = "appassets.androidplatform.net"
        private const val APP_ORIGIN = "https://$APP_HOST"
        private const val BRIDGE_NAME = "VidRiftBridge"
        private const val EXIT_GRACE_MS = 180L

        private const val EXTRA_BASE_URL = "base_url"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_SUBTITLE = "subtitle"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_EXTERNAL_ID = "external_id"
        private const val EXTRA_SEASON = "season"
        private const val EXTRA_EPISODE = "episode"
        private const val EXTRA_INITIAL_KEY = "initial_key"
        private const val EXTRA_RESUME_AT = "resume_at"

        fun createIntent(
            context: Context,
            target: PlaybackTarget,
            initialKey: String?,
            resumeAt: Double
        ): Intent = Intent(context, PlayerActivity::class.java).apply {
            putExtra(EXTRA_BASE_URL, target.baseUrl)
            putExtra(EXTRA_TITLE, target.title)
            putExtra(EXTRA_SUBTITLE, target.subtitle)
            putExtra(EXTRA_KIND, target.kind.name)
            putExtra(EXTRA_EXTERNAL_ID, target.externalId)
            putExtra(EXTRA_SEASON, target.season ?: -1)
            putExtra(EXTRA_EPISODE, target.episode ?: -1)
            putExtra(EXTRA_INITIAL_KEY, initialKey)
            putExtra(EXTRA_RESUME_AT, resumeAt)
        }
    }
}
