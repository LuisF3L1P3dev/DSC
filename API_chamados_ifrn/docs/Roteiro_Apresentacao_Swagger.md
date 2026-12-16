# Roteiro de apresentação pelo Swagger

Este roteiro demonstra o fluxo de um chamado pela interface Swagger: cadastro de solicitante, login, abertura, atendimento por um técnico, interação e resolução.

## Apresentar automaticamente com Playwright

Com Node.js 18 ou superior instalado, prepare a demonstração uma vez. Execute os comandos na pasta da API.

```powershell
npm ci
npx playwright install chromium
```

Para apresentar, inicie a API pelo Docker Compose e, com o Swagger disponível, execute o roteiro.

```powershell
docker compose up --build -d
npm run demo:swagger
```

Compartilhe a janela do Chromium com o professor. O Playwright abre as rotas no Swagger, digita os valores, executa cada operação e pausa para exibir as respostas. A faixa no rodapé mostra a etapa em andamento. No final, o navegador fica aberto no histórico do chamado resolvido até você fechar a janela.

Para aumentar a pausa antes de executar cada requisição e depois de mostrar a resposta, configure `$env:SWAGGER_DEMO_PAUSA_MS = '3000'` na mesma sessão do PowerShell. O padrão é 1.800 ms. Se o administrador foi configurado com credenciais diferentes, use as variáveis `ADMIN_EMAIL` e `ADMIN_PASSWORD` nessa sessão.

Cada execução completa cria um técnico, um solicitante e um chamado de demonstração no banco local. Os e-mails mudam a cada execução, então é possível ensaiar e apresentar sem conflito de cadastro.

## Acessar o Swagger

Se as alterações recentes ainda não foram aplicadas ao container, reconstrua a API:

```powershell
docker compose up --build -d api
```

Abra [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html). A página e a especificação são públicas. Para executar as rotas protegidas, use **Authorize** e informe o token JWT do perfil correspondente. Cole somente o valor do campo `token`, sem o prefixo `Bearer`. Troque o token no botão **Authorize** sempre que mudar de perfil.

Em cada operação descrita abaixo, expanda a rota, clique em **Try it out**, preencha o corpo ou os parâmetros indicados e clique em **Execute**.

## Preparar o técnico

O técnico precisa existir antes de assumir o chamado. Esse cadastro é feito pelo administrador.

1. Abra `POST /auth/login` e faça login com o administrador. As credenciais padrão do Compose são:

   ```json
   {
     "email": "admin@example.com",
     "senha": "ifrn-admin-local"
   }
   ```

   Se as credenciais foram personalizadas, use os valores configurados no ambiente. Copie o campo `token` da resposta.

2. Clique em **Authorize**, informe o token do administrador e confirme.

3. Execute `GET /setores` e `GET /categorias`. Nas respostas, procure uma categoria e anote os campos `id` e `setorId`. Também anote o ID do setor correspondente. O técnico deve ser cadastrado no mesmo setor da categoria escolhida.

   No campo `pageable` dessas consultas, use `{"page":0,"size":100}` para aplicar a ordenação padrão da API.

4. Em `POST /usuarios`, cadastre o técnico. Substitua `setorId` pelo ID consultado em `GET /setores`:

   ```json
   {
     "nome": "Técnico da apresentação",
     "email": "tecnico.apresentacao@example.com",
     "matricula": "TEC-APRESENTACAO-01",
     "setorId": 1,
     "senha": "SenhaLocal123"
   }
   ```

   A resposta deve indicar `"tipo": "TECNICO"`. Anote o e-mail e a senha.

5. Faça login desse técnico em `POST /auth/login` e guarde o `token` retornado. Você o usará depois de abrir o chamado.

> `POST /usuarios` exige token de administrador e cadastra um técnico. Para registrar um solicitante, use `POST /auth/registrar`, que não recebe `setorId`.

## Demonstrar o fluxo

