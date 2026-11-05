/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */
package com.afterroot.allusive2.ui.fragment

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.appcompat.widget.AppCompatImageView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.MenuProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.findNavController
import androidx.navigation.fragment.findNavController
import androidx.navigation.ui.onNavDestinationSelected
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.afterroot.allusive2.BuildConfig
import com.afterroot.allusive2.Constants
import com.afterroot.allusive2.R
import com.afterroot.allusive2.Reason
import com.afterroot.allusive2.Settings
import com.afterroot.allusive2.data.mapper.toPointer
import com.afterroot.allusive2.data.mapper.toRoomPointer
import com.afterroot.allusive2.data.model.UserData
import com.afterroot.allusive2.data.pointers
import com.afterroot.allusive2.data.reports
import com.afterroot.allusive2.data.requests
import com.afterroot.allusive2.database.DatabaseFields
import com.afterroot.allusive2.database.MyDatabase
import com.afterroot.allusive2.getMinPointerSize
import com.afterroot.allusive2.getPointerSaveDir
import com.afterroot.allusive2.home.HomeActions
import com.afterroot.allusive2.model.Pointer
import com.afterroot.allusive2.model.PointerReport
import com.afterroot.allusive2.model.PointerRequest
import com.afterroot.allusive2.repository.UserDataRepository
import com.afterroot.allusive2.ui.OnboardingActivity
import com.afterroot.allusive2.ui.RepoNavigator
import com.afterroot.allusive2.viewmodel.MainSharedViewModel
import com.afterroot.allusive2.viewmodel.NetworkViewModel
import com.afterroot.data.utils.FirebaseUtils
import com.afterroot.ui.common.compose.theme.Theme
import com.afterroot.utils.extensions.getDrawableExt
import com.afterroot.utils.extensions.getTintedDrawable
import com.afterroot.utils.extensions.showStaticProgressDialog
import com.afterroot.utils.getMaterialColor
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.bumptech.glide.request.transition.DrawableCrossFadeFactory
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.storage.FirebaseStorage
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import java.text.SimpleDateFormat
import javax.inject.Inject
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.jetbrains.anko.toast
import timber.log.Timber
import com.afterroot.allusive2.repo.R as RepoR
import com.afterroot.allusive2.resources.R as CommonR

@AndroidEntryPoint
class PointersRepoFragment : Fragment() {

  @Inject lateinit var firebaseUtils: FirebaseUtils

  @Inject lateinit var firestore: FirebaseFirestore

  @Inject lateinit var myDatabase: MyDatabase

  @Inject lateinit var settings: Settings

  @Inject lateinit var storage: FirebaseStorage

  @Inject lateinit var userDataRepository: UserDataRepository

  private var fabApply: ExtendedFloatingActionButton? = null
  private lateinit var targetPath: String
  private val networkViewModel: NetworkViewModel by activityViewModels()
  private val sharedViewModel: MainSharedViewModel by activityViewModels()

  private var isNetworkAvailableState by mutableStateOf(true)

