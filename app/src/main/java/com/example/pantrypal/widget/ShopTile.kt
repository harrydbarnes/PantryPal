package com.example.pantrypal.widget

import android.app.PendingIntent
import android.content.Intent
import android.service.quicksettings.TileService
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat
import com.example.pantrypal.MainActivity

class ShopTile : TileService() {
    override fun onClick() {
        super.onClick()
        val open = Intent(this, MainActivity::class.java)
            .setAction("com.example.pantrypal.OPEN_SHOPPING")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        TileServiceCompat.startActivityAndCollapse(
            this,
            PendingIntentActivityWrapper(this, 4, open, PendingIntent.FLAG_UPDATE_CURRENT, false)
        )
    }
}
