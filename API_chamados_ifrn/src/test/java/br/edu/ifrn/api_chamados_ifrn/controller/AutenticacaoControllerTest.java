package br.edu.ifrn.api_chamados_ifrn.controller;

import static br.edu.ifrn.api_chamados_ifrn.config.AutenticacaoConfig.EMISSOR_JWT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.ifrn.api_chamados_ifrn.config.AdminInicializador;
import br.edu.ifrn.api_chamados_ifrn.model.TipoUsuario;
import br.edu.ifrn.api_chamados_ifrn.repository.UsuarioRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.validation.Validator;
import java.time.Duration;
import java.time.Instant;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "JWT_EXPIRATION_SECONDS=300")
@AutoConfigureMockMvc
@Transactional
class AutenticacaoControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SecretKey jwtSigningKey;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private Validator validator;

    @Test
    void outroTecnicoDoMesmoSetorNaoPodeInteragirOuResolverChamadoAtribuido() throws Exception {
        SolicitanteLogado solicitante = registrarEEntrar("dono.mesmo.setor@example.com");
        String carlos = entrarComoTecnico(3L);
        var colega = usuarioRepository.findById(4L).orElseThrow();
        colega.setSetor(usuarioRepository.findById(3L).orElseThrow().getSetor());
        usuarioRepository.flush();
        String daniela = entrarComoTecnico(4L);
        String chamado = abrirComo(solicitante, solicitante.id());

        mvc.perform(patch(chamado + "/assumir").header(HttpHeaders.AUTHORIZATION, carlos))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tecnicoId").value(3));
        mvc.perform(get(chamado).header(HttpHeaders.AUTHORIZATION, daniela))
                .andExpect(status().isOk());
        mvc.perform(post(chamado + "/interacoes").header(HttpHeaders.AUTHORIZATION, daniela)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"texto":"Tentativa de interação"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        mvc.perform(patch(chamado + "/resolver").header(HttpHeaders.AUTHORIZATION, daniela)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"solucao":"Tentativa de resolução"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        mvc.perform(get(chamado).header(HttpHeaders.AUTHORIZATION, solicitante.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chamado.status").value("EM_ATENDIMENTO"))
                .andExpect(jsonPath("$.interacoes.length()").value(0));
        mvc.perform(patch(chamado + "/resolver").header(HttpHeaders.AUTHORIZATION, carlos)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"solucao":"Problema resolvido pelo técnico atribuído"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVIDO"));
    }

    @Test
    void tecnicoAtendeSomenteNoProprioSetorComIdentidadeDoJwt() throws Exception {
        SolicitanteLogado solicitante = registrarEEntrar("solicitante.setor@example.com");
        String carlos = entrarComoTecnico(3L);
        String daniela = entrarComoTecnico(4L);
        String chamadoRede = abrirComo(solicitante, solicitante.id(), 1);
        String chamadoInfra = abrirComo(solicitante, solicitante.id(), 3);

        mvc.perform(get("/chamados").param("size", "1").header(HttpHeaders.AUTHORIZATION, carlos))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.itens[0].categoriaId").value(1));
        mvc.perform(get("/chamados").param("setorId", "2").header(HttpHeaders.AUTHORIZATION, carlos))
                .andExpect(status().isForbidden());
        mvc.perform(get(chamadoRede).header(HttpHeaders.AUTHORIZATION, carlos))
                .andExpect(status().isOk());
        mvc.perform(get(chamadoInfra).header(HttpHeaders.AUTHORIZATION, carlos))
                .andExpect(status().isForbidden());
        mvc.perform(patch(chamadoInfra + "/assumir").header(HttpHeaders.AUTHORIZATION, carlos))
                .andExpect(status().isForbidden());

        mvc.perform(patch(chamadoRede + "/assumir").header(HttpHeaders.AUTHORIZATION, carlos)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"tecnicoId":4}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tecnicoId").value(3))
                .andExpect(jsonPath("$.status").value("EM_ATENDIMENTO"));
        mvc.perform(get("/usuarios/3/chamados").header(HttpHeaders.AUTHORIZATION, carlos))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1));
        mvc.perform(get("/usuarios/3/chamados").header(HttpHeaders.AUTHORIZATION, daniela))
                .andExpect(status().isForbidden());

        String interacao = """
                {"texto":"Equipamento verificado","autorId":3}
                """;
        String resolucao = """
                {"solucao":"Cabo substituído","tecnicoId":3}
                """;
        mvc.perform(post(chamadoRede + "/interacoes").header(HttpHeaders.AUTHORIZATION, daniela)
                        .contentType(MediaType.APPLICATION_JSON).content(interacao))
                .andExpect(status().isForbidden());
        mvc.perform(patch(chamadoRede + "/resolver").header(HttpHeaders.AUTHORIZATION, daniela)
                        .contentType(MediaType.APPLICATION_JSON).content(resolucao))
                .andExpect(status().isForbidden());
        mvc.perform(post(chamadoRede + "/interacoes").header(HttpHeaders.AUTHORIZATION, carlos)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"texto":"Equipamento verificado","autorId":4}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.autorId").value(3));
        mvc.perform(patch(chamadoRede + "/resolver").header(HttpHeaders.AUTHORIZATION, carlos)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"solucao":"Cabo substituído"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tecnicoId").value(3))
                .andExpect(jsonPath("$.status").value("RESOLVIDO"))
                .andExpect(jsonPath("$.dataFechamento").isNotEmpty());
    }

    private String entrarComoTecnico(Long id) throws Exception {
        var tecnico = usuarioRepository.findById(id).orElseThrow();
        tecnico.setSenhaHash(passwordEncoder.encode("senha-tec"));
        usuarioRepository.flush();
        var login = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"senha-tec"}
                                """.formatted(tecnico.getEmail())))
                .andExpect(status().isOk()).andReturn();
        String token = JsonPath.read(login.getResponse().getContentAsString(), "$.token");
        return "Bearer " + token;
    }

    @Test
    void restringeAberturaConsultaInteracaoECancelamentoAoSolicitanteAutenticado() throws Exception {
        SolicitanteLogado ana = registrarEEntrar("ana.auth@example.com");
        SolicitanteLogado bruno = registrarEEntrar("bruno.auth@example.com");
        String chamadoAna = abrirComo(ana, bruno.id());
        String chamadoBruno = abrirComo(bruno, ana.id());

        mvc.perform(get("/chamados").param("status", "ABERTO").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.itens[0].solicitanteId").value(ana.id()));
        mvc.perform(get("/chamados").param("solicitanteId", Integer.toString(bruno.id()))
                        .header(HttpHeaders.AUTHORIZATION, ana.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/usuarios/{id}/chamados", ana.id()).header(HttpHeaders.AUTHORIZATION, ana.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1));
        mvc.perform(get("/usuarios/{id}/chamados", bruno.id()).header(HttpHeaders.AUTHORIZATION, ana.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(get(chamadoAna).header(HttpHeaders.AUTHORIZATION, ana.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chamado.solicitanteId").value(ana.id()));
        mvc.perform(get(chamadoBruno).header(HttpHeaders.AUTHORIZATION, ana.bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        String interacao = """
                {"texto":"Detalhes do chamado","autorId":%d}
                """.formatted(bruno.id());
        mvc.perform(post(chamadoAna + "/interacoes").header(HttpHeaders.AUTHORIZATION, ana.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(interacao))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.autorId").value(ana.id()));
        mvc.perform(post(chamadoBruno + "/interacoes").header(HttpHeaders.AUTHORIZATION, ana.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(interacao))
                .andExpect(status().isForbidden());
        mvc.perform(patch(chamadoBruno + "/cancelar").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(patch(chamadoAna + "/cancelar").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADO"));
    }

    private SolicitanteLogado registrarEEntrar(String email) throws Exception {
        var cadastro = mvc.perform(post("/auth/registrar").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Solicitante de teste","email":"%s","matricula":"S1000","senha":"senha-sol"}
                                """.formatted(email)))
                .andExpect(status().isCreated()).andReturn();
        var login = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"senha-sol"}
                                """.formatted(email)))
                .andExpect(status().isOk()).andReturn();
        int id = JsonPath.read(cadastro.getResponse().getContentAsString(), "$.id");
        String token = JsonPath.read(login.getResponse().getContentAsString(), "$.token");
        return new SolicitanteLogado(id, "Bearer " + token);
    }

    private String abrirComo(SolicitanteLogado usuario, int outroSolicitante) throws Exception {
        return abrirComo(usuario, outroSolicitante, 1);
    }

    private String abrirComo(SolicitanteLogado usuario, int outroSolicitante, int categoriaId) throws Exception {
        return mvc.perform(post("/chamados").header(HttpHeaders.AUTHORIZATION, usuario.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"titulo":"Teste de permissão","descricao":"Falha no laboratório","local":"Bloco A",
                                 "categoriaId":%d,"solicitanteId":%d}
                                """.formatted(categoriaId, outroSolicitante)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.solicitanteId").value(usuario.id()))
                .andReturn().getResponse().getHeader("Location");
    }

    private record SolicitanteLogado(int id, String bearer) {
    }

    @Test
    void criaAdministradorComBCryptEConservaCredencialAoRepetirSeed() throws Exception {
        String email = "admin.seed@example.com";
        String senha = "senha-de-admin-no-teste";
        var argumentos = new DefaultApplicationArguments();
        new AdminInicializador(usuarioRepository, passwordEncoder, validator, email, senha).run(argumentos);
        new AdminInicializador(usuarioRepository, passwordEncoder, validator, "ADMIN.SEED@EXAMPLE.COM",
                "outra-senha-local").run(argumentos);

        var admin = usuarioRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(admin.getTipo()).isEqualTo(TipoUsuario.ADMIN);
        assertThat(admin.isAtivo()).isTrue();
        assertThat(admin.getSetor()).isNull();
        assertThat(passwordEncoder.matches(senha, admin.getSenhaHash())).isTrue();

        var resposta = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"%s"}
                                """.formatted(email, senha)))
                .andExpect(status().isOk())
                .andReturn();
        String token = JsonPath.read(resposta.getResponse().getContentAsString(), "$.token");
        assertThat(jwtDecoder.decode(token).getClaimAsString("perfil")).isEqualTo("ADMIN");
        mvc.perform(post("/setores").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Setor autorizado","sigla":"TESTE-AUTH-ADMIN"}
                                """))
                .andExpect(status().isCreated());
        String bearerAdmin = "Bearer " + token;
        mvc.perform(get("/chamados").header(HttpHeaders.AUTHORIZATION, bearerAdmin))
                .andExpect(status().isOk());
        mvc.perform(post("/chamados").header(HttpHeaders.AUTHORIZATION, bearerAdmin))
                .andExpect(status().isForbidden());

        var cadastro = mvc.perform(post("/usuarios").header(HttpHeaders.AUTHORIZATION, bearerAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Técnico de teste","email":"tecnico.auth@example.com",
                                 "matricula":"T1000","setorId":1,"senha":"senha-do-tecnico"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("TECNICO"))
                .andExpect(jsonPath("$.senhaHash").doesNotHaveJsonPath())
                .andReturn();
        String caminhoTecnico = cadastro.getResponse().getHeader("Location");
        String loginTecnico = """
                {"email":"tecnico.auth@example.com","senha":"senha-do-tecnico"}
                """;
        var login = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(loginTecnico))
                .andExpect(status().isOk()).andReturn();
        String tokenTecnico = JsonPath.read(login.getResponse().getContentAsString(), "$.token");
        String bearerTecnico = "Bearer " + tokenTecnico;
        mvc.perform(get("/setores").header(HttpHeaders.AUTHORIZATION, bearerTecnico))
                .andExpect(status().isOk());
        mvc.perform(get("/chamados").header(HttpHeaders.AUTHORIZATION, bearerTecnico))
                .andExpect(status().isOk());
        mvc.perform(patch(caminhoTecnico + "/desativar").header(HttpHeaders.AUTHORIZATION, bearerTecnico))
                .andExpect(status().isForbidden());
        mvc.perform(patch(caminhoTecnico + "/desativar").header(HttpHeaders.AUTHORIZATION, bearerAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(false));
        mvc.perform(get("/setores").header(HttpHeaders.AUTHORIZATION, bearerTecnico))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(loginTecnico))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void seedRecusaEmailJaVinculadoASolicitante() {
        var seed = new AdminInicializador(usuarioRepository, passwordEncoder, validator, "ANA@example.com",
                "senha-de-admin-no-teste");

        assertThatThrownBy(() -> seed.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ADMIN_EMAIL");
        var solicitante = usuarioRepository.findByEmailIgnoreCase("ana@example.com").orElseThrow();
        assertThat(solicitante.getTipo()).isEqualTo(TipoUsuario.SOLICITANTE);
        assertThat(solicitante.getSenhaHash()).isNull();
    }

    @Test
    void registraSolicitanteEEmiteTokenAssinadoComPerfilEExpiracao() throws Exception {
        String registro = """
                {"nome":"Marina","email":"Marina@example.com","matricula":"2026999",
                 "senha":"senha-de-teste","tipo":"ADMIN","ativo":false,"setorId":1}
                """;
        var criado = mvc.perform(post("/auth/registrar").contentType(MediaType.APPLICATION_JSON).content(registro))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("SOLICITANTE"))
                .andExpect(jsonPath("$.senha").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.senhaHash").doesNotHaveJsonPath())
                .andReturn();

        var usuario = usuarioRepository.findByEmailIgnoreCase("marina@example.com").orElseThrow();
        assertThat(usuario.getSetor()).isNull();
        assertThat(usuario.isAtivo()).isTrue();
        assertThat(passwordEncoder.matches("senha-de-teste", usuario.getSenhaHash())).isTrue();
        assertThat(criado.getResponse().getHeader("Location")).isEqualTo("/usuarios/" + usuario.getId());

        var resposta = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"MARINA@example.com","senha":"senha-de-teste"}
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.tipo").value("Bearer"))
                .andExpect(jsonPath("$.expiraEm").exists())
                .andReturn();

        String token = JsonPath.read(resposta.getResponse().getContentAsString(), "$.token");
        var decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey).macAlgorithm(MacAlgorithm.HS256).build();
        var jwt = decoder.decode(token);
        assertThat(jwt.getSubject()).isEqualTo("marina@example.com");
        assertThat(jwt.getClaimAsString("perfil")).isEqualTo("SOLICITANTE");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(5));

        String bearer = "Bearer " + token;
        var consulta = mvc.perform(get("/setores").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andReturn();
        assertThat(consulta.getRequest().getSession(false)).isNull();
        assertThat(resposta.getRequest().getSession(false)).isNull();
        mvc.perform(get("/setores").param("access_token", token))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/setores").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Setor protegido","sigla":"TESTE-AUTH-403"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.mensagem").value("Acesso negado."))
                .andExpect(jsonPath("$.caminho").value("/setores"));

        mvc.perform(put("/categorias/1").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.caminho").value("/categorias/1"));

        mvc.perform(put("/usuarios/{id}", usuario.getId()).contentType(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .content("""
                                {"nome":"Marina","email":"outro@example.com","matricula":"2026999",
                                 "tipo":"TECNICO","setorId":1}
                                """))
                .andExpect(status().isForbidden());
        mvc.perform(post("/auth/registrar").contentType(MediaType.APPLICATION_JSON).content(registro))
                .andExpect(status().isConflict());
    }

    @Test
    void bloqueiaRotaProtegidaSemTokenOuComTokenMalformado() throws Exception {
        mvc.perform(get("/chamados"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.caminho").value("/chamados"));
        mvc.perform(get("/chamados").header(HttpHeaders.AUTHORIZATION, "Bearer invalido"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\""))
                .andExpect(jsonPath("$.status").value(401));
        mvc.perform(get("/auth/login"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/logout"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejeitaTokenExpiradoSemExpiracaoComEmissorDiferenteOuAssinaturaAdulterada() throws Exception {
        Instant agora = Instant.now();
        var usuario = usuarioRepository.findById(1L).orElseThrow();
        usuario.setSenhaHash(passwordEncoder.encode("senha-de-teste"));
        usuarioRepository.flush();
        var base = JwtClaimsSet.builder().issuer(EMISSOR_JWT)
                .subject(usuario.getEmail()).claim("perfil", "SOLICITANTE").claim("uid", usuario.getId().toString());
        var cabecalho = JwsHeader.with(MacAlgorithm.HS256).build();
        String semExpiracao = jwtEncoder.encode(JwtEncoderParameters.from(cabecalho, base.build())).getTokenValue();
        String expirado = jwtEncoder.encode(JwtEncoderParameters.from(
                cabecalho, base.expiresAt(agora.minusSeconds(5)).build())).getTokenValue();
        String outroEmissor = jwtEncoder.encode(JwtEncoderParameters.from(
                cabecalho, base.issuer("outro-emissor").expiresAt(agora.plusSeconds(60)).build())).getTokenValue();
        String valido = jwtEncoder.encode(JwtEncoderParameters.from(
                cabecalho, base.issuer(EMISSOR_JWT).build())).getTokenValue();
        mvc.perform(get("/setores").header(HttpHeaders.AUTHORIZATION, "Bearer " + valido))
                .andExpect(status().isOk());
        int inicioAssinatura = valido.lastIndexOf('.') + 1;
        String adulterado = valido.substring(0, inicioAssinatura)
                + (valido.charAt(inicioAssinatura) == 'A' ? 'B' : 'A')
                + valido.substring(inicioAssinatura + 1);

        for (String token : new String[]{expirado, semExpiracao, outroEmissor, adulterado}) {
            mvc.perform(get("/setores").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.mensagem").value("Token Bearer ausente ou inválido."));
        }
    }

    @Test
    void devolve401PadronizadoParaSenhaIncorretaContaSemCredencialOuEmailInexistente() throws Exception {
        var usuario = usuarioRepository.findById(3L).orElseThrow();
        usuario.setSenhaHash(passwordEncoder.encode("senha-de-teste"));
        usuarioRepository.flush();

        for (String email : new String[]{"carlos@example.com", "ana@example.com", "ausente@example.com"}) {
            mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email":"%s","senha":"incorreta"}
                                    """.formatted(email)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.mensagem").value("E-mail ou senha inválidos."))
                    .andExpect(jsonPath("$.token").doesNotHaveJsonPath());
        }
    }

    @Test
    void validaLimiteDoBCryptEmBytes() throws Exception {
        mvc.perform(post("/auth/registrar").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Marina","email":"marina@example.com","matricula":"2026999","senha":"%s"}
                                """.formatted("é".repeat(37))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("A senha deve ter no máximo 72 bytes em UTF-8."));
    }
}
