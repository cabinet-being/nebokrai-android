package org.nebokrai.launcher.ui

import androidx.compose.ui.unit.min
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import org.nebokrai.launcher.update.SelfUpdater

@Composable
fun HomeScreen(
    vm: NebokraiViewModel,
    account: Account,
    events: EventViewModel,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val state = vm.playState

    // NEBOKRAI: self-update: one check per process, and carry on after the "install unknown apps" screen
    LaunchedEffect(Unit) { vm.checkForUpdate(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.onResume(context) }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val working = state is PlayState.Working
    val header: @Composable (Modifier) -> Unit = { chip ->
        AccountChip(account.username, chip, enabled = !working, onLogout = { vm.signOut() })
        IconButton(onClick = onSettings, enabled = !working) {
            Icon(painterResource(R.drawable.ic_settings_filled), stringResource(R.string.nb_settings_title), tint = Nb.Text)
        }
    }
    val play: @Composable () -> Unit = {
        PlayButton(state, onClick = {
            if (state is PlayState.Idle || state is PlayState.Failed) vm.play(context, events)
        })
        PlayDetails(state, onCancel = { vm.cancelPlay() })
    }
    val banner: @Composable (Modifier) -> Unit = { modifier ->
        UpdateBanner(
            state = vm.updateState,
            dismissed = vm.updateDismissed,
            enabled = !working,
            onUpdate = { vm.startUpdate(context) },
            onInstall = { vm.installAgain(context) },
            onCancel = { vm.cancelUpdateDownload() },
            onDismiss = { vm.dismissUpdate() },
            modifier = modifier,
        )
    }

    // Every state of the play button and of the banner has its own place, so nothing moves or overlaps when they change.
    NebokraiBackdrop {
        BoxWithConstraints(Modifier.fillMaxSize().nbSafeArea()) {
            val narrow = maxWidth < 560.dp
            val tall = maxHeight >= 440.dp
            val side = if (narrow) 16.dp else 36.dp
            val playWidth = min(360.dp, (maxWidth - side - 32.dp) * 0.53f)
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = side, end = 12.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                ) {
                    if (!narrow && !tall) {
                        Logo(Modifier.weight(1f).height(46.dp))
                        header(Modifier.widthIn(max = this@BoxWithConstraints.maxWidth * 0.44f))
                    } else {
                        header(Modifier.weight(1f, fill = false))
                    }
                }
                if (narrow) {
                    Column(
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = side, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(Modifier.widthIn(max = 420.dp)) {
                            Logo(Modifier.fillMaxWidth().height(46.dp))
                            Spacer(Modifier.height(14.dp))
                            play()
                            // under the button, so the button is where it always is
                            banner(Modifier.fillMaxWidth().padding(top = 14.dp))
                        }
                    }
                } else {
                    Row(Modifier.weight(1f).fillMaxWidth().padding(start = side, end = 16.dp)) {
                        Column(Modifier.width(playWidth).fillMaxHeight()) {
                            // tall screens: the block sits at a fixed share of the height, never centred by its content
                            Spacer(Modifier.height(if (tall) this@BoxWithConstraints.maxHeight * 0.18f else 14.dp))
                            if (tall) {
                                Logo(Modifier.fillMaxWidth().height(54.dp))
                                Spacer(Modifier.height(28.dp))
                            }
                            play()
                        }
                        Spacer(Modifier.width(16.dp))
                        Box(Modifier.weight(1f).fillMaxHeight().padding(vertical = 8.dp), contentAlignment = Alignment.BottomEnd) {
                            banner(Modifier.widthIn(max = 300.dp))
                        }
                    }
                }
                Text(
                    stringResource(R.string.nebokrai_unofficial),
                    color = Nb.Text2.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp),
                )
            }
        }
    }

    if (vm.updateState is UpdateState.NeedPermission) {
        UpdatePermissionDialog(
            onOpenSettings = { context.startActivity(SelfUpdater.permissionIntent(context)) },
            onCancel = { vm.declinePermission() },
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
                TextButton(onClick = { vm.allowMobileData(context, events) }) { Text(stringResource(R.string.nb_mobile_continue), color = Nb.Sky) }
            },
            dismissButton = {
                TextButton(onClick = { vm.denyMobileData() }) { Text(stringResource(R.string.nb_cancel), color = Nb.Text2) }
            },
        )
    }
}

