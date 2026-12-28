package com.ppatalk.app

import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.key.Keyer
import coil.request.Options
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * Stable cache identity for protected feed/story/reel objects.
 * Signed URLs rotate; Storage object paths do not. UID scopes cached objects
 * to the currently signed-in account.
 */
internal class SecureStorageUrlKeyer : Keyer<String> {
    override fun key(data: String, options: Options): String? {
        val uri = runCatching { Uri.parse(data) }.getOrNull() ?: return null
        if (uri.scheme != "https" && uri.scheme != "http") return null

        val segments = uri.pathSegments
        val objectPath = when {
            // Firebase Storage URL: /v0/b/<bucket>/o/<encoded-object-path>
            segments.contains("o") -> {
                val marker = segments.indexOf("o")
                if (marker >= 0 && marker + 1 < segments.size) {
                    Uri.decode(segments.drop(marker + 1).joinToString("/"))
                } else ""
            }
            // Google Cloud Storage signed URL: /<bucket>/<object-path>
            uri.host == "storage.googleapis.com" && segments.size >= 2 ->
                segments.drop(1).joinToString("/")
            else -> ""
        }.trim('/')

        val folder = objectPath.substringBefore('/')
        if (objectPath.isBlank() || folder !in setOf("post_photos", "stories", "reels")) return null

        val viewerUid = FirebaseAuth.getInstance().currentUser?.uid ?: "signed-out"
        return "ppa-secure-media:$viewerUid:$objectPath"
    }
}

class PpaTalkApplication : android.app.Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        com.google.firebase.FirebaseApp.initializeApp(this)

        val appCheck = com.google.firebase.appcheck.FirebaseAppCheck.getInstance()
        AppCheckProviderInstaller.install(appCheck)

        appCheck.getAppCheckToken(false)
            .addOnSuccessListener { result ->
                android.util.Log.i("PPA_APP_CHECK", "TOKEN_SUCCESS; expiresAt=${result.expireTimeMillis}")
            }
            .addOnFailureListener { error ->
                android.util.Log.e("PPA_APP_CHECK", "TOKEN_FAILED; ${error.javaClass.simpleName}: ${error.message}")
            }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(SecureStorageUrlKeyer()) }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("ppa_media_cache"))
                    .maxSizeBytes(256L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
}
