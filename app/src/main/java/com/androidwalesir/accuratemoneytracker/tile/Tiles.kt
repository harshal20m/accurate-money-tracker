package com.androidwalesir.accuratemoneytracker.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.androidwalesir.accuratemoneytracker.AppActivity
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.inAppLanguage
import com.androidwalesir.accuratemoneytracker.widget.screenIntent

/** The app's buttons in the phone's Quick Settings, next to Wi-Fi. */
enum class QuickTile(val service: Class<out OpenTile>, @param:StringRes val label: Int, val icon: Int, val emoji: String, val action: String) {
    ADD(AddTile::class.java, R.string.shortcut_add_expense, R.drawable.ic_tile_add, "➕", AppActivity.ACTION_ADD_EXPENSE),
    TELL_AI(TellAiTile::class.java, R.string.smart_title, R.drawable.ic_tile_ai, "🎤", AppActivity.ACTION_TELL_AI);

    /** Whether it's in the panel; the phone only tells when that changes, so it's noted. */
    fun isThere(context: Context) = notes(context).getBoolean(name, false)
    fun setThere(context: Context, there: Boolean) = notes(context).edit { putBoolean(name, there) }
    private fun notes(context: Context) = context.getSharedPreferences("tiles", Context.MODE_PRIVATE)

    /** Android's own question whether to put the button there. [done] gets false when it was turned down, or the phone never asked. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun request(context: Context, done: (Boolean) -> Unit) {
        val answer = runCatching {
            context.getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(context, service), context.getString(label), Icon.createWithResource(context, icon), context.mainExecutor,
            ) { result ->
                val there = result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                if (there) setThere(context, true)
                done(there)
            }
        }
        if (answer.isFailure) done(false)
    }
}

abstract class OpenTile(private val which: () -> QuickTile) : TileService() {
    override fun onTileAdded() { which().setThere(this, true) }
    override fun onTileRemoved() { which().setThere(this, false) }

    override fun onStartListening() {
        val tile = qsTile ?: return
        which().setThere(this, true)
        val texts = inAppLanguage()
        tile.label = texts.getString(which().label)
        tile.subtitle = texts.getString(R.string.tile_app)
        tile.state = Tile.STATE_ACTIVE
        tile.updateTile()
    }

    override fun onClick() = if (isLocked) unlockAndRun(::open) else open()

    @SuppressLint("StartActivityAndCollapseDeprecated") // the only way before Android 14
    @Suppress("DEPRECATION")
    private fun open() {
        val intent = screenIntent(this, which().action)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 70_000 + which().ordinal, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else startActivityAndCollapse(intent)
    }
}

class AddTile : OpenTile({ QuickTile.ADD })
class TellAiTile : OpenTile({ QuickTile.TELL_AI })
