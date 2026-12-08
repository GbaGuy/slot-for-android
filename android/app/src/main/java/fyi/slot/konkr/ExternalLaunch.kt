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
 * it is picked over melonDS), the 3DS (Azahar, or the PokeDaisy app) and the Apps
 * shelf (installed apps). Inserting one hands it to that app; slot. stays
 * on the shelf behind it.
 */
internal object ExternalLaunch {
    private const val TAG = "SlotKonkr"
    const val APP_SCHEME = "app://"

    /** PokeDaisy's frontend entry: starts the game at extra "path". */
    private val POKEDAISY_LAUNCH = ComponentName("com.pokedaisy.app", "com.pokedaisy.app.LaunchActivity")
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
    private val NAMES = mapOf("pokedaisy_3ds" to "PokeDaisy", "pokedaisy" to "PokeDaisy", "drastic" to "DraStic", "azahar" to "Azahar", "flycast" to "Flycast",
        "mupen64plus" to "Mupen64Plus FZ", "ppsspp" to "PPSSPP")

    /** A cart's game code: a DS cart's header code (0x0C, "IRBO"), a 3DS
     *  cart's title id (NCSD 0x108, 16 hex digits). */
    fun gameCode(platform: String, header: ByteArray): String = when (platform) {
        Systems.NDS -> if (header.size >= 0x10) String(header, 0x0C, 4, Charsets.US_ASCII)
            .takeIf { code -> code.all { it in 'A'..'Z' || it in '0'..'9' } } ?: "" else ""
        Systems.N3DS -> if (header.size >= 0x110 && String(header, 0x100, 4, Charsets.US_ASCII) == "NCSD")
            (7 downTo 0).joinToString("") { "%02X".format(Locale.ROOT, header[0x108 + it].toInt() and 0xff) }
        else ""
        else -> ""
    }

    /** Header bytes gameCode needs. */
    const val HEADER_BYTES = 0x110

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
            // PokeDaisy (All files access) reads the file by its path: its
            // 3DS chip, and its GB/GBC/GBA chip (the app, not slot.'s core).
            core == "pokedaisy_3ds" || core == "pokedaisy" -> filePath(Uri.parse(uri))?.let { path ->
                Intent().setComponent(POKEDAISY_LAUNCH).putExtra("path", path)
            }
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
            // The cart's insert is the animation: none from Android on top.
            intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            activity.startActivity(intent, android.app.ActivityOptions.makeCustomAnimation(activity, 0, 0).toBundle())
            @Suppress("DEPRECATION") activity.overridePendingTransition(0, 0)
        } catch (error: Exception) {
            android.util.Log.w(TAG, "External launch failed: $core $uri", error)
            val app = NAMES[core] ?: "the app"
            Toast.makeText(activity, "Couldn't open $app", Toast.LENGTH_SHORT).show()
        }
    }
}
