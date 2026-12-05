# Etapa 4.1 — infraestrutura de integração HTTP real

Para o MVP atual, use `supabase/tests/manual-photo-moderation.test.mjs` (PostgreSQL local com schemas sintéticos) e o [roteiro de publicação direta](../../../docs/FOTOS_MVP_PUBLICACAO_DIRETA.md). Os cenários históricos desta pasta usam o contrato da migration inicial.

**Esta entrega prepara os testes; não autoriza nem executa chamadas remotas.** O projeto principal e o Android não são modificados. Nenhuma migração é aplicada por estes scripts.

As 131 assertions SQL e sua limpeza foram aprovadas no descartável **conforme o resultado informado pelo usuário**. Os números HTTP são independentes: nesta preparação, **0 casos HTTP executados / 0 aprovados**. Foram executados apenas 12 testes unitários **offline** de infraestrutura, todos aprovados; eles não comprovam Auth, API, Storage ou integração Android.

## Primeiro comando — seguro e sem rede

Abra PowerShell na raiz do Acessa Mogi:

```powershell
Set-Location -LiteralPath 'C:\Users\kauac\OneDrive\Documentos\AcessaMogi'
pwsh -NoProfile -File .\supabase\tests\http\run-http.ps1 -Mode Plan
```

Isso lista **29 casos: 25 preparados para execução e quatro bloqueados**, sem solicitar chaves e sem conectar. O padrão também é Plan caso você omita `-Mode`. Requer Node.js 20+ e PowerShell; o ambiente atual tem Node 24. Não há `npm install`, SDK externo, Docker, WSL ou Supabase CLI.

Para repetir somente os testes locais de segurança/estrutura:

```powershell
pwsh -NoProfile -File .\supabase\tests\http\run-http.ps1 -Mode Offline
```

Esses testes usam entradas sintéticas explicitamente identificadas como offline. Não substituem os testes HTTP e não alteram seus contadores.

## Arquivos e responsabilidade

| Arquivo | Finalidade |
| --- | --- |
| `run-http.ps1` | Entrada Windows; Plan/Offline sem rede, Run/Cleanup com opção explícita; prompts seguros |
| `run.mjs` | Orquestração, journal, relatórios redigidos e recuperação |
| `guard.mjs` | Bloqueio do principal, validação de origem/manifesto, decodificadores e SQL de limpeza por IDs |
| `transport.mjs` | HTTP real via fetch, TLS padrão validado, sem redirects e sem retries automáticos de mutação |
| `suite.mjs` | Casos reais de Auth, REST, RPC, permissões, avaliações, Storage e gamificação |
| `verified-photo-scenarios.mjs` | Assertions preparadas para publicação/pontos e concorrência de fotos verificadas; bloqueadas no runner |
| `cleanup.mjs` | Remoção de objetos pela API antes de remover contas próprias de teste |
| `cleanup-http-sql.ps1` | Limpeza administrativa posterior e explícita dos locais, sem novos grants ou migrações |
| `png.mjs` | PNGs RGBA pequenos e válidos, com pixels aleatórios exclusivos da execução |
| `offline.test.mjs` | Unitários locais; nunca faz fetch ou abre conexão |

## Proteções e pré-requisitos da execução futura

