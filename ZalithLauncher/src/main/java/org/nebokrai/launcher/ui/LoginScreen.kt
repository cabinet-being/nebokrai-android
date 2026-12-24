package org.nebokrai.launcher.ui

import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import org.nebokrai.launcher.Nebokrai
import org.nebokrai.launcher.auth.NebokraiSession

/** The painted background with the left side and the bottom darkened for text. */
@Composable
fun NebokraiBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize().background(Nb.Bg)) {
        Image(
            painter = painterResource(R.drawable.nebokrai_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.CenterEnd,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to Color(0xE60B0E1E), 0.45f to Color(0xA60B0E1E), 0.75f to Color(0x1A0B0E1E), 1f to Color.Transparent),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color(0xCC080A16)),
            ),
        )
        // narrow windows: the text covers the whole width, not only the dark left side
        if (maxWidth < 560.dp) Box(Modifier.fillMaxSize().background(Color(0x8C0B0E1E)))
        content()
    }
}

@Composable
fun LoginScreen(vm: NebokraiViewModel, onOpenLink: (String) -> Unit) {
    val context = LocalContext.current
    val google by vm.googleAvailable.collectAsState()
    val notice by NebokraiSession.notice.collectAsState()
    LaunchedEffect(Unit) { vm.loadGoogleAvailability() }

    NebokraiBackdrop {
        BoxWithConstraints(Modifier.fillMaxSize().nbSafeArea().padding(horizontal = 28.dp, vertical = 14.dp)) {
            // A phone on its side is too short for one column: the buttons would end up below the edge.
            val twoColumns = maxWidth >= 520.dp && maxHeight < 480.dp && vm.loginView !is LoginView.GoogleWait
            Column(
                Modifier.widthIn(max = if (twoColumns) 680.dp else 400.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.nebokrai_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                )
                val scroll = rememberScrollState()
                // the message is under the button, so the button never moves; bring it into view if the panel scrolls
                LaunchedEffect(vm.loginError) {
                    if (vm.loginError != null) {
                        withFrameNanos { }
                        scroll.animateScrollTo(scroll.maxValue)
                    }
                }
                GlassPanel(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    Column(Modifier.verticalScroll(scroll).imePadding().padding(16.dp)) {
                        when (val v = vm.loginView) {
                            LoginView.Form -> PasswordForm(vm, twoColumns, google != false, google == true, notice != null, onOpenLink, context)
                            LoginView.GoogleWait -> GoogleWait(vm)
                            is LoginView.Name -> NameForm(vm, twoColumns, v)
                        }
                    }
                }
            }
        }
    }
}

/** [intro], [form] and [links] in one column, or the form to the right of the other two. */
@Composable
private fun FormLayout(twoColumns: Boolean, intro: @Composable () -> Unit, form: @Composable () -> Unit, links: @Composable () -> Unit) {
    val gap = Arrangement.spacedBy(10.dp)
    if (twoColumns) {
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = gap) { intro(); links() }
            Column(Modifier.weight(1f), verticalArrangement = gap) { form() }
        }
    } else {
        Column(verticalArrangement = gap) { intro(); form(); links() }
    }
}

