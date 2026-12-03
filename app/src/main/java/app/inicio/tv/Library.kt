package app.inicio.tv

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

/** An app the TV can open: its banner (16:9, as Android TV apps draw them) or, without one, its icon. */
data class TvApp(
    val packageName: String,
    val component: ComponentName,
    val label: String,
    val banner: ImageBitmap?,
    val icon: ImageBitmap?,
    /** The banner's or icon's average colour, to tint the background while the app is focused */
    val tint: Color,
)

/** An HDMI port of the TV. */
data class TvInput(val id: String, val label: String, val connected: Boolean)

object Library {
    // Banners are 320x180 px; icons drawn as big as the tile they sit on
    private const val BANNER_W = 320
    private const val BANNER_H = 180
    private const val ICON_SIZE = 192

    fun apps(context: Context): List<TvApp> {
        val pm = context.packageManager
        val seen = HashSet<String>()
        val found = ArrayList<TvApp>()
        // Apps made for the TV first; then the phone apps that only have a LAUNCHER entry (Kodi, a file manager...)
        for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (info in pm.queryIntentActivities(intent, 0)) {
                val pkg = info.activityInfo.packageName
                if (pkg == context.packageName || !seen.add(pkg)) continue
                found += load(pm, info, banner = category == Intent.CATEGORY_LEANBACK_LAUNCHER)
            }
        }
        return found.sortedBy { it.label.lowercase() }
    }

    private fun load(pm: PackageManager, info: ResolveInfo, banner: Boolean): TvApp {
        val activity = info.activityInfo
        val bannerDrawable: Drawable? =
            if (banner) activity.loadBanner(pm) ?: activity.applicationInfo.loadBanner(pm) else null
        val bannerBitmap = bannerDrawable?.let { safely { it.toBitmap(BANNER_W, BANNER_H) } }
        val iconBitmap = if (bannerBitmap == null) safely { info.loadIcon(pm).toBitmap(ICON_SIZE, ICON_SIZE) } else null
        val tint = (bannerBitmap ?: iconBitmap)?.let { average(it) } ?: Color(0xFF2C2C34)
        return TvApp(
            packageName = activity.packageName,
            component = ComponentName(activity.packageName, activity.name),
            label = info.loadLabel(pm).toString(),
            banner = bannerBitmap?.asImageBitmap(),
            icon = iconBitmap?.asImageBitmap(),
            tint = tint,
        )
    }

    private fun average(bitmap: Bitmap): Color {
        val pixel = Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0)
        return Color(pixel).copy(alpha = 1f)
    }

    private inline fun <T> safely(block: () -> T): T? = try {
        block()
    } catch (e: RuntimeException) {
        null
    }

    fun open(context: Context, app: TvApp) {
        val intent = Intent(Intent.ACTION_MAIN)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        context.startSafely(intent)
    }

    /** The HDMI ports (not the CEC devices behind them), in the order the TV names them. */
    fun inputs(context: Context): List<TvInput> {
        val manager = context.getSystemService(TvInputManager::class.java) ?: return emptyList()
        return manager.tvInputList
            .filter { it.type == TvInputInfo.TYPE_HDMI && it.parentId == null && !it.isHidden(context) }
            .map {
                val label = (it.loadCustomLabel(context) ?: it.loadLabel(context)).toString()
                val state = safely { manager.getInputState(it.id) }
                TvInput(it.id, label, state == TvInputManager.INPUT_STATE_CONNECTED)
            }
            // In the order of the ports (…/HW4, …/HW5…), whatever they were renamed to
            .sortedBy { it.id.substringAfterLast("HW", "").toIntOrNull() ?: Int.MAX_VALUE }
    }

    fun open(context: Context, input: TvInput) {
        // With its type said: the TV's live TV app (MediaTek's tvcenter) only takes a channel's
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(TvContract.buildChannelUriForPassthroughInput(input.id), TvContract.Channels.CONTENT_ITEM_TYPE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startSafely(intent)
    }
}

fun Context.startSafely(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: RuntimeException) {
        android.widget.Toast.makeText(this, "No se puede abrir", android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** The favourite apps, in the order chosen: kept as package names. */
class Favorites(context: Context) {
    private val prefs = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)

    fun load(): List<String> {
        val stored = prefs.getString(KEY, null) ?: return DEFAULTS
        return stored.split('\n').filter { it.isNotBlank() }
    }

    fun save(packages: List<String>) {
        prefs.edit().putString(KEY, packages.joinToString("\n")).apply()
    }

    private companion object {
        const val KEY = "packages"

        // The first time, the streaming apps the TV has (those missing are left out when shown)
        val DEFAULTS = listOf(
            "com.google.android.youtube.tv",
            "org.smarttube.beta",
            "com.amazon.amazonvideo.livingroom",
            "com.crunchyroll.crunchyroid",
            "com.dazn",
            "org.xbmc.kodi",
        )
    }
}
