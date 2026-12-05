# Acessa Mogi

Aplicativo Android de um Trabalho de Graduação em Análise e Desenvolvimento de Sistemas. O Acessa Mogi ajuda a consultar estabelecimentos e registrar recursos de acessibilidade observados no local. Cada avaliação reúne 12 critérios em cinco seções. A nota representa a proporção de critérios marcados, com o mesmo peso para cada item.

## Funcionalidades

- Mapa e busca de estabelecimentos por proximidade, texto e categoria, com filtros de acessibilidade.
- Checklist com observações, cálculo da nota de 0 a 100 e revisão da avaliação da própria conta.
- Fotos para a galeria do estabelecimento e anexos privados da avaliação, com permissões e recompensas distintas.
- No modo conectado, autenticação, perfil com preferências, histórico de contribuições, pontos e conquistas. A primeira avaliação de uma conta em um local rende 50 pontos. Revisões preservam o registro e a recompensa original.

## Tecnologias e arquitetura

O cliente usa Kotlin, Jetpack Compose, Material 3, AndroidX ViewModel e coroutines. O Maps SDK com Maps Compose desenha o mapa, e o Places SDK fornece sugestões, coordenadas e detalhes dos locais. O Supabase fornece Auth, PostgreSQL, Storage e uma Edge Function em TypeScript/Deno para a integração de estabelecimentos. O cliente usa o SDK de Auth e um transporte HTTP com OkHttp para as operações de dados.

As telas Compose recebem estado e callbacks. O ViewModel coordena os eventos, e o repositório conectado converte as operações em chamadas ao backend. Por exemplo, concluir um checklist passa pela tela, pelo `MainViewModel` e pelo `SupabaseAppRepository`. Uma função PostgreSQL valida a avaliação e registra a contribuição e os pontos. O cliente relê o resultado para atualizar a interface.

| Diretório | Conteúdo |
| --- | --- |
| [app/src/main](app/src/main) | Manifesto, recursos, Activity de entrada, telas, modelos, navegação e repositórios Android |
| [app/src/test](app/src/test), [app/src/testDebug](app/src/testDebug), [app/src/androidTest](app/src/androidTest) | Testes JVM, testes da variante debug e testes instrumentados |
| [supabase/migrations](supabase/migrations) | Evolução do esquema, regras de negócio em SQL, políticas RLS e de Storage |
| [supabase/functions](supabase/functions), [supabase/tests](supabase/tests) | Função de backend e suítes SQL e HTTP |
| [docs](docs), [referencias/figma](referencias/figma) | Documentação técnica por etapa e referência visual do protótipo |

## Executar a demonstração

1. Abra a pasta que contém `settings.gradle.kts` no Android Studio, com suporte ao Android Gradle Plugin indicado no [catálogo de versões](gradle/libs.versions.toml).
2. Instale a plataforma **Android SDK 37** e disponibilize o **JDK 25** para o daemon do Gradle. O wrapper incluído usa Gradle 9.6.0. O alvo de compatibilidade Java do código Android é 11.
3. Sincronize o Gradle. Em um checkout novo, as integrações remotas vêm desabilitadas. O Android Studio pode criar `local.properties` com o caminho do SDK.
4. Escolha a variante **debug**, selecione um emulador ou aparelho **Android 8.0 (API 26) ou superior** e execute o módulo **app**. A demonstração usa dados locais e permite experimentar o checklist sem conta ou chaves de API.

Para compilar no Windows, na raiz do repositório:

```powershell
.\gradlew.bat :app:assembleDebug
```

O APK é gerado em `app/build/outputs/apk/debug/app-debug.apk`. Em Linux e macOS, use `sh ./gradlew :app:assembleDebug`.

## Configurar o modo conectado de testes

O modo conectado requer a variante **debug** e acesso ao projeto Supabase de testes previsto em [DisposableSupabaseConfig.kt](app/src/main/java/com/acessamogi/app/data/supabase/DisposableSupabaseConfig.kt). O código restringe o host de destino. Usar um projeto Supabase diferente exige adaptar essa configuração e revisar as proteções e os testes que dependem dela. A variante **release** seleciona o modo demonstrativo.

1. Em um ambiente de testes autorizado, confira as migrations aplicadas e as necessárias, em ordem cronológica, e a disponibilidade da função `google-place`. O clone e o build Android não provisionam o backend. Consulte o [guia do banco](supabase/README.md), as [migrations](supabase/migrations) e o [registro da etapa final](docs/FINALIZACAO_MVP_TG.md).
2. Adicione as propriedades abaixo ao `local.properties` da raiz, preservando o `sdk.dir` criado pelo Android Studio. Substitua os marcadores pelos valores do seu ambiente antes de sincronizar.

   ```properties
   SUPABASE_TEST_AUTH_ENABLED=true
   SUPABASE_TEST_DATA_ENABLED=true
   SUPABASE_TEST_PUBLISHABLE_KEY=<chave-publicavel-do-projeto-de-testes>
   GOOGLE_MAPS_API_KEY=<chave-android-de-maps-e-places>
   ```

3. Para mapa e busca, habilite Maps SDK for Android e Places API (New) no projeto Google Cloud e configure a chave Android para o pacote `com.acessamogi.app`, o certificado do APK e as APIs utilizadas. A variável de ambiente `GOOGLE_MAPS_API_KEY` tem precedência sobre o valor local.
4. Para login Google opcional, configure o provedor e os clientes OAuth e defina `SUPABASE_TEST_GOOGLE_ENABLED=true` e `SUPABASE_TEST_GOOGLE_WEB_CLIENT_ID` no mesmo arquivo. Os detalhes de e-mail, recuperação e Google estão no [guia de autenticação](docs/ANDROID_AUTENTICACAO_COMPLETA.md).
5. Sincronize e recompile o APK debug após alterar essas propriedades. Os valores usados pelo cliente entram no APK durante o build. Mantenha credenciais administrativas exclusivamente no servidor. A Edge Function lê `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY` e `GOOGLE_PLACES_SERVER_KEY` do ambiente de execução.

## Testes

Na raiz do projeto, use o wrapper para executar a suíte JVM e o lint:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
```

Com aparelho ou emulador conectado, execute `.\gradlew.bat :app:connectedDebugAndroidTest` para os testes instrumentados. As suítes do backend têm preparação própria. Consulte o [guia SQL](supabase/SQL_EDITOR_GUIDE.md) e o [guia dos testes HTTP](supabase/tests/http/README.md) antes de executar cenários que gravam dados em um projeto descartável.
