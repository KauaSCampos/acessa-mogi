> Atualização: a autenticação visual completa, PKCE e preparação Google estão documentados em [ANDROID_AUTENTICACAO_COMPLETA.md](ANDROID_AUTENTICACAO_COMPLETA.md). Este documento preserva o contexto da etapa anterior.

# Android + Supabase — Etapa 1: conexão e autenticação

Atualização de navegação em 12/11/2026: o launcher foi unificado na MainActivity. Com a Etapa 2 ativa, aberturas da antiga AuthTestActivity encaminham ao aplicativo principal. Veja [correção da navegação inicial](ANDROID_NAVEGACAO_INICIAL.md). A infraestrutura e os resultados históricos desta etapa permanecem abaixo.

## Escopo

Cliente `supabase-kt` Auth 3.2.2 e engine Ktor/OkHttp 3.2.2, compatíveis com o Kotlin 2.2.10 do projeto. Apenas login por email/senha, consulta do próprio usuário, renovação e logout. Não cria contas, grava perfis, importa estabelecimentos, altera banco ou concede pontos. Nenhuma chamada Supabase foi executada na preparação desta etapa.

O destino é fixo: `https://vqllpgthqkgzmfzsrkku.supabase.co`. Não existe configuração de URL para apontar ao principal. O interceptor recusa outros hosts, portas e HTTP, e os redirects estão desabilitados. A autenticação só pode ser habilitada na variante **debug**. O APK release mantém o recurso desabilitado e não inclui a tela de diagnóstico.

As telas originais, o onboarding, os modelos e o MockRepository não foram alterados. Entrar na tela de diagnóstico não autentica os dados demonstrativos nem transforma contribuições locais em contribuições do servidor.

## Configuração local

1. Abra o projeto no Android Studio.
2. No painel **do projeto descartável `vqllpgthqkgzmfzsrkku`**, copie somente a chave **publishable** (`sb_publishable_...`). Não use `sb_secret_...`, `service_role`, JWT administrativo ou senha do banco. Nesta etapa são aceitas apenas chaves publishable modernas.
3. Acrescente ao `local.properties` na raiz, preservando o `sdk.dir` existente:

```properties
SUPABASE_TEST_AUTH_ENABLED=true
SUPABASE_TEST_PUBLISHABLE_KEY=COLE_AQUI_SOMENTE_A_CHAVE_SB_PUBLISHABLE_DO_DESCARTAVEL
```

O placeholder precisa ser substituído antes da compilação. Sem essas propriedades a infraestrutura fica desligada; uma chave de tipo incorreto interrompe o build com mensagem sem revelar seu conteúdo. `local.properties` já está no `.gitignore`. Não o envie ao repositório. A chave publishable é pública e pode ser extraída do APK: a proteção dos dados continua dependendo de Auth, RLS e grants do servidor. Por ser opaca, o vínculo da chave moderna com o projeto não pode ser comprovado apenas pelo seu formato; copie-a do projeto correto. O endereço fixo impede o envio ao principal mesmo se a configuração da chave estiver incorreta.

4. Use uma conta de teste com email confirmado no **descartável**. Se não houver uma, crie-a manualmente em **Authentication > Users > Add user**, conferindo antes a referência do projeto e confirmando o email para o teste. As contas da suíte HTTP foram limpas e não devem ser reutilizadas pelo manifesto. O aplicativo não tem criação/confirmação de conta nesta etapa. Não coloque email/senha em propriedades, código ou comandos de build. Essa conta manual não pertence aos manifestos HTTP antigos; sua eventual remoção deverá ser feita separadamente, por identificação explícita.
5. Sincronize o Gradle, selecione `debug` e compile/instale no celular. Alterar `local.properties` exige recompilação.

## Teste manual no celular (gera chamadas reais somente quando você o executar)

O APK debug passa a ter somente o ícone **Acessa Mogi**. Para repetir isoladamente o diagnóstico desta etapa, use `SUPABASE_TEST_DATA_ENABLED=false`, recompile e escolha explicitamente `AuthTestActivity` em uma configuração de execução do Android Studio. Com `SUPABASE_TEST_DATA_ENABLED=true`, essa Activity encaminha para a MainActivity, que faz login e abre as abas reais. O diagnóstico inexiste no release.

1. Abra **Auth teste** e confira a referência do projeto exibida.
2. Informe email/senha da conta de teste e toque **Entrar**. A senha é apagada do campo após o envio, não é salva em estado de restauração nem em disco.
3. Use **Verificar usuário no servidor**. Sucesso indica que o Auth respondeu à consulta autenticada; apenas “sessão carregada” não comprova uma chamada real.
4. Use **Renovar sessão** e depois verifique o usuário novamente. Tokens não são exibidos.
5. Feche/force a parada e reabra a tela: a sessão deve ser recuperada do armazenamento criptografado. Verifique novamente o usuário no servidor.
6. Toque **Sair**, reabra a tela e confira “Sem sessão”. A sessão local é removida mesmo se a tentativa de logout remoto falhar; nesse caso o resultado não afirma revogação remota. Access JWTs já emitidos podem continuar válidos até expirar.
7. Confira rejeição de senha incorreta e comportamento sem conexão. Sem rede, renovação e consulta não devem indicar sucesso. Não faça muitas tentativas seguidas; respeite o rate limit do Auth.

O app principal deve continuar igual ao protótipo, com dados mock. Não use pontos, histórico ou perfil das telas principais para avaliar este teste de autenticação.

## Arquitetura e sessão

