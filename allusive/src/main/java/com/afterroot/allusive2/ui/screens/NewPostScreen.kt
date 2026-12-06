/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */

package com.afterroot.allusive2.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.scale
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.afterroot.allusive2.BuildConfig
import com.afterroot.allusive2.Reason
import com.afterroot.allusive2.database.DatabaseFields
import com.afterroot.allusive2.model.Pointer
import com.afterroot.allusive2.PointerStatus
import com.afterroot.allusive2.resources.R as CommonR
import com.afterroot.allusive2.utils.ImageHashUtils
import com.afterroot.allusive2.utils.ModerationUtils
import com.afterroot.allusive2.viewmodel.MainSharedViewModel
import com.afterroot.data.utils.FirebaseUtils
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.storage.FirebaseStorage
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import timber.log.Timber

private const val POINTER_SIZE = 128

@Composable
fun NewPostScreen(
  firebaseUtils: FirebaseUtils,
  firestore: FirebaseFirestore,
  storage: FirebaseStorage,
  remoteConfig: FirebaseRemoteConfig,
  sharedViewModel: MainSharedViewModel,
  onNavigateUp: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  var name by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var imageUri by remember { mutableStateOf<Uri?>(null) }
  var nameError by remember { mutableStateOf<String?>(null) }
  var descError by remember { mutableStateOf<String?>(null) }

  var isUploading by remember { mutableStateOf(false) }
  var uploadProgressText by remember { mutableStateOf("") }

  val adUnitId = remember {
    if (BuildConfig.DEBUG) {
      context.getString(CommonR.string.ad_banner_new_pointer)
    } else {
      remoteConfig.getString("ad_banner_new_pointer")
    }
  }

  fun isPngFormat(uri: Uri): Boolean {
    val mimeType = context.contentResolver.getType(uri)
    if (mimeType == "image/png") return true
    return try {
      val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { inputStream ->
        BitmapFactory.decodeStream(inputStream, null, options)
      }
      options.outMimeType == "image/png"
    } catch (e: Exception) {
      false
    }
  }

  fun hasAlphaChannel(bitmap: Bitmap): Boolean {
    if (!bitmap.hasAlpha()) return false
    val width = bitmap.width
    val height = bitmap.height
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    for (pixel in pixels) {
      val alpha = (pixel ushr 24) and 0xFF
      if (alpha < 255) return true
    }
    return false
  }

  val launcher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent(),
  ) { uri: Uri? ->
    if (uri != null) {
      if (!isPngFormat(uri)) {
        sharedViewModel.displayMsg(context.getString(CommonR.string.msg_only_png_supported))
        return@rememberLauncherForActivityResult
      }
      val bitmap = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it)
      }
      if (bitmap == null || !hasAlphaChannel(bitmap)) {
        sharedViewModel.displayMsg(context.getString(CommonR.string.msg_pointer_no_alpha_error))
        return@rememberLauncherForActivityResult
      }
      imageUri = uri
    }
  }

  fun saveTmpPointer(uri: Uri): Pair<File, String?> {
    val originalBitmap = context.contentResolver.openInputStream(uri)?.use { inputStream ->
      BitmapFactory.decodeStream(inputStream)
    } ?: throw IOException("Failed to decode bitmap from URI")

    val resizedBitmap = if (originalBitmap.width != POINTER_SIZE || originalBitmap.height != POINTER_SIZE) {
      originalBitmap.scale(POINTER_SIZE, POINTER_SIZE)
    } else {
      originalBitmap
    }

    val dHash = ImageHashUtils.calculateDHash(resizedBitmap)
    val file = File.createTempFile("pointer", ".png", context.cacheDir)
    FileOutputStream(file).use { out ->
      resizedBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
      out.flush()
    }
    return file to dHash
  }

  fun verifyData(): Boolean {
    var isOK = true
    val trimmedName = name.trim()
    val trimmedDesc = description.trim()

    if (trimmedName.isEmpty()) {
      nameError = String.format(
        context.getString(CommonR.string.format_text_empty_error),
        context.getString(CommonR.string.input_hint_name),
      )
      isOK = false
    } else {
      nameError = null
    }

    if (trimmedDesc.length > 124) {
      descError = "Maximum Characters"
      isOK = false
    } else {
      descError = null
    }

    if (ModerationUtils.containsExplicitContent(trimmedName, trimmedDesc)) {
      sharedViewModel.displayMsg(context.getString(CommonR.string.msg_explicit_content_error))
      isOK = false
    }

    val uri = imageUri
    if (uri == null) {
      sharedViewModel.displayMsg(context.getString(CommonR.string.msg_pointer_not_imported))
      isOK = false
    } else if (!isPngFormat(uri)) {
      sharedViewModel.displayMsg(context.getString(CommonR.string.msg_only_png_supported))
      isOK = false
    }

    return isOK
  }

  fun upload() {
    val uri = imageUri ?: return
    isUploading = true
    uploadProgressText = context.getString(CommonR.string.text_progress_init)

    coroutineScope.launch {
      try {
        val (file, dHash) = withContext(Dispatchers.IO) { saveTmpPointer(uri) }
        val sha256 = withContext(Dispatchers.IO) { ImageHashUtils.calculateSHA256(file) }

        // 1. Check user posting permissions
        val userDoc = firestore.collection(DatabaseFields.COLLECTION_USERS)
          .document(firebaseUtils.uid)
          .get()
          .await()
        val properties = userDoc.get(DatabaseFields.FIELD_USER_PROPERTIES) as? Map<*, *>
        val canPost = properties?.get("canPost") as? Boolean ?: true
        if (!canPost) {
          isUploading = false
          sharedViewModel.displayMsg(context.getString(CommonR.string.msg_posting_revoked))
          return@launch
        }

        // 2. Check for duplicate SHA-256
        val duplicateSnapshot = firestore.collection(DatabaseFields.COLLECTION_POINTERS)
          .whereEqualTo(DatabaseFields.FIELD_SHA256, sha256)
          .limit(1)
          .get()
          .await()
        if (!duplicateSnapshot.isEmpty) {
          isUploading = false
          sharedViewModel.displayMsg(context.getString(CommonR.string.msg_duplicate_pointer_error))
          return@launch
        }

        // 3. Upload to Firebase Storage
        val storageRef = storage.reference
        val fileUri = Uri.fromFile(file)
        val fileRef = storageRef.child("${DatabaseFields.COLLECTION_POINTERS}/${fileUri.lastPathSegment!!}")
        val uploadTask = fileRef.putFile(fileUri)

        uploadTask.addOnProgressListener {
          val progress = "${(100 * it.bytesTransferred) / it.totalByteCount}%"
          uploadProgressText = "${context.getString(CommonR.string.text_progress_uploading)}..$progress"
        }.addOnCompleteListener { task ->
          val map = hashMapOf<String, String>()
          map[firebaseUtils.uid] = firebaseUtils.firebaseUser?.displayName.toString()
          if (task.isSuccessful) {
            uploadProgressText = context.getString(CommonR.string.text_progress_finishing_up)
            val pointer = Pointer(
              name = name.trim(),
              filename = fileUri.lastPathSegment!!,
              description = description.trim(),
              uploadedBy = map,
              time = Timestamp.now().toDate(),
              status = PointerStatus.APPROVED,
              reasonCode = Reason.OK,
              sha256 = sha256,
              dHash = dHash,
            )
            firestore.collection(DatabaseFields.COLLECTION_POINTERS)
              .add(pointer)
              .addOnSuccessListener {
                isUploading = false
                sharedViewModel.displayMsg(context.getString(CommonR.string.msg_pointer_upload_success))
                onNavigateUp()
              }
              .addOnFailureListener {
                isUploading = false
                sharedViewModel.displayMsg(context.getString(CommonR.string.msg_error))
              }
          }
        }.addOnFailureListener {
          isUploading = false
          sharedViewModel.displayMsg(context.getString(CommonR.string.msg_error))
        }
      } catch (e: Exception) {
        Timber.e(e, "Upload failed")
        isUploading = false
        sharedViewModel.displayMsg(context.getString(CommonR.string.msg_error))
      }
    }
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = {
          if (verifyData()) {
            upload()
          }
        },
        icon = { Icon(Icons.Default.Upload, contentDescription = null) },
        text = { Text(stringResource(CommonR.string.text_action_upload)) },
      )
    },
    modifier = modifier.fillMaxSize(),
  ) { scaffoldPadding ->
    NewPointerPostScreen(
      name = name,
      description = description,
      imageUri = imageUri,
      nameError = nameError,
      descError = descError,
      adUnitId = adUnitId,
      onNameChange = {
        name = it
        if (nameError != null && it.isNotBlank()) {
          nameError = null
        }
      },
      onDescChange = {
        description = it
        if (descError != null && it.length <= 124) {
          descError = null
        }
      },
      onBrowseClick = {
        launcher.launch("image/png")
      },
      modifier = Modifier.padding(scaffoldPadding),
    )

    if (isUploading) {
      AlertDialog(
        onDismissRequest = {},
        title = { Text("Uploading Pointer") },
        text = {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            CircularProgressIndicator()
            Text(uploadProgressText)
          }
        },
        confirmButton = {},
      )
    }
  }
}

