package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.sharing.KitchenSharing
import com.mapgie.kitchensync.data.sharing.SharingState
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.SoftText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun SharingSubScreen(sharing: KitchenSharing, onBack: () -> Unit) {
    val state by sharing.state.collectAsState()
    SettingsSubScreenScaffold("Sharing", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(28.dp),
        ) {
            when (val now = state) {
                SharingState.Loading -> SoftText("Checking your sign-in…")
                SharingState.SignedOut -> SignIn(sharing)
                is SharingState.SignedIn -> SignedIn(now, sharing)
            }
        }
    }
}

@Composable
private fun ColumnScope.SignIn(sharing: KitchenSharing) {
    var url by rememberSaveable { mutableStateOf("") }
    var key by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    // Not kept when the screen is rebuilt, so it's never written to the phone
    var password by remember { mutableStateOf("") }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val saved = sharing.saved.first()
        if (url.isEmpty()) url = saved.url
        if (key.isEmpty()) key = saved.key
    }

    SoftText("Phones signed in to the same database share their foods, meals and ticks as they happen. Without it, everything stays on this phone.")
    Section("Your database", help = "From your Supabase project’s settings, under API keys. Use the publishable key, never the secret one.") {
        PlainInput("Address", url, { url = it }, KeyboardType.Uri, placeholder = "https://yourproject.supabase.co")
        PlainInput("Publishable key", key, { key = it }, KeyboardType.Ascii, canPaste = true)
    }
    Section("Sign in", help = "With the account made for you in that project.") {
        PlainInput("Email", email, { email = it }, KeyboardType.Email, fills = ContentType.Username + ContentType.EmailAddress)
        PlainInput("Password", password, { password = it }, KeyboardType.Password, secret = true, canPaste = true, fills = ContentType.Password)
        problem?.let {
            Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        }
        Button(
            onClick = {
                busy = true
                scope.launch {
                    problem = sharing.signIn(url, key, email, password)
                    busy = false
                }
            },
            enabled = !busy,
        ) { Text(if (busy) "Signing in…" else "Sign in") }
    }
}

/**
 * [canPaste] adds a paste button, since many keyboards hide their clipboard in password boxes.
 * [secret] hides what's typed, with a button to show it. [fills] tells password managers what goes here.
 */
@Composable
private fun PlainInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    type: KeyboardType,
    placeholder: String = "",
    secret: Boolean = false,
    canPaste: Boolean = false,
    fills: ContentType? = null,
) {
    val clipboard = LocalClipboardManager.current
    var shown by remember { mutableStateOf(false) }
    OutlinedTextField(
        value, onChange,
        Modifier.fillMaxWidth().semantics { fills?.let { contentType = it } },
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        trailingIcon = if (!canPaste && !secret) null else ({
            Row {
                if (canPaste) {
                    // Copying often picks up a line break or space at the ends
                    IconButton(onClick = { clipboard.getText()?.text?.trim()?.ifEmpty { null }?.let(onChange) }) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Paste into $label")
                    }
                }
                if (secret) {
                    IconButton(onClick = { shown = !shown }) {
                        Icon(
                            if (shown) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (shown) "Hide password" else "Show password",
                        )
                    }
                }
            }
        }),
        visualTransformation = if (secret && !shown) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = type),
    )
}

@Composable
private fun SignedIn(state: SharingState.SignedIn, sharing: KitchenSharing) {
    val scope = rememberCoroutineScope()
    Section(if (state.problem == null) "Sharing is on" else "Sharing is waiting") {
        if (state.email.isNotEmpty()) SoftText("Signed in as ${state.email}")
        // Only a problem is announced: the time changes every minute
        if (state.problem != null) {
            Text(state.problem, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Button(onClick = sharing::syncNow) { Text("Try again") }
        } else {
            Text(state.lastShared?.let { "Up to date at ${it.format(CLOCK)}." } ?: "Getting up to date…")
        }
        OutlinedButton(onClick = { scope.launch { sharing.signOut() } }) { Text("Sign out") }
        SoftText("Signing out keeps everything on this phone, but stops sharing it.")
    }
    ChangePassword(sharing)
}

@Composable
private fun ChangePassword(sharing: KitchenSharing) {
    var password by remember { mutableStateOf("") }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    var changed by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Section("Change your password", help = "Choose your own if someone else made your account.") {
        PlainInput(
            "New password", password, { password = it; changed = false; problem = null },
            KeyboardType.Password, secret = true, canPaste = true, fills = ContentType.NewPassword,
        )
        problem?.let {
            Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        }
        if (changed) Text("Password changed. Use it next time you sign in.", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        OutlinedButton(
            onClick = {
                busy = true
                scope.launch {
                    problem = sharing.changePassword(password)
                    changed = problem == null
                    if (changed) password = ""
                    busy = false
                }
            },
            enabled = !busy && password.isNotEmpty(),
        ) { Text(if (busy) "Changing…" else "Change password") }
    }
}
