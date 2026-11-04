/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */
package com.afterroot.allusive2.ui.fragment

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import coil.compose.AsyncImage
import com.afterroot.allusive2.R
import com.afterroot.allusive2.Settings
import com.afterroot.allusive2.base.BuildConfig
import com.afterroot.allusive2.data.model.DarkThemeConfig
import com.afterroot.allusive2.data.model.UserData
import com.afterroot.allusive2.data.stub.createStubPointers
import com.afterroot.allusive2.getMinPointerSize
import com.afterroot.allusive2.model.SkuModel
import com.afterroot.allusive2.repository.UserDataRepository
import com.afterroot.allusive2.settings.AcknowledgementsActivity
import com.afterroot.allusive2.viewmodel.MainSharedViewModel
import com.afterroot.data.utils.FirebaseUtils
import com.afterroot.ui.common.compose.theme.Theme
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.queryProductDetails
import com.google.android.material.color.DynamicColors
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.storage.FirebaseStorage
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import timber.log.Timber
import com.afterroot.allusive2.BuildConfig as AppBuildConfig
import com.afterroot.allusive2.resources.R as CommonR

@AndroidEntryPoint
class SettingsFragment : Fragment() {

  private lateinit var billingClient: BillingClient

  @Inject lateinit var firebaseRemoteConfig: FirebaseRemoteConfig

  @Inject lateinit var settings: Settings

  @Inject lateinit var userDataRepository: UserDataRepository

  @Inject lateinit var firestore: FirebaseFirestore

  @Inject lateinit var storage: FirebaseStorage

  @Inject lateinit var firebaseUtils: FirebaseUtils

  @Inject lateinit var json: Json
  private val sharedViewModel: MainSharedViewModel by activityViewModels()

