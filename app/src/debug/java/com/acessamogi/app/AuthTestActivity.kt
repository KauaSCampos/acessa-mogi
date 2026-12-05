package com.acessamogi.app

import android.os.Bundle
import android.content.Intent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.acessamogi.app.auth.AuthFailure
import com.acessamogi.app.auth.AuthResult
import com.acessamogi.app.auth.AuthState
import com.acessamogi.app.data.supabase.DisposableSupabaseConfig
import com.acessamogi.app.ui.theme.AcessaMogiTheme
import com.acessamogi.app.navigation.StartupPolicy

// Explicit diagnostic only. Legacy shortcuts must not trap the connected app here.
class AuthTestActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if(StartupPolicy.forwardDiagnosticToMain(BuildConfig.DEBUG,BuildConfig.SUPABASE_TEST_DATA_ENABLED)) {
            startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val vm = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val repo = try { (application as AcessaMogiApplication).authRepository } catch (_: Exception) { null }
                return AuthTestViewModel(repo) as T
            }
        })[AuthTestViewModel::class.java]
        setContent {
            AcessaMogiTheme {
                var email by remember { mutableStateOf("") }
                var password by remember { mutableStateOf("") }
                Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()
                    .verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Autenticação — ambiente descartável")
                    Text(DisposableSupabaseConfig.PROJECT_REF)
                    Text(if (!vm.configured) "Configure e habilite a chave pública em local.properties e recompile."
                    else when(vm.state) {
                        AuthState.Initializing -> "Carregando sessão…"
                        AuthState.SignedOut -> "Sem sessão"
                        is AuthState.SignedIn -> "Sessão carregada. Use Verificar usuário para consultar o servidor."
                        AuthState.RefreshUnavailable -> "Renovação indisponível. Verifique a conexão."
                        is AuthState.PasswordRecovery -> "Redefina a senha no aplicativo principal."
                    })
                    val enabled = vm.configured && !vm.busy && vm.state != AuthState.Initializing
                    OutlinedTextField(email, { email = it }, label = { Text("Email de teste") },
                        enabled = enabled, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                    OutlinedTextField(password, { password = it }, label = { Text("Senha") },
                        enabled = enabled, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    Button(onClick = { vm.signIn(email, password); password = "" },
                        enabled = enabled && email.isNotBlank() && password.isNotEmpty()) { Text("Entrar") }
                    Button(onClick = vm::verifyUser, enabled = enabled) { Text("Verificar usuário no servidor") }
                    Button(onClick = vm::refresh, enabled = enabled) { Text("Renovar sessão") }
                    Button(onClick = { password = ""; vm.signOut() }, enabled = enabled) { Text("Sair") }
                    vm.result?.let { result -> Text(when(result) {
                        AuthResult.Success -> "Operação concluída."
                        is AuthResult.Failure -> when(result.reason) {
                            AuthFailure.INVALID_INPUT -> "Informe email e senha."
                            AuthFailure.INVALID_CREDENTIALS -> "Email ou senha inválidos."
                            AuthFailure.EMAIL_NOT_CONFIRMED -> "Confirme o email antes de entrar."
                            AuthFailure.RATE_LIMITED -> "Limite de tentativas. Aguarde antes de repetir."
                            AuthFailure.NETWORK -> "Sem conexão. No logout, a sessão local é removida; a revogação remota não foi confirmada."
                            AuthFailure.SERVER -> "Serviço indisponível. Tente novamente mais tarde."
                            AuthFailure.SESSION_REQUIRED -> "Entre novamente para continuar."
                            AuthFailure.STORAGE_OR_UNEXPECTED -> "Não foi possível concluir a operação com segurança."
                            else -> "Não foi possível concluir a autenticação."
                        }
                    }) }
                    Text("Os dados das telas principais continuam demonstrativos. Esta tela testa somente autenticação.")
                }
            }
        }
    }
}
