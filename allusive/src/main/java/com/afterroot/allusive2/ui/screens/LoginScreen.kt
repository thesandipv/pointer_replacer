/*
 * Copyright (C) 2020-2026 Sandip Vaghela
 * SPDX-License-Identifier: Apache-2.0
 */

package com.afterroot.allusive2.ui.screens

import android.util.Patterns
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.afterroot.allusive2.R
import com.afterroot.allusive2.resources.R as CommonR
import com.afterroot.allusive2.ui.auth.syncUserInFirestore
import com.afterroot.data.utils.FirebaseUtils
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import timber.log.Timber

private enum class AuthMode(val label: String) {
  SIGN_IN("Sign In"),
  SIGN_UP("Create Account"),
}

@Composable
fun LoginScreen(
  firebaseUtils: FirebaseUtils,
  firestore: FirebaseFirestore,
  onAuthSuccess: () -> Unit,
  onContinueAsGuest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  val uriHandler = LocalUriHandler.current
  val coroutineScope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  val firebaseAuth = remember { FirebaseAuth.getInstance() }
  val credentialManager = remember(context) { CredentialManager.create(context) }

  var authMode by remember { mutableStateOf(AuthMode.SIGN_IN) }
  var name by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }

  var nameError by remember { mutableStateOf<String?>(null) }
  var emailError by remember { mutableStateOf<String?>(null) }
  var passwordError by remember { mutableStateOf<String?>(null) }
  var generalError by remember { mutableStateOf<String?>(null) }
  var isLoading by remember { mutableStateOf(false) }

  var showForgotPasswordDialog by remember { mutableStateOf(false) }
  var resetEmail by remember { mutableStateOf("") }
  var isSendingReset by remember { mutableStateOf(false) }

  suspend fun completeAuthSuccess() {
    syncUserInFirestore(firebaseUtils = firebaseUtils, firestore = firestore)
    onAuthSuccess()
  }

  fun signInWithGoogle() {
    if (isLoading) return
    focusManager.clearFocus()
    generalError = null
    isLoading = true

    coroutineScope.launch {
      try {
        val webClientId = context.getString(R.string.default_web_client_id)
        val googleIdOption = GetGoogleIdOption.Builder()
          .setFilterByAuthorizedAccounts(false)
          .setServerClientId(webClientId)
          .setAutoSelectEnabled(false)
          .build()

        val result = try {
          credentialManager.getCredential(
            context = context,
            request = GetCredentialRequest.Builder()
              .addCredentialOption(googleIdOption)
              .build(),
          )
        } catch (_: NoCredentialException) {
          val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
          credentialManager.getCredential(
            context = context,
            request = GetCredentialRequest.Builder()
              .addCredentialOption(signInWithGoogleOption)
              .build(),
          )
        }

        val credential = result.credential
        if (credential is CustomCredential &&
          credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
          val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
          val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
          firebaseAuth.signInWithCredential(firebaseCredential).await()
          completeAuthSuccess()
        } else {
          generalError = "Unsupported credential type returned."
        }
      } catch (_: GetCredentialCancellationException) {
        // User cancelled the Credential Manager sheet.
      } catch (e: NoCredentialException) {
        Timber.w(e, "No Google credentials available")
        generalError = "No Google account found on this device."
      } catch (e: GetCredentialException) {
        Timber.e(e, "Credential Manager error")
        generalError = e.localizedMessage ?: "Google sign-in failed."
      } catch (e: GoogleIdTokenParsingException) {
        Timber.e(e, "Invalid Google ID token")
        generalError = "Failed to verify Google ID token."
      } catch (e: Exception) {
        Timber.e(e, "Google sign-in error")
        generalError = e.localizedMessage ?: "Google sign-in failed."
      } finally {
        isLoading = false
      }
    }
  }

  fun validateEmailForm(): Boolean {
    var valid = true
    if (authMode == AuthMode.SIGN_UP && name.isBlank()) {
      nameError = "Name is required"
      valid = false
    } else {
      nameError = null
    }

    val trimmedEmail = email.trim()
    if (trimmedEmail.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
      emailError = "Enter a valid email address"
      valid = false
    } else {
      emailError = null
    }

    if (password.length < 6) {
      passwordError = "Password must be at least 6 characters"
      valid = false
    } else {
      passwordError = null
    }
    return valid
  }

  fun submitEmailAuth() {
    if (isLoading || !validateEmailForm()) return
    focusManager.clearFocus()
    generalError = null
    isLoading = true

    val trimmedEmail = email.trim()
    val trimmedName = name.trim()

    coroutineScope.launch {
      try {
        if (authMode == AuthMode.SIGN_IN) {
          firebaseAuth.signInWithEmailAndPassword(trimmedEmail, password).await()
        } else {
          val authResult = firebaseAuth.createUserWithEmailAndPassword(trimmedEmail, password).await()
          authResult.user?.let { createdUser ->
            val profileUpdate = UserProfileChangeRequest.Builder()
              .setDisplayName(trimmedName)
              .build()
            createdUser.updateProfile(profileUpdate).await()
          }
        }
        completeAuthSuccess()
      } catch (e: Exception) {
        Timber.e(e, "Email auth failed")
        generalError = e.localizedMessage ?: "Authentication failed."
      } finally {
        isLoading = false
      }
    }
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    modifier = modifier.fillMaxSize(),
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Spacer(modifier = Modifier.height(12.dp))

      Image(
        painter = painterResource(CommonR.drawable.ic_login_screen),
        contentDescription = stringResource(R.string.app_name),
        modifier = Modifier.size(96.dp),
      )

      Spacer(modifier = Modifier.height(12.dp))

      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.height(4.dp))

      Text(
        text = "Sign in to upload, sync, and manage your pointers",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.height(24.dp))

      OutlinedButton(
        onClick = { signInWithGoogle() },
        enabled = !isLoading,
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp),
      ) {
        Text(text = "Continue with Google")
      }

      Spacer(modifier = Modifier.height(20.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        HorizontalDivider(modifier = Modifier.weight(1f))
        Text(
          text = "or",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 12.dp),
        )
        HorizontalDivider(modifier = Modifier.weight(1f))
      }

      Spacer(modifier = Modifier.height(20.dp))

      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        AuthMode.entries.forEachIndexed { index, mode ->
          SegmentedButton(
            selected = authMode == mode,
            onClick = {
              if (!isLoading) {
                authMode = mode
                generalError = null
                nameError = null
                emailError = null
                passwordError = null
              }
            },
            shape = SegmentedButtonDefaults.itemShape(index = index, count = AuthMode.entries.size),
            label = { Text(mode.label) },
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      AnimatedVisibility(visible = generalError != null) {
        Card(
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        ) {
          Text(
            text = generalError.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      AnimatedVisibility(visible = authMode == AuthMode.SIGN_UP) {
        Column {
          OutlinedTextField(
            value = name,
            onValueChange = {
              name = it
              if (nameError != null) nameError = null
            },
            label = { Text(stringResource(CommonR.string.input_hint_name)) },
            singleLine = true,
            isError = nameError != null,
            supportingText = nameError?.let { err -> { Text(err) } },
            keyboardOptions = KeyboardOptions(
              capitalization = KeyboardCapitalization.Words,
              imeAction = ImeAction.Next,
            ),
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(8.dp))
        }
      }

      OutlinedTextField(
        value = email,
        onValueChange = {
          email = it
          if (emailError != null) emailError = null
        },
        label = { Text("Email") },
        singleLine = true,
        isError = emailError != null,
        supportingText = emailError?.let { err -> { Text(err) } },
        keyboardOptions = KeyboardOptions(
          keyboardType = KeyboardType.Email,
          imeAction = ImeAction.Next,
        ),
        enabled = !isLoading,
        modifier = Modifier.fillMaxWidth(),
      )

      Spacer(modifier = Modifier.height(8.dp))

      OutlinedTextField(
        value = password,
        onValueChange = {
          password = it
          if (passwordError != null) passwordError = null
        },
        label = { Text("Password") },
        singleLine = true,
        isError = passwordError != null,
        supportingText = passwordError?.let { err -> { Text(err) } },
        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          IconButton(onClick = { passwordVisible = !passwordVisible }) {
            Icon(
              imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
              contentDescription = if (passwordVisible) "Hide password" else "Show password",
            )
          }
        },
        keyboardOptions = KeyboardOptions(
          keyboardType = KeyboardType.Password,
          imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { submitEmailAuth() }),
        enabled = !isLoading,
        modifier = Modifier.fillMaxWidth(),
      )

      if (authMode == AuthMode.SIGN_IN) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          TextButton(
            onClick = {
              resetEmail = email.trim()
              showForgotPasswordDialog = true
            },
            enabled = !isLoading,
          ) {
            Text("Forgot password?")
          }
        }
      } else {
        Spacer(modifier = Modifier.height(12.dp))
      }

      Button(
        onClick = { submitEmailAuth() },
        enabled = !isLoading,
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp),
      ) {
        if (isLoading) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = authMode.label)
      }

      Spacer(modifier = Modifier.height(8.dp))

      TextButton(
        onClick = onContinueAsGuest,
        enabled = !isLoading,
      ) {
        Text("Continue as Guest")
      }

      Spacer(modifier = Modifier.weight(1f, fill = true))
      Spacer(modifier = Modifier.height(16.dp))

      val privacyUrl = stringResource(CommonR.string.url_privacy_policy)
      val linkColor = MaterialTheme.colorScheme.primary
      val policyAnnotatedString = remember(privacyUrl, linkColor) {
        buildAnnotatedString {
          append("By continuing, you agree to our ")
          withLink(
            LinkAnnotation.Url(
              url = privacyUrl,
              styles = TextLinkStyles(
                style = SpanStyle(
                  color = linkColor,
                  textDecoration = TextDecoration.Underline,
                ),
              ),
              linkInteractionListener = { uriHandler.openUri(privacyUrl) },
            ),
          ) {
            append("Terms of Service & Privacy Policy")
          }
          append(".")
        }
      }

      Text(
        text = policyAnnotatedString,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 8.dp),
      )
    }
  }

  if (showForgotPasswordDialog) {
    AlertDialog(
      onDismissRequest = {
        if (!isSendingReset) showForgotPasswordDialog = false
      },
      title = { Text("Reset Password") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Enter your account email to receive a password reset link.",
            style = MaterialTheme.typography.bodyMedium,
          )
          OutlinedTextField(
            value = resetEmail,
            onValueChange = { resetEmail = it },
            label = { Text("Email") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            enabled = !isSendingReset,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        TextButton(
          enabled = !isSendingReset && Patterns.EMAIL_ADDRESS.matcher(resetEmail.trim()).matches(),
          onClick = {
            isSendingReset = true
            coroutineScope.launch {
              try {
                firebaseAuth.sendPasswordResetEmail(resetEmail.trim()).await()
                showForgotPasswordDialog = false
                snackbarHostState.showSnackbar("Password reset email sent")
              } catch (e: Exception) {
                Timber.e(e, "Failed to send password reset email")
                generalError = e.localizedMessage ?: "Failed to send reset email."
                showForgotPasswordDialog = false
              } finally {
                isSendingReset = false
              }
            }
          },
        ) {
          Text(if (isSendingReset) "Sending..." else "Send")
        }
      },
      dismissButton = {
        TextButton(
          enabled = !isSendingReset,
          onClick = { showForgotPasswordDialog = false },
        ) {
          Text(stringResource(android.R.string.cancel))
        }
      },
    )
  }
}
