package com.acessamogi.app.ui.setup

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.acessamogi.app.R
import com.acessamogi.app.ui.theme.MogiColors

@Composable
internal fun MogiIcon(@DrawableRes icon: Int, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Icon(painterResource(icon), contentDescription = null, tint = color, modifier = modifier.size(size))
}

@Composable
internal fun MogiButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MogiColors.Blue,
    textColor: Color = Color.White,
    height: Dp = 56.dp,
    showArrow: Boolean = true,
    fontWeight: FontWeight = FontWeight.SemiBold,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = height),
        shape = RoundedCornerShape(height / 2),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = textColor,
            disabledContainerColor = MogiColors.Border,
            disabledContentColor = MogiColors.DisabledText,
        ),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = fontWeight))
            if (showArrow) MogiIcon(R.drawable.ic_mogi_chevron, if (enabled) textColor else MogiColors.DisabledText, 20.dp)
        }
    }
}
