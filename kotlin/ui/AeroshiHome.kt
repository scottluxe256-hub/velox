package com.scott.aeroshi.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.scott.aeroshi.logics.rememberOneTopState

@Composable
fun AeroshiHomeScreen(
    modifier: Modifier = Modifier,
) {
    val oneTopState = rememberOneTopState()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        val containerWidth = maxWidth
        val horizontalPad = when {
            containerWidth >= 430.dp -> 16.dp
            containerWidth >= 380.dp -> 14.dp
            else -> 12.dp
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = 104.dp),
        ) {
            AeroshiOneTopSection(
                state = oneTopState,
                containerWidth = containerWidth,
                horizontalPad = horizontalPad,
            )
        }
    }
}
