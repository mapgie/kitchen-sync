package com.mapgie.kitchensync.alarm

import android.content.Intent
import java.time.Instant

private const val EXTRA_IDS = "alert_ids"
private const val EXTRA_TICK_IDS = "alert_tick_ids"
private const val EXTRA_TITLE = "alert_title"
private const val EXTRA_TEXT = "alert_text"
private const val EXTRA_AT = "alert_at"

fun Intent.putAlert(alert: Alert): Intent = this
    .putExtra(EXTRA_IDS, alert.ids.toTypedArray())
    .putExtra(EXTRA_TICK_IDS, alert.tickIds.toTypedArray())
    .putExtra(EXTRA_TITLE, alert.title)
    .putExtra(EXTRA_TEXT, alert.text)
    .putExtra(EXTRA_AT, alert.at.toEpochMilli())

fun Intent.alert(): Alert? = getStringArrayExtra(EXTRA_IDS)?.let { ids ->
    Alert(
        ids = ids.toList(),
        tickIds = getStringArrayExtra(EXTRA_TICK_IDS).orEmpty().toList(),
        title = getStringExtra(EXTRA_TITLE).orEmpty(),
        text = getStringExtra(EXTRA_TEXT).orEmpty(),
        at = Instant.ofEpochMilli(getLongExtra(EXTRA_AT, 0)),
    )
}
