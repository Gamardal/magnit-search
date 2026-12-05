package com.magnit.pricefinder.ui.main

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PyaterochkaWebViewDialog(
  initialSapCode: String,
  onDismiss: () -> Unit,
  onSessionCaptured: (cookies: String, userAgent: String, sapCode: String) -> Unit,
) {
  var sapCodeInput by remember { mutableStateOf(initialSapCode) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text("Вход в Пятёрочку") },
          navigationIcon = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
          },
          actions = {
            Button(
              onClick = {
                val cm = CookieManager.getInstance()
                cm.flush()
                val c1 = cm.getCookie("https://5ka.ru").orEmpty()
                val c2 = cm.getCookie("https://5d.5ka.ru").orEmpty()
                val combined = listOf(c1, c2).filter { it.isNotBlank() }.joinToString("; ")
                val ua = webViewRef?.settings?.userAgentString.orEmpty()
                onSessionCaptured(combined, ua, sapCodeInput.trim().ifBlank { "3CRL" })
              },
            ) {
              Text("Готово")
            }
          },
        )
      },
    ) { padding ->
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(padding),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = sapCodeInput,
            onValueChange = { sapCodeInput = it.uppercase() },
            label = { Text("Код магазина (SAP, напр. 3CRL)") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          Spacer(Modifier.width(4.dp))
          TextButton(onClick = { webViewRef?.loadUrl("https://5ka.ru/stores/") }) {
            Text("Магазины")
          }
        }

        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { context ->
            WebView(context).apply {
              settings.javaScriptEnabled = true
              settings.domStorageEnabled = true
              CookieManager.getInstance().setAcceptCookie(true)
              CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
              webChromeClient = WebChromeClient()
              webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                  super.onPageFinished(view, url)
                  view?.evaluateJavascript(
                    """(function(){
                      try {
                        for (var i = 0; i < localStorage.length; i++) {
                          var v = localStorage.getItem(localStorage.key(i));
                          if (v && v.indexOf('sap_code') !== -1) return v;
                        }
                      } catch(e) {}
                      return '';
                    })()""".trimIndent(),
                  ) { raw ->
                    val match = Regex("""sap_code["\\]*:["\\]*([A-Z0-9]{3,6})""").find(raw.orEmpty())
                    if (match != null) {
                      sapCodeInput = match.groupValues[1]
                    }
                  }
                }
              }
              loadUrl("https://5ka.ru/")
              webViewRef = this
            }
          },
        )
      }
    }
  }
}
