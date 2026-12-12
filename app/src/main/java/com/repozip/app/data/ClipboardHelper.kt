package com.repozip.app.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

object ClipboardHelper {
    fun copyText(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun buildRawUrl(owner: String, repo: String, branch: String, path: String): String {
        val cleanBranch = branch.ifBlank { "main" }
        val cleanPath = path.trimStart('/')
        return "https://raw.githubusercontent.com/$owner/$repo/$cleanBranch/$cleanPath"
    }

    fun buildLoadstring(rawUrl: String): String {
        return "loadstring(game:HttpGet(\"$rawUrl\"))()"
    }
}
