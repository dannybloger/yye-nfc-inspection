package com.yye.inspection.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

object C {
    val Navy = Color(0xFF0B3A82)
    val Blue = Color(0xFF1E63C8)
    val Bg = Color(0xFFF2F6FB)
    val Soft = Color(0xFFE6EEFA)
    val Border = Color(0xFFD6E0EE)
    val Text = Color(0xFF12233D)
    val Muted = Color(0xFF5A6B85)
    val OnNavy = Color(0xFFC9D8F0)
    val Red = Color(0xFFC62828)
    val RedSoft = Color(0xFFFDECEC)
    val Orange = Color(0xFFA4520B)
    val OrangeSoft = Color(0xFFFFF4E5)
    val Locked = Color(0xFFE9EEF5)
}

@Composable
fun YyeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.Navy, secondary = C.Blue, background = C.Bg, surface = Color.White,
            error = C.Red, onPrimary = Color.White
        ),
        content = content
    )
}

/** 泰文在上、中文在下 */
@Composable
fun Bi(
    th: String,
    zh: String,
    modifier: Modifier = Modifier,
    thSize: TextUnit = 16.sp,
    zhSize: TextUnit = 13.sp,
    thColor: Color = C.Text,
    zhColor: Color = C.Muted,
    bold: Boolean = false,
    center: Boolean = false
) {
    Column(modifier, horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
        Text(
            th, fontSize = thSize, color = thColor, lineHeight = thSize * 1.4f,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            textAlign = if (center) TextAlign.Center else TextAlign.Start
        )
        if (zh.isNotEmpty()) Text(
            zh, fontSize = zhSize, color = zhColor, lineHeight = zhSize * 1.4f,
            textAlign = if (center) TextAlign.Center else TextAlign.Start
        )
    }
}
