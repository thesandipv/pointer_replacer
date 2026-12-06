/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */

package com.afterroot.allusive2.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.afterroot.allusive2.Constants
import com.afterroot.allusive2.Constants.POINTER_MOUSE
import com.afterroot.allusive2.Constants.POINTER_TOUCH
import com.afterroot.allusive2.R
import com.afterroot.allusive2.getMinPointerSize
import com.afterroot.allusive2.getPointerSaveDir
import com.afterroot.allusive2.model.RoomPointer
import com.afterroot.allusive2.resources.R as CommonR
import com.afterroot.utils.extensions.getDrawableExt
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import java.io.File
import java.io.FileOutputStream
import timber.log.Timber

data class MainUiState(
  val appliedPointerPath: String? = null,
  val appliedPointerSize: Int = 0,
  val appliedPointerPadding: Int = 0,
  val appliedMousePath: String? = null,
  val appliedMouseSize: Int = 0,
  val appliedMousePadding: Int = 0,
  val selectedPointerPath: String? = null,
  val selectedPointerName: String? = null,
  val pointerSize: Int = 0,
  val pointerPadding: Int = 0,
  val pointerColor: Int = 0,
  val pointerAlpha: Int = 255,
  val selectedMousePath: String? = null,
  val selectedMouseName: String? = null,
  val mouseSize: Int = 0,
  val mousePadding: Int = 0,
  val mouseColor: Int = 0,
  val mouseAlpha: Int = 255,
  val isAlphaEnabled: Boolean = false,
  val applyMethodName: String = "",
  val bannerAdUnitId: String = "",
  val activeChooserType: Int? = null,
)

/**
 * Exports a pointer image to a destination file applying size, padding, tint, and alpha
 * directly via Canvas on background thread without requiring a View.
 */
fun exportPointerToFile(
  sourcePath: String,
  exportPath: String,
  size: Int,
  padding: Int,
  tintColor: Int,
  alpha: Int,
): Boolean {
  val srcFile = File(sourcePath)
  if (!srcFile.exists()) return false

  val exportFile = File(exportPath)
  exportFile.parentFile?.mkdirs()

  val srcBitmap = BitmapFactory.decodeFile(sourcePath) ?: return false

  val effectiveSize = size.coerceAtLeast(1)
  val outputBitmap = createBitmap(effectiveSize, effectiveSize)
  val canvas = Canvas(outputBitmap)

  val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.alpha = alpha.coerceIn(0, 255)
    if (tintColor != 0) {
      colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_ATOP)
    }
  }

  val availableSize = (effectiveSize - 2 * padding).coerceAtLeast(1)
  val destRect = Rect(
    padding,
    padding,
    padding + availableSize,
    padding + availableSize,
  )
  val srcRect = Rect(0, 0, srcBitmap.width, srcBitmap.height)
  canvas.drawBitmap(srcBitmap, srcRect, destRect, paint)

  Runtime.getRuntime().exec("chmod 666 $exportPath")
  return try {
    FileOutputStream(exportFile).use { out ->
      outputBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
      out.flush()
    }
    true
  } catch (e: Exception) {
    Timber.e(e, "Failed to export pointer bitmap to %s", exportPath)
    false
  }
}