@Composable
fun NewPointerPostScreen(
  name: String,
  description: String,
  imageUri: Uri?,
  nameError: String?,
  descError: String?,
  adUnitId: String,
  onNameChange: (String) -> Unit,
  onDescChange: (String) -> Unit,
  onBrowseClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 80.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    if (adUnitId.isNotEmpty()) {
      Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
      ) {
        AndroidView(
          factory = { context ->
            AdView(context).apply {
              setAdSize(AdSize.BANNER)
              this.adUnitId = adUnitId
              loadAd(AdRequest.Builder().build())
            }
          },
        )
      }
    }

    Card(
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = stringResource(CommonR.string.text_browse_pointer_image),
          style = MaterialTheme.typography.titleMedium,
          textAlign = TextAlign.Center,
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

          if (imageUri != null) {
            val context = LocalContext.current
            val painter = rememberAsyncImagePainter(
              model = ImageRequest.Builder(context)
                .data(imageUri)
                .crossfade(true)
                .build(),
            )
            Image(
              painter = painter,
              contentDescription = null,
              modifier = Modifier.size(64.dp),
            )
          }
        }

        Button(
          onClick = onBrowseClick,
        ) {
          Text(text = stringResource(CommonR.string.text_action_browse))
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            painter = painterResource(CommonR.drawable.ic_info_round),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(24.dp),
          )
          Text(
            text = stringResource(CommonR.string.text_pointer_upload_notes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    OutlinedTextField(
      value = name,
      onValueChange = onNameChange,
      label = { Text(stringResource(CommonR.string.input_hint_name)) },
      supportingText = {
        Text(
          text = nameError ?: stringResource(CommonR.string.helper_text_name),
        )
      },
      isError = nameError != null,
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )

    OutlinedTextField(
      value = description,
      onValueChange = onDescChange,
      label = { Text(stringResource(CommonR.string.input_hint_desc)) },
      supportingText = {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = descError ?: stringResource(CommonR.string.helper_text_desc),
            modifier = Modifier.weight(1f, fill = false),
          )
          Text(
            text = "${description.length} / 124",
          )
        }
      },
      isError = descError != null,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}
