# Metadados vazios e fallback das fotografias

## O que os dados do celular demonstram

O usuário confirmou 40 resultados NO_PHOTO em duas execuções, todos com metadata_count=0 no Nearby e passagem por FALLBACK_REQUEST, sem sucesso ou erro remoto registrado. Não há evidência de resolução/download de uma fotografia. Esses dados não provam que os estabelecimentos não têm fotos nem que houve bloqueio por faturamento.

## Causa comprovada no código

O mapper usava `p.photoMetadatas.orEmpty()`. Assim, campo ausente (`null`) e lista explicitamente vazia tornavam-se o mesmo valor. O catálogo registrava a primeira resposta para sempre enquanto o item estivesse ativo, incluindo a lista vazia. O carregador usava `metadata.photos(id) ?: fetchPlace(...)`: uma lista vazia não é null, portanto impedia o fetchPlace.

Havia ainda dois problemas relacionados: uma resposta Details posterior com fotos podia ser descartada pelo catálogo já preenchido com vazio; e um erro NOT_FOUND (9013) do SDK era convertido em null, podendo parecer ausência de fotografia. Esses caminhos foram corrigidos.

FALLBACK_REQUEST era a leitura da alternativa Supabase. Não era Google Place Details. Portanto, sua ocorrência no Logcat antigo não demonstra que fetchPlace foi executado. Esta distinção explica o salto do metadado vazio diretamente para a alternativa da comunidade e NO_PHOTO.

Não é possível reconstruir do antigo metadata_count=0 se o campo original estava ausente ou se o SDK devolveu uma lista vazia: a informação havia sido descartada pelo mapper. Os novos logs preservam essa diferença.

## Solicitação, SDK e preservação

O Nearby já solicitava PHOTO_METADATAS quando a integração estava habilitada. O Gradle confirmou a dependência efetivamente resolvida `com.google.android.libraries.places:places:6.0.2`. O campo PHOTO_METADATAS consta na tabela oficial para Nearby e Details. Não foi identificada a falta do campo no código e não houve alteração de versão do SDK ou de chave.

Agora o fluxo é:

1. O mask efetivo é registrado como METADATA_MASK, photo_field=true/false, api=NEW, sem chave.
2. O mapper registra metadados nullable no catálogo transitório associado ao mesmo ID usado em `Establishment.googlePlaceId`. Os objetos SDK são mantidos nessa camada de fotos, sem serem serializados nem persistidos no modelo/banco.
3. Metadados utilizáveis do Nearby são reaproveitados, sem consulta Details adicional.
4. Nearby ausente ou vazio permite **uma** consulta Details, pelo mesmo Place ID, com campos ID e PHOTO_METADATAS. O ID devolvido é comparado sem ser registrado; divergência é erro de processamento.
5. A resposta Details pode preencher o registro incompleto. Uma capa já utilizável mantém sua ordem/identidade; respostas vazias/ausentes não a apagam.
6. Details com campo ausente gera ERROR/METADATA_ABSENT, pois não demonstra ausência real de fotos. Details com lista explicitamente vazia registra retorno vazio da API; com alternativa da comunidade também vazia, finaliza NO_PHOTO.
7. Details com fotos segue para seleção, fetchResolvedPhotoUri oficial, download, normalização da imagem e estado Success compartilhado entre cartões/detalhes.

Falhas de rede, autorização, cota, processamento, timeout e NOT_FOUND não são convertidas em listas vazias. A alternativa da comunidade continua permitida; se ela fornecer uma imagem, o estado final pode ser Success mesmo após falha do Google. Nenhuma operação do Supabase/Edge Function foi alterada.

O limite de uma consulta Details aplica-se enquanto o estabelecimento permanece no catálogo atual. Repetir a composição/consumidor não repete a consulta. Ao descartar o conteúdo da interface/encerrar a sessão, o catálogo transitório pode ser eliminado, conforme a política anterior. Não há loop automático de tentativas.

## Novos logs seguros

Nenhuma linha registra Place IDs, nomes, coordenadas, URLs, chaves, tokens ou mensagens arbitrárias de exceção. `request` é somente um número local de correlação.