@Composable
fun MainScreen(
  state: MainUiState,
  localPointers: List<RoomPointer>,
  onApplyMethodClick: () -> Unit,
  onChangePointerClick: (Int) -> Unit,
  onCustomizeClick: (Int) -> Unit,
  onDismissChooser: () -> Unit,
  onPointerSelected: (Int, RoomPointer) -> Unit,
  onPointerDelete: (RoomPointer) -> Unit,
  onNavigateToRepo: () -> Unit,
  onImportClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 80.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    if (state.bannerAdUnitId.isNotEmpty()) {
      Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
      ) {
        AndroidView(
          factory = { context ->
            AdView(context).apply {
              setAdSize(AdSize.BANNER)
              this.adUnitId = state.bannerAdUnitId
              loadAd(AdRequest.Builder().build())
            }
          },
        )
      }
    }

    // Apply Method Card
    Card(
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onApplyMethodClick),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = state.applyMethodName.ifBlank { "Apply Method" },
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.Medium,
        )
      }
    }

    // Touch Pointer Card
    PointerCard(
      title = stringResource(CommonR.string.text_cur_pointer),
      appliedPath = state.appliedPointerPath,
      appliedSize = state.appliedPointerSize,
      appliedPadding = state.appliedPointerPadding,
      selectedPath = state.selectedPointerPath,
      selectedName = state.selectedPointerName,
      selectedSize = state.pointerSize,
      selectedPadding = state.pointerPadding,
      selectedColor = state.pointerColor,
      selectedAlpha = if (state.isAlphaEnabled) state.pointerAlpha else 255,
      changeSubtitle = stringResource(CommonR.string.text_click_to_change_pointer),
      onChangeClick = { onChangePointerClick(POINTER_TOUCH) },
      onCustomizeClick = { onCustomizeClick(POINTER_TOUCH) },
    )

    // Mouse Pointer Card
    PointerCard(
      title = stringResource(CommonR.string.text_cur_mouse),
      appliedPath = state.appliedMousePath,
      appliedSize = state.appliedMouseSize,
      appliedPadding = state.appliedMousePadding,
      selectedPath = state.selectedMousePath,
      selectedName = state.selectedMouseName,
      selectedSize = state.mouseSize,
      selectedPadding = state.mousePadding,
      selectedColor = state.mouseColor,
      selectedAlpha = if (state.isAlphaEnabled) state.mouseAlpha else 255,
      changeSubtitle = stringResource(CommonR.string.text_click_to_mouse),
      onChangeClick = { onChangePointerClick(POINTER_MOUSE) },
      onCustomizeClick = { onCustomizeClick(POINTER_MOUSE) },
    )
  }

  // Pointer Chooser Bottom Sheet
  if (state.activeChooserType != null) {
    PointerChooserBottomSheet(
      pointerType = state.activeChooserType,
      pointers = localPointers,
      onDismiss = onDismissChooser,
      onPointerSelect = { pointer ->
        onPointerSelected(state.activeChooserType, pointer)
      },
      onPointerDelete = onPointerDelete,
      onNavigateToRepo = onNavigateToRepo,
      onImportClick = onImportClick,
    )
  }
}

@Composable
fun PointerCard(
  title: String,
  appliedPath: String?,
  appliedSize: Int,
  appliedPadding: Int,
  selectedPath: String?,
  selectedName: String?,
  selectedSize: Int,
  selectedPadding: Int,
  selectedColor: Int,
  selectedAlpha: Int,
  changeSubtitle: String,
  onChangeClick: () -> Unit,
  onCustomizeClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Applied Row
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
        )

        if (!appliedPath.isNullOrBlank() && File(appliedPath).exists()) {
          PointerPreviewBox(
            filePath = appliedPath,
            size = appliedSize,
            padding = appliedPadding,
            color = 0,
            alpha = 255,
            boxSize = 56.dp,
          )
        } else {
          Text(
            text = stringResource(CommonR.string.no_pointer_applied),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.5f))

      // Selected Row (Clickable to change)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .clickable(onClick = onChangeClick)
          .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = selectedName?.ifBlank { stringResource(CommonR.string.text_will_change_to) }
              ?: stringResource(CommonR.string.text_will_change_to),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = changeSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        if (!selectedPath.isNullOrBlank() && File(selectedPath).exists()) {
          PointerPreviewBox(
            filePath = selectedPath,
            size = selectedSize,
            padding = selectedPadding,
            color = selectedColor,
            alpha = selectedAlpha,
            boxSize = 56.dp,
          )
        }
      }

      // Customize Action Button
      OutlinedButton(
        onClick = onCustomizeClick,
        modifier = Modifier.align(Alignment.CenterHorizontally),
      ) {
        Text(text = stringResource(CommonR.string.text_action_customize))
      }
    }
  }
}

