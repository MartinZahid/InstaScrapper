package com.example.igfollowers

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import com.example.igfollowers.data.InstagramClient
import com.example.igfollowers.model.ComparisonResult
import com.example.igfollowers.ui.screens.LoginScreen
import com.example.igfollowers.ui.screens.ResultScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface {
                    App()
                }
            }
        }
    }
}

@Composable
fun App() {
    val client = remember { InstagramClient() }
    val scope = rememberCoroutineScope()

    var isLoggedIn by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<ComparisonResult?>(null) }

    if (!isLoggedIn) {
        LoginScreen(
            version = BuildConfig.VERSION_NAME,
            onLogin = { username, password ->
                scope.launch {
                    isLoading = true
                    errorMessage = null
                    try {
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
                scope.launch {
                    isLoading = true
                    errorMessage = null
                    client.compare()
                        .onSuccess { result = it }
                        .onFailure { errorMessage = "Error al obtener datos: ${it.message}" }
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
