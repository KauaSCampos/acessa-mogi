# Diagnóstico de fotos presas em Loading

Atualização posterior: a investigação dos 40 resultados NO_PHOTO e a correção de propagação/fallback estão em `DIAGNOSTICO_METADADOS_FOTOS.md`. Na versão atual, `code=NONE` substitui o antigo marcador `code=0`; `metadata_presence` distingue campo ausente, vazio e preenchido. FALLBACK_REQUEST identifica explicitamente a alternativa COMMUNITY, não Google Details.

## Evidência e causas identificáveis

O código já utilizava Places SDK for Android 6.0.2, `PHOTO_METADATAS` no field mask do Nearby/Details e a API oficial New `fetchResolvedPhotoUri()`, seguida de download assíncrono pelo Coil. Não usa o método legado `fetchPhoto()`. Esses campos e o fluxo URI continuam documentados pelo Google; nenhuma troca de SDK ou chave foi necessária.

A leitura dos logs antigos exclusivamente da tag PlacePhotos não trouxe registros disponíveis. Isso não confirma que a solicitação foi feita, que faltam fotos ou que houve bloqueio por faturamento. O resultado real do Nearby e os códigos remotos dependem do teste manual desta versão.

Problemas corrigidos no código:

1. Uma tarefa cancelada podia sair sem publicar estado final. Se o estabelecimento ainda estivesse solicitado, seu registro permanecia Loading e a deduplicação impedia outra tentativa. O teste offline agora reproduz um SDK cancelado enquanto o local continua na tela.
2. O limite anterior de 20 segundos cobria somente o adaptador Google. O fallback e a espera na fila não tinham um limite global; uma tarefa parada podia ocupar uma vaga e atrasar toda a fila.
3. Estado ausente era apresentado como Loading pela condição `state?.loading != false`. A interface agora só apresenta carregamento para um estado explicitamente Loading.
4. Erros de download/API e timeout eram, em alguns caminhos, convertidos em null como se significassem ausência de fotos. Agora são diferenciados de NoPhoto.
5. O renderizador aceitava somente BitmapDrawable, mas a camada de download não normalizava outros Drawables de sucesso. A imagem recebida é normalizada antes de ser compartilhada.

Não foi demonstrado que algum desses caminhos, isoladamente, explica todo o comportamento observado no aparelho. A correção fecha esses caminhos e adiciona rastreamento para identificar o ponto exato no próximo teste real. Nenhum erro foi atribuído a faturamento sem resposta remota.

## Estados e limites

- Loading: solicitação enfileirada/em execução.
- Success: imagem recebida e disponível ao componente, com atribuição quando Google.
- NoPhoto: ausência de foto Google e de alternativa disponível, sem erro identificado.
- Error: falha, cancelamento ainda relevante, timeout ou bloqueio. Mostra o placeholder neutro existente, sem alterar dimensões.

O adaptador Google mantém limite de 20 s; a alternativa tem limite de 8 s; o processamento inteiro possui limite de 30 s. A espera total desde a entrada na fila está limitada a 45 s, incluindo eventual processamento. Se a fila expirar antes de iniciar, nenhuma solicitação é enviada para aquele item. Vagas são liberadas em falha, timeout ou cancelamento. Tarefas descartadas por saída da tela não podem republicar resultados antigos.

Não há repetição automática após estado final. Resultados mantidos, recomposições, distância atualizada e múltiplos consumidores continuam compartilhando a imagem/solicitação. Mantidos máximo de dois carregamentos e prioridade dos visíveis. Os limites aplicam-se ao trabalho da aplicação; o cancelamento de uma requisição já enviada ao Google é de melhor esforço.

## Captura segura no celular

Instalar sobre a versão atual, sem apagar os dados:

```powershell
$adb='C:\Users\kauac\AppData\Local\Android\Sdk\platform-tools\adb.exe'
& $adb install -r 'C:\Users\kauac\OneDrive\Documentos\AcessaMogi\app\build\outputs\apk\debug\app-debug.apk'
```

Antes de abrir o mapa, iniciar a captura em um terminal na raiz do projeto:

```powershell
& $adb logcat -v time -s PlacePhotos:D '*:S' | Tee-Object -FilePath '.\build\fotos-celular.log'
```

Abrir o aplicativo manualmente, acessar Mapa, aguardar os resultados e até 45 s desde os eventos QUEUED. Rolar um cartão para a área visível e abrir seus detalhes. Parar a captura com Ctrl+C. O teste manual inicia solicitações reais; os testes automatizados usam apenas fontes sintéticas. Não é necessário ativar faturamento para coletar o erro nem limpar todo o Logcat.

Somente build debug emite esses diagnósticos. Cada linha usa um número transitório (`request`), nunca Place ID, nome ou localização. Campos adicionais: etapa, tempo decorrido em milissegundos, quantidade de metadados, código numérico, tipo normalizado de exceção e estado final. Tipos normalizados incluem API (ApiException), HTTP, NETWORK, TIMEOUT, CANCELLED, DECODE e UNKNOWN. Não há mensagens arbitrárias de exceção, stack traces, URLs, tokens ou chaves.

