package org.nebokrai.launcher.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
    NebokraiBackdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.nb_back), tint = Nb.Text)
                }
                Text(stringResource(R.string.nb_settings_title), style = MaterialTheme.typography.headlineSmall, color = Nb.Text)
            }
            GlassPanel(Modifier.widthIn(max = 560.dp).fillMaxWidth().weight(1f, fill = false)) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    RamSetting()
                    HorizontalDivider(color = Nb.Line)
                    RendererSetting()
                    HorizontalDivider(color = Nb.Line)
                    Column(Modifier.fillMaxWidth().clickable(onClick = onOpenLicenses).padding(vertical = 4.dp)) {
                        Text(stringResource(R.string.nb_settings_licenses), style = MaterialTheme.typography.titleSmall, color = Nb.Text)
                        Text(stringResource(R.string.nb_settings_licenses_hint), style = MaterialTheme.typography.bodySmall, color = Nb.Text2)
                    }
                    Text(
                        stringResource(R.string.nb_settings_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.labelSmall, color = Nb.Faint,
                    )
                }
            }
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.nb_settings_ram), style = MaterialTheme.typography.titleSmall, color = Nb.Text)
            Text(stringResource(R.string.nb_settings_ram_value, value.toInt()), style = MaterialTheme.typography.titleSmall, color = Nb.Sky)
        }
        Slider(
            value = value,
            onValueChange = { value = (it / 64f).toInt() * 64f },
            onValueChangeFinished = { unit.save(value.toInt()) },
            valueRange = min..max,
            colors = SliderDefaults.colors(thumbColor = Nb.Red, activeTrackColor = Nb.Red, inactiveTrackColor = Nb.Panel3),
        )
        Text(stringResource(R.string.nb_settings_ram_hint), style = MaterialTheme.typography.bodySmall, color = Nb.Text2)
    }
}

@Composable
private fun RendererSetting() {
    val selectedState = RendererSettings.renderer.state
    val selected = selectedState.ifEmpty { Nebokrai.DEFAULT_RENDERER }
    val mc = remember { GameSetup.installedMinecraft() ?: TARGET_MC }
    val renderers by produceState(emptyList<RendererInterface>()) {
        value = withContext(Dispatchers.IO) {
            Renderers.getRenderers().filter { r ->
                val l = loadRenderer(r, version = null)
                val tooLow = l.getMinMCVersion()?.let { mc.isLowerVer(it) } ?: false
                val tooHigh = l.getMaxMCVersion()?.let { mc.isBiggerVer(it) } ?: false
                !tooLow && !tooHigh
            }
        }
    }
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
                    colors = RadioButtonDefaults.colors(selectedColor = Nb.Red, unselectedColor = Nb.Faint),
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
