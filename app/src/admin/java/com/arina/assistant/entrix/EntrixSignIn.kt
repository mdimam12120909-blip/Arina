package com.arina.assistant.entrix

import androidx.compose.runtime.Composable
import com.arina.assistant.ui.ArinaEngine

/** Only the Entrix edition has its own sign-in page; here the normal one is used. */
@Composable
fun EntrixSignIn(vm: ArinaEngine) { com.arina.assistant.ui.SignInScreen(vm) }
