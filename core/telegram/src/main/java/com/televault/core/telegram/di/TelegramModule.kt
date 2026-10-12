package com.televault.core.telegram.di

import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.telegram.client.ResilientDns
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TelegramModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(
        resilientDns: ResilientDns,
        preferencesDataSource: TeleVaultPreferencesDataSource
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .dns(resilientDns)
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .writeTimeout(180, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)

        // Dynamic non-blocking proxy resolution
        builder.proxySelector(object : java.net.ProxySelector() {
            override fun select(uri: java.net.URI?): List<Proxy> {
                val prefs = preferencesDataSource.currentPreferences
                if (prefs.proxyEnabled && prefs.proxyHost.isNotBlank()) {
                    val proxyType = if (prefs.proxyType.equals("HTTP", ignoreCase = true)) {
                        Proxy.Type.HTTP
                    } else {
                        Proxy.Type.SOCKS
                    }
                    return listOf(Proxy(proxyType, InetSocketAddress(prefs.proxyHost, prefs.proxyPort)))
                }
                return listOf(Proxy.NO_PROXY)
            }

            override fun connectFailed(uri: java.net.URI?, sa: java.net.SocketAddress?, ioe: java.io.IOException?) {
                com.televault.core.common.util.StructuredLogger.w("TelegramModule", "Proxy connection failed for $uri: ${ioe?.message}")
            }
        })

        return builder.build()
    }

    @Provides
    @Singleton
    fun provideTelegramUploadEngine(gateway: com.televault.core.telegram.gateway.TelegramUploadGateway): com.televault.core.telegram.gateway.TelegramUploadEngine = gateway
}