| Evento/campo | Interpretação |
| --- | --- |
| METADATA_MASK photo_field=true api=NEW | Campo de fotos está na lista efetiva de campos solicitados. |
| METADATA_NEARBY metadata_presence=ABSENT metadata_count=-1 | Getter do SDK retornou null. A informação não é mais convertida em vazio. |
| METADATA_NEARBY metadata_presence=EMPTY metadata_count=0 | Lista explicitamente vazia nesse resultado. |
| METADATA_NEARBY metadata_presence=PRESENT metadata_count>0 | Metadados disponíveis no catálogo, aptos à seleção. |
| METADATA_REQUEST reason=DETAILS_FALLBACK | Início da consulta Google Details para o item incompleto. |
| DETAILS_ID_CHECK reason=DETAILS_ID_MATCH | ID devolvido confere com o solicitado, sem revelar seu valor. |
| DETAILS_ID_CHECK reason=DETAILS_ID_MISMATCH | Divergência de identidade; não usar imagem para outro estabelecimento. |
| METADATA_DETAILS | Resposta de Details, com ABSENT/EMPTY/PRESENT e quantidade. |
| FAILURE exception_type=METADATA reason=METADATA_ABSENT | Details não forneceu o campo; hipótese ainda desconhecida, sem afirmar que não há fotos. |
| FAILURE exception_type=NETWORK | Falha de rede/SDK sem conexão, separada de resposta vazia. |
| FAILURE exception_type=PROCESSING | Falha de identidade/processamento, separada de ausência de fotos. |
| FAILURE exception_type=API code=9011 | Rejeição de autorização; não prova isoladamente bloqueio por faturamento. |
| FAILURE exception_type=API code=9010 | Cota/limite; faturamento também deve ser conferido no Cloud sem ativá-lo. |
| FALLBACK_REQUEST fallback=COMMUNITY | Início da alternativa já existente do Supabase. Não é fetchPlace. |
| FALLBACK_RESULT fallback=COMMUNITY reason=COMMUNITY_NO_IMAGE | A alternativa não devolveu imagem utilizável/autorizada; não informa se o Google tem fotos. |
| FALLBACK_SUCCESS fallback=COMMUNITY reason=COMMUNITY_SUCCESS | A alternativa devolveu imagem. |
| FAILURE reason=COMMUNITY_ERROR | Falha ao consultar/processar a alternativa; não é tratada como ausência confirmada. |
| SDK_URI_REQUEST / SDK_URI_SUCCESS | Resolução oficial da fotografia iniciada/concluída. |
| IMAGE_REQUEST / IMAGE_SUCCESS | Download/decodificação iniciados/concluídos. |
| FINAL / UI_BOUND | Estado final e sua propagação para o Compose. |

`code=NONE` significa código remoto não aplicável/não fornecido, em vez do antigo zero. Erros SDK propagados mantêm seu código numérico no controlador. Não interpretar ausência de erro como prova de configuração ou faturamento corretos quando a chamada nem chegou a ser executada.

## Instalação e validação manual

```powershell
$adb='C:\Users\kauac\AppData\Local\Android\Sdk\platform-tools\adb.exe'
& $adb install -r 'C:\Users\kauac\OneDrive\Documentos\AcessaMogi\app\build\outputs\apk\debug\app-debug.apk'
& $adb logcat -v time -s PlacePhotos:D '*:S' | Tee-Object '.\build\metadados-fotos-celular.log'
```

Abrir o Mapa manualmente. Para os itens em que Nearby era ausente/vazio, verificar METADATA_REQUEST, DETAILS_ID_CHECK e METADATA_DETAILS. Se houver metadados, a sequência deve seguir para SDK_URI_REQUEST e IMAGE_REQUEST. Conferir foto e atribuição nos cartões e detalhes. Interromper a captura com Ctrl+C.

O teste manual pode iniciar uma consulta Details por item incompleto, além das solicitações de imagem se houver metadados. Mantidos concorrência, deduplicação, timeout, placeholders, recorte e dimensões anteriores. Nenhuma solicitação real às APIs integra os testes automatizados.

Ainda depende do aparelho saber se Details retornará metadados utilizáveis ou uma condição específica de ausência, rede, autorização ou cota. Não foi afirmado que as fotos já funcionam nem que a origem remota do campo ausente/vazio foi identificada.

## Arquivos corrigidos

- GooglePlacesRepository.kt: mask efetivo nos logs e propagação nullable sem orEmpty.
- AndroidPlacePhotos.kt: consulta Details controlada, verificação de ID, presença dos campos, códigos e classificação de falhas.
- PlacePhotos.kt: catálogo com origem, promoção de respostas incompletas, tentativa única e resultado da alternativa distinguido.
- PlacePhotosTest.kt: regressões de campo ausente/vazio, promoção, estabilidade da capa, códigos, deduplicação e fluxo até Success.
- Documentos GOOGLE_PLACE_PHOTOS.md, DIAGNOSTICO_FOTOS_LOADING.md e este relatório.

Fontes oficiais:

- https://developers.google.com/maps/documentation/places/android-sdk/data-fields
- https://developers.google.com/maps/documentation/places/android-sdk/place-photos
- https://developers.google.com/maps/documentation/places/android-sdk/reference/com/google/android/libraries/places/api/net/PlacesStatusCodes

## Validação local

- Dependência resolvida: Places SDK 6.0.2, confirmada por dependencyInsight.
- JVM: 260 testes aprovados, zero falhas/erros. Foram adicionados 11 cenários para os problemas de metadados e fallback.
- Node: 31 testes aprovados, zero falhas.
- Lint: zero erros, 62 avisos e uma sugestão.
- APK debug compilado com sucesso. A inspeção do DEX confirmou os novos eventos e a lógica de tentativa única no artefato gerado.
- Nenhuma credencial foi encontrada no log sanitizado do build.
- Nenhuma chamada real às APIs Google ou Supabase foi feita na validação. As fotografias desta correção ainda não foram validadas no celular.