@Composable
fun PointerPreviewBox(
  filePath: String,
  size: Int,
  padding: Int,
  color: Int,
  alpha: Int,
  boxSize: Dp,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .size(boxSize)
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

    val context = LocalContext.current
    val painter = rememberAsyncImagePainter(
      model = ImageRequest.Builder(context)
        .data(File(filePath))
        .crossfade(true)
        .build(),
    )

    val density = LocalDensity.current
    val effectiveSizeDp = if (size > 0) with(density) { size.toDp() } else (boxSize - 16.dp)
    val effectivePaddingDp = if (padding > 0) with(density) { padding.toDp() } else 0.dp

    Image(
      painter = painter,
      contentDescription = null,
      colorFilter = if (color != 0) ColorFilter.tint(Color(color)) else null,
      alpha = alpha / 255f,
      modifier = Modifier
        .size(effectiveSizeDp.coerceAtMost(boxSize))
        .padding(effectivePaddingDp.coerceAtMost(boxSize / 4)),
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PointerChooserBottomSheet(
  pointerType: Int,
  pointers: List<RoomPointer>,
  onDismiss: () -> Unit,
  onPointerSelect: (RoomPointer) -> Unit,
  onPointerDelete: (RoomPointer) -> Unit,
  onNavigateToRepo: () -> Unit,
  onImportClick: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var pointerToDelete by remember { mutableStateOf<RoomPointer?>(null) }
  val context = LocalContext.current
  val targetPath = remember { context.getPointerSaveDir() }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      val title = if (pointerType == POINTER_MOUSE) {
        stringResource(CommonR.string.dialog_title_select_mouse_pointer)
      } else {
        stringResource(CommonR.string.dialog_title_select_pointer)
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        TextButton(onClick = onImportClick) {
          Text(text = stringResource(CommonR.string.action_import_pointers))
        }
      }

      if (pointers.isNotEmpty()) {
        Text(
          text = stringResource(CommonR.string.pointer_grid_hint),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .height(380.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(pointers, key = { it.id }) { pointer ->
            PointerItemRow(
              pointer = pointer,
              targetPath = targetPath,
              onClick = { onPointerSelect(pointer) },
              onLongClick = { pointerToDelete = pointer },
              onDeleteClick = { pointerToDelete = pointer },
            )
          }
        }
      } else {
        // Empty State
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Text(
            text = stringResource(CommonR.string.msg_no_pointers_installed),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
          )

          Button(onClick = onNavigateToRepo) {
            Text(text = stringResource(CommonR.string.install_manage_pointers))
          }

          Text(
            text = stringResource(CommonR.string.text_or),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          OutlinedButton(onClick = onImportClick) {
            Text(text = stringResource(CommonR.string.action_import_pointers))
          }
        }
      }
    }
  }

  // Delete Confirmation Dialog
  pointerToDelete?.let { item ->
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { pointerToDelete = null },
      title = { Text("${stringResource(CommonR.string.text_delete)} ${item.pointer_name}") },
      text = { Text(stringResource(CommonR.string.text_delete_confirm)) },
      confirmButton = {
        Button(
          onClick = {
            onPointerDelete(item)
            pointerToDelete = null
          },
        ) {
          Text(stringResource(CommonR.string.text_yes))
        }
      },
      dismissButton = {
        TextButton(onClick = { pointerToDelete = null }) {
          Text(stringResource(CommonR.string.text_no))
        }
      },
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PointerItemRow(
  pointer: RoomPointer,
  targetPath: String,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onDeleteClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(8.dp))
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick,
      ),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(RoundedCornerShape(6.dp)),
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

        val filePath = targetPath + pointer.file_name
        if (File(filePath).exists()) {
          Image(
            painter = rememberAsyncImagePainter(
              model = ImageRequest.Builder(LocalContext.current)
                .data(File(filePath))
                .crossfade(true)
                .build(),
            ),
            contentDescription = pointer.pointer_name,
            modifier = Modifier.size(36.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = pointer.pointer_name ?: "",
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.Medium,
        )
        Text(
          text = String.format(
            stringResource(CommonR.string.str_format_uploaded_by),
            pointer.uploader_name,
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      IconButton(onClick = onDeleteClick) {
        Icon(
          imageVector = Icons.Outlined.Delete,
          contentDescription = stringResource(CommonR.string.text_delete),
          tint = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}
