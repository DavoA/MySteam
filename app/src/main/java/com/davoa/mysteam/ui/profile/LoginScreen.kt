package com.davoa.mysteam.ui.profile

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.davoa.mysteam.Graph
import com.davoa.mysteam.ui.common.ScreenTopBar
import com.davoa.mysteam.ui.theme.palette

private const val RETURN_URL = "https://mysteam.app/auth"
private const val REALM = "https://mysteam.app"
private const val ID_SELECT = "http://specs.openid.net/auth/2.0/identifier_select"

/**
 * Official Steam sign-in (OpenID) in a WebView. The password goes to Steam only;
 * we just read the SteamID from the redirect.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(nav: NavController) {
    val p = palette
    var loading by remember { mutableStateOf(true) }
    var done by remember { mutableStateOf(false) }

    val url = remember {
        "https://steamcommunity.com/openid/login?" + listOf(
            "openid.ns" to "http://specs.openid.net/auth/2.0",
            "openid.mode" to "checkid_setup",
            "openid.return_to" to RETURN_URL,
            "openid.realm" to REALM,
            "openid.identity" to ID_SELECT,
            "openid.claimed_id" to ID_SELECT,
        ).joinToString("&") { "${it.first}=${Uri.encode(it.second)}" }
    }

    fun handle(link: String?): Boolean {
        if (link == null || !link.startsWith(RETURN_URL)) return false
        if (!done) {
            done = true
            val claimed = Uri.parse(link).getQueryParameter("openid.claimed_id")
            val id = claimed?.substringAfterLast('/')
            if (id != null && id.length == 17 && id.all { it.isDigit() }) {
                Graph.prefs.setSteamId(id)
            }
            nav.popBackStack()
        }
        return true
    }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Вход через Steam", onBack = { nav.popBackStack() })
        AnimatedVisibility(visible = loading, exit = fadeOut()) {
            LinearProgressIndicator(color = p.primary, modifier = Modifier.fillMaxWidth())
        }
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            handle(request.url.toString())

                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                            if (handle(url)) view.stopLoading()
                            loading = true
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            loading = false
                        }
                    }
                    loadUrl(url)
                }
            },
        )
    }
}
