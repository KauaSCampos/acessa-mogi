# Ordem do onboarding e autenticação — 13/11/2026

## Comportamento

No modo conectado, uma instalação nova sem sessão mostra as **três telas originais do Figma**, antes de qualquer cadastro/login. Concluir a terceira tela ou usar Pular registra a conclusão e abre as boas-vindas com Entrar e Criar conta. A autenticação continua sendo exigida para consultar/salvar o perfil e abrir as quatro abas.

Depois da autenticação, o contrato existente determina se o perfil foi concluído pelo nome persistido no servidor. Perfil incompleto começa diretamente na tela de nome e segue para as necessidades; perfil completo abre o aplicativo. Não foi inventada uma nova obrigatoriedade de selecionar necessidades: o contrato e os controles originais permanecem iguais.

| Situação | Destino |
| --- | --- |
| Inicializando/restaurando sessão | Carregamento, antes de decidir a rota |
| Instalação nova, sem sessão e sem conclusão | Apresentações 1 → 2 → 3 → boas-vindas |
| Apresentação pulada | Boas-vindas, com conclusão registrada |
| Sem sessão e apresentação concluída | Autenticação, sem repetir apresentações |
| Sessão restaurada, perfil incompleto | Nome e necessidades |
| Sessão restaurada, perfil completo | Quatro abas |
| Logout ou sessão expirada depois de uso | Autenticação, sem repetir apresentações |
| Link de recuperação | Fluxo existente de redefinição, sem liberar as abas |

## Persistência e atualização

O marcador `onboarding-complete.v1` fica em `Context.noBackupFilesDir`, separado dos arquivos e chaves da sessão. A gravação é atômica; em caso de erro, a apresentação não finge ter sido concluída e oferece nova tentativa pelos mesmos botões. O índice da apresentação permanece durante recriações da Activity na mesma execução; se o processo morrer antes da conclusão, a apresentação ainda não concluída pode começar novamente no primeiro slide.

Para compatibilidade com instalações já utilizadas antes deste marcador, o indicador local existente `auth-ui/entered` também é reconhecido. Uma sessão autenticada ou de recuperação dispensa a apresentação e registra sua conclusão. Nada apaga, revoga ou substitui sessões na atualização. O indicador não é prova de autenticação e nunca libera conteúdo privado.

O pequeno arquivo de preferências de apresentação `auth-ui.xml` foi excluído de novos backups e transferências, para não transportar esse indicador para outra instalação. Isso não apaga as preferências atuais nem modifica o armazenamento de sessão. Um backup antigo anterior a esta correção que já contenha `entered` pode ser reconhecido como uso anterior; para comprovar primeiro acesso, use uma instalação isolada sem restauração de backup.

O modo MockRepository continua separado, com seu fluxo de demonstração anterior. A correção atua na navegação conectada e não inicializa o Supabase no mock. Nenhuma regra de avaliação, pontuação, conquista ou seleção de perfil foi modificada. Nenhuma operação remota ou alteração SQL foi executada.

## Arquivos alterados

- `app/src/main/java/com/acessamogi/app/navigation/OnboardingController.kt`: decisão, progresso e conclusão independentes de conta.
- `app/src/main/java/com/acessamogi/app/navigation/InstallationOnboardingStore.kt`: marcador local e compatibilidade com instalações anteriores.
- `app/src/main/java/com/acessamogi/app/AcessaMogiApplication.kt`: uma instância de apresentação por processo.
- `app/src/main/java/com/acessamogi/app/ui/main/ConnectedRoute.kt`: apresentação antes da autenticação e remoção da apresentação depois dela.
- `app/src/main/res/xml/backup_rules.xml` e `data_extraction_rules.xml`: isolamento do indicador de apresentação entre instalações.
- `app/src/test/java/com/acessamogi/app/OnboardingOrderTest.kt`: regressões offline.
- Este guia, `ANDROID_AUTENTICACAO_COMPLETA.md` e `ANDROID_NAVEGACAO_INICIAL.md`: atualização do fluxo documentado.

`OnboardingScreen.kt`, suas ilustrações, textos, cores e animações entre slides não foram modificados. O login, cadastro, recuperação, contrato do perfil e as quatro abas também não foram redesenhados. A transição para autenticação reaproveita o padrão existente de entrada horizontal de 300 ms e saída de 200 ms.

## Como testar sem comprometer o celular atual

### Atualização e usuários existentes

1. No celular atual, instalar o novo `app/build/outputs/apk/debug/app-debug.apk` como **atualização**. Não desinstalar, limpar armazenamento/dados, executar `pm clear` nem remover contas.
2. Abrir pelo ícone. Com sessão e perfil preenchidos, deve abrir diretamente as quatro abas. Com perfil incompleto, deve pedir nome/necessidades sem as apresentações.
3. Fazer logout somente se quiser validar esse caso: ele remove a sessão local por definição. Confirmar que volta à autenticação sem repetir apresentações. Não é necessário fazer logout para verificar a atualização com sessão preservada.