@Composable
private fun PasswordForm(
    vm: NebokraiViewModel,
    twoColumns: Boolean,
    showGoogle: Boolean,
    googleReady: Boolean,
    expired: Boolean,
    onOpenLink: (String) -> Unit,
    context: android.content.Context,
) {
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }

    FormLayout(
        twoColumns,
        intro = {
            Text(stringResource(R.string.nb_login_welcome), style = MaterialTheme.typography.titleLarge, color = Nb.Text)
            if (expired) {
                Text(stringResource(R.string.nb_err_session_expired), color = Nb.Gold, style = MaterialTheme.typography.bodySmall, minLines = 2)
            } else {
                Text(stringResource(R.string.nb_login_hint), color = Nb.Text2, style = MaterialTheme.typography.bodySmall, minLines = 2)
            }
            // The button holds its place while we ask the server whether Google sign-in is on.
            if (showGoogle) {
                NbSecondaryButton(
                    text = stringResource(R.string.nb_login_google),
                    onClick = { NebokraiSession.consumeNotice(); vm.startGoogle(context) },
                    enabled = googleReady && !vm.loginBusy,
                    leading = { GoogleG() },
                )
                if (!twoColumns) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(Modifier.weight(1f), color = Nb.Line)
                        Text(stringResource(R.string.nb_login_or), color = Nb.Faint, style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider(Modifier.weight(1f), color = Nb.Line)
                    }
                }
            }
        },
        form = {
            NbField(user, { user = it.trim(); vm.clearLoginError() }, stringResource(R.string.nb_login_username), maxLength = 16, enabled = !vm.loginBusy)
            NbField(pass, { pass = it; vm.clearLoginError() }, stringResource(R.string.nb_login_password), password = true, enabled = !vm.loginBusy)
            NbPrimaryButton(stringResource(R.string.nb_login_submit), { NebokraiSession.consumeNotice(); vm.passwordLogin(user, pass) }, busy = vm.loginBusy)
            NbError(vm.loginError)
        },
        links = { NbLink(stringResource(R.string.nb_login_register), { onOpenLink(Nebokrai.SITE) }, Modifier.fillMaxWidth()) },
    )
}

@Composable
private fun GoogleWait(vm: NebokraiViewModel) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CircularProgressIndicator(Modifier.size(34.dp), color = Nb.Sky, strokeWidth = 3.dp)
        Text(stringResource(R.string.nb_login_waiting_title), style = MaterialTheme.typography.titleMedium, color = Nb.Text, textAlign = TextAlign.Center)
        Text(stringResource(R.string.nb_login_waiting_hint), style = MaterialTheme.typography.bodySmall, color = Nb.Text2, textAlign = TextAlign.Center)
        NbSecondaryButton(stringResource(R.string.nb_cancel), { vm.cancelGoogle() })
    }
}

@Composable
private fun NameForm(vm: NebokraiViewModel, twoColumns: Boolean, v: LoginView.Name) {
    var name by remember(v.ticket) { mutableStateOf(vm.nameSuggestion) }
    var pass by remember(v.ticket) { mutableStateOf("") }
    FormLayout(
        twoColumns,
        intro = {
            Text(
                stringResource(if (v.link) R.string.nb_link_title else R.string.nb_name_title),
                style = MaterialTheme.typography.titleLarge, color = Nb.Text,
            )
            Text(
                if (v.link) stringResource(R.string.nb_link_hint, v.email) else stringResource(R.string.nb_name_hint, v.email),
                style = MaterialTheme.typography.bodySmall, color = Nb.Text2, minLines = 3,
            )
        },
        form = {
            NbField(
                name, { name = it.trim(); vm.clearLoginError() }, stringResource(R.string.nb_login_username),
                maxLength = 16, enabled = !vm.loginBusy,
                supporting = if (!v.link) stringResource(R.string.nb_name_rule) else null,
            )
            if (v.link) NbField(pass, { pass = it; vm.clearLoginError() }, stringResource(R.string.nb_login_password), password = true, enabled = !vm.loginBusy)
            NbPrimaryButton(
                stringResource(if (v.link) R.string.nb_link_submit else R.string.nb_name_create),
                { vm.completeGoogle(name, pass) }, busy = vm.loginBusy,
            )
            NbError(vm.loginError)
        },
        links = {
            NbLink(stringResource(if (v.link) R.string.nb_back else R.string.nb_name_have_account), { vm.toggleLink() }, Modifier.fillMaxWidth())
            NbLink(stringResource(R.string.nb_cancel), { vm.cancelGoogle() }, Modifier.fillMaxWidth())
        },
    )
}

/** Google's multi-colour «G» (as its sign-in branding guidelines ask for on such buttons). */
@Composable
private fun GoogleG() {
    val paths = remember {
        listOf(
            "M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z" to 0xFFEA4335,
            "M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z" to 0xFF4285F4,
            "M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z" to 0xFFFBBC05,
            "M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z" to 0xFF34A853,
        ).map { (d, c) -> PathParser().parsePathString(d).toPath() to Color(c) }
    }
    Canvas(Modifier.size(18.dp)) {
        scale(size.minDimension / 48f, pivot = Offset.Zero) {
            paths.forEach { (p, c) -> drawPath(p, c) }
        }
    }
}
