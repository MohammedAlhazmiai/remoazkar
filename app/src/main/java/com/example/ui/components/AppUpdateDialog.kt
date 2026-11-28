package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppUpdateInfo
import com.example.data.tr

sealed class UpdateDialogState {
    data class Available(val update: AppUpdateInfo) : UpdateDialogState()
    object Checking : UpdateDialogState()
    object UpToDate : UpdateDialogState()
    object NoPublishedRelease : UpdateDialogState()
    object Failed : UpdateDialogState()
}

@Composable
fun AppUpdateDialog(
    state: UpdateDialogState,
    onDismiss: () -> Unit,
    onDownload: (AppUpdateInfo) -> Unit
) {
    val context = LocalContext.current
    val update = (state as? UpdateDialogState.Available)?.update
    val title = when (state) {
        is UpdateDialogState.Available -> "يتوفر تحديث جديد للتطبيق"
        UpdateDialogState.Checking -> tr("checking_updates")
        UpdateDialogState.UpToDate -> tr("app_is_current")
        UpdateDialogState.NoPublishedRelease -> tr("no_published_release")
        UpdateDialogState.Failed -> tr("update_check_failed")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            if (state is UpdateDialogState.Available) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = Color(0xFF145C46),
                    modifier = Modifier.size(32.dp)
                )
            }
        },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            when (state) {
                is UpdateDialogState.Available -> Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF145C46).copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "يلزم تحديث التطبيق إلى الإصدار ${state.update.version} (الحالي: ${state.update.currentVersion})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF0E4535)
                            )
                            Text(
                                text = "صدر إصدار جديد على المستودع يحمل تحديثات وميزات وإصلاحات مهمة. يُنصح بالتحديث الآن.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    if (state.update.releaseNotes.isNotBlank()) {
                        Text(
                            text = state.update.releaseNotes,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "رابط التحميل المباشر الخارجي (بدون تسجيل دخول في GitHub):",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            SelectionContainer {
                                Text(
                                    text = state.update.downloadUrl,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    copyDirectUpdateUrl(context, state.update.downloadUrl)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_copy_link_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("نسخ الرابط المباشر", fontSize = 12.sp)
                            }
                        }
                    }
                }
                UpdateDialogState.Checking -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator()
                    Text(tr("checking_updates"))
                }
                UpdateDialogState.UpToDate -> Text(tr("app_is_current_message"))
                UpdateDialogState.NoPublishedRelease -> Text(tr("no_published_release_message"))
                UpdateDialogState.Failed -> Text(tr("update_check_failed_message"))
            }
        },
        confirmButton = {
            if (update != null) {
                Button(
                    onClick = { onDownload(update) },
                    modifier = Modifier.testTag("update_download_now_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF145C46))
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("تحميل التحديث المباشر", fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onDismiss) { Text(tr("close")) }
            }
        },
        dismissButton = if (update != null) {
            {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("update_later_button")
                ) {
                    Text(tr("later"))
                }
            }
        } else {
            null
        }
    )
}

fun copyDirectUpdateUrl(context: Context, url: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("zad_almuslim_update_url", url))
    Toast.makeText(context, "تم نسخ رابط التحميل المباشر بنجاح", Toast.LENGTH_SHORT).show()
}
