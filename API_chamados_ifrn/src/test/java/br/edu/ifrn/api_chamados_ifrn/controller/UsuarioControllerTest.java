package br.edu.ifrn.api_chamados_ifrn.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "spring.jpa.open-in-view=false")
@AutoConfigureMockMvc
@WithMockUser(roles = "ADMIN")
@Transactional
class UsuarioControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void protegeContasQueNaoSaoDeTecnicos() throws Exception {
        String dados = """
                {"nome":"Conta","email":"conta@example.com","matricula":"2026999","setorId":1}
                """;
        mvc.perform(put("/usuarios/2").contentType(MediaType.APPLICATION_JSON).content(dados))
                .andExpect(status().isConflict());

        jdbcTemplate.update("UPDATE usuario SET tipo = 'ADMIN', senha_hash = ? WHERE id = 1", "hash-de-teste");
        mvc.perform(get("/usuarios/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("ADMIN"))
                .andExpect(jsonPath("$.senhaHash").doesNotHaveJsonPath());
        mvc.perform(put("/usuarios/1").contentType(MediaType.APPLICATION_JSON).content(dados))
                .andExpect(status().isConflict());
    }

    @Test
    void cadastraConsultaEAtualizaTecnico() throws Exception {
        MvcResult criada = mvc.perform(post("/usuarios").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Joao Silva","email":"joao@example.com",
                                 "matricula":"2026100","setorId":1,"senha":"senha-de-teste","tipo":"ADMIN"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.nome").value("Joao Silva"))
                .andExpect(jsonPath("$.setorId").value(1))
                .andExpect(jsonPath("$.tipo").value("TECNICO"))
                .andReturn();

        String caminho = criada.getResponse().getHeader("Location");
        int id = JsonPath.read(criada.getResponse().getContentAsString(), "$.id");
        mvc.perform(get(caminho))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.email").value("joao@example.com"));
        mvc.perform(put(caminho).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Joao Atualizado","email":"joao@example.com",
                                 "matricula":"2026100","setorId":2}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Joao Atualizado"))
                .andExpect(jsonPath("$.setorId").value(2))
                .andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void listaComFiltrosCombinadosEPaginacao() throws Exception {
        mvc.perform(get("/usuarios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tamanhoPagina").value(10))
                .andExpect(jsonPath("$.totalElementos").value(4));
        mvc.perform(get("/usuarios").param("nome", "aN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(2));
        mvc.perform(get("/usuarios").param("tipo", "TECNICO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(2));
        mvc.perform(get("/usuarios").param("setorId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].nome").value("Carlos"))
                .andExpect(jsonPath("$.totalElementos").value(1));
        mvc.perform(get("/usuarios").param("nome", "c").param("tipo", "TECNICO").param("setorId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].nome").value("Carlos"))
                .andExpect(jsonPath("$.totalElementos").value(1));
        mvc.perform(get("/usuarios").param("size", "100").param("sort", "id,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].nome").value("Daniela"))
                .andExpect(jsonPath("$.tamanhoPagina").value(50));
    }

    @Test
    void devolveErrosPadronizadosParaDadosInvalidosEConflitos() throws Exception {
        mvc.perform(post("/usuarios").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Ana","email":"email-invalido","matricula":"1",
                                 "tipo":"SOLICITANTE"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.caminho").value("/usuarios"));
        mvc.perform(post("/usuarios").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Carlos","email":"carlos-novo@example.com","matricula":"2",
                                 "tipo":"TECNICO"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mvc.perform(post("/usuarios").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Novo","email":"ANA@EXAMPLE.COM","matricula":"3",
                                 "setorId":1,"senha":"senha-de-teste"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
        mvc.perform(post("/usuarios").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Carlos","email":"carlos-novo@example.com","matricula":"2",
                                 "tipo":"TECNICO","setorId":999999}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
        mvc.perform(get("/usuarios/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
