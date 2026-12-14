package br.edu.ifrn.api_chamados_ifrn.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.edu.ifrn.api_chamados_ifrn.dto.RegistroRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.UsuarioRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.UsuarioResponse;
import br.edu.ifrn.api_chamados_ifrn.exception.RecursoNaoEncontradoException;
import br.edu.ifrn.api_chamados_ifrn.exception.RegraNegocioException;
import br.edu.ifrn.api_chamados_ifrn.mapper.UsuarioMapperImpl;
import br.edu.ifrn.api_chamados_ifrn.model.Setor;
import br.edu.ifrn.api_chamados_ifrn.model.TipoUsuario;
import br.edu.ifrn.api_chamados_ifrn.model.Usuario;
import br.edu.ifrn.api_chamados_ifrn.repository.UsuarioRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private SetorService setorService;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UsuarioService usuarioService;

    @BeforeEach
    void configurarServico() {
        usuarioService = new UsuarioService(usuarioRepository, setorService, new UsuarioMapperImpl(), passwordEncoder);
    }

    @Test
    void cadastraSolicitanteSemSetor() {
        RegistroRequest request = new RegistroRequest("Ana Silva", "ana@ifrn.edu.br", "2026001", "senha");
        when(usuarioRepository.existsByEmailIgnoreCase(request.email())).thenReturn(false);
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(this::salvarComId);

        UsuarioResponse response = usuarioService.registrarSolicitante(request, "hash");

        assertThat(response.id()).isEqualTo(20L);
        assertThat(response.nome()).isEqualTo("Ana Silva");
        assertThat(response.email()).isEqualTo(request.email());
        assertThat(response.tipo()).isEqualTo(TipoUsuario.SOLICITANTE);
        assertThat(response.setorId()).isNull();
        verify(setorService, never()).obter(any());
    }

    @Test
    void cadastraTecnicoVinculadoAoSetorInformado() {
        UsuarioRequest request = new UsuarioRequest(
                "Carlos Lima", "carlos@ifrn.edu.br", "2026002", 1L, "senha");
        Setor setor = new Setor();
        setor.setId(1L);
        when(setorService.obter(1L)).thenReturn(setor);
        when(passwordEncoder.encode("senha")).thenReturn("hash");
        when(usuarioRepository.existsByEmailIgnoreCase(request.email())).thenReturn(false);
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(this::salvarComId);

        UsuarioResponse response = usuarioService.cadastrar(request);

        assertThat(response.tipo()).isEqualTo(TipoUsuario.TECNICO);
        assertThat(response.setorId()).isEqualTo(1L);
    }

    @Test
    void rejeitaCadastroDeTecnicoSemSenha() {
        assertThatThrownBy(() -> usuarioService.cadastrar(tecnico("carlos@ifrn.edu.br")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Informe uma senha para o técnico.");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void rejeitaEmailJaCadastrado() {
        UsuarioRequest request = tecnico("ana@example.com");
        when(usuarioRepository.existsByEmailIgnoreCase(request.email())).thenReturn(true);

        assertThatThrownBy(() -> usuarioService.cadastrar(request))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Já existe um usuário cadastrado com este e-mail.");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void permiteManterEmailDoProprioUsuarioAoAtualizar() {
        Usuario usuario = new Usuario();
        usuario.setId(7L);
        usuario.setNome("Ana Silva");
        usuario.setEmail("ana@ifrn.edu.br");
        usuario.setMatricula("2026001");
        usuario.setTipo(TipoUsuario.TECNICO);
        when(setorService.obter(1L)).thenReturn(new Setor());
        when(usuarioRepository.buscarParaAtualizacao(7L)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.existsByEmailIgnoreCaseAndIdNot("ana@ifrn.edu.br", 7L)).thenReturn(false);
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UsuarioResponse response = usuarioService.atualizar(7L, tecnico("ana@ifrn.edu.br"));

        assertThat(response.id()).isEqualTo(7L);
        assertThat(response.email()).isEqualTo("ana@ifrn.edu.br");
    }

    @Test
    void rejeitaEmailDeOutroUsuarioAoAtualizar() {
        Usuario usuario = new Usuario();
        usuario.setId(7L);
        usuario.setTipo(TipoUsuario.TECNICO);
        when(usuarioRepository.buscarParaAtualizacao(7L)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.existsByEmailIgnoreCaseAndIdNot("bruno@example.com", 7L)).thenReturn(true);

        assertThatThrownBy(() -> usuarioService.atualizar(7L, tecnico("bruno@example.com")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Já existe um usuário cadastrado com este e-mail.");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void listaSemFiltrosUsandoConsultaPaginadaPadrao() {
        PageRequest pageable = PageRequest.of(0, 10);
        when(usuarioRepository.findAll(pageable)).thenReturn(Page.empty(pageable));

        assertThat(usuarioService.listar("  ", null, null, pageable).getContent()).isEmpty();

        verify(usuarioRepository).findAll(pageable);
    }

    @Test
    void encaminhaFiltrosCombinadosAoRepositorio() {
        PageRequest pageable = PageRequest.of(0, 10);
        when(usuarioRepository.findByNomeContainingIgnoreCaseAndTipoAndSetor_Id(
                "Ana", TipoUsuario.TECNICO, 1L, pageable)).thenReturn(Page.empty(pageable));

        usuarioService.listar(" Ana ", TipoUsuario.TECNICO, 1L, pageable);

        verify(usuarioRepository).findByNomeContainingIgnoreCaseAndTipoAndSetor_Id(
                "Ana", TipoUsuario.TECNICO, 1L, pageable);
    }

    @Test
    void retorna404QuandoUsuarioNaoExiste() {
        when(usuarioRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> usuarioService.buscarPorId(999L))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Usuário não encontrado: 999");
    }

    private UsuarioRequest tecnico(String email) {
        return new UsuarioRequest("Ana Silva", email, "2026001", 1L, null);
    }

    private Usuario salvarComId(InvocationOnMock invocation) {
        Usuario usuario = invocation.getArgument(0);
        usuario.setId(20L);
        return usuario;
    }
}
