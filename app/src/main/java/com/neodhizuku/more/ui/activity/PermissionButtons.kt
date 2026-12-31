package com.neodhizuku.more.ui.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.neodhizuku.more.ui.component.NeoButton

/**
 * 授权 / 单次执行确认弹窗的同意与拒绝按钮。
 * 触屏与鼠标横排；无触摸屏设备上竖排全宽，且初始焦点由调用方钉在「拒绝」，
 * 避免上一屏残留的按键把权限误授予出去。
 */
@Composable
fun PermissionButtons(
    vertical: Boolean,
    sheetColors: PermissionSheetColors,
    safeFocus: FocusRequester,
    agreeText: String,
    refuseText: String,
    bottomMarginDp: Int,
    onAgree: () -> Unit,
    onRefuse: () -> Unit
) {
    if (vertical) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = bottomMarginDp.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ActionButton(
                text = agreeText,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                containerColor = sheetColors.lightButton,
                contentColor = sheetColors.onLightButton,
                onClick = onAgree
            )
            ActionButton(
                text = refuseText,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .focusRequester(safeFocus),
                containerColor = sheetColors.deepButton,
                contentColor = sheetColors.onDeepButton,
                onClick = onRefuse
            )
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = bottomMarginDp.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ActionButton(
            text = agreeText,
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            containerColor = sheetColors.lightButton,
            contentColor = sheetColors.onLightButton,
            onClick = onAgree
        )
        ActionButton(
            text = refuseText,
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            containerColor = sheetColors.deepButton,
            contentColor = sheetColors.onDeepButton,
            onClick = onRefuse
        )
    }
}

@Composable
private fun ActionButton(
    text: String,
    modifier: Modifier,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    NeoButton(
        onClick = onClick,
        modifier = modifier,
        cornerRadius = 14.dp,
        containerColor = containerColor,
        contentColor = contentColor
    ) {
        Text(text = text)
    }
}
