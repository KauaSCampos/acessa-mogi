# Acessa Mogi — Etapa 4.1, revisão final

O MVP atual usa a [publicação direta](../docs/FOTOS_MVP_PUBLICACAO_DIRETA.md). As instruções abaixo registram a etapa anterior e seus testes históricos.

## Estado atual: preparação HTTP, sem execução remota

O usuário informou a execução bem-sucedida das **131 assertions SQL**, com rollback/limpeza confirmados, e a correção/validação do runner psql. Essa validação SQL no projeto descartável substitui o status histórico de falta de execução descrito mais abaixo; não é uma validação HTTP nem uma autorização para tocar o principal.

A infraestrutura seguinte está em **[tests/http/README.md](tests/http/README.md)**. Foram preparados 29 casos HTTP, dos quais 25 podem ser tentados sem o verificador e quatro continuam bloqueados. **Nesta entrega: 0 testes HTTP remotos executados / 0 aprovados.** Foram executados 12 unitários offline da infraestrutura, aprovados, sem conexão e sem valor de comprovação de integração real. A migração principal e o Android não foram alterados; nenhum projeto remoto foi acessado pelos scripts nesta preparação.

Primeiro comando, na raiz do repositório, **somente planejamento sem rede**:

```powershell
pwsh -NoProfile -File .\supabase\tests\http\run-http.ps1 -Mode Plan
```

Run/Cleanup exigem nova autorização, `-AllowRemote`, refs distintos de teste/principal, confirmação do destino e chaves em memória. O fluxo positivo de pontuação de fotos continua bloqueado sem verificador real. A limpeza HTTP não usa rollback global: remove arquivos pela API e depois contas próprias; estabelecimentos exigem etapa psql separada, restrita a IDs/marcadores, sem novos grants. Não executar migração novamente nem usar o principal. O guia HTTP documenta os comandos, dependências e critérios de resultado.

## Histórico da preparação SQL anterior à aprovação informada

Os relatos de zero testes SQL, cliente ausente e tentativa falha no SQL Editor abaixo são históricos da preparação anterior. Não substituem o resultado de 131 assertions posteriormente comunicado pelo usuário. Instruções de instalação inicial não são um pedido de reaplicar o schema já existente no descartável.

A migração está em `migrations/202611070001_initial_schema.sql`; a suíte automatizada está em `tests/001_security_integrity.sql`, com conferência somente de leitura em `tests/002_verify_rollback.sql`. **Caminho atual: [PSQL_WINDOWS_GUIDE.md](PSQL_WINDOWS_GUIDE.md)** e runner `tests/run-disposable-psql.ps1`: somente cliente PostgreSQL, SSL verify-full e senha interativa, sem Docker/WSL/Supabase CLI. O procedimento do SQL Editor foi abandonado para a suíte após o erro `3F000` relatado pelo usuário; seu guia fica como histórico, sem inferir causa confirmada. O runner `tests/run-local.ps1` permanece como alternativa local futura. O projeto principal não foi acessado e o Android não foi alterado. **Status: NÃO APROVADO para execução no principal**, sem aprovação real da suíte.

Nesta revisão para psql, o executável não foi localizado no PATH nem nos diretórios usuais. O verificador local do novo runner para antes de qualquer conexão se o cliente não existir. A instalação orientada é exclusivamente **Command Line Tools**, desmarcando servidor, pgAdmin e Stack Builder. A migração principal permanece byte a byte inalterada. Nenhum teste SQL foi executado por esta sessão; a tentativa no SQL Editor informada pelo usuário falhou, sem comprovação das 131 assertions. Não se registra sucesso por preparação dos comandos ou análise estática.

Após instalar o cliente, na raiz do projeto, o comando `& '.\supabase\tests\run-disposable-psql.ps1' -PsqlPath 'C:\Program Files\PostgreSQL\18\bin\psql.exe'` pede os dados não secretos dos projetos/Session pooler/certificado; a senha é pedida pelo próprio psql. O runner recusa identificadores de teste/principal iguais, não executa migração e roda preflight, suíte integral e conferência na mesma sessão. Erro na suíte fecha a conexão, reverte a transação pendente e exige conferência separada com `-VerifyOnly`. O guia contém os comandos completos e critérios de resultado.

## Execução e impedimentos