@Composable
private fun Logo(modifier: Modifier) {
    Image(
        painter = painterResource(R.drawable.nebokrai_logo),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        alignment = Alignment.CenterStart,
        modifier = modifier,
    )
}

@Composable
private fun AccountChip(name: String, modifier: Modifier, enabled: Boolean, onLogout: () -> Unit) {
    Row(
        modifier.clip(CircleShape).background(Nb.GlassBottom).padding(start = 5.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Nb.Accent), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = Nb.OnAccent, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        }
        Text(name, color = Nb.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        TextButton(onClick = onLogout, enabled = enabled) {
            Text(stringResource(R.string.nb_home_logout), color = Nb.Sky, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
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
        working.stage == PlayStage.DOWNLOAD -> stringResource(R.string.nb_btn_download)
        working.stage == PlayStage.INSTALL -> stringResource(R.string.nb_btn_install)
        else -> stringResource(R.string.nb_btn_launch)
    }
    // a slab like the ones in the icon: a light upper edge, the face, a thick lower side
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .then(if (enabled) Modifier.shadow(18.dp, shape, ambientColor = Nb.Accent.copy(alpha = 0.45f), spotColor = Nb.Accent.copy(alpha = 0.45f)) else Modifier)
            .clip(shape)
            .background(if (enabled) Nb.AccentLow else Nb.AccentDeep)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (enabled) {
            Box(Modifier.fillMaxSize().padding(bottom = 5.dp).clip(shape).background(Nb.AccentRim))
            Box(Modifier.fillMaxSize().padding(top = 1.5.dp, bottom = 5.dp).clip(shape).background(Nb.Accent))
        }
        val f = working?.fraction
        if (f != null) {
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(f.coerceIn(0f, 1f)).background(Nb.AccentWork))
        }
        if (working == null) {
            ButtonText(label, if (enabled) 26 else 18, Modifier.padding(bottom = 4.dp), if (enabled) Nb.OnAccent else Nb.Text)
        } else {
            // the label stays put while the percentage next to it grows
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                ButtonText(label, 17, Modifier.weight(1f))
                if (f != null) ButtonText("${(f.coerceIn(0f, 1f) * 100).toInt()}%", 17)
            }
        }
    }
}

/** Text inside the fixed-height button: a large system font may enlarge it only a little, or it would be cut. */
@Composable
private fun ButtonText(text: String, size: Int, modifier: Modifier = Modifier, color: Color = Nb.Text) {
    val scale = LocalDensity.current.fontScale
    Text(
        text, modifier = modifier, color = color, fontFamily = Nb.Display, fontWeight = FontWeight.ExtraBold,
        fontSize = (size * scale.coerceAtMost(1.1f) / scale).sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
    )
}

/** Under the button: the bar with «Cancel» at a fixed place, then the lines of text, which only ever grow downwards. */
@Composable
private fun PlayDetails(state: PlayState, onCancel: () -> Unit) {
    when (state) {
        is PlayState.Working -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                val bar = Modifier.weight(1f).height(4.dp).clip(CircleShape)
                if (state.fraction != null) {
                    LinearProgressIndicator(
                        progress = { state.fraction.coerceIn(0f, 1f) }, modifier = bar, color = Nb.Sky, trackColor = Nb.Line,
                    )
                } else {
                    LinearProgressIndicator(bar, color = Nb.Sky, trackColor = Nb.Line)
                }
                if (state.stage != PlayStage.LAUNCH) NbLink(stringResource(R.string.nb_cancel), onCancel)
            }
            if (text != null && state.details == null) Text(text, color = Nb.Text2, style = MaterialTheme.typography.bodySmall, maxLines = 2)
            state.details?.let { WorkDetailsLines(state, it, fallback = text) }
        }
        is PlayState.Failed -> Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
