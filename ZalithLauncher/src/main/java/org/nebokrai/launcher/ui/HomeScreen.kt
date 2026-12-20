package org.nebokrai.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.movtery.zalithlauncher.ui.resolveAndroidString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.viewmodel.EventViewModel

@Composable
fun HomeScreen(
    vm: NebokraiViewModel,
    account: Account,
    events: EventViewModel,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val state = vm.playState

    NebokraiBackdrop {
        Row(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AccountChip(account.username, enabled = state !is PlayState.Working, onLogout = { vm.signOut() })
            IconButton(onClick = onSettings, enabled = state !is PlayState.Working) {
                Icon(painterResource(R.drawable.ic_settings_filled), stringResource(R.string.nb_settings_title), tint = Nb.Text)
            }
        }

        Column(
            Modifier.align(Alignment.CenterStart).fillMaxHeight().padding(start = 36.dp).widthIn(max = 360.dp).statusBarsPadding().navigationBarsPadding()
                .padding(vertical = 28.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.nebokrai_logo),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                modifier = Modifier.fillMaxWidth().height(54.dp),
            )
            Box(Modifier.height(28.dp))
            PlayButton(state, onClick = {
                if (state is PlayState.Idle || state is PlayState.Failed) vm.play(context, events)
            })
            Box(Modifier.height(10.dp))
            PlayDetails(state, onCancel = { vm.cancelPlay() })
        }

        Text(
            stringResource(R.string.nebokrai_unofficial),
            color = Nb.Text2.copy(alpha = 0.85f),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 6.dp, start = 16.dp, end = 16.dp),
        )
    }

    if (state is PlayState.AskMobileData) {
        AlertDialog(
            onDismissRequest = { vm.denyMobileData() },
            containerColor = Nb.Panel,
            titleContentColor = Nb.Text,
            textContentColor = Nb.Text2,
            title = { Text(stringResource(R.string.nb_mobile_title)) },
            text = { Text(stringResource(R.string.nb_mobile_text, (state.bytes / (1024 * 1024)).toInt().coerceAtLeast(1))) },
            confirmButton = {
                TextButton(onClick = { vm.allowMobileData(context, events) }) { Text(stringResource(R.string.nb_mobile_continue), color = Nb.Red) }
            },
            dismissButton = {
                TextButton(onClick = { vm.denyMobileData() }) { Text(stringResource(R.string.nb_cancel), color = Nb.Text2) }
            },
        )
    }
}

