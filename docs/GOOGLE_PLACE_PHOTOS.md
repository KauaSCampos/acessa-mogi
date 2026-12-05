# Fotografias reais — integração Android

**Histórico:** a decisão do MVP suspendeu completamente as fotos Google. O APK atual usa fotos da comunidade com aprovação manual. Consulte `FOTOS_MVP_MODERACAO_MANUAL.md`; a propriedade local abaixo não reativa fotos Google neste MVP.

Esta entrega substitui a proposta de fotos desativadas descrita no relatório anterior. Não altera migrations, Edge Functions, autenticação, avaliações ou gamificação. Não ativa faturamento nem altera chaves.

## Configuração

A integração Google está habilitada por padrão neste APK. Para desativá-la completamente, incluir em `local.properties`:

```properties
GOOGLE_PLACE_PHOTOS_ENABLED=false
```

Recompilar com `gradlew.bat :app:assembleDebug` e reinstalar o APK. O BuildConfig gerado impede tanto a solicitação de metadados de fotos no Nearby/Details quanto as solicitações de imagem ao Google. A leitura alternativa de fotos já publicadas no Supabase continua disponível. Para reativar, usar `true` e recompilar. Não há necessidade de alterar a chave ou remover código.

Neste computador, a validação usou o JDK completo, sem alterar configurações globais:

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk-25'
.\gradlew.bat '-Dorg.gradle.java.installations.auto-detect=false' '-Dorg.gradle.java.installations.auto-download=false' '-Dorg.gradle.java.installations.paths=C:\Program Files\Java\jdk-25' :app:assembleDebug --no-daemon --no-configuration-cache
```

## Recuperação e carregamento

- Nearby Search e Place Details incluem `PHOTO_METADATAS` apenas quando fotos estão habilitadas e o circuito de autorização/cota não está bloqueado. Mantêm os tipos, raio, limite e controles anteriores de busca.
- O catálogo mantém a primeira ordem recebida para cada Place ID enquanto o estabelecimento continua nos resultados exibidos. A primeira foto é a capa consistente de cartão, busca e detalhes. Todos os metadados retornados são preservados nesse catálogo transitório; fotos adicionais não são baixadas sem um componente que as utilize.
- Quando o Nearby fornece campo ausente ou lista vazia, uma única consulta Place Details por Place ID é permitida, solicitando `ID` e `PHOTO_METADATAS`. A resposta completa pode substituir o registro incompleto. Campo ausente em Details é uma condição desconhecida/erro de metadados, não uma confirmação de ausência de fotos; lista explicitamente vazia em Details é registrada como retorno vazio dessa API. Não há repetição automática.
- A imagem é solicitada por `FetchResolvedPhotoUriRequest` do SDK oficial, limitada a 800 × 500 pixels, e carregada de modo assíncrono. Não há scraping, construção manual de URLs de fotos nem cópia para o banco.
- Uma fila prioriza componentes efetivamente visíveis. No máximo dois estabelecimentos são carregados ao mesmo tempo, com no máximo um carregamento progressivo fora da área visível. Os demais resultados atuais são atendidos progressivamente sem precisar abrir seus detalhes.
- Um mesmo Place ID compartilha o carregamento e a imagem em memória entre seus componentes. Respostas repetidas/reordenadas que mantêm esse ID nos resultados não solicitam a foto novamente. Mudanças de distância não invalidam o carregamento.
- Resultados removidos, saída da tela e segundo plano cancelam trabalho desnecessário. A memória de imagens/metadados é limitada ao conteúdo atual da interface; não existe arquivo, cache de disco, banco ou arquivo histórico de fotos Google. Ao retornar de segundo plano ou revisitar resultados já descartados, pode ser necessária uma solicitação nova. Não prometemos cache permanente de sessão, pois as políticas restringem armazenamento/reutilização de conteúdo.
- Cancelamento do SDK é de melhor esforço: cancelar uma solicitação já enviada não garante cancelamento da cobrança do evento.

## Apresentação e Figma

Referências consultadas: `referencias/figma/src/app/components/MapHomeScreen.tsx`, `SearchScreen.tsx` e `EstablishmentDetail.tsx`.

Os espaços existentes são preenchidos com `ContentScale.Crop`: cartões com largura de 190 dp e imagem de 90 dp; imagem da busca de 64 dp; capa de detalhes com altura de 200 dp. Bordas, espaçamentos, seleção e navegação são preservados. A imagem não altera as dimensões durante o carregamento.

Essas referências não apresentam galeria de visualização nos detalhes. A tela de fotos existente serve para adicionar contribuições, não para navegar nas fotos Google. Portanto, não foi criada galeria nem alterada a navegação. Uma futura galeria pode consumir os demais metadados, mediante desenho aprovado, sem descarregar todas as imagens antecipadamente.

Autoria HTML e links fornecidos pelo Google aparecem junto à foto, em área rolável, com logotipo Google Maps. A atribuição ocupa uma faixa sobre a imagem sem mudar suas dimensões. Nos detalhes, a faixa fica acima dos 24 dp sobrepostos pelo corpo da página. Essa faixa obrigatória é a diferença visual necessária em relação às imagens demonstrativas sem atribuição do Figma. Para evitar nomes truncados, os textos de autoria mantêm o conteúdo completo no TextView, com links e rolagem.

## Alternativa Supabase e ausência de imagem

Se o Google não fornecer uma imagem utilizável ou estiver desabilitado/bloqueado, o aplicativo usa a sessão existente para:

1. Consultar `resolve_google_place`, somente leitura, sem chamar a Edge Function de cadastro.
2. Consultar `list_public_photos` para o estabelecimento já cadastrado, somente fotos publicadas e não ocultas.
3. Ler o objeto no bucket privado `establishment-photos`, pelo endpoint autenticado, sujeito às políticas existentes.

Não transforma o bucket em público nem gera URL pública/assinada. A sessão não é passada ao carregador de imagens Google. A resposta do Storage é limitada a 10 MiB e tipos JPEG/PNG/WebP. Identidade do estabelecimento e caminho do objeto são conferidos. Nenhuma operação remota foi executada na validação.

O fluxo de contribuição atual mantém fotos temporárias locais; ele não foi convertido em publicação remota. Rascunhos locais não são usados como se fossem fotos publicadas. Se não existir foto remota permitida, ou ocorrer falha, permanece o placeholder neutro “Sem imagem”. Durante o carregamento aparece “Carregando imagem…”, sempre nas mesmas dimensões. O modo conectado não recebe fotografias genéricas de outros locais.

## Erros e custos

Não há repetição automática ilimitada. Cada resultado mantém estado final de sucesso, ausência ou erro. `REQUEST_DENIED` (9011), `OVER_QUERY_LIMIT` (9010), erros de configuração/cota e HTTP 401/403/429 bloqueiam novas solicitações Google de fotos na instância atual; uma solicitação que já estava em andamento pode terminar. Uma nova sessão/processo pode tentar novamente, ou a integração pode ser desativada pela propriedade acima.

Logs Android usam somente a tag `PlacePhotos` e códigos/frases fixas, sem exception messages, URLs, tokens, metadados ou chaves. Para observar no computador:

```powershell
adb logcat -v time -s PlacePhotos:D '*:S'
```

A ausência de faturamento ativo não garante funcionamento das fotos nem ausência de cobranças futuras se o faturamento for ativado. Segundo a documentação oficial, Places exige faturamento habilitado. O funcionamento observado de Maps/Nearby não constitui confirmação de funcionamento das fotos. A validação real deve ser feita manualmente pelo usuário.

A tabela pública consultada informa franquia de 1.000 eventos de fotos/mês e primeira faixa paga de US$ 7 por 1.000 eventos. Nearby Search Pro tem franquia de 5.000 eventos/mês e primeira faixa paga de US$ 32 por 1.000. O campo de metadados de fotos está no mesmo nível Pro do Nearby já usado; recuperar a imagem gera um evento distinto. Valores podem variar/mudar. Franquia e aviso de orçamento não devem ser considerados garantia de custo zero. Nesta implementação, uma busca com 20 resultados pode gerar até 20 carregamentos de capa, conforme disponibilidade, sem contar chamadas Nearby existentes.

Fontes oficiais:

- https://developers.google.com/maps/documentation/places/android-sdk/place-photos
- https://developers.google.com/maps/documentation/places/android-sdk/data-fields
- https://developers.google.com/maps/documentation/places/android-sdk/policies
- https://developers.google.com/maps/documentation/places/android-sdk/usage-and-billing
- https://developers.google.com/maps/billing-and-pricing/pricing
- https://developers.google.com/maps/documentation/places/android-sdk/reference/com/google/android/libraries/places/api/net/PlacesStatusCodes

## Teste manual no celular

1. Instalar o APK debug sobre a versão anterior, com a mesma assinatura.
2. Abrir Mapa e aguardar o preenchimento progressivo das capas; rolar Perto de você e conferir tamanho constante e prioridade das imagens visíveis.
3. Abrir detalhes de um local com foto já carregada: a capa deve ser a mesma. Conferir atribuição/links, recorte, botões e ausência de sobreposição pelo corpo da página.
4. Conferir a imagem na aba Buscar, quando houver resultados exibidos.
5. Alternar categorias, mover o mapa e conferir que os lugares retidos reutilizam a imagem. Confirmar categorias Farmácia/Banco, distâncias e localização anteriores.
6. Conferir um local sem foto Google: se houver foto publicada e autorizada no Supabase, ela deve ser usada; caso contrário, placeholder.
7. Testar sem rede: a interface permanece navegável e não entra em repetição contínua. Verificar códigos seguros no log se houver erro de cota/autorização.
8. Para testar desligado, recompilar com a propriedade `false`: nenhuma nova solicitação Google de foto/metadados deve ocorrer.

Testes automatizados usam fontes e respostas sintéticas, sem chamar Google ou Supabase. A aparência e disponibilidade de fotografias reais sem faturamento ainda dependem dessa validação manual.

## Resultado da validação da integração inicial

A correção posterior de carregamento, seus estados explícitos, limites e logs estão em `DIAGNOSTICO_FOTOS_LOADING.md`. Os logs de diagnóstico agora são exclusivos do build debug e usam nível D.

- JVM: 240 testes aprovados, zero falhas/erros; 21 testes novos de fotografias e fallback.
- Node: 31 testes aprovados, zero falhas.
- Lint: zero erros, 60 avisos e uma sugestão.
- APK debug compilado com sucesso, com `GOOGLE_PLACE_PHOTOS_ENABLED=true` confirmado no BuildConfig gerado.
- Arquivo: `app/build/outputs/apk/debug/app-debug.apk`.
- Nenhuma chave ou credencial foi encontrada no log final sanitizado.
- Nenhuma solicitação real às APIs Google ou Supabase foi executada. O APK desta entrega não foi instalado nem iniciado automaticamente no celular, pois a abertura do mapa ativa o carregamento real das fotos.

## Arquivos desta entrega

| Arquivo | Alteração |
| --- | --- |
| `app/build.gradle.kts` | Propriedade de ativação convertida em BuildConfig. |
| `GooglePlacesRepository.kt` | Reaproveitamento de metadados da busca e de Details. |
| `AndroidPlacePhotos.kt` | Adaptador SDK, cancelamento, leitura assíncrona e diagnósticos seguros. |
| `PlacePhotos.kt` | Catálogo transitório, fila com prioridade, deduplicação e fallback. |
| `MainViewModel.kt` | Controlador por instância, limpeza ao trocar de conta e fallback com identidade atual. |
| `MainRoute.kt` | Escopo de exibição, ciclo de vida e compartilhamento da imagem entre componentes. |
| `GooglePlacePhoto.kt` | Renderização, visibilidade, placeholder e atribuição. |
| `MainComponents.kt` | Capas Google no componente compartilhado de cartões e busca. |
| `EstablishmentDetailScreen.kt` | Capa e posição da atribuição fora da área sobreposta. |
| `AppRepository.kt` | Contrato opcional de leitura da capa da comunidade. |
| `SupabaseAppRepository.kt` | Consulta aos RPCs de leitura existentes, sem provisionamento. |
| `AppDataHttp.kt` | Download autenticado restrito ao bucket e projeto existentes, com limite de tamanho. |
| `PlacePhotosTest.kt` | Testes offline de capa, concorrência, deduplicação, prioridade, cancelamento e erros. |
| `AppRepositoryContractTest.kt` | Testes offline do fallback e ausência de cadastro/gravação. |
| `docs/GOOGLE_PLACE_PHOTOS.md` | Configuração, comportamento, limites, custos e roteiro manual. |