A migração inicial foi atualizada diretamente porque ainda não foi aplicada. Executar o arquivo inteiro, uma única vez, no SQL Editor como `postgres`, em projeto Supabase com PostgreSQL 15+ e sem os objetos desta migração. Há `BEGIN/COMMIT`; uma falha antes do COMMIT reverte a instalação. O SELECT de relatório posterior é somente leitura e não desfaz uma instalação já confirmada. Não há remoção de tabelas nem importação de mocks. Se o editor mantiver transação abortada, emitir `ROLLBACK` antes de tentar novamente. Não reaplicar após sucesso: mudanças posteriores exigem outra migração. Se houver perda de conexão perto do COMMIT, conferir o estado antes de decidir repetir.

O preflight interrompe antes da criação se PostgreSQL for anterior a 15, se `storage.objects` não possuir `owner_id`/`version`, ou se objetos/buckets do Storage não tiverem RLS habilitada. Políticas existentes não são apagadas nem causam rejeição automática: guardas `AS RESTRICTIVE` impõem as restrições do bucket do aplicativo por AND, mesmo quando permissivas anteriores concedem acesso mais amplo. Os demais buckets permanecem sob suas próprias permissões/políticas. Objetos com nomes já utilizados causam erro. O banco alvo não foi consultado, portanto essas condições não estão confirmadas.

**Não há serviço externo necessário para criar o schema. Há uma dependência operacional obrigatória para pontuar fotografias:** implementar um verificador confiável que baixe e decodifique os arquivos reais e ateste sua impressão digital. Até isso existir, `finalize_photo_batch` recusa fotos sem atestado e não libera pontos. Não há fallback que aceite hash do Android. Isso permite instalar a migração sem abrir uma brecha enquanto o backend de mídia não existe.

Na verificação desta etapa, `psql`, `postgres`, `pg_ctl`, `docker`, `podman` e `supabase` não foram encontrados no PATH, nem instalações correspondentes nos diretórios usuais examinados. Nenhum processo PostgreSQL/Docker/Podman foi encontrado. `wsl.exe --list --quiet` informou que o WSL não está instalado. A consulta ao Service Control Manager do Windows foi negada por permissão; portanto não se afirma a inexistência absoluta de instalações/serviços fora dessas verificações. Não há ambiente de banco comprovadamente descartável disponível. O runner foi invocado e parou no preflight com `Pré-requisitos ausentes: docker, supabase, psql`, antes de criar stack ou fazer conexão.

**Testes SQL executados: 0. Testes SQL aprovados: 0.** Isso significa não executados, não uma reprovação funcional observada. A suíte atual prevê 131 assertions e confere no banco a contagem efetivamente alcançada; previsão não significa aprovação. Foi feita revisão estática; não se declara compilação ou testes SQL aprovados. Antes de usar em produção, executar a migração e a suíte em projeto Supabase descartável pelo SQL Editor (ou stack local descartável), depois validar Auth/Storage via HTTP, verificador de mídia e concorrência. Esta entrega não estabelece conexão com qualquer projeto remoto.

## Referência original e decisões mantidas

A análise anterior dos modelos Kotlin, `MockRepository.kt`, `AccessibilityAssessment.kt`, `EstablishmentPhoto.kt`, fluxos e componentes de produto do Figma Make foi mantida. A revisão confirmou `CHECKLIST_SECTIONS`, `ChecklistScreen.tsx`, `PhotoUploadScreen.tsx`, `HistoryScreen.tsx`, `ProfileScreen.tsx` e os mocks de perfil/contribuição.

| Regra | Origem | Resultado |
| --- | --- | --- |
| 12 critérios em cinco seções | `CHECKLIST_SECTIONS` / modelos Kotlin | Mesmos IDs, chaves, rótulos e ordem; 12 respostas booleanas |
| Nota | `Math.round(marcados / 12 * 100)` | Calculada exclusivamente no servidor; conferência por constraint trigger diferido |
| Checklist válido de 0% | Ajuste explicitamente solicitado nesta etapa, substituindo o bloqueio visual original de envio sem itens positivos | Exatamente 12 respostas persistidas, inclusive todas `false`; não foi inventada resposta “não se aplica” |
| 50 pontos | Confirmação de checklist | Uma transação por checklist; edições não renovam a recompensa |
| 10 pontos por foto | Confirmação de fotos | Uma transação por conteúdo validado exclusivo; repetição de conteúdo não é contribuição nova |
| Fotos e legendas | Oito `PHOTO_TAGS`, `caption || selectedTag` | Categorias originais; legenda vazia recebe a categoria |
| Histórico por lote | Fixtures de 3 fotos/30 pontos e 2 fotos/20 pontos | Uma contribuição por lote e transações individuais por foto |
| Precisão | Verificadas / avaliações, arredondado | Calculada com proteção contra divisão por zero |
| Bronze, Top Contribuidor, Verificado | Somente badges fixos no mock | Catálogo sem limiar e sem desbloqueio automático |
| Ouro | `HistoryScreen.tsx`: 35/50 avaliações | Meta original de 50, contando checklists distintos; edições não avançam o contador |
| Níveis | Nenhuma regra encontrada | Catálogo vazio; nível nulo até definição da regra |
| Review de +20 | Uma fixture, sem fluxo de validação ou envio | Review escrito tem estrutura/histórico, mas não recebe recompensa presumida |

