/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */
package com.afterroot.allusive2.ui

import android.content.Context
import androidx.navigation.NavHostController
import com.afterroot.allusive2.Constants
import com.afterroot.allusive2.ui.navigation.MagiskRRORoute

object RepoNavigator {
  fun installRro(
    context: Context,
    navController: NavHostController,
    docId: String,
    fileName: String,
    pointerType: Int = Constants.POINTER_TOUCH,
  ) {
    navController.navigate(
      MagiskRRORoute(
        repoDocId = docId,
        pointerFileName = fileName,
        pointerType = pointerType,
      ),
    )
  }
}
