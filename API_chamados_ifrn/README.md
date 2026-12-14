# API de Chamados IFRN

API REST para registrar e acompanhar chamados de suporte no IFRN. O sistema organiza setores, categorias e usuários, permite abrir, assumir, resolver e cancelar chamados e mantém o histórico de interações.

O projeto usa Java 21, Spring Boot 4, Maven, Spring Data JPA/Hibernate, Bean Validation, Flyway e PostgreSQL 17.

## Executar com Docker Compose

É necessário ter Docker com Docker Compose disponível e as portas locais **8080** e **5432** livres. A API e o PostgreSQL são publicados apenas em `127.0.0.1`. O build usa Maven com JDK 21 dentro do Docker, e a execução da API usa JRE 21.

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

Quando aparecer a mensagem de aplicação iniciada (`Started ApiChamadosIfrnApplication`), use `http://localhost:8080` como URL base. Somente os dois endpoints de autenticação aceitam chamadas sem credencial. As demais rotas, incluindo a documentação em `/v3/api-docs` e `/swagger-ui.html`, exigem `Authorization: Bearer <token>`.

### Exemplos de consulta no PowerShell

Depois do cadastro e login abaixo, o solicitante pode listar setores e consultar os próprios chamados. O administrador usa a mesma rota de chamados para consultar todos.

```powershell
$cabecalho = @{ Authorization = "Bearer $($resposta.token)" }
$cabecalhoAdmin = @{ Authorization = "Bearer $($respostaAdmin.token)" }
Invoke-RestMethod -Uri "$baseUrl/setores?page=0&size=10" -Headers $cabecalho
Invoke-RestMethod -Uri "$baseUrl/chamados?status=ABERTO&page=0&size=10" -Headers $cabecalho
Invoke-RestMethod -Uri "$baseUrl/chamados?status=ABERTO&page=0&size=10" -Headers $cabecalhoAdmin
```

As páginas começam em `0`. O tamanho padrão é de 10 itens e o limite é de 50. Em um banco novo, a listagem de chamados estará vazia até que um chamado seja aberto.

### Cadastro e login

`POST /auth/registrar` recebe `nome`, `email`, `matricula` e `senha`, e cria um `SOLICITANTE`. `POST /auth/login` recebe `email` e `senha`, e devolve `token`, `tipo` e `expiraEm`.

```powershell
$baseUrl = "http://localhost:8080"
$conta = @{ nome = "Marina"; email = "marina@example.com"; matricula = "2026999"; senha = "senha-local-de-exemplo" }
Invoke-RestMethod -Method Post -Uri "$baseUrl/auth/registrar" -ContentType "application/json" -Body ($conta | ConvertTo-Json)
$login = @{ email = $conta.email; senha = $conta.senha }
$resposta = Invoke-RestMethod -Method Post -Uri "$baseUrl/auth/login" -ContentType "application/json" -Body ($login | ConvertTo-Json)
```

O Compose aceita `JWT_EXPIRATION_SECONDS`, com padrão de 3600 segundos, e `JWT_SECRET`, uma chave de pelo menos 32 bytes codificada em Base64. Sem uma chave configurada, a aplicação gera uma nova a cada inicialização, e tokens anteriores perdem a validade após reiniciar.

A API valida a assinatura, o emissor, a expiração e os dados de identidade do JWT a cada requisição autenticada. Token ausente ou inválido devolve `401` em JSON. O login e as requisições autenticadas funcionam sem sessão HTTP.

Cadastrar, atualizar ou excluir setores e categorias exige o perfil `ADMIN`. Um usuário autenticado sem esse perfil recebe `403`. Tanto o `401` como o `403` retornam os campos `timestamp`, `status`, `mensagem` e `caminho`.

### Administrador inicial

Ao subir o Compose, a aplicação executa as migrations e cria o administrador inicial se a conta ainda não existir. Para a demonstração local, use o e-mail `admin@example.com` e a senha `ifrn-admin-local` em `POST /auth/login`.

```powershell
$baseUrl = "http://localhost:8080"
$loginAdmin = @{ email = "admin@example.com"; senha = "ifrn-admin-local" }
$respostaAdmin = Invoke-RestMethod -Method Post -Uri "$baseUrl/auth/login" -ContentType "application/json" -Body ($loginAdmin | ConvertTo-Json)
```

Para usar credenciais próprias, configure `ADMIN_EMAIL` e `ADMIN_PASSWORD` no ambiente antes de subir o Compose pela primeira vez. A senha é gravada com BCrypt. Reiniciar o serviço ou alterar `ADMIN_PASSWORD` no ambiente preserva o hash da conta já criada. Se o e-mail estiver em uso por um solicitante ou técnico, a inicialização falha e o perfil da conta é preservado. Fora do Compose, informe as duas variáveis para ativar o cadastro inicial.

