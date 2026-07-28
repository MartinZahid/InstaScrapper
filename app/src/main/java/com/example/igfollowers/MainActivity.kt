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
            onLogin = { username, password ->
                scope.launch {
                    isLoading = true
                    errorMessage = null
                    val loginResult = client.login(username, password)
                    isLoading = false
                    if (loginResult.isSuccess) {
                        isLoggedIn = true
                        fetchData(client, scope, { isLoading = it }, { errorMessage = it }, { result = it })
                    } else {
                        errorMessage = "Error: ${loginResult.exceptionOrNull()?.message ?: "Credenciales inválidas"}"
                    }
                }
            },
            isLoading = isLoading,
            errorMessage = errorMessage
        )
    } else {
        ResultScreen(
            result = result,
            isLoading = isLoading,
            errorMessage = errorMessage,
            onRetry = {
                fetchData(client, scope, { isLoading = it }, { errorMessage = it }, { result = it })
            },
            onLogout = {
                isLoggedIn = false
                result = null
                errorMessage = null
            }
        )
    }
}

private fun fetchData(
    client: InstagramClient,
    scope: kotlinx.coroutines.CoroutineScope,
    setLoading: (Boolean) -> Unit,
    setError: (String?) -> Unit,
    setResult: (ComparisonResult?) -> Unit
) {
    scope.launch {
        setLoading(true)
        setError(null)
        when (val compareResult = client.compare()) {
            is kotlin.Result.Failure -> {
                setError("Error al obtener datos: ${compareResult.exceptionOrNull()?.message}")
            }
            is kotlin.Result.Success -> {
                setResult(compareResult.getOrNull())
            }
        }
        setLoading(false)
    }
}
