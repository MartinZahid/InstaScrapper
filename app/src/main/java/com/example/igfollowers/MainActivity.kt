package com.example.igfollowers

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.igfollowers.data.InstagramClient
import com.example.igfollowers.model.ComparisonResult
import com.example.igfollowers.ui.screens.LoginScreen
import com.example.igfollowers.ui.screens.ResultScreen
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val savedCrash = App.prefs.getString("last_crash", null)
        if (savedCrash != null) {
            App.prefs.edit().remove("last_crash").apply()
        }
        val initialCrash = savedCrash

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    App(initialCrash = initialCrash)
                }
            }
        }
    }
}

@Composable
fun App(initialCrash: String?) {
    val client = remember { InstagramClient() }
    val scope = rememberCoroutineScope()

    var isLoggedIn by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(if (initialCrash != null) "Previous crash: $initialCrash" else null) }
    var result by remember { mutableStateOf<ComparisonResult?>(null) }

    val handler = remember {
        CoroutineExceptionHandler { _, e ->
            errorMessage = "CRASH: ${e::class.simpleName}: ${e.message}"
        }
    }

    if (!isLoggedIn) {
        LoginScreen(
            version = BuildConfig.VERSION_NAME,
            onLogin = { username, password ->
                scope.launch(handler) {
                    try {
                        isLoading = true
                        errorMessage = null

                        val loginResult = client.login(username, password)
                        if (loginResult.isSuccess) {
                            isLoggedIn = true
                            client.compare()
                                .onSuccess { result = it }
                                .onFailure { errorMessage = "Error al obtener datos: ${it.message}" }
                        } else {
                            errorMessage = "Error de inicio: ${loginResult.exceptionOrNull()?.message ?: "Credenciales inválidas"}"
                        }
                    } catch (e: Throwable) {
                        errorMessage = "Error inesperado: ${e::class.simpleName}: ${e.message}"
                    }
                    isLoading = false
                }
            },
            isLoading = isLoading,
            errorMessage = errorMessage
        )
    } else {
        ResultScreen(
            version = BuildConfig.VERSION_NAME,
            result = result,
            isLoading = isLoading,
            errorMessage = errorMessage,
            onRetry = {
                scope.launch(handler) {
                    try {
                        isLoading = true
                        errorMessage = null
                        client.compare()
                            .onSuccess { result = it }
                            .onFailure { errorMessage = "Error al obtener datos: ${it.message}" }
                    } catch (e: Throwable) {
                        errorMessage = "Error inesperado: ${e::class.simpleName}: ${e.message}"
                    }
                    isLoading = false
                }
            },
            onLogout = {
                isLoggedIn = false
                result = null
                errorMessage = null
            }
        )
    }
}
