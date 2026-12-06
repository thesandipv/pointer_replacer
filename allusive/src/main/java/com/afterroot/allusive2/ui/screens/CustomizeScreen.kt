/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */

package com.afterroot.allusive2.ui.screens

import android.annotation.SuppressLint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.color.ColorPalette
import com.afollestad.materialdialogs.color.colorChooser
import com.afterroot.allusive2.Constants.POINTER_TOUCH
import com.afterroot.allusive2.Settings
import com.afterroot.allusive2.getMinPointerSize
import com.afterroot.allusive2.resources.R as CommonR
import java.io.File
import kotlin.math.roundToInt

@Composable
fun CustomizeScreen(
  pointerType: Int,
  settings: Settings,
  onNavigateUp: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val minSize = remember(context) { context.getMinPointerSize() }

  var size by remember {
    mutableIntStateOf(
      if (pointerType == POINTER_TOUCH) {
        settings.pointerSize.coerceAtLeast(minSize)
      } else {
        settings.mouseSize.coerceAtLeast(minSize)
      },
    )
  }
  var padding by remember {
    mutableIntStateOf(if (pointerType == POINTER_TOUCH) settings.pointerPadding else settings.mousePadding)
  }
  var alpha by remember {
    mutableIntStateOf(if (pointerType == POINTER_TOUCH) settings.pointerAlpha else settings.mouseAlpha)
  }
  var color by remember {
    mutableIntStateOf(if (pointerType == POINTER_TOUCH) settings.pointerColor else settings.mouseColor)
  }

  val typePath = remember {
    if (pointerType == POINTER_TOUCH) {
      settings.selectedPointerPath.orEmpty()
    } else {
      settings.selectedMousePath.orEmpty()
    }
  }

  @SuppressLint("CheckResult")
  fun showColorChooser() {
    val tmpColor = if (pointerType == POINTER_TOUCH) {
      settings.pointerTmpColor
    } else {
      settings.mouseTmpColor
    }

    MaterialDialog(context).show {
      title(CommonR.string.choose_color)
      colorChooser(
        ColorPalette.Primary,
        ColorPalette.PrimarySub,
        allowCustomArgb = true,
        showAlphaSelector = true,
        initialSelection = tmpColor,
      ) { _, selectedColor ->
        color = selectedColor
        if (pointerType == POINTER_TOUCH) {
          settings.pointerTmpColor = selectedColor
        } else {
          settings.mouseTmpColor = selectedColor
        }
      }
      positiveButton(android.R.string.ok)
      negativeButton(android.R.string.cancel)
    }
  }

  fun resetColor() {
    if (pointerType == POINTER_TOUCH) {
      settings.pointerTmpColor = 0
    } else {
      settings.mouseTmpColor = 0
    }
    color = 0
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = {
          if (pointerType == POINTER_TOUCH) {
            settings.apply {
              pointerSize = size
              pointerPadding = padding
              pointerAlpha = alpha
              pointerColor = color
            }
          } else {
            settings.apply {
              mouseSize = size
              mousePadding = padding
              mouseAlpha = alpha
              mouseColor = color
            }
          }
          onNavigateUp()
        },
        icon = { Icon(Icons.Default.Check, contentDescription = null) },
        text = { Text(stringResource(CommonR.string.text_action_apply)) },
      )
    },
    modifier = modifier.fillMaxSize(),
  ) { scaffoldPadding ->
    CustomizePointerScreen(
      typePath = typePath,
      size = size,
      minSize = minSize,
      maxSize = settings.maxPointerSize,
      padding = padding,
      maxPadding = settings.maxPointerPadding,
      alpha = alpha,
      isAlphaEnabled = settings.isEnableAlpha,
      tintColor = color,
      onSizeChange = { size = it },
      onPaddingChange = { padding = it },
      onAlphaChange = { alpha = it },
      onChangeColorClick = { showColorChooser() },
      onResetColorClick = { resetColor() },
      modifier = Modifier.padding(scaffoldPadding),
    )
  }
}

