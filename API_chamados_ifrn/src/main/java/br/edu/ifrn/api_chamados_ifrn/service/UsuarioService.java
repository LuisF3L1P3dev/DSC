package br.edu.ifrn.api_chamados_ifrn.service;

import br.edu.ifrn.api_chamados_ifrn.dto.RegistroRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.UsuarioRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.UsuarioResponse;
import br.edu.ifrn.api_chamados_ifrn.exception.RecursoNaoEncontradoException;
import br.edu.ifrn.api_chamados_ifrn.exception.RegraNegocioException;
import br.edu.ifrn.api_chamados_ifrn.mapper.UsuarioMapper;
import br.edu.ifrn.api_chamados_ifrn.model.Setor;
import br.edu.ifrn.api_chamados_ifrn.model.TipoUsuario;
import br.edu.ifrn.api_chamados_ifrn.model.Usuario;
import br.edu.ifrn.api_chamados_ifrn.repository.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final SetorService setorService;
    private final UsuarioMapper usuarioMapper;
    private final PasswordEncoder passwordEncoder;

    public UsuarioService(UsuarioRepository usuarioRepository, SetorService setorService, UsuarioMapper usuarioMapper,
            PasswordEncoder passwordEncoder) {
        this.usuarioRepository = usuarioRepository;
        this.setorService = setorService;
        this.usuarioMapper = usuarioMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public UsuarioResponse cadastrar(UsuarioRequest request) {
        String email = request.email().toLowerCase(Locale.ROOT);
        validarEmailUnico(email, null);
        Setor setor = setorService.obter(request.setorId());
        Usuario usuario = usuarioMapper.toEntity(request);
        usuario.setSetor(setor);
        usuario.setEmail(email);
        usuario.setSenhaHash(gerarHash(request.senha()));
        return usuarioMapper.toResponse(usuarioRepository.save(usuario));
    }

    @Transactional
    public UsuarioResponse registrarSolicitante(RegistroRequest request, String senhaHash) {
        String email = request.email().toLowerCase(Locale.ROOT);
        validarEmailUnico(email, null);
        Usuario usuario = usuarioMapper.toEntity(request);
        usuario.setEmail(email);
        usuario.setSenhaHash(senhaHash);
        return usuarioMapper.toResponse(usuarioRepository.save(usuario));
    }

    @Transactional(readOnly = true)
    public UsuarioResponse buscarPorId(Long id) {
        return usuarioMapper.toResponse(obter(id));
    }

    @Transactional(readOnly = true)
    public Page<UsuarioResponse> listar(String nome, TipoUsuario tipo, Long setorId, Pageable pageable) {
        String nomeFiltro = nome == null || nome.isBlank() ? null : nome.trim();
        Page<Usuario> usuarios;

        if (nomeFiltro != null && tipo != null && setorId != null) {
            usuarios = usuarioRepository.findByNomeContainingIgnoreCaseAndTipoAndSetor_Id(
                    nomeFiltro, tipo, setorId, pageable);
        } else if (nomeFiltro != null && tipo != null) {
            usuarios = usuarioRepository.findByNomeContainingIgnoreCaseAndTipo(nomeFiltro, tipo, pageable);
        } else if (nomeFiltro != null && setorId != null) {
            usuarios = usuarioRepository.findByNomeContainingIgnoreCaseAndSetor_Id(nomeFiltro, setorId, pageable);
        } else if (tipo != null && setorId != null) {
            usuarios = usuarioRepository.findByTipoAndSetor_Id(tipo, setorId, pageable);
        } else if (nomeFiltro != null) {
            usuarios = usuarioRepository.findByNomeContainingIgnoreCase(nomeFiltro, pageable);
        } else if (tipo != null) {
            usuarios = usuarioRepository.findByTipo(tipo, pageable);
        } else if (setorId != null) {
            usuarios = usuarioRepository.findBySetor_Id(setorId, pageable);
        } else {
            usuarios = usuarioRepository.findAll(pageable);
        }

        return usuarios.map(usuarioMapper::toResponse);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public UsuarioResponse atualizar(Long id, UsuarioRequest request) {
        Usuario usuario = obterTecnicoParaAtualizacao(id);
        String email = request.email().toLowerCase(Locale.ROOT);
        validarEmailUnico(email, id);
        Setor setor = setorService.obter(request.setorId());
        usuarioMapper.atualizar(request, usuario);
        usuario.setSetor(setor);
        usuario.setEmail(email);
        if (request.senha() != null) {
            usuario.setSenhaHash(gerarHash(request.senha()));
        }
        return usuarioMapper.toResponse(usuarioRepository.save(usuario));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public UsuarioResponse desativar(Long id) {
        Usuario tecnico = obterTecnicoParaAtualizacao(id);
        tecnico.setAtivo(false);
        return usuarioMapper.toResponse(tecnico);
    }

    private Usuario obter(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado: " + id));
    }

    private Usuario obterTecnicoParaAtualizacao(Long id) {
        Usuario usuario = usuarioRepository.buscarParaAtualizacao(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado: " + id));
        if (usuario.getTipo() != TipoUsuario.TECNICO) {
            throw new RegraNegocioException("Somente contas de técnicos podem ser alteradas por este cadastro.");
        }
        return usuario;
    }

    private String gerarHash(String senha) {
        if (senha == null || senha.isBlank()) {
            throw new IllegalArgumentException("Informe uma senha para o técnico.");
        }
        if (senha.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("A senha deve ter no máximo 72 bytes em UTF-8.");
        }
        return passwordEncoder.encode(senha);
    }

    private void validarEmailUnico(String email, Long idIgnorado) {
        boolean duplicado = idIgnorado == null
                ? usuarioRepository.existsByEmailIgnoreCase(email)
                : usuarioRepository.existsByEmailIgnoreCaseAndIdNot(email, idIgnorado);
        if (duplicado) {
            throw new RegraNegocioException("Já existe um usuário cadastrado com este e-mail.");
        }
    }
}