- Usar exclusivamente o projeto descartável já migrado. Não reaplicar `202611070001_initial_schema.sql`.
- Informar project refs reais e diferentes para descartável/principal. A URL é construída internamente como `https://<testRef>.supabase.co`, e não recebida como URL arbitrária. Não há suporte a domínio customizado, endpoint de outro projeto ou ambiente local nesta entrada HTTP.
- Run/Cleanup exigem **`-AllowRemote`** e digitar `SOMENTE TESTE <testRef>`. Sem essas condições, o processo recusa a execução. O identificador do principal é usado apenas para comparar/bloquear, sem conexão com ele. A conferência dos identificadores no Dashboard continua sendo responsabilidade de quem opera.
- Chaves legadas JWT têm `ref`/`role` conferidos como uma guarda adicional, sem alegar verificação criptográfica local. Chaves publishable/secret opacas têm tipo conferido; a autenticação real continua sendo validada pelo gateway do Supabase. URL fixa e chave errada não fazem o runner conectar ao principal.
- `NODE_TLS_REJECT_UNAUTHORIZED=0` é recusado. Nenhum código desativa TLS ou aceita redirect, inclusive para URLs assinadas. Não há logging de headers, corpos Auth, tokens ou URLs assinadas.
- O backend de testes usa chave secret/service_role somente no processo local confiável para criar/remover fixtures. Clientes A/B usam chave pública e JWT individual. Nenhuma chave administrativa entra no Android.
- Chaves são pedidas por `Read-Host -AsSecureString`, convertidas somente em memória e encaminhadas ao Node por pipe de stdin, não por arquivo, argumento ou `.env`. Senhas aleatórias das duas contas são geradas em memória. Não cole segredos no código, em argumentos de linha de comando ou no chat. Há texto sensível em RAM durante as requisições, como em qualquer cliente autenticado; não se promete apagar todas as cópias imutáveis da memória.
- Admin Auth cria contas com email confirmado e `app_metadata.acessa_http_run`. Não envia convites/emails e não muda a configuração de Auth. CAPTCHA/MFA/provedor de email/configuração de login incompatíveis podem bloquear a execução; não devem ser desativados automaticamente para fazer passar.

## Executar HTTP — somente após uma nova autorização

**Não executar o comando abaixo nesta etapa de preparação.** Após autorização específica:

```powershell
pwsh -NoProfile -File .\supabase\tests\http\run-http.ps1 -Mode Run -AllowRemote
```

O script pede IDs, confirmação do destino e as duas chaves **do descartável**. Não pede senha de banco. Não forneça credenciais do principal. Ele cria duas contas e 51 locais isolados: 50 para a meta de avaliações e um local reservado ao escopo do run. Gera também lotes/fotos da própria execução. Os UUIDs são gravados no manifesto **antes** das operações que podem confirmar uma gravação, inclusive criação de contas com IDs explícitos, suportada pela API administrativa existente.

O Node faz até 600 tentativas de requisição, com timeout de 25 segundos por request, sem repetir automaticamente POST/PATCH/DELETE de resultado desconhecido. Esse limite é do harness, não uma regra de negócio. Não há chamada para criar endpoint, tabela, RPC, grant ou migração. O runner falha no primeiro caso reprovado e marca os seguintes como `NOT_RUN`; a limpeza é tentada no `finally`. Isso evita continuar uma sequência dependente com estado inválido.

Os resultados são apresentados ao fim pelo lançador PowerShell e ficam em um diretório novo em TEMP (`acessa-mogi-http-*`). Nenhum artefato é criado no repositório. Anote o caminho `ARTIFACTS=...`:

- `manifest.json`: project refs, run ID, UUIDs, emails sintéticos `.invalid`, propriedade e estado da limpeza; sem credenciais.
- `report.json`: casos, contagens, motivos fixos redigidos, status, número de requests e horários; sem respostas brutas ou segredos.
- `cleanup-establishments.sql`: operação administrativa por IDs e marcador de propriedade, para etapa separada.
- `cleanup-report.json`: nova evidência quando o operador executar somente recuperação HTTP.

Os testes são sequenciais entre casos; os casos de concorrência liberam vários clientes HTTP na mesma barreira e aguardam todos os resultados, não fazem chamadas sequenciais disfarçadas de concorrentes. Isso exercita competição real de clientes, mas não prova uma ordem interna específica de agendamento do PostgreSQL nem substitui teste de carga prolongado.

## O que foi preparado

