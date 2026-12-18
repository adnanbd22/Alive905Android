package au.com.alive905.radio

import android.app.Application
import au.com.alive905.radio.data.PrivateEpisodeDownloadManager
import au.com.alive905.radio.security.SecurityPolicy
import coil.ImageLoader
import coil.ImageLoaderFactory
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

class Alive905Application : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        PrivateEpisodeDownloadManager.cleanupTemporaryPlaybackFiles(cacheDir)
        if (BuildConfig.DEBUG) {
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                SecurityPolicy.logDebugError("Alive905Crash", "Uncaught on ${thread.name}", throwable)
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    /**
     * Provides a hardened Coil [ImageLoader] backed by Modern-TLS-only OkHttp with:
     * - No HTTPS->HTTP SSL downgrade redirects (`followSslRedirects(false)`)
     * - Public HTTPS URL enforcement (blocks SSRF/cleartext)
     * - Hard 8 MB response size cap on image downloads
     */
    override fun newImageLoader(): ImageLoader {
        val securityInterceptor = Interceptor { chain ->
            val request = chain.request()
            if (!SecurityPolicy.isSafePublicHttpsUrl(request.url.toString())) {
                throw IOException("Blocked non-HTTPS or unsafe image request")
            }
            val response = chain.proceed(request)
            val contentLength = response.body.contentLength()
            if (contentLength > SecurityPolicy.MAX_IMAGE_DOWNLOAD_BYTES) {
                response.close()
                throw IOException("Image exceeded maximum allowed size")
            }
            response
        }

        val hardenedCoilClient = OkHttpClient.Builder()
            .connectionSpecs(SecurityPolicy.hardenedTlsSpecs())
            .followRedirects(true)
            .followSslRedirects(false)
            .addInterceptor(securityInterceptor)
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 24
                    maxRequestsPerHost = 4
                }
            )
            .connectionPool(ConnectionPool(6, 2, TimeUnit.MINUTES))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(hardenedCoilClient)
            .crossfade(true)
            .build()
    }
}
