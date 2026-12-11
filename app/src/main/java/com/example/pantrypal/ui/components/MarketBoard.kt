package com.example.pantrypal.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pantrypal.R

@Composable
internal fun MarketAwning(stripe: Color, alternate: Color) {
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        val count = (size.width / 22.dp.toPx()).toInt().coerceAtLeast(1) or 1
        val width = size.width / count
        repeat(count) { i ->
            val colour = if (i % 2 == 0) stripe else alternate
            val x = i * width
            drawRect(colour, Offset(x, 0f), Size(width, size.height / 2))
            drawOval(colour, Offset(x, 0f), Size(width, size.height))
        }
    }
}

@Composable
internal fun MarketBoard(stock: Int, due: Int, low: Int, onOpenInventory: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = colours.primary,
        contentColor = colours.onPrimary
    ) {
        Column {
            MarketAwning(colours.secondaryContainer, colours.tertiaryContainer)
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("PANTRYPAL", style = MaterialTheme.typography.labelMedium, letterSpacing = 2.sp)
                    Text("Your kitchen", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("$due expiring soon · $low restock ideas", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onOpenInventory,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colours.secondaryContainer,
                            contentColor = colours.onSecondaryContainer
                        )
                    ) {
                        Text(if (stock == 0) "Open pantry" else "View pantry ($stock)")
                    }
                }
                // The adaptive icon has transparent padding around the grocery bag.
                Image(
                    painterResource(R.drawable.pantrypal_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(88.dp).scale(1.6f)
                )
            }
        }
    }
}
