package org.nebokrai.launcher.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import org.nebokrai.launcher.auth.NebokraiSession

/** Start screen of the launcher: the login when nobody is signed in, the home screen otherwise. */
@Composable
fun NebokraiRoot(
    events: EventViewModel,
    onOpenSettings: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val owner = LocalActivity.current as ComponentActivity
    val vm: NebokraiViewModel = viewModel(viewModelStoreOwner = owner)
    val account by remember { NebokraiSession.account }.collectAsState(initial = NebokraiSession.current())
    NebokraiTheme {
        val acc = account
        if (acc == null) {
            LoginScreen(vm, onOpenLink)
        } else {
            HomeScreen(vm, acc, events, onOpenSettings)
        }
    }
}