### Permissões do administrador

| Operação | Endpoint |
| --- | --- |
| Cadastrar, editar e excluir setores e categorias | `POST`, `PUT` e `DELETE` em `/setores` e `/categorias` |
| Cadastrar um técnico com setor e senha inicial | `POST /usuarios` |
| Editar um técnico, incluindo o setor e, opcionalmente, a senha | `PUT /usuarios/{id}` |
| Desativar um técnico preservando o histórico | `PATCH /usuarios/{id}/desativar` |
| Consultar usuários e seus chamados | `GET /usuarios`, `GET /usuarios/{id}` e `GET /usuarios/{id}/chamados` |
| Listar todos os chamados e consultar detalhes | `GET /chamados` e `GET /chamados/{id}` |

O cadastro de técnico recebe `nome`, `email`, `matricula`, `setorId` e `senha`. Na edição, omitir a senha preserva a credencial atual. Uma conta desativada perde acesso mesmo com um token emitido antes da desativação. Tokens emitidos antes desta versão precisam ser renovados pelo login.

### Permissões do solicitante

| Operação | Endpoint |
| --- | --- |
| Abrir chamado | `POST /chamados` |
| Listar próprios chamados com filtros e paginação | `GET /chamados` ou `GET /usuarios/{id}/chamados` com o próprio ID |
| Consultar o histórico de um chamado próprio | `GET /chamados/{id}` |
| Registrar interação em chamado próprio aberto ou em atendimento | `POST /chamados/{id}/interacoes` |
| Cancelar chamado próprio ainda aberto | `PATCH /chamados/{id}/cancelar` |

O JWT identifica quem abre o chamado, registra a interação ou cancela. A abertura recebe `titulo`, `descricao`, `local`, `categoriaId` e, opcionalmente, `prioridade`. A interação recebe `texto`. O cancelamento é enviado sem corpo.

O solicitante recebe `403` ao tentar acessar diretamente um chamado de outra pessoa ou indicar outro solicitante nos filtros. Usuários autenticados podem consultar setores e categorias para usar os cadastros nos chamados.

### Permissões do técnico

| Operação | Endpoint |
| --- | --- |
| Listar os chamados do setor atual com filtros e paginação | `GET /chamados` |
| Consultar o histórico de um chamado do setor | `GET /chamados/{id}` |
| Listar chamados atribuídos ao próprio técnico no setor atual | `GET /usuarios/{id}/chamados` com o próprio ID |
| Assumir chamado aberto do setor | `PATCH /chamados/{id}/assumir` |
| Registrar interação em chamado atribuído | `POST /chamados/{id}/interacoes` |
| Resolver chamado atribuído em atendimento | `PATCH /chamados/{id}/resolver` |

O JWT identifica o técnico, e a API consulta o setor atual da conta. Assumir um chamado dispensa corpo e muda o status para `EM_ATENDIMENTO`. A interação recebe `texto`. Para resolver, envie apenas `solucao`. A API muda o status para `RESOLVIDO` e grava a data de fechamento.

Acesso a outro setor retorna `403`. Também retorna `403` quando um técnico tenta interagir ou resolver um chamado atribuído a um colega, mesmo que ambos pertençam ao mesmo setor.

### Coleção de requisições `.http`

Abra [requisicoes.http](requisicoes.http) no HTTP Client do IntelliJ IDEA. Com a API iniciada, execute os blocos de cima para baixo, um por vez, e confira o código HTTP indicado em cada título. O início da coleção demonstra `401` sem token e `403` com um solicitante tentando cadastrar um setor. Em seguida, usa o login do administrador para as alterações de setores e categorias. Se você configurou credenciais próprias, ajuste `emailAdmin` e `senhaAdmin` na coleção.

O arquivo cobre todos os endpoints exigidos e seus filtros. Ele cria os próprios dados de exemplo e usa scripts de resposta para capturar IDs e e-mail, reutilizados nos blocos seguintes por variáveis como `{{exemploChamadoId}}`. A sintaxe segue a [documentação do HTTP Client](https://www.jetbrains.com/help/idea/http-client-reference.html); as variáveis dinâmicas geram siglas e e-mails novos em cada execução, conforme a [referência de variáveis](https://www.jetbrains.com/help/idea/http-client-variables.html).

A sequência inclui cadastro e atualização, abertura de chamado, interações, atendimento, resolução e um segundo chamado para cancelamento. As exclusões com sucesso usam uma categoria e um setor descartáveis, criados no fim da coleção. Os usuários e os chamados de demonstração permanecem no banco após a execução.

### Parar os serviços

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
