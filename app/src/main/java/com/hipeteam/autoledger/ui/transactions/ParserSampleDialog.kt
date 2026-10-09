package com.hipeteam.autoledger.ui.transactions

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hipeteam.autoledger.R
import com.hipeteam.autoledger.i18n.tr
import com.hipeteam.autoledger.data.db.RawNotificationEntity
import com.hipeteam.autoledger.notification.ParserSample
import com.hipeteam.autoledger.ui.ledger.LabeledCheckbox
import com.hipeteam.autoledger.ui.ledger.LedgerTaskDialog

@Composable
internal fun ParserSampleDialog(row: RawNotificationEntity,onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var json by remember(row.id) { mutableStateOf(org.json.JSONObject(ParserSample.prepare(row.input(),context.packageManager.getPackageInfo(context.packageName,0).versionName.orEmpty(),row.parserVersion))
        .put("parseStatus",row.parseStatus).put("reason",row.reason ?: org.json.JSONObject.NULL)
        .put("attempts",row.attempts).toString(2)) }
    var reviewed by remember(row.id) { mutableStateOf(false) }
    var valid by remember { mutableStateOf(true) }
    LedgerTaskDialog(onDismissRequest=onClose,title={ Text(tr(R.string.sample_fixture)) },text={
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text(tr(R.string.sample_fixture_help))
            Text(tr(R.string.sample_fixture_app_version),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(json,{ json=it.take(200000); reviewed=false; valid=true },modifier=Modifier.fillMaxWidth(),minLines=8,isError=!valid)
            LabeledCheckbox(tr(R.string.sample_fixture_confirm),reviewed) { reviewed=it }
        }
    },confirmButton={ TextButton(onClick={
        try {
            val sample=org.json.JSONObject(json).put("reviewed",true)
            val clipboard=context.getSystemService(android.content.ClipboardManager::class.java)
            val clip = android.content.ClipData.newPlainText("AutoLedger parser sample",sample.toString(2))
            clip.description.extras = android.os.PersistableBundle().apply { putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE,true) }
            clipboard.setPrimaryClip(clip)
            onClose()
        } catch (_: Exception) { valid=false }
    },enabled=reviewed) { Text(tr(R.string.sample_fixture_copy)) } },dismissButton={ TextButton(onClick=onClose) { Text(tr(R.string.ui_huy)) } })
}
