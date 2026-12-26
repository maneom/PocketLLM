package com.cps.ai

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

data class Passage(val doc: String, val page: Int, val text: String)

/** Stores PDF and text files as small chunks and finds them by keyword. */
class DocStore(private val context: Context) : SQLiteOpenHelper(context, "docs.db", null, 1) {
    init { PDFBoxResourceLoader.init(context) }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE VIRTUAL TABLE chunks USING fts4(doc, page, body)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun add(uri: Uri): String {
        var name = "document"
        context.contentResolver.query(uri, null, null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
        }
        val input = checkNotNull(context.contentResolver.openInputStream(uri)) { "Cannot open file" }
        val pages: List<String> = input.use { stream ->
            if (name.endsWith(".pdf", ignoreCase = true)) {
                PDDocument.load(stream).use { pdf ->
                    val stripper = PDFTextStripper()
                    (1..pdf.numberOfPages).map { p ->
                        stripper.startPage = p
                        stripper.endPage = p
                        stripper.getText(pdf)
                    }
                }
            } else listOf(stream.bufferedReader().readText())
        }
        check(pages.any { it.isNotBlank() }) { "No text found (scanned PDFs are not supported)" }

        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("chunks", "doc = ?", arrayOf(name))
            pages.forEachIndexed { i, text ->
                // 700-character pieces that overlap by 100
                text.trim().windowed(700, 600, partialWindows = true).forEach { piece ->
                    db.insert("chunks", null, ContentValues().apply {
                        put("doc", name); put("page", i + 1); put("body", piece)
                    })
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return name
    }

    fun search(question: String, limit: Int = 2): List<Passage> {
        val skip = setOf("the", "and", "what", "how", "why", "are", "for", "with", "this", "that",
            "from", "does", "explain", "about", "paper", "document", "notes")
        val terms = question.lowercase().split(Regex("[^a-z0-9]+"))
            .filter { it.length > 2 && it !in skip }.distinct()
        if (terms.isEmpty()) return emptyList()

        val found = mutableListOf<Passage>()
        readableDatabase.rawQuery(
            "SELECT doc, page, body FROM chunks WHERE body MATCH ? LIMIT 500",
            arrayOf(terms.joinToString(" OR "))
        ).use { c ->
            while (c.moveToNext()) found.add(Passage(c.getString(0), c.getString(1).toInt(), c.getString(2)))
        }
        fun score(p: Passage) = terms.count { p.text.lowercase().contains(it) }
        return found.filter { score(it) >= minOf(2, terms.size) }.sortedByDescending { score(it) }.take(limit)
    }

    fun names(): List<String> {
        val list = mutableListOf<String>()
        readableDatabase.rawQuery("SELECT DISTINCT doc FROM chunks", null).use {
            while (it.moveToNext()) list.add(it.getString(0))
        }
        return list
    }

    fun delete(name: String) {
        writableDatabase.delete("chunks", "doc = ?", arrayOf(name))
    }
}

/** Downloads, imports and deletes the model file. */
class ModelStore(private val context: Context) {
    private val dir = checkNotNull(context.getExternalFilesDir(null)) { "Storage not available" }
    val file = File(dir, "model.litertlm")
    private val part = File(dir, "model.part")
    private val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val prefs = context.getSharedPreferences("model", Context.MODE_PRIVATE)

    val downloading get() = prefs.getLong("id", -1L) != -1L

    fun startDownload(url: String) {
        part.delete()
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("CPS AI model")
            .setDestinationInExternalFilesDir(context, null, part.name)
        prefs.edit().putLong("id", manager.enqueue(request)).apply()
    }

    /** Returns a status text while downloading, or null when finished. Throws if it failed. */
    fun progress(): String? {
        val query = DownloadManager.Query().setFilterById(prefs.getLong("id", -1L))
        manager.query(query).use { c ->
            if (!c.moveToFirst()) fail("Download was cancelled")
            fun num(column: String) = c.getLong(c.getColumnIndexOrThrow(column))
            when (num(DownloadManager.COLUMN_STATUS).toInt()) {
                DownloadManager.STATUS_FAILED -> fail("Download failed, code ${num(DownloadManager.COLUMN_REASON)}")
                DownloadManager.STATUS_SUCCESSFUL -> {
                    prefs.edit().remove("id").apply()
                    file.delete()
                    check(part.renameTo(file)) { "Could not save model" }
                    return null
                }
                else -> {
                    val done = num(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR) / 1_000_000
                    return "Downloading model: $done MB"
                }
            }
        }
    }

    private fun fail(message: String): Nothing {
        prefs.edit().remove("id").apply()
        error(message)
    }

    fun import(uri: Uri) {
        val input = checkNotNull(context.contentResolver.openInputStream(uri)) { "Cannot open file" }
        input.use { i -> part.outputStream().use { o -> i.copyTo(o) } }
        file.delete()
        check(part.renameTo(file)) { "Could not save model" }
    }

    fun delete() {
        file.delete()
    }
}
