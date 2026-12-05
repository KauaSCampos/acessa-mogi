# Etapa 3 — Google Maps e Places

Implementação local em 14/11/2026. Nenhuma migration, função remota, configuração Google ou operação de criação de estabelecimento foi executada. O projeto principal `nfkdgqwurafuxdsfwsge` não foi acessado. O transporte Android continua restrito ao projeto descartável `vqllpgthqkgzmfzsrkku`.

## Investigação e arquitetura

O Android usa Kotlin/Compose, `MainViewModel`, `AppRepository`, `DataHttp`, autenticação com escopo por conta e quatro abas. `ConnectedRoute` compõe as telas reais; o modo de demonstração anterior continua isolado. No aplicativo conectado, `includeLegacyCatalog=false` evita baixar todo o catálogo Supabase ao carregar perfil ou enviar checklist; locais são descobertos exclusivamente pelo Google e os resumos de acessibilidade são consultados por IDs sob demanda. O protótipo foi consultado em `referencias/figma/src/app/components/{MapHomeScreen,SearchScreen,EstablishmentDetail}.tsx`. Foram preservados cabeçalho, chips, cartões, navegação e detalhes; o desenho fictício do mapa foi substituído por Google Maps somente no modo conectado.

O SQL original usa UUID em `establishments`, referenciado por avaliações, respostas, contribuições, fotos e transações. RLS não permite criar estabelecimentos pelo Android. `submit_assessment` e `update_assessment` continuam responsáveis por autoria, revisão, idempotência e recompensa; nenhum valor de pontos ou score é enviado pelo cliente. Os 12 critérios e os 50 pontos não foram alterados. `list_public_reviews` continua fornecendo a projeção pública de comentários. Histórico, perfil, estatísticas e conquistas mantêm seus contratos.

`GooglePlacesRepository` é a fonte dos dados públicos. Utiliza SDK Places 6.0.2 com New habilitado, Nearby Search, Autocomplete com token de sessão e Fetch Place. Maps Compose 8.4.0 renderiza mapa, zoom, movimentos, POIs e marcadores. Kotlin/Compose Compiler foi atualizado para 2.4.10 devido aos metadados das dependências atuais, inclusive no classpath do Kotlin embutido do AGP.

Os locais Google usam Place ID na apresentação e conservam `internalId` separado para operações Supabase. Coordenadas, nome, endereço e atribuições ficam somente em memória. A seleção de campos exclui notas e avaliações gerais do Google. As categorias visuais vêm do catálogo existente, com tipos Google mapeados para food, health, shopping, bank, pharmacy, education e government. Tipos não reconhecidos usam a categoria geral.

## Fluxos e limites de consultas

O mapa começa em Mogi das Cruzes (-23.5227, -46.1883). Localização é solicitada no botão correspondente; quem já concedeu permissão tem centralização automática. Permissão aproximada é suficiente. Recusa ou falha mantém o mapa disponível com mensagem. A câmera tem zoom e movimentação. Após repouso, uma consulta usa círculo de 1.500 m, no máximo 20 resultados, debounce de 800 ms, intervalo mínimo de 5 segundos e deduplicação da área por células aproximadas de 200 m. Esse limite é da sessão Android, não substitui quotas no Cloud. O raio é fixo e não promete cobrir todo o viewport em qualquer zoom. Nearby não oferece paginação; os resultados não representam todos os locais da cidade.

As duas barras permitem digitar sugestões reais, com mínimo de 3 caracteres e debounce de 400 ms. O filtro por nome usa Autocomplete: até cinco sugestões, não uma lista exaustiva. A busca usa viés de 15 km ao redor do centro atual e país BR; viés não é uma restrição geográfica rígida. A seleção no mapa centraliza e seleciona o marcador; em Buscar abre os detalhes. A seleção de categoria sem texto usa Nearby no centro atual. Filtros de acessibilidade mostram a limitação explicitamente e não filtram por características inventadas do Google. Não há filtro de bairro enganoso.

Resultados são deduplicados pelo Place ID. A tela conectada nunca substitui erro por dados demonstrativos. Erros de conexão, configuração, SDK, permissão, ausência de resultados e falhas Supabase têm mensagens próprias. Falhas de cota/configuração Google incluem o código do SDK para diagnóstico, sem expor chave. Busca não é disparada a cada recomposição. Logout cancela buscas e limpa os locais da conta.