A restrição de um checklist por usuário/estabelecimento é a identidade técnica da contribuição. Agora o titular pode reavaliar as respostas nesse mesmo registro. Não foi criado intervalo de tempo ou mecanismo para ganhar novamente os 50 pontos. A referência não define consenso dos recursos dos locais, limiares dos outros badges, níveis, fluxo de verificação comunitária, estorno de pontos ou recompensa validada de review escrito; essas regras continuam sem invenções.

Os totais do protótipo (23 avaliações, 19 verificadas, 18 fotos, 740 pontos e progresso Ouro 35/50) são fixtures independentes e inconsistentes entre si. Não foram importados como fatos reais. A nota curada dos estabelecimentos também é separada da média dos checklists: há `curated_score` e `curated_ratings_count` opcionais, e uma RPC com contagem e média reais, sem substituir os valores curados por uma regra presumida.

## Alterações desta revisão

- Avaliações com os 12 critérios negativos são válidas, têm nota 0 e concedem 50 pontos na primeira contribuição. `p_selected = ARRAY[]::text[]` é declaração explícita de todos negativos; o servidor sempre materializa as 12 respostas. `NULL` continua sendo payload ausente e é rejeitado. Edições para 0 ou de 0 para outra nota não pagam novamente. Esta alteração vem da instrução atual do usuário; os valores de gamificação do Figma permanecem iguais.
- `update_assessment` edita as respostas e a observação, recalcula nota, incrementa `revision` e invalida `verified`. Mantém ID, autor, local, data original, contribuição, recompensa e progresso de conquista. Usa a revisão esperada para rejeitar sobrescrita de uma edição concorrente; retry com conteúdo já salvo retorna a revisão atual sem nova alteração.
- Envios, finalizações e edições do mesmo usuário são serializados por bloqueio do perfil. Fontes e recompensas têm chaves únicas. O cliente não pode modificar pontos, histórico, verificação, níveis, conquistas ou identificadores das fontes por DML direto.
- Leitura pública ocorre pelas RPCs `list_public_assessments`, `list_public_reviews` e `list_public_photos`, com projeção explícita e limite de 1–100 registros. Tabelas-base de avaliações, reviews e fotos passam a ser legíveis apenas pelo titular. As projeções não retornam `user_id`, perfil, necessidades privadas, observação privada do checklist, lote ou metadados internos de Storage.
- Caminho de objeto passa a ser somente `<photo_id>`, sem UUID do usuário. A autorização de upload consulta a reserva no banco, não um prefixo controlado pelo cliente.
- Duas tabelas privadas protegem a recompensa de fotos: atestados vinculados ao objeto/versão e registro global dos conteúdos já remunerados. Reutilizar os mesmos pixels canônicos sob outro arquivo, lote, estabelecimento ou conta não gera recompensa. O registro de conteúdo permanece após exclusão da foto/conta.
- FKs compostas asseguram que autor e estabelecimento da contribuição correspondam à fonte. No ledger, asseguram também correspondência entre avaliação/lote/foto e a contribuição remunerada. CHECKs limitam os valores a 50 por checklist e 10 por foto. Trigger rejeita UPDATE do ledger e inserção de recompensa de foto sem publicação e prova exclusiva.

## Estrutura e integridade

São **19 tabelas públicas, duas tabelas privadas, três views próprias e 20 funções**, incluindo helpers e triggers.

- Auth/perfis: `profiles` (1:1 com `auth.users`), `accessibility_needs`, `user_accessibility_needs`. Novos usuários recebem perfil vazio por trigger; usuários Auth já existentes recebem perfil durante a migração. Email, senha e tokens permanecem no Auth.
- Locais: `place_categories`, `establishments`, `checklist_sections`, `accessibility_criteria`, `establishment_features`. Coordenadas geográficas e posição do mapa ilustrado são campos distintos. Distância depende da localização do usuário e não é armazenada como fixture compartilhada.
- Avaliações: `assessments`, `assessment_answers`, `community_reviews`. A nota do review escrito é independente do checklist, como em `CommunityReview.kt`.
- Fotos: `photo_categories`, `photo_batches`, `establishment_photos`; `acessa_private.photo_verifications` e `acessa_private.rewarded_photo_content`.
- Contribuições/pontos: `contributions`, `point_transactions`.
- Gamificação: `levels`, `achievements`, `user_achievements`.
- Views: `my_statistics`, `my_history`, `my_achievement_progress`, todas `security_invoker=true`, respeitando RLS.

