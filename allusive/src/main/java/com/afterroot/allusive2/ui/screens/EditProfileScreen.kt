/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */

package com.afterroot.allusive2.ui.screens

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afterroot.allusive2.data.deletedUsers
import com.afterroot.allusive2.data.pointers
import com.afterroot.allusive2.data.requests
import com.afterroot.allusive2.database.DatabaseFields
import com.afterroot.allusive2.model.Pointer
import com.afterroot.allusive2.resources.R as CommonR
import com.afterroot.allusive2.ui.auth.signOutUser
import com.afterroot.allusive2.viewmodel.MainSharedViewModel
import com.afterroot.data.utils.FirebaseUtils
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import timber.log.Timber

@Composable
fun EditProfileScreen(
  firebaseUtils: FirebaseUtils,
  firestore: FirebaseFirestore,
  storage: FirebaseStorage,
  sharedViewModel: MainSharedViewModel,
  onNavigateUp: () -> Unit,
  onNavigateToLogin: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val isSignedIn = firebaseUtils.isUserSignedIn
  val user = remember { firebaseUtils.firebaseUser }

  var username by remember { mutableStateOf(user?.displayName.orEmpty()) }
  var showDeleteDialog by remember { mutableStateOf(false) }
  var showReauthDialog by remember { mutableStateOf(false) }
  var isDeleting by remember { mutableStateOf(false) }
  var deleteStatusText by remember { mutableStateOf("") }

  fun saveProfile() {
    val currentUser = user ?: return
    val newName = username.trim()
    if (currentUser.displayName != newName) {
      val request = UserProfileChangeRequest.Builder()
        .setDisplayName(newName)
        .build()
      currentUser.updateProfile(request).addOnCompleteListener { task ->
        if (task.isSuccessful) {
          sharedViewModel.displayMsg(context.getString(CommonR.string.msg_profile_updated))
          firestore.collection(DatabaseFields.COLLECTION_USERS)
            .document(currentUser.uid)
            .update(DatabaseFields.FIELD_NAME, newName)
          onNavigateUp()
        }
      }
    } else {
      sharedViewModel.displayMsg(context.getString(CommonR.string.msg_no_changes))
      onNavigateUp()
    }
  }

  fun deleteAccount() {
    val currentUser = user ?: return
    val uid = currentUser.uid
    isDeleting = true
    deleteStatusText = context.getString(CommonR.string.text_progress_init)

    coroutineScope.launch(Dispatchers.IO) {
      try {
        deleteStatusText = context.getString(CommonR.string.text_progress_deleting_requests)
        val requestsSnapshot = firestore.requests()
          .whereEqualTo(DatabaseFields.FIELD_UID, uid)
          .get()
          .await()
        for (doc in requestsSnapshot.documents) {
          doc.reference.delete().await()
        }
      } catch (e: Exception) {
        Timber.e(e, "Error deleting user requests")
      }

      try {
        deleteStatusText = context.getString(CommonR.string.text_progress_deleting_pointers)
        val pointersSnapshot = firestore.pointers().get().await()
        for (doc in pointersSnapshot.documents) {
          val pointer = doc.toObject(Pointer::class.java)
          if (pointer?.uploadedBy?.containsKey(uid) == true) {
            doc.reference.delete().await()
            try {
              firestore.requests().document(doc.id).delete().await()
            } catch (e: Exception) {
              Timber.e(e, "Error deleting pointer request")
            }
            pointer.filename?.let { filename ->
              try {
                storage.pointers().child(filename).delete().await()
              } catch (e: Exception) {
                Timber.e(e, "Error deleting storage pointer file")
              }
            }
          }
        }
      } catch (e: Exception) {
        Timber.e(e, "Error deleting user pointers")
      }

      try {
        deleteStatusText = context.getString(CommonR.string.text_progress_deleting_profile)
        val deletedRecord = hashMapOf<String, Any>(
          DatabaseFields.FIELD_UID to uid,
          DatabaseFields.FIELD_DELETED_AT to com.google.firebase.Timestamp.now(),
        )
        firestore.deletedUsers().document(uid).set(deletedRecord).await()
      } catch (e: Exception) {
        Timber.e(e, "Error recording deleted UID")
      }

      try {
        firestore.collection(DatabaseFields.COLLECTION_USERS).document(uid).delete().await()
      } catch (e: Exception) {
        Timber.e(e, "Error deleting user profile document")
      }

      try {
        currentUser.delete().await()
        signOutUser(context)
        withContext(Dispatchers.Main) {
          isDeleting = false
          Toast.makeText(
            context,
            context.getString(CommonR.string.dialog_delete_account_success),
            Toast.LENGTH_SHORT,
          ).show()
          onNavigateUp()
        }
      } catch (_: FirebaseAuthRecentLoginRequiredException) {
        withContext(Dispatchers.Main) {
          isDeleting = false
          showReauthDialog = true
        }
      } catch (e: Exception) {
        Timber.e(e, "Error deleting Firebase Auth user")
        withContext(Dispatchers.Main) {
          isDeleting = false
          Toast.makeText(
            context,
            context.getString(CommonR.string.dialog_delete_account_failed),
            Toast.LENGTH_LONG,
          ).show()
        }
      }
    }
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    floatingActionButton = {
      if (isSignedIn) {
        ExtendedFloatingActionButton(
          onClick = { saveProfile() },
          icon = { Icon(Icons.Default.Check, contentDescription = null) },
          text = { Text(stringResource(CommonR.string.text_action_save)) },
        )
      }
    },
    modifier = modifier.fillMaxSize(),
  ) { scaffoldPadding ->
    if (isSignedIn) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(scaffoldPadding)
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = username,
          onValueChange = { username = it },
          label = { Text(stringResource(CommonR.string.input_hint_name)) },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
        )
        OutlinedTextField(
          value = user?.email.orEmpty(),
          onValueChange = {},
          label = { Text(stringResource(CommonR.string.input_hint_email)) },
          enabled = false,
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
        )
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(
          onClick = { showDeleteDialog = true },
          colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.error,
          ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(stringResource(CommonR.string.button_delete_account))
        }
      }
    } else {
      GuestProfileScreen(
        onSignInClick = onNavigateToLogin,
        modifier = Modifier.padding(scaffoldPadding),
      )
    }

    if (showDeleteDialog) {
      AlertDialog(
        onDismissRequest = { showDeleteDialog = false },
        title = { Text(stringResource(CommonR.string.dialog_title_delete_account)) },
        text = { Text(stringResource(CommonR.string.dialog_delete_account_confirm)) },
        confirmButton = {
          Button(
            onClick = {
              showDeleteDialog = false
              deleteAccount()
            },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          ) {
            Text(stringResource(CommonR.string.button_delete_account))
          }
        },
        dismissButton = {
          TextButton(onClick = { showDeleteDialog = false }) {
            Text(stringResource(android.R.string.cancel))
          }
        },
      )
    }

    if (showReauthDialog) {
      AlertDialog(
        onDismissRequest = { showReauthDialog = false },
        title = { Text("Re-authentication Required") },
        text = {
          Text("For security reasons, please sign out and sign back in before deleting your account.")
        },
        confirmButton = {
          Button(
            onClick = {
              showReauthDialog = false
              coroutineScope.launch {
                signOutUser(context)
                onNavigateToLogin()
              }
            },
          ) {
            Text("Sign Out & Sign In")
          }
        },
        dismissButton = {
          TextButton(onClick = { showReauthDialog = false }) {
            Text(stringResource(android.R.string.cancel))
          }
        },
      )
    }

    if (isDeleting) {
      AlertDialog(
        onDismissRequest = {},
        title = { Text("Deleting Account") },
        text = {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            CircularProgressIndicator()
            Text(deleteStatusText)
          }
        },
        confirmButton = {},
      )
    }
  }
}

@Composable
fun GuestProfileScreen(onSignInClick: () -> Unit, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(24.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = stringResource(CommonR.string.guest_mode_profile_msg),
      style = MaterialTheme.typography.bodyLarge,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(16.dp))
    Button(onClick = onSignInClick) {
      Text(stringResource(CommonR.string.text_login))
    }
  }
}