@Composable
private fun AccountChip(name: String, enabled: Boolean, onLogout: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(Nb.GlassBottom).padding(start = 5.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Nb.Red), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        }
        Text(name, color = Nb.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        TextButton(onClick = onLogout, enabled = enabled) {
            Text(stringResource(R.string.nb_home_logout), color = Nb.Sky, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun PlayButton(state: PlayState, onClick: () -> Unit) {
    val working = state as? PlayState.Working
    val enabled = working == null && state !is PlayState.AskMobileData
    val label = when {
        working == null -> stringResource(R.string.nb_play)
        working.stage == PlayStage.MANIFEST -> stringResource(R.string.nb_btn_manifest)
        working.stage == PlayStage.CHECKING -> stringResource(R.string.nb_btn_checking)
        working.stage == PlayStage.DOWNLOAD ->
            stringResource(R.string.nb_btn_download) + (working.fraction?.let { " ${(it * 100).toInt()}%" } ?: "")
        working.stage == PlayStage.INSTALL ->
            stringResource(R.string.nb_btn_install) + (working.fraction?.let { " ${(it * 100).toInt()}%" } ?: "")
        else -> stringResource(R.string.nb_btn_launch)
    }
    val shape = CircleShape
    Box(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .then(if (enabled) Modifier.shadow(18.dp, shape, ambientColor = Nb.Red.copy(alpha = 0.45f), spotColor = Nb.Red.copy(alpha = 0.45f)) else Modifier)
            .clip(shape)
            .background(if (enabled) Nb.Red else Nb.RedDeep)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val f = working?.fraction
        if (f != null) {
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(f.coerceIn(0f, 1f)).background(Nb.Red))
        }
        Text(
            label,
            color = Color.White,
            fontFamily = Nb.Display,
            fontWeight = FontWeight.ExtraBold,
            fontSize = if (enabled) 26.sp else 18.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun PlayDetails(state: PlayState, onCancel: () -> Unit) {
    when (state) {
        is PlayState.Working -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val text = when (state.stage) {
                PlayStage.MANIFEST -> null
                PlayStage.CHECKING -> stringResource(R.string.nb_progress_checking, state.doneFiles, state.totalFiles)
                PlayStage.DOWNLOAD -> stringResource(
                    R.string.nb_progress_download,
                    (state.doneBytes / (1024 * 1024)).toInt(), (state.totalBytes / (1024 * 1024)).toInt(),
                    state.doneFiles, state.totalFiles,
                )
                PlayStage.INSTALL -> stringResource(R.string.nb_progress_install)
                PlayStage.LAUNCH -> stringResource(R.string.nb_progress_launch)
            }
            if (text != null && state.details == null) Text(text, color = Nb.Text2, style = MaterialTheme.typography.bodySmall, maxLines = 2)
            state.details?.let { WorkDetailsLines(state, it, fallback = text) }
            if (state.stage != PlayStage.LAUNCH) {
                if (state.fraction != null) {
                    LinearProgressIndicator(
                        progress = { state.fraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        color = Nb.Sky, trackColor = Nb.Line,
                    )
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape), color = Nb.Sky, trackColor = Nb.Line)
                }
                NbLink(stringResource(R.string.nb_cancel), onCancel)
            }
        }
        is PlayState.Failed -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(if (state.code == "pack") R.string.nb_err_pack else R.string.nb_err_install),
                color = Nb.Error, style = MaterialTheme.typography.bodySmall,
            )
            state.detail?.let { Text(it, color = Nb.Faint, style = MaterialTheme.typography.labelSmall, maxLines = 2) }
        }
        else -> Unit
    }
}

/** 2-3 compact one-line texts: what is going on right now, speed, and the stall warning. */
@Composable
private fun WorkDetailsLines(state: PlayState.Working, d: WorkDetails, fallback: String?) {
    val style = MaterialTheme.typography.labelSmall
    @Composable
    fun Line(text: String, color: Color = Nb.Text2, lines: Int = 1) =
        Text(text, color = color, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())

    val speed = d.speedBps?.takeIf { it > 0 }?.let { stringResource(R.string.nb_speed, it / (1024.0 * 1024.0)) }
    if (state.stage == PlayStage.DOWNLOAD) {
        d.currentFile?.let { Line(stringResource(R.string.nb_detail_file, it)) }
        val mb = stringResource(
            R.string.nb_progress_download,
            (state.doneBytes / (1024 * 1024)).toInt(), (state.totalBytes / (1024 * 1024)).toInt(),
            state.doneFiles, state.totalFiles,
        )
        Line(if (speed != null) "$mb · $speed" else mb)
    } else {
        val title = d.title?.let { resolveAndroidString(it).text }
        if (title != null) {
            Line(if (d.steps > 0) stringResource(R.string.nb_install_step, d.step, d.steps, title) else title)
        } else if (fallback != null) {
            Line(fallback)
        }
        if (d.processing) {
            Line(stringResource(R.string.nb_install_processing), lines = 3)
        } else {
            val msg = d.message?.let { resolveAndroidString(it).text }
            val own = d.taskFraction?.let { "${(it.coerceIn(0f, 1f) * 100).toInt()}%" }
            val parts = listOfNotNull(msg, own, speed)
            if (parts.isNotEmpty()) Line(parts.joinToString(" · "))
        }
    }
    d.stalledSec?.let {
        if (d.processing) Line(stringResource(R.string.nb_stall_soft, it), Nb.Faint, lines = 2)
        else Line(stringResource(R.string.nb_stall, it), Nb.Error)
    }
}
