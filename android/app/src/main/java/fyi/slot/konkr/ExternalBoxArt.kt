package fyi.slot.konkr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Box art for the carts other apps play (DS, 3DS, N64, PSP, Dreamcast),
 * which neither slot.'s art set nor its ScreenScraper pass covers: the
 * libretro-thumbnails repository's Named_Boxarts picture of the cart's
 * No-Intro / Redump file name (the moulds of these systems wear any box
 * art, cropped). A label already there (Cart Studio's) is never replaced.
 */
internal object ExternalBoxArt {
    private const val TAG = "SlotExternalArt"
    private const val LIBRARY = "rom-library-cache-v1.json"
    private const val MAX_LIBRARY_BYTES = 8L * 1024 * 1024
    private const val MAX_IMAGE = 6 * 1024 * 1024
    private const val MAX_SIDE = 512
    private const val BASE = "https://raw.githubusercontent.com/libretro-thumbnails/"

    private val REPOS = mapOf(
        Systems.NDS to "Nintendo_-_Nintendo_DS",
        Systems.N3DS to "Nintendo_-_Nintendo_3DS",
        Systems.N64 to "Nintendo_-_Nintendo_64",
        Systems.PSP to "Sony_-_PlayStation_Portable",
        Systems.DC to "Sega_-_Dreamcast",
    )

    /** Carts that found no art this run, by uri: not asked again. */
    private val failed = java.util.Collections.synchronizedSet(HashSet<String>())

    private data class Cart(val uri: String, val platform: String, val filename: String)

    private fun carts(context: Context): List<Cart> {
        val file = File(context.filesDir, LIBRARY)
        if (!file.isFile || file.length() !in 1..MAX_LIBRARY_BYTES) return emptyList()
        val root = try { JSONObject(file.readText(Charsets.UTF_8)) } catch (_: Exception) { return emptyList() }
        val rows = root.optJSONArray("games") ?: return emptyList()
        return (0 until rows.length().coerceAtMost(RomLibrary.MAX_ROMS)).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            val platform = row.optString("platform")
            val uri = row.optString("uri")
            val filename = row.optString("filename")
            if (platform !in REPOS || !uri.startsWith("content://") || filename.isBlank()) null
            else Cart(uri, platform, filename)
        }
    }

    /** The names to ask for, best first: the file's own, then without its
     *  revision, then the title and its first region only. libretro writes
     *  each of & * / : ` < > ? \ | as _. */
    internal fun names(filename: String): List<String> {
        val stem = filename.substringBeforeLast('.').replace(Regex("""[&*/:`<>?\\|]"""), "_").trim()
        val noRev = stem.replace(Regex("""\s*\((Rev|v)\s*[^)]*\)\s*$"""), "").trim()
        val short = Regex("""^([^(]+\([^)]*\))""").find(stem)?.groupValues?.get(1)?.trim()
        return listOfNotNull(stem, noRev, short).distinct()
    }

    private fun get(url: String): ByteArray? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 9_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "slot. for Android")
        }
        try {
            if (connection.responseCode != 200) return null
            val out = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (out.size() + n > MAX_IMAGE) return null
                    out.write(buffer, 0, n)
                }
            }
            return out.toByteArray()
        } finally {
            connection.disconnect()
        }
    }

    private fun fetch(repo: String, name: String): ByteArray? {
        fun url(file: String) = BASE + repo + "/master/Named_Boxarts/" +
            URLEncoder.encode(file, "UTF-8").replace("+", "%20")
        val bytes = get(url("$name.png")) ?: return null
        if (bytes.size > 8 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte()) return bytes
        // A duplicate is stored as a link: its text names the real file.
        val target = String(bytes, Charsets.UTF_8).trim()
        if (target.length > 200 || !target.endsWith(".png") || '/' in target) return null
        return get(url(target))
    }

    /** The picture at most MAX_SIDE on its longer side, as a PNG. */
    private fun shrink(bytes: ByteArray): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 16..8192 || bounds.outHeight !in 16..8192) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            return out.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    /** Fetch every missing label of these shelves. Returns how many were saved. */
    fun fill(context: Context, shouldContinue: () -> Boolean, onSaved: (String) -> Unit): Int {
        var saved = 0
        for (cart in carts(context)) {
            if (!shouldContinue()) break
            val target = CartLabelPaths.file(context.filesDir, cart.uri)
            if (target.exists() || cart.uri in failed) continue
            val repo = REPOS.getValue(cart.platform)
            val png = try {
                names(cart.filename).firstNotNullOfOrNull { fetch(repo, it) }?.let(::shrink)
            } catch (error: Exception) {
                Log.w(TAG, "Box art deferred for ${cart.filename.take(80)}", error)
                continue
            }
            if (png == null) { failed += cart.uri; continue }
            target.parentFile?.mkdirs()
            val atomic = AtomicFile(target)
            val out = atomic.startWrite()
            try {
                out.write(png)
                atomic.finishWrite(out)
            } catch (error: Exception) {
                atomic.failWrite(out)
                throw error
            }
            saved++
            onSaved(cart.uri)
        }
        if (saved > 0) Log.i(TAG, "Saved $saved box art labels")
        return saved
    }
}
