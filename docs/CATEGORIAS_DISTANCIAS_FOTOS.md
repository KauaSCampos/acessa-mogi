# Categorias, distâncias e proposta de fotografias

## Implementado

Farmácias e bancos podiam ser classificados como Compras porque `store` precedia os tipos específicos. Os tipos originais do Google agora são preservados; os filtros verificam todos eles, independentemente da categoria principal de apresentação. Banco também aceita `atm`. As buscas específicas por categoria já existiam e continuam usando raio de 1.500 m, até 20 resultados, deduplicação por Place ID e os controles existentes de frequência/área. Todos continua sendo uma busca geral limitada a 20 resultados, sem garantia de inventário completo. Falhas de API são diferenciadas de respostas vazias.

As distâncias usam Haversine entre a localização efetiva do usuário e as coordenadas de cada estabelecimento. O centro da câmera e Mogi das Cruzes nunca substituem uma origem desconhecida. A formatação usa metros abaixo de 1 km e quilômetros a partir de 1 km, com indicação “em linha reta”. Os componentes existentes de cartões, marcador e detalhes recebem esse valor. Uma janela nativa de marcador já aberta pode exigir nova seleção para redesenhar seu texto; cartões e detalhes acompanham a atualização de estado. A aplicação não reabre automaticamente janelas de marcadores nem move a câmera para atualizar uma distância.

As atualizações de localização em primeiro plano servem somente aos rótulos: intervalo solicitado de 30 segundos, mínimo de 15 segundos e deslocamento mínimo de 10 m, respeitando localização aproximada ou precisa. Não fazem chamadas Places nem alteram a câmera. A última posição real permanece na memória do ViewModel durante pausas, trocas de aba e falhas temporárias do provedor. Uma nova posição válida a atualiza; revogar a permissão a remove. Sem nenhuma posição válida obtida nesta sessão, as distâncias ficam ocultas. A solicitação automática de permissão e a centralização existentes foram preservadas.

## Fotografias: proposta, sem implementação nova

Foi encontrada uma tentativa automática de carregamento de fotos já existente em `GooglePlacePhoto.kt`. Ela foi bloqueada nesta entrega para respeitar a ausência de aprovação. Nenhuma solicitação de foto foi executada nos testes.

O SDK atual oferece metadados `PHOTO_METADATAS` e resolução de imagem por `FetchResolvedPhotoUriRequest`. O compilador marca essas APIs como obsoletas na versão atual: uma implementação futura deve confirmar a alternativa suportada e sua compatibilidade com o visual personalizado antes de adotá-la.

Proposta futura:

1. Solicitar `PHOTO_METADATAS` no Nearby existente; a tabela oficial classifica esse campo como Nearby Search Pro. Isso evita buscar Place Details separadamente para cada cartão. Para locais abertos por Place ID fora dessa busca, consultar apenas os campos necessários sob demanda.
2. Resolver uma imagem apenas quando necessária/visível, sem carregar antecipadamente todos os cartões. Detalhes podem solicitar uma imagem maior. Definir dimensões e controles de uso antes da ativação.
3. Manter o espaço visual atual quando não houver foto, houver erro ou a funcionalidade estiver desativada. Não apresentar fotos de outros locais.
4. Exibir as atribuições de autores fornecidas, com links exigidos, e a atribuição Google Maps apropriada junto ao conteúdo. Não armazenar permanentemente imagens, metadados ou URLs no Supabase/disco; revisar os termos específicos de cache antes da implementação. Place IDs têm tratamento distinto nas políticas.

Custos públicos consultados: fotos têm franquia de 1.000 eventos/mês e primeira faixa paga de US$ 7 por 1.000. Nearby Search Pro tem 5.000 eventos/mês e US$ 32 por 1.000 na primeira faixa paga. Place Details depende dos campos: somente IDs/metadados de fotos estão na categoria Essentials (IDs Only), enquanto nome/endereço e outros campos podem mudar o SKU. Franquia não é bloqueio automático de cobrança. Valores podem mudar e variar por contrato/região/impostos.