A relação foto → lote usa `(batch_id, user_id, establishment_id)`. Contribuições referenciam avaliação, review ou lote com autor/local correspondentes. Transações referenciam contribuição e avaliação ou contribuição/lote/foto correspondentes. Cada fonte tem uma contribuição e cada avaliação/foto tem no máximo uma transação. Respostas não podem deixar checklist com quantidade diferente de 12 ou nota incompatível, inclusive no fechamento da transação. As 12 respostas podem ser negativas. Não existem contadores públicos de saldo editáveis.

Checklists e contribuições não têm DELETE concedido ao aplicativo. Exclusão de conta remove suas fontes e ledger por cascata, mas o digest global de foto já remunerada permanece, com referência à foto anulada. A tabela privada não grava usuário ou caminho. O digest não deve ser tratado como automaticamente anônimo: é uma impressão digital de conteúdo, com acesso restrito e retenção antifraude a ser contemplada na política de dados.

Objetos reais de Storage devem ser removidos pela API de Storage antes da exclusão da conta Auth. Não há DELETE SQL de arquivos em produção nem FK alterando tabelas gerenciadas de Storage; o atestado guarda ID/versão e a finalização confere a existência atual do objeto. A administração deve coordenar remoção física e exclusão de conta.

## RPCs e permissões

| Funções | Quem pode executar | Controle |
| --- | --- | --- |
| `submit_assessment`, `update_assessment`, `edit_assessment_note` | `authenticated` | UID da sessão, perfil existente, titularidade, validação dos critérios e bloqueio do perfil |
| `prepare_photo_batch`, `finalize_photo_batch`, `edit_photo` | `authenticated` | Titularidade, manifesto fechado, arquivo reservado, prova confiável, unicidade e bloqueios |
| `submit_community_review` | `authenticated` | Titularidade, ID/conteúdo idempotente, comentário e metadados de publicação explícitos |
| `list_public_assessments`, `list_public_reviews`, `list_public_photos`, `establishment_assessment_statistics` | `anon`, `authenticated` | Apenas projeções públicas fixas; listas paginadas por local |
| `attest_photo_content` | **Somente `service_role`** | Grant exclusivo e checagem de `auth.role()`; vínculo ao objeto, versão, tamanho e MIME |
| Helpers de lock/validação/conquistas e triggers | Sem EXECUTE para clientes ou `service_role` | Uso interno por funções/triggers do proprietário |
| `can_upload_photo`, `can_read_photo` | `authenticated` | Helpers booleanos de RLS, sem exposição de linhas privadas |

Todos os `SECURITY DEFINER` fixam `search_path=''`, qualificam objetos e têm EXECUTE padrão revogado de PUBLIC, anon, authenticated e service_role antes dos grants específicos. Não há SQL dinâmico derivado de parâmetros nas RPCs; o SQL dinâmico da migração usa listas fixas de objetos. Os triggers de validação também são definers para não dependerem da visibilidade RLS do usuário que fecha a transação. O schema privado não deve ser incluído nos schemas expostos da Data API; também não expor `storage` ou `auth`.

RLS está habilitada nas 21 tabelas de domínio, incluindo as duas privadas sem políticas de acesso direto. Perfis e necessidades só permitem edição do titular, com grant de UPDATE restrito a nome/iniciais/username. Tabelas de pontos/conquistas/fontes não concedem escrita direta ao aplicativo. `service_role` recebe EXECUTE do atestador, SELECT de fotos/lotes para o verificador, SELECT/INSERT/UPDATE de `establishments` e `establishment_features` para importação administrativa e SELECT dos catálogos correspondentes. Os outros defaults de escrita nas tabelas públicas de domínio são revogados, inclusive pontos/conquistas. Não é concedido DELETE de estabelecimentos ao importador.

Importações futuras podem usar upsert nessas duas tabelas a partir de backend confiável, com UUIDs estáveis e categorias/critérios válidos, respeitando as FKs. A chave secret/service_role nunca entra no Android; o backend deve autorizar quem dispara a importação e validar o arquivo de entrada. RLS não controla `postgres` nem o `BYPASSRLS` padrão do service_role: a limitação deste último nas tabelas da aplicação também depende dos grants explícitos. Roles, atributos e grants internos de `auth`/`storage` e o papel `supabase_auth_admin` não são modificados. O trigger de provisionamento de perfil permanece SECURITY DEFINER com corpo fixo e sem confiar em metadados do usuário. Compatibilidade real do cadastro, login, upload e download ainda exige testes HTTP; não foi confirmada por simples inspeção.

