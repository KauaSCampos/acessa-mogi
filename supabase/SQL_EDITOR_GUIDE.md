# Validar pelo SQL Editor — passo a passo

**Procedimento histórico: execução da suíte pelo SQL Editor abandonada após o erro 3F000 relatado. Use agora [PSQL_WINDOWS_GUIDE.md](PSQL_WINDOWS_GUIDE.md), com cliente psql no Windows.** Não retire BEGIN/ROLLBACK para tentar contornar o erro; sua causa ainda não foi confirmada. O conteúdo abaixo é mantido como referência do procedimento anterior.

**Situação atual: preparado para execução manual; nenhum teste SQL executado ou aprovado por esta entrega.** A suíte contém 131 assertions previstas. A quantidade só poderá ser registrada como aprovada depois da execução integral, sem erro, no banco de testes.

Você não precisa de Docker, terminal, Supabase CLI, `psql` ou extensão pgTAP. Precisa de acesso administrativo a um **projeto Supabase novo, separado e descartável**. O projeto principal não faz parte deste procedimento.

## 1. Escolha o projeto correto

1. Entre no Dashboard do Supabase e crie/abra o projeto separado, por exemplo **Acessa Mogi — Validação Descartável**. Aguarde terminar a inicialização.
2. Confira o nome e o identificador do projeto nas configurações e na URL do Dashboard (`.../project/IDENTIFICADOR/...`). O identificador precisa ser **diferente do projeto principal**. O nome do banco `postgres` não identifica o projeto: os dois podem ter esse mesmo nome de banco.
3. Use um projeto sem tabelas personalizadas, usuários reais ou arquivos reais. Não envie imagens pela interface durante esta validação. Feche as abas do projeto principal para evitar confusão.
4. Abra **SQL Editor** e mantenha o papel de banco **postgres**, se houver seletor de papel. Não selecione `anon` ou `authenticated`: a suíte alterna esses papéis internamente para testar as permissões.

Não compartilhe senha, secret key ou service_role. Nenhum arquivo abaixo pede essas credenciais ou contém um comando para conectar ao projeto principal.

## 2. Instale a estrutura — uma única vez

