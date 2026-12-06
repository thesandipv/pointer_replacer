/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */

package com.afterroot.allusive2.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.afterroot.allusive2.resources.R as CommonR
import kotlinx.serialization.Serializable

@Serializable
object HomeRoute

@Serializable
object RepoRoute

@Serializable
object SettingsRoute

@Serializable
data class CustomizeRoute(val pointerType: Int)

@Serializable
object EditProfileRoute

@Serializable
object NewPostRoute

@Serializable
object LoginRoute

@Serializable
object RRORequestRoute

@Serializable
data class MagiskRRORoute(
  val repoDocId: String = "",
  val pointerFileName: String = "",
  val pointerType: Int = 1,
)

enum class TopLevelDestination(
  val route: Any,
  @StringRes val labelTextId: Int,
  @DrawableRes val iconRes: Int,
) {
  HOME(HomeRoute, CommonR.string.title_home, CommonR.drawable.ic_home),
  REPO(RepoRoute, CommonR.string.title_dashboard, CommonR.drawable.ic_dashboard),
  SETTINGS(SettingsRoute, CommonR.string.title_settings, CommonR.drawable.ic_settings),
}