O bucket `establishment-photos` é privado, até 10 MiB/objeto, com JPEG/PNG/WebP; são limites técnicos, não regras de gamificação. RLS permite INSERT apenas em reserva pendente do titular, com `owner_id` correspondente, e SELECT autenticado de foto própria ou publicada/não oculta. Não há UPDATE/DELETE do cliente nesse bucket: políticas restritivas impedem essas operações e a alteração/remoção/criação substituta do próprio bucket, mesmo com permissivas amplas. Upload com overwrite, move, upsert e reaproveitamento do mesmo objeto ficam bloqueados. **Nenhum GRANT/REVOKE global é aplicado às tabelas gerenciadas `storage.objects` e `storage.buckets`.** Operações autorizadas em outros buckets e o serviço interno do Supabase mantêm seus privilégios. As guardas devolvem `true` fora do bucket da aplicação, sem conceder novas permissões por si mesmas. O service_role continua com BYPASSRLS padrão, necessário à administração confiável do Storage.

Download de mídia é autenticado ou por URL assinada de curta duração. Ocultar a foto impede novos downloads autorizados para terceiros, mas não invalida URL assinada já emitida antes do vencimento. Metadados dos objetos e o acesso administrativo do serviço de Storage continuam no perímetro confiável do Supabase. As projeções públicas do aplicativo não devolvem esses metadados.

Reviews usam pseudônimo/iniciais escolhidos para publicação e necessidade compartilhada opcional; necessidades do perfil nunca são copiadas automaticamente. Texto e legendas são conteúdo que o usuário decide publicar e podem conter dados escritos por ele; SQL não remove PII de texto livre. O checklist público mostra apenas nota, critérios do local, verificação e datas; sua observação é privada.

## Fluxo de checklist

1. Autenticar no Supabase Auth. Android usa URL do projeto, chave publishable/anon e JWT da sessão. Nunca service_role, secret key, senha ou conexão PostgreSQL no aplicativo.
2. `submit_assessment(p_id, p_establishment_id, p_selected, p_note)`: UUID estável e array explícito de IDs positivos. `ARRAY[]::text[]` significa 12 negativos e nota 0; `NULL` não significa avaliação completa e falha. Mesmo ID/conteúdo é retry; ID/conteúdo divergente falha. Outro UUID para o mesmo usuário/local também falha. A primeira criação válida, inclusive de 0%, grava as 12 respostas, nota calculada, contribuição e 50 pontos atomicamente.
3. Para editar, ler `revision` na própria avaliação e chamar `update_assessment(p_id, p_selected, p_note, p_expected_revision)`. A RPC retorna a revisão atual. Alteração divergente com versão desatualizada falha; é necessário reler antes de editar. Retry com conteúdo igual ao persistido retorna sem incrementar novamente. Edição invalida verificação antiga e não gera novos pontos, contribuição ou avanço na conquista.
4. `edit_assessment_note` é mantida para edição simples da observação, com autorização e bloqueio, sem recompensa. Também incrementa revisão/invalida verificação se houver mudança. Para proteção de conflitos em toda a edição, preferir `update_assessment`.
5. Consultar views próprias para histórico/saldo/progresso; consultar RPCs públicas para exibir contribuições de outros usuários.

## Fluxo de fotos e contrato do verificador