### Primeiro acesso isolado

A forma mais segura é usar **um emulador Android novo**, sem restaurar backup, ou outro aparelho de testes. Cada aparelho/emulador tem armazenamento e Keystore próprios. Não é preciso apagar ou alterar qualquer dado no celular atual, nem criar um novo applicationId/cliente OAuth.

1. Criar um dispositivo virtual separado no Android Studio, com Android 8/API 26 ou superior, sem importar backup. Não usar Wipe Data no celular ou no emulador que contém uma sessão a preservar.
2. Instalar o mesmo APK apenas nesse emulador. Se usar ADB, listar os dispositivos e selecionar explicitamente o serial do emulador:

```powershell
adb devices -l
$emulador='emulator-5554' # substituir pelo serial real do NOVO emulador listado
if ($emulador -notmatch '^emulator-\d+$') { throw 'Selecione explicitamente um emulador.' }
adb -s $emulador install -r '.\app\build\outputs\apk\debug\app-debug.apk'
```

3. Abrir o app pelo ícone no emulador. Conferir os três slides e concluir: devem aparecer as boas-vindas, com Entrar e Criar conta. Antes disso, nenhum cadastro é exigido. Esse trecho pode ser verificado sem criar conta e sem rede.
4. Fechar e reabrir: as apresentações não devem reaparecer, mesmo sem login. Verificar que Entrar e Criar conta abrem seus formulários existentes.
5. Para testar Pular desde uma instalação limpa, usar **outro emulador novo e isolado**, ou apagar os dados exclusivamente do primeiro emulador de testes depois de confirmar que ele não contém sessão/dados a preservar. Nunca aplicar isso ao celular atual.
6. Para validar o fluxo completo, usar apenas contas de teste autorizadas do descartável `vqllpgthqkgzmfzsrkku`. Cadastro/login reais são operações remotas, não comprovadas pelos testes JVM. Um cadastro novo segue confirmação quando exigida, nome/necessidades e depois as abas. Não usar o projeto principal.

Se já havia uso anterior, é esperado que a atualização **não** mostre novamente o onboarding. Não existe botão/comando de reset introduzido no app atual; a instalação isolada é a forma de testar primeiro acesso sem tocar na sessão existente.

## Verificações locais

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk-25'
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug '-Dorg.gradle.jvmargs=-Xmx512m -XX:+UseSerialGC -XX:ActiveProcessorCount=2 -XX:ReservedCodeCacheSize=128m -Dfile.encoding=UTF-8' '-Pkotlin.compiler.execution.strategy=in-process' --max-workers=1 --no-daemon --offline --console=plain
```

Os testes adicionais cobrem primeira instalação, espera da restauração, três slides antes da autenticação, conclusão, pulo, reinício, limpeza simulada do marcador, sessão restaurada, perfil completo/incompleto, logout, recuperação, falha de gravação, compatibilidade com uso anterior e login/cadastro após apresentação. Usam armazenamento e autenticação em memória; não comprovam persistência física, renderização ou integração remota.

A máquina apresentou falta de memória nativa/paginação nas duas primeiras tentativas. A terceira execução limitou também a JVM dos testes a 128 MB, por um init script temporário fora do repositório; não alterou o Gradle permanente nem reduziu casos/assertions:

```powershell
$testInit=Join-Path $env:TEMP 'acessa-onboarding-low-memory.gradle'
@'
allprojects {
    tasks.withType(org.gradle.api.tasks.testing.Test).configureEach {
        minHeapSize = '16m'
        maxHeapSize = '128m'
        maxParallelForks = 1
        jvmArgs '-XX:+UseSerialGC', '-XX:ActiveProcessorCount=2', '-XX:ReservedCodeCacheSize=64m'
    }
}
'@ | Set-Content -LiteralPath $testInit -Encoding utf8
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --init-script $testInit '-Dorg.gradle.jvmargs=-Xms16m -Xmx512m -XX:+UseSerialGC -XX:ActiveProcessorCount=2 -XX:ReservedCodeCacheSize=64m -Dfile.encoding=UTF-8' '-Pkotlin.compiler.execution.strategy=in-process' --max-workers=1 --no-daemon --offline --console=plain
# Remover apenas depois de o comando Gradle terminar:
Remove-Item -LiteralPath $testInit
```

Confirmado nos XMLs em 13/11/2026: **162 testes, zero falhas e zero ignorados** (147 existentes + 15 novos). A execução final terminou com **BUILD SUCCESSFUL**, incluindo `assembleDebug` e `lintDebug`. APK atualizado: `app/build/outputs/apk/debug/app-debug.apk`. Lint: **zero erros e 42 avisos**, mesma contagem anterior à correção. Nenhuma validação remota ou execução no celular foi realizada nesta tarefa.
