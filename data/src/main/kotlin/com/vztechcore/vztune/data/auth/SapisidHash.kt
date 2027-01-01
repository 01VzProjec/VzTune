// Copyright (C) 2026 VzTechCore - Vtzin x
// SAPISIDHASH generation for authenticated InnerTube requests.
package com.vztechcore.vztune.data.auth

import java.security.MessageDigest

/**
 * Builds `Authorization: SAPISIDHASH <ts>_<sha1>`.
 * Formula used by YouTube web clients:
 *   hash = SHA1("<timestamp> <SAPISID> <origin>")
 *   value = "<timestamp>_<hash>"
 * Timestamp is seconds since epoch and must match the one in the hash,
 * otherwise YouTube answers 401.
 */
object SapisidHash {
    fun header(sapisid: String, origin: String): String {
        val ts = System.currentTimeMillis() / 1000L
        return "${ts}_${sha1Hex("$ts $sapisid $origin")}"
    }

    /**
     * Builds the full Authorization header containing all applicable hashes
     * (SAPISIDHASH, SAPISID1PHASH, SAPISID3PHASH) for modern YouTube cookies.
     */
    fun authorizationHeader(cookies: Map<String, String>, origin: String): String? {
        val ts = System.currentTimeMillis() / 1000L
        val parts = mutableListOf<String>()
        val sapisid = cookies["SAPISID"] ?: cookies["__Secure-3PAPISID"] ?: cookies["__Secure-1PAPISID"]
        if (!sapisid.isNullOrBlank()) {
            parts.add("SAPISIDHASH ${ts}_${sha1Hex("$ts $sapisid $origin")}")
        }
        cookies["__Secure-1PAPISID"]?.takeIf { it.isNotBlank() }?.let {
            parts.add("SAPISID1PHASH ${ts}_${sha1Hex("$ts $it $origin")}")
        }
        cookies["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }?.let {
            parts.add("SAPISID3PHASH ${ts}_${sha1Hex("$ts $it $origin")}")
        }
        return if (parts.isEmpty()) null else parts.joinToString(" ")
    }
    fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        val out = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            if (v < 0x10) out.append('0')
            out.append(v.toString(16))
        }
        return out.toString()
    }
}