1. Fechar o lote no cliente e chamar `prepare_photo_batch(p_id, p_establishment_id, p_photos)`, com manifesto `[{"id":"UUID-DA-FOTO","category":"Elevador","caption":"Painel em braille"}]`. UUIDs devem ser estáveis no retry. Não há limite de quantidade de fotos inventado. Alterar o manifesto de um lote existente causa erro.
2. Fazer upload real pela API/SDK do Supabase Storage em `establishment-photos/<photo_id>`, sem extensão e sem `upsert`. Ler o caminho reservado no próprio registro de foto. A política exige dono correto e reserva existente.
3. **Backend confiável, ainda não implementado nesta etapa:** descobrir objeto/versão pelo Storage, baixar os bytes dessa versão, validar tamanho/formato real, decodificar imagem e calcular impressão digital. Se o objeto mudar durante o download, descartar a tentativa. Não confiar no nome, MIME declarado pelo cliente, EXIF, hash fornecido pelo Android ou simples existência de metadata como validação do conteúdo.
4. Padronizar o algoritmo do backend como RGBA-v1: aplicar orientação EXIF, converter pixels a sRGB RGBA8 (alpha não premultiplicado), serializar prefixo ASCII `acessa-mogi:rgba-v1` seguido de largura e altura como uint32 big-endian e pixels em ordem de linhas, e calcular SHA-256 hexadecimal minúsculo. O mesmo processo deve ser usado para todos os envios. Configuração/decoder devem ser estáveis; metadados e nome de arquivo não entram na impressão digital.
5. Usando credencial **somente no servidor**, chamar `attest_photo_content(p_photo_id, p_storage_object_id, p_storage_version, p_content_sha256, p_byte_size, p_mime_type)`. A RPC verifica a identidade do objeto, proprietário, versão e metadados correntes e grava prova imutável. O banco não baixa nem decodifica bytes; o atestado é a fronteira de confiança explícita. O backend pode ser uma Edge Function ou outro serviço, mas não foi criado/deployado neste escopo SQL.
6. O titular chama `finalize_photo_batch(p_id)`. A RPC bloqueia o lote, confere todos os objetos/atestados e registra os digests em ordem global antes de publicar/pontuar. Digest já remunerado, inclusive de outra conta, ou duplicado no próprio lote rejeita toda a confirmação. Não há publicação, reserva ou pontos parciais. Conteúdo duplicado deve ser retirado na preparação de um novo lote; não é marcado como válido com recompensa zero silenciosamente.
7. Chaves únicas globais de digest impedem duas transações simultâneas de remunerar o mesmo conteúdo. Bloqueios do perfil serializam finalizações do mesmo usuário; ordenação por digest evita aquisição invertida entre usuários. Retry de lote finalizado retorna sem inserir evento ou transações novamente. O mesmo photo_id não pode entrar em outro lote.
8. `edit_photo` edita categoria/legenda/ocultação do titular sem alterar objeto, origem, digest ou recompensa. Ocultar não estorna pontos nem libera o digest para nova recompensa. Limpeza de rascunhos, remoção física e estornos ficam para operação/regra explícita posterior.

A impressão digital canônica bloqueia os mesmos pixels mesmo com novo ID, nome ou metadados; não prova autoria nem detecta todas as variações visuais. Recorte, recompressão com perda, filtros e outros pixels podem produzir digest diferente. Detecção perceptual e moderação são necessárias para ampliar essa proteção e não estão sendo prometidas como resolvidas por SQL. Hash exato de pixels é a proteção técnica implementada; nenhum critério de conquista foi adicionado por causa dela.

## Testes automatizados

`tests/001_security_integrity.sql` é uma suíte SQL sem extensão pgTAP e sem credenciais embutidas, para executar **após** a migração em projeto de teste, como `postgres`. Cria dois usuários, 50 locais para avaliações e um local adicional por importação administrativa, helpers invoker em schema temporário da transação, alterna os papéis reais anon/authenticated/service_role e configura claims somente para simular sessões SQL confiáveis. Cada assertion falha com EXCEPTION se o resultado/SQLSTATE esperado divergir, informando também o código e a mensagem originais. Confere no banco que a suíte completa alcançou exatamente 131 assertions, mostra contagem e marcador `ACESSA_TESTS_PASSED=N`, e executa `ROLLBACK`, revertendo fixtures, políticas auxiliares e helpers. Depois do ROLLBACK há somente um SELECT de relatório para o SQL Editor, sem gravar dados. Esse relatório só vale quando o arquivo inteiro é executado sem erro; executar apenas seu SELECT final não testa nada. Se uma assertion falhar e deixar o editor em transação abortada, emitir `ROLLBACK`. O arquivo `tests/002_verify_rollback.sql` confere separadamente a ausência das fixtures; limpeza sozinha não aprova a suíte.

Cobertura:

- Provisionamento Auth, sessão sem UID, isolamento A/B/anon, perfil/necessidades e tentativa de editar UUID/pontos/níveis/conquistas/helpers.
- Array vazio válido como 12 negativos e nota zero; payload nulo e critérios duplicados/desconhecidos rejeitados; 12 respostas; arredondamento para todas as contagens de 0 a 12; edição para zero sem novos pontos, nota, revisão, retry, conflito de versão e invalidação da verificação.
- Reenvio por mesmo/outro UUID sem duplicar contribuição/recompensa; histórico e estatísticas; constraints diferidos para checklist incompleto e nota adulterada.
- Projeções públicas legíveis por outro usuário/anon sem colunas privadas, tabelas-base isoladas e paginação limitada.
- Upload reservado, caminho de outro titular, rascunho privado, proibição de overwrite/delete/bucket público, ausência de upload/atestado, EXECUTE exclusivo de service_role, prova divergente/nula/imutável, objeto alterado após prova e lote de três fotos com exatamente 30 pontos.
- Políticas permissivas auxiliares amplas são criadas somente no teste para provar que as guardas do bucket não podem ser contornadas. UPDATE/DELETE com RLS são conferidos por zero linhas afetadas, e não por exigir erro de permissão; INSERT proibido continua exigindo erro. Upload, rename, delete e gestão de outro bucket continuam possíveis sob suas permissões próprias. Importação administrativa é testada sem receber DML de pontos/conquistas.
- Reutilização do conteúdo com outro ID/local/conta, duplicação dentro do lote, rollback de publicação/reserva/pontos, digest preservado na exclusão de conta e impossibilidade de remuneração dupla do mesmo objeto.
- FKs de fonte/autor/local, ledger imutável, valor adulterado, fonte de outro autor/local e cascatas de exclusão.
- Ouro antes/depois da 50ª avaliação, retry sem duplicar badge, ausência de níveis e dos desbloqueios sem regras, saldo final exato.