  override fun onCreateView(
    inflater: LayoutInflater,
    container: ViewGroup?,
    savedInstanceState: Bundle?,
  ): View {
    fabApply = requireActivity().findViewById(R.id.fab_apply)
    return ComposeView(requireContext()).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
      setContent {
        val userData by userDataRepository.userData.collectAsStateWithLifecycle(UserData())
        Theme(
          darkThemeConfig = userData.darkThemeConfig,
          dynamicColor = userData.useDynamicColor,
        ) {
          PointersRepoScreen()
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    networkViewModel.monitor(
      this,
      onConnect = {
        isNetworkAvailableState = true
        updateFab(true)
      },
      onDisconnect = {
        isNetworkAvailableState = false
        updateFab(false)
      },
    )
  }

  override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    super.onViewCreated(view, savedInstanceState)
    targetPath = requireContext().getPointerSaveDir()

    requireActivity().addMenuProvider(
      object : MenuProvider {
        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
          menuInflater.inflate(RepoR.menu.menu_repo, menu)
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean = when (menuItem.itemId) {
          android.R.id.home -> false

          RepoR.id.repo_request_status -> {
            findNavController().navigate(R.id.repo_to_rro_request)
            true
          }

          else -> menuItem.onNavDestinationSelected(findNavController())
        }
      },
      viewLifecycleOwner,
    )
  }

  private fun updateFab(isAvailable: Boolean) {
    if (fabApply == null) {
      fabApply = requireActivity().findViewById(R.id.fab_apply)
    }
    fabApply?.let { fab ->
      if (!isAvailable) {
        fab.hide()
      } else {
        fab.apply {
          show()
          setOnClickListener {
            if (firebaseUtils.isUserSignedIn) {
              requireActivity().findNavController(
                R.id.fragment_repo_nav,
              ).navigate(R.id.repo_to_new_pointer)
            } else {
              showSignInRequiredDialog(getString(CommonR.string.dialog_msg_sign_in_to_upload))
            }
          }
          icon = requireContext().getDrawableExt(CommonR.drawable.ic_add)
        }
      }
    }
  }

  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  private fun PointersRepoScreen() {
    val pointers = sharedViewModel.pointers.collectAsLazyPagingItems()
    var selectedOrderBy by remember { mutableStateOf(settings.orderBy) }
    var filterRRO by remember { mutableStateOf(settings.filterRRO) }

    var activePointerInfo by remember { mutableStateOf<Pointer?>(null) }
    var activePointerOptions by remember { mutableStateOf<Pointer?>(null) }
    var pointerToEdit by remember { mutableStateOf<Pointer?>(null) }
    var pointerToDelete by remember { mutableStateOf<Pointer?>(null) }
    var pointerToReport by remember { mutableStateOf<Pointer?>(null) }
    var pointerForRroTypeSelection by remember { mutableStateOf<Pointer?>(null) }
    var signInRequiredMessage by remember { mutableStateOf<String?>(null) }

    if (!isNetworkAvailableState) {
      NoNetworkLayout(onRetry = { onResume() })
    } else {
      Column(modifier = Modifier.fillMaxSize()) {
        FilterSortChipsRow(
          selectedOrderBy = selectedOrderBy,
          filterRRO = filterRRO,
          onOrderByChanged = { newOrder ->
            selectedOrderBy = newOrder
            settings.orderBy = newOrder
            pointers.refresh()
          },
          onFilterRROChanged = { newFilter ->
            filterRRO = newFilter
            settings.filterRRO = newFilter
            pointers.refresh()
          },
        )

        PullToRefreshBox(
          isRefreshing = pointers.loadState.refresh is LoadState.Loading,
          onRefresh = { pointers.refresh() },
          modifier = Modifier.fillMaxSize(),
        ) {
          PointersList(
            pointers = pointers,
            onPointerClick = { activePointerInfo = it },
            onPointerLongClick = { activePointerOptions = it },
          )
        }
      }
    }

    activePointerInfo?.let { pointer ->
      PointerInfoBottomSheet(
        pointer = pointer,
        onDismiss = { activePointerInfo = null },
        onDownload = {
          downloadPointer(it)
          activePointerInfo = null
        },
        onInstallRro = { selectedPointer ->
          showInterstitialAd {
            if (BuildConfig.DISTRIBUTION == "play") {
              RepoNavigator.installRro(
                fragment = this@PointersRepoFragment,
                docId = selectedPointer.docId.toString(),
                fileName = selectedPointer.filename.toString(),
              )
              activePointerInfo = null
            } else {
              activePointerInfo = null
              pointerForRroTypeSelection = selectedPointer
            }
          }
        },
        onRequestRro = { selectedPointer ->
          if (!firebaseUtils.isUserSignedIn) {
            signInRequiredMessage = getString(CommonR.string.dialog_msg_sign_in_to_request_rro)
            return@PointerInfoBottomSheet
          }
          showInterstitialAd {
            lifecycleScope.launch {
              firestore.pointers().document(selectedPointer.docId.toString())
                .update(DatabaseFields.FIELD_RRO_REQUESTED, true)
                .await()
              val request = PointerRequest(
                selectedPointer.filename,
                firebaseUtils.uid,
                documentId = selectedPointer.docId,
              )
              firestore.requests().document(selectedPointer.docId.toString()).set(request)
                .addOnSuccessListener {
                  requireContext().toast("RRO Requested")
                  activePointerInfo = null
                }.addOnFailureListener {
                  Timber.d("onRequestRro: ${it.message}")
                  it.printStackTrace()
                }
            }
          }
        },
        onSignInRequired = { message ->
          signInRequiredMessage = message
        },
      )
    }

    activePointerOptions?.let { pointer ->
      PointerOptionsBottomSheet(
        pointer = pointer,
        currentUid = firebaseUtils.uid,
        onDismiss = { activePointerOptions = null },
        onEdit = {
          activePointerOptions = null
          pointerToEdit = pointer
        },
        onDelete = {
          activePointerOptions = null
          pointerToDelete = pointer
        },
        onReport = {
          activePointerOptions = null
          pointerToReport = pointer
        },
      )
    }

    pointerToEdit?.let { pointer ->
      EditPointerDialog(
        pointer = pointer,
        onDismiss = { pointerToEdit = null },
        onSave = { updatedTitle, updatedDesc ->
          pointerToEdit = null
          if (pointer.name != updatedTitle || pointer.description != updatedDesc) {
            lifecycleScope.launch {
              val snapshot = firestore.pointers().whereEqualTo(
                DatabaseFields.FIELD_FILENAME,
                pointer.filename,
              ).get(Source.CACHE).await()
              val docId = snapshot.documents.firstOrNull()?.id ?: pointer.docId
              if (docId != null) {
                val updates = mapOf(
                  Pair(DatabaseFields.FIELD_NAME, updatedTitle),
                  Pair(DatabaseFields.FIELD_DESC, updatedDesc),
                )
                firestore.pointers().document(docId).update(updates).addOnCompleteListener {
                  pointers.refresh()
                }
              }
            }
          }
        },
      )
    }

    pointerToDelete?.let { pointer ->
      DeleteConfirmDialog(
        pointer = pointer,
        onDismiss = { pointerToDelete = null },
        onConfirmDelete = {
          pointerToDelete = null
          lifecycleScope.launch {
            pointer.docId?.let { docId ->
              firestore.pointers().document(docId).delete().await()
              try {
                firestore.requests().document(docId).delete().await()
              } catch (e: Exception) {
                Timber.e(e, "Error deleting pointer request")
              }
              pointer.filename?.let { filename ->
                storage.pointers().child(filename).delete()
              }
              requireContext().toast(CommonR.string.msg_delete_success)
              pointers.refresh()
            }
          }
        },
      )
    }

    pointerToReport?.let { pointer ->
      ReportPointerBottomSheet(
        pointer = pointer,
        onDismiss = { pointerToReport = null },
        onReasonSelected = { reasonCode ->
          pointerToReport = null
          lifecycleScope.launch {
            val report = PointerReport(
              pointerId = pointer.docId,
              reporterUid = firebaseUtils.uid,
              reason = reasonCode,
            )
            firestore.reports().add(report).addOnSuccessListener {
              pointer.docId?.let { docId ->
                firestore.pointers().document(docId)
                  .update(DatabaseFields.FIELD_REPORT_COUNT, FieldValue.increment(1))
              }
              requireContext().toast(CommonR.string.msg_report_success)
            }.addOnFailureListener {
              requireContext().toast(CommonR.string.msg_error)
            }
          }
        },
      )
    }

    pointerForRroTypeSelection?.let { pointer ->
      PointerTypeDialog(
        onDismiss = { pointerForRroTypeSelection = null },
        onTypeSelected = { selectedType ->
          pointerForRroTypeSelection = null
          RepoNavigator.installRro(
            fragment = this@PointersRepoFragment,
            docId = pointer.docId.toString(),
            fileName = pointer.filename.toString(),
            pointerType = selectedType,
          )
        },
      )
    }

    signInRequiredMessage?.let { message ->
      SignInRequiredDialog(
        message = message,
        onDismiss = { signInRequiredMessage = null },
        onSignIn = {
          signInRequiredMessage = null
          startActivity(
            Intent(requireContext(), OnboardingActivity::class.java).apply {
              putExtra(OnboardingActivity.EXTRA_SIGN_IN, true)
            },
          )
        },
      )
    }
  }

  @Composable
  private fun NoNetworkLayout(onRetry: () -> Unit) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(16.dp),
      ) {
        Text(
          text = stringResource(CommonR.string.dialog_title_no_network),
          style = MaterialTheme.typography.titleLarge,
          textAlign = TextAlign.Center,
        )
        Button(onClick = onRetry) {
          Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(text = stringResource(CommonR.string.text_action_retry))
        }
      }
    }
  }

  @Composable
  private fun FilterSortChipsRow(
    selectedOrderBy: String,
    filterRRO: Boolean,
    onOrderByChanged: (String) -> Unit,
    onFilterRROChanged: (Boolean) -> Unit,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilterChip(
        selected = selectedOrderBy == DatabaseFields.FIELD_TIME,
        onClick = { onOrderByChanged(DatabaseFields.FIELD_TIME) },
        label = { Text(text = stringResource(CommonR.string.text_chip_sort_by_date)) },
        leadingIcon = if (selectedOrderBy == DatabaseFields.FIELD_TIME) {
          { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
        } else {
          null
        },
      )

      FilterChip(
        selected = selectedOrderBy == DatabaseFields.FIELD_DOWNLOADS,
        onClick = { onOrderByChanged(DatabaseFields.FIELD_DOWNLOADS) },
        label = { Text(text = stringResource(CommonR.string.text_chip_sort_by_downloads)) },
        leadingIcon = if (selectedOrderBy == DatabaseFields.FIELD_DOWNLOADS) {
          { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
        } else {
          null
        },
      )

      VerticalDivider(
        modifier = Modifier
          .height(24.dp)
          .padding(horizontal = 4.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
      )

      FilterChip(
        selected = filterRRO,
        onClick = { onFilterRROChanged(!filterRRO) },
        label = { Text(text = stringResource(CommonR.string.text_chip_rro)) },
        leadingIcon = {
          Icon(
            if (filterRRO) Icons.Outlined.Check else Icons.Outlined.FilterList,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        },
      )
    }
  }

  @Composable
  private fun PointersList(
    pointers: LazyPagingItems<Pointer>,
    onPointerClick: (Pointer) -> Unit,
    onPointerLongClick: (Pointer) -> Unit,
  ) {
    val context = LocalContext.current
    val minPointerSizeDp = with(LocalDensity.current) { context.getMinPointerSize().toDp() }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp, start = 16.dp, end = 16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(
        count = pointers.itemCount,
        key = pointers.itemKey { it.docId ?: it.filename.orEmpty() },
      ) { index ->
        val pointer = pointers[index]
        if (pointer != null) {
          PointerListItem(
            pointer = pointer,
            storage = storage,
            thumbnailSize = minPointerSizeDp,
            onClick = { onPointerClick(pointer) },
            onLongClick = { onPointerLongClick(pointer) },
          )
        }
      }

      if (pointers.loadState.append is LoadState.Loading) {
        item {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
          }
        }
      }
    }
  }

  @OptIn(ExperimentalFoundationApi::class)
  @Composable
  private fun PointerListItem(
    pointer: Pointer,
    storage: FirebaseStorage,
    thumbnailSize: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
  ) {
    val context = LocalContext.current
    val uploaderName = pointer.uploadedBy?.values?.firstOrNull()

    OutlinedCard(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .combinedClickable(
          onClick = onClick,
          onLongClick = onLongClick,
        ),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        PointerThumbnail(
          storage = storage,
          pointer = pointer,
          size = thumbnailSize,
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = pointer.name.orEmpty(),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (!uploaderName.isNullOrEmpty()) {
            Text(
              text = String.format(
                context.getString(CommonR.string.str_format_uploaded_by),
                uploaderName,
              ),
              style = MaterialTheme.typography.bodySmall,
              fontStyle = FontStyle.Italic,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (pointer.hasRRO) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = pointer.rroDownloads.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Icon(
                painter = painterResource(CommonR.drawable.ic_layers),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = pointer.downloads.toString(),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
              painter = painterResource(CommonR.drawable.ic_download),
              contentDescription = null,
              modifier = Modifier.size(16.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }

  @Composable
  private fun PointerThumbnail(
    storage: FirebaseStorage,
    pointer: Pointer,
    size: Dp,
    modifier: Modifier = Modifier,
  ) {
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    AndroidView(
      modifier = modifier
        .size(size)
        .clip(RoundedCornerShape(8.dp)),
      factory = { ctx ->
        AppCompatImageView(ctx).apply {
          scaleType = ImageView.ScaleType.FIT_CENTER
        }
      },
      update = { imageView ->
        if (pointer.reasonCode == Reason.OK && !pointer.filename.isNullOrEmpty()) {
          imageView.background = imageView.context.getDrawableExt(CommonR.drawable.transparent_grid)
          val storageReference = storage.reference.child(
            "${DatabaseFields.COLLECTION_POINTERS}/${pointer.filename}",
          )
          val factory = DrawableCrossFadeFactory.Builder().setCrossFadeEnabled(true).build()
          Glide.with(imageView.context)
            .load(storageReference)
            .override(sizePx, sizePx)
            .transition(DrawableTransitionOptions.withCrossFade(factory))
            .into(imageView)
        } else {
          imageView.background = null
          imageView.setImageDrawable(
            imageView.context.getTintedDrawable(
              CommonR.drawable.ic_removed,
              imageView.context.getMaterialColor(androidx.appcompat.R.attr.colorError),
            ),
          )
        }
      },
    )
  }

  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  private fun PointerInfoBottomSheet(
    pointer: Pointer,
    onDismiss: () -> Unit,
    onDownload: (Pointer) -> Unit,
    onInstallRro: (Pointer) -> Unit,
    onRequestRro: (Pointer) -> Unit,
    onSignInRequired: (String) -> Unit,
  ) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isInstalled by remember(pointer.filename) { mutableStateOf(false) }
    var isRroRequested by remember(pointer.docId) { mutableStateOf(pointer.rroRequested) }

    LaunchedEffect(pointer.filename) {
      if (!pointer.filename.isNullOrEmpty()) {
        isInstalled = myDatabase.pointerDao().exists(pointer.filename!!).isNotEmpty()
      }
    }

    LaunchedEffect(pointer.docId) {
      pointer.docId?.let { docId ->
        firestore.pointers().document(docId).get(Source.CACHE)
          .addOnSuccessListener { localDoc ->
            isRroRequested = localDoc.toPointer()?.rroRequested ?: pointer.rroRequested
          }.addOnFailureListener {
            firestore.pointers().document(docId).get()
              .addOnSuccessListener { serverDoc ->
                isRroRequested = serverDoc.toPointer()?.rroRequested ?: pointer.rroRequested
              }
          }
      }
    }

    ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState = sheetState,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp)
          .padding(bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        PointerThumbnail(
          storage = storage,
          pointer = pointer,
          size = 128.dp,
        )

        Text(
          text = pointer.name.orEmpty(),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
        )

        pointer.uploadedBy?.values?.firstOrNull()?.let { uploader ->
          Text(
            text = String.format(
              context.getString(CommonR.string.str_format_uploaded_by),
              uploader,
            ),
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        val downloads = context.resources.getQuantityString(
          CommonR.plurals.str_format_download_count,
          pointer.downloads,
          pointer.downloads,
        )
        val date = SimpleDateFormat.getDateInstance().format(pointer.time)
        Text(
          text = String.format(
            context.getString(CommonR.string.format_text_downloads_and_date),
            downloads,
            date,
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            modifier = Modifier.weight(1f),
            enabled = !isInstalled && pointer.reasonCode == Reason.OK,
            onClick = { onDownload(pointer) },
          ) {
            Text(
              text = if (isInstalled) {
                stringResource(CommonR.string.text_installed)
              } else {
                stringResource(CommonR.string.text_download)
              },
            )
          }

          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (pointer.hasRRO) {
              Button(
                modifier = Modifier.weight(1f),
                onClick = { onInstallRro(pointer) },
              ) {
                Text(
                  text = if (BuildConfig.DISTRIBUTION == "play") {
                    stringResource(CommonR.string.text_get_rro_web)
                  } else {
                    stringResource(CommonR.string.text_install_rro)
                  },
                )
              }
            } else {
              Button(
                modifier = Modifier.weight(1f),
                enabled = !isRroRequested,
                onClick = { onRequestRro(pointer) },
              ) {
                Text(text = stringResource(CommonR.string.text_request_rro))
              }
            }
          }
        }

        if (!pointer.description.isNullOrEmpty()) {
          HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
          Text(
            text = pointer.description.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Start,
          )
        }

        pointer.docId?.let { docId ->
          Text(
            text = stringResource(
              CommonR.string.format_text_info_pointer_id,
              docId,
              pointer.filename?.substringBeforeLast(".").orEmpty(),
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 8.dp),
            textAlign = TextAlign.Start,
          )
        }
      }
    }
  }

  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  private fun PointerOptionsBottomSheet(
    pointer: Pointer,
    currentUid: String,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
  ) {
    val sheetState = rememberModalBottomSheetState()
    val isOwner = pointer.uploadedBy?.containsKey(currentUid) == true

    ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState = sheetState,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 32.dp),
      ) {
        if (isOwner && pointer.reasonCode == Reason.OK) {
          ListItem(
            headlineContent = { Text(text = stringResource(CommonR.string.text_edit)) },
            leadingContent = { Icon(Icons.Outlined.Edit, contentDescription = null) },
            modifier = Modifier.combinedClickable(onClick = onEdit),
          )
          ListItem(
            headlineContent = { Text(text = stringResource(CommonR.string.text_delete)) },
            leadingContent = { Icon(Icons.Outlined.Delete, contentDescription = null) },
            modifier = Modifier.combinedClickable(onClick = onDelete),
          )
        }
        if (!isOwner) {
          ListItem(
            headlineContent = { Text(text = stringResource(CommonR.string.text_report_pointer)) },
            leadingContent = { Icon(Icons.Outlined.Flag, contentDescription = null) },
            modifier = Modifier.combinedClickable(onClick = onReport),
          )
        }
      }
    }
  }

  @Composable
  private fun EditPointerDialog(
    pointer: Pointer,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
  ) {
    var title by remember { mutableStateOf(pointer.name.orEmpty()) }
    var desc by remember { mutableStateOf(pointer.description.orEmpty()) }

    AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(text = "Edit Pointer Info") },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(stringResource(CommonR.string.hint_pointer_title)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
          )
          OutlinedTextField(
            value = desc,
            onValueChange = { desc = it },
            label = { Text(stringResource(CommonR.string.hint_pointer_description)) },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 4,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = { onSave(title, desc) },
        ) {
          Text(text = stringResource(CommonR.string.text_action_save))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismiss) {
          Text(text = stringResource(android.R.string.cancel))
        }
      },
    )
  }

  @Composable
  private fun DeleteConfirmDialog(
    pointer: Pointer,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit,
  ) {
    AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(text = stringResource(CommonR.string.text_delete)) },
      text = { Text(text = stringResource(CommonR.string.dialog_delete_confirm)) },
      confirmButton = {
        Button(
          onClick = onConfirmDelete,
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
          Text(text = stringResource(CommonR.string.text_delete))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismiss) {
          Text(text = stringResource(android.R.string.cancel))
        }
      },
    )
  }

  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  private fun ReportPointerBottomSheet(
    pointer: Pointer,
    onDismiss: () -> Unit,
    onReasonSelected: (Int) -> Unit,
  ) {
    val sheetState = rememberModalBottomSheetState()
    val reasons = listOf(
      Pair(stringResource(CommonR.string.report_reason_duplicate), Reason.DUPLICATE),
      Pair(stringResource(CommonR.string.report_reason_explicit), Reason.EXPLICIT),
      Pair(stringResource(CommonR.string.report_reason_not_a_pointer), Reason.NOT_A_POINTER),
      Pair(stringResource(CommonR.string.report_reason_spam), Reason.SPAM),
      Pair(stringResource(CommonR.string.report_reason_other), Reason.OTHER),
    )

    ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState = sheetState,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 32.dp),
      ) {
        Text(
          text = stringResource(CommonR.string.dialog_title_report_pointer),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
        reasons.forEach { (label, reasonCode) ->
          ListItem(
            headlineContent = { Text(text = label) },
            modifier = Modifier.combinedClickable(onClick = { onReasonSelected(reasonCode) }),
          )
        }
      }
    }
  }

  @Composable
  private fun PointerTypeDialog(onDismiss: () -> Unit, onTypeSelected: (Int) -> Unit) {
    AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(text = stringResource(CommonR.string.title_select_pointer_type)) },
      text = {
        Column(modifier = Modifier.fillMaxWidth()) {
          ListItem(
            headlineContent = { Text(text = stringResource(CommonR.string.pointer_type_touch)) },
            modifier = Modifier.combinedClickable(onClick = {
              onTypeSelected(Constants.POINTER_TOUCH)
            }),
          )
          ListItem(
            headlineContent = { Text(text = stringResource(CommonR.string.pointer_type_mouse)) },
            modifier = Modifier.combinedClickable(onClick = {
              onTypeSelected(Constants.POINTER_MOUSE)
            }),
          )
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = onDismiss) {
          Text(text = stringResource(android.R.string.cancel))
        }
      },
    )
  }

  @Composable
  private fun SignInRequiredDialog(message: String, onDismiss: () -> Unit, onSignIn: () -> Unit) {
    AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(text = stringResource(CommonR.string.dialog_title_sign_in_required)) },
      text = { Text(text = message) },
      confirmButton = {
        Button(onClick = onSignIn) {
          Text(text = stringResource(CommonR.string.text_login))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismiss) {
          Text(text = stringResource(android.R.string.cancel))
        }
      },
    )
  }

  private fun downloadPointer(pointer: Pointer) {
    val dialog = requireContext().showStaticProgressDialog(
      getString(CommonR.string.text_progress_downloading),
    )
    val ref = storage.pointers().child(pointer.filename!!)
    ref.getFile(File("$targetPath${pointer.filename}"))
      .addOnSuccessListener {
        sharedViewModel.displayMsg(getString(CommonR.string.msg_pointer_downloaded))
        lifecycleScope.launch {
          if (!BuildConfig.DEBUG) {
            pointer.docId?.let { it1 ->
              firestore.pointers().document(it1)
                .update(DatabaseFields.FIELD_DOWNLOADS, FieldValue.increment(1))
            }
          }
          myDatabase.pointerDao().add(pointer.toRoomPointer())
        }
        dialog.dismiss()
      }.addOnFailureListener {
        sharedViewModel.displayMsg(getString(CommonR.string.msg_error))
        dialog.dismiss()
      }
  }

  private fun showSignInRequiredDialog(message: String) {
    signInRequiredMessage = message
  }

  private var signInRequiredMessage by mutableStateOf<String?>(null)

  private val coroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
    Timber.e(throwable, "CoroutineException: ${throwable.message}")
  }

  private fun showInterstitialAd(onAdDismiss: () -> Unit = {}) {
    sharedViewModel.showInterstitialAd()
    lifecycleScope.launch(coroutineExceptionHandler) {
      sharedViewModel.actions.collectLatest { action ->
        if (action is HomeActions.OnIntAdDismiss) {
          onAdDismiss()
        }
        coroutineContext.job.cancel()
      }
    }
  }
}