- `AuthRepository` é o contrato da aplicação; expõe operações, categorias de erro e estados sem tokens.
- `SupabaseAuthRepository` adapta o SDK e serializa operações explícitas para evitar envio duplicado. Cancelamentos são propagados. Erros brutos do SDK não são encaminhados à UI: podem conter cabeçalhos de autenticação.
- `SupabaseClientFactory` centraliza transporte HTTPS, allowlist, SDK sem logs e Auth com renovação automática e integração com o ciclo de vida Android.
- `KeystoreSessionManager` usa AES-256-GCM autenticado, IV aleatório e chave não exportável do Android Keystore. Apenas a sessão criptografada é salva em `noBackupFilesDir`, fora do backup/transferência. A senha nunca é persistida. Arquivo corrompido ou chave indisponível por erro criptográfico descarta a sessão; exige novo login.
- `AcessaMogiApplication` oferece o repositório por inicialização lazy. Abrir apenas o app principal não inicializa o cliente nem faz chamadas Auth.
- O ViewModel de diagnóstico preserva a operação em rotação e impede cliques duplicados. A tela não usa `rememberSaveable` para credenciais e bloqueia captura de tela.

## Verificações locais

Na raiz, usando o JDK configurado para o projeto:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --console=plain
```

Os testes novos são locais: validam destino fixo, recusa de credenciais inadequadas, criptografia/autenticidade do arquivo, categorias de erro e o adaptador de diagnóstico com repositório fake. Não comprovam Android Keystore no dispositivo, tráfego HTTP real, persistência após morte do processo ou expiração natural de JWT. Esses itens exigem validação posterior no celular e no descartável. Nenhum teste local usa credenciais reais ou acessa Supabase.

Os testes JVM antigos que criam `MainViewModel` receberam apenas a regra `MainDispatcherRule`: ela instala e remove um dispatcher local por teste, pois `kotlinx-coroutines-test` exige essa configuração onde não existe Looper Android. As assertions originais foram preservadas. Se o daemon Kotlin não iniciar no ambiente local, é possível acrescentar `'-Pkotlin.compiler.execution.strategy=in-process' --max-workers=2` ao comando Gradle, sem alterar as propriedades versionadas. O critério JVM existente em `gradle/gradle-daemon-jvm.properties` continua determinando a JVM do daemon Gradle.

Os quatro bloqueios HTTP anteriores continuam pendentes: verificador real de imagens, concorrência da recompensa de fotos e JWT assinado naturalmente expirado. Nenhuma regra de gamificação foi alterada. Persistência do perfil/necessidades, migração dos dados mock e navegação definitiva de login pertencem às próximas etapas, ainda não autorizadas.

## Resultado local desta implementação

Em 07/11/2026, o comando de verificação com `'-Pkotlin.compiler.execution.strategy=in-process' --max-workers=2 --no-daemon` terminou com **BUILD SUCCESSFUL**: **59 testes JVM aprovados (48 existentes + 11 novos), zero falhas e zero erros**, `assembleDebug` e `lintDebug` concluídos. O APK está em `app/build/outputs/apk/debug/app-debug.apk`. Os relatórios estão em `app/build/reports/tests/testDebugUnitTest/index.html` e `app/build/reports/lint-results-debug.html`.

Antes do resultado final foram corrigidos o opt-in temporal exigido no teste de serialização do SDK e a configuração de Main dispatcher dos testes JVM. Não foram alteradas assertions de negócio para obter aprovação. Nenhuma chamada ao projeto descartável ou principal foi feita, e o login no celular continua pendente de configuração e execução manual.

## Arquivos desta etapa

| Área | Arquivos criados ou modificados |
| --- | --- |
| Build/permissões | `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/src/main/AndroidManifest.xml` |
| Composição | `app/src/main/java/com/acessamogi/app/AcessaMogiApplication.kt` |
| Contrato | `app/src/main/java/com/acessamogi/app/auth/AuthRepository.kt` |
| SDK/transporte/sessão | Em `app/src/main/java/com/acessamogi/app/data/supabase/`: `DisposableSupabaseConfig.kt`, `SupabaseClientFactory.kt`, `SupabaseAuthRepository.kt`, `KeystoreSessionManager.kt`, `SessionCipher.kt` |
| Diagnóstico debug | `app/src/debug/AndroidManifest.xml`, `app/src/debug/java/com/acessamogi/app/AuthTestActivity.kt`, `app/src/debug/java/com/acessamogi/app/AuthTestViewModel.kt` |
| Testes novos | `app/src/testDebug/java/com/acessamogi/app/SupabaseAuthInfrastructureTest.kt`, `app/src/test/java/com/acessamogi/app/MainDispatcherRule.kt` |
| Configuração dos testes existentes | Em `app/src/test/java/com/acessamogi/app/`: `AccessibilityChecklistTest.kt`, `EstablishmentNavigationTest.kt`, `MainViewModelTest.kt`, `PhotoFlowTest.kt` |
| Guia | `docs/ANDROID_SUPABASE_ETAPA_1.md` |

Referências do SDK: [instalação Kotlin](https://supabase.com/docs/reference/kotlin/installing), [contrato SessionManager 3.2.2](https://github.com/supabase/supabase-kt/blob/3.2.2/Auth/src/commonMain/kotlin/io/github/jan/supabase/auth/SessionManager.kt), [configuração Auth 3.2.2](https://github.com/supabase/supabase-kt/blob/3.2.2/Auth/src/commonMain/kotlin/io/github/jan/supabase/auth/AuthConfig.kt).