As fixtures de `storage.objects` simulam **somente metadata** em transação de teste; não criam arquivos reais. A suíte usa `SET LOCAL storage.allow_delete_query='true'` apenas para simular a sessão da API e remover metadata de fixtures: versões atuais do Storage têm um trigger nativo que bloqueia DELETE SQL inclusive de zero linhas. O trigger não é desativado/removido, a flag termina no ROLLBACK e não aparece na migração principal. Produção continua removendo arquivos somente pela API. Essa compatibilidade foi conferida na [mudança oficial do Storage](https://github.com/supabase/storage/pull/817).

A suíte atesta hashes artificiais como backend de teste, sem alegar verificar um decoder. Não valida o serviço HTTP, URLs assinadas, bytes reais nem concorrência entre duas conexões simultâneas. Esses testes de integração continuam necessários em ambiente de teste. Os invariantes concorrentes são implementados por locks e índices únicos; não foram declarados testados sob carga. Os 48 testes Android informados não foram alterados nem reexecutados.

Dados de demonstração continuam fora da migração de produção: somente catálogos de domínio entram no schema inicial. As fixtures da suíte estão no arquivo independente e sempre são revertidas; não são seeds de produção.

## Execução manual no SQL Editor — histórico, substituído por psql

**Não usar esta seção para tentar executar novamente a suíte neste ambiente.** Seguir [PSQL_WINDOWS_GUIDE.md](PSQL_WINDOWS_GUIDE.md). As instruções abaixo registram o caminho anterior; o erro reportado não foi usado como justificativa para relaxar transações ou segurança.

Seguir [SQL_EDITOR_GUIDE.md](SQL_EDITOR_GUIDE.md), em projeto Supabase **separado e descartável**, com papel `postgres`. Executar cada arquivo integralmente, em consulta própria e nesta ordem:

1. `migrations/202611070001_initial_schema.sql`: instala o schema com COMMIT, sem fixtures. Resultado final esperado: `MIGRACAO_INSTALADA_TESTES_PENDENTES`, 12 critérios e bucket privado. Não reaplicar após sucesso.
2. `tests/001_security_integrity.sql`: executa todas as assertions e ROLLBACK. Somente se não houver erro, o resultado final esperado é `SUITE_CONCLUIDA_COM_ROLLBACK`, 131 assertions conferidas e schema de teste removido.
3. `tests/002_verify_rollback.sql`: consulta somente de leitura, resultado esperado `LIMPEZA_CONFIRMADA`, booleano `limpo=true` e contadores zero.

Os resultados acima são expectativas para a execução futura, não resultados observados nesta entrega. `FALHOU`, erro do lote, timeout, contagem diferente ou resíduos significam validação pendente/falha; mensagens `OK` de bloqueios esperados não são falhas. Se ocorrer erro, executar `ROLLBACK;` isoladamente e conferir limpeza. Não executar trechos, não trocar ROLLBACK por COMMIT, não relaxar RLS/grants e não conectar ao projeto principal. O guia explica os avisos, a leitura dos resultados e as evidências a guardar.

## Alternativa: comandos para execução local posterior

Instalar Docker Desktop com engine local, Supabase CLI e o cliente PostgreSQL (`psql`), e disponibilizar os três executáveis no PATH. Não é suficiente ter apenas PostgreSQL vazio: a migração depende dos schemas/papéis oficiais Auth e Storage. Não substituir essa infraestrutura por stubs para declarar compatibilidade com Supabase.

Na raiz do Acessa Mogi, executar:

```powershell
Get-Command docker, supabase, psql
docker info --format '{{.ServerVersion}}'
pwsh -NoProfile -File .\supabase\tests\run-local.ps1
```

O runner cria um diretório único em TEMP e usa os seguintes comandos, com verificação de erro entre etapas:

```powershell
# $testRoot é o novo diretório descartável gerado pelo runner, nunca o projeto principal.
supabase init --workdir $testRoot --yes
supabase start --workdir $testRoot
supabase status --workdir $testRoot --output json
# $localDbUrl vem de DB_URL dessa stack; o runner exige localhost/127.0.0.1
# e acrescenta hostaddr=127.0.0.1. Não aceita URL remota fornecida pelo usuário.
psql -X -A -t --dbname $localDbUrl -v ON_ERROR_STOP=1 -f $migration -o $migrationLog
psql -X -A -t --dbname $localDbUrl -v ON_ERROR_STOP=1 -f $suite -o $testLog
supabase stop --workdir $testRoot
```

Os paths absolutos de `$migration` e `$suite` são resolvidos pelo runner a partir deste repositório. O Docker deve usar named pipe/socket local, não engine remota ou TCP. A stack é inicializada vazia, sem copiar previamente a migração para evitar aplicá-la duas vezes. A porta é obtida do status, sem presumir 54322. Não são usados `link`, `db push`, `--linked`, `--remote`, token de nuvem nem configuração do projeto principal. `psql -X` ignora `.psqlrc`, `ON_ERROR_STOP=1` interrompe no primeiro erro e somente o resultado final com exit code zero e `ACESSA_TESTS_PASSED=N` informa quantas assertions SQL passaram. Não deduzir aprovação pela contagem de assertions escritas no arquivo.

O runner para apenas sua própria stack no `finally`, sem `--all`, sem remover diretórios e sem apagar volumes de outros projetos. Configuração/logs ficam no diretório indicado para diagnóstico. Para repetir após uma falha, corrigir os arquivos e chamar novamente o runner, gerando outro projeto local limpo. Não prosseguir para o Supabase principal enquanto a migração ou a suíte falharem.

## Relatório desta execução — 07/11/2026

| Item | Resultado observado |
| --- | --- |
| PostgreSQL/psql, Docker/Podman, Supabase CLI | Não localizados no PATH/diretórios usuais verificados; não há ambiente descartável comprovado |
| WSL | Executável presente; comando informou subsistema não instalado |
| Serviços Windows | Inventário indisponível: acesso ao Service Control Manager negado |
| Runner | Executado; bloqueado por pré-requisitos ausentes antes de criar stack ou conectar |
| Migração em banco real | Não executada |
| Testes SQL executados / aprovados | **0 / 0** |
| Erros SQL de execução encontrados/resolvidos | Não avaliados: nenhuma execução SQL ocorreu |
| Correções funcionais realizadas nos arquivos | 0% válido; retirada de revogações globais de Storage; guardas restritivas por bucket; importação administrativa restrita; regressões correspondentes e flag transacional para fixtures de Storage |
| Gamificação | 50/checklist válido, 10/foto validada, Ouro em 50 avaliações; demais regras indefinidas permanecem ausentes |
| Dados fictícios na migração principal | Nenhum; fixtures apenas na suíte transacional |
| Android / Supabase principal | Não modificados / não acessado |
| **Status final para executar no Supabase principal** | **NÃO APROVADO — falta validação executável** |

Dependências/riscos restantes: compilação e testes reais ainda pendentes; Auth/Storage via HTTP não testados; verificador real de bytes/pixels ainda não implementado (sem ele, fotos não são pontuadas); concorrência entre conexões ainda não exercitada; hashes exatos não detectam todo recorte/filtro/recompressão; URLs assinadas emitidas antes de ocultar foto continuam até expirar; credenciais administrativas e autorização do futuro importador precisam permanecer no backend. A retenção de digests antifraude continua exigindo política de dados. Nenhum desses itens é apresentado como resolvido por análise estática.

Após uma execução real bem-sucedida, registrar o método (SQL Editor ou CLI), a versão do PostgreSQL e, quando disponíveis, as versões de Storage/CLI, data, resultado integral da suíte, conferência de limpeza e testes HTTP de Auth/Storage antes de mudar o status. A CLI não é requisito para o caminho manual. Este relatório não antecipa aprovação futura.

Referências oficiais usadas na revisão: [funções e SECURITY DEFINER](https://supabase.com/docs/guides/database/functions), [RLS e grants](https://supabase.com/docs/guides/database/postgres/row-level-security), [schema do Storage e versões](https://supabase.com/docs/guides/storage/schema/design) e [owner_id](https://supabase.com/docs/guides/storage/security/ownership).
