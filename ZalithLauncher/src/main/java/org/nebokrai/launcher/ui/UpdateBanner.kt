package org.nebokrai.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import org.nebokrai.launcher.Nebokrai

/**
 * Compact glass card of the launcher self-update. [enabled] is false while the game pipeline is working.
 * Shows nothing when there is no update or the user dismissed it (a running download stays visible).
 */
@Composable
fun UpdateBanner(
    state: UpdateState,
    dismissed: Boolean,
    enabled: Boolean,
    onUpdate: () -> Unit,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state is UpdateState.None || state is UpdateState.NeedPermission) return
    if (dismissed && state !is UpdateState.Downloading) return
    GlassPanel(modifier) {
        Column(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (state) {
                is UpdateState.Available -> {
                    BannerTitle(stringResource(R.string.nb_update_available, state.info.versionName), onDismiss)
                    state.info.notesFor(Nebokrai.lang())?.let { Notes(it) }
                    BannerButton(stringResource(R.string.nb_update_btn), enabled, onUpdate)
                }
                is UpdateState.Downloading -> {
                    Text(
                        stringResource(
                            R.string.nb_update_downloading,
                            (state.done / (1024 * 1024)).toInt(), (state.total / (1024 * 1024)).toInt(),
                        ),
                        color = Nb.Text, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    val bar = Modifier.fillMaxWidth().padding(end = 8.dp).height(4.dp).clip(CircleShape)
                    if (state.total > 0) {
                        LinearProgressIndicator(
                            progress = { (state.done.toFloat() / state.total).coerceIn(0f, 1f) },
                            modifier = bar, color = Nb.Sky, trackColor = Nb.Line,
                        )
                    } else {
                        LinearProgressIndicator(bar, color = Nb.Sky, trackColor = Nb.Line)
                    }
                    NbLink(stringResource(R.string.nb_cancel), onCancel)
                }
                is UpdateState.Ready -> {
                    BannerTitle(stringResource(R.string.nb_update_available, state.info.versionName), onDismiss)
                    BannerButton(stringResource(R.string.nb_update_install), enabled, onInstall)
                }
                is UpdateState.Failed -> {
                    BannerTitle(
                        stringResource(
                            when (state.reason) {
                                "checksum" -> R.string.nb_update_failed_checksum
                                "install" -> R.string.nb_update_failed_install
                                else -> R.string.nb_update_failed_download
                            },
                        ),
                        onDismiss, color = Nb.Error,
                    )
                    BannerButton(stringResource(R.string.nb_update_retry), enabled, if (state.reason == "install") onInstall else onUpdate)
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun BannerTitle(text: String, onDismiss: () -> Unit, color: Color = Nb.Text) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall,
            maxLines = 3, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(top = 6.dp),
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.nb_update_close), tint = Nb.Text2, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun Notes(text: String) {
    Text(
        text, color = Nb.Text2, style = MaterialTheme.typography.bodySmall,
        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 8.dp),
    )
}

@Composable
private fun BannerButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = Nb.buttonShape,
        modifier = Modifier.padding(end = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Nb.Accent, contentColor = Nb.OnAccent,
            disabledContainerColor = Nb.AccentDeep, disabledContentColor = Color.White.copy(alpha = 0.6f),
        ),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** Explains the "install unknown apps" permission; the update continues by itself after the user comes back. */
@Composable
fun UpdatePermissionDialog(onOpenSettings: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = Nb.Panel,
        titleContentColor = Nb.Text,
        textContentColor = Nb.Text2,
        title = { Text(stringResource(R.string.nb_update_perm_title)) },
        text = { Text(stringResource(R.string.nb_update_perm_text)) },
        confirmButton = {
            TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.nb_update_perm_open), color = Nb.Sky) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.nb_cancel), color = Nb.Text2) }
        },
    )
}