@Composable
fun CustomizePointerScreen(
  typePath: String,
  size: Int,
  minSize: Int,
  maxSize: Int,
  padding: Int,
  maxPadding: Int,
  alpha: Int,
  isAlphaEnabled: Boolean,
  tintColor: Int,
  onSizeChange: (Int) -> Unit,
  onPaddingChange: (Int) -> Unit,
  onAlphaChange: (Int) -> Unit,
  onChangeColorClick: () -> Unit,
  onResetColorClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Card(
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = stringResource(CommonR.string.pointer_preview),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )

        Box(
          modifier = Modifier
            .size(100.dp)
            .clip(RoundedCornerShape(8.dp)),
          contentAlignment = Alignment.Center,
        ) {
          val imageBitmap = ImageBitmap.imageResource(id = CommonR.drawable.transparent_rect)

          val tiledBrush = remember(imageBitmap) {
            ShaderBrush(
              ImageShader(
                image = imageBitmap,
                tileModeX = TileMode.Repeated,
                tileModeY = TileMode.Repeated,
              ),
            )
          }
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(tiledBrush),
          )

          if (typePath.isNotEmpty()) {
            val context = LocalContext.current
            val painter = rememberAsyncImagePainter(
              model = ImageRequest.Builder(context)
                .data(File(typePath))
                .crossfade(true)
                .build(),
            )

            val density = LocalDensity.current
            val sizeDp = with(density) { size.toDp() }
            val paddingDp = with(density) { padding.toDp() }

            Image(
              painter = painter,
              contentDescription = null,
              colorFilter = if (tintColor != 0) ColorFilter.tint(Color(tintColor)) else null,
              alpha = alpha / 255f,
              modifier = Modifier
                .size(sizeDp)
                .padding(paddingDp),
            )
          }
        }
      }
    }

    Card(
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "${stringResource(CommonR.string.text_size)}: $size*$size",
            style = MaterialTheme.typography.bodyMedium,
          )
          Text(
            text = "| ${stringResource(CommonR.string.text_padding)}: $padding",
            style = MaterialTheme.typography.bodyMedium,
          )
          if (isAlphaEnabled) {
            Text(
              text = "| ${stringResource(CommonR.string.text_alpha)}: $alpha",
              style = MaterialTheme.typography.bodyMedium,
            )
          }
        }

        SliderControlRow(
          value = size,
          valueRange = minSize.toFloat()..maxSize.toFloat(),
          onValueChange = onSizeChange,
          contentDescriptionMinus = "Decrease size",
          contentDescriptionPlus = "Increase size",
        )

        SliderControlRow(
          value = padding,
          valueRange = 0f..maxPadding.toFloat(),
          onValueChange = onPaddingChange,
          contentDescriptionMinus = "Decrease padding",
          contentDescriptionPlus = "Increase padding",
        )

        if (isAlphaEnabled) {
          SliderControlRow(
            value = alpha,
            valueRange = 0f..255f,
            onValueChange = onAlphaChange,
            contentDescriptionMinus = "Decrease alpha",
            contentDescriptionPlus = "Increase alpha",
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
      OutlinedButton(
        onClick = onResetColorClick,
      ) {
        Text(text = stringResource(CommonR.string.reset_color))
      }
      Button(
        onClick = onChangeColorClick,
      ) {
        Text(text = stringResource(CommonR.string.change_color))
      }
    }
  }
}

@Composable
private fun SliderControlRow(
  value: Int,
  valueRange: ClosedFloatingPointRange<Float>,
  onValueChange: (Int) -> Unit,
  contentDescriptionMinus: String,
  contentDescriptionPlus: String,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    IconButton(
      onClick = {
        onValueChange((value - 1).coerceAtLeast(valueRange.start.toInt()))
      },
    ) {
      Icon(
        painter = painterResource(CommonR.drawable.ic_action_minus),
        contentDescription = contentDescriptionMinus,
      )
    }

    Slider(
      value = value.toFloat(),
      onValueChange = { onValueChange(it.roundToInt()) },
      valueRange = valueRange,
      modifier = Modifier.weight(1f),
    )

    IconButton(
      onClick = {
        onValueChange((value + 1).coerceAtMost(valueRange.endInclusive.toInt()))
      },
    ) {
      Icon(
        painter = painterResource(CommonR.drawable.ic_action_plus),
        contentDescription = contentDescriptionPlus,
      )
    }
  }
}