### 1. Registrar o solicitante

Execute `POST /auth/registrar`:

```json
{
  "nome": "Luis da Apresentação",
  "email": "luis.apresentacao@example.com",
  "matricula": "20221094040001",
  "senha": "SenhaLocal123"
}
```

Use um e-mail ainda não cadastrado. A resposta `201` confirma o cadastro do solicitante.

### 2. Fazer login como solicitante

Execute `POST /auth/login`:

```json
{
  "email": "luis.apresentacao@example.com",
  "senha": "SenhaLocal123"
}
```

Copie o campo `token`, clique em **Authorize** e substitua o token anterior pelo token do solicitante.

### 3. Abrir um chamado

Execute `POST /chamados` com o token do solicitante:

```json
{
  "titulo": "Sem acesso à rede Wi-Fi",
  "descricao": "O computador não consegue se conectar à rede do campus.",
  "local": "Laboratório de informática",
  "prioridade": "ALTA",
  "categoriaId": 1
}
```

Substitua `categoriaId` pelo ID da categoria escolhida na preparação. Anote o `id` retornado. O status inicial esperado é `ABERTO`.

### 4. Técnico assume o chamado

Clique em **Authorize** e troque para o token do técnico. Execute `PATCH /chamados/{id}/assumir`, preenchendo `{id}` com o ID do chamado. Essa operação não tem corpo. O status esperado é `EM_ATENDIMENTO`.

### 5. Registrar uma interação

Com o token do técnico atribuído, execute `POST /chamados/{id}/interacoes`:

```json
{
  "texto": "Verifiquei a conexão e estou realizando os testes na rede."
}
```

O solicitante ou o técnico atribuído pode interagir enquanto o chamado não estiver encerrado.

### 6. Resolver e encerrar

Ainda com o token do técnico que assumiu o chamado, execute `PATCH /chamados/{id}/resolver`:

```json
{
  "solucao": "Reconfigurei a conexão Wi-Fi e confirmei o acesso à rede."
}
```

O resultado esperado é o status `RESOLVIDO`, com `dataFechamento` preenchida.

### 7. Conferir o resultado

Execute `GET /chamados/{id}` usando o token do solicitante ou do técnico. A resposta detalhada deve mostrar o chamado resolvido, a solução e a lista de interações.

## Resumo das etapas e dos perfis

| Etapa | Operação | Perfil usado | Resultado esperado |
| --- | --- | --- | --- |
| Preparar técnico | `POST /usuarios` | Administrador | Técnico cadastrado no setor da categoria |
| Registrar solicitante | `POST /auth/registrar` | Público | Resposta `201` |
| Login | `POST /auth/login` | Solicitante e técnico | Token JWT para cada perfil |
| Abrir chamado | `POST /chamados` | Solicitante | Status `ABERTO` |
| Assumir chamado | `PATCH /chamados/{id}/assumir` | Técnico | Status `EM_ATENDIMENTO` |
| Interagir | `POST /chamados/{id}/interacoes` | Solicitante ou técnico atribuído | Interação registrada |
| Resolver | `PATCH /chamados/{id}/resolver` | Técnico atribuído | Status `RESOLVIDO` e data de fechamento |
| Conferir | `GET /chamados/{id}` | Solicitante ou técnico | Detalhes e histórico do chamado |

## Problemas comuns

- **401 — Token Bearer ausente ou inválido:** faça login novamente e informe o token certo em **Authorize**.
- **403 — Acesso negado:** confira se está usando o perfil correto. O cadastro de técnico exige administrador; abrir chamado exige solicitante; assumir e resolver exigem técnico.
- **Setor incompatível:** a categoria do chamado e o técnico devem pertencer ao mesmo setor.
- **E-mail já cadastrado:** use outro e-mail para repetir a apresentação.
- **Chamado não encontrado:** confira se o `{id}` usado nas rotas é o valor retornado ao abrir o chamado.
