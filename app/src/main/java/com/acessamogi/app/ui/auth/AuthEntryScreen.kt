package com.acessamogi.app.ui.auth

import android.content.MutableContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import com.acessamogi.app.R
import com.acessamogi.app.auth.*
import com.acessamogi.app.ui.setup.MogiButton
import com.acessamogi.app.ui.setup.MogiIcon
import com.acessamogi.app.ui.theme.MogiColors

@Composable
fun AuthEntryScreen(controller: AuthFlowController, google: NativeGoogleAuth,
                    externalFailure: AuthFailure?=null, externalBusy: Boolean=false) {
    val state by controller.state.collectAsState()
    val context=LocalContext.current
    val credentialContext=remember { MutableContextWrapper(context) }
    DisposableEffect(context) {
        credentialContext.baseContext=context
        onDispose { credentialContext.baseContext=context.applicationContext }
    }
    val enabled=!state.busy && !externalBusy
    var name by remember(state.screen) { mutableStateOf("") }
    var email by remember(state.screen) { mutableStateOf("") }
    var password by remember(state.screen) { mutableStateOf("") }
    var confirmation by remember(state.screen) { mutableStateOf("") }
    BackHandler(enabled=enabled && state.screen !in setOf(AuthScreen.WELCOME,AuthScreen.LOGIN,AuthScreen.RESET)) {
        controller.show(AuthScreen.LOGIN)
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(MogiColors.PaleBlue,Color.White,Color.White))).safeDrawingPadding().imePadding()
        .verticalScroll(rememberScrollState()).padding(horizontal=24.dp,vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.size(80.dp).background(MogiColors.Blue,CircleShape),contentAlignment=Alignment.Center) {
            MogiIcon(R.drawable.ic_mogi_accessibility,Color.White,44.dp)
        }
        Text("Acessa Mogi",style=MaterialTheme.typography.headlineMedium,color=MogiColors.DeepBlue,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=16.dp))
        Text("Comunidade inclusiva",style=MaterialTheme.typography.bodyMedium,color=MogiColors.SecondaryText,modifier=Modifier.padding(top=4.dp,bottom=24.dp))
        Column(Modifier.widthIn(max=480.dp).fillMaxWidth().background(Color.White,RoundedCornerShape(24.dp)).padding(20.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(when(state.screen) {
                AuthScreen.WELCOME -> "Uma cidade mais acessível começa com você"
                AuthScreen.LOGIN -> "Bem-vindo de volta"
                AuthScreen.REGISTER -> "Criar sua conta"
                AuthScreen.CONFIRM -> "Confira seu email"
                AuthScreen.FORGOT -> "Esqueci minha senha"
                AuthScreen.RECOVERY_SENT -> "Confira sua caixa de entrada"
                AuthScreen.RESET -> "Definir nova senha"
                AuthScreen.RESET_DONE -> "Senha alterada"
            },style=MaterialTheme.typography.titleLarge,color=MogiColors.Text,fontWeight=FontWeight.Bold)
            when(state.screen) {
                AuthScreen.WELCOME -> {
                    Text("Juntos tornamos Mogi das Cruzes uma cidade mais acessível. Cada avaliação faz a diferença.",color=MogiColors.SecondaryText)
                    MogiButton("Entrar",{controller.show(AuthScreen.LOGIN)},Modifier.fillMaxWidth(),enabled=enabled)
                    MogiButton("Criar conta",{controller.show(AuthScreen.REGISTER)},Modifier.fillMaxWidth(),enabled=enabled,
                        color=MogiColors.PaleBlue,textColor=MogiColors.Blue,showArrow=false)
                }
                AuthScreen.LOGIN -> {
                    EmailField(email,{email=it},enabled)
                    PasswordField("Senha",password,{password=it},enabled)
                    TextButton(onClick={password="";controller.show(AuthScreen.FORGOT)},enabled=enabled) { Text("Esqueci minha senha") }
                    MogiButton("Entrar",{controller.login(email,password);password=""},Modifier.fillMaxWidth(),enabled=enabled,showArrow=false)
                    if(google.available(context)) OutlinedButton(onClick={password="";controller.google { google.request(credentialContext) }},
                        enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=56.dp),shape=CircleShape) {
                        Image(painterResource(R.drawable.google_g),null,Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp)); Text("Continuar com Google",color=MogiColors.Text)
                    }
                    TextButton(onClick={password="";controller.show(AuthScreen.REGISTER)},enabled=enabled) { Text("Criar conta") }
                }
                AuthScreen.REGISTER -> {
                    OutlinedTextField(name,{name=it},label={Text("Nome completo")},enabled=enabled,singleLine=true,modifier=Modifier.fillMaxWidth(),
                        keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Words))
                    EmailField(email,{email=it},enabled)
                    PasswordField("Senha",password,{password=it},enabled)
                    PasswordField("Confirmar senha",confirmation,{confirmation=it},enabled)
                    Text("Use pelo menos 6 caracteres. As senhas devem coincidir.",style=MaterialTheme.typography.bodySmall,color=MogiColors.SecondaryText)
                    MogiButton("Criar conta",{controller.register(name,email,password,confirmation);password="";confirmation=""},Modifier.fillMaxWidth(),enabled=enabled,showArrow=false)
                    TextButton(onClick={password="";confirmation="";controller.show(AuthScreen.LOGIN)},enabled=enabled) { Text("Já tenho conta. Entrar") }
                }
                AuthScreen.CONFIRM -> {
                    Text("Se for possível prosseguir com esses dados, você receberá as orientações por email. Abra o link mais recente neste dispositivo. Se já tem uma conta, entre normalmente.",color=MogiColors.SecondaryText)
                    MogiButton("Ir para o login",{controller.show(AuthScreen.LOGIN)},Modifier.fillMaxWidth(),enabled=enabled,showArrow=false)
                }
                AuthScreen.FORGOT -> {
                    Text("Informe seu email para receber as orientações de recuperação.",color=MogiColors.SecondaryText)
                    EmailField(email,{email=it},enabled)
                    MogiButton("Enviar orientações",{controller.recover(email)},Modifier.fillMaxWidth(),enabled=enabled,showArrow=false)
                    TextButton(onClick={controller.show(AuthScreen.LOGIN)},enabled=enabled) { Text("Voltar ao login") }
                }
                AuthScreen.RECOVERY_SENT -> {
                    Text("Se houver uma conta elegível para esse email, você receberá as orientações. Use o link mais recente neste dispositivo.",color=MogiColors.SecondaryText)
                    TextButton(onClick={controller.show(AuthScreen.FORGOT)},enabled=enabled) { Text("Solicitar outro email") }
                    TextButton(onClick={controller.show(AuthScreen.LOGIN)},enabled=enabled) { Text("Voltar ao login") }
                }
                AuthScreen.RESET -> {
                    PasswordField("Nova senha",password,{password=it},enabled)
                    PasswordField("Confirmar nova senha",confirmation,{confirmation=it},enabled)
                    MogiButton("Salvar nova senha",{controller.replacePassword(password,confirmation);password="";confirmation=""},Modifier.fillMaxWidth(),enabled=enabled,showArrow=false)
                    TextButton(onClick={password="";confirmation="";controller.show(AuthScreen.FORGOT)},enabled=enabled) { Text("Solicitar outro link") }
                }
                AuthScreen.RESET_DONE -> {
                    Text("Sua senha foi alterada. Entre novamente para continuar.",color=MogiColors.SecondaryText)
                    MogiButton("Entrar",{controller.show(AuthScreen.LOGIN)},Modifier.fillMaxWidth(),enabled=enabled,showArrow=false)
                }
            }
            if(state.busy || externalBusy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Aguarde…",style=MaterialTheme.typography.bodySmall,color=MogiColors.SecondaryText)
            }
            (state.failure ?: externalFailure)?.let { failure ->
                Text(authMessage(failure),color=if(failure==AuthFailure.CANCELLED) MogiColors.SecondaryText else MogiColors.Red,
                    style=MaterialTheme.typography.bodyMedium,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite })
            }
        }
    }
}