  private var isBillingConnected by mutableStateOf(false)
  private var isQueryingBilling by mutableStateOf(false)
  private var availableProductDetails by mutableStateOf<List<ProductDetails>>(emptyList())
  private var showDonateDialog by mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    initBilling()
  }

  override fun onCreateView(
    inflater: LayoutInflater,
    container: ViewGroup?,
    savedInstanceState: Bundle?,
  ): View = ComposeView(requireContext()).apply {
    setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
    setContent {
      Theme {
        SettingsScreen()
      }
    }
  }

  private fun initBilling() {
    val pendingPurchasesParams = PendingPurchasesParams.newBuilder()
      .enableOneTimeProducts()
      .build()
    billingClient =
      BillingClient.newBuilder(requireContext())
        .enablePendingPurchases(pendingPurchasesParams)
        .setListener { _, purchases ->
          val purchase = purchases?.firstOrNull()
          if (purchase != null) {
            val params = ConsumeParams.newBuilder().setPurchaseToken(
              purchase.purchaseToken,
            ).build()
            billingClient.consumeAsync(params) { result, _ ->
              if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                Timber.tag(TAG).d("initBilling: Purchase Done and Consumed")
              } else {
                Timber.tag(TAG).d("initBilling: Purchase Done but not Consumed.")
              }
            }
          }
        }.build()
  }

  private fun startBillingAndLoadSku() {
    isQueryingBilling = true
    billingClient.startConnection(
      object : BillingClientStateListener {
        override fun onBillingServiceDisconnected() {
          isQueryingBilling = false
          isBillingConnected = false
          sharedViewModel.displayMsg("Billing service disconnected")
        }

        override fun onBillingSetupFinished(billingResult: BillingResult) {
          if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            isBillingConnected = true
            loadAllSku()
          } else {
            isQueryingBilling = false
            sharedViewModel.displayMsg("Billing setup failed: ${billingResult.debugMessage}")
          }
        }
      },
    )
  }

  private fun loadAllSku() {
    lifecycleScope.launch {
      val rawSkuList = firebaseRemoteConfig.getString("pr_sku_list")
      if (rawSkuList.isEmpty()) {
        isQueryingBilling = false
        sharedViewModel.displayMsg("Donations are currently unavailable")
        return@launch
      }
      val skuModel = runCatching { json.decodeFromString<SkuModel>(rawSkuList) }.getOrNull()
      if (skuModel == null || skuModel.sku.isEmpty()) {
        isQueryingBilling = false
        sharedViewModel.displayMsg("Donations are currently unavailable")
        return@launch
      }

      val productList = skuModel.sku.map { productId ->
        QueryProductDetailsParams.Product.newBuilder()
          .setProductId(productId)
          .setProductType(BillingClient.ProductType.INAPP)
          .build()
      }
      val params = QueryProductDetailsParams.newBuilder()
        .setProductList(productList)
        .build()

      val queryResult = billingClient.queryProductDetails(params)
      withContext(Dispatchers.Main) {
        isQueryingBilling = false
        if (queryResult.billingResult.responseCode == BillingClient.BillingResponseCode.OK &&
          !queryResult.productDetailsList.isNullOrEmpty()
        ) {
          availableProductDetails = queryResult.productDetailsList.orEmpty()
          showDonateDialog = true
        } else {
          sharedViewModel.displayMsg("No donation items found.")
        }
      }
    }
  }

  private fun launchBillingFlow(productDetails: ProductDetails) {
    val productDetailsParamsList = listOf(
      BillingFlowParams.ProductDetailsParams.newBuilder()
        .setProductDetails(productDetails)
        .build(),
    )
    val billingFlowParams = BillingFlowParams.newBuilder()
      .setProductDetailsParamsList(productDetailsParamsList)
      .build()
    billingClient.launchBillingFlow(requireActivity(), billingFlowParams)
  }

  @Composable
  private fun SettingsScreen() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val userData by userDataRepository.userData.collectAsStateWithLifecycle(
      initialValue = UserData(),
    )
    val isConfigLoaded by sharedViewModel.savedStateHandle
      .getStateFlow(MainSharedViewModel.KEY_CONFIG_LOADED, false)
      .collectAsStateWithLifecycle()

    var showThemeDialog by remember { mutableStateOf(false) }
    var showMaxPointerSizeDialog by remember { mutableStateOf(false) }
    var showMaxPointerPaddingDialog by remember { mutableStateOf(false) }

    var maxPointerSize by remember { mutableIntStateOf(settings.maxPointerSize) }
    var maxPointerPadding by remember { mutableIntStateOf(settings.maxPointerPadding) }
    var isEnableAlpha by remember { mutableStateOf(settings.isEnableAlpha) }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp),
    ) {
      // 1. Pointer Settings Category
      item {
        SettingsCategoryHeader(title = stringResource(CommonR.string.pref_title_pointer_settings))
      }

      item {
        PreferenceItem(
          title = stringResource(CommonR.string.pref_summary_method_note),
          enabled = false,
        )
      }

      item {
        PreferenceItem(
          title = stringResource(CommonR.string.text_max_pointer_size),
          summary = maxPointerSize.toString(),
          onClick = { showMaxPointerSizeDialog = true },
        )
      }

      item {
        PreferenceItem(
          title = stringResource(CommonR.string.text_max_padding_size),
          summary = maxPointerPadding.toString(),
          onClick = { showMaxPointerPaddingDialog = true },
        )
      }

      item {
        PreferenceSwitchItem(
          title = stringResource(CommonR.string.pref_title_enable_alpha),
          summary = stringResource(CommonR.string.pref_summary_enable_alpha),
          checked = isEnableAlpha,
          onCheckedChange = {
            isEnableAlpha = it
            settings.isEnableAlpha = it
          },
        )
      }

      item {
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
      }

      // 2. App Settings Category
      item {
        SettingsCategoryHeader(title = "App Settings")
      }

      item {
        val themeSummary = when (userData.darkThemeConfig) {
          DarkThemeConfig.FOLLOW_SYSTEM -> stringResource(CommonR.string.theme_device_default)
          DarkThemeConfig.LIGHT -> stringResource(CommonR.string.theme_light)
          DarkThemeConfig.DARK -> stringResource(CommonR.string.theme_dark)
        }
        PreferenceItem(
          title = "App Theme",
          summary = themeSummary,
          onClick = { showThemeDialog = true },
        )
      }

      if (DynamicColors.isDynamicColorAvailable()) {
        item {
          PreferenceSwitchItem(
            title = stringResource(CommonR.string.pref_title_dynamic_color),
            summary = stringResource(CommonR.string.pref_summary_dynamic_color),
            checked = userData.useDynamicColor,
            onCheckedChange = { isChecked ->
              coroutineScope.launch {
                userDataRepository.setDynamicColorPreference(isChecked)
              }
            },
          )
        }
      }

      if (BuildConfig.DEBUG) {
        item {
          PreferenceSwitchItem(
            title = "Enable Emulator on Firestore",
            checked = userData.enableFirebaseEmulators,
            onCheckedChange = { isChecked ->
              coroutineScope.launch {
                userDataRepository.enableFirebaseEmulators(isChecked)
                Toast.makeText(
                  context,
                  "App will close. You'll need to restart.",
                  Toast.LENGTH_SHORT,
                ).show()
                requireActivity().finish()
              }
            },
          )
        }

        item {
          PreferenceItem(
            title = "Create Stub Pointers",
            onClick = {
              createStubPointers(firestore, storage, firebaseUtils)
            },
          )
        }

        item {
          PreferenceItem(
            title = "Clear Persistence",
            onClick = {
              firestore.terminate().also {
                if (it.isSuccessful) {
                  firestore.clearPersistence()
                  Toast.makeText(
                    context,
                    "App will close. You'll need to restart.",
                    Toast.LENGTH_SHORT,
                  ).show()
                  requireActivity().finish()
                }
              }
            },
          )
        }
      }

      item {
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
      }

      // 3. Support Category
      item {
        SettingsCategoryHeader(title = stringResource(CommonR.string.pref_category_support))
      }

      item {
        PreferenceItem(
          title = stringResource(CommonR.string.pref_title_donate_dev),
          summary = stringResource(CommonR.string.pref_summary_donation),
          enabled = isConfigLoaded && !isQueryingBilling,
          trailingContent = if (isQueryingBilling) {
            { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }
          } else {
            null
          },
          onClick = {
            if (::billingClient.isInitialized && billingClient.isReady) {
              loadAllSku()
            } else {
              startBillingAndLoadSku()
            }
          },
        )
      }

      item {
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
      }

      // 4. About Category
      item {
        SettingsCategoryHeader(title = stringResource(CommonR.string.title_activity_about))
      }

      item {
        val versionSummary = String.format(
          stringResource(CommonR.string.str_format_version),
          BuildConfig.VERSION_NAME,
          BuildConfig.VERSION_CODE,
          BuildConfig.COMMIT_ID,
          AppBuildConfig.DISTRIBUTION,
        )
        val appIcon = remember(context) {
          runCatching {
            context.packageManager.getApplicationIcon(context.packageName)
          }.getOrNull() ?: CommonR.mipmap.ic_launcher
        }
        PreferenceItem(
          title = stringResource(R.string.app_name),
          summary = versionSummary,
          leadingContent = {
            AsyncImage(
              model = appIcon,
              contentDescription = null,
              modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp)),
            )
          },
        )
      }

      item {
        PreferenceItem(
          title = stringResource(CommonR.string.made_with_love),
          enabled = false,
        )
      }

      item {
        PreferenceItem(
          title = "Rate on Play Store",
          onClick = {
            Bundle().apply {
              putString(
                FirebaseAnalytics.Param.ITEM_NAME,
                context.getString(CommonR.string.key_rate_on_g_play),
              )
              FirebaseAnalytics.getInstance(context).logEvent(
                FirebaseAnalytics.Event.SELECT_CONTENT,
                this,
              )
            }
            startActivity(
              Intent(Intent.ACTION_VIEW).apply {
                data = context.getString(CommonR.string.url_play_store_app_page).toUri()
              },
            )
          },
        )
      }

      item {
        PreferenceItem(
          title = stringResource(CommonR.string.pref_title_privacy_policy),
          onClick = {
            startActivity(
              Intent(Intent.ACTION_VIEW).apply {
                data = context.getString(CommonR.string.url_privacy_policy).toUri()
              },
            )
          },
        )
      }

      item {
        PreferenceItem(
          title = stringResource(CommonR.string.pref_title_licences),
          summary = stringResource(CommonR.string.pref_summary_licences),
          onClick = {
            startActivity(Intent(context, AcknowledgementsActivity::class.java))
          },
        )
      }

      item {
        PreferenceItem(
          title = stringResource(CommonR.string.pref_title_xda_thread),
          summary = stringResource(CommonR.string.pref_summary_xda),
          onClick = {
            startActivity(
              Intent(Intent.ACTION_VIEW).apply {
                data = context.getString(CommonR.string.url_xda_thread).toUri()
              },
            )
          },
        )
      }

      item {
        PreferenceItem(
          title = stringResource(CommonR.string.pref_title_source_code),
          summary = stringResource(CommonR.string.pref_summary_source_code),
          onClick = {
            startActivity(
              Intent(Intent.ACTION_VIEW).apply {
                data = context.getString(CommonR.string.url_source_code).toUri()
              },
            )
          },
        )
      }

      item {
        PreferenceItem(
          title = stringResource(CommonR.string.pref_title_xposed_repo),
          summary = stringResource(CommonR.string.pref_summary_xposed_repo),
          onClick = {
            startActivity(
              Intent(Intent.ACTION_VIEW).apply {
                data = context.getString(CommonR.string.url_prx).toUri()
              },
            )
          },
        )
      }

      item {
        PreferenceItem(
          title = stringResource(CommonR.string.pref_title_telegram_group),
          onClick = {
            startActivity(
              Intent(Intent.ACTION_VIEW).apply {
                data = context.getString(CommonR.string.url_telegram).toUri()
              },
            )
          },
        )
      }
    }

    if (showThemeDialog) {
      ThemeSelectionDialog(
        currentConfig = userData.darkThemeConfig,
        onDismiss = { showThemeDialog = false },
        onThemeSelected = { newConfig, nightMode ->
          showThemeDialog = false
          coroutineScope.launch {
            userDataRepository.setDarkThemeConfig(newConfig)
          }
          AppCompatDelegate.setDefaultNightMode(nightMode)
        },
      )
    }

    if (showMaxPointerSizeDialog) {
      val minSize = context.getMinPointerSize()
      NumberInputDialog(
        title = stringResource(CommonR.string.text_max_pointer_size),
        initialValue = maxPointerSize.toString(),
        onDismiss = { showMaxPointerSizeDialog = false },
        onConfirm = { input ->
          val num = input.toIntOrNull()
          if (num != null && num > minSize) {
            settings.maxPointerSize = num
            maxPointerSize = num
            showMaxPointerSizeDialog = false
          } else {
            sharedViewModel.displayMsg(
              String.format(context.getString(CommonR.string.str_format_value_error), minSize),
            )
          }
        },
      )
    }

    if (showMaxPointerPaddingDialog) {
      NumberInputDialog(
        title = stringResource(CommonR.string.text_max_padding_size),
        initialValue = maxPointerPadding.toString(),
        onDismiss = { showMaxPointerPaddingDialog = false },
        onConfirm = { input ->
          val num = input.toIntOrNull()
          if (num != null && num > 0) {
            settings.maxPointerPadding = num
            maxPointerPadding = num
            showMaxPointerPaddingDialog = false
          } else {
            sharedViewModel.displayMsg(
              String.format(context.getString(CommonR.string.str_format_value_error), 0),
            )
          }
        },
      )
    }

    if (showDonateDialog && availableProductDetails.isNotEmpty()) {
      DonateDialog(
        products = availableProductDetails,
        onDismiss = { showDonateDialog = false },
        onProductSelected = { product ->
          showDonateDialog = false
          launchBillingFlow(product)
        },
      )
    }
  }

  @Composable
  private fun SettingsCategoryHeader(title: String) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
  }

  @Composable
  private fun PreferenceItem(
    title: String,
    summary: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
  ) {
    ListItem(
      headlineContent = {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyLarge,
          color = if (enabled) {
            MaterialTheme.colorScheme.onSurface
          } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
          },
        )
      },
      supportingContent = if (summary != null) {
        {
          Text(
            text = summary,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) {
              MaterialTheme.colorScheme.onSurfaceVariant
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
            },
          )
        }
      } else {
        null
      },
      leadingContent = leadingContent,
      trailingContent = trailingContent,
      colors = ListItemDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surface,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .then(
          if (onClick != null && enabled) {
            Modifier.clickable(onClick = onClick)
          } else {
            Modifier
          },
        ),
    )
  }

  @Composable
  private fun PreferenceSwitchItem(
    title: String,
    summary: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
  ) {
    ListItem(
      headlineContent = {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyLarge,
          color = if (enabled) {
            MaterialTheme.colorScheme.onSurface
          } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
          },
        )
      },
      supportingContent = if (summary != null) {
        {
          Text(
            text = summary,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) {
              MaterialTheme.colorScheme.onSurfaceVariant
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
            },
          )
        }
      } else {
        null
      },
      trailingContent = {
        Switch(
          checked = checked,
          onCheckedChange = onCheckedChange,
          enabled = enabled,
        )
      },
      colors = ListItemDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surface,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .clickable(enabled = enabled) { onCheckedChange(!checked) },
    )
  }

  @Composable
  private fun ThemeSelectionDialog(
    currentConfig: DarkThemeConfig,
    onDismiss: () -> Unit,
    onThemeSelected: (DarkThemeConfig, Int) -> Unit,
  ) {
    val themeOptions = listOf(
      Triple(
        stringResource(CommonR.string.theme_device_default),
        DarkThemeConfig.FOLLOW_SYSTEM,
        AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
      ),
      Triple(
        stringResource(CommonR.string.theme_light),
        DarkThemeConfig.LIGHT,
        AppCompatDelegate.MODE_NIGHT_NO,
      ),
      Triple(
        stringResource(CommonR.string.theme_dark),
        DarkThemeConfig.DARK,
        AppCompatDelegate.MODE_NIGHT_YES,
      ),
      Triple(
        stringResource(CommonR.string.theme_battery),
        DarkThemeConfig.FOLLOW_SYSTEM,
        AppCompatDelegate.MODE_NIGHT_AUTO_BATTERY,
      ),
    )

    AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(text = "App Theme") },
      text = {
        Column {
          themeOptions.forEach { (label, config, nightMode) ->
            val isSelected = currentConfig == config &&
              (
                nightMode != AppCompatDelegate.MODE_NIGHT_AUTO_BATTERY ||
                  AppCompatDelegate.getDefaultNightMode() ==
                  AppCompatDelegate.MODE_NIGHT_AUTO_BATTERY
                )
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .selectable(
                  selected = isSelected,
                  onClick = { onThemeSelected(config, nightMode) },
                  role = Role.RadioButton,
                )
                .padding(vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = isSelected,
                onClick = null,
              )
              Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(start = 16.dp),
              )
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = onDismiss) {
          Text(text = stringResource(android.R.string.cancel))
        }
      },
    )
  }

  @Composable
  private fun NumberInputDialog(
    title: String,
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
  ) {
    var text by remember { mutableStateOf(initialValue) }

    AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(text = title) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(onClick = { onConfirm(text) }) {
          Text(text = stringResource(android.R.string.ok))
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
  private fun DonateDialog(
    products: List<ProductDetails>,
    onDismiss: () -> Unit,
    onProductSelected: (ProductDetails) -> Unit,
  ) {
    AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(text = stringResource(CommonR.string.pref_title_donate_dev)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          products.forEach { product ->
            val price = product.oneTimePurchaseOfferDetails?.formattedPrice ?: ""
            val name = product.title.substringBefore("(")
            ListItem(
              headlineContent = { Text(text = name) },
              trailingContent = { Text(text = price, style = MaterialTheme.typography.labelLarge) },
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { onProductSelected(product) },
            )
          }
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

  companion object {
    private const val TAG = "SettingsFragment"
  }
}
