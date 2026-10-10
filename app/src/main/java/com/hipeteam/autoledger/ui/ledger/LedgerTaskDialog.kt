package com.hipeteam.autoledger.ui.ledger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.graphics.luminance
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr

/** Long tasks get their own viewport; the keyboard never consumes the save action. */
@Composable
internal fun LedgerTaskDialog(onDismissRequest: () -> Unit,title: @Composable () -> Unit,
    text: @Composable () -> Unit,confirmButton: @Composable () -> Unit,dismissButton: @Composable () -> Unit,
    scrollContent: Boolean = true,closeEnabled: Boolean = true) {
    Dialog(onDismissRequest = onDismissRequest,properties = DialogProperties(usePlatformDefaultWidth = false,decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val light = MaterialTheme.colorScheme.background.luminance() > .5f
        DisposableEffect(window,light) {
            window?.let { androidx.core.view.WindowInsetsControllerCompat(it,it.decorView).apply {
                isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light
            } }
            onDispose { }
        }
        Surface(Modifier.fillMaxSize(),color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding(),horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 12.dp,vertical = 8.dp),verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismissRequest,enabled = closeEnabled,
                        modifier = Modifier.semantics { contentDescription = tr(R.string.ui_huy) }) { LedgerIcon(LedgerSymbol.CLOSE) }
                    Box(Modifier.weight(1f).padding(start = 8.dp)) {
                        CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.titleLarge) { title() }
                    }
                }
                HorizontalDivider()
                val scrolling = if(scrollContent) Modifier.verticalScroll(rememberScrollState()) else Modifier
                Box(Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth().then(scrolling).padding(horizontal = 20.dp,vertical = 12.dp)) { text() }
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 20.dp,vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.fillMaxWidth(),contentAlignment = Alignment.Center) { confirmButton() }
                        dismissButton()
                    }
                }
            }
        }
    }
}
