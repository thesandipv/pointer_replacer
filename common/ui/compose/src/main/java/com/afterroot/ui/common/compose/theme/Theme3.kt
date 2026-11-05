/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */
package com.afterroot.ui.common.compose.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import com.afterroot.allusive2.data.model.DarkThemeConfig

@Composable
fun Theme(
  darkThemeConfig: DarkThemeConfig? = null,
  darkTheme: Boolean? = null,
  dynamicColor: Boolean? = null,
  content: @Composable () -> Unit,
) {
  val context = LocalContext.current

  val isDark = when {
    darkTheme != null -> darkTheme
    darkThemeConfig == DarkThemeConfig.LIGHT -> false
    darkThemeConfig == DarkThemeConfig.DARK -> true
    else -> isSystemInDarkTheme()
  }

  val useDynamic = (dynamicColor ?: true) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  val colorScheme: ColorScheme = when {
    useDynamic && isDark -> dynamicDarkColorScheme(context)
    useDynamic && !isDark -> dynamicLightColorScheme(context)
    isDark -> darkColorScheme()
    else -> lightColorScheme()
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = MaterialTheme.typography,
    content = {
      CompositionLocalProvider(
        LocalContentColor provides contentColorFor(backgroundColor = colorScheme.surface),
        content = content,
      )
    },
  )
}