Uma foto é carregada sob demanda apenas nos detalhes: metadados + Fetch Photo, largura máxima 800, com estado sem foto/falha e atribuição. Bitmaps não são enviados ao Supabase nem persistidos em disco pelo app. O verificador de fotos e o envio comunitário não foram implementados nesta etapa.

## Associação e proposta de backend

`supabase/migrations/202611140001_google_places_draft.sql` é uma proposta, NÃO aplicada. Adiciona `google_place_id` único ao UUID existente e RPCs autenticadas de resolução e estatísticas agregadas. A consulta em lote recebe até 20 IDs e evita chamadas por marcador. A média de checklists é informativa (0–100), sem converter notas Google em acessibilidade e sem criar consenso fictício para recursos individuais.

`supabase/functions/google-place/index.ts` é uma Edge Function preparada, NÃO publicada. O cliente primeiro consulta `resolve_google_place`. Quando não existe associação, a função verifica o JWT pelo Auth, reserva um orçamento de no máximo 20 consultas por usuário/dia UTC, valida o Place ID com Place Details no servidor (campo `id`) e chama uma RPC exclusiva de `service_role` para criar uma âncora interna idempotente. O Android não recebe a chave administrativa e não ganha INSERT/UPDATE em estabelecimentos. A unicidade resolve concorrência para o mesmo ID.

As âncoras armazenam somente o Place ID e textos genéricos exigidos pelo schema antigo, sem copiar nome, endereço, coordenadas ou fotos Google. A migration permite categoria nula exclusivamente quando existe Place ID, sem atribuir uma categoria fictícia. O histórico frio do schema antigo pode mostrar “Local Google Places” e “Local”: reidratação de nomes históricos depende de consulta Google sob demanda; não se deve persistir nomes Google para ocultar essa limitação. Registros legados precisam de associação revisada por um operador autorizado, nunca por comparação automática de nomes.

Place IDs podem mudar. A função rejeita substituições silenciosas (409); não funde contribuições de locais distintos. Antes de ativação de produção, preparar rotina administrativa de atualização de IDs antigos (Google recomenda atualização de IDs com mais de 12 meses), preservando UUID e histórico após conferir a identidade. IDs inválidos/encerrados devem ter estado explícito. Não há refresh automático nem merge nesta versão.

Sem migration/função configuradas, o app mostra erro Supabase e não permite iniciar checklist de local sem UUID resolvido. Após ativação, resolve/cria a âncora segura, consulta avaliações, envia o checklist pelos RPCs existentes, recarrega contribuição e recompensa do servidor e atualiza o resumo do local. Reenvios mantêm o mesmo comando/ID. Revisões usam `expectedRevision` e não geram recompensa adicional.

## Ativação autorizada necessária

1. Revisar/aplicar a proposta SQL somente no projeto descartável, mediante autorização separada. Executar os testes SQL locais antes. Não aplicar no principal.
2. Publicar a Edge Function `google-place` no descartável e configurar `GOOGLE_PLACES_SERVER_KEY` no ambiente remoto. A chave de servidor deve ter restrição de API para Places API (New); restrição por IP exige egress fixo/proxy compatível. Não usar a chave Android no servidor. Os segredos Supabase da função ficam exclusivamente no ambiente remoto.
3. No Google Cloud, mediante autorização, usar projeto com faturamento e habilitar **Maps SDK for Android** e **Places API (New)**. A função também usa Places API (New), sem precisar habilitar Geocoding ou Directions.
4. Criar chave Android restrita a `com.acessamogi.app` + SHA-1 do certificado debug/release correto. Restringir APIs a Maps SDK for Android e Places API (New). Usar chaves e projetos separados por ambiente.
5. Definir `GOOGLE_MAPS_API_KEY` em `local.properties` (ignorado pelo Git) ou variável de ambiente no build. A chave estará no APK, como esperado em SDK Android: restrições de pacote/assinatura são essenciais. Nunca colocar chave de servidor ou service role aqui. A configuração Supabase de teste anterior continua necessária (`SUPABASE_TEST_AUTH_ENABLED=true`, `SUPABASE_TEST_DATA_ENABLED=true` e publishable key pública do descartável).
6. Configurar quotas, orçamento e alertas no Google Cloud. O limite local de chamadas não é um limite financeiro global. Publicar Termos de Uso e Política de Privacidade com as referências Google exigidas antes de distribuição pública.

