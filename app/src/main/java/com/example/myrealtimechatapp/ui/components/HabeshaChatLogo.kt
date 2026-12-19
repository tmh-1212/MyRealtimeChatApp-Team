package com.example.myrealtimechatapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val HabeshaGreen = Color(0xFF008855)
val HabeshaGold = Color(0xFFFFB800)
val HabeshaRed = Color(0xFFE53935)
val HabeshaBlue = Color(0xFF1E88E5)

@Composable
fun HabeshaChatLogo(
    size: Dp = 80.dp,
    modifier: Modifier = Modifier
) {
    val gradientBrush = Brush.linearGradient(
        colors = listOf(HabeshaGreen, HabeshaBlue)
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size / 3))
            .background(gradientBrush),
        contentAlignment = Alignment.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.ChatBubble,
                contentDescription = "Habesha Chat Logo",
                tint = Color.White,
                modifier = Modifier.size(size * 0.6f)
            )

            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                tint = HabeshaGold,
                modifier = Modifier
                    .size(size * 0.28f)
                    .padding(bottom = size * 0.05f)
            )
        }
    }
}
