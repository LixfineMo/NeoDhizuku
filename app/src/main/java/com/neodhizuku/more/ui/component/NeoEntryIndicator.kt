package com.neodhizuku.more.ui.component

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowForward
import androidx.compose.material.icons.automirrored.twotone.ArrowForwardIos
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.neodhizuku.more.ui.theme.LocalUiEngine
import com.neodhizuku.more.ui.theme.UiEngine

/** 卡片与列表项右侧的前进指示：ORIGINAL 用箭头，MIUIX 用淡灰色 ">"。 */
@Composable
fun NeoEntryIndicator(modifier: Modifier = Modifier) {
    if (LocalUiEngine.current != UiEngine.MIUIX) {
        Icon(
            imageVector = Icons.AutoMirrored.TwoTone.ArrowForward,
            contentDescription = null,
            modifier = modifier,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Icon(
            imageVector = Icons.AutoMirrored.TwoTone.ArrowForwardIos,
            contentDescription = null,
            modifier = modifier.size(14.dp),
            tint = Color(0xFF9E9E9E)
        )
    }
}