| Grupo | Verificações |
| --- | --- |
| Auth real | Criação controlada pela Admin API, login por senha, consulta de usuário, refresh, JWT inválido, logout e refresh revogado |
| Perfil e necessidades | Trigger real de criação, leitura/alteração do titular, isolamento A/B/anon, estatísticas iniciais zeradas |
| Catálogos e importação | Exatamente os 12 IDs em ordem, oito categorias de foto, recursos relacionados, leitura pública, criação administrativa e bloqueio ao cliente |
| Avaliações | Nota zero válida e 50 pontos; 12 booleanos persistidos; todas as notas de 0 a 100%; erros para payload nulo, critérios inválidos/repetidos e UUID inválido |
| Concorrência de avaliação | Mesmo ID/conteúdo; mesmo ID divergente; IDs diferentes para mesmo usuário/local; edições divergentes com revisão antiga; retry da edição salva |
| Erros/JSON | Scalars UUID, revisão inteira, listas, mapas de critérios, datas, nulos, agregados numéricos, RPC void e envelope de erro PostgREST |
| Segurança | Sem leitura/escrita de terceiros; sem INSERT direto em pontos/conquistas; importador sem INSERT de pontos; schema privado não exposto; atestador inacessível ao cliente |
| Consultas públicas | Projeções sem perfil/UUID do autor/nota privada; review com pseudônimo e necessidade opcional nula; média informativa separada |
| Histórico/gamificação | Review sem bônus inventado; pontos/contagens exatos; nenhuma recompensa em edições; Ouro ausente em 49, único após concorrência na 50ª; nenhum badge/nível inventado |
| Storage real, sem verificador | Reserva/retry, upload e download com comparação dos bytes de PNG real, upload sem reserva recusado, titularidade, privacidade, proibição de overwrite, MIME/tamanho recusados, lote sem upload, edição/ocultação e URL assinada própria |
| Pontos de foto negativos | Lote com todos os uploads mas sem atestado: finalizações concorrentes falham e não publicam, pontuam ou geram histórico parcial |

Algumas operações que o SQL não autoriza retornam zero linhas, e isso é conferido pela leitura posterior. Para escrita direta protegida, o teste exige erro de privilégio, não aceita um erro de payload/duplicidade como prova de RLS. Os testes de JSON usam o parser do harness Node; **não aprovam serialização Kotlin ou integração Android**, ainda não implementadas.

O caso de payload maior que 10 MiB é deliberadamente negativo; não é apresentado como imagem válida aprovada. Os PNGs pequenos usados no fluxo positivo de upload são arquivos válidos de verdade, mas o harness não é o verificador de conteúdo do produto.

## Quatro casos bloqueados — nunca contam como PASS

1. Recompensa positiva de **10 pontos por foto validada**.
2. Finalizações simultâneas de lote realmente verificado: uma contribuição e `10 × quantidade`, mesmo com seis chamadas.
3. Mesmo conteúdo canônico atestado em lotes de contas diferentes: um vencedor, um erro específico de conteúdo já remunerado, 10 pontos totais e nenhum histórico parcial do perdedor.
4. JWT realmente assinado que expirou naturalmente: não forjar `exp` de um token inválido e chamar isso de teste de expiração.

As assertions dos três primeiros estão em `verified-photo-scenarios.mjs`, mas não existe adaptador/flag que invente o backend de verificação. O executor padrão mantém os casos bloqueados até uma preparação futura com o verificador real e fixtures de imagem elegíveis do mesmo manifesto. Nenhum endpoint novo foi presumido. Nenhum hash ou atestado administrativo foi inserido para obter sucesso. O cenário de JWT inválido já está preparado e é diferente de um JWT legítimo expirado.

Logout não torna automaticamente todos os access JWTs inválidos: eles podem valer até `exp`. Por isso o teste verifica a revogação do refresh token, sem impor uma regra falsa de invalidação instantânea.

## Interpretar resultados