O Google exige faturamento habilitado para o Places SDK. O funcionamento observado de Maps/Nearby não garante o funcionamento de fotos sem faturamento. Para manter esta entrega sem risco adicional de consumo de fotos, elas continuam desativadas. Nenhum faturamento, chave, Supabase ou Edge Function foi alterado.

Fontes:

- https://developers.google.com/maps/documentation/places/android-sdk/data-fields
- https://developers.google.com/maps/documentation/places/android-sdk/place-photos
- https://developers.google.com/maps/documentation/places/android-sdk/policies
- https://developers.google.com/maps/documentation/places/android-sdk/usage-and-billing
- https://developers.google.com/maps/billing-and-pricing/pricing

## Validação manual pendente

Validação da entrega anterior: 217 testes JVM e 31 testes Node aprovados, sem falhas. Foram adicionados 24 testes JVM para categorias, filtros, coordenadas, cálculo/formatação de distâncias e estados de busca. APK debug compilado. Lint: zero erros, 60 avisos e uma sugestão; há avisos de APIs de fotos obsoletas no código preexistente, que permanece desativado.

Correção posterior dos cartões: mantidas largura de 190 dp, imagem de 90 dp, margem interna de 12 dp, cantos de 16 dp e espaçamento entre cartões de 12 dp. Nome ocupa duas linhas reservadas, com reticências quando necessário; categoria e distância têm áreas separadas, e a distância reserva duas linhas. Selo e avaliações usam uma linha. Dessa forma, textos curtos/longos e a ausência de distância não alteram as posições dos campos. A altura acompanha a escala de fonte do Android, mantendo os cartões uniformes sem impor uma altura fixa que corte fontes maiores. A seleção e o clique continuam usando os callbacks existentes.

Validação desta correção: 219 testes JVM e 31 testes Node passaram, sem falhas. Lint: zero erros, 60 avisos e uma sugestão. APK debug final compilado e instalado no aparelho conectado, preservando os dados. A primeira tentativa dos dois testes instrumentados não encontrou a hierarquia Compose porque o celular estava bloqueado/em repouso. Após o desbloqueio pelo usuário, ambos passaram no aparelho: igualdade de largura, altura e alinhamento superior entre cartões com nomes curtos/longos, distância presente/ausente e diferentes estados de avaliação, nas escalas de fonte 1,0 e 1,5; cliques nos dois cartões também foram confirmados. Isso valida os componentes isolados, não o fluxo real de mapa/GPS. Nenhuma chamada real ao Google/Supabase foi executada pelos testes.

Os novos testes JVM cobrem preservação da origem após resultados Nearby, troca de categoria/aba, resposta vazia e resposta atrasada; atualização por nova posição válida; rejeição de coordenadas inválidas; limpeza por revogação e necessidade de uma posição nova após reautorizar. Um erro temporário de arquivo gerado em `app/build/test-results` foi resolvido removendo somente essa saída antes de repetir a validação.

Instalar o APK debug com a mesma assinatura para preservar dados. Validar Farmácia, Banco (incluindo caixas eletrônicos), Todos e demais categorias. Testar numa área com estabelecimentos conhecidos, lembrando do raio e do limite de resultados. Comparar resposta vazia com falha de rede.

Com localização autorizada, conferir metros/km nos cartões, selecionar um marcador e abrir seus detalhes. Mover a câmera e confirmar que a origem da distância continua sendo o usuário. Deslocar-se fisicamente e conferir atualização dos rótulos sem reposicionamento automático. Testar permissão aproximada, localização desativada e permissão revogada: nenhuma distância fictícia deve aparecer. Fotos devem permanecer desativadas.

Os testes automatizados usam simulações e não confirmam a cobertura real do Google na região nem o funcionamento no celular. Nenhuma chamada real ao Google ou Supabase integra essa validação automatizada.
