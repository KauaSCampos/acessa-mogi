> Atualização: a autenticação visual completa, PKCE e preparação Google estão documentados em [ANDROID_AUTENTICACAO_COMPLETA.md](ANDROID_AUTENTICACAO_COMPLETA.md). Este documento preserva o contexto da etapa anterior.

# Etapa 2 — integração principal Android

Correção de entrada em 12/11/2026: [diagnóstico, launcher único e teste no celular](ANDROID_NAVEGACAO_INICIAL.md). A AuthTestActivity não é mais launcher; no modo real, inclusive atalhos antigos encaminham para a MainActivity. O histórico da implementação abaixo permanece válido.

## Checkpoints lógicos

1. **Contratos analisados:** tabelas/views e RPCs da migração validada; filtros, recursos e apresentação do Figma Make. Sem alterações SQL. O servidor mantém os 12 critérios, nota 0–100, um checklist remunerado por usuário/local, 50 pontos na criação e zero pontos adicionais em revisões. Só Ouro tem limiar de avaliações definido.
2. **Repositório e HTTP:** interface `AppRepository`, transporte HTTP autenticado e vinculado à identidade da operação, decodificação explícita de JSON, paginação e adaptador Supabase. Sem chaves administrativas e sem execução remota nesta implementação.
3. **Estado e interface:** modo real separado por configuração; perfil, estabelecimentos, busca, checklist, revisões, histórico, estatísticas e conquistas alimentados pelo servidor. Estados de carga, erro, sessão e envio incerto. Sem fallback para mocks em caso de erro.
4. **Verificação local:** testes de contrato/estado com respostas sintéticas, compilação e lint. Resultados finais registrados após a execução, sem equiparar testes locais a integração HTTP real.

Estes checkpoints documentam o ciclo sem criar commits sobre alterações pré-existentes do workspace.

## Contratos utilizados

- GET `profiles`, `user_accessibility_needs`, `my_statistics`, `my_history`, `my_achievement_progress` sob RLS da conta.
- GET `place_categories`, `accessibility_criteria`, `establishments`, `establishment_features` com paginação. A média de checklists não substitui o score curado; recursos individuais não viram consenso do local.
- PATCH `profiles` somente `name`, `initials`, `username`, filtrado pelo ID autenticado. INSERT/DELETE das necessidades somente na mesma conta. O contrato atual não tem RPC atômica para perfil + necessidades: uma falha intermediária pode salvar parcialmente. A interface informa isso, recarrega os dados confirmados e permite repetir operações idempotentes. Nenhuma RPC nova foi inventada.
- GET `assessments` e `assessment_answers` para carregar o checklist próprio existente e suas 12 respostas.
- POST RPC `submit_assessment(p_id,p_establishment_id,p_selected,p_note)` e `update_assessment(p_id,p_selected,p_note,p_expected_revision)`. Nota/recompensa não são campos de escrita do app.
- POST RPC `list_public_reviews`: somente a projeção pública, sem consultar perfis privados de terceiros. Necessidade compartilhada nula não ganha um valor fictício.

## Ativar e testar no celular

No `local.properties` ignorado pelo Git, preserve as propriedades existentes e configure:

```properties
SUPABASE_TEST_AUTH_ENABLED=true
SUPABASE_TEST_DATA_ENABLED=true
SUPABASE_TEST_PUBLISHABLE_KEY=SUBSTITUA_PELA_CHAVE_PUBLICA_SB_PUBLISHABLE_DO_DESCARTAVEL
```

O endereço continua fixado em `https://vqllpgthqkgzmfzsrkku.supabase.co`. O principal `nfkdgqwurafuxdsfwsge` não é destino permitido. O modo real é habilitável somente no debug; release mantém os flags desligados. Para voltar ao protótipo sem misturar fontes, configure `SUPABASE_TEST_DATA_ENABLED=false` e recompile. Não há seleção automática de mocks quando a API está vazia ou falha.

Recompile/instale o debug no Android Studio. No ícone principal **Acessa Mogi**:

1. Entre com uma conta do descartável ou aproveite a sessão restaurada da Etapa 1. Não compartilhe senha/token nos relatórios.
2. Se o perfil estiver vazio, conclua onboarding/nome/necessidades nas telas existentes. Depois use **Perfil > Editar perfil** para salvar nome, usuário e necessidades. Reabra o app e confira persistência.
3. Confira estabelecimentos, categorias e busca por nome/bairro. O descartável pode estar vazio após a limpeza HTTP: isso é um estado real, não motivo para usar mocks. Importação de locais exige um serviço administrativo separado e autorização; o Android não recebe essa permissão.
4. Abra um local, envie o checklist sem selecionar itens e confira 0% calculado pelo servidor, uma contribuição e 50 pontos. Use também seleção parcial e os 12 itens. Não é necessário criar uma avaliação nova para testar outra nota: reabra o mesmo local e revise a existente.
5. Reabra e altere a avaliação; confira a revisão e a ausência de nova recompensa/histórico duplicado. Em dois dispositivos, edite a mesma revisão para conferir o conflito e a ação explícita de recarregar.
6. Confira histórico, estatísticas e conquistas pelo servidor. Ouro usa o progresso retornado pela view; Bronze/Top Contribuidor/Verificado não ganham critérios novos; nenhum nível é calculado no cliente.
7. Desligue a rede: confira aviso de dados potencialmente desatualizados e ausência de confirmação falsa de envio. Em um envio incerto, tente novamente com o mesmo comando congelado. Não existe fila offline nem retry automático de escrita.
8. Faça logout e entre em outra conta; dados pessoais e rascunhos anteriores devem desaparecer. Sessão expirada/indisponível exige autenticação, sem fallback demonstrativo.

