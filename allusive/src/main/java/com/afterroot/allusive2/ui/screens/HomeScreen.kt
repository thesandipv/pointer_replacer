/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */

package com.afterroot.allusive2.ui.screens

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.asFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afterroot.allusive2.BuildConfig
import com.afterroot.allusive2.Constants
import com.afterroot.allusive2.Constants.POINTER_TOUCH
import com.afterroot.allusive2.Settings
import com.afterroot.allusive2.base.reboot
import com.afterroot.allusive2.base.softReboot
import com.afterroot.allusive2.database.MyDatabase
import com.afterroot.allusive2.database.addLocalPointer
import com.afterroot.allusive2.getMinPointerSize
import com.afterroot.allusive2.getPointerSaveDir
import com.afterroot.allusive2.getPointerSaveRootDir
import com.afterroot.allusive2.model.RoomPointer
import com.afterroot.allusive2.resources.R as CommonR
import com.afterroot.allusive2.utils.whenBuildIs
import com.afterroot.allusive2.viewmodel.MainSharedViewModel
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.play.core.review.ReviewManagerFactory
import com.google.android.play.core.review.testing.FakeReviewManager
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
  settings: Settings,
  myDatabase: MyDatabase,
  sharedViewModel: MainSharedViewModel,
  remoteConfig: FirebaseRemoteConfig,
  onNavigateToCustomize: (Int) -> Unit,
  onNavigateToRepo: () -> Unit,
  onNavigateToEditProfile: () -> Unit = {},
  onNavigateToMagiskRRO: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  val targetPath = remember(context) { context.getPointerSaveDir() }

  var uiState by remember { mutableStateOf(MainUiState()) }
  val localPointers by myDatabase.pointerDao().getAll().asFlow()
    .collectAsStateWithLifecycle(initialValue = emptyList())

  fun loadCurrentPointers() {
    val pointerPath = settings.pointerPath
    val mousePath = settings.mousePath
    val appliedPointerSize = settings.appliedPointerSize
    val appliedPointerPadding = settings.appliedPointerPadding
    val appliedMouseSize = settings.appliedMouseSize
    val appliedMousePadding = settings.appliedMousePadding
    val selectedPointerPath = settings.selectedPointerPath
    val selectedMousePath = settings.selectedMousePath
    var size = settings.pointerSize
    var mouseSize = settings.mouseSize
    val padding = settings.pointerPadding
    val mousePadding = settings.mousePadding
    val pointerColor = settings.pointerColor
    val mouseColor = settings.mouseColor

    val minSize = context.getMinPointerSize()
    if (size <= 0) size = minSize
    if (mouseSize <= 0) mouseSize = minSize

    val applyMethodText = if (BuildConfig.DISTRIBUTION == "play") {
      context.getString(CommonR.string.text_info_method, "Xposed")
    } else {
      context.getString(CommonR.string.text_info_method, settings.applyMethodName)
    }

    uiState = uiState.copy(
      appliedPointerPath = pointerPath,
      appliedPointerSize = appliedPointerSize,
      appliedPointerPadding = appliedPointerPadding,
      appliedMousePath = mousePath,
      appliedMouseSize = appliedMouseSize,
      appliedMousePadding = appliedMousePadding,
      selectedPointerPath = selectedPointerPath,
      selectedPointerName = settings.selectedPointerName,
      pointerSize = size,
      pointerPadding = padding,
      pointerColor = pointerColor,
      pointerAlpha = settings.pointerAlpha,
      selectedMousePath = selectedMousePath,
      selectedMouseName = settings.selectedMouseName,
      mouseSize = mouseSize,
      mousePadding = mousePadding,
      mouseColor = mouseColor,
      mouseAlpha = settings.mouseAlpha,
      isAlphaEnabled = settings.isEnableAlpha,
      applyMethodName = applyMethodText,
    )
  }

  LaunchedEffect(Unit) {
    loadCurrentPointers()
    val bannerAdUnitId: String = whenBuildIs(
      debug = context.getString(CommonR.string.ad_banner_unit_id),
      release = remoteConfig.getString("ad_main_unit_id"),
    )
    uiState = uiState.copy(bannerAdUnitId = bannerAdUnitId)
  }

  fun showRebootDialog() {
    MaterialAlertDialogBuilder(context).apply {
      setTitle(CommonR.string.reboot)
      setMessage(CommonR.string.text_reboot_confirm)
      setPositiveButton(CommonR.string.reboot) { _, _ ->
        try {
          reboot()
        } catch (e: Exception) {
          e.printStackTrace()
        }
      }
      setNegativeButton("Later") { dialog, _ ->
        dialog.cancel()
      }
      setNeutralButton(CommonR.string.text_soft_reboot) { _, _ ->
        try {
          softReboot()
        } catch (e: Exception) {
          e.printStackTrace()
        }
      }
    }.show()
  }

  fun showPointerAppliedMessage() {
    coroutineScope.launch {
      val result = snackbarHostState.showSnackbar(
        message = context.getString(CommonR.string.text_pointer_applied),
        actionLabel = context.getString(CommonR.string.reboot),
        duration = SnackbarDuration.Long,
      )
      if (result == SnackbarResult.ActionPerformed) {
        showRebootDialog()
      }
    }
  }

  fun applyPointer() {
    val state = uiState
    if (state.selectedPointerPath == null || !File(state.selectedPointerPath).exists()) {
      sharedViewModel.displayMsg(context.getString(CommonR.string.msg_pointer_not_selected))
      return
    }
    if (state.selectedMousePath == null || !File(state.selectedMousePath).exists()) {
      sharedViewModel.displayMsg(context.getString(CommonR.string.msg_mouse_not_selected))
      return
    }
    val filesDir = context.getPointerSaveRootDir()
    val pointerPath = "$filesDir/pointer.png"
    val mousePath = "$filesDir/mouse.png"

    settings.pointerPath = pointerPath
    settings.mousePath = mousePath
    settings.appliedPointerSize = settings.pointerSize
    settings.appliedPointerPadding = settings.pointerPadding
    settings.appliedMouseSize = settings.mouseSize
    settings.appliedMousePadding = settings.mousePadding

    coroutineScope.launch(Dispatchers.IO) {
      exportPointerToFile(
        sourcePath = state.selectedPointerPath,
        exportPath = pointerPath,
        size = state.pointerSize,
        padding = state.pointerPadding,
        tintColor = state.pointerColor,
        alpha = if (state.isAlphaEnabled) state.pointerAlpha else 255,
      )
      exportPointerToFile(
        sourcePath = state.selectedMousePath,
        exportPath = mousePath,
        size = state.mouseSize,
        padding = state.mousePadding,
        tintColor = state.mouseColor,
        alpha = if (state.isAlphaEnabled) state.mouseAlpha else 255,
      )

      withContext(Dispatchers.Main) {
        loadCurrentPointers()
        val activity = context as? Activity
        if (activity != null) {
          val reviewManager = if (BuildConfig.DEBUG) {
            FakeReviewManager(context)
          } else {
            ReviewManagerFactory.create(context)
          }
          reviewManager.requestReviewFlow().addOnCompleteListener { task ->
            if (task.isSuccessful) {
              task.result?.let {
                val flow = reviewManager.launchReviewFlow(activity, it)
                flow.addOnCompleteListener {
                  showPointerAppliedMessage()
                }
              }
            } else {
              showPointerAppliedMessage()
            }
          }
        } else {
          showPointerAppliedMessage()
        }
      }
    }
  }

  fun showApplyMethodDialog() {
    MaterialAlertDialogBuilder(context)
      .setTitle("Apply Pointer With")
      .setItems(CommonR.array.pointer_apply_modes) { _, which ->
        settings.applyMethod = which
        loadCurrentPointers()
        when (which) {
          Constants.INDEX_XPOSED_METHOD -> applyPointer()
          Constants.INDEX_RRO_METHOD -> {
            if (BuildConfig.DISTRIBUTION != "github") {
              applyPointer()
            } else {
              onNavigateToMagiskRRO()
            }
          }
        }
      }.show()
  }

  fun deleteLocalPointer(item: RoomPointer) {
    val pointerFile = File(targetPath + item.file_name)
    if (!pointerFile.exists() || pointerFile.delete()) {
      coroutineScope.launch {
        myDatabase.pointerDao().delete(item)
      }
      Toast.makeText(context, context.getString(CommonR.string.msg_delete_success), Toast.LENGTH_SHORT).show()
    } else {
      Toast.makeText(context, context.getString(CommonR.string.msg_delete_failed), Toast.LENGTH_SHORT).show()
    }
  }

  val openTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    val dir = DocumentFile.fromTreeUri(context, uri)
    if (dir?.findFile(".nomedia")?.exists() == false) {
      dir.createFile("*/text", ".nomedia")
    }
    settings.safUri = uri.toString()
    val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    (context as? Activity)?.contentResolver?.takePersistableUriPermission(uri, takeFlags)
    Toast.makeText(context, "Selected: ${uri.path}", Toast.LENGTH_SHORT).show()
  }

  fun importPointers() {
    val safUri = settings.safUri ?: ""
    if (safUri.isEmpty()) {
      openTree.launch(null)
    } else {
      val fileNames = arrayListOf<String>()
      val pointerFolder = DocumentFile.fromTreeUri(context, safUri.toUri())
      pointerFolder?.listFiles()?.filterNotNull()?.forEach { docFile ->
        val fileName = docFile.name ?: return@forEach
        if (fileName == ".nomedia") return@forEach
        fileNames.add(fileName)
        coroutineScope.launch(Dispatchers.IO) {
          context.contentResolver.openInputStream(docFile.uri)?.use { fis ->
            val saveFile = File(context.getPointerSaveDir(), fileName)
            FileOutputStream(saveFile).use { fos ->
              fis.copyTo(fos)
            }
          }
        }
      }
      coroutineScope.launch {
        fileNames.forEach { filename ->
          myDatabase.addLocalPointer(filename)
        }
      }
    }
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = {
          if (BuildConfig.DISTRIBUTION == "play") {
            settings.applyMethod = Constants.INDEX_XPOSED_METHOD
            applyPointer()
          } else {
            showApplyMethodDialog()
          }
        },
        icon = { Icon(Icons.Default.Check, contentDescription = null) },
        text = { Text(stringResource(CommonR.string.text_action_apply)) },
      )
    },
    modifier = modifier.fillMaxSize(),
  ) { scaffoldPadding ->
    MainScreen(
      state = uiState,
      localPointers = localPointers,
      onApplyMethodClick = {
        if (BuildConfig.DISTRIBUTION != "play") {
          showApplyMethodDialog()
        }
      },
      onChangePointerClick = { pointerType ->
        uiState = uiState.copy(activeChooserType = pointerType)
      },
      onCustomizeClick = { pointerType ->
        if (pointerType == POINTER_TOUCH) {
          if (uiState.selectedPointerPath == null || !File(uiState.selectedPointerPath.orEmpty()).exists()) {
            sharedViewModel.displayMsg(context.getString(CommonR.string.msg_pointer_not_selected))
            return@MainScreen
          }
        } else {
          if (uiState.selectedMousePath == null || !File(uiState.selectedMousePath.orEmpty()).exists()) {
            sharedViewModel.displayMsg(context.getString(CommonR.string.msg_mouse_not_selected))
            return@MainScreen
          }
        }
        onNavigateToCustomize(pointerType)
      },
      onDismissChooser = {
        uiState = uiState.copy(activeChooserType = null)
      },
      onPointerSelected = { pointerType, pointer ->
        if (pointerType == POINTER_TOUCH) {
          settings.selectedPointerName = pointer.pointer_name
          settings.selectedPointerPath = targetPath + pointer.file_name
        } else {
          settings.selectedMouseName = pointer.pointer_name
          settings.selectedMousePath = targetPath + pointer.file_name
        }
        uiState = uiState.copy(activeChooserType = null)
        loadCurrentPointers()
      },
      onPointerDelete = { pointer ->
        deleteLocalPointer(pointer)
      },
      onNavigateToRepo = {
        uiState = uiState.copy(activeChooserType = null)
        onNavigateToRepo()
      },
      onImportClick = {
        importPointers()
      },
      modifier = Modifier.padding(scaffoldPadding),
    )
  }
}
