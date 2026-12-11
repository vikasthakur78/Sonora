package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.YouTubeApiService
import com.example.data.YouTubeMusicAccountStore
import com.example.data.YtmAccountProfile
import com.example.data.YtmAccountSession
import com.example.ui.components.GlassSurface
import com.example.ui.components.LiquidPillButton
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme

private const val YTM_SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com%2F&service=youtube"

private val EXACT_ALLOWED_YTM_HOSTS = setOf(
    "accounts.google.com",
    "accounts.youtube.com",
    "music.youtube.com",
    "www.youtube.com",
    "m.youtube.com",
    "myaccount.google.com",
    "consent.google.com",
    "gds.google.com",
    "ogs.google.com"
)

private val REGIONAL_GOOGLE_ACCOUNTS_HOST_REGEX =
    Regex("""^accounts\.google(\.[a-z]{2,3}){1,2}$""")

internal fun isAllowedYtmSignInUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase()?.trim() ?: return false
    return host in EXACT_ALLOWED_YTM_HOSTS || REGIONAL_GOOGLE_ACCOUNTS_HOST_REGEX.matches(host)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeMusicSignInDialog(
    resetCookiesBeforeStart: Boolean = false,
    onDismiss: () -> Unit,
    onCookiesCaptured: (cookieHeader: String, sapisid: String) -> Unit
) {
    val glass = SonoraTheme.glassColors
    var pageProgress by remember { mutableIntStateOf(0) }
    var currentUrl by remember { mutableStateOf(YTM_SIGN_IN_URL) }
    var statusMessage by remember { mutableStateOf("Sign in with the Google & channel profile you use on YouTube Music.") }
    var hasSyncedOnce by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun checkAndCaptureCookies(forceMessageOnMissing: Boolean): Boolean {
        val cm = CookieManager.getInstance()
        val ytmCookies = cm.getCookie("https://music.youtube.com").orEmpty()
        val ytCookies = cm.getCookie("https://www.youtube.com").orEmpty()
        val merged = YouTubeMusicAccountStore.mergeCookieHeaders(ytmCookies, ytCookies)
        val sapisid = YouTubeApiService.extractSapisidFromCookie(merged)
        return if (!sapisid.isNullOrBlank()) {
            if (!hasSyncedOnce || forceMessageOnMissing) {
                hasSyncedOnce = true
                runCatching { cm.flush() }
                onCookiesCaptured(merged, sapisid)
            }
            true
        } else {
            if (forceMessageOnMissing) {
                statusMessage = "Finish signing in until YouTube Music loads, then tap Sync Profile."
            }
            false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = glass.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
            ) {
                // Header bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("ytm_webview_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = glass.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "YouTube Music Account",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    LiquidPillButton(
                        text = "ANOTHER",
                        leadingIcon = Icons.Rounded.Refresh,
                        onClick = {
                            hasSyncedOnce = false
                            statusMessage = "Sign in with another YouTube Music account."
                            runCatching {
                                val cm = CookieManager.getInstance()
                                cm.removeAllCookies {
                                    cm.flush()
                                    webViewRef?.loadUrl(YTM_SIGN_IN_URL)
                                }
                            }
                        },
                        modifier = Modifier.testTag("ytm_webview_switch_account_button")
                    )
                }

                if (pageProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { pageProgress / 100f },
                        color = SonoraCrimson,
                        trackColor = glass.divider,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    HorizontalDivider(color = glass.divider)
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            WebView(ctx).apply {
                                webViewRef = this
                                cm.setAcceptThirdPartyCookies(this, true)
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    @Suppress("DEPRECATION")
                                    saveFormData = false
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        pageProgress = newProgress
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val target = request?.url?.toString()
                                        if (!isAllowedYtmSignInUrl(target)) {
                                            statusMessage = "Blocked navigation outside Google / YouTube Music."
                                            return true
                                        }
                                        return false
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        if (!url.isNullOrBlank()) currentUrl = url
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (!url.isNullOrBlank()) currentUrl = url
                                        val isOnMusic = url?.startsWith("https://music.youtube.com") == true
                                        if (isOnMusic) {
                                            checkAndCaptureCookies(forceMessageOnMissing = false)
                                        }
                                    }
                                }
                                if (resetCookiesBeforeStart) {
                                    cm.removeAllCookies {
                                        cm.flush()
                                        loadUrl(YTM_SIGN_IN_URL)
                                    }
                                } else {
                                    loadUrl(YTM_SIGN_IN_URL)
                                }
                            }
                        }
                    )
                }

                HorizontalDivider(color = glass.divider)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (currentUrl.startsWith("https://music.youtube.com")) {
                            "Signed into YouTube Music — tap Sync if needed"
                        } else {
                            "Complete sign-in above to sync your profile"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Button(
                        onClick = { checkAndCaptureCookies(forceMessageOnMissing = true) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SonoraCrimson,
                            contentColor = Color.White
                        ),
                        shape = CircleShape,
                        modifier = Modifier.testTag("ytm_webview_sync_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync Profile", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }
}

@Composable
fun YtmProfilePickerDialog(
    session: YtmAccountSession,
    onDismiss: () -> Unit,
    onSelectProfile: (YtmAccountProfile) -> Unit,
    onSignInAnotherAccount: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    val profiles = remember(session) {
        session.availableProfiles.ifEmpty {
            listOfNotNull(session.activeProfile)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glass.elevated,
        titleContentColor = glass.textPrimary,
        textContentColor = glass.textSecondary,
        title = {
            Text("Choose YouTube Music Profile", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Select the channel or profile you use on YouTube Music so your name, photo, recommendations, and playlists stay synced.",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(profiles) { profile ->
                        val isActive = (session.activeProfile?.pageId != null &&
                            session.activeProfile.pageId == profile.pageId) ||
                            (session.activeProfile?.pageId == null &&
                                session.activeProfile?.name == profile.name &&
                                session.activeProfile.handle == profile.handle)
                        GlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            tintAlpha = if (isActive) 0.18f else 0.08f,
                            borderHighlight = isActive,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    onSelectProfile(profile)
                                    onDismiss()
                                }
                                .testTag("ytm_profile_option_${profile.pageId ?: profile.name}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = glass.chipFill,
                                    border = BorderStroke(1.dp, glass.glassBorderSoft),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    if (profile.avatarUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = profile.avatarUrl,
                                            contentDescription = profile.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Person,
                                                contentDescription = profile.name,
                                                tint = glass.textSecondary
                                            )
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = glass.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = listOfNotNull(
                                        profile.handle.takeIf { it.isNotBlank() },
                                        profile.email.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = glass.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (isActive) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Active profile",
                                        tint = SonoraCrimson,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = {
                    onDismiss()
                    onSignInAnotherAccount()
                },
                shape = CircleShape
            ) {
                Text("Switch Account")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = glass.textSecondary)
            }
        }
    )
}
