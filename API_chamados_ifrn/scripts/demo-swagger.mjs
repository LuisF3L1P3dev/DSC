import { randomUUID } from 'node:crypto';
import { setTimeout as esperar } from 'node:timers/promises';
import { chromium } from 'playwright';

const origem = 'http://localhost:8080';
const sufixo = randomUUID().slice(0, 8);
const senha = 'Demo-' + randomUUID().slice(0, 12);
const admin = {
  email: process.env.ADMIN_EMAIL || 'admin@example.com',
  senha: process.env.ADMIN_PASSWORD || 'ifrn-admin-local',
};
const tecnico = { email: `tecnico.${sufixo}@example.com`, senha };
const solicitante = { email: `solicitante.${sufixo}@example.com`, senha };
const pausa = Number(process.env.SWAGGER_DEMO_PAUSA_MS ?? 1800);
if (!Number.isSafeInteger(pausa) || pausa < 0) {
  throw new Error('SWAGGER_DEMO_PAUSA_MS precisa ser um inteiro não negativo.');
}

let browser;
let etapa = 'Abrir o Swagger';
try {
  browser = await chromium.launch({ headless: false });
  const page = await browser.newPage({ viewport: null });
  page.setDefaultTimeout(15000);
  await page.goto(`${origem}/swagger-ui/index.html`, { waitUntil: 'domcontentloaded' });
  await page.locator('.opblock-summary').first().waitFor();
  await page.addStyleTag({ content: `
    #roteiro-swagger {
      position: fixed; bottom: 18px; left: 18px; z-index: 10000;
      max-width: calc(100vw - 60px); padding: 12px 16px; border-radius: 8px;
      background: #14354b; color: white; font: 600 16px system-ui;
      pointer-events: none;
    }
    .swagger-ui textarea.body-param__text { min-height: 170px; }
    .swagger-ui .curl-command, .swagger-ui .demo-login .live-responses-table .highlight-code {
      display: none;
    }
    .swagger-ui .demo-admin textarea, .swagger-ui .auth-container input {
      -webkit-text-security: disc;
    }
  ` });
  await page.evaluate(() => {
    const aviso = document.createElement('div');
    aviso.id = 'roteiro-swagger';
    aviso.setAttribute('role', 'status');
    document.body.append(aviso);
  });

  async function mostrar(mensagem) {
    etapa = mensagem;
    console.log(mensagem);
    await page.locator('#roteiro-swagger').evaluate((el, texto) => {
      el.textContent = texto;
    }, mensagem);
  }

  let anterior;
  async function digitar(campo, valor, intervalo = 15) {
    await campo.fill('');
    await campo.pressSequentially(valor, { delay: intervalo });
  }

  async function executar(metodo, rota, { codigo = 200, corpo, id, paginado = false, credencialAdmin = false } = {}) {
    const operacao = page.locator(`.opblock-${metodo.toLowerCase()}`).filter({
      has: page.locator(`.opblock-summary-path[data-path="${rota}"]`),
    });
    if (anterior && await anterior.getAttribute('aria-expanded') === 'true') {
      await anterior.click();
    }
    const resumo = operacao.locator('.opblock-summary-control');
    if (await resumo.getAttribute('aria-expanded') !== 'true') await resumo.click();
    anterior = resumo;
    if (rota === '/auth/login') {
      await operacao.evaluate((el, adminLogin) => {
        el.classList.add('demo-login');
        el.classList.toggle('demo-admin', adminLogin);
      }, credencialAdmin);
    }

    const editar = operacao.getByRole('button', { name: 'Try it out', exact: true });
    const cancelar = operacao.getByRole('button', { name: 'Cancel', exact: true });
    await editar.or(cancelar).waitFor();
    if (await editar.isVisible()) await editar.click();
    const limpar = operacao.getByRole('button', { name: 'Clear', exact: true });
    if (await limpar.isVisible()) await limpar.click();

    if (id !== undefined) {
      const campo = operacao.locator('tr[data-param-name="id"][data-param-in="path"] input');
      await digitar(campo, String(id), 130);
    }
    if (paginado) {
      const campo = operacao.locator('tr[data-param-name="pageable"][data-param-in="query"] textarea');
      await digitar(campo, JSON.stringify({ page: 0, size: 100 }, null, 2));
    }
    if (corpo !== undefined) {
      const campo = operacao.locator('textarea.body-param__text');
      await digitar(campo, JSON.stringify(corpo, null, 2));
    }
    await esperar(pausa);

    const caminho = rota.replace('{id}', String(id));
    const [resposta] = await Promise.all([
      page.waitForResponse(res =>
        res.request().method() === metodo && new URL(res.url()).pathname === caminho),
      operacao.getByRole('button', { name: 'Execute', exact: true }).click(),
    ]);
    const dados = await resposta.json();
    if (resposta.status() !== codigo) {
      const consulta = paginado ? new URL(resposta.url()).search : '';
      throw new Error(`${metodo} ${caminho}${consulta} retornou HTTP ${resposta.status()}: ${dados.mensagem ?? 'resposta inesperada'}`);
    }

    const exibicao = operacao.locator('.live-responses-table');
    await exibicao.scrollIntoViewIfNeeded();
    await esperar(pausa);
    return dados;
  }

  async function login(conta, credencialAdmin = false) {
    const { token } = await executar('POST', '/auth/login', { corpo: conta, credencialAdmin });
    if (!token) throw new Error('O login não retornou um token.');
    return token;
  }

  async function autorizar(token) {
    await page.locator('.auth-wrapper').getByRole('button', { name: 'Authorize' }).click();
    const modal = page.locator('.dialog-ux .modal-ux');
    const sair = modal.getByRole('button').filter({ hasText: /^Logout$/ });
    const confirmar = modal.getByRole('button').filter({ hasText: /^Authorize$/ });
    await sair.or(confirmar).waitFor();
    if (await sair.isVisible()) await sair.click();
    await modal.locator('.auth-container input').fill(token);
    await esperar(Math.min(pausa, 800));
    await confirmar.click();
    await modal.getByRole('button', { name: 'Close', exact: true }).click();
  }

  function conferirStatus(chamado, esperado) {
    if (chamado?.status !== esperado) {
      throw new Error(`O status esperado era ${esperado}. Recebido: ${chamado?.status}.`);
    }
  }

  await mostrar('Preparação · Login como administrador');
  await autorizar(await login(admin, true));
  await mostrar('Preparação · Consultar setores');
  const setores = await executar('GET', '/setores', { paginado: true });
  await mostrar('Preparação · Escolher uma categoria');
  const categorias = await executar('GET', '/categorias', { paginado: true });
  const disponiveis = categorias.itens.filter(item => setores.itens.some(setor => setor.id === item.setorId));
  const categoria = disponiveis.find(item => item.nome === 'Rede') ?? disponiveis[0];
  if (!categoria) throw new Error('Nenhuma categoria vinculada aos setores listados.');

  await mostrar('Preparação · Cadastrar técnico no setor da categoria');
  await executar('POST', '/usuarios', {
    codigo: 201,
    corpo: { nome: 'Técnico da apresentação', ...tecnico, matricula: `TEC-${sufixo}`, setorId: categoria.setorId },
  });

  await mostrar('1 de 7 · Registrar o solicitante');
  await executar('POST', '/auth/registrar', {
    codigo: 201,
    corpo: { nome: 'Luis da Apresentação', ...solicitante, matricula: `SOL-${sufixo}` },
  });
  await mostrar('2 de 7 · Login e autorização do solicitante');
  await autorizar(await login(solicitante));
  await mostrar('3 de 7 · Solicitante abre o chamado');
  const chamado = await executar('POST', '/chamados', {
    codigo: 201,
    corpo: {
      titulo: 'Sem acesso à rede Wi-Fi',
      descricao: 'O computador não consegue se conectar à rede do campus.',
      local: 'Laboratório de informática',
      prioridade: 'ALTA',
      categoriaId: categoria.id,
    },
  });
  conferirStatus(chamado, 'ABERTO');
  const { id } = chamado;

  await mostrar('4 de 7 · Login e autorização do técnico');
  await autorizar(await login(tecnico));
  await mostrar(`4 de 7 · Técnico assume o chamado #${id}`);
  conferirStatus(await executar('PATCH', '/chamados/{id}/assumir', { id }), 'EM_ATENDIMENTO');
  await mostrar('5 de 7 · Técnico registra uma interação');
  const interacao = await executar('POST', '/chamados/{id}/interacoes', {
    id, codigo: 201, corpo: { texto: 'Estou verificando a conexão no laboratório.' },
  });
  await mostrar('6 de 7 · Técnico resolve o chamado');
  const solucao = 'Reconfigurei a conexão Wi-Fi e confirmei o acesso à rede.';
  conferirStatus(await executar('PATCH', '/chamados/{id}/resolver', { id, corpo: { solucao } }), 'RESOLVIDO');
  await mostrar('7 de 7 · Consultar solução e histórico');
  const detalhes = await executar('GET', '/chamados/{id}', { id });
  conferirStatus(detalhes.chamado, 'RESOLVIDO');
  if (!detalhes.chamado.dataFechamento || detalhes.chamado.solucao !== solucao
      || !detalhes.interacoes?.some(item => item.id === interacao.id)) {
    throw new Error('A resposta final não contém a solução, a data de fechamento ou a interação esperada.');
  }
  await mostrar(`Chamado #${id} RESOLVIDO. Feche a janela quando terminar de mostrar o histórico.`);
  await new Promise(resolve => {
    page.once('close', resolve);
    if (page.isClosed()) resolve();
  });
} catch (erro) {
  console.error(`Demonstração interrompida em “${etapa}”. ${erro.message}`);
  process.exitCode = 1;
} finally {
  await browser?.close();
}