@Composable
private fun EmailField(value: String,onChange: (String)->Unit,enabled: Boolean) {
    OutlinedTextField(value,onChange,label={Text("Email")},enabled=enabled,singleLine=true,modifier=Modifier.fillMaxWidth(),
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email))
}
@Composable
private fun PasswordField(label: String,value: String,onChange: (String)->Unit,enabled: Boolean) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(value,onChange,label={Text(label)},enabled=enabled,singleLine=true,modifier=Modifier.fillMaxWidth(),
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),
        visualTransformation=if(visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon={IconButton(onClick={visible=!visible},enabled=enabled) {
            Text(if(visible) "Ocultar" else "Mostrar",style=MaterialTheme.typography.labelSmall,color=MogiColors.Blue)
        }})
}
private fun authMessage(reason: AuthFailure): String = when(reason) {
    AuthFailure.INVALID_INPUT -> "Confira os campos: informe email válido, nome e senhas coincidentes quando solicitados."
    AuthFailure.INVALID_CREDENTIALS -> "Não foi possível entrar. Confira seu email e sua senha."
    AuthFailure.EMAIL_NOT_CONFIRMED -> "Confirme seu email pelo link recebido e tente entrar novamente."
    AuthFailure.RATE_LIMITED -> "Muitas tentativas. Aguarde antes de tentar novamente."
    AuthFailure.NETWORK -> "Não foi possível confirmar a operação. Verifique sua conexão e tente novamente."
    AuthFailure.SERVER -> "Serviço temporariamente indisponível. Tente mais tarde."
    AuthFailure.SESSION_REQUIRED -> "Sua sessão expirou. Entre novamente ou solicite outro link de recuperação."
    AuthFailure.PASSWORD_POLICY -> "A senha não atende à política de segurança. Escolha uma senha diferente e mais forte."
    AuthFailure.LINK_INVALID -> "Link inválido, expirado ou já utilizado. Solicite outro email neste dispositivo."
    AuthFailure.GOOGLE_UNAVAILABLE -> "Não foi possível entrar com Google. Tente novamente ou use email e senha."
    AuthFailure.CANCELLED -> "Login com Google cancelado. Você pode continuar com email e senha."
    AuthFailure.STORAGE_OR_UNEXPECTED -> "Não foi possível concluir a operação com segurança. Tente novamente."
}
