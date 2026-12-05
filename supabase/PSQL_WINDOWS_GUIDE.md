# Executar os testes pelo psql no Windows 11

**Situação atual:** `psql` não foi encontrado no PATH nem nos diretórios usuais examinados. Não houve conexão com qualquer projeto nem execução real dos testes nesta entrega. **0 assertions executadas / 0 aprovadas.** A migração principal não foi modificada. O relato `3F000: schema acessa_test does not exist` ainda não tem causa confirmada; o código informa ausência do schema no contexto daquela instrução, não prova sozinho uma limitação geral de transações do SQL Editor.

Este procedimento substitui o SQL Editor para os testes. Não requer Docker, WSL, servidor PostgreSQL local, Supabase CLI ou pgAdmin.

## 1. Instalar somente o cliente

1. Abra a [página oficial de downloads para Windows](https://www.postgresql.org/download/windows/) e siga o link do instalador EDB para uma versão **estável** x64, por exemplo PostgreSQL 18. Evite RC/beta.
2. Em **Select Components**, deixe marcado **somente Command Line Tools**. Desmarque **PostgreSQL Server**, **pgAdmin 4** e **Stack Builder**. Isso instala `psql` e suas bibliotecas sem criar um servidor ou serviço PostgreSQL local. A seleção dos componentes é documentada pela [EDB](https://www.enterprisedb.com/docs/supported-open-source/postgresql/installing/windows/).
3. Anote a pasta escolhida. O executável costuma ficar em `C:\Program Files\PostgreSQL\18\bin\psql.exe`. Se escolheu outra versão/pasta, ajuste o caminho abaixo. Não copie apenas o EXE: ele precisa das DLLs instaladas junto.
4. Abra PowerShell e verifique:

```powershell
$psql = 'C:\Program Files\PostgreSQL\18\bin\psql.exe'
Test-Path -LiteralPath $psql
& $psql --version
```

`Test-Path` precisa retornar `True` e o segundo comando deve mostrar a versão. Não é necessário alterar permanentemente o PATH. Se o instalador ainda pedir configuração de servidor/porta/serviço/senha local, volte à seleção e confira que **PostgreSQL Server está desmarcado**; a senha do banco remoto será solicitada somente ao conectar.

## 2. Copiar os dados do projeto descartável

No Dashboard, abra o **projeto de testes**, confirme seu nome e identificador e clique em **Connect → Session pooler → View parameters**. Copie:

- **Project ref** do projeto descartável: identificador de 20 caracteres, também presente na URL do Dashboard.
- **Host** do Session pooler: semelhante a `aws-0-REGIAO.pooler.supabase.com`.
- **Port**: este procedimento aceita **5432**, o Session pooler. Não use Transaction pooler/6543. Se o painel apresentar outro formato, pare e confira os parâmetros em vez de adivinhar.
- **User** deve ser `postgres.PROJECT_REF_DO_TESTE` e **Database**, `postgres`. O script constrói esse usuário a partir do identificador de teste, vinculando a conexão ao projeto mesmo em hostname compartilhado.
- Baixe o **certificado CA** fornecido pelo Supabase para validar a conexão SSL do projeto e guarde-o em uma pasta local, por exemplo `C:\Users\kauac\Downloads\supabase-test-ca.crt`. A localização do download pode estar em Database Settings / SSL Configuration. Use o certificado apropriado indicado pelo painel/documentação para o endpoint escolhido, não um arquivo criado manualmente.

Tenha também o **project ref do principal apenas para bloqueio**: o script compara os dois identificadores e recusa se forem iguais. Ele não se conecta ao principal para fazer essa comparação. Nome do banco `postgres` e nome do projeto não substituem o project ref.

A senha é a **senha de banco PostgreSQL do projeto descartável**, não a senha da conta Supabase, a anon key ou a service_role. Não cole senha/URL com senha no script, no chat ou no histórico. O `psql -W` pedirá a senha no console, sem exibi-la e sem salvá-la. [Conexão psql oficial do Supabase](https://supabase.com/docs/guides/database/psql).

## 3. Executar a suíte e conferir limpeza

Os campos abaixo, exceto `$psql` e a pasta do projeto, são **exemplos a substituir** pelos valores reais. Não há senha neste bloco:

```powershell
Set-Location -LiteralPath 'C:\Users\kauac\OneDrive\Documentos\AcessaMogi'

$psql = 'C:\Program Files\PostgreSQL\18\bin\psql.exe'
$testRef = 'COLE_O_PROJECT_REF_DO_TESTE'
$mainRef = 'COLE_O_PROJECT_REF_DO_PRINCIPAL'
$testHost = 'COLE_O_HOST_DO_SESSION_POOLER'
$ca = 'C:\Users\kauac\Downloads\supabase-test-ca.crt'

$testParameters = @{
    PsqlPath = $psql
    TestProjectRef = $testRef
    PrimaryProjectRef = $mainRef
    SessionPoolerHost = $testHost
    RootCertificate = $ca
}

& '.\supabase\tests\run-disposable-psql.ps1' @testParameters
```

Se preferir preencher os campos sem editá-los no bloco, depois de definir `$psql` execute:

```powershell
& '.\supabase\tests\run-disposable-psql.ps1' -PsqlPath $psql
```

O script perguntará apenas identificadores, host e caminho do certificado. Em seguida, o **psql** pedirá a senha. Digite-a no terminal e pressione Enter; nada aparecerá enquanto digita. Não faça gravação/transcrição da digitação da senha.

A conexão exige **`sslmode=verify-full`**, com certificado CA e verificação do hostname, e usa o **Session pooler/5432**. `\conninfo` mostra os dados de conexão/SSL reais antes dos testes. O script ignora `.psqlrc`, isola/restaura variáveis de ambiente libpq e fixa UTF-8 para os arquivos. Não desabilite a verificação do certificado para contornar erro de SSL. Parâmetros inválidos, projeto igual ao principal ou certificado inexistente interrompem antes de conectar.

Internamente é **uma invocação de psql e uma sessão**, nesta ordem:

```text
psql -X -W --dbname <conexão SEM senha, com verify-full e CA> -v ON_ERROR_STOP=1
     -c "\conninfo"
     -f 003_psql_preflight.sql
     -f 001_security_integrity.sql
     -f 002_verify_rollback.sql
```

Essa linha é explicativa, não deve ser colada com os placeholders `<...>`. O PowerShell acima é o comando executável. Não há `--single-transaction`, porque `001` já tem seu próprio `BEGIN` e `ROLLBACK`; o arquivo é lido integralmente, sem dividi-lo nem remover transações. O `002` roda depois do rollback. A migração **não** é executada pelo script; precisa já estar instalada nesse projeto. O preflight só lê/confere papel, migração e ausência de schema de teste preexistente.

Os resultados são exibidos no console e gravados em um `results.log` num diretório novo em TEMP, cujo caminho é informado. A senha não faz parte do log nem da string de conexão. O primeiro erro também aparece no console; guarde-o, porque o arquivo de resultados pode não conter todo stderr.

## 4. Identificar o resultado real

Só haverá aprovação da suíte SQL quando **todos** os itens forem observados:

1. `psql` termina com código **0**, sem erro não capturado.
2. A contagem calculada no banco mostra **`ACESSA_TESTS_PASSED=131`**. O script exige exatamente um marcador com esse valor.
3. O relatório da suíte mostra **`SUITE_CONCLUIDA_COM_ROLLBACK`**, contagem 131 e schema de teste removido.
4. A consulta `002` mostra **`LIMPEZA_CONFIRMADA`**, `limpo=true`, schema de teste ausente e todos os contadores zero.

Somente depois disso o runner imprime `EXECUÇÃO REAL: 131 assertions SQL aprovadas ...`. Essa mensagem não foi obtida nesta entrega. A verificação de 131 no SELECT final, sozinha ou executada isoladamente, não é evidência: o runner confere também o marcador real calculado antes do rollback, o exit code e a limpeza posterior.

Mensagens `OK: ... [SQLSTATE=42501]` são bloqueios de segurança esperados e capturados. Já `FALHOU`, `ERROR`, `FATAL`, timeout, interrupção, ausência dos marcadores ou código de saída diferente de zero impedem aprovação. Códigos usuais do psql: 1 = falha do cliente, 2 = problema de conexão, 3 = erro SQL com `ON_ERROR_STOP`; nenhum deles significa sucesso.

## 5. Se falhar, conferir limpeza separadamente

Com `ON_ERROR_STOP`, um erro na suíte interrompe o psql e impede a execução do arquivo seguinte. A conexão é encerrada e a transação de testes não confirmada é revertida pelo PostgreSQL. Rode então **somente a conferência**, usando os mesmos parâmetros e fornecendo novamente a senha no prompt:

```powershell
& '.\supabase\tests\run-disposable-psql.ps1' @testParameters -VerifyOnly
```

Ou, se usou o preenchimento interativo:

```powershell
& '.\supabase\tests\run-disposable-psql.ps1' -PsqlPath $psql -VerifyOnly
```

`-VerifyOnly` não executa `001`, não apaga registros e **não aprova os testes**, mesmo que a limpeza esteja confirmada. Se `acessa_test` já existe por alguma execução anterior do editor, o preflight para sem removê-lo; guarde o resultado da conferência antes de qualquer diagnóstico de resíduos. Nunca faça DROP/DELETE manual para forçar a suíte a passar.

Se aparecer erro de certificado, confira CA, validade, hostname e relógio do Windows. Se houver falha de senha, use a senha do banco descartável. Se o preflight indicar migração ausente/incompleta, pare: este procedimento não reinstala nem modifica a migração. Se houver `schema acessa_test does not exist` no próprio psql, guarde a **primeira mensagem completa com linha/SQLSTATE**; isso dará evidência de erro no script/ambiente, sem presumir que seja o editor.

Guarde o project ref de testes, data/hora, versão do psql/PostgreSQL, console e log. A aprovação SQL não valida HTTP, o decoder/verificador de fotografias ou concorrência entre conexões. Não autoriza aplicar alterações no principal. O Android e a migração principal permanecem inalterados.
