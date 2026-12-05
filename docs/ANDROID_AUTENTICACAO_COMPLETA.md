# Autenticação completa Android — projeto descartável

> Atualização de 13/11/2026: a ordem conectada agora é apresentações → boas-vindas → autenticação → perfil → aplicativo. Consulte [ANDROID_ORDEM_ONBOARDING.md](ANDROID_ORDEM_ONBOARDING.md) para persistência, compatibilidade com sessões anteriores e teste seguro em instalação isolada.

## Escopo e diagnóstico

Somente `vqllpgthqkgzmfzsrkku` é aceito pela configuração existente. Nenhuma configuração remota, usuário, tabela, política ou migração foi alterada nesta tarefa. `local.properties` foi preservado. O projeto principal continua proibido.

O código anterior restaurava a sessão criptografada antes de escolher a rota. Uma sessão restaurada com `profiles.name` vazio leva à configuração inicial, que exige o nome. Depois do logout, a rota passa a ser login. Isso explica o comportamento relatado, mas não comprova retroativamente qual sessão estava no celular. A validade dos dados privados continua dependente do servidor/RLS; uma falha de sessão bloqueia o conteúdo, sem fallback para demonstração. O modo mock permanece separado.

## Fluxo implementado

No primeiro acesso sem sessão: três apresentações existentes → boas-vindas → login/cadastro → confirmação quando exigida → sessão → consulta do perfil → configuração apenas se o nome persistido estiver vazio → quatro abas. A conclusão da apresentação é local e não autoriza acesso privado. Uma sessão válida pula as apresentações e a autenticação; o perfil preenchido também pula a configuração inicial.

Cadastro envia `full_name` nos metadados da própria conta Auth. O trigger existente cria o perfil pelo ID, sem copiar os metadados. Por isso o nome é sugerido na configuração inicial e persistido pelo contrato existente de atualização do perfil, já autenticado. Um perfil preenchido e um rascunho digitado não são sobrescritos. Não há inserção manual nem vinculação de identidades por email no Android.

Confirmação e recuperação usam PKCE, estado aleatório e comparação do callback esperado. Verificador e estado ficam criptografados com Android Keystore em armazenamento sem backup, usando chave distinta da sessão existente. Replays, host/caminho/estado incorretos e tokens em fragmentos são rejeitados. Abra o link no mesmo aparelho/instalação que fez a solicitação: outro aparelho não possui o verificador. Uma nova solicitação substitui a anterior. Códigos e senhas não são salvos no estado da interface nem registrados.

A sessão de recuperação não libera as abas. Após definir a nova senha, a sessão local é removida e a interface oferece voltar ao login. O logout mantém a limpeza local mesmo diante de falha de rede; a revogação remota depende da conexão. O armazenamento criptografado de sessão já existente foi preservado.

As telas de autenticação não foram encontradas no Figma Make disponível. Foram acrescentadas telas mínimas de boas-vindas, login, cadastro, confirmação, solicitação de recuperação, nova senha e sucesso, reaproveitando Roboto, cores, botões, cartões e o símbolo de acessibilidade existentes. Não se afirma reprodução pixel a pixel de telas que não existem na referência. As telas principais e a gamificação não foram redesenhadas. O botão Google usa a marca oficial sem recoloração.

## Configuração externa de email — fazer somente após autorização

No painel do **projeto descartável**, conferir Authentication → Providers → Email, cadastro e confirmação de email. Conferir também a política de senhas: o aplicativo valida no mínimo seis caracteres e senhas iguais; o servidor permanece autoridade para exigências adicionais. CAPTCHA obrigatório, se habilitado, exige integração adicional; não o desabilite para contornar testes.

Em Authentication → URL Configuration → Redirect URLs, autorizar os dois callbacks com a query dinâmica de estado:

```text
com.acessamogi.app://auth/confirm?**
com.acessamogi.app://auth/recovery?**
```

O `?` tem significado de um caractere no glob do Supabase; os padrões acima permitem a query dinâmica. O aplicativo exige o endereço e o caminho exatos e valida o estado. Não cadastrar um wildcard geral para todos os aplicativos. Os links efetivos têm `?state=<aleatório>` e recebem o código PKCE no retorno. Não colocar códigos reais em documentação/comandos. Manter os templates de confirmação e recuperação usando `{{ .ConfirmationURL }}`; templates personalizados precisam preservar o fluxo PKCE.

O SMTP padrão é restrito, com limites e destinatários limitados aos membros autorizados da organização. Para usuários reais, configurar SMTP próprio e remetente no painel, sem colocar credenciais SMTP no Android. Email enviado, entrega, expiração e redirecionamento precisam ser testados de verdade; não foram validados remotamente nesta tarefa.