1. Abra o arquivo [migrations/202611070001_initial_schema.sql](migrations/202611070001_initial_schema.sql) no editor de texto do seu computador.
2. Copie **todo** o conteúdo, incluindo o `BEGIN`, o `COMMIT` e o `SELECT` final.
3. No SQL Editor do projeto descartável, crie uma nova consulta, com um nome como **01 — Estrutura Acessa Mogi TESTE**. Cole o arquivo inteiro como texto SQL, sem cercas de Markdown (` ``` `), sem `psql` e sem `\i`.
4. Remova qualquer seleção parcial de texto: o botão **Run / Executar** deve executar o arquivo inteiro. Se houver opção de limite de resultados, use **No limit / Sem limite**.
5. Confira novamente o projeto descartável e execute. Se o Dashboard pedir confirmação sobre operações de alteração do banco, só confirme depois dessa conferência.
6. Aguarde o fim. O último resultado esperado é uma linha com:

| Coluna | Valor esperado depois de executar |
| --- | --- |
| `status` | `MIGRACAO_INSTALADA_TESTES_PENDENTES` |
| `papel` | `postgres` |
| `criterios` | `12` |
| `bucket_privado` | `true` |
| `postgres_version` | Versão real do servidor, 15 ou posterior |

Esse resultado confirma instalação, **não aprovação dos testes**. O schema e os catálogos permanecem no projeto de teste por causa do `COMMIT`, para a próxima etapa. A migração não cria pessoas, estabelecimentos ou contribuições fictícias.

Se aparecer qualquer erro, pare aqui e consulte a seção de falhas. Não execute a suíte antes de a migração terminar corretamente. Não repita a migração após uma instalação bem-sucedida: ela é inicial, não uma atualização idempotente. Não use `DROP`, não remova RLS e não conceda privilégios extras para contornar erros.

Se a conexão cair perto do COMMIT, a estrutura pode já ter sido instalada mesmo sem aparecer o relatório. Guarde o erro e confira o estado antes de repetir; o SELECT posterior não desfaz uma instalação já confirmada.

## 3. Execute todos os testes e reverta as fixtures

1. No mesmo projeto descartável e com papel `postgres`, crie outra consulta: **02 — Testes Acessa Mogi COM ROLLBACK**.
2. Abra [tests/001_security_integrity.sql](tests/001_security_integrity.sql), copie e cole **todo** o arquivo.
3. Confira que o início contém `BEGIN` e que o fim contém `ROLLBACK` seguido de um `SELECT` de relatório. **Não troque o ROLLBACK por COMMIT; não retire linhas; não execute por partes.**
4. Execute a consulta inteira uma única vez e aguarde terminar.
5. Só considere a execução concluída se **não houver erro** e o último resultado apresentar:

| Coluna | Valor esperado somente após execução integral |
| --- | --- |
| `status` | `SUITE_CONCLUIDA_COM_ROLLBACK` |
| `assertions_conferidas_antes_do_rollback` | `131` |
| `schema_de_teste_removido` | `true` |

A contagem 131 é um contrato conferido no banco **antes** de reverter os dados: se a quantidade efetiva for diferente, a suíte lança erro e não chega normalmente a esse relatório. Não é uma declaração de aprovação antecipada. O relatório final só tem valor se o **arquivo completo** foi executado sem erro; executar apenas o SELECT final não testa nada.

Mensagens intermediárias `OK: ... [SQLSTATE=42501]` indicam que um bloqueio de permissão esperado funcionou. Elas não são erros pendentes: o helper captura a tentativa proibida e confere o código. Se o editor mostrar múltiplos resultados/mensagens, também poderá aparecer `ACESSA_TESTS_PASSED=131`. Não é necessário depender da exibição de notices, porque há uma linha de resultado após o ROLLBACK.

A suíte cria usuários, estabelecimentos, objetos de **metadata**, saldos e políticas auxiliares **somente dentro da transação**. O ROLLBACK remove essas fixtures, os helpers e as políticas de teste. Não são enviados arquivos reais ao Storage. O schema da aplicação criado na etapa 2 é preservado.

## 4. Confirme que não sobrou dado de teste

1. Crie outra consulta no mesmo projeto: **03 — Conferência de limpeza**.
2. Cole **todo** o arquivo [tests/002_verify_rollback.sql](tests/002_verify_rollback.sql) e execute como `postgres`.
3. O resultado deve conter `status = LIMPEZA_CONFIRMADA`, `limpo = true`, `schema_de_teste_presente = false` e **todos os contadores iguais a 0**.

Essa consulta é somente leitura; não tenta apagar nada. Ela verifica usuários, perfis, locais, recursos, avaliações, fotos, lotes, contribuições, pontos, conquistas, metadata de Storage, políticas auxiliares, digests e atestados de teste. Respostas/necessidades associadas também são protegidas pelas FKs para esses registros.

**Limpeza sozinha não comprova aprovação:** a consulta também retorna limpa se ninguém tiver executado os testes. Guarde o resultado integral da etapa 3 junto do resultado da etapa 4.

## Se aparecer erro

Qualquer erro no painel do editor, timeout ou ausência do resultado final da suíte significa **execução não validada**, mesmo que tenham aparecido vários `OK` antes. Se houve falha, execute apenas isto em uma nova consulta, antes de investigar:

```sql
ROLLBACK;
```

Um aviso de que não existe transação ativa pode ocorrer se a conexão já a tiver revertido; não transforma a execução anterior em aprovada. Depois execute o arquivo de conferência de limpeza. Se ele apontar resíduos, **pare e guarde o resultado**; não faça exclusões manuais nem tente uma limpeza destrutiva.

| Mensagem/sinal | O que significa e como proceder |
| --- | --- |
| `FALHOU: ...` | Uma assertion não passou. Guardar a mensagem completa, inclusive SQLSTATE e contexto. Não marcar a suíte como aprovada. |
| `SQLSTATE esperado: ...; obtido: ...` | A operação retornou comportamento diferente do esperado. A mensagem original é incluída para diagnóstico. Não conceder mais permissões para “fazer passar”. |
| `contagem da suíte ... Esperadas 131 ...` | O arquivo foi alterado, está incompleto ou a contagem do harness precisa de correção. Não confiar em um número mostrado por trecho isolado. |
| `permission denied` / `must be owner` / `42501` como **erro do lote** | O papel/permissão de execução não é o esperado, ou existe incompatibilidade com o ambiente. Confirmar `postgres` e o projeto; manter as regras de segurança. |
| `Migração ausente/incompleta` / `relation ... does not exist` | A instalação não terminou ou a suíte está em outro projeto. Voltar à conferência da etapa 2. |
| `already exists` / `duplicate key` como erro do lote | Projeto reutilizado, migração reaplicada ou fixtures preexistentes. Não apagar tabelas automaticamente; preferir um novo projeto descartável se for necessário começar do zero. |
| `current transaction is aborted` / `25P02` | Houve erro anterior. Executar `ROLLBACK;`, guardar o primeiro erro e conferir limpeza. |
| `statement timeout`, cancelamento ou erro de rede | Resultado inconclusivo. Não dividir a suíte em pedaços para tentar obter aprovação; guardar erro e verificar limpeza. |
| `FALHA_NA_LIMPEZA` / `FALHA_HA_RESIDUOS` | A reversão/conferência não atingiu o estado esperado. Interromper e investigar. |
| Apenas `Success. No rows returned` | Não comprova a execução integral; os arquivos preparados têm um SELECT final. Não repetir a migração cegamente nem declarar testes aprovados. |

O SQL Editor tem limite próprio de tempo de execução; aumentar um timeout SQL não garante remover esse limite do Dashboard. As assertions são em lote para manter a transação; em caso de timeout, o script precisa ser diagnosticado/otimizado antes de uma nova tentativa. [Orientação oficial sobre timeouts](https://supabase.com/kb/troubleshooting/avoiding-timeouts-in-long-running-queries-6nmbdN).

## O que guardar e o que uma execução bem-sucedida comprova

Guarde o identificador **do projeto descartável**, data/hora, versão do PostgreSQL, resultado completo da migração, a linha final da suíte, a conferência de limpeza e qualquer erro/mensagem. Pode exportar os resultados ou salvar capturas do painel, sem chaves ou senhas. Se tudo passar, registrar: **131 assertions SQL aprovadas no projeto de testes**, com a evidência correspondente. Hoje o registro permanece **0 executadas / 0 aprovadas**.

A suíte cobre regras e permissões dentro do PostgreSQL: checklist de 0 a 100%, 12 respostas, 50 pontos somente na primeira avaliação, proteção de fotos/pontos, RLS, importação administrativa, Ouro após 50 avaliações, ausência de conquistas/níveis inventados e integridade referencial. Ela simula as claims e papéis reais do banco; não faz cadastro/login HTTP real nem envia/decodifica imagens. Para isso ainda faltam testes da API, concorrência entre conexões e o **verificador de fotografias**. Sem esse backend confiável, fotos continuam sem pontuação. Aprovar a suíte SQL no projeto descartável não equivale a autorizar aplicação no principal ou a concluir todas as integrações.

Ao terminar, pode manter o projeto de teste para diagnóstico. A exclusão dele deve ser uma decisão separada, depois de guardar as evidências e conferir novamente seu identificador. Nenhum passo deste guia apaga ou executa SQL no projeto principal, nem altera o Android.
