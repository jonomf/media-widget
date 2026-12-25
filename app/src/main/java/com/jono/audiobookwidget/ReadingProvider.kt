package com.jono.audiobookwidget

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.MediaMetadata
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tells the Story Atlas app (jonomf/story-atlas, android/) which audiobooks are being read and how far in,
 * so it can follow along. It stays on the phone: this app has no internet permission, and only apps signed
 * with the same key as this one get an answer. Read-only.
 *
 * call(uri, "reading") returns a Bundle with "json":
 *   { status: "ok" | "noaccess", books: [{ title, chapter, author, posMs, durMs, queueIndex, queueSize, playing, at }] }
 * Newest first. posMs/durMs are within what the player calls the current item (a chapter, or the whole
 * book); -1 when unknown. queueIndex/queueSize are set only when the player's queue is the book's chapters.
 */
class ReadingProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return null
        if (ctx.packageManager.checkSignatures(Binder.getCallingUid(), Process.myUid()) != PackageManager.SIGNATURE_MATCH) {
            throw SecurityException("Only apps signed with this app's key can read this")
        }
        if (method != "reading") return null
        val token = Binder.clearCallingIdentity()
        try {
            val books = JSONArray()
            Store.recents(ctx).forEach { books.put(describe(it)) }
            val json = JSONObject()
                .put("status", if (Media.hasAccess(ctx)) "ok" else "noaccess")
                .put("books", books)
            return Bundle().apply { putString("json", json.toString()) }
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    private fun describe(book: BookStore.Book): JSONObject {
        val ctx = context!!
        // The live position if the app's session is still on this book, else where it was last seen.
        val c = Media.controllerFor(ctx, book.pkg)?.takeIf { Store.isShowing(it, book) }
        val saved = Store.position(ctx, book)
        val pos = c?.let { Media.positionMs(it) } ?: saved.first
        val dur = c?.let { Media.duration(it) }?.takeIf { it > 0L } ?: saved.second
        val known = pos >= 0L && dur > 0L && pos <= dur
        val queue = c?.let { chapterQueue(it) }
        return JSONObject()
            .put("title", book.title)
            .put("chapter", book.chapter ?: "")
            .put("author", book.author ?: "")
            .put("posMs", if (known) pos else -1L)
            .put("durMs", if (known) dur else -1L)
            .put("queueIndex", queue?.first ?: -1)
            .put("queueSize", queue?.second ?: 0)
            .put("playing", c != null && Media.isPlaying(c))
            .put("at", book.lastPlayed)
    }

    /** Index and size of the player's queue, if its active entry is the current chapter. */
    private fun chapterQueue(c: android.media.session.MediaController): Pair<Int, Int>? {
        val queue = c.queue ?: return null
        val active = c.playbackState?.activeQueueItemId ?: return null
        val index = queue.indexOfFirst { it.queueId == active }
        if (index < 0) return null
        val title = c.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim() ?: return null
        val album = c.metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)?.trim()
        val entry = queue[index].description?.title?.toString()?.trim()
        return if (entry.equals(title, ignoreCase = true) && title != album) index to queue.size else null
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?,
    ) = 0
}