Não foi inventada nem ativada qualquer credencial.

## Custos e conformidade

As operações têm SKUs próprios e preços por uso/faixa. Nearby com nome/localização/tipos envolve campos Pro; Autocomplete depende de requisições, sessão e Place Details de encerramento; Fetch Place depende dos campos; fotografia é uma operação adicional. A validação de associação no servidor pede apenas ID, evitando campos pagos desnecessários. Uma sessão abandonada pode ser cobrada por requisição. Maps SDK tem sua própria política de cobrança. Não há estimativa monetária confiável sem tráfego esperado, região de faturamento e tabela vigente. O orçamento pode ser estimado como: consultas Nearby × SKU correspondente + pesquisas Autocomplete conforme sessões + detalhes selecionados + fotos carregadas + validações de novos IDs. Evitar importar catálogo completo.

Referência global em USD, franquia mensal por SKU e primeira faixa paga por 1.000 eventos, consultada em 14/11/2026; confirmar região, contrato e impostos antes de ativar:

| Operação | Franquia mensal | Preço após franquia, primeira faixa |
| --- | ---: | ---: |
| Maps SDK | Sem custo/ilimitado | US$ 0 |
| Nearby Search Pro | 5.000 | US$ 32/1.000 |
| Place Details Pro | 5.000 | US$ 17/1.000 |
| Autocomplete Requests | 10.000 | US$ 2,83/1.000, sujeito às regras de sessão |
| Place Details Photos | 1.000 | US$ 7/1.000 |
| Place Details Essentials — IDs Only | Ilimitada | US$ 0 |

