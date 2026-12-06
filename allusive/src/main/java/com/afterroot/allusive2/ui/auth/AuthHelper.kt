/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */

package com.afterroot.allusive2.ui.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.ClearCredentialException
import com.afterroot.allusive2.data.mapper.toNetworkUser
import com.afterroot.allusive2.database.DatabaseFields
import com.afterroot.data.model.NetworkUser
import com.afterroot.data.model.UserProperties
import com.afterroot.data.utils.FirebaseUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await
import timber.log.Timber

/**
 * Signs out of FirebaseAuth and clears any active Credential Manager session.
 */
suspend fun signOutUser(context: Context) {
  FirebaseAuth.getInstance().signOut()
  try {
    CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
  } catch (e: ClearCredentialException) {
    Timber.w(e, "Failed to clear credential state on sign-out")
  } catch (e: Exception) {
    Timber.w(e, "Unexpected error clearing credential state")
  }
}

/**
 * Ensures the signed-in user's Firestore profile document exists and is up to date.
 */
suspend fun syncUserInFirestore(
  firebaseUtils: FirebaseUtils,
  firestore: FirebaseFirestore,
  firebaseMessaging: FirebaseMessaging = FirebaseMessaging.getInstance(),
  onUserCreated: () -> Unit = {},
) {
  if (!firebaseUtils.isUserSignedIn) return
  val curUser = firebaseUtils.firebaseUser ?: return
  try {
    val userRef = firestore.collection(DatabaseFields.COLLECTION_USERS).document(curUser.uid)
    val fcmToken = try {
      firebaseMessaging.token.await()
    } catch (e: Exception) {
      Timber.w(e, "syncUserInFirestore: Unable to fetch FCM token")
      null
    }
    if (fcmToken != null) {
      firebaseUtils.fcmId = fcmToken
    }

    val snapshot = userRef.get().await()
    if (!snapshot.exists()) {
      onUserCreated()
      userRef.set(
        NetworkUser(
          name = curUser.displayName,
          email = curUser.email,
          uid = curUser.uid,
          fcmId = fcmToken,
        ),
      ).await()
    } else {
      if (fcmToken != null && snapshot[DatabaseFields.FIELD_FCM_ID] != fcmToken) {
        userRef.update(DatabaseFields.FIELD_FCM_ID, fcmToken).await()
      }
      if (snapshot[DatabaseFields.FIELD_VERSION] == null) {
        Timber.d("syncUserInFirestore: Migrating to v1")
        userRef.update(
          hashMapOf(
            DatabaseFields.FIELD_VERSION to 1,
            DatabaseFields.FIELD_USERNAME to null,
            DatabaseFields.FIELD_USER_PROPERTIES to UserProperties(),
          ),
        ).await()
      }
    }

    val cached = userRef.get(Source.CACHE).await()
    firebaseUtils.networkUser = cached.toNetworkUser()
  } catch (e: Exception) {
    Timber.e(e, "syncUserInFirestore: ${e.message}")
  }
}
