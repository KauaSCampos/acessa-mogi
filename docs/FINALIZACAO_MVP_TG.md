# Finalização do Acessa Mogi para o TG

## Resultado da auditoria

O Android e a exportação local do Figma Make já tinham o checklist de 12 critérios em cinco seções, o cálculo da nota, a confirmação, as quatro abas e as telas principais. No modo conectado, a autenticação e a recuperação de sessão já usavam o Supabase. O Histórico já consultava a atividade e os pontos da conta, e o envio público de fotos já tinha seu próprio fluxo de publicação, galeria e recompensa.

As lacunas estavam nos anexos da avaliação, nas ações do Perfil, nos filtros de acessibilidade e em atalhos como “Ver tudo”, “Ver todas” e “Compartilhar”. O Figma apresenta os controles do Perfil e do Histórico, mas não especifica o conteúdo de todos os diálogos. As ações foram implementadas com os componentes Compose já usados pelo aplicativo.

## Funcionalidades implementadas

| Área | Alteração |
| --- | --- |
| Avaliação | Câmera, galeria, prévias, remoção antes do envio e consulta dos anexos salvos ao reabrir a avaliação. Suporta até seis imagens JPEG, PNG ou WebP de até 10 MiB cada. |
| Persistência | O Storage guarda os arquivos em um bucket privado. O banco confirma a avaliação, o comentário e os vínculos na mesma transação. Os vínculos identificam avaliação, estabelecimento e autor. O mesmo arquivo é deduplicado dentro da avaliação pelo SHA-256. |
| Pontos e Histórico | A primeira avaliação mantém a recompensa existente de 50 pontos por local. A revisão e os anexos não geram pontos extras. “Ver tudo” abre o Histórico completo e “Ver todas” mostra as conquistas e o progresso registrados no Supabase. |
| Perfil | Nome, usuário e preferências de acessibilidade são salvos juntos. Privacidade mostra o e-mail da conta autenticada. Configurações abre os controles de acessibilidade, privacidade e notificações. Ajuda abre orientações e o logout pede confirmação. |
| Notificações | Os botões do Mapa e do Perfil abrem os ajustes de notificações do Android. O projeto e a referência não definem eventos para envio de alertas. |
| Busca e Mapa | Busca por nome, endereço e bairro, navegação por área a partir das sugestões, categorias, filtros combináveis, compartilhamento e abertura de rotas. Os filtros exigem que cada recurso selecionado esteja explicitamente presente no catálogo do Supabase. |

## Banco de testes

Aplique integralmente `supabase/migrations/202611190001_assessment_attachments_and_profile.sql` no projeto de testes `vqllpgthqkgzmfzsrkku` depois de `202611180001_direct_photo_publication.sql`. O arquivo cria o bucket privado, as políticas dos anexos e as operações de avaliação, perfil e consulta de critérios. O script `supabase/tests/005_mvp_assessment_and_profile.sql` usa dados temporários e encerra com `ROLLBACK`.

## Arquivos alterados

Os arquivos Kotlin abaixo ficam em `app/src/main/java/com/acessamogi/app/`, salvo na linha dos testes.

| Caminho | Arquivos |
| --- | --- |
| `auth/` | `AuthRepository.kt` |
| `data/` e `data/supabase/` | `AppRepository.kt`, `AppDataHttp.kt`, `AppJson.kt`, `SupabaseAppRepository.kt`, `SupabaseAuthRepository.kt` |
| `model/` | `AccessibilityAssessment.kt`, `MainModels.kt` |
| `ui/main/` | `AssessmentAttachments.kt`, `ChecklistScreen.kt`, `ConnectedRoute.kt`, `EstablishmentDetailScreen.kt`, `HistoryScreen.kt`, `MainRoute.kt`, `MainViewModel.kt`, `MapHomeScreen.kt`, `PhotoRoute.kt`, `PhotoUploadScreen.kt`, `ProfileScreen.kt`, `SearchScreen.kt` |
| `app/src/test/java/com/acessamogi/app/` | `AppRepositoryContractTest.kt`, `ConnectedMainViewModelTest.kt`, `MainViewModelTest.kt` |
| `supabase/migrations/` e `supabase/tests/` | `202611190001_assessment_attachments_and_profile.sql`, `005_mvp_assessment_and_profile.sql` |

## Verificações

- `testDebugUnitTest` executou 278 testes, todos aprovados.
- `lintDebug` foi concluído com sucesso. O relatório está em `app/build/reports/lint-results-debug.html`.
- `assembleDebug` gerou `app/build/outputs/apk/debug/app-debug.apk`. O `apksigner` verificou a assinatura do pacote, compilado com autenticação e dados de teste habilitados.
- `assembleDebugAndroidTest` gerou o APK dos testes instrumentados.
- O Moto G31 não apareceu no ADB e o emulador permaneceu offline. O fluxo de ponta a ponta com câmera, sessão e Supabase continua pendente.
- A migração aguarda aplicação no Supabase de testes. O PostgreSQL local não iniciou porque a instalação não contém `postgres.bki`, então a regressão SQL aguarda execução.

## Validação no Moto G31

Com a migração aplicada, use uma conta de teste para criar uma avaliação pelo Mapa ou pela Busca. Anexe uma foto da câmera e outra da galeria, selecione critérios, escreva uma observação e envie. Reabra a avaliação após fechar o app e confira as respostas, a observação e as duas fotos. Revise a avaliação e confira o saldo e a atividade no Histórico. Edite o perfil e as preferências, saia da conta e entre de novo para conferir os dados salvos.
