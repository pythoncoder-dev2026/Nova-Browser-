package com.python.Nova.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.python.Nova.model.PermDefault
import com.python.Nova.model.SiteContentType
import com.python.Nova.model.SitePermType
import com.python.Nova.model.SiteRuleValue
import com.python.Nova.model.SiteSettingsState
import com.python.Nova.network.AdBlocker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.siteSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "nova_site_settings")

/**
 * Dedicated DataStore persistence for Site settings (defaults + per-site exceptions).
 * Stored independently from Room to avoid schema migrations and keep all reads O(1) in memory.
 */
class SiteSettingsStore(private val context: Context) {

    private val stateJsonKey = stringPreferencesKey("site_settings_json_v1")
    private val migratedMobileDefaultKey = booleanPreferencesKey("migrated_mobile_default_v1")

    val stateFlow: Flow<SiteSettingsState> = context.siteSettingsDataStore.data.map { prefs ->
        decode(prefs[stateJsonKey].orEmpty())
    }

    suspend fun migrateMobileDefaultIfNeeded() {
        context.siteSettingsDataStore.edit { prefs ->
            if (prefs[migratedMobileDefaultKey] != true) {
                val current = decode(prefs[stateJsonKey].orEmpty())
                if (current.contentDefaults[SiteContentType.DESKTOP_SITE.id] == true) {
                    val updated = current.copy(
                        contentDefaults = current.contentDefaults + (SiteContentType.DESKTOP_SITE.id to false)
                    )
                    prefs[stateJsonKey] = encode(updated)
                }
                prefs[migratedMobileDefaultKey] = true
            }
        }
    }

    suspend fun setPermDefault(type: SitePermType, default: PermDefault) {
        update { cur ->
            val safeDefault = if (!type.allowsAskDefault) PermDefault.BLOCK else default
            cur.copy(permissionDefaults = cur.permissionDefaults + (type.id to safeDefault))
        }
    }

    suspend fun setSitePermRule(host: String, type: SitePermType, value: SiteRuleValue) {
        val clean = normalizeHost(host) ?: return
        update { cur ->
            val nextAll = cur.permissionRules.toMutableMap()
            val perHost = (nextAll[clean] ?: emptyMap()).toMutableMap()
            if (value == SiteRuleValue.DEFAULT) {
                perHost.remove(type.id)
            } else {
                perHost[type.id] = value
            }
            if (perHost.isEmpty()) nextAll.remove(clean) else nextAll[clean] = perHost
            cur.copy(permissionRules = nextAll)
        }
    }

    suspend fun resetAllPermRules(type: SitePermType) {
        update { cur ->
            val nextAll = mutableMapOf<String, Map<String, SiteRuleValue>>()
            cur.permissionRules.forEach { (host, map) ->
                val filtered = map - type.id
                if (filtered.isNotEmpty()) nextAll[host] = filtered
            }
            cur.copy(permissionRules = nextAll)
        }
    }

    suspend fun setContentDefault(type: SiteContentType, enabled: Boolean) {
        update { cur ->
            cur.copy(contentDefaults = cur.contentDefaults + (type.id to enabled))
        }
    }

    suspend fun setSiteContentOverride(host: String, type: SiteContentType, enabled: Boolean?) {
        val clean = normalizeHost(host) ?: return
        update { cur ->
            val nextAll = cur.contentRules.toMutableMap()
            val perHost = (nextAll[clean] ?: emptyMap()).toMutableMap()
            if (enabled == null) {
                perHost.remove(type.id)
            } else {
                perHost[type.id] = enabled
            }
            if (perHost.isEmpty()) nextAll.remove(clean) else nextAll[clean] = perHost
            cur.copy(contentRules = nextAll)
        }
    }

    suspend fun resetAllContentRules(type: SiteContentType) {
        update { cur ->
            val nextAll = mutableMapOf<String, Map<String, Boolean>>()
            cur.contentRules.forEach { (host, map) ->
                val filtered = map - type.id
                if (filtered.isNotEmpty()) nextAll[host] = filtered
            }
            cur.copy(contentRules = nextAll)
        }
    }

