> Atualização: a apresentação agora precede a autenticação no primeiro acesso; veja [ANDROID_ORDEM_ONBOARDING.md](ANDROID_ORDEM_ONBOARDING.md). A autenticação visual completa, PKCE e preparação Google estão em [ANDROID_AUTENTICACAO_COMPLETA.md](ANDROID_AUTENTICACAO_COMPLETA.md). Este documento preserva o contexto da etapa anterior.

# Correção da navegação inicial — 12/11/2026

## Diagnóstico comprovado localmente

O manifesto debug mesclado anterior continha **dois** componentes `MAIN/LAUNCHER`: `com.acessamogi.app.AuthTestActivity` e `com.acessamogi.app.MainActivity`. A primeira montava somente o diagnóstico e não abria as quatro abas após login.

As verificações locais, limitadas a informações não sensíveis, confirmaram:

- `SUPABASE_TEST_AUTH_ENABLED=true` e `SUPABASE_TEST_DATA_ENABLED=true` no `local.properties` e no BuildConfig debug gerado. Nenhum valor de chave foi exibido nem alterado.
- A configuração local `app` do Android Studio usava `MODE=default_activity`, sem Activity específica. O manifesto com duas entradas permitia iniciar o diagnóstico como entrada padrão.
- A MainActivity **já chamava ConnectedRoute**, que **já usava o repositório real** e MainContent com Mapa, Buscar, Histórico e Perfil. Portanto não faltava implementar novamente os repositórios ou ligar as abas ao Supabase.
- A navegação existente usa estado Compose/ViewModels, não NavHost/NavController. Não foi acrescentado um segundo sistema de navegação ou autenticação.
- Não foi encontrada tela de autenticação email/senha no Figma Make disponível. O formulário conectado existente continua temporariamente, sem redesenhar as telas principais.

**Causa estrutural:** diagnóstico isolado registrado como segundo launcher, sem encaminhamento para a entrada conectada. Não foram inspecionados o intent, o APK instalado ou o launcher do dispositivo físico; qual atalho/versão foi efetivamente usado nele não foi auditado. A correção elimina a ambiguidade reproduzível do manifesto e suporta entradas antigas.

## Solução

1. MainActivity é a única Activity `MAIN/LAUNCHER`.
2. AuthTestActivity permanece somente como diagnóstico explícito debug. Com dados reais habilitados, encaminha imediatamente à MainActivity, limpa a pilha intermediária e termina, antes de criar o diagnóstico. Nenhum token/credencial é passado no Intent.
3. `StartupPolicy` centraliza a seleção entre mock, Supabase e erro de configuração. Configuração real inválida não seleciona mocks. MainActivity e composição do repositório usam a mesma política.
4. O destino Compose deriva dos estados do MainViewModel: carregando sessão → login ou carregando dados → perfil inicial, quando necessário, ou quatro abas. Falha de leitura tem estado de erro/retry; sessão recusada retorna ao login.
5. Login, restauração e logout reutilizam o AuthRepository/SDK e o armazenamento criptografado existentes. Nenhuma sessão é apagada na inicialização e não foi criado outro cliente de autenticação.
6. Catálogo vazio e histórico sem contribuições mostram mensagens vazias e mantêm as abas acessíveis. Nenhum estabelecimento, marcador ou ponto demonstrativo é inserido no modo real.

Permanecem os contratos de 12 critérios, nota 0–100, 50 pontos somente no servidor, revisões sem novos pontos, ID estável em retries e controle de revisão. Migrations, RLS, verificador de imagens e recompensas de fotos não foram alterados.

## Testar no celular

O `local.properties` foi preservado; seus flags já estavam `true`. Preserve também a chave pública e o `sdk.dir` existentes. Não envie senhas, tokens ou conteúdo completo desse arquivo em relatórios.

1. No Android Studio, selecione variante **debug** e configuração **app**.
2. Em **Run > Edit Configurations > app > Launch Options**, use **Default Activity**. Se estiver usando uma configuração explícita, selecione `com.acessamogi.app.MainActivity`.
3. Recompile e instale como atualização pelo **Run**, preservando os dados da aplicação e a sessão para testar restauração. Não foi instalado ou iniciado nenhum APK pelo agente.
4. Abra **Acessa Mogi**. Se um atalho antigo de **Auth teste** ainda existir no launcher, ele deve encaminhar à entrada principal no modo real.
5. Sem sessão: confira o login. Com sessão restaurada: confira carregamento e entrada automática. Perfil novo/vazio continua com onboarding/nome/necessidades do Figma uma única vez, até o salvamento confirmado.
6. Navegue nas quatro abas. Edite o perfil, feche/reabra e confira os valores do servidor.
7. Com estabelecimento real disponível, abra detalhes, envie checklist de 0%, confira histórico/pontos, reabra e revise sem ganhar novamente. Teste também seleção parcial e 12 critérios.
8. Faça logout e confira retorno ao login; reabra sem sessão. Depois entre novamente e teste restauração ao fechar/reabrir com sessão válida.
9. Confira falha de internet, retry e ausência de fallback para dados demonstrativos.

