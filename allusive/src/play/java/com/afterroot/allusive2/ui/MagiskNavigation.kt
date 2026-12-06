/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */
package com.afterroot.allusive2.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import com.afterroot.allusive2.Settings
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import okhttp3.OkHttpClient

fun NavGraphBuilder.addMagiskRRO(
  navController: NavHostController,
  storage: FirebaseStorage,
  firestore: FirebaseFirestore,
  settings: Settings,
  okHttpClient: OkHttpClient,
) {
  // No-op for Google Play builds: Magisk root features are not available
}