Referências: [redirects](https://supabase.com/docs/guides/auth/redirect-urls), [SMTP](https://supabase.com/docs/guides/auth/auth-smtp), [senhas](https://supabase.com/docs/guides/auth/passwords).

## Google — implementação local pronta, configuração e teste reais pendentes

Foi usado Credential Manager nativo com Google ID token e `signInWith(IDToken)` do mesmo cliente Supabase. Não há WebView, client secret, segundo banco de usuários ou `google-services.json`. O nonce enviado ao Google é SHA-256 hexadecimal; o Supabase recebe o nonce original para validá-lo. Não habilitar “Skip nonce checks”.

1. No Google Cloud Console, escolher o projeto correto e configurar Google Auth Platform (marca, público/consentimento e usuários de teste quando aplicável).
2. Criar/conferir cliente OAuth **Android**, pacote `com.acessamogi.app`, SHA-1 do certificado que assina o APK instalado. Obter o fingerprint público pelo comando abaixo. Uma assinatura diferente exige seu próprio cadastro.
3. Criar/conferir cliente OAuth **Web**, cujo client ID será o audience do token. O ID é público; o client secret fica exclusivamente no painel Supabase quando solicitado.
4. Para a configuração Web do provedor, usar o callback do projeto descartável: `https://vqllpgthqkgzmfzsrkku.supabase.co/auth/v1/callback`. Não inserir URLs do principal. O fluxo nativo implementado recebe o token via Credential Manager e não usa esse callback como deep link Android.
5. Em Authentication → Providers → Google do descartável, configurar os client IDs aceitos conforme o provedor e habilitar Google. Manter as verificações de nonce. Não alterar manualmente as regras de associação de identidades para os testes.
6. Somente depois da configuração, acrescentar localmente os valores públicos abaixo e recompilar. Não substituir as propriedades Supabase já existentes:

```properties
SUPABASE_TEST_GOOGLE_WEB_CLIENT_ID=SEU_CLIENT_ID_WEB.apps.googleusercontent.com
SUPABASE_TEST_GOOGLE_ENABLED=true
```

O placeholder não é uma credencial válida. A flag é falsa por padrão; o botão também exige client ID e Google Play Services disponível. A flag deve ser ativada somente após conferir o provedor: o aplicativo não verifica remotamente se o painel foi configurado. Mesmo habilitado, cancelamentos e falhas são tratados sem inventar sessão. O Supabase valida token, audience e identidade; o cliente não aceita um token simplesmente porque seu JSON foi decodificado.

Fingerprint público observado no `signingReport` local para o APK debug: SHA-1 `61:82:7C:04:C0:68:1C:00:44:DD:F7:81:7A:BB:F6:AB:A1:56:EF:04`. Confirmar novamente se a chave de assinatura mudar. Isso não é senha nem chave privada.

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk-25'
.\gradlew.bat :app:signingReport --console=plain
```

Referências: [Google no Supabase](https://supabase.com/docs/guides/auth/social-sign-in/auth-google), [Credential Manager Android](https://developer.android.com/identity/sign-in/credential-manager-siwg-implementation). Marca: [asset oficial](https://developers.google.com/static/identity/images/g-logo.png).

## Verificação local e celular

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk-25'
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug '-Pkotlin.compiler.execution.strategy=in-process' --max-workers=2 --no-daemon --offline --console=plain
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Não desinstale nem limpe os dados se quiser testar a preservação da sessão anterior. Os testes JVM usam fakes e funções puras: não comprovam envio de email, Google, Android Keystore físico, retorno de links pelo Android nem integração HTTP real.

Nesta máquina, a execução conjunta concluiu os testes e APK, mas a JVM ficou sem memória nativa durante o lint. Para repetir somente lint com menor concorrência, sem mudar `gradle.properties`:

```powershell
.\gradlew.bat :app:lintDebug '-Dorg.gradle.jvmargs=-Xmx1024m -Dfile.encoding=UTF-8' '-Pkotlin.compiler.execution.strategy=in-process' --max-workers=1 --no-daemon --offline --console=plain
```

Após autorização para operações remotas no descartável:

1. Atualizar o APK e abrir pelo ícone. Com sessão e perfil existentes, confirmar acesso direto sem pedir nome outra vez. Com perfil vazio, conferir a configuração inicial.
2. Fazer logout e conferir que as quatro abas e dados anteriores deixam de ser acessíveis. Testar login válido, inválido, sem internet e retomada.
3. Cadastrar uma conta de teste autorizada; testar campos inválidos e senhas diferentes. Quando houver confirmação, abrir o email no mesmo celular e conferir o perfil sugerido e seu salvamento real. Testar link alterado, repetido e expirado sem divulgar o link.
4. Solicitar recuperação e observar a mensagem genérica, inclusive para email inexistente. Abrir link no mesmo celular, definir senha, voltar ao login e testar a nova senha. Reiniciar durante recuperação: as abas devem permanecer bloqueadas. Não usar o token de recuperação para navegar nas telas privadas.
5. Com Google configurado, testar cancelar, entrar com conta autorizada, completar perfil novo e reconhecer perfil existente. Não presumir associação de contas por email: conferir o comportamento e identidade retornados pelo Supabase.
6. Reiniciar/rotacionar, alternar entre duas contas e testar sessão expirada: não devem aparecer dados privados da conta anterior. Validar os fluxos visuais em celular pequeno, teclado aberto e tamanho de fonte ampliado.

Sem migrações e sem mudanças de pontuação, avaliações, histórico, conquistas, Maps, importação ou recompensa de fotos. A configuração de produção/App Links HTTPS verificados, antiabuso/CAPTCHA se necessário e testes reais de provedores permanecem etapas separadas e não autorizadas aqui.

## Arquivos desta implementação

- `auth/`: contratos adicionais, controlador de apresentação, validação de links, codec do fluxo, nonce e Credential Manager.
- `data/supabase/`: ampliação do repositório Auth, configuração PKCE e armazenamento criptografado do fluxo.
- `ui/auth/AuthEntryScreen.kt` e `res/drawable/google_g.png`: interface e marca Google.
- `AcessaMogiApplication.kt`, `MainActivity.kt`, manifest e Gradle: composição, callbacks e dependências.
- `ConnectedRoute.kt`, `SetupViewModel.kt`, `AuthTestActivity.kt`: entrada visual, sugestão isolada de nome e compatibilidade dos estados.
- `AuthAccountTest.kt`: regressões offline complementares à suíte existente.

Inventário (caminhos sob `app/src/main/java/com/acessamogi/app/`, salvo indicação):

```text
auth/AuthRepository.kt
auth/AccountAuthRepository.kt
auth/AuthLinks.kt
auth/AuthFlowCodec.kt
auth/AuthFlowController.kt
auth/GoogleNonce.kt
auth/NativeGoogleAuth.kt
data/supabase/SupabaseClientFactory.kt
data/supabase/SupabaseAuthRepository.kt
data/supabase/KeystoreAuthFlowStorage.kt
AcessaMogiApplication.kt
MainActivity.kt
ui/auth/AuthEntryScreen.kt
ui/main/ConnectedRoute.kt
ui/setup/SetupViewModel.kt
app/src/debug/java/com/acessamogi/app/AuthTestActivity.kt
app/src/main/AndroidManifest.xml
app/src/main/res/drawable/google_g.png
app/build.gradle.kts
app/src/test/java/com/acessamogi/app/AuthAccountTest.kt
app/src/testDebug/java/com/acessamogi/app/LauncherManifestTest.kt
docs/ANDROID_AUTENTICACAO_COMPLETA.md
docs/ANDROID_SUPABASE_ETAPA_1.md
docs/ANDROID_SUPABASE_ETAPA_2.md
docs/ANDROID_NAVEGACAO_INICIAL.md
```

Resultado JVM confirmado nos XMLs da execução local: **147 testes, zero falhas, zero ignorados** (107 existentes e 40 regressões adicionais, incluindo manifesto). A compilação do APK debug concluiu. A repetição isolada de `lintDebug`, concluída em 13/11/2026, terminou com **BUILD SUCCESSFUL: zero erros e 42 avisos**. A execução conjunta anterior falhou por falta de memória nativa, depois de concluir testes e APK. Nenhum resultado desta seção representa teste HTTP remoto ou teste em celular.

São sete avisos adicionais sobre as novas dependências fora do catálogo (quatro), localização do bitmap Google, sugestão de extensão KTX nas preferências e tratamento explícito de `NoCredentialException`. A ausência de credencial já é coberta pelo `catch GetCredentialException` e retorna falha segura, sem trocar token ou criar sessão; o lint recomenda capturá-la pelo tipo específico. Não foram adicionadas supressões. Os avisos não foram considerados validação de comportamento em dispositivo.

Os testes adicionais verificam campos do cadastro, login e erro, mensagem de confirmação/recuperação, redefinição na apresentação, estado de recuperação restaurado sem acesso privado, links adulterados/repetidos e nonce Google, cancelamento sem troca de token, envio do nonce original, duplo clique, falha de rede, expiração e isolamento da sugestão de nome. As suítes existentes continuam cobrindo restauração, logout, troca de usuário, perfil completo/incompleto, persistência pelo contrato do repositório e proteção das quatro abas. A autenticação criptográfica do ID token é responsabilidade do Supabase e não foi simulada como comprovação de validação real.
