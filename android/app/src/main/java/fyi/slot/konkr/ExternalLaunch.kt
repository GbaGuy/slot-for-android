package fyi.slot.konkr

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * The carts other apps play (Platform::external): the DS (DraStic, when
 * it is picked over melonDS), the 3DS (Azahar, or FullDex) and the Apps
 * shelf (installed apps). Inserting one hands it to that app; slot. stays
 * on the shelf behind it.
 */
internal object ExternalLaunch {
    private const val TAG = "SlotKonkr"
    const val APP_SCHEME = "app://"

    private const val FULLDEX = "io.github.mamesj.pokemonds"
    private const val FULLDEX_ACTIVITY = "$FULLDEX.GameActivity"
    private const val FULLDEX_GAME = "$FULLDEX.GAME"
    private const val AZAHAR = "io.github.lime3ds.android"
    private const val AZAHAR_ACTIVITY = "org.citra.citra_emu.activities.EmulationActivity"

    /** The emulators handed a cart's file (ACTION_VIEW), as ES-DE starts them. */
    private val FILE_APPS = mapOf(
        "azahar" to ComponentName(AZAHAR, AZAHAR_ACTIVITY),
        "flycast" to ComponentName("com.flycast.emulator", "com.flycast.emulator.MainActivity"),
        "mupen64plus" to ComponentName("org.mupen64plusae.v3.fzurita.pro",
            "paulscode.android.mupen64plusae.SplashActivity"),
        "ppsspp" to ComponentName("org.ppsspp.ppsspp", "org.ppsspp.ppsspp.PpssppActivity"),
    )
    private val NAMES = mapOf("fulldex" to "FullDex", "drastic" to "DraStic", "azahar" to "Azahar", "flycast" to "Flycast",
        "mupen64plus" to "Mupen64Plus FZ", "ppsspp" to "PPSSPP")

    /** The game code FullDex starts a game by: a DS cart's header code
     *  (0x0C, "IRBO"), a 3DS cart's product code (its first partition's
     *  NCCH header, "CTR-P-ECLA" at 0x1150: "ECLA"), as FullDex's --game takes. */
    fun gameCode(platform: String, header: ByteArray): String = when (platform) {
        Systems.NDS -> if (header.size >= 0x10) code4(String(header, 0x0C, 4, Charsets.US_ASCII)) else ""
        Systems.N3DS -> if (header.size >= 0x1160 && String(header, 0x100, 4, Charsets.US_ASCII) == "NCSD" &&
            String(header, 0x1150, 6, Charsets.US_ASCII) == "CTR-P-") code4(String(header, 0x1156, 4, Charsets.US_ASCII))
        else ""
        else -> ""
    }

    private fun code4(code: String) = code.takeIf { c -> c.all { it in 'A'..'Z' || it in '0'..'9' } } ?: ""

    /** Header bytes gameCode needs. */
    const val HEADER_BYTES = 0x1160

    /** The Apps shelf: every launcher app but slot. itself, its icon as
     *  the cart's label (Labels/<fnv of "apps/<package>">.png, as the native
     *  side names a cart's label by its portable name). */
    fun appEntries(context: Context): List<JSONObject> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val labels = File(context.filesDir, "Labels").apply { mkdirs() }
        return pm.queryIntentActivities(intent, 0)
            .mapNotNull { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .mapNotNull { info ->
                val title = info.loadLabel(pm).toString().trim().take(200)
                if (title.isEmpty()) return@mapNotNull null
                val pkg = info.packageName
                val label = File(labels, GameKeys.fnv("apps/" + pkg.lowercase(Locale.ROOT)) + ".png")
                // v3: rounded icons on the tile's white; the square ones before it are drawn again.
                val rounded = File(labels, GameKeys.fnv("apps/" + pkg.lowercase(Locale.ROOT)) + ".r3")
                if (!label.exists() || !rounded.exists()) try {
                    val icon = info.loadIcon(pm)
                    val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
                    icon.setBounds(0, 0, 256, 256)
                    // Rounded as the App mould's well (36 of its 240).
                    val canvas = Canvas(bitmap)
                    // The corners in the tile's own white: the shelf backs a label square.
                    canvas.drawColor(0xFFE8E8EC.toInt())
                    canvas.clipPath(android.graphics.Path().apply {
                        addRoundRect(0f, 0f, 256f, 256f, 38f, 38f, android.graphics.Path.Direction.CW)
                    })
                    icon.draw(canvas)
                    label.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    bitmap.recycle()
                    rounded.createNewFile()
                } catch (error: Exception) {
                    android.util.Log.w(TAG, "App icon not saved: $pkg", error)
                }
                JSONObject()
                    .put("title", title)
                    .put("filename", pkg)
                    .put("platform", Systems.APPS)
                    .put("uri", APP_SCHEME + pkg)
                    .put("code", "")
                    .put("color_only", false)
                    .put("home_battery", false)
            }
    }

    /** A tree document's path on the device's own storage
     *  ("primary:Roms/NDS/x.nds" is /storage/emulated/0/Roms/NDS/x.nds);
     *  null for a removable card's or any other provider's. */
    fun filePath(uri: Uri): String? = try {
        android.provider.DocumentsContract.getDocumentId(uri)
            .takeIf { it.startsWith("primary:") }
            ?.let { "/storage/emulated/0/" + it.removePrefix("primary:") }
    } catch (_: IllegalArgumentException) { null }

    /** A request from the native side, "core\ncode\nuri": starts its app. */
    fun start(activity: Activity, request: String) {
        val (core, code, uri) = request.split('\n', limit = 3).let {
            if (it.size < 3) return else Triple(it[0], it[1], it[2])
        }
        val intent = when {
            uri.startsWith(APP_SCHEME) ->
                activity.packageManager.getLaunchIntentForPackage(uri.removePrefix(APP_SCHEME))
            // FullDex's --game loads a 3DS game as a DS one, all 2 GB of it
            // in memory (killed on a 2.5 GB device): a 3DS game opens its
            // list instead, the last game played ready to Play.
            core == "fulldex" && Systems.platformFor(uri.substringAfterLast('.')) == Systems.N3DS ->
                Intent(Intent.ACTION_MAIN).setComponent(ComponentName(FULLDEX, FULLDEX_ACTIVITY))
            core == "fulldex" && code.isNotEmpty() -> Intent(Intent.ACTION_MAIN)
                .setComponent(ComponentName(FULLDEX, FULLDEX_ACTIVITY))
                .putExtra(FULLDEX_GAME, code)
            // DraStic takes a file path (GAMEPATH), as ES-DE starts it.
            core == "drastic" -> filePath(Uri.parse(uri))?.let { path ->
                Intent(Intent.ACTION_VIEW)
                    .setComponent(ComponentName("com.dsemu.drastic", "com.dsemu.drastic.DraSticActivity"))
                    .putExtra("GAMEPATH", path)
            }
            // Azahar and the other emulators: the file itself.
            core in FILE_APPS -> Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                .setComponent(FILE_APPS.getValue(core))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // No known app: whichever app opens it.
            else -> Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            if (intent == null) throw ActivityNotFoundException(uri)
            // An emulator opens in slot.'s own task: leaving the game comes
            // back to slot., recreated if Android killed it for the memory.
            // An installed app keeps its own task (its launch intent's).
            if (uri.startsWith(APP_SCHEME)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(intent)
        } catch (error: Exception) {
            android.util.Log.w(TAG, "External launch failed: $core $uri", error)
            val app = NAMES[core] ?: "the app"
            Toast.makeText(activity, "Couldn't open $app", Toast.LENGTH_SHORT).show()
        }
    }
}
