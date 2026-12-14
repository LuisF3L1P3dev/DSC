package br.edu.ifrn.api_chamados_ifrn.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.ifrn.api_chamados_ifrn.repository.UsuarioRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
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

        mvc.perform(put("/usuarios/{id}", usuario.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Marina","email":"outro@example.com","matricula":"2026999",
                                 "tipo":"TECNICO","setorId":1}
                                """))
                .andExpect(status().isConflict());
        mvc.perform(post("/auth/registrar").contentType(MediaType.APPLICATION_JSON).content(registro))
                .andExpect(status().isConflict());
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
