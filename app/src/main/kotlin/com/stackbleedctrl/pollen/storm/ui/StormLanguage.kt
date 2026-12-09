package com.stackbleedctrl.pollen.storm.ui

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import java.util.Locale

internal class StormStrings(context: Context, val language: String) {
    private val displayLocale = if (language == "fr") Locale.CANADA_FRENCH else Locale.CANADA
    private val resources = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocale(displayLocale) }
    ).resources
    // Only the APK's reviewed asset is a language source. Peer messages and gateway
    // responses cannot supply wording, mark it reviewed, or change fallback behaviour.
    private data class Pack(val strings: JSONObject, val reviewer: String, val reviewedOn: String)

    private val pack: Pack? = if (language == "mic") readPack(context) else null
    private val slots = Regex("""%[0-9]+\$[ds]""")

    val reviewer: String? get() = pack?.reviewer
    val reviewedOn: String? get() = pack?.reviewedOn
    fun get(@StringRes id: Int, vararg args: Any): String {
        val original = resources.getString(id)
        val candidate = (pack?.strings?.opt(resources.getResourceEntryName(id)) as? String).orEmpty()
        val template = if (candidate.isNotBlank() && placeholders(candidate) == placeholders(original)) {
            candidate
        } else if (pack == null) original else "English · $original"
        if (args.isEmpty()) return template
        return try {
            String.format(displayLocale, template, *args)
        } catch (_: java.util.IllegalFormatException) {
            "English · " + String.format(displayLocale, original, *args)
        }
    }

    private fun placeholders(text: String) = slots.findAll(text).map { it.value }.sorted().toList()

    fun date(time: Long): String = DateFormat.getDateTimeInstance(
        DateFormat.MEDIUM, DateFormat.SHORT, displayLocale
    ).format(Date(time))

    private fun readPack(context: Context): Pack? = runCatching {
        val document = context.assets.open("storm/languages/mic.json").bufferedReader().use { JSONObject(it.readText()) }
        require(document.getInt("version") == 1 && document.getString("language") == "mic")
        val review = document.getJSONObject("review")
        require(review.getString("status") == "approved" && review.getString("communityReviewer").isNotBlank())
        require(review.getString("reviewedOn").matches(Regex("""\d{4}-\d{2}-\d{2}""")))
        Pack(document.getJSONObject("strings"), review.getString("communityReviewer"), review.getString("reviewedOn"))
    }.getOrNull()
}

internal val LocalStormStrings = staticCompositionLocalOf<StormStrings> { error("Storm language missing") }

@Composable
internal fun words(@StringRes id: Int, vararg args: Any): String = LocalStormStrings.current.get(id, *args)
