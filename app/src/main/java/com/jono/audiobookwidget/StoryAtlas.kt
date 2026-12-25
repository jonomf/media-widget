package com.jono.audiobookwidget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.net.Uri
import android.os.Bundle

/**
 * Opens Story Atlas (jonomf/story-atlas, a spoiler-safe map of a book's people and places) at the spot
 * you're listening to. With the Story Atlas app installed, this opens the app, which reads the position itself
 * (ReadingProvider) and keeps following. Without it, this opens the web page with the spot in the link. Nothing is sent anywhere by this app: it only opens a link, and the browser does
 * the rest, so the app stays offline (see README).
 *
 * Link: <URL>#listen--<book>--<chapter>--<pct><unit>
 *   book, chapter: as the player names them, lowercased, everything but letters and digits turned into
 *   single hyphens (so "--" can separate the parts);
 *   pct: 0–100 through the current item; unit: c if the item looks like one chapter, b if it is the
 *   whole book (longer than 6 hours). Empty when the app reports no position.
 * Story Atlas matches the book by title and the chapter by name, or asks once which chapter it is.
 */
object StoryAtlas {
    const val URL = "https://claude.ai/artifact/XNbsbg1xjcHvNNYMGdTo4z"
    const val APP_PKG = "com.jono.storyatlas"
    private const val SHORTCUT = "story_atlas"
    private const val WHOLE_BOOK_MS = 6 * 60 * 60 * 1000L

    fun slug(s: String?): String =
        (s ?: "").lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

    /** The book being listened to (the selected Libby/Audible book), or null if there is none. */
    fun currentBook(ctx: Context): BookStore.Book? =
        Store.current(ctx, Store.selected(ctx)) ?: Store.recents(ctx).firstOrNull()

    fun link(ctx: Context): Uri {
        val book = currentBook(ctx) ?: return Uri.parse(URL)
        var pct = ""
        var unit = "c"
        // Only trust the live position if the app's session is still on this book.
        val c = Media.controllerFor(ctx, book.pkg)
        val md = c?.metadata
        val sameBook = md != null && (md.getString(MediaMetadata.METADATA_KEY_ALBUM) == book.title ||
            md.getString(MediaMetadata.METADATA_KEY_TITLE) == book.title)
        if (c != null && sameBook) {
            val pos = Media.positionMs(c)
            val dur = Media.duration(c)
            if (pos != null && dur > 0L) {
                pct = ((pos * 100) / dur).coerceIn(0L, 100L).toString()
                if (dur > WHOLE_BOOK_MS) unit = "b"
            }
        }
        val hash = "listen--${slug(book.title)}--${slug(book.chapter)}--$pct$unit"
        return Uri.parse("$URL#$hash")
    }

    fun intent(ctx: Context): Intent =
        ctx.packageManager.getLaunchIntentForPackage(APP_PKG)?.putExtra("follow", true)
            ?: Intent(Intent.ACTION_VIEW, link(ctx)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun open(ctx: Context) {
        try {
            ctx.startActivity(intent(ctx))
        } catch (_: Exception) {
        }
    }

    /** "Story Atlas" in the app icon's long-press menu. Cheap: does nothing once it exists. */
    fun syncShortcut(ctx: Context) {
        try {
            val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return
            if (sm.dynamicShortcuts.any { it.id == SHORTCUT }) return
            val info = ShortcutInfo.Builder(ctx, SHORTCUT)
                .setShortLabel("Story Atlas")
                .setLongLabel("Open this book in Story Atlas")
                .setIcon(Icon.createWithResource(ctx, R.drawable.ic_bookmark))
                .setIntent(Intent(ctx, StoryAtlasActivity::class.java).setAction(Intent.ACTION_VIEW))
                .build()
            sm.addDynamicShortcuts(listOf(info))
        } catch (_: Exception) {
        }
    }
}

/** Opened by the app-icon shortcut: works out the link at that moment, opens it and closes. */
class StoryAtlasActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StoryAtlas.open(this)
        finish()
    }
}
