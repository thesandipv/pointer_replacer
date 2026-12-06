/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */
package com.afterroot.allusive2.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.afterroot.allusive2.BuildConfig
import com.afterroot.allusive2.Constants
import com.afterroot.allusive2.resources.R as CommonR
import com.afterroot.allusive2.utils.showNetworkDialog
import com.afterroot.allusive2.viewmodel.NetworkViewModel
import com.afterroot.utils.extensions.getPrefs
import dagger.hilt.android.AndroidEntryPoint
import org.jetbrains.anko.browse

@AndroidEntryPoint
class OnboardingActivity : AppCompatActivity() {
  private val networkViewModel: NetworkViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    val splashScreen = installSplashScreen()
    splashScreen.setKeepOnScreenCondition { true }
    AppCompatDelegate.setDefaultNightMode(
      when (
        getPrefs().getString(
          Constants.PREF_KEY_THEME,
          getString(CommonR.string.theme_device_default),
        )
      ) {
        getString(
          CommonR.string.theme_device_default,
        ),
        -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM

        getString(CommonR.string.theme_battery) -> AppCompatDelegate.MODE_NIGHT_AUTO_BATTERY
        getString(CommonR.string.theme_light) -> AppCompatDelegate.MODE_NIGHT_NO
        getString(CommonR.string.theme_dark) -> AppCompatDelegate.MODE_NIGHT_YES
        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
      },
    )
    super.onCreate(savedInstanceState)
  }

  override fun onPostCreate(savedInstanceState: Bundle?) {
    super.onPostCreate(savedInstanceState)
    setUpNetworkObserver()

    val isExplicitSignIn = intent.getBooleanExtra(EXTRA_SIGN_IN, false)
    when {
      intent.extras?.getString("link") != null -> {
        val link = intent.extras?.getString("link")
        browse(link!!, true)
        finish()
      }

      else -> {
        launchDashboard(isExplicitSignIn = isExplicitSignIn)
      }
    }
  }

  private fun launchDashboard(isExplicitSignIn: Boolean = false) {
    startActivity(
      Intent(this, MainActivity::class.java).apply {
        if (isExplicitSignIn) {
          putExtra(EXTRA_SIGN_IN, true)
        }
      },
    )
    finish()
  }

  companion object {
    const val EXTRA_SIGN_IN = "${BuildConfig.APPLICATION_ID}.EXTRA_SIGN_IN"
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
          positive = { setUpNetworkObserver() },
          negative = { finish() },
        )
      },
    )
  }
}
