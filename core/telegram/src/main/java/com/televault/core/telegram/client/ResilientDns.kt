package com.televault.core.telegram.client

import com.televault.core.common.util.StructuredLogger
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class ResilientDns @Inject constructor() : Dns {

    private data class CachedEntry(
        val addresses: List<InetAddress>,
        val expiresAt: Long
    )

    private val cache = ConcurrentHashMap<String, CachedEntry>()
    private val cacheTtlMillis = TimeUnit.MINUTES.toMillis(15)

    // Overridable for testing
    internal var systemDnsDelegate: Dns = Dns.SYSTEM
    internal var cloudflareDnsDelegate: Dns? = null
    internal var googleDnsDelegate: Dns? = null

    private val bootstrapClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val cloudflareDns: Dns by lazy {
        cloudflareDnsDelegate ?: runCatching {
            DnsOverHttps.Builder()
                .client(bootstrapClient)
                .url("https://1.1.1.1/dns-query".toHttpUrl())
                .bootstrapDnsHosts(
                    InetAddress.getByName("1.1.1.1"),
                    InetAddress.getByName("1.0.0.1")
                )
                .includeIPv6(false)
                .build()
        }.getOrElse { Dns.SYSTEM }
    }

    private val googleDns: Dns by lazy {
        googleDnsDelegate ?: runCatching {
            DnsOverHttps.Builder()
                .client(bootstrapClient)
                .url("https://dns.google/dns-query".toHttpUrl())
                .bootstrapDnsHosts(
                    InetAddress.getByName("8.8.8.8"),
                    InetAddress.getByName("8.8.4.4")
                )
                .includeIPv6(false)
                .build()
        }.getOrElse { Dns.SYSTEM }
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val now = System.currentTimeMillis()
        val cached = cache[hostname]
        if (cached != null && cached.expiresAt > now && cached.addresses.isNotEmpty()) {
            return cached.addresses
        }

        // 1. Try System DNS
        try {
            val addresses = systemDnsDelegate.lookup(hostname)
            if (addresses.isNotEmpty()) {
                cache[hostname] = CachedEntry(addresses, now + cacheTtlMillis)
                return addresses
            }
        } catch (e: Exception) {
            StructuredLogger.w("ResilientDns", "System DNS failed for $hostname: ${e.message}. Attempting DoH fallback...")
        }

        // 2. Try Cloudflare DoH (1.1.1.1)
        try {
            val addresses = cloudflareDns.lookup(hostname)
            if (addresses.isNotEmpty()) {
                StructuredLogger.i("ResilientDns", "Resolved $hostname via Cloudflare DoH: ${addresses.map { it.hostAddress }}")
                cache[hostname] = CachedEntry(addresses, now + cacheTtlMillis)
                return addresses
            }
        } catch (e: Exception) {
            StructuredLogger.w("ResilientDns", "Cloudflare DoH failed for $hostname: ${e.message}. Attempting Google DoH...")
        }

        // 3. Try Google DoH (8.8.8.8)
        try {
            val addresses = googleDns.lookup(hostname)
            if (addresses.isNotEmpty()) {
                StructuredLogger.i("ResilientDns", "Resolved $hostname via Google DoH: ${addresses.map { it.hostAddress }}")
                cache[hostname] = CachedEntry(addresses, now + cacheTtlMillis)
                return addresses
            }
        } catch (e: Exception) {
            StructuredLogger.e("ResilientDns", "Google DoH failed for $hostname: ${e.message}")
        }

        // If stale cache exists, fallback to it rather than crashing
        if (cached != null && cached.addresses.isNotEmpty()) {
            StructuredLogger.w("ResilientDns", "Returning stale cached DNS for $hostname due to complete DNS failure")
            return cached.addresses
        }

        throw UnknownHostException("Unable to resolve host '$hostname' via System DNS, Cloudflare DoH (1.1.1.1), or Google DoH (8.8.8.8). Check your internet connection or proxy settings.")
    }

    fun clearCache() {
        cache.clear()
    }
}
