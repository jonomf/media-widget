package com.jono.audiobookwidget

import android.app.Activity
import android.app.BroadcastOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject

/**
 * Media as a ring in Flick (com.jono.flick; its docs/ZONES.md is the contract): what's playing, and a
 * ring of controls and recent items. Flick opens [FlickPickActivity] with the key of what was picked.
 */
object FlickLink {
    const val PKG = "com.jono.flick"
    const val ACTION_PICK = "com.jono.audiobookwidget.action.FLICK_PICK"
    const val ACTION_REQUEST = "com.jono.audiobookwidget.action.ZONE_REQUEST"
    private const val ACTION_ZONE = "com.jono.flick.action.ZONE"
    private const val CERT = "3F89159BCC57A8125131B6D49511BE9D54010D77B560B7450EEEC2681D140579"
    private val certBytes: ByteArray by lazy { CERT.chunked(2).map { it.toInt(16).toByte() }.toByteArray() }

    /** An item as Flick shows it. */
    class Item(val key: String, val profile: Profile, val title: String, val sub: String?, val art: String?)

    @Volatile private var lastSent: String? = null

    fun installed(ctx: Context): Boolean = try {
        ctx.packageManager.hasSigningCertificate(PKG, certBytes, PackageManager.CERT_INPUT_SHA256)
    } catch (e: Exception) {
        false
    }

    private fun act(key: String, label: String, glyph: String, art: String? = null) =
        JSONObject().put("key", key).put("label", label).put("glyph", glyph).apply { if (art != null) put("art", art) }

    /** Directions never move: up plays or pauses, right and left skip, below are the recent items by type. */
    private fun ring(items: List<Item>, now: Item?, playing: Boolean, live: Boolean): JSONArray {
        val out = JSONArray()
        fun at(dir: Int, o: JSONObject) = out.put(o.put("at", dir))
        if (now != null) at(0, act("toggle", if (playing) "Pause" else "Play", if (playing) "⏸" else "▶"))
        if (live) {
            at(1, act("fwd", "+30 s", "↻"))
            at(2, act("next", "Next", "⏭"))
            at(6, act("prev", "Previous", "⏮"))
            at(7, act("back", "−30 s", "↺"))
        }
        fun recent(dir: Int, p: Profile, glyph: String) {
            val of = items.filter { it.profile == p }.take(8)
            if (of.isEmpty()) return
            at(dir, JSONObject().put("label", p.label).put("glyph", glyph).put("ring", JSONArray(of.map { act("play:" + it.key, it.title, glyph, it.art) })))
        }
        recent(3, Profile.MUSIC, "🎵")
        recent(4, Profile.BOOKS, "📖")
        recent(5, Profile.PODCASTS, "🎙")
        return out
    }

    /** Hands Flick the zone when it changed ([force]: whatever it is). Never throws. */
    fun push(ctx: Context, force: Boolean = false) {
        try {
            if (!installed(ctx) || !Media.hasAccess(ctx)) return
            val items = WidgetRenderer.flickItems(ctx)
            val now = WidgetRenderer.flickNow(ctx)
            val c = now?.let { Media.controllerFor(ctx, it.second) }
            val playing = c != null && Media.isPlaying(c)
            val i = now?.first
            val state = JSONObject()
                .put("glyph", if (i == null) "♪" else if (playing) "▶" else "⏸")
                .put("title", i?.title ?: "Nothing yet")
                .put("line", i?.sub.orEmpty())
                .put("on", playing)
                .apply { i?.art?.let { put("art", it) } }
            val o = JSONObject().put("v", 1).put("state", state).put("ring", ring(items, i, playing, c != null))
            val same = o.toString()
            synchronized(this) {
                if (!force && same == lastSent) return
                lastSent = same
            }
            val b = Intent(ACTION_ZONE).setPackage(PKG).putExtra("zone", "media")
                .putExtra("json", o.put("at", System.currentTimeMillis()).toString())
            if (Build.VERSION.SDK_INT >= 34) {
                ctx.sendBroadcast(b, null, BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle())
            } else {
                ctx.sendBroadcast(b)
            }
        } catch (e: Exception) {
            // The next change sends it again.
        }
    }
}

/** Flick asks for a fresh zone (it holds com.jono.audiobookwidget.permission.FLICK). */
class FlickRequestReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == FlickLink.ACTION_REQUEST) FlickLink.push(ctx, force = true)
    }
}

/** What was picked on the ring in Flick: does it and closes, never shown (only Flick may open it). */
class FlickPickActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == FlickLink.ACTION_PICK) intent.getStringExtra("key")?.let { pick(it) }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private fun pick(key: String) {
        val now = WidgetRenderer.flickNow(this)
        val c = now?.let { Media.controllerFor(this, it.second) }
        when {
            key.startsWith("play:") -> WidgetRenderer.flickPlay(this, key.removePrefix("play:"))
            // Its app isn't running: ask it to carry on where it was.
            key == "toggle" -> if (c != null) Media.togglePlay(c) else now?.let { WidgetRenderer.flickPlay(this, it.first.key) }
            c == null -> {}
            key == "next" -> c.transportControls.skipToNext()
            key == "prev" -> c.transportControls.skipToPrevious()
            key == "fwd" -> Media.seekBy(c, 30_000L)
            key == "back" -> Media.seekBy(c, -30_000L)
        }
    }
}