Se não houver locais no descartável, Mapa/Buscar vazios são esperados. Isso não deve impedir Histórico, Perfil ou as abas. Não foi feita consulta remota para descobrir o conteúdo atual.

## Proposta de importação, não executada

Se o catálogo estiver vazio, antes de executar qualquer importação:

1. Aprovar uma lista pequena de estabelecimentos reais, com nome, categoria existente, endereço/bairro e origem dos dados. Coordenadas, nota curada, contagem curada, recursos e imagem só entram quando conhecidos; dados ausentes permanecem nulos/ausentes conforme o contrato.
2. Preparar manifesto próprio com UUIDs estáveis e marcador exclusivo de execução. Conferir ausência dos IDs e impedir mistura com registros existentes. Não reutilizar os manifestos antigos da suíte HTTP para esta validação manual.
3. Usar exclusivamente o descartável `vqllpgthqkgzmfzsrkku`, bloqueando `nfkdgqwurafuxdsfwsge`, com ferramenta administrativa fora do Android e credenciais fornecidas apenas em memória/terminal seguro.
4. Submeter previamente payload, destino e plano de limpeza à autorização. Usar os grants administrativos já existentes, sem alterar schema/RLS e sem liberar DML administrativo ao cliente Android.
5. Preferir contas descartáveis próprias da validação se for necessária limpeza posterior de avaliações. Não apagar contas manuais já existentes ou contribuições fora do manifesto.
6. Qualquer limpeza exige autorização separada, comprovação dos IDs/marcadores e integridade das relações. Não executar exclusões amplas, limpar bucket ou remover dados pessoais reais para liberar FKs.

Esta é apenas uma proposta; nenhum payload com dados fictícios foi instalado e nenhuma operação administrativa foi executada.

## Verificações locais

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug '-Pkotlin.compiler.execution.strategy=in-process' --max-workers=2 --no-daemon --offline --console=plain
```

Os testes novos cobrem a política realmente utilizada pela UI, transições do MainViewModel e manifests de origem/mesclado. A restauração após reinicialização é modelada offline com uma fixture de sessão; os testes existentes de serialização e criptografia continuam. Isso **não** equivale a revalidar Android Keystore, JWT naturalmente expirado, Activity runtime ou login HTTP no celular. A validação definitiva do APK corrigido será manual e posterior.

## Arquivos da correção

- `app/src/debug/AndroidManifest.xml` e `app/src/debug/java/com/acessamogi/app/AuthTestActivity.kt`: launcher único e compatibilidade com entradas antigas.
- `app/src/main/java/com/acessamogi/app/navigation/StartupPolicy.kt`: decisões de modo e destino.
- `app/src/main/java/com/acessamogi/app/MainActivity.kt`, `AcessaMogiApplication.kt`, `ui/main/MainViewModel.kt` e `ui/main/ConnectedRoute.kt`: seleção e transições compartilhadas.
- `ui/main/MapHomeScreen.kt` e `ui/main/HistoryScreen.kt`: estados vazios explícitos, sob o mesmo diretório Kotlin de produção.
- `app/build.gradle.kts`: manifests como entradas dos testes e dependência de geração do manifesto debug.
- `app/src/test/java/com/acessamogi/app/StartupNavigationTest.kt` e `app/src/testDebug/java/com/acessamogi/app/LauncherManifestTest.kt`: regressões offline.
- Este relatório e os guias das Etapas 1/2: instruções atualizadas.

Sem modificações no local.properties, MockRepository, armazenamento da sessão, contratos SQL ou regras de gamificação.

## Resultado final local

Em 12/11/2026, a execução completa e a conferência incremental do comando de testes/compilação/lint offline terminaram com **BUILD SUCCESSFUL**.

- **107 testes JVM aprovados, zero falhas e zero erros**: os 93 anteriores e 14 novos (12 de inicialização/navegação e 2 de manifesto).
- O teste do manifesto mesclado confirmou somente `com.acessamogi.app.MainActivity` como `MAIN/LAUNCHER`.
- **APK debug gerado:** `app/build/outputs/apk/debug/app-debug.apk`.
- **Lint:** zero erros e 35 avisos, mantidos visíveis no relatório, sem supressões novas.
- Relatórios: `app/build/reports/tests/testDebugUnitTest/index.html` e `app/build/reports/lint-results-debug.html`.

**Conclusão local:** entrada e fluxo conectado corrigidos, com regressões automatizadas aprovadas. **Pendente:** execução manual do APK atualizado no dispositivo e verificação dos dados atuais do descartável, sob autorização. Nenhum teste remoto, conexão Supabase, importação, migração, limpeza ou instalação/execução no celular foi feito pelo agente. As quatro dependências anteriores de fotos verificadas e expiração natural de JWT continuam pendentes.
