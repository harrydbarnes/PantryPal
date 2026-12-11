package com.example.pantrypal.ui.screens

import android.Manifest
import android.app.*
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.pantrypal.MainActivity
import com.example.pantrypal.R
import com.example.pantrypal.data.entity.PriceHistoryEntity
import com.example.pantrypal.data.entity.ShoppingItemEntity
import com.example.pantrypal.util.convertShoppingQuantity
import com.example.pantrypal.util.normalizeShoppingName
import com.example.pantrypal.viewmodel.MainViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

internal fun trolleyEstimate(
    rows: List<ShoppingItemEntity>,
    prices: Map<String, List<PriceHistoryEntity>>
): Pair<Long, Int> {
    var total = 0L
    var known = 0
    for (row in rows) {
        for (price in prices[normalizeShoppingName(row.name)].orEmpty()) {
            if (price.quantity <= 0 || price.currencyCode != "GBP" || price.priceMinor < 0) continue
            val amount = convertShoppingQuantity(row.quantity, row.unit, price.unit) ?: continue
            val cost = amount / price.quantity * price.priceMinor
            if (!cost.isFinite() || cost < 0 || cost >= (Long.MAX_VALUE - total).toDouble()) continue
            total += cost.roundToLong()
            known++
            break
        }
    }
    return total to known
}

@Composable
internal fun RowScope.TripSummary(rows: List<ShoppingItemEntity>, model: MainViewModel, left: Int) {
    val prices by model.trolleyPrices.collectAsStateWithLifecycle()
    val label = remember(rows, prices) {
        val (total, known) = trolleyEstimate(rows, prices)
        val amount = NumberFormat.getCurrencyInstance(Locale.UK).format(total / 100.0)
        when {
            rows.isEmpty() -> "Trolley empty"
            known == 0 -> "No matching prices"
            else -> "Est. $amount · $known/${rows.size} priced"
        }
    }
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(NotificationManager::class.java)!! }
    var enabled by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { enabled = it }
    IconToggleButton(checked = enabled, onCheckedChange = {
        if (it && Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else enabled = it
    }) {
        Icon(Icons.Default.Notifications, contentDescription = "Show remaining count in notifications")
    }
    DisposableEffect(manager) { onDispose { manager.cancel(9014) } }
    LaunchedEffect(enabled, left) {
        if (!enabled || left == 0) {
            manager.cancel(9014)
        } else if (Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            manager.createNotificationChannel(NotificationChannel("trip", "Shopping progress", NotificationManager.IMPORTANCE_LOW))
            val open = Intent(context, MainActivity::class.java).setAction("com.example.pantrypal.OPEN_SHOPPING")
            manager.notify(9014, Notification.Builder(context, "trip")
                .setSmallIcon(R.drawable.ic_shop_tile).setContentTitle("PantryPal")
                .setContentText("$left left to buy").setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC).setTimeoutAfter(7200000L)
                .setContentIntent(PendingIntent.getActivity(context, 9, open,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
        }
    }
}