Esses passos fazem requisições remotas **somente quando o usuário os executar**; não foram executados pelo agente. A conta e as contribuições criadas manualmente não pertencem aos manifestos HTTP antigos. Não execute limpeza desses manifestos para apagá-las. Qualquer remoção posterior exige identificação e autorização próprias.

## Fidelidade e limites

Busca e categoria usam a mesma regra do Figma (nome/bairro e categoria). Os chips de acessibilidade mantêm seleção visual, mas não filtram o conjunto no protótipo original; esse comportamento foi preservado, não apresentado como filtragem implementada.

Os exemplos de buscas recentes do MockRepository não entram no modo real. Como não existe contrato SQL de histórico de buscas, essa lista fica vazia; não foi criada uma API ou persistência fictícia para preenchê-la. Os rótulos dos chips são metadados visuais do Figma, separados dos registros demonstrativos.

Não são inventados distância, coordenadas do mapa ilustrativo, nota curada, quantidade curada de avaliações ou imagem quando ausentes. Locais sem `map_x/map_y` continuam na lista, sem pino fictício. A localização ilustrativa do mock não representa GPS no modo real. Latitude/longitude e Google Maps não recebem uma integração nova nesta etapa.

Fotos de capa usam apenas URLs públicas de Storage do descartável, sem bearer, sem redirects e sem imagens demonstrativas como fallback. Um carregador compartilhado evita criar um cliente HTTP por cartão. Não há upload/publicação/recompensa de fotos nesta etapa; o botão informa a indisponibilidade, e o fluxo continua dependente do verificador confiável.

O layout das telas existentes é reutilizado. Login e edição de perfil, anteriormente ausentes/pendentes no protótipo Android, precisam de formulários funcionais; não há referência original completa para afirmar equivalência visual pixel a pixel desses novos estados. Uma revisão visual no celular continua necessária.

As leituras de múltiplas views não compõem uma transação única HTTP; atualize após operações concorrentes para obter o estado convergente. O cliente não recalcula saldo, níveis ou desbloqueios e não altera as políticas do banco para contornar erros.

## Comando de verificação local

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug '-Pkotlin.compiler.execution.strategy=in-process' --max-workers=2 --no-daemon --console=plain
```

As respostas sintéticas dos testes não comprovam integração remota. Permanecem pendentes os quatro cenários de verificador de imagens/concorrência de fotos e JWT naturalmente expirado. Não foi iniciada uma etapa seguinte.

## Arquivos criados ou modificados

| Área | Arquivos |
| --- | --- |
| Configuração/composição | `app/build.gradle.kts`; `AcessaMogiApplication.kt`; `MainActivity.kt` |
| Contrato e comunicação | `data/AppRepository.kt`; `data/supabase/AppDataHttp.kt`; `data/supabase/AppJson.kt`; `data/supabase/SupabaseAppRepository.kt` |
| Modelos | `model/MainModels.kt`; `model/AccessibilityAssessment.kt`; `model/CommunityReview.kt` |
| Estado/navegação | `ui/setup/SetupViewModel.kt`; `ui/main/MainViewModel.kt`; `ui/main/ConnectedRoute.kt`; `ui/main/MainRoute.kt` |
| Apresentação existente | Em `ui/main/`: `ChecklistScreen.kt`, `ProfileScreen.kt`, `HistoryScreen.kt`, `EstablishmentDetailScreen.kt`, `SearchScreen.kt`, `MapHomeScreen.kt`, `CityMap.kt`, `MainComponents.kt` |
| Testes locais | `AppRepositoryContractTest.kt`; `ConnectedMainViewModelTest.kt`; `SetupViewModelTest.kt` |
| Relatório/checkpoints | `docs/ANDROID_SUPABASE_ETAPA_2.md` |

Os caminhos Kotlin de produção acima são relativos a `app/src/main/java/com/acessamogi/app/`; os testes são relativos a `app/src/test/java/com/acessamogi/app/`. O tipo de apresentação `MockProfile` foi reutilizado com valores reais; isso não consulta nem mescla o `MockRepository`. O repositório demonstrativo permanece intacto.

## Resultado final local — 11/11/2026

O comando acima, acrescido de `--offline` após o download das dependências públicas, terminou com **BUILD SUCCESSFUL** sobre o código final:

- **93 testes JVM aprovados**, zero falhas e zero erros: 59 anteriores e 34 novos casos de regressão/contrato/estado.
- `assembleDebug` concluído; APK em `app/build/outputs/apk/debug/app-debug.apk`.
- `lintDebug` concluído: **0 erros e 35 avisos**. O erro de indentação ambígua no transporte HTTP foi corrigido, sem baseline ou supressão da regra. Os avisos permanecem listados no relatório; não foram ocultados.
- Nenhum teste HTTP remoto, comando SQL, instalação no celular ou modificação de manifesto de fixtures foi executado.

Relatórios locais: `app/build/reports/tests/testDebugUnitTest/index.html` e `app/build/reports/lint-results-debug.html`. Os testes cobrem, com dados sintéticos, paginação, JSON/PostgreSQL timestamps, payloads RPC, 12 respostas negativas, revisão, identidade da operação, estados vazios, clique duplo, retry com comando imutável, conflitos, cache por conta, sessão inválida, resposta atrasada após navegação e salvamento parcial do perfil. As 131 assertions SQL e os 25 testes HTTP anteriores são evidências informadas pelo usuário e não foram reexecutados nesta etapa.

**Status:** implementação e verificações locais concluídas; integração real da Etapa 2 e revisão visual no celular ainda aguardam validação autorizada no descartável. Isso não aprova migrações ou implantação no principal nem desbloqueia as dependências de fotos/JWT expirado.
