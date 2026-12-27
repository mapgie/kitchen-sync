package com.mapgie.kitchensync.data.sharing

import io.github.jan.supabase.exceptions.HttpRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException
import java.net.URI
import java.util.Base64

/** What's wrong with a typed database address or key, or null when they look right. */
internal fun connectionProblem(url: String, key: String): String? {
    val address = runCatching { URI(url) }.getOrNull()
    return when {
        address?.scheme != "https" || address.host.isNullOrEmpty() -> "The address should look like https://yourproject.supabase.co"
        key.isEmpty() -> "Add the publishable key."
        // These skip every access rule, so they should never be on a phone
        isSecretKey(key) -> "That’s a secret key, which opens the whole database. Use the publishable (or anon) key."
        else -> null
    }
}

private fun isSecretKey(key: String): Boolean {
    if (key.startsWith("sb_secret_")) return true
    val claims = key.split(".").getOrNull(1) ?: return false
    val role = runCatching {
        (Json.parseToJsonElement(String(Base64.getUrlDecoder().decode(claims))) as JsonObject)["role"] as? JsonPrimitive
    }.getOrNull()
    return role?.content == "service_role"
}

/** Says what went wrong in words. Never the raw message, which can include the key and the request. */
internal fun Throwable.sharingProblem(): String {
    val text = message.orEmpty()
    fun says(part: String) = text.contains(part, ignoreCase = true)
    return when {
        this is HttpRequestException || this is HttpRequestTimeoutException || this is IOException ->
            "Can’t reach the database. Changes are safe on this phone and will be shared later."
        says("invalid login credentials") || says("invalid_credentials") -> "That email or password isn’t right."
        says("email not confirmed") -> "This account’s email still needs confirming in Supabase."
        says("invalid api key") -> "That key doesn’t belong to this address."
        says("not a member of this kitchen") -> "This account isn’t on the kitchen’s member list yet."
        says("schema cache") || says("could not find the function") ->
            "This database isn’t set up for Kitchen Sync yet. Run supabase/schema.sql in it, then try again."
        says("jwt expired") || says("refresh token") -> "You’ve been signed out. Sign in again."
        else -> "Sharing isn’t working right now (${this::class.simpleName})."
    }
}
