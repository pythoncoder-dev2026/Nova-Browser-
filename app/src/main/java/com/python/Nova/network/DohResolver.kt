package com.python.Nova.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class DohResolver {

    private data class CacheEntry(val ip: String, val expiresAtMs: Long)

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    // Uses OkHttp directly to avoid looping through WebView ProxyController.
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    fun clearCache() = cache.clear()

    /**
     * Resolves a hostname to an IPv4 address strictly via the configured DoH endpoint.
     * Throws on any failure so callers never silently fall back to plaintext system DNS.
     */
    fun resolve(host: String, dohUrl: String): InetAddress {
        val cleanHost = host.trim().lowercase()
        // If already an IP literal, return directly without DNS lookup.
        if (isIpLiteral(cleanHost)) {
            return InetAddress.getByName(cleanHost)
        }
        require(dohUrl.startsWith("https://")) { "DoH URL must use https://" }

        val cacheKey = "$dohUrl|$cleanHost"
        val cached = cache[cacheKey]
        if (cached != null && cached.expiresAtMs > System.currentTimeMillis()) {
            return InetAddress.getByName(cached.ip)
        }

        // First attempt RFC 8484 wireformat (supported by Cloudflare, Quad9, Google, AdGuard, NextDNS)
        val wireResult = runCatching { resolveWireFormat(cleanHost, dohUrl) }
        val resolved = wireResult.getOrElse { wireErr ->
            // Fallback to DoH JSON API (still encrypted via the same configured DoH URL)
            runCatching { resolveJsonFormat(cleanHost, dohUrl) }.getOrElse {
                throw IllegalStateException("DoH failed for $cleanHost via $dohUrl: ${wireErr.message}")
            }
        }

        cache[cacheKey] = CacheEntry(resolved.hostAddress ?: "", System.currentTimeMillis() + 60_000L)
        return resolved
    }

    private fun resolveWireFormat(host: String, dohUrl: String): InetAddress {
        val query = buildDnsQueryPacket(host, type = 1) // A record
        val req = Request.Builder()
            .url(dohUrl)
            .header("Accept", "application/dns-message")
            .post(query.toRequestBody("application/dns-message".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val bytes = resp.body?.bytes() ?: throw IllegalStateException("Empty DoH response")
            return parseDnsARecord(bytes)
                ?: throw IllegalStateException("No A record returned for $host")
        }
    }

    private fun resolveJsonFormat(host: String, dohUrl: String): InetAddress {
        val sep = if (dohUrl.contains("?")) "&" else "?"
        val url = "${dohUrl}${sep}name=${java.net.URLEncoder.encode(host, "UTF-8")}&type=A"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-json")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body?.string() ?: throw IllegalStateException("Empty JSON DoH body")
            val json = JSONObject(body)
            val answers = json.optJSONArray("Answer") ?: throw IllegalStateException("No Answer array")
            for (i in 0 until answers.length()) {
                val ans = answers.getJSONObject(i)
                if (ans.optInt("type") == 1) {
                    val data = ans.optString("data")
                    if (isIpLiteral(data)) return InetAddress.getByName(data)
                }
            }
            throw IllegalStateException("No IPv4 answer for $host")
        }
    }

    private fun buildDnsQueryPacket(host: String, type: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val dos = DataOutputStream(baos)
        dos.writeShort(0x0000) // ID = 0 per RFC 8484
        dos.writeShort(0x0100) // Recursion Desired
        dos.writeShort(1)      // QDCOUNT = 1
        dos.writeShort(0)      // ANCOUNT
        dos.writeShort(0)      // NSCOUNT
        dos.writeShort(0)      // ARCOUNT
        host.split(".").filter { it.isNotEmpty() }.forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            dos.writeByte(bytes.size)
            dos.write(bytes)
        }
        dos.writeByte(0)
        dos.writeShort(type) // QTYPE = A (1)
        dos.writeShort(1)    // QCLASS = IN (1)
        dos.flush()
        return baos.toByteArray()
    }

    private fun parseDnsARecord(packet: ByteArray): InetAddress? {
        if (packet.size < 12) return null
        val qdCount = ((packet[4].toInt() and 0xFF) shl 8) or (packet[5].toInt() and 0xFF)
        val anCount = ((packet[6].toInt() and 0xFF) shl 8) or (packet[7].toInt() and 0xFF)
        var offset = 12

        // Skip questions
        repeat(qdCount) {
            offset = skipDnsName(packet, offset)
            if (offset + 4 > packet.size) return null
            offset += 4
        }

        // Read answers
        repeat(anCount) {
            offset = skipDnsName(packet, offset)
            if (offset + 10 > packet.size) return null
            val type = ((packet[offset].toInt() and 0xFF) shl 8) or (packet[offset + 1].toInt() and 0xFF)
            val rdLength = ((packet[offset + 8].toInt() and 0xFF) shl 8) or (packet[offset + 9].toInt() and 0xFF)
            offset += 10
            if (offset + rdLength > packet.size) return null
            if (type == 1 && rdLength == 4) {
                val ipBytes = packet.copyOfRange(offset, offset + 4)
                return InetAddress.getByAddress(ipBytes)
            }
            offset += rdLength
        }
        return null
    }

    private fun skipDnsName(packet: ByteArray, start: Int): Int {
        var offset = start
        while (offset < packet.size) {
            val len = packet[offset].toInt() and 0xFF
            if (len == 0) return offset + 1
            if ((len and 0xC0) == 0xC0) return offset + 2 // compression pointer
            offset += len + 1
        }
        return packet.size
    }

    private fun isIpLiteral(value: String): Boolean {
        val ipv4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
        if (ipv4.matches(value)) return true
        return value.contains(":")
    }
}
