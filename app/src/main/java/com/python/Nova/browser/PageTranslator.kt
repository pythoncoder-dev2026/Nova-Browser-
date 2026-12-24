package com.python.Nova.browser

import android.webkit.WebView
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * On-device page translator powered by ML Kit Language ID + Translation.
 * Supports Hindi ("hi"), English ("en"), and any ML Kit supported language pair.
 * Language models are NEVER bundled in the APK — they download on demand and can be deleted anytime.
 * Preserves original text node values in a JS map so "Show Original" restores instantly.
 */
object PageTranslator {

    data class TranslateResult(
        val detectedLanguage: String,
        val translatedCount: Int
    )

    suspend fun listDownloadedModels(): Result<List<String>> = runCatching {
        val manager = RemoteModelManager.getInstance()
        val models = manager.getDownloadedModels(TranslateRemoteModel::class.java).await()
        models.map { it.language }.sorted()
    }

    suspend fun deleteDownloadedModel(langCode: String): Result<Unit> = runCatching {
        val manager = RemoteModelManager.getInstance()
        val model = TranslateRemoteModel.Builder(langCode).build()
        manager.deleteDownloadedModel(model).await()
    }

    fun languageDisplayName(code: String): String =
        Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
            .ifBlank { code.uppercase() }

    private suspend fun <T> com.google.android.gms.tasks.Task<T>.await(): T =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { res -> if (cont.isActive) cont.resume(res) }
            addOnFailureListener { err -> if (cont.isActive) cont.resumeWithException(err) }
            addOnCanceledListener { cont.cancel() }
        }

    suspend fun translateWebViewPage(
        webView: WebView,
        targetLangCode: String,
        onStatus: (String) -> Unit
    ): Result<TranslateResult> = runCatching {
        onStatus("Extracting page text...")
        val nodes = extractTextNodes(webView)
        if (nodes.isEmpty()) error("No translatable text found on this page.")

        val sample = nodes.take(12).joinToString(" ").take(600)
        onStatus("Detecting language...")
        val identifier = LanguageIdentification.getClient()
        val detectedBcp = runCatching { identifier.identifyLanguage(sample).await() }
            .getOrDefault("und")
        identifier.close()

        val sourceLang = when {
            detectedBcp == "und" || detectedBcp.isBlank() -> if (targetLangCode == "hi") TranslateLanguage.ENGLISH else TranslateLanguage.HINDI
            else -> TranslateLanguage.fromLanguageTag(detectedBcp) ?: TranslateLanguage.ENGLISH
        }
        val targetLang = TranslateLanguage.fromLanguageTag(targetLangCode) ?: TranslateLanguage.HINDI

        if (sourceLang == targetLang) {
            return@runCatching TranslateResult(sourceLang, 0)
        }

        onStatus("Preparing on-device $sourceLang → $targetLang model...")
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceLang)
            .setTargetLanguage(targetLang)
            .build()
        val translator = Translation.getClient(options)
        try {
            val conditions = DownloadConditions.Builder().build()
            translator.downloadModelIfNeeded(conditions).await()

            onStatus("Translating ${nodes.size} text segments...")
            val translated = mutableListOf<String>()
            for (text in nodes) {
                val out = runCatching { translator.translate(text).await() }.getOrDefault(text)
                translated.add(out)
            }
            applyTranslatedNodes(webView, translated)
            TranslateResult(sourceLang, translated.size)
        } finally {
            translator.close()
        }
    }

    fun restoreOriginalPage(webView: WebView) {
        val js = """
            (function(){
              var map = window.__novaOrigText;
              if (!map) return;
              for (var i = 0; i < map.length; i++) {
                try { map[i].node.nodeValue = map[i].orig; } catch(e) {}
              }
              window.__novaOrigText = null;
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private suspend fun extractTextNodes(webView: WebView): List<String> =
        suspendCancellableCoroutine { cont ->
            val js = """
                (function(){
                  if (window.__novaOrigText) {
                    return JSON.stringify(window.__novaOrigText.map(function(x){ return x.orig; }));
                  }
                  var walker = document.createTreeWalker(document.body || document.documentElement, NodeFilter.SHOW_TEXT, null, false);
                  var list = [];
                  var saved = [];
                  var skipTags = {SCRIPT:1, STYLE:1, NOSCRIPT:1, CODE:1, PRE:1, TEXTAREA:1, INPUT:1};
                  var node;
                  while ((node = walker.nextNode()) && list.length < 180) {
                    var parent = node.parentNode;
                    if (!parent || skipTags[parent.tagName]) continue;
                    var text = (node.nodeValue || '').trim();
                    if (text.length < 3 || text.length > 500) continue;
                    saved.push({node: node, orig: node.nodeValue});
                    list.push(text);
                  }
                  window.__novaOrigText = saved;
                  return JSON.stringify(list);
                })();
            """.trimIndent()
            webView.post {
                webView.evaluateJavascript(js) { raw ->
                    val decoded = if (raw.isNullOrBlank() || raw == "null") "[]"
                    else runCatching { JSONObject("{\"v\":$raw}").getString("v") }.getOrDefault("[]")
                    val out = mutableListOf<String>()
                    runCatching {
                        val arr = JSONArray(decoded)
                        for (i in 0 until arr.length()) out.add(arr.optString(i))
                    }
                    if (cont.isActive) cont.resume(out)
                }
            }
        }

    private fun applyTranslatedNodes(webView: WebView, translated: List<String>) {
        val arr = JSONArray()
        translated.forEach { arr.put(it) }
        val payload = JSONObject.quote(arr.toString())
        val js = """
            (function(){
              var map = window.__novaOrigText;
              if (!map) return;
              var tr = JSON.parse($payload);
              for (var i = 0; i < Math.min(map.length, tr.length); i++) {
                try { map[i].node.nodeValue = tr[i]; } catch(e) {}
              }
            })();
        """.trimIndent()
        webView.post {
            webView.evaluateJavascript(js, null)
        }
    }
}
