# API de Chamados IFRN

API REST para registrar e acompanhar chamados de suporte no IFRN. O sistema organiza setores, categorias e usuários, permite abrir, assumir, resolver e cancelar chamados e mantém o histórico de interações.

O projeto usa Java 21, Spring Boot 4, Maven, Spring Data JPA/Hibernate, Bean Validation, Flyway e PostgreSQL 17.

## Executar com Docker Compose

É necessário ter Docker com Docker Compose disponível e as portas locais **8080** e **5433** livres. A API e o PostgreSQL são publicados apenas em `127.0.0.1`. O build usa Maven com JDK 21 dentro do Docker, e a execução da API usa JRE 21.

Abra um terminal na pasta `API_chamados_ifrn`, onde está o [docker-compose.yml](docker-compose.yml), e execute:

```powershell
docker compose up --build -d
```

O comando constrói a imagem da API e inicia os serviços `db` e `api`. O Compose aguarda o PostgreSQL ficar saudável antes de iniciar a API. Durante a inicialização da aplicação, o Flyway aplica as migrations pendentes e o Hibernate valida o esquema.

Para acompanhar a inicialização:

```powershell
docker compose ps
docker compose logs -f api
```

Quando aparecer a mensagem de aplicação iniciada (`Started ApiChamadosIfrnApplication`), use `http://localhost:8080` como URL base. A interface do Swagger está em `http://localhost:8080/swagger-ui/index.html`; a página e a especificação são públicas, mas as rotas da API exigem autenticação. Faça login pelo endpoint `/auth/login`, copie o token retornado, clique em **Authorize** no Swagger e informe o token Bearer para testar as rotas protegidas.

## Executar a demonstração pelo Swagger

Use esta opção para apresentar o fluxo completo no navegador. O Playwright abre o Swagger no Chromium, digita os dados, troca os tokens entre os perfis e faz uma pausa para mostrar cada resposta. O navegador fica aberto no histórico do chamado resolvido.

Na pasta da API, com Node.js 18 ou superior, instale as dependências e o Chromium na primeira execução.

```powershell
npm ci
npx playwright install chromium
```

Suba os serviços com o Docker Compose.

```powershell
docker compose up --build -d
```

Quando o [Swagger](http://localhost:8080/swagger-ui/index.html) estiver disponível, inicie a apresentação.

```powershell
npm run demo:swagger
```

Cada execução cria um solicitante, um técnico e um chamado no banco local. O roteiro também descreve a execução manual e como ajustar as pausas ou usar credenciais de administrador personalizadas. [Roteiro de apresentação pelo Swagger](docs/Roteiro_Apresentacao_Swagger.md).

## Fluxo de login no PowerShell

O Compose aplica as migrations e cria o administrador inicial. As credenciais padrão de demonstração são `admin@example.com` e `ifrn-admin-local`. Para definir outras credenciais, configure `ADMIN_EMAIL` e `ADMIN_PASSWORD` antes de subir o Compose pela primeira vez. A senha é armazenada com BCrypt. Alterar `ADMIN_PASSWORD` depois da criação da conta preserva a senha já cadastrada.

Execute os blocos abaixo na mesma sessão do PowerShell. O exemplo cria um solicitante e um técnico com e-mails únicos para poder ser repetido. Se você alterou as credenciais iniciais, use os seus valores na primeira chamada a `Obter-CabecalhoBearer`.

```powershell
$baseUrl = "http://localhost:8080"
$sufixo = [Guid]::NewGuid().ToString("N")
$senhaExemplo = "senha-local-de-exemplo"
$contentTypeJson = "application/json; charset=utf-8"

function Obter-CabecalhoBearer {
    param([string]$Email, [string]$Senha)

    $credenciais = @{ email = $Email; senha = $Senha } | ConvertTo-Json
    $login = Invoke-RestMethod -Method Post -Uri "$baseUrl/auth/login" `
        -ContentType $contentTypeJson -Body $credenciais
    @{ Authorization = "Bearer $($login.token)" }
}