`metadata_count=-1` significa campo não aplicável; `code=0` significa que o evento não fornece código remoto. Para diagnosticar o Google, usar o evento FAILURE do adaptador com código não zero e sua etapa anterior. Um evento de erro propagado pelo controlador pode repetir o tipo sem repetir o código remoto.

## Interpretação

| Evento | Interpretação |
| --- | --- |
| METADATA_NEARBY, metadata_count > 0 | O Nearby devolveu metadados utilizáveis para esse item. |
| METADATA_NEARBY, metadata_count = 0 | Nenhum metadado de foto foi fornecido nesse resultado; não prova bloqueio por faturamento. |
| METADATA_REQUEST / METADATA_DETAILS | Consulta ou resposta de Details; não confundir com download da imagem. |
| METADATA_SELECTED | Quantidade de candidatos disponível na seleção da capa. |
| QUEUED / START | Fila e início efetivo do processamento. |
| SDK_URI_REQUEST / SDK_URI_SUCCESS | Chamada oficial de resolução de foto e retorno de URI. A URI nunca é registrada. |
| IMAGE_REQUEST / IMAGE_SUCCESS | Download/decodificação da imagem, separados da resolução do SDK. |
| FALLBACK_REQUEST / FALLBACK_SUCCESS | Leitura da alternativa já existente, sem mudar Supabase. |
| FAILURE, exception_type=API, code=9011 | Rejeição de autorização. Conferir API habilitada e restrições da chave no projeto correto. Não confirma faturamento isoladamente. |
| FAILURE, exception_type=API, code=9010 | Limite/cota; a documentação também orienta verificar faturamento. Conferir cota e estado do faturamento no Cloud, sem ativá-lo. |
| FAILURE, exception_type=HTTP, code=401/403/429 | Rejeição no download da imagem ou limite. Não interpretar todo 403 como faturamento. |
| CANCELLED | Tarefa cancelada; se o item continuar solicitado, vira Error. Se saiu da tela, seu estado é descartado. |
| FINAL, state=ERROR, exception_type=TIMEOUT | Prazo de processamento/fila expirado. START ausente indica que não chegou a sair da fila. |
| FINAL, state=SUCCESS + UI_BOUND, state=SUCCESS | Imagem recebida e estado observado pelo Compose. A conferência da foto visível continua sendo manual. |
| FINAL, state=NO_PHOTO | Nenhuma imagem disponível, sem erro identificado. |

Os códigos 9010/9011 não autorizam concluir automaticamente que a causa é faturamento. Conferir a etapa e as configurações existentes do Cloud. Não ativar faturamento, alterar chaves ou executar tentativas repetidas para obter diagnóstico.

## Arquivos modificados

- `PlacePhotos.kt`: estados, deadlines, término em cancelamento, fila e eventos.
- `AndroidPlacePhotos.kt`: logs debug seguros, erros tipados e normalização de imagem.
- `GooglePlacesRepository.kt`: identificação da origem dos metadados nos logs; parâmetros da busca mantidos.
- `GooglePlacePhoto.kt`: Loading somente explícito e rastreamento do estado observado pelo Compose.
- `PlacePhotosTest.kt`: cenários offline de estados, timeout, cancelamento, liberação de vaga e resultado tardio.
- `GOOGLE_PLACE_PHOTOS.md` e este documento: instruções e diagnóstico atualizados.

Não foram alterados Supabase, Edge Functions, chaves, faturamento, localização, distâncias, categorias, avaliações ou gamificação.

## Validação desta correção

- 249 testes JVM passaram, sem falhas/erros, incluindo nove novos cenários de estados finais, timeout, cancelamento, despacho imediato e resultado tardio.
- 31 testes Node passaram, sem falhas.
- Lint: zero erros, 62 avisos e uma sugestão. Dois avisos adicionais recomendam usar a extensão KTX `Bitmap.toDrawable` nas normalizações de imagem; não impedem a compilação.
- APK debug compilado com sucesso: `app/build/outputs/apk/debug/app-debug.apk`.
- Nenhuma chave/credencial foi encontrada no log sanitizado da compilação.
- Não foram executadas chamadas reais às APIs Google ou Supabase nos testes. O aplicativo não foi iniciado para disparar fotos; apenas foram consultados logs antigos filtrados pela tag.
- As fotografias reais ainda não foram confirmadas no dispositivo físico.

Fontes oficiais:

- https://developers.google.com/maps/documentation/places/android-sdk/data-fields
- https://developers.google.com/maps/documentation/places/android-sdk/place-photos
- https://developers.google.com/maps/documentation/places/android-sdk/reference/com/google/android/libraries/places/api/net/PlacesStatusCodes