- `PREPARED`: só catálogo do modo Plan; não executado.
- `PASS`: caso realmente executado contra HTTP e suas assertions satisfeitas.
- `FAIL`: resposta, regra, contrato ou acesso divergente; motivos incluem status HTTP/SQLSTATE quando seguros, sem vazar corpo/segredo.
- `BLOCKED`: dependência real ausente; nunca aprovado.
- `NOT_RUN`: não foi executado por falha anterior.
- `PARTIAL_BLOCKED`: os casos disponíveis passaram, mas ainda há dependências e limpeza SQL separada; não é integração completa aprovada.
- `INCOMPLETE_CLEANUP` / `MANUAL_RECONCILIATION_REQUIRED` / `RUNNING` interrompido: não declarar aprovação/limpeza completa.

`httpExecuted` conta casos tentados, `requests` conta tentativas de requisição e `passed` conta casos que realmente satisfizeram suas verificações. Nenhum deles se confunde com as 131 assertions SQL existentes. Não é possível obter um status de integração total aprovada deste runner enquanto os quatro casos e a limpeza SQL estiverem pendentes. Erro de rede pode ter resultado de gravação desconhecido, mesmo sem resposta; o manifesto conserva todos os IDs necessários para diagnóstico.

## Limpeza: HTTP não tem rollback global

Todas as operações são restritas aos IDs desse run. O runner **não limpa bucket inteiro, não faz purge de usuários e não executa DELETE SQL em Storage**.

1. No `finally`, confere primeiro os marcadores das contas na Admin API e consulta o objeto, sua reserva e o marcador do estabelecimento. Antes do primeiro upload, a ausência do caminho foi conferida e gravada no journal. Só remove bytes com essa linhagem comprovada: a API atual de info de Storage não expõe obrigatoriamente owner_id. Se o campo existir em outra versão, ele também é conferido. A API oficial de Storage remove o objeto; depois o runner exige erro semântico de objeto ausente, não um 404 genérico de rota.
2. Somente se todos os objetos estiverem ausentes, consulta cada conta por ID, confere email e `app_metadata.acessa_http_run`, remove pela Admin API e confirma ausência. As FKs eliminam suas contribuições/ledger por cascata.
3. `HTTP_ABSENCE_CONFIRMED` confirma essa parte. Os estabelecimentos ficam pendentes: o service_role não tem DELETE neles e não ganhará esse grant para facilitar testes.
4. O manifesto e o SQL gerado ficam para limpeza administrativa restrita. O SQL se recusa a apagar locais se as contas ainda existirem, ou se o marcador de propriedade divergir. Confere fontes remanescentes antes do COMMIT.

Após autorização remota, para repetir **apenas a limpeza HTTP** de um run já existente, sem criar contas/locais novamente:

```powershell
pwsh -NoProfile -File .\supabase\tests\http\run-http.ps1 -Mode Cleanup -AllowRemote `
  -ManifestPath 'C:\CAMINHO-DO-RUN\manifest.json'
```

Cleanup continua exigindo os refs/ack/chaves do descartável. Não transforma casos não executados em aprovados. Se houve timeout, Ctrl+C ou morte do processo, o estado pode ser desconhecido. O modo de recuperação sinaliza isso e exige reconciliação manual dos IDs/requests antes de liberar a limpeza SQL; não editar flags para forçar aprovação. Se metadata não comprovar proprietário ou o ambiente responder de modo diferente, a limpeza para preservando os recursos, em vez de apagar algo sem prova.

Quando `cleanup.http` estiver `HTTP_ABSENCE_CONFIRMED`, após autorização de limpeza e com `psql` instalado:

```powershell
pwsh -NoProfile -File .\supabase\tests\http\cleanup-http-sql.ps1 `
  -ManifestPath 'C:\CAMINHO-DO-RUN\manifest.json' `
  -PrimaryProjectRef 'REF_REAL_DO_PRINCIPAL' `
  -SessionPoolerHost 'HOST_REAL_DO_SESSION_POOLER_DO_TESTE' `
  -RootCertificate 'C:\CAMINHO\CA-DO-DESCARTAVEL.crt' `
  -PsqlPath 'C:\Program Files\PostgreSQL\18\bin\psql.exe' `
  -AllowRemoteCleanup
