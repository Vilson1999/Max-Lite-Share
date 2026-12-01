package com.example.lite.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lite.R
import com.example.lite.ui.components.GlassBrandIcon
import com.example.lite.ui.components.LiteText
import com.example.lite.ui.theme.LiteTheme

@Composable
fun SplashScreen(
    modifier: Modifier = Modifier
) {
    val colors = LiteTheme.colors

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.testTag("splash_app_icon"),
                contentAlignment = Alignment.Center
            ) {
                GlassBrandIcon(
                    badgeLabel = "LITE",
                    size = 128.dp,
                    description = stringResource(R.string.app_name)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            LiteText(
                text = stringResource(R.string.app_name),
                style = LiteTheme.typography.headlineMedium.copy(
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp
                ),
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("splash_app_name")
            )

            Spacer(modifier = Modifier.height(8.dp))

            LiteText(
                text = stringResource(R.string.developer_name),
                style = LiteTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.5.sp
                ),
                color = colors.primary,
                maxLines = 1,
                modifier = Modifier.testTag("splash_developer_name")
            )
        }
    }
}
