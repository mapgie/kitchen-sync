package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.mapgie.kitchensync.data.preferences.AppPreferencesStore
import com.mapgie.kitchensync.data.preferences.SharingPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** See KitchenAccessTest for the other half: what someone who does have the address and key can read. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class NothingPrivateShipsTest {

    @get:Rule val decisions = ProtectsDecisions()

    @Test
    @Decision("Installing the app gives nobody access to anyone's kitchen: no address or key ships in it.")
    fun `a newly installed app has no database to connect to`() = runBlocking {
        val phone = ApplicationProvider.getApplicationContext<Application>()
        assertEquals(SharingPreferences(url = "", key = "", sharedWith = ""), AppPreferencesStore(phone).sharing.first())
    }

    @Test
    @Decision("Installing the app gives nobody access to anyone's kitchen: no address or key ships in it.")
    fun `nothing the app is built from holds a database address or key`() {
        // Unit tests run in the app's own folder
        val project = File("..").canonicalFile
        val sources = File("src/main").walk().filter { it.isFile } +
            listOf("build.gradle.kts", "app/build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradle/libs.versions.toml")
                .map { File(project, it) }
        val files = sources.toList()
        assertTrue("found only ${files.size} files to check", files.size > 50)
        // Names the file and never the match, because this output is public
        val leaks = files.flatMap { file ->
            val text = file.readText(Charsets.ISO_8859_1)
            PRIVATE.filterValues { it.containsMatchIn(text) }.keys.map { "$it in ${file.path}" }
        }
        assertTrue(leaks.joinToString("\n"), leaks.isEmpty())
    }

    private companion object {
        val PRIVATE = mapOf(
            // Real projects have 20 letters and digits here, unlike the example shown in Settings
            "a Supabase address" to Regex("""\b[a-z0-9]{20}\.supabase\.(co|in)\b"""),
            "a database address" to Regex("""postgres(ql)?://"""),
            "a Supabase key" to Regex("""sb_(publishable|secret)_[A-Za-z0-9_-]{16,}"""),
            "an older Supabase key" to Regex("""eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}"""),
        )
    }
}
