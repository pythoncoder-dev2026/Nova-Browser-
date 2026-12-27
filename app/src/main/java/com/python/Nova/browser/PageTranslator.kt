package com.python.Nova.browser

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.webkit.WebView
import com.google.mlkit.common.MlKit
import com.google.mlkit.common.MlKitException
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.python.Nova.logging.DevLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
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

    private const val LOG_TAG = "PageTranslator"

    /** Core languages shown prominently in Settings > Downloaded translation models. */
    val CORE_MODEL_LANGUAGES: List<String> = listOf(
        TranslateLanguage.HINDI,
        TranslateLanguage.ENGLISH
    )

    data class TranslateResult(
        val detectedLanguage: String,
        val translatedCount: Int
    )

    private class ModelUserError(
        val englishMessage: String,
        val hindiMessage: String,
        cause: Throwable? = null
    ) : Exception(englishMessage, cause)

    private fun ensureModelManager(context: Context): RemoteModelManager {
        val appCtx = context.applicationContext
        return try {
            RemoteModelManager.getInstance()
        } catch (firstErr: Throwable) {
            DevLogger.warn(
                LOG_TAG,
                "RemoteModelManager.getInstance() failed on first attempt; retrying MlKit.initialize()",
                throwable = firstErr
            )
            runCatching { MlKit.initialize(appCtx) }
                .onFailure { initErr ->
                    DevLogger.warn(
                        LOG_TAG,
                        "MlKit.initialize() fallback returned an error (may already be initialized)",
                        throwable = initErr
                    )
                }
            RemoteModelManager.getInstance()
        }
    }

    private fun ensureMlKitContext(context: Context) {
        val appCtx = context.applicationContext
        try {
            RemoteModelManager.getInstance()
        } catch (firstErr: Throwable) {
            DevLogger.warn(
                LOG_TAG,
                "ML Kit not initialized yet; calling MlKit.initialize()",
                throwable = firstErr
            )
            runCatching { MlKit.initialize(appCtx) }
        }
    }

    fun isNetworkConnected(context: Context): Boolean = runCatching {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching true
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    fun isWifiConnected(context: Context): Boolean = runCatching {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching false
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }.getOrDefault(false)

    private fun normalizeLangCode(langCode: String): String {
        val trimmed = langCode.trim().lowercase(Locale.ROOT)
        return TranslateLanguage.fromLanguageTag(trimmed) ?: trimmed
    }

    suspend fun listDownloadedModels(context: Context): Result<List<String>> = try {
        val manager = ensureModelManager(context)
        val rawModels = manager.getDownloadedModels(TranslateRemoteModel::class.java).await()
        val codes = rawModels.orEmpty()
            .mapNotNull { model -> model?.language?.trim()?.lowercase(Locale.ROOT)?.takeIf(String::isNotEmpty) }
            .distinct()
            .sorted()
        Result.success(codes)
    } catch (ce: CancellationException) {
        throw ce
    } catch (err: Throwable) {
        DevLogger.error(LOG_TAG, "Failed to list downloaded translation models", throwable = err)
        Result.failure(err)
    }

    suspend fun isModelDownloaded(context: Context, langCode: String): Result<Boolean> = try {
        val code = normalizeLangCode(langCode)
        val valid = TranslateLanguage.fromLanguageTag(code)
            ?: throw ModelUserError(
                englishMessage = "This language ($langCode) is not supported for offline translation.",
                hindiMessage = "यह भाषा ($langCode) ऑफ़लाइन अनुवाद के लिए समर्थित नहीं है।"
            )
        val manager = ensureModelManager(context)
        val model = TranslateRemoteModel.Builder(valid).build()
        val downloaded = manager.isModelDownloaded(model).await() == true
        Result.success(downloaded)
    } catch (ce: CancellationException) {
        throw ce
    } catch (err: Throwable) {
        DevLogger.error(LOG_TAG, "Failed to check downloaded status for model '$langCode'", throwable = err)
        Result.failure(err)
    }

    suspend fun downloadModel(
        context: Context,
        langCode: String,
        wifiOnly: Boolean = false
    ): Result<Unit> = try {
        val appCtx = context.applicationContext
        val code = normalizeLangCode(langCode)
        val valid = TranslateLanguage.fromLanguageTag(code)
            ?: throw ModelUserError(
                englishMessage = "This language ($langCode) is not supported for offline translation.",
                hindiMessage = "यह भाषा ($langCode) ऑफ़लाइन अनुवाद के लिए समर्थित नहीं है।"
            )
        val name = languageDisplayName(valid)
        val manager = ensureModelManager(appCtx)
        val model = TranslateRemoteModel.Builder(valid).build()

        val alreadyDownloaded = runCatching { manager.isModelDownloaded(model).await() == true }
            .getOrDefault(false)
        if (alreadyDownloaded) {
            return Result.success(Unit)
        }

        if (!isNetworkConnected(appCtx)) {
            throw ModelUserError(
                englishMessage = "No internet connection. Connect to the internet and try downloading $name again.",
                hindiMessage = "इंटरनेट कनेक्शन नहीं है। इंटरनेट से कनेक्ट करके $name फिर से डाउनलोड करें।"
            )
        }
        if (wifiOnly && !isWifiConnected(appCtx)) {
            throw ModelUserError(
                englishMessage = "Wi-Fi only is turned on. Connect to Wi-Fi or turn off \"Wi-Fi only\" to download $name.",
                hindiMessage = "\"केवल Wi-Fi\" चालू है। $name डाउनलोड करने के लिए Wi-Fi से कनेक्ट करें या यह विकल्प बंद करें।"
            )
        }

        val conditions = DownloadConditions.Builder().apply {
            if (wifiOnly) requireWifi()
        }.build()

        DevLogger.info(LOG_TAG, "Starting download for translation model '$valid' (wifiOnly=$wifiOnly)")
        manager.download(model, conditions).await()

        val verified = runCatching { manager.isModelDownloaded(model).await() == true }
            .getOrDefault(false)
        if (!verified) {
            throw ModelUserError(
                englishMessage = "$name model download did not finish. Please check your connection and storage, then retry.",
                hindiMessage = "$name मॉडल डाउनलोड पूरा नहीं हो पाया। कनेक्शन और स्टोरेज जांचकर फिर से प्रयास करें।"
            )
        }
        DevLogger.info(LOG_TAG, "Finished downloading translation model '$valid'")
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (err: Throwable) {
        DevLogger.error(
            LOG_TAG,
            "Failed to download translation model '$langCode' (wifiOnly=$wifiOnly)",
            throwable = err
        )
        Result.failure(err)
    }

    suspend fun deleteDownloadedModel(context: Context, langCode: String): Result<Unit> = try {
        val code = normalizeLangCode(langCode)
        val valid = TranslateLanguage.fromLanguageTag(code)
            ?: throw ModelUserError(
                englishMessage = "This language ($langCode) is not supported for offline translation.",
                hindiMessage = "यह भाषा ($langCode) ऑफ़लाइन अनुवाद के लिए समर्थित नहीं है।"
            )
        val manager = ensureModelManager(context)
        val model = TranslateRemoteModel.Builder(valid).build()
        manager.deleteDownloadedModel(model).await()
        DevLogger.info(LOG_TAG, "Deleted translation model '$valid'")
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (err: Throwable) {
        DevLogger.error(LOG_TAG, "Failed to delete translation model '$langCode'", throwable = err)
        Result.failure(err)
    }

    fun languageDisplayName(code: String): String = when (code.trim().lowercase(Locale.ROOT)) {
        TranslateLanguage.HINDI -> "Hindi"
        TranslateLanguage.ENGLISH -> "English"
        else -> Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
            .ifBlank { code.uppercase(Locale.ROOT) }
    }

    fun languageDisplayLabel(code: String): String = when (code.trim().lowercase(Locale.ROOT)) {
        TranslateLanguage.HINDI -> "Hindi (हिन्दी)"
        TranslateLanguage.ENGLISH -> "English"
        else -> languageDisplayName(code)
    }

    /**
     * Converts any ML Kit / network / initialization exception into a clear plain-language message.
     * Never exposes raw exception names or "null object reference" strings in the UI.
     */
    fun friendlyErrorMessage(error: Throwable, isHindi: Boolean = false): String {
        if (error is ModelUserError) {
            return if (isHindi) error.hindiMessage else error.englishMessage
        }

        val root = generateSequence(error) { it.cause }.lastOrNull() ?: error
        val msgLower = listOfNotNull(error.message, root.message)
            .joinToString(" ")
            .lowercase(Locale.ROOT)

        val mlKitErr = (error as? MlKitException) ?: (root as? MlKitException)
        if (mlKitErr != null) {
            return when (mlKitErr.errorCode) {
                MlKitException.NOT_ENOUGH_SPACE ->
                    if (isHindi) "स्टोरेज कम है। अनुवाद मॉडल डाउनलोड करने के लिए कम से कम 50 MB जगह खाली करें।"
                    else "Not enough storage space. Free up at least 50 MB and try again."
                MlKitException.UNAVAILABLE,
                MlKitException.DEADLINE_EXCEEDED ->
                    if (isHindi) "अनुवाद सेवा अभी उपलब्ध नहीं है। अपना इंटरनेट कनेक्शन जांचकर फिर से प्रयास करें।"
                    else "Translation service is temporarily unavailable. Check your connection and try again."
                MlKitException.NETWORK_ISSUE ->
                    if (isHindi) "नेटवर्क त्रुटि के कारण मॉडल डाउनलोड नहीं हो सका। कनेक्शन जांचें।"
                    else "Could not reach the download server. Check your internet connection and retry."
                MlKitException.CANCELLED ->
                    if (isHindi) "डाउनलोड रद्द हो गया।"
                    else "Download was cancelled."
                MlKitException.UNAUTHENTICATED,
                MlKitException.PERMISSION_DENIED ->
                    if (isHindi) "मॉडल डाउनलोड करने की अनुमति अस्वीकार हो गई। कृपया फिर से प्रयास करें।"
                    else "Permission to access the translation service was denied. Please try again."
                MlKitException.NOT_FOUND ->
                    if (isHindi) "यह भाषा मॉडल अभी उपलब्ध नहीं है।"
                    else "This language model could not be found."
                else ->
                    if (isHindi) "अनुवाद सेवा में समस्या आई। कृपया फिर से प्रयास करें (विवरण Developer Logs में है)।"
                    else "Translation service encountered an error. Please retry (details saved to Developer Logs)."
            }
        }

        if (root is UnknownHostException || root is ConnectException || root is SocketTimeoutException || root is IOException) {
            return if (isHindi) {
                "इंटरनेट से कनेक्ट नहीं हो सका। नेटवर्क जांचकर फिर से प्रयास करें।"
            } else {
                "Could not connect to download the language model. Check your internet connection and try again."
            }
        }

        if (error is NullPointerException ||
            root is NullPointerException ||
            msgLower.contains("null object reference") ||
            msgLower.contains("null reference") ||
            msgLower.contains("mlkit") && msgLower.contains("not initialized") ||
            msgLower.contains("component") && msgLower.contains("missing")
        ) {
            return if (isHindi) {
                "अनुवाद इंजन ठीक से शुरू नहीं हो सका। ऐप को बंद करके फिर से खोलें (विवरण Developer Logs में है)।"
            } else {
                "Translation engine could not initialize. Please restart the app and try again (details saved to Developer Logs)."
            }
        }

        if (msgLower.contains("wifi") || msgLower.contains("wi-fi")) {
            return if (isHindi) {
                "\"केवल Wi-Fi\" चालू है। डाउनलोड करने के लिए Wi-Fi से कनेक्ट करें या यह विकल्प बंद करें।"
            } else {
                "Wi-Fi only is enabled. Connect to Wi-Fi or turn off \"Wi-Fi only\" to download."
            }
        }

        if (msgLower.contains("no translatable text")) {
            return if (isHindi) {
                "इस पेज पर अनुवाद करने योग्य टेक्स्ट नहीं मिला।"
            } else {
                "No translatable text found on this page."
            }
        }

        return if (isHindi) {
            "अनुवाद मॉडल लोड नहीं हो सका। कृपया फिर से प्रयास करें (विवरण Developer Logs में है)।"
        } else {
            "Translation model request failed. Please try again (details saved to Developer Logs)."
        }
    }

    private suspend fun <T> com.google.android.gms.tasks.Task<T>.await(): T =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { res -> if (cont.isActive) cont.resume(res) }
            addOnFailureListener { err -> if (cont.isActive) cont.resumeWithException(err) }
            addOnCanceledListener { cont.cancel() }
        }

    suspend fun translateWebViewPage(
        webView: WebView,
        targetLangCode: String,
        wifiOnly: Boolean = false,
        isIncognito: Boolean = false,
        onStatus: (String) -> Unit
    ): Result<TranslateResult> = try {
        val appCtx = webView.context.applicationContext
        ensureMlKitContext(appCtx)

        onStatus("Extracting page text...")
        val nodes = extractTextNodes(webView)
        if (nodes.isEmpty()) {
            throw ModelUserError(
                englishMessage = "No translatable text found on this page.",
                hindiMessage = "इस पेज पर अनुवाद करने योग्य टेक्स्ट नहीं मिला।"
            )
        }

        val sample = nodes.take(12).joinToString(" ").take(600)
        onStatus("Detecting language...")
        val identifier = LanguageIdentification.getClient()
        val detectedBcp = try {
            runCatching { identifier.identifyLanguage(sample).await() }
                .onFailure { err ->
                    DevLogger.warn(
                        LOG_TAG,
                        "Language detection failed; falling back to default source language",
                        isIncognito = isIncognito,
                        throwable = err
                    )
                }
                .getOrDefault("und")
        } finally {
            runCatching { identifier.close() }
        }

        val sourceLang = when {
            detectedBcp == "und" || detectedBcp.isBlank() ->
                if (targetLangCode == TranslateLanguage.HINDI) TranslateLanguage.ENGLISH else TranslateLanguage.HINDI
            else -> TranslateLanguage.fromLanguageTag(detectedBcp) ?: TranslateLanguage.ENGLISH
        }
        val targetLang = TranslateLanguage.fromLanguageTag(targetLangCode) ?: TranslateLanguage.HINDI

        if (sourceLang == targetLang) {
            return Result.success(TranslateResult(sourceLang, 0))
        }

        val sourceDownloaded = isModelDownloaded(appCtx, sourceLang).getOrDefault(false)
        val targetDownloaded = isModelDownloaded(appCtx, targetLang).getOrDefault(false)
        if (!sourceDownloaded || !targetDownloaded) {
            if (!isNetworkConnected(appCtx)) {
                throw ModelUserError(
                    englishMessage = "No internet connection to download the ${languageDisplayName(sourceLang)} → ${languageDisplayName(targetLang)} model.",
                    hindiMessage = "${languageDisplayName(sourceLang)} → ${languageDisplayName(targetLang)} मॉडल डाउनलोड करने के लिए इंटरनेट कनेक्शन नहीं है।"
                )
            }
            if (wifiOnly && !isWifiConnected(appCtx)) {
                throw ModelUserError(
                    englishMessage = "Wi-Fi only is turned on. Connect to Wi-Fi or turn off \"Wi-Fi only\" in Settings to download translation models.",
                    hindiMessage = "\"केवल Wi-Fi\" चालू है। मॉडल डाउनलोड करने के लिए Wi-Fi से कनेक्ट करें या Settings में यह विकल्प बंद करें।"
                )
            }
        }

        onStatus("Preparing on-device ${languageDisplayName(sourceLang)} → ${languageDisplayName(targetLang)} model...")
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceLang)
            .setTargetLanguage(targetLang)
            .build()
        val translator = Translation.getClient(options)
        try {
            val conditions = DownloadConditions.Builder().apply {
                if (wifiOnly) requireWifi()
            }.build()
            translator.downloadModelIfNeeded(conditions).await()

            onStatus("Translating ${nodes.size} text segments...")
            val translated = mutableListOf<String>()
            for (text in nodes) {
                val out = runCatching { translator.translate(text).await() }.getOrDefault(text)
                translated.add(out)
            }
            applyTranslatedNodes(webView, translated)
            Result.success(TranslateResult(sourceLang, translated.size))
        } finally {
            runCatching { translator.close() }
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (err: Throwable) {
        DevLogger.error(
            LOG_TAG,
            "Page translation failed (target=$targetLangCode, wifiOnly=$wifiOnly)",
            isIncognito = isIncognito,
            throwable = err
        )
        Result.failure(err)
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
