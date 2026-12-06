/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */

package com.afterroot.allusive2.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.afterroot.allusive2.R
import com.afterroot.allusive2.Settings
import com.afterroot.allusive2.database.MyDatabase
import com.afterroot.allusive2.repository.UserDataRepository
import com.afterroot.allusive2.resources.R as CommonR
import com.afterroot.allusive2.ui.OnboardingActivity
import com.afterroot.allusive2.ui.auth.signOutUser
import com.afterroot.allusive2.ui.navigation.CustomizeRoute
import com.afterroot.allusive2.ui.navigation.EditProfileRoute
import com.afterroot.allusive2.ui.navigation.HomeRoute
import com.afterroot.allusive2.ui.navigation.LoginRoute
import com.afterroot.allusive2.ui.navigation.MagiskRRORoute
import com.afterroot.allusive2.ui.navigation.NewPostRoute
import com.afterroot.allusive2.ui.navigation.RRORequestRoute
import com.afterroot.allusive2.ui.navigation.RepoRoute
import com.afterroot.allusive2.ui.navigation.SettingsRoute
import com.afterroot.allusive2.ui.navigation.TopLevelDestination
import com.afterroot.allusive2.ui.repo.Requests
import com.afterroot.allusive2.ui.screens.CustomizeScreen
import com.afterroot.allusive2.ui.screens.EditProfileScreen
import com.afterroot.allusive2.ui.screens.HomeScreen
import com.afterroot.allusive2.ui.screens.LoginScreen
import com.afterroot.allusive2.ui.screens.NewPostScreen
import com.afterroot.allusive2.ui.screens.RepoScreen
import com.afterroot.allusive2.ui.screens.SettingsScreen
import com.afterroot.allusive2.viewmodel.EventObserver
import com.afterroot.allusive2.viewmodel.MainSharedViewModel
import com.afterroot.allusive2.viewmodel.NetworkViewModel
import com.afterroot.data.utils.FirebaseUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllusiveApp(
  settings: Settings,
  myDatabase: MyDatabase,
  sharedViewModel: MainSharedViewModel,
  networkViewModel: NetworkViewModel,
  userDataRepository: UserDataRepository,
  firebaseUtils: FirebaseUtils,
  firestore: FirebaseFirestore,
  storage: FirebaseStorage,
  remoteConfig: FirebaseRemoteConfig,
  json: Json,
  okHttpClient: OkHttpClient,
  modifier: Modifier = Modifier,
  startDestination: Any = HomeRoute,
  navController: NavHostController = rememberNavController(),
  onSendFeedback: () -> Unit = {},
) {
  val currentBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = currentBackStackEntry?.destination

  val isTopLevel = TopLevelDestination.entries.any { destination ->
    currentDestination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
  }
  val isLoginDestination = currentDestination?.hasRoute<LoginRoute>() == true

  val title = when {
    currentDestination?.hasRoute<HomeRoute>() == true -> stringResource(CommonR.string.title_home)
    currentDestination?.hasRoute<RepoRoute>() == true -> stringResource(CommonR.string.title_dashboard)
    currentDestination?.hasRoute<SettingsRoute>() == true -> stringResource(CommonR.string.title_settings)
    currentDestination?.hasRoute<CustomizeRoute>() == true -> stringResource(CommonR.string.title_customizer_pointer)
    currentDestination?.hasRoute<EditProfileRoute>() == true -> stringResource(CommonR.string.title_edit_profile)
    currentDestination?.hasRoute<NewPostRoute>() == true -> stringResource(CommonR.string.title_new_pointer)
    currentDestination?.hasRoute<RRORequestRoute>() == true -> stringResource(CommonR.string.text_your_requests)
    currentDestination?.hasRoute<MagiskRRORoute>() == true -> "Apply with Magisk [RRO]"
    else -> stringResource(R.string.app_name)
  }

  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()
  val lifecycleOwner = LocalLifecycleOwner.current
  val context = LocalContext.current

  var isUserSignedIn by remember { mutableStateOf(firebaseUtils.isUserSignedIn) }
  var showSignOutDialog by remember { mutableStateOf(false) }
  var showTopMenu by remember { mutableStateOf(false) }

  DisposableEffect(firebaseUtils) {
    val auth = FirebaseAuth.getInstance()
    val listener = FirebaseAuth.AuthStateListener { fbAuth ->
      isUserSignedIn = fbAuth.currentUser != null
    }
    auth.addAuthStateListener(listener)
    onDispose {
      auth.removeAuthStateListener(listener)
    }
  }

  DisposableEffect(lifecycleOwner, sharedViewModel) {
    val observer = EventObserver<String> { message ->
      coroutineScope.launch {
        snackbarHostState.showSnackbar(message)
      }
    }
    sharedViewModel.snackbarMsg.observe(lifecycleOwner, observer)
    onDispose {
      sharedViewModel.snackbarMsg.removeObserver(observer)
    }
  }

  NavigationSuiteScaffold(
    layoutType = if (isTopLevel) {
      NavigationSuiteType.NavigationBar
    } else {
      NavigationSuiteType.None
    },
    navigationSuiteItems = {
      TopLevelDestination.entries.forEach { destination ->
        val isSelected = currentDestination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
        item(
          icon = {
            Icon(
              painter = painterResource(destination.iconRes),
              contentDescription = stringResource(destination.labelTextId),
            )
          },
          label = { Text(stringResource(destination.labelTextId)) },
          selected = isSelected,
          onClick = {
            navController.navigate(destination.route) {
              popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
              }
              launchSingleTop = true
              restoreState = true
            }
          },
        )
      }
    },
    modifier = modifier,
  ) {
    Scaffold(
      topBar = {
        if (!isLoginDestination) {
          TopAppBar(
            title = { Text(text = title) },
            navigationIcon = {
              if (!isTopLevel) {
                IconButton(onClick = { navController.navigateUp() }) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                  )
                }
              }
            },
            actions = {
              IconButton(onClick = onSendFeedback) {
                Icon(
                  imageVector = Icons.Outlined.Feedback,
                  contentDescription = "Send Feedback",
                )
              }

              if (isTopLevel) {
                Box {
                  IconButton(onClick = { showTopMenu = true }) {
                    Icon(
                      imageVector = Icons.Default.MoreVert,
                      contentDescription = "Options",
                    )
                  }

                  DropdownMenu(
                    expanded = showTopMenu,
                    onDismissRequest = { showTopMenu = false },
                  ) {
                    if (isUserSignedIn) {
                      DropdownMenuItem(
                        text = { Text(stringResource(CommonR.string.edit_profile)) },
                        onClick = {
                          showTopMenu = false
                          navController.navigate(EditProfileRoute)
                        },
                      )
                      DropdownMenuItem(
                        text = { Text(stringResource(CommonR.string.text_logout)) },
                        onClick = {
                          showTopMenu = false
                          showSignOutDialog = true
                        },
                      )
                    } else {
                      DropdownMenuItem(
                        text = { Text(stringResource(CommonR.string.text_login)) },
                        onClick = {
                          showTopMenu = false
                          navController.navigate(LoginRoute)
                        },
                      )
                    }
                  }
                }
              }
            },
          )
        }
      },
      snackbarHost = { SnackbarHost(snackbarHostState) },
      modifier = Modifier.fillMaxSize(),
    ) { innerPadding ->
      NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier
          .padding(innerPadding)
          .consumeWindowInsets(innerPadding),
      ) {
        composable<HomeRoute> {
          HomeScreen(
            settings = settings,
            myDatabase = myDatabase,
            sharedViewModel = sharedViewModel,
            remoteConfig = remoteConfig,
            onNavigateToCustomize = { pointerType ->
              navController.navigate(CustomizeRoute(pointerType = pointerType))
            },
            onNavigateToEditProfile = {
              navController.navigate(EditProfileRoute)
            },
            onNavigateToRepo = {
              navController.navigate(RepoRoute)
            },
          )
        }
        composable<RepoRoute> {
          RepoScreen(
            navController = navController,
            firebaseUtils = firebaseUtils,
            firestore = firestore,
            storage = storage,
            myDatabase = myDatabase,
            settings = settings,
            sharedViewModel = sharedViewModel,
            networkViewModel = networkViewModel,
            onNavigateToNewPost = {
              navController.navigate(NewPostRoute)
            },
            onNavigateToRRORequest = {
              navController.navigate(RRORequestRoute)
            },
            onNavigateToLogin = {
              navController.navigate(LoginRoute)
            },
          )
        }
        composable<SettingsRoute> {
          SettingsScreen(
            userDataRepository = userDataRepository,
            settings = settings,
            firestore = firestore,
            storage = storage,
            firebaseUtils = firebaseUtils,
            firebaseRemoteConfig = remoteConfig,
            json = json,
            sharedViewModel = sharedViewModel,
            onNavigateToEditProfile = {
              navController.navigate(EditProfileRoute)
            },
            onNavigateToLogin = {
              navController.navigate(LoginRoute)
            },
          )
        }
        composable<CustomizeRoute> { backStackEntry ->
          val route = backStackEntry.toRoute<CustomizeRoute>()
          CustomizeScreen(
            pointerType = route.pointerType,
            settings = settings,
            onNavigateUp = { navController.navigateUp() },
          )
        }
        composable<EditProfileRoute> {
          EditProfileScreen(
            firebaseUtils = firebaseUtils,
            firestore = firestore,
            storage = storage,
            sharedViewModel = sharedViewModel,
            onNavigateUp = { navController.navigateUp() },
            onNavigateToLogin = {
              navController.navigate(LoginRoute) {
                popUpTo<EditProfileRoute> { inclusive = true }
              }
            },
          )
        }
        composable<LoginRoute> {
          val exitLogin: () -> Unit = {
            if (navController.previousBackStackEntry != null) {
              navController.navigateUp()
            } else {
              navController.navigate(HomeRoute) {
                popUpTo<LoginRoute> { inclusive = true }
              }
            }
          }
          LoginScreen(
            firebaseUtils = firebaseUtils,
            firestore = firestore,
            onAuthSuccess = exitLogin,
            onContinueAsGuest = exitLogin,
          )
        }
        composable<NewPostRoute> {
          NewPostScreen(
            firebaseUtils = firebaseUtils,
            firestore = firestore,
            storage = storage,
            remoteConfig = remoteConfig,
            sharedViewModel = sharedViewModel,
            onNavigateUp = { navController.navigateUp() },
          )
        }
        composable<RRORequestRoute> {
          Requests()
        }
        addMagiskRRO(
          navController = navController,
          storage = storage,
          firestore = firestore,
          settings = settings,
          okHttpClient = okHttpClient,
        )
      }
    }
  }

  if (showSignOutDialog) {
    AlertDialog(
      onDismissRequest = { showSignOutDialog = false },
      title = { Text(text = stringResource(CommonR.string.dialog_title_sign_out)) },
      text = { Text(text = stringResource(CommonR.string.dialog_msg_sign_out)) },
      confirmButton = {
        Button(
          onClick = {
            showSignOutDialog = false
            coroutineScope.launch {
              signOutUser(context)
              Toast.makeText(
                context,
                context.getString(CommonR.string.dialog_sign_out_result_success),
                Toast.LENGTH_SHORT,
              ).show()
            }
          },
        ) {
          Text(text = stringResource(CommonR.string.dialog_title_sign_out))
        }
      },
      dismissButton = {
        TextButton(onClick = { showSignOutDialog = false }) {
          Text(text = stringResource(android.R.string.cancel))
        }
      },
    )
  }
}
