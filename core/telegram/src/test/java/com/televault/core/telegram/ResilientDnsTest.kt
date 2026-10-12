package com.televault.core.telegram

import com.televault.core.telegram.client.ResilientDns
import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class ResilientDnsTest {

    private lateinit var resilientDns: ResilientDns

    @Before
    fun setUp() {
        resilientDns = ResilientDns()
        resilientDns.clearCache()
    }

    @Test
    fun testLookupSucceedsWithSystemDns() {
        val mockSystemIp = InetAddress.getByName("149.154.167.220")
        resilientDns.systemDnsDelegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = listOf(mockSystemIp)
        }

        val result = resilientDns.lookup("api.telegram.org")
        assertNotNull(result)
        assertEquals(1, result.size)
        assertEquals(mockSystemIp, result[0])
    }

    @Test
    fun testLookupFallsBackToCloudflareWhenSystemFails() {
        val mockCloudflareIp = InetAddress.getByName("149.154.167.221")
        resilientDns.systemDnsDelegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                throw UnknownHostException("System DNS resolution failed")
            }
        }
        resilientDns.cloudflareDnsDelegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = listOf(mockCloudflareIp)
        }

        val result = resilientDns.lookup("api.telegram.org")
        assertNotNull(result)
        assertEquals(1, result.size)
        assertEquals(mockCloudflareIp, result[0])
    }

    @Test
    fun testLookupFallsBackToGoogleWhenSystemAndCloudflareFail() {
        val mockGoogleIp = InetAddress.getByName("149.154.167.222")
        resilientDns.systemDnsDelegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                throw UnknownHostException("System DNS failure")
            }
        }
        resilientDns.cloudflareDnsDelegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                throw UnknownHostException("Cloudflare DoH failure")
            }
        }
        resilientDns.googleDnsDelegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = listOf(mockGoogleIp)
        }

        val result = resilientDns.lookup("api.telegram.org")
        assertNotNull(result)
        assertEquals(1, result.size)
        assertEquals(mockGoogleIp, result[0])
    }

    @Test(expected = UnknownHostException::class)
    fun testLookupThrowsWhenAllResolversFail() {
        resilientDns.systemDnsDelegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                throw UnknownHostException("System failure")
            }
        }
        resilientDns.cloudflareDnsDelegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                throw UnknownHostException("Cloudflare failure")
            }
        }
        resilientDns.googleDnsDelegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                throw UnknownHostException("Google failure")
            }
        }

        resilientDns.lookup("api.telegram.org")
    }
}