Fonte: [tabela oficial de preços](https://developers.google.com/maps/billing-and-pricing/pricing) e [visão geral dos SKUs sem custo](https://developers.google.com/maps/billing-and-pricing/overview). Não confundir o Maps SDK Android com Dynamic Maps JavaScript. A infraestrutura Supabase/Edge também consome as quotas do plano contratado.

Dados públicos não são armazenados permanentemente pelo app. Place IDs são a exceção de armazenamento documentada pelo Google. O mapa usa atribuição nativa; resultados fora do mapa devem manter o logo Google Maps; fotos preservam atribuições do autor. Não cobrir o rodapé do mapa com sobreposições. Rever atribuições e links em dispositivo antes da publicação.

Fontes oficiais consultadas em 14/11/2026:

- [Maps Compose e versão indicada](https://developers.google.com/maps/documentation/android-sdk/maps-compose)
- [Releases Places Android](https://developers.google.com/maps/documentation/places/android-sdk/release-notes)
- [Nearby Search e campos/limites](https://developers.google.com/maps/documentation/places/android-sdk/nearby-search)
- [Autocomplete New e sessões](https://developers.google.com/maps/documentation/places/android-sdk/place-autocomplete)
- [Cobrança Places Android](https://developers.google.com/maps/documentation/places/android-sdk/usage-and-billing)
- [Políticas de armazenamento e atribuição](https://developers.google.com/maps/documentation/places/android-sdk/policies)
- [Ciclo de vida de Place IDs](https://developers.google.com/maps/documentation/places/android-sdk/place-id)
- [Kotlin embutido no AGP](https://developer.android.com/build/releases/agp-9-0-0-release-notes)

## Verificação local e teste no celular

Comandos: `gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --max-workers=2` e `node --test supabase/tests/http/google-place.test.mjs`. Fixtures e mocks locais; não dependem de chave real. `GooglePlacesFlowTest` cobre centro inicial, política de localização autorizada/negada, ausência de mocks, debounce, categorias, movimento, duplicatas, seleção, detalhes, rede e configuração. `GoogleAssessmentBridgeTest` cobre associação Place ID → UUID, local com/sem avaliações, falha de associação, envio pelos 12 critérios, atualização do local/histórico e recompensa de 50 pontos. Testes anteriores continuam responsáveis por revisão, idempotência e duplicação de recompensa. Os testes Node verificam a função com transporte injetado: JWT, validação, cota antes do Google, campo ID, falhas de rede e substituição de IDs. `supabase/tests/004_google_places.sql` verifica privilégios e idempotência da proposta, sem execução remota. A suíte SQL não foi executada nesta sessão; os testes de política de localização não substituem testes de permissão Android em dispositivo.

Resultado final das verificações: **181 testes JVM aprovados, 0 falhas/erros; 10 testes Node da Edge Function aprovados; `assembleDebug` aprovado; `lintDebug` aprovado**. A execução conjunta terminou com `BUILD SUCCESSFUL` (6m41s); log em `build/etapa3-final.log`, XMLs em `app/build/test-results/testDebugUnitTest`, relatório lint em `app/build/reports/lint-results-debug.html` e APK em `app/build/outputs/apk/debug/app-debug.apk`. O lint informa 0 erros e 58 avisos. Há avisos de depreciação nas APIs de metadados/URI de fotos do SDK 6.0.2, ainda disponíveis e usadas conforme o guia de Place Photos (New), além de avisos existentes do projeto. Não foi validada integração remota nem comportamento do SDK em dispositivo com chave real.

Após configurar as credenciais e autorizar o backend, habilitar depuração USB, instalar `app/build/outputs/apk/debug/app-debug.apk` (`adb install -r ...`) e entrar com conta do descartável. Conferir mapa em Mogi sem permissão, recusar/conceder localização aproximada e precisa, mover área, repetir a mesma área, testar categorias e buscar nome nas duas abas. Selecionar sugestão e marcador; abrir local sem avaliação, enviar os 12 critérios, conferir 50 pontos/histórico, repetir/revisar sem novos pontos. Reabrir o local e confirmar a média. Desligar rede, restringir cota de teste, remover chave em outro build e verificar mensagens. Conferir foto, logo/atribuições, TalkBack, teclado, orientação e comparação visual com Figma. Estes testes manuais permanecem pendentes.

Arquivos principais: Gradle/manifest/modelos; `data/places/GooglePlacesRepository.kt`; `MainViewModel`, `ConnectedRoute`, `MainRoute`, `MapHomeScreen`, `SearchScreen`, `EstablishmentDetailScreen`, `RealCityMap`, `GooglePlacePhoto`; contratos `AppRepository`, `AppDataHttp`, `SupabaseAppRepository`; migration/Edge Function/testes e este documento.

Relação dos arquivos criados/alterados (caminhos relativos à raiz):

| Grupo | Arquivos |
| --- | --- |
| Build | `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml` |
| Android | `app/src/main/AndroidManifest.xml`, `app/src/main/java/com/acessamogi/app/AcessaMogiApplication.kt` |
| Modelo | `app/src/main/java/com/acessamogi/app/model/MainModels.kt` |
| Google | `app/src/main/java/com/acessamogi/app/data/places/GooglePlacesRepository.kt`, `MapLocationPolicy.kt` no mesmo diretório |
| Supabase Android | `app/src/main/java/com/acessamogi/app/data/AppRepository.kt`, `app/src/main/java/com/acessamogi/app/data/supabase/AppDataHttp.kt`, `SupabaseAppRepository.kt` no mesmo diretório |
| Interface | Em `app/src/main/java/com/acessamogi/app/ui/main/`: `ConnectedRoute.kt`, `MainRoute.kt`, `MainViewModel.kt`, `MapHomeScreen.kt`, `SearchScreen.kt`, `EstablishmentDetailScreen.kt`, `RealCityMap.kt`, `GooglePlacePhoto.kt` |
| Testes JVM | Em `app/src/test/java/com/acessamogi/app/`: `GooglePlacesFlowTest.kt`, `GoogleAssessmentBridgeTest.kt`, `AppRepositoryContractTest.kt` |
| Backend proposto | `supabase/migrations/202611140001_google_places_draft.sql`, `supabase/functions/google-place/index.ts`, `supabase/functions/google-place/handler.ts` |
| Testes backend | `supabase/tests/004_google_places.sql`, `supabase/tests/http/google-place.test.mjs` |
| Documento | `docs/ANDROID_GOOGLE_MAPS_ETAPA_3.md` |

Marcadores verdes/amarelos/vermelhos representam a faixa da nota Acessa Mogi carregada; azuis representam locais sem nota carregada. Um resultado só diz “Ainda não avaliado” após a leitura do backend confirmar ausência de avaliações; falha/pêndencia de consulta usa “Acessibilidade não carregada”.
