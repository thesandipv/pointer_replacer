/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */
package com.afterroot.allusive2.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.afterroot.allusive2.BuildConfig
import com.afterroot.allusive2.Settings
import com.afterroot.allusive2.data.mapper.toNetworkUser
import com.afterroot.allusive2.data.model.DarkThemeConfig
import com.afterroot.allusive2.database.MyDatabase
import com.afterroot.allusive2.home.HomeActions
import com.afterroot.allusive2.repository.UserDataRepository
import com.afterroot.allusive2.resources.R as CommonR
import com.afterroot.allusive2.ui.auth.syncUserInFirestore
import com.afterroot.allusive2.ui.navigation.HomeRoute
import com.afterroot.allusive2.ui.navigation.LoginRoute
import com.afterroot.allusive2.utils.showNetworkDialog
import com.afterroot.allusive2.utils.whenBuildIs
import com.afterroot.allusive2.viewmodel.MainSharedViewModel
import com.afterroot.allusive2.viewmodel.NetworkViewModel
import com.afterroot.data.utils.FirebaseUtils
import com.afterroot.ui.common.compose.theme.Theme
import com.afterroot.utils.VersionCheck
import com.afterroot.utils.data.model.VersionInfo
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.storage.FirebaseStorage
import com.google.gson.Gson
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject
import javax.inject.Named
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.jetbrains.anko.email
import timber.log.Timber

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

  private val networkViewModel: NetworkViewModel by viewModels()
  private val sharedViewModel: MainSharedViewModel by viewModels()
  private var interstitialAd: InterstitialAd? = null

  @Inject
  @Named("feedback_body")
  lateinit var feedbackBody: String

  @Inject lateinit var firebaseAnalytics: FirebaseAnalytics

  @Inject lateinit var firebaseMessaging: FirebaseMessaging

  @Inject lateinit var firebaseUtils: FirebaseUtils

  @Inject lateinit var firestore: FirebaseFirestore

  @Inject lateinit var gson: Gson

  @Inject lateinit var remoteConfig: FirebaseRemoteConfig

  @Inject lateinit var settings: Settings

  @Inject lateinit var userDataRepository: UserDataRepository

  @Inject lateinit var myDatabase: MyDatabase

  @Inject lateinit var storage: FirebaseStorage

  @Inject lateinit var okHttpClient: OkHttpClient

  @Inject lateinit var json: Json

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val isExplicitSignIn = intent.getBooleanExtra(OnboardingActivity.EXTRA_SIGN_IN, false)

    setContent {
      Theme {
        AllusiveApp(
          settings = settings,
          myDatabase = myDatabase,
          sharedViewModel = sharedViewModel,
          networkViewModel = networkViewModel,
          userDataRepository = userDataRepository,
          firebaseUtils = firebaseUtils,
          firestore = firestore,
          storage = storage,
          remoteConfig = remoteConfig,
          json = json,
          okHttpClient = okHttpClient,
          startDestination = if (isExplicitSignIn) LoginRoute else HomeRoute,
          onSendFeedback = {
            email(
              email = "afterhasroot@gmail.com",
              subject = "Pointer Replacer Feedback",
              text = feedbackBody,
            )
          },
        )
      }
    }

    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        userDataRepository.userData
          .map { it.darkThemeConfig }
          .distinctUntilChanged()
          .collect { config ->
            val mode = when (config) {
              DarkThemeConfig.FOLLOW_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
              DarkThemeConfig.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
              DarkThemeConfig.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            }
            if (AppCompatDelegate.getDefaultNightMode() != mode) {
              AppCompatDelegate.setDefaultNightMode(mode)
            }
          }
      }
    }
  }

  override fun onStart() {
    super.onStart()
    initialize()
  }

  override fun onResume() {
    super.onResume()
    setUpVersionCheck()
  }

  @SuppressLint("MissingPermission")
  private fun initialize() {
    if (settings.isFirstInstalled) {
      Bundle().apply {
        putString("Device_Name", Build.DEVICE)
        putString("Device_Model", Build.MODEL)
        putString("Device_Brand", Build.BRAND)
        putString("Manufacturer", Build.MANUFACTURER)
        putString("AndroidVersion", Build.VERSION.RELEASE)
        putString("AppVersion", BuildConfig.VERSION_CODE.toString())
        putString("Package", BuildConfig.APPLICATION_ID)
        firebaseAnalytics.logEvent("DeviceInfo2", this)
      }
      settings.isFirstInstalled = false
    }

    // Initialize AdMob SDK
    MobileAds.initialize(this)

    // Add user in db if not available
    addUserInfoInDB()
    createPointerFolder()
    setUpNetworkObserver()
    loadInterstitialAd()
    lifecycleScope.launch { setUpActions() }
  }

  private suspend fun setUpActions() {
    sharedViewModel.actions.collect { action ->
      Timber.d("setUpActions: Collected Action: $action")
      when (action) {
        is HomeActions.LoadIntAd -> {
          loadInterstitialAd(action.isShow)
        }
        HomeActions.ShowIntAd -> {
          if (interstitialAd == null) {
            loadInterstitialAd(true)
          } else {
            showInterstitialAd()
          }
        }
        else -> {}
      }
    }
  }

  private fun loadInterstitialAd(isShow: Boolean = false) {
    if (interstitialAd != null) {
      return
    }
    val interstitialAdUnitId: String = whenBuildIs(
      debug = getString(CommonR.string.ad_interstitial_1_id),
      release = remoteConfig.getString("ad_interstitial_1_id"),
    )

    InterstitialAd.load(
      this,
      interstitialAdUnitId,
      AdRequest.Builder().build(),
      object : InterstitialAdLoadCallback() {
        override fun onAdLoaded(ad: InterstitialAd) {
          interstitialAd = ad
          if (isShow) showInterstitialAd()
        }

        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
          interstitialAd = null
          sharedViewModel.submitAction(HomeActions.OnIntAdDismiss)
          super.onAdFailedToLoad(loadAdError)
        }
      },
    )
  }

  private fun showInterstitialAd(onAdDismiss: () -> Unit = {}) {
    interstitialAd?.let {
      it.fullScreenContentCallback = object : FullScreenContentCallback() {
        override fun onAdDismissedFullScreenContent() {
          interstitialAd = null
          loadInterstitialAd()
          sharedViewModel.submitAction(HomeActions.OnIntAdDismiss)
          onAdDismiss()
        }

        override fun onAdFailedToShowFullScreenContent(p0: AdError) {
          interstitialAd = null
          sharedViewModel.submitAction(HomeActions.OnIntAdDismiss)
          onAdDismiss()
        }
      }
      it.show(this)
    }
  }

  private var dialog: AlertDialog? = null
  private fun setUpNetworkObserver() {
    networkViewModel.monitor(
      this,
      onConnect = {
        if (dialog != null && dialog?.isShowing == true) dialog?.dismiss()
      },
      onDisconnect = {
        dialog = showNetworkDialog(
          state = it,
          positive = { dialog?.dismiss() },
          negative = { finish() },
          isShowHide = true,
        )
      },
    )
  }

  private fun createPointerFolder() {
    val targetPath = "${filesDir.path}${getString(CommonR.string.pointer_folder_path_new)}"
    val pointersFolder = File(targetPath)
    val dotNoMedia = File("$targetPath/.nomedia")
    if (!pointersFolder.exists()) {
      pointersFolder.mkdirs()
    }
    if (!dotNoMedia.exists()) {
      dotNoMedia.createNewFile()
    }
  }

  private fun addUserInfoInDB() {
    if (!firebaseUtils.isUserSignedIn) return
    lifecycleScope.launch {
      syncUserInFirestore(
        firebaseUtils = firebaseUtils,
        firestore = firestore,
        firebaseMessaging = firebaseMessaging,
        onUserCreated = {
          sharedViewModel.displayMsg("User not available. Creating User..")
        },
      )
    }
  }

  private fun setUpVersionCheck() {
    sharedViewModel.savedStateHandle.getLiveData<Boolean>(MainSharedViewModel.KEY_CONFIG_LOADED)
      .observe(this) {
        if (!it) return@observe
        val versionJson = remoteConfig.getString("versions_allusive")
        if (versionJson.isBlank()) return@observe
        val versionChecker = VersionCheck(
          gson.fromJson(versionJson, VersionInfo::class.java)
            .copy(currentVersion = BuildConfig.VERSION_CODE),
        )
        versionChecker.onVersionDisabled {
          AlertDialog.Builder(this).apply {
            setTitle("Version Obsolete")
            setMessage(
              "This version is obsolete. You have to update to latest version.",
            )
            setPositiveButton("Update") { _, _ ->
              val intent = Intent(
                Intent.ACTION_VIEW,
                "https://play.google.com/store/apps/details?id=${BuildConfig.APPLICATION_ID}".toUri(),
              )
              intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
              startActivity(intent)
            }
            setNegativeButton(android.R.string.cancel) { _, _ ->
              finish()
            }
            setCancelable(false)
          }.show()
        }
        versionChecker.onUpdateAvailable {
          AlertDialog.Builder(this).apply {
            setTitle("Update Available")
            setMessage("New Version Available. Please update to get latest features.")
            setPositiveButton("Update") { _, _ ->
              val intent = Intent(
                Intent.ACTION_VIEW,
                "https://play.google.com/store/apps/details?id=${BuildConfig.APPLICATION_ID}".toUri(),
              )
              intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
              startActivity(intent)
            }
            setNegativeButton(android.R.string.cancel) { _, _ ->
            }
          }.show()
        }
      }
  }
}
