package com.mapgie.kitchensync.data.sharing

import android.util.Log
import com.mapgie.kitchensync.data.db.dao.PlannerDocDao
import com.mapgie.kitchensync.data.preferences.AppPreferencesStore
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.gotrue.Auth
import io.github.jan.supabase.gotrue.MemoryCodeVerifierCache
import io.github.jan.supabase.gotrue.SessionManager
import io.github.jan.supabase.gotrue.SessionStatus
import io.github.jan.supabase.gotrue.SignOutScope
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.providers.builtin.Email
import io.github.jan.supabase.gotrue.user.UserSession
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.time.LocalTime

sealed interface SharingState {
    data object Loading : SharingState
    data object SignedOut : SharingState
    data class SignedIn(val email: String, val lastShared: LocalTime? = null, val problem: String? = null) : SharingState
}

/** Signs in to the household's database and keeps this phone in step with it. */
@OptIn(ExperimentalCoroutinesApi::class)
class KitchenSharing(
    private val preferences: AppPreferencesStore,
    private val dao: PlannerDocDao,
    private val scope: CoroutineScope,
) {
    private class Connection(val url: String, val key: String, val client: SupabaseClient?) {
        /** True once the saved sign-in has been read, which happens by itself only the first time. */
        @Volatile var opened = false
    }

    private val connection = MutableStateFlow<Connection?>(null)
    private val syncing = Mutex()
    private val wanted = Channel<Unit>(Channel.CONFLATED)

    private val _state = MutableStateFlow<SharingState>(SharingState.Loading)
    val state: StateFlow<SharingState> = _state.asStateFlow()

    /** The address and key typed in before, to fill in the form. */
    val saved = preferences.sharing

    /** How many want this phone kept up to date. */
    private val askers = MutableStateFlow(0)

    init {
        scope.launch { stayConnected() }
        scope.launch {
            preferences.sharing.map { it.url to it.key }.distinctUntilChanged().collect { (url, key) ->
                val current = connection.value
                if (current == null || current.url != url || current.key != key) connect(url, key)
            }
        }
        scope.launch {
            connection.filterNotNull()
                .flatMapLatest { it.client?.auth?.sessionStatus ?: flowOf(null) }
                .collect { status ->
                    if (status != SessionStatus.LoadingFromStorage) connection.value?.opened = true
                    when (status) {
                        is SessionStatus.Authenticated -> {
                            val email = status.session.user?.email.orEmpty()
                            // Refreshing the sign-in lands here too, and shouldn't clear what's shown
                            if ((_state.value as? SharingState.SignedIn)?.email != email) _state.value = SharingState.SignedIn(email)
                        }
                        // Still signed in, only offline
                        SessionStatus.NetworkError -> if (_state.value !is SharingState.SignedIn) _state.value = SharingState.SignedIn("")
                        SessionStatus.LoadingFromStorage -> _state.value = SharingState.Loading
                        else -> _state.value = SharingState.SignedOut
                    }
                }
        }
    }

    private suspend fun connect(url: String, key: String): SupabaseClient? {
        val client = if (url.isEmpty() || key.isEmpty()) {
            null
        } else {
            createSupabaseClient(url, key) {
                install(Auth) {
                    sessionManager = SavedSession(url)
                    codeVerifierCache = MemoryCodeVerifierCache()
                }
                install(Postgrest)
                install(Realtime)
            }
        }
        val old = connection.value
        connection.value = Connection(url, key, client)
        old?.client?.close()
        return client
    }

    /** Returns what went wrong, or null once signed in. The password isn't kept. */
    suspend fun signIn(url: String, key: String, email: String, password: String): String? {
        val address = url.trim().trimEnd('/')
        val cleanKey = key.trim()
        connectionProblem(address, cleanKey)?.let { return it }
        if (email.isBlank() || password.isEmpty()) return "Add your email and password."
        return withContext(scope.coroutineContext) {
            try {
                val current = connection.value?.takeIf { it.url == address && it.key == cleanKey }?.client
                val client = current ?: connect(address, cleanKey)!!
                client.auth.awaitInitialization()
                client.auth.signInWith(Email) {
                    this.email = email.trim()
                    this.password = password
                }
                preferences.setSharing(address, cleanKey)
                wanted.trySend(Unit)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Sign-in failed: ${e::class.simpleName}")
                e.sharingProblem()
            }
        }
    }

    /** Returns what went wrong, or null once changed. Goes straight to Supabase and isn't kept or logged here. */
    suspend fun changePassword(password: String): String? {
        if (password.length < MIN_PASSWORD) return "Use at least $MIN_PASSWORD characters."
        val auth = connection.value?.client?.auth ?: return "Sign in first."
        return withContext(scope.coroutineContext) {
            try {
                auth.updateUser { this.password = password }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Password change failed: ${e::class.simpleName}")
                e.passwordProblem()
            }
        }
    }

    /** Stops sharing. The foods and meals on this phone stay. */
    suspend fun signOut() = withContext(scope.coroutineContext) {
        val auth = connection.value?.client?.auth ?: return@withContext
        try {
            auth.signOut(SignOutScope.LOCAL)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Offline: forgetting the sign-in on this phone is enough
            auth.clearSession()
        }
    }

    fun syncNow() {
        wanted.trySend(Unit)
    }

    /** Shares changes both ways once, for when the app isn't on screen. Does nothing when signed out. */
    suspend fun syncOnce() {
        val current = connection.filterNotNull().first()
        val client = current.client ?: return
        if (!current.opened) client.auth.awaitInitialization()
        // Finishes in the app's scope, so a caller that can't wait doesn't cut it off
        scope.launch { sync(client) }.join()
    }

    /**
     * Makes sure there's a sign-in that hasn't run out. The library puts the sign-in down when
     * the app leaves the screen and stops renewing it, so an alarm has to pick it up again.
     */
    private suspend fun signedIn(auth: Auth): Boolean {
        if (auth.currentSessionOrNull() == null) auth.loadFromStorage(autoRefresh = false)
        val session = auth.currentSessionOrNull() ?: return false
        if (session.expiresAt.toEpochMilliseconds() < System.currentTimeMillis() + RENEW_WITHIN_MS) auth.refreshCurrentSession()
        return true
    }

    /**
     * Runs until cancelled. Shares changes as they're made, here or on the other phone. The screen,
     * a ringing timer and [com.mapgie.kitchensync.alarm.CookingTogetherService] can all ask for
     * this at once, and share one connection.
     */
    suspend fun keepUpToDate() {
        askers.update { it + 1 }
        try {
            awaitCancellation()
        } finally {
            askers.update { it - 1 }
        }
    }

    private suspend fun stayConnected() {
        // Only signing out ends it. When the app leaves the screen the library puts the sign-in
        // down, which shows as Loading, and the next sync picks it up again.
        combine(askers, state, connection) { asking, state, connection ->
            connection?.takeIf { asking > 0 && state !is SharingState.SignedOut && it.client != null }
        }.distinctUntilChanged().collectLatest { current ->
            val client = current?.client ?: return@collectLatest
            if (!current.opened) client.auth.awaitInitialization()
            coroutineScope {
                launch { dao.observeAll().map { docs -> docs.any { it.pending != null } to docs }.collect { (waiting, _) -> if (waiting) syncNow() } }
                // First, because with the app off screen this is what picks the sign-in back up to listen with
                scope.launch { sync(client) }.join()
                launch { listen(client) }
                while (true) {
                    // Finishes in the app's scope, so leaving the app doesn't cut off a change being sent
                    scope.launch { sync(client) }.join()
                    // The regular check covers a live connection that has quietly dropped
                    withTimeoutOrNull(CHECK_EVERY_MS) { wanted.receive() }
                    delay(GATHER_MS)
                }
            }
        }
    }

    private suspend fun listen(client: SupabaseClient) {
        val channel = client.channel("kitchen")
        try {
            coroutineScope {
                val changes = channel.postgresChangeFlow<PostgresAction>("public") { table = "kitchen_docs" }
                launch { changes.collect { syncNow() } }
                channel.subscribe()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Live updates unavailable: ${e::class.simpleName}")
        } finally {
            withContext(NonCancellable) { runCatching { client.realtime.removeChannel(channel) } }
        }
    }

    private suspend fun sync(client: SupabaseClient) = syncing.withLock {
        val url = connection.value?.takeIf { it.client === client }?.url ?: return@withLock
        val problem = try {
            if (!signedIn(client.auth)) return@withLock
            PlannerSync(dao, SupabaseKitchen(client)).sync(joining = preferences.sharing.first().sharedWith != url)
            preferences.setSharedWith(url)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Sync failed: ${e::class.simpleName}")
            e.sharingProblem()
        }
        val now = _state.value as? SharingState.SignedIn ?: return@withLock
        _state.value = if (problem == null) now.copy(lastShared = LocalTime.now(), problem = null) else now.copy(problem = problem)
    }

    private inner class SavedSession(private val url: String) : SessionManager {
        override suspend fun saveSession(session: UserSession) =
            preferences.setSession(url, JSON.encodeToString(UserSession.serializer(), session))

        override suspend fun loadSession(): UserSession? =
            preferences.session(url)?.let { runCatching { JSON.decodeFromString(UserSession.serializer(), it) }.getOrNull() }

        override suspend fun deleteSession() = preferences.setSession(url, null)
    }

    private companion object {
        val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        const val TAG = "KitchenSharing"
        const val MIN_PASSWORD = 8
        const val CHECK_EVERY_MS = 60_000L
        const val RENEW_WITHIN_MS = 2 * CHECK_EVERY_MS

        /** Waits a moment so that several quick taps go together. */
        const val GATHER_MS = 300L
    }
}