```

Substituir os placeholders pelos valores reais. A senha de banco é solicitada pelo próprio `psql -W`, sem gravação. O script usa Session pooler/5432, `sslmode=verify-full`, CA, `.psqlrc` ignorado e ambiente libpq isolado; regenera o SQL a partir do manifesto validado. Não reaplica migrações. O resultado precisa incluir `HTTP_FIXTURE_CLEANUP_CONFIRMED`; só então atualiza `cleanup.sql` para `SQL_ABSENCE_CONFIRMED`. O relatório HTTP original é preservado como evidência e não vira aprovação total por causa da limpeza.

Os tombstones/digests antifraude não são removidos. Nos cenários disponíveis nenhum atestado válido é criado; quando o verificador existir, o registro de conteúdo remunerado deverá continuar preservado após excluir a conta, como determina o schema. A conferência SQL `002_verify_rollback.sql` é para as fixtures da suíte SQL e **não substitui** a conferência por manifesto HTTP.

## Limites e escopo

O cenário `auth.get_user_refresh_and_invalid_token` envia um bearer malformado para `GET /auth/v1/user`. A rejeição só passa com HTTP 401 ou 403, `error_code=bad_jwt` e sem identidade de usuário na resposta. HTTP 200/qualquer sucesso ou identidade retornada causa `INVALID_JWT_SECURITY_FAILURE`; HTTP 429 ou 5xx causa `INVALID_JWT_OPERATIONAL_BLOCKED` (impedimento, nunca aprovação). Outros status/códigos causam `INVALID_JWT_UNEXPECTED_REJECTION`. O runner interrompe os cenários seguintes e tenta a limpeza em todos esses casos.

O `report.json` registra `cases[].diagnostics.invalidToken` com apenas `status` e `errorCode`, inclusive quando a assertion falha. Códigos fora da lista permitida aparecem como `UNEXPECTED_OR_MISSING`; mensagens, corpos completos, identidades e tokens não são registrados. Esses diagnósticos dependem de uma resposta JSON legível; falhas de rede ou JSON continuam usando os erros do transporte. Os testes locais `node --test supabase/tests/http/offline.test.mjs` usam respostas sintéticas e não comprovam integração real ou rejeição de um JWT com assinatura adulterada.

Não há implementação Android, escolha de SDK, alteração de UI, integração Google Maps ou implantação de verificador nesta entrega. Não são alteradas regras para passar testes: 12 respostas, nota 0–100, 50 por avaliação válida uma única vez, 10 por fotografia realmente validada, Ouro após 50 avaliações, sem limiares para Bronze/Top Contribuidor/Verificado nem níveis fictícios.

Os testes preparados precisam de execução real posterior para confirmar endpoints, códigos e compatibilidade da versão do projeto. Falha de permissão/contrato não será “resolvida” por grants adicionais ou retorno simulado. Payloads sintéticos dos unitários offline nunca entram no relatório HTTP como sucesso remoto. Para autorizar o futuro run, o usuário deve dizer explicitamente para executar os testes no projeto descartável; esta preparação não constitui essa autorização.

Referências primárias dos protocolos existentes: [Auth REST](https://github.com/supabase/auth/blob/master/openapi.yaml), [Admin Auth e IDs explícitos](https://github.com/supabase/auth/blob/master/internal/api/admin.go), [chaves e JWT](https://supabase.com/docs/guides/getting-started/api-keys), [logout](https://supabase.com/docs/guides/auth/signout), [rotas de Storage usadas pelo cliente oficial](https://github.com/supabase/storage-js/blob/main/src/packages/StorageFileApi.ts), [RPC PostgREST](https://docs.postgrest.org/en/v13/references/api/functions.html) e [erros PostgREST](https://docs.postgrest.org/en/v16/references/errors.html).
