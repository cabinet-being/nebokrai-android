package org.nebokrai.launcher.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.movtery.zalithlauncher.R

/** Maps the codes of [org.nebokrai.launcher.auth.NkAuthException] and the form checks to strings. */
@StringRes
fun errorRes(code: String): Int = when (code) {
    "fill_in" -> R.string.nb_err_fill_in
    "bad_name", "oauth:bad_name" -> R.string.nb_err_bad_name
    "auth:invalid" -> R.string.nb_err_auth_invalid
    "auth:unreachable" -> R.string.nb_err_auth_unreachable
    "oauth:denied", "oauth:access_denied", "oauth:cancelled" -> R.string.nb_err_denied
    "oauth:timeout" -> R.string.nb_err_timeout
    "oauth:expired" -> R.string.nb_err_expired
    "oauth:ticket_expired" -> R.string.nb_err_ticket_expired
    "oauth:invalid_grant" -> R.string.nb_err_invalid_grant
    "oauth:provider" -> R.string.nb_err_provider
    "oauth:not_configured" -> R.string.nb_err_not_configured
    "oauth:name_taken" -> R.string.nb_err_name_taken
    "oauth:bad_password" -> R.string.nb_err_bad_password
    "oauth:already_linked" -> R.string.nb_err_already_linked
    "oauth:invalid_state" -> R.string.nb_err_invalid_state
    else -> R.string.nb_err_unknown
}

@Composable
fun NbField(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    enabled: Boolean = true,
    maxLength: Int = 128,
    supporting: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= maxLength) onValue(it) },
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Ascii),
        supportingText = supporting?.let { { Text(it) } },
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Nb.Sky,
            unfocusedBorderColor = Nb.Line.copy(alpha = 0.28f),
            focusedLabelColor = Nb.Sky,
            unfocusedLabelColor = Nb.Text2,
            cursorColor = Nb.Sky,
            focusedContainerColor = Nb.Panel2.copy(alpha = 0.6f),
            unfocusedContainerColor = Nb.Panel2.copy(alpha = 0.6f),
        ),
    )
}

/** Red pill button (primary action). */
@Composable
fun NbPrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, busy: Boolean = false, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier.fillMaxWidth().heightIn(min = 46.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Nb.Red, contentColor = Color.White),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
        else Text(text, style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
    }
}

/** Outlined pill button (secondary action). */
@Composable
fun NbSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 46.dp),
        shape = CircleShape,
        border = BorderStroke(1.dp, Nb.Faint),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Nb.Text),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            leading?.invoke()
            Text(text, style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun NbLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onClick, modifier = modifier) {
        Text(text, color = Nb.Sky, style = androidx.compose.material3.MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun NbError(code: String?, modifier: Modifier = Modifier) {
    if (code == null) return
    Text(
        stringResource(errorRes(code)),
        color = Nb.Error,
        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
        modifier = modifier.fillMaxWidth(),
    )
}
