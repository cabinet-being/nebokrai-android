package org.nebokrai.launcher.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.lifecycle.viewmodel.compose.viewModel
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.BuildConfig
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.renderer.RendererInterface
import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.game.renderer.loadRenderer
import com.movtery.zalithlauncher.game.version.installed.utils.isBiggerVer
import com.movtery.zalithlauncher.game.version.installed.utils.isLowerVer
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.setting.unit.floatRange
import com.movtery.zalithlauncher.utils.platform.getMaxMemoryForSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.nebokrai.launcher.Nebokrai
import org.nebokrai.launcher.game.GameSetup

/** Minecraft version the pack targets; used only to hide renderers that cannot run it. */
private const val TARGET_MC = "1.21.1"

@Composable
fun NebokraiSettingsScreen(onBack: () -> Unit, onOpenLicenses: () -> Unit) {
    // Loaded before the panel is drawn: a list that arrives later would push everything below it.
    val renderers by produceState<List<RendererInterface>?>(null) {
        val mc = GameSetup.installedMinecraft() ?: TARGET_MC
        value = withContext(Dispatchers.IO) {
            Renderers.getRenderers().filter { r ->
                val l = loadRenderer(r, version = null)
                val tooLow = l.getMinMCVersion()?.let { mc.isLowerVer(it) } ?: false
                val tooHigh = l.getMaxMCVersion()?.let { mc.isBiggerVer(it) } ?: false
                !tooLow && !tooHigh
            }
        }
    }
    NebokraiBackdrop {
        Column(Modifier.fillMaxSize().nbSafeArea().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.nb_back), tint = Nb.Text)
                }
                Text(stringResource(R.string.nb_settings_title), style = MaterialTheme.typography.headlineSmall, color = Nb.Text)
            }
            renderers?.let { list -> GlassPanel(Modifier.widthIn(max = 560.dp).fillMaxWidth().weight(1f, fill = false)) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    RamSetting()
                    HorizontalDivider(color = Nb.Line)
                    RendererSetting(list)
                    HorizontalDivider(color = Nb.Line)
                    Column(Modifier.fillMaxWidth().clickable(onClick = onOpenLicenses).padding(vertical = 4.dp)) {
                        Text(stringResource(R.string.nb_settings_licenses), style = MaterialTheme.typography.titleSmall, color = Nb.Text)
                        Text(stringResource(R.string.nb_settings_licenses_hint), style = MaterialTheme.typography.bodySmall, color = Nb.Text2)
                    }
                    HorizontalDivider(color = Nb.Line)
                    UpdateSetting()
                }
            } }
        }
    }
}

@Composable
private fun RamSetting() {
    val context = LocalContext.current
    val unit = GameSettings.ramAllocation
    val min = unit.floatRange.start
    val max = remember { getMaxMemoryForSettings(context).toFloat().coerceAtLeast(min + 64f) }
    val initial = (unit.state ?: unit.valueRange.first).toFloat().coerceIn(min, max)
    var value by remember { mutableFloatStateOf(initial) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.nb_settings_ram), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Nb.Text)
            Text(stringResource(R.string.nb_settings_ram_value, value.toInt()), style = MaterialTheme.typography.titleSmall, color = Nb.Sky, maxLines = 1)
        }
        Slider(
            value = value,
            onValueChange = { value = (it / 64f).toInt() * 64f },
            onValueChangeFinished = { unit.save(value.toInt()) },
            valueRange = min..max,
            colors = SliderDefaults.colors(thumbColor = Nb.Accent, activeTrackColor = Nb.Accent, inactiveTrackColor = Nb.Panel3),
        )
        Text(stringResource(R.string.nb_settings_ram_hint), style = MaterialTheme.typography.bodySmall, color = Nb.Text2, minLines = 2)
    }
}

@Composable
private fun RendererSetting(renderers: List<RendererInterface>) {
    val selectedState = RendererSettings.renderer.state
    val selected = selectedState.ifEmpty { Nebokrai.DEFAULT_RENDERER }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.nb_settings_renderer), style = MaterialTheme.typography.titleSmall, color = Nb.Text)
        Text(stringResource(R.string.nb_settings_renderer_hint), style = MaterialTheme.typography.bodySmall, color = Nb.Text2)
        renderers.forEach { r ->
            val id = r.getUniqueIdentifier()
            Row(
                Modifier.fillMaxWidth().clickable { RendererSettings.renderer.save(id) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = id == selected,
                    onClick = { RendererSettings.renderer.save(id) },
                    colors = RadioButtonDefaults.colors(selectedColor = Nb.Accent, unselectedColor = Nb.Faint),
                )
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text(r.getRendererName(), style = MaterialTheme.typography.bodyMedium, color = Nb.Text)
                    r.getRendererSummary()?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = Nb.Faint, maxLines = 2)
                    }
                }
            }
        }
    }
}

/** NEBOKRAI: «check for updates» + the version line; a long press on the version toggles the hidden test channel. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UpdateSetting() {
    val context = LocalContext.current
    val vm: NebokraiViewModel = viewModel(viewModelStoreOwner = LocalActivity.current as ComponentActivity)
    val check = vm.manualCheck
    val update = vm.updateState
    DisposableEffect(Unit) { onDispose { vm.clearManualCheck() } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NbSecondaryButton(
            stringResource(if (check == ManualCheck.CHECKING) R.string.nb_update_checking else R.string.nb_update_check),
            onClick = { vm.checkUpdateNow(context) },
            enabled = check != ManualCheck.CHECKING && !vm.updatesBusy,
        )
        val hint = when {
            update is UpdateState.Available || update is UpdateState.Ready || update is UpdateState.NeedPermission ->
                stringResource(R.string.nb_update_found_hint, updateName(update))
            check == ManualCheck.UP_TO_DATE -> stringResource(R.string.nb_update_latest)
            check == ManualCheck.UNREACHABLE -> stringResource(R.string.nb_update_unreachable)
            else -> null
        }
        // the line is always there, so the version below does not jump when the answer comes
        Text(hint.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Nb.Text2)
        var testOn by remember { mutableStateOf(vm.testChannel(context)) }
        Text(
            stringResource(R.string.nb_settings_version, BuildConfig.VERSION_NAME) + if (testOn) " · test" else "",
            style = MaterialTheme.typography.labelSmall, color = Nb.Faint,
            modifier = Modifier.combinedClickable(
                onClick = {},
                onLongClick = {
                    val on = vm.toggleTestChannel(context)
                    testOn = on
                    Toast.makeText(
                        context,
                        context.getString(if (on) R.string.nb_update_channel_on else R.string.nb_update_channel_off),
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            ),
        )
    }
}

private fun updateName(s: UpdateState): String = when (s) {
    is UpdateState.Available -> s.info.versionName
    is UpdateState.Ready -> s.info.versionName
    is UpdateState.NeedPermission -> s.info.versionName
    else -> ""
}
