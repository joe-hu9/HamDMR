package com.hamdmr.app

import android.app.Application
import android.util.Log
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * 应用入口：在系统根证书之外补充内置的扩展根证书，兼容使用旧根证书的服务器。
 */
class HamDmrApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { installExtendedTrustManager() }
            .onFailure { Log.w("HamDmrApplication", "扩展根证书初始化失败", it) }
    }

    fun installExtendedTrustManager() {
        val bundled = bundledTrustManager()
        val system = systemTrustManager()
        val combined = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
                try {
                    system.checkClientTrusted(chain, authType)
                } catch (e: CertificateException) {
                    bundled.checkClientTrusted(chain, authType)
                }
            }

            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                var systemError: CertificateException? = null
                try {
                    system.checkServerTrusted(chain, authType)
                    return
                } catch (e: CertificateException) {
                    systemError = e
                }
                try {
                    bundled.checkServerTrusted(chain, authType)
                } catch (e: CertificateException) {
                    throw systemError ?: e
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> {
                val issuers = ArrayList<X509Certificate>()
                system.acceptedIssuers?.let { issuers.addAll(it) }
                bundled.acceptedIssuers?.let { issuers.addAll(it) }
                return issuers.toTypedArray()
            }
        }
        val sslContext = try {
            SSLContext.getInstance("TLSv1.2")
        } catch (e: Exception) {
            SSLContext.getInstance("TLS")
        }
        sslContext.init(null, arrayOf<TrustManager>(combined), null)
        SSLContext.setDefault(sslContext)
        HttpsURLConnection.setDefaultSSLSocketFactory(sslContext.socketFactory)
    }

    fun systemTrustManager(): X509TrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        return factory.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()!!
    }

    fun bundledTrustManager(): X509TrustManager {
        val keyStore = KeyStore.getInstance(KeyStore.getDefaultType())
        keyStore.load(null, null)
        val certFactory = CertificateFactory.getInstance("X.509")
        val rawIds = intArrayOf(
            R.raw.root_globalsign_r46,
            R.raw.root_globalsign_r3,
            R.raw.root_isrg_x1,
            R.raw.root_isrg_x2
        )
        for ((index, rawId) in rawIds.withIndex()) {
            certFactory.generateCertificate(resources.openRawResource(rawId)).let { cert ->
                keyStore.setCertificateEntry("hamdmr_root_$index", cert)
            }
        }
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(keyStore)
        return factory.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()!!
    }
}
