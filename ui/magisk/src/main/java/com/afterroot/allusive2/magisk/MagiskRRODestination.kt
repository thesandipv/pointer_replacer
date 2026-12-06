/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */
package com.afterroot.allusive2.magisk

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.afterroot.allusive2.Constants
import com.afterroot.allusive2.Settings
import com.afterroot.allusive2.base.BuildConfig
import com.afterroot.allusive2.data.pointers
import com.afterroot.allusive2.database.DatabaseFields
import com.afterroot.allusive2.model.Pointer
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.storage.FirebaseStorage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber

@Composable
fun MagiskRRODestination(
  repoDocId: String,
  pointerFileName: String,
  pointerType: Int,
  storage: FirebaseStorage,
  firestore: FirebaseFirestore,
  settings: Settings,
  okHttpClient: OkHttpClient,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  var uiState by remember {
    val rootManager = getInstalledRootManager(context)
    mutableStateOf(
      MagiskRROUiState(
        pointerType = pointerType,
        rootManagerName = if (rootManager != RootManager.UNKNOWN) {
          rootManager.displayName
        } else {
          "Root Manager"
        },
      ),
    )
  }

  fun appendLog(text: String) {
    if (text.isBlank()) return
    uiState = uiState.copy(
      logText = if (uiState.logText.isBlank()) text else "${uiState.logText}\n$text",
    )
  }

  fun setLoading(loading: Boolean) {
    uiState = uiState.copy(isLoading = loading)
  }

  fun setModuleReady(path: String) {
    uiState = uiState.copy(isModuleReady = true, modulePath = path)
  }

  val isMouse = pointerType == Constants.POINTER_MOUSE
  val stem = pointerFileName.substringBeforeLast(".")
  val downloadApkFileName = if (isMouse) "RRO_mouse_$stem.apk" else "RRO_$stem.apk"
  val downloadZipFileName = if (isMouse) "RRO_mouse_$stem.zip" else "RRO_$stem.zip"

  suspend fun downloadRROApk(): Boolean {
    var result = false
    val url = "https://github.com/afterroot/allusive-repo/raw/main/rros/$downloadApkFileName"
    val rroApk = File(rroApkDownloadPath(context), downloadApkFileName)

    if (rroApk.parentFile?.exists() != true) {
      rroApk.parentFile?.mkdirs()
    }

    if (rroApk.exists()) {
      appendLog("- RRO Apk already exists at: ${rroApk.path}")
      return true
    }

    appendLog("- Downloading RRO Apk from: $url")
    withContext(Dispatchers.IO) {
      val request = Request.Builder().url(url).build()
      val response = okHttpClient.newCall(request).execute()
      if (response.isSuccessful) {
        val body = response.body.byteStream()
        val inputStream = body.buffered()
        val outputStream = rroApk.outputStream()
        inputStream.copyTo(outputStream)
        withContext(Dispatchers.Main) {
          appendLog("- RRO Apk saved at: ${rroApk.path}")
          result = true
        }

        if (repoDocId.isNotBlank()) {
          firestore.pointers().document(repoDocId)
            .update(DatabaseFields.FIELD_RRO_DOWNLOADS, FieldValue.increment(1))
        }
      } else {
        withContext(Dispatchers.Main) {
          appendLog("- RRO Apk download failed")
          result = false
        }
      }
    }
    return result
  }

  suspend fun downloadRROMagiskZip(magiskModuleSaveName: String): Boolean {
    var result = false
    val url = "https://github.com/afterroot/allusive-repo/raw/main/modules/$downloadZipFileName"
    val targetFile = File(repackedMagiskModulePath(context, magiskModuleSaveName))

    if (targetFile.exists()) {
      appendLog("- Magisk module already exists at: ${targetFile.path}")
      return true
    }

    targetFile.parentFile?.mkdirs()

    appendLog("- Downloading Magisk Module ZIP from: $url")
    withContext(Dispatchers.IO) {
      runCatching {
        val request = Request.Builder().url(url).build()
        val response = okHttpClient.newCall(request).execute()
        if (response.isSuccessful) {
          response.body.byteStream().buffered().use { input ->
            targetFile.outputStream().use { output ->
              input.copyTo(output)
            }
          }
          withContext(Dispatchers.Main) {
            appendLog("- Magisk module saved at: ${targetFile.path}")
            result = true
          }

          if (repoDocId.isNotBlank()) {
            firestore.pointers().document(repoDocId)
              .update(DatabaseFields.FIELD_RRO_DOWNLOADS, FieldValue.increment(1))
          }
        }
      }.onFailure { e ->
        Timber.e(e, "downloadRROMagiskZip failed")
      }
    }
    return result
  }

  fun handleInstallModule(path: String) {
    showRROExperimentalWarning(context) { response ->
      if (!response) return@showRROExperimentalWarning
      setLoading(true)
      appendLog("- Starting Magisk module installation...")
      installModule(
        path = path,
        callback = { result ->
          Timber.d("MagiskInstall: $result")
          result.err.forEach { error ->
            appendLog("Error: $error")
          }
          if (result.isSuccess) {
            setLoading(false)
            appendLog("- Module installation succeeded")
            settings.applyMethod = Constants.INDEX_RRO_METHOD
            showRebootDialog(context)
          } else {
            appendLog("- Module installation failed")
            setLoading(false)
          }
        },
        onElementAdd = { element ->
          element?.let { appendLog(it) }
        },
      )
    }
  }

  LaunchedEffect(repoDocId, pointerFileName, pointerType) {
    setLoading(true)
    val source = if (BuildConfig.DEBUG) Source.DEFAULT else Source.CACHE
    var selectedPointer = runCatching {
      firestore.pointers().document(repoDocId).get(source).await().toObject(Pointer::class.java)
    }.getOrNull() ?: runCatching {
      firestore.pointers().document(repoDocId).get().await().toObject(Pointer::class.java)
    }.getOrNull() ?: Pointer()

    var effectiveFileName = pointerFileName
    if (effectiveFileName.isBlank() && !selectedPointer.filename.isNullOrBlank()) {
      effectiveFileName = selectedPointer.filename!!
    }

    val suffix = if (isMouse) "Mouse_Magisk.zip" else "Magisk.zip"
    val magiskModuleSaveName = "${selectedPointer.name}_RRO-2_$suffix"

    val pointerUrl = runCatching {
      storage.pointers().child(effectiveFileName).downloadUrl.await().toString()
    }.getOrNull()

    uiState = uiState.copy(
      pointerName = selectedPointer.name ?: "Pointer",
      pointerUrl = pointerUrl,
    )

    val selectedPointerModule = File(repackedMagiskModulePath(context, magiskModuleSaveName))
    if (selectedPointerModule.exists()) {
      setModuleReady(selectedPointerModule.path)
      appendLog("- Magisk module already exists at: ${selectedPointerModule.path}")
      MaterialAlertDialogBuilder(context)
        .setTitle("Magisk module exists")
        .setMessage("- Magisk module already exists at: ${selectedPointerModule.path}")
        .setPositiveButton("OK") { _, _ -> }
        .show()
      setLoading(false)
      return@LaunchedEffect
    }

    // 1. Try downloading pre-packaged flashable Magisk Module ZIP
    val zipDownloaded = downloadRROMagiskZip(magiskModuleSaveName)
    if (zipDownloaded) {
      val module = File(repackedMagiskModulePath(context, magiskModuleSaveName))
      if (module.exists()) {
        appendLog("- Magisk module ready at: ${module.path}")
        setModuleReady(module.path)
      }
      setLoading(false)
      return@LaunchedEffect
    }

    // 2. Fallback: Download raw APK and package on device
    appendLog("- Module ZIP not available, downloading APK...")
    val downloaded = downloadRROApk()
    if (!downloaded) {
      appendLog("- Error: Could not download RRO")
      setLoading(false)
      return@LaunchedEffect
    }

    val rroApk = File(rroApkDownloadPath(context), downloadApkFileName)
    appendLog("- Packaging Magisk Module...")

    val module = withContext(Dispatchers.IO) {
      buildRroMagiskModule(
        context = context,
        pointerName = selectedPointer.name ?: "Custom",
        rroApkFile = rroApk,
        outputPath = repackedMagiskModulePath(context, magiskModuleSaveName),
        pointerType = pointerType,
      )
    }

    if (module.exists()) {
      appendLog("- Magisk module saved at: ${module.path}")
      setModuleReady(module.path)
    }
    setLoading(false)
  }

  MagiskRROScreen(
    state = uiState,
    onOpenMagiskClick = {
      val (intent, _) = getLaunchIntentForRootManager(context)
      if (intent != null) {
        context.startActivity(intent)
      } else {
        Toast.makeText(
          context,
          "No supported Root Manager (Magisk, KernelSU, APatch) found",
          Toast.LENGTH_SHORT,
        ).show()
      }
    },
    onInstallModuleClick = {
      uiState.modulePath?.let { path ->
        handleInstallModule(path)
      }
    },
    modifier = modifier,
  )
}
