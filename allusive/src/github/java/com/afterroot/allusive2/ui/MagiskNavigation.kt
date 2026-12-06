/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */
package com.afterroot.allusive2.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.afterroot.allusive2.Settings
import com.afterroot.allusive2.magisk.MagiskRRODestination
import com.afterroot.allusive2.ui.navigation.MagiskRRORoute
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
  composable<MagiskRRORoute> { backStackEntry ->
    val route = backStackEntry.toRoute<MagiskRRORoute>()
    MagiskRRODestination(
      repoDocId = route.repoDocId,
      pointerFileName = route.pointerFileName,
      pointerType = route.pointerType,
      storage = storage,
      firestore = firestore,
      settings = settings,
      okHttpClient = okHttpClient,
    )
  }
}
