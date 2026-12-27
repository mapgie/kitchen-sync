package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.ui.semantics.LiveRegionMode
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
        PlainInput("Publishable key", key, { key = it }, KeyboardType.Password)
    }
    Section("Sign in", help = "With the account made for you in that project.") {
        PlainInput("Email", email, { email = it }, KeyboardType.Email)
        PlainInput("Password", password, { password = it }, KeyboardType.Password, hidden = true)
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

@Composable
private fun PlainInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    type: KeyboardType,
    placeholder: String = "",
    hidden: Boolean = false,
) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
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
}