    suspend fun resetSite(host: String) {
        val clean = normalizeHost(host) ?: return
        update { cur ->
            cur.copy(
                permissionRules = cur.permissionRules - clean,
                contentRules = cur.contentRules - clean
            )
        }
    }

    suspend fun clearAllPerSiteDecisions() {
        update { cur ->
            cur.copy(
                permissionRules = emptyMap(),
                contentRules = emptyMap()
            )
        }
    }

    private suspend fun update(transform: (SiteSettingsState) -> SiteSettingsState) {
        context.siteSettingsDataStore.edit { prefs ->
            val current = decode(prefs[stateJsonKey].orEmpty())
            val next = transform(current)
            prefs[stateJsonKey] = encode(next)
        }
    }

    private fun normalizeHost(raw: String): String? {
        val clean = AdBlocker.normalizeHostEntry(raw) ?: raw.trim().lowercase()
        if (clean.isBlank() || clean.contains(" ")) return null
        return clean
    }

    private fun encode(state: SiteSettingsState): String = runCatching {
        val root = JSONObject()
        val pd = JSONObject()
        state.permissionDefaults.forEach { (k, v) -> pd.put(k, v.name) }
        root.put("permDefaults", pd)

        val pr = JSONObject()
        state.permissionRules.forEach { (host, map) ->
            val hm = JSONObject()
            map.forEach { (k, v) -> hm.put(k, v.name) }
            if (hm.length() > 0) pr.put(host, hm)
        }
        root.put("permRules", pr)

        val cd = JSONObject()
        state.contentDefaults.forEach { (k, v) -> cd.put(k, v) }
        root.put("contentDefaults", cd)

        val cr = JSONObject()
        state.contentRules.forEach { (host, map) ->
            val hm = JSONObject()
            map.forEach { (k, v) -> hm.put(k, v) }
            if (hm.length() > 0) cr.put(host, hm)
        }
        root.put("contentRules", cr)
        root.toString()
    }.getOrDefault("{}")

    private fun decode(raw: String): SiteSettingsState {
        if (raw.isBlank()) return SiteSettingsState()
        return runCatching {
            val root = JSONObject(raw)
            val permDefaults = mutableMapOf<String, PermDefault>()
            root.optJSONObject("permDefaults")?.let { pd ->
                pd.keys().forEach { k ->
                    runCatching { PermDefault.valueOf(pd.optString(k)) }.getOrNull()?.let {
                        permDefaults[k] = it
                    }
                }
            }
            val permRules = mutableMapOf<String, Map<String, SiteRuleValue>>()
            root.optJSONObject("permRules")?.let { pr ->
                pr.keys().forEach { host ->
                    val hm = pr.optJSONObject(host) ?: return@forEach
                    val m = mutableMapOf<String, SiteRuleValue>()
                    hm.keys().forEach { k ->
                        val v = runCatching { SiteRuleValue.valueOf(hm.optString(k)) }.getOrNull()
                        if (v == SiteRuleValue.ALLOW || v == SiteRuleValue.BLOCK) m[k] = v
                    }
                    if (m.isNotEmpty()) permRules[host.lowercase()] = m
                }
            }
            val contentDefaults = mutableMapOf<String, Boolean>()
            root.optJSONObject("contentDefaults")?.let { cd ->
                cd.keys().forEach { k ->
                    contentDefaults[k] = cd.optBoolean(k)
                }
            }
            val contentRules = mutableMapOf<String, Map<String, Boolean>>()
            root.optJSONObject("contentRules")?.let { cr ->
                cr.keys().forEach { host ->
                    val hm = cr.optJSONObject(host) ?: return@forEach
                    val m = mutableMapOf<String, Boolean>()
                    hm.keys().forEach { k -> m[k] = hm.optBoolean(k) }
                    if (m.isNotEmpty()) contentRules[host.lowercase()] = m
                }
            }
            SiteSettingsState(
                permissionDefaults = permDefaults,
                permissionRules = permRules,
                contentDefaults = contentDefaults,
                contentRules = contentRules
            )
        }.getOrDefault(SiteSettingsState())
    }
}
