package com.nexboard.ime.clipboard

import android.content.ClipboardManager
import android.content.Context

class ClipboardHistoryManager(private val context: Context) {
    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val items = ArrayDeque<String>()
    private val maxItems = 20

    private val listener = ClipboardManager.OnPrimaryClipChangedListener {
        captureCurrent()
    }

    fun start() {
        captureCurrent()
        clipboard.addPrimaryClipChangedListener(listener)
    }

    fun stop() {
        clipboard.removePrimaryClipChangedListener(listener)
    }

    fun captureCurrent() {
        val clip = clipboard.primaryClip ?: return
        if (clip.itemCount == 0) return
        val text = clip.getItemAt(0).coerceToText(context)?.toString()?.trim() ?: return
        if (text.isEmpty()) return
        items.remove(text)
        items.addFirst(text)
        while (items.size > maxItems) items.removeLast()
    }

    fun getItems(): List<String> = items.toList()

    fun clear() = items.clear()
}