$admin = Obter-CabecalhoBearer -Email "admin@example.com" -Senha "ifrn-admin-local"
$setores = Invoke-RestMethod -Uri "$baseUrl/setores?size=1&sort=id" -Headers $admin
$setor = $setores.itens | Select-Object -First 1
if (-not $setor) {
    $dadosSetor = @{
        nome = "Setor de demonstracao"
        sigla = "DEM-$sufixo"
    }
    $setor = Invoke-RestMethod -Method Post -Uri "$baseUrl/setores" `
        -Headers $admin -ContentType $contentTypeJson -Body ($dadosSetor | ConvertTo-Json)
}

$dadosTecnico = @{
    nome = "Técnico da demonstração"
    email = "tecnico+$sufixo@example.com"
    matricula = "TEC-$sufixo"
    setorId = $setor.id
    senha = $senhaExemplo
}
$tecnicoCriado = Invoke-RestMethod -Method Post -Uri "$baseUrl/usuarios" `
    -Headers $admin -ContentType $contentTypeJson -Body ($dadosTecnico | ConvertTo-Json)
$tecnico = Obter-CabecalhoBearer -Email $tecnicoCriado.email -Senha $senhaExemplo

$dadosSolicitante = @{
    nome = "Solicitante da demonstração"
    email = "solicitante+$sufixo@example.com"
    matricula = "SOL-$sufixo"
    senha = $senhaExemplo
}
$solicitanteCriado = Invoke-RestMethod -Method Post -Uri "$baseUrl/auth/registrar" `
    -ContentType $contentTypeJson -Body ($dadosSolicitante | ConvertTo-Json)
$solicitante = Obter-CabecalhoBearer -Email $solicitanteCriado.email -Senha $senhaExemplo
```

O login recebe `email` e `senha`. A resposta devolve `token`, `tipo` com o valor `Bearer` e `expiraEm` com a data e hora de expiração. O exemplo usa o token no cabeçalho `Authorization: Bearer <token>`. A mesma rota de consulta limita os resultados de acordo com o perfil.

```powershell
Invoke-RestMethod -Uri "$baseUrl/chamados?page=0&size=10" -Headers $admin
Invoke-RestMethod -Uri "$baseUrl/chamados?page=0&size=10" -Headers $solicitante
Invoke-RestMethod -Uri "$baseUrl/chamados?page=0&size=10" -Headers $tecnico
```

No Compose, `JWT_EXPIRATION_SECONDS` tem padrão de 3600 segundos. `JWT_SECRET` aceita uma chave de pelo menos 32 bytes codificada em Base64. Quando a chave é omitida, a aplicação gera uma nova a cada inicialização e os tokens anteriores deixam de valer.

## Endpoints por perfil

| Método e rota | Perfil e acesso |
| --- | --- |
| `POST /auth/registrar` | Público. Cria um `SOLICITANTE` com `nome`, `email`, `matricula` e `senha`. |
| `POST /auth/login` | Público. Valida as credenciais e devolve o JWT. |
| `GET /setores`, `GET /setores/{id}`, `GET /setores/{setorId}/categorias` | Qualquer perfil autenticado. Consulta setores e as categorias de um setor. |
| `GET /categorias`, `GET /categorias/{id}` | Qualquer perfil autenticado. Consulta categorias. |
| `POST /setores`, `PUT /setores/{id}`, `DELETE /setores/{id}` | `ADMIN`. Gerencia setores. |
| `POST /categorias`, `PUT /categorias/{id}`, `DELETE /categorias/{id}` | `ADMIN`. Gerencia categorias. |
| `GET /usuarios`, `GET /usuarios/{id}` | `ADMIN`. Consulta usuários. |
| `POST /usuarios`, `PUT /usuarios/{id}`, `PATCH /usuarios/{id}/desativar` | `ADMIN`. Cadastra, edita e desativa técnicos. |
| `GET /chamados`, `GET /chamados/{id}` | `ADMIN` consulta todos. `SOLICITANTE` consulta os próprios. `TECNICO` consulta os do seu setor. |
| `GET /usuarios/{id}/chamados` | `ADMIN` consulta por usuário. `SOLICITANTE` usa o próprio ID. `TECNICO` usa o próprio ID e vê os chamados atribuídos a ele no setor atual. |
| `POST /chamados` | `SOLICITANTE`. Abre um chamado próprio. |
| `PATCH /chamados/{id}/cancelar` | `SOLICITANTE`. Cancela um chamado próprio enquanto está aberto. |
| `PATCH /chamados/{id}/assumir` | `TECNICO`. Assume um chamado aberto do seu setor e muda o status para `EM_ATENDIMENTO`. |
| `POST /chamados/{id}/interacoes` | `SOLICITANTE` do chamado ou `TECNICO` atribuído do setor responsável. Aceita interações em chamados abertos ou em atendimento. |
| `PATCH /chamados/{id}/resolver` | `TECNICO` atribuído do setor responsável. Resolve o chamado em atendimento e grava a data de fechamento. |

A abertura recebe `titulo`, `descricao`, `local`, `categoriaId` e, opcionalmente, `prioridade`. A interação recebe `texto`, e a resolução recebe `solucao`. Assumir e cancelar dispensam corpo. A API identifica o autor da operação pelo JWT.

O cadastro de técnico recebe `nome`, `email`, `matricula`, `setorId` e `senha`. Na edição, omita `senha` para preservar a credencial. A desativação bloqueia o login e invalida os tokens da conta.

Em `GET /chamados`, use `status`, `prioridade`, `setorId`, `categoriaId`, `solicitanteId`, `tecnicoId`, `dataInicio` e `dataFim` para filtrar. Os filtros respeitam o acesso do perfil. As páginas começam em `0`, têm 10 itens por padrão e aceitam até 50 itens.

A API retorna `401` em caso de credenciais inválidas no login ou de token ausente ou inválido em rotas protegidas. Um usuário autenticado sem acesso à operação recebe `403`. Os dois retornos trazem `timestamp`, `status`, `mensagem` e `caminho`.

## Coleção de requisições `.http`

Abra [requisicoes.http](requisicoes.http) no HTTP Client do IntelliJ IDEA. Com a API iniciada, execute os blocos de cima para baixo, um por vez, e confira o código HTTP indicado em cada título. O início da coleção demonstra `401` sem token e `403` com um solicitante tentando cadastrar um setor. Em seguida, usa o login do administrador para as alterações de setores e categorias. Se você configurou credenciais próprias, ajuste `emailAdmin` e `senhaAdmin` na coleção.

O arquivo cobre todos os endpoints exigidos e seus filtros. Ele cria os próprios dados de exemplo e usa scripts de resposta para capturar IDs e e-mail, reutilizados nos blocos seguintes por variáveis como `{{exemploChamadoId}}`. A sintaxe segue a [documentação do HTTP Client](https://www.jetbrains.com/help/idea/http-client-reference.html); as variáveis dinâmicas geram siglas e e-mails novos em cada execução, conforme a [referência de variáveis](https://www.jetbrains.com/help/idea/http-client-variables.html).

A sequência inclui cadastro e atualização, abertura de chamado, interações, atendimento, resolução e um segundo chamado para cancelamento. As exclusões com sucesso usam uma categoria e um setor descartáveis, criados no fim da coleção. Os usuários e os chamados de demonstração permanecem no banco após a execução.

## Parar os serviços

```powershell
docker compose down
```

O volume nomeado `postgres_data` mantém os dados após a remoção dos containers. Ao iniciar novamente os serviços com o mesmo volume, as migrations já aplicadas permanecem registradas.

## Configuração do banco

O Compose define os seguintes valores padrão para desenvolvimento local:

| Variável do Compose | Padrão |
| --- | --- |
| `POSTGRES_DB` | `chamados` |
| `POSTGRES_USER` | `ifrn` |
| `POSTGRES_PASSWORD` | `ifrn_dev` |

A API recebe a conexão pelas variáveis `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD`, configuradas no serviço `api` do Compose. Com os padrões acima, a URL dentro da rede Docker é `jdbc:postgresql://db:5432/chamados`. O nome `db` identifica o serviço PostgreSQL nessa rede.

O [application.properties](src/main/resources/application.properties) contém as configurações de validação do esquema e paginação. As credenciais de conexão são fornecidas pelo ambiente.

## Migrations e validação do esquema

As migrations estão em [src/main/resources/db/migration](src/main/resources/db/migration):

| Arquivo | Responsabilidade |
| --- | --- |
| [V1__criar_tabelas.sql](src/main/resources/db/migration/V1__criar_tabelas.sql) | Cria as cinco tabelas, os relacionamentos e as restrições de integridade. |
| [V2__inserir_dados_iniciais.sql](src/main/resources/db/migration/V2__inserir_dados_iniciais.sql) | Insere dois setores, quatro categorias e quatro usuários. |
| [V3__adicionar_campos_de_autenticacao.sql](src/main/resources/db/migration/V3__adicionar_campos_de_autenticacao.sql) | Adiciona o perfil ADMIN e os campos de hash da senha e de ativação. |

O nome segue o padrão `V<versão>__<descrição>.sql`, com dois sublinhados entre a versão e a descrição. Cada mudança do banco deve entrar em uma nova versão, como `V3__descricao_da_mudanca.sql`.

### Como o Flyway registra as versões

O Flyway mantém a tabela `flyway_schema_history` no banco. Ela registra informações como versão, descrição, checksum e resultado da execução. As migrations versionadas pendentes são executadas em ordem, uma vez por banco; nas próximas inicializações, o histórico identifica o que já foi aplicado. Consulte a documentação de [migrations versionadas do Flyway](https://documentation.red-gate.com/fd/versioned-migrations-273973333.html).

Para consultar o histórico usando os valores padrão do Compose:

```powershell
docker compose exec db psql -U ifrn -d chamados -c "SELECT version, description, checksum, success FROM flyway_schema_history ORDER BY installed_rank;"
```

Após a primeira inicialização bem-sucedida, o histórico deve conter as versões `1`, `2` e `3` com `success = true`. A V3 mantém os usuários existentes ativos e deixa o hash de senha vazio até que cada conta receba uma credencial.

### O que acontece se uma migration aplicada mudar

O checksum é um valor calculado a partir do conteúdo da migration. O Flyway compara o arquivo atual com o valor registrado no histórico; uma divergência faz a validação falhar e impede a inicialização normal da API. Por isso, uma migration já aplicada deve ser preservada: uma correção entra em outra versão. Consulte a documentação de [validação do Flyway](https://documentation.red-gate.com/flyway/reference/commands/validate).

### Por que usar `ddl-auto=validate`

O projeto define:

```properties
spring.jpa.hibernate.ddl-auto=validate
```

O Hibernate verifica a compatibilidade entre as entidades JPA e o esquema existente. Se houver incompatibilidade, a inicialização falha. As mudanças de estrutura ficam sob responsabilidade das migrations Flyway.

Com `ddl-auto=update`, o Hibernate tentaria alterar o esquema automaticamente, sem produzir uma migration SQL versionada para revisar e repetir nos demais ambientes. Usar Flyway para evoluir o banco e `validate` para conferir o resultado mantém as alterações explícitas no repositório. Veja a orientação do Spring Boot sobre [inicialização do banco](https://docs.spring.io/spring-boot/how-to/data-initialization.html).

## Dados iniciais

Em um banco criado do zero, a V2 cadastra os setores COTIC e Manutenção, as categorias Rede, Computadores, Elétrica e Hidráulica e os seguintes usuários:

| ID | Nome | Tipo | Setor |
| --- | --- | --- | --- |
| 1 | Ana | `SOLICITANTE` | — |
| 2 | Bruno | `SOLICITANTE` | — |
| 3 | Carlos | `TECNICO` | COTIC |
| 4 | Daniela | `TECNICO` | Manutenção |

Os usuários carregados pela V2 ainda precisam de uma credencial para fazer login. Use o cadastro público para uma conta solicitante ou atribua uma senha inicial a um técnico pelo fluxo administrativo.

## Documentos do projeto

- [Requisitos do sistema](docs/Projeto_API_Sistema_de_Chamados_IFRN.md).
- [Plano de desenvolvimento](docs/Plano_de_Desenvolvimento.md).
- [Resultado da validação pelo Compose](docs/Validacao_Compose.md).
- [Roteiro de apresentação pelo Swagger](docs/Roteiro_Apresentacao_Swagger.md).
