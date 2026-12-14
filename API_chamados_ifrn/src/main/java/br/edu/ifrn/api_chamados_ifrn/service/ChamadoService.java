package br.edu.ifrn.api_chamados_ifrn.service;

import br.edu.ifrn.api_chamados_ifrn.config.UsuarioAutenticado;
import br.edu.ifrn.api_chamados_ifrn.dto.ChamadoRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.ChamadoDetalheResponse;
import br.edu.ifrn.api_chamados_ifrn.dto.ChamadoFiltro;
import br.edu.ifrn.api_chamados_ifrn.dto.ChamadoResponse;
import br.edu.ifrn.api_chamados_ifrn.dto.InteracaoResponse;
import br.edu.ifrn.api_chamados_ifrn.dto.AssumirChamadoRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.InteracaoRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.ResolverChamadoRequest;
import br.edu.ifrn.api_chamados_ifrn.exception.RecursoNaoEncontradoException;
import br.edu.ifrn.api_chamados_ifrn.exception.RegraNegocioException;
import br.edu.ifrn.api_chamados_ifrn.mapper.ChamadoMapper;
import br.edu.ifrn.api_chamados_ifrn.mapper.InteracaoMapper;
import br.edu.ifrn.api_chamados_ifrn.model.Categoria;
import br.edu.ifrn.api_chamados_ifrn.model.Chamado;
import br.edu.ifrn.api_chamados_ifrn.model.Interacao;
import br.edu.ifrn.api_chamados_ifrn.model.Setor;
import br.edu.ifrn.api_chamados_ifrn.model.Status;
import br.edu.ifrn.api_chamados_ifrn.model.TipoUsuario;
import br.edu.ifrn.api_chamados_ifrn.model.Usuario;
import br.edu.ifrn.api_chamados_ifrn.repository.CategoriaRepository;
import br.edu.ifrn.api_chamados_ifrn.repository.ChamadoRepository;
import br.edu.ifrn.api_chamados_ifrn.repository.InteracaoRepository;
import br.edu.ifrn.api_chamados_ifrn.repository.UsuarioRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChamadoService {

    private final ChamadoRepository chamadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final CategoriaRepository categoriaRepository;
    private final InteracaoRepository interacaoRepository;
    private final ChamadoMapper chamadoMapper;
    private final InteracaoMapper interacaoMapper;

    public ChamadoService(ChamadoRepository chamadoRepository, UsuarioRepository usuarioRepository,
            CategoriaRepository categoriaRepository, InteracaoRepository interacaoRepository,
            ChamadoMapper chamadoMapper, InteracaoMapper interacaoMapper) {
        this.chamadoRepository = chamadoRepository;
        this.usuarioRepository = usuarioRepository;
        this.categoriaRepository = categoriaRepository;
        this.interacaoRepository = interacaoRepository;
        this.chamadoMapper = chamadoMapper;
        this.interacaoMapper = interacaoMapper;
    }

    @Transactional
    public ChamadoResponse abrir(ChamadoRequest request, Long solicitanteId) {
        Usuario solicitante = usuarioRepository.findById(solicitanteId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Usuário não encontrado: " + solicitanteId));
        if (solicitante.getTipo() != TipoUsuario.SOLICITANTE) {
            throw new RegraNegocioException("Somente usuários do tipo SOLICITANTE podem abrir chamados.");
        }

        Categoria categoria = categoriaRepository.findById(request.categoriaId())
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Categoria não encontrada: " + request.categoriaId()));

        Chamado chamado = chamadoMapper.toEntity(request);
        chamado.setStatus(Status.ABERTO);
        chamado.setDataAbertura(LocalDateTime.now());
        chamado.setSolicitante(solicitante);
        chamado.setCategoria(categoria);

        return chamadoMapper.toResponse(chamadoRepository.save(chamado));
    }

    @Transactional
    public ChamadoResponse assumir(Long chamadoId, AssumirChamadoRequest request) {
        Chamado chamado = obterParaAtualizacao(chamadoId);
        if (chamado.getStatus() != Status.ABERTO) {
            throw new RegraNegocioException("Somente chamados com status ABERTO podem ser assumidos.");
        }

        Usuario tecnico = usuarioRepository.findById(request.tecnicoId())
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Usuário não encontrado: " + request.tecnicoId()));
        if (tecnico.getTipo() != TipoUsuario.TECNICO) {
            throw new RegraNegocioException("O usuário informado não é um técnico.");
        }

        Setor setorTecnico = tecnico.getSetor();
        Setor setorCategoria = chamado.getCategoria().getSetor();
        if (setorTecnico == null || !Objects.equals(setorTecnico.getId(), setorCategoria.getId())) {
            throw new RegraNegocioException("O técnico deve pertencer ao setor da categoria do chamado.");
        }

        chamado.setTecnico(tecnico);
        chamado.setStatus(Status.EM_ATENDIMENTO);
        return chamadoMapper.toResponse(chamadoRepository.save(chamado));
    }

    @Transactional
    public ChamadoResponse resolver(Long chamadoId, ResolverChamadoRequest request) {
        Chamado chamado = obterParaAtualizacao(chamadoId);
        if (chamado.getStatus() != Status.EM_ATENDIMENTO) {
            throw new RegraNegocioException("Somente chamados em atendimento podem ser resolvidos.");
        }
        if (chamado.getTecnico() == null || !Objects.equals(chamado.getTecnico().getId(), request.tecnicoId())) {
            throw new RegraNegocioException("Somente o t\u00e9cnico atribu\u00eddo pode resolver o chamado.");
        }
        if (request.solucao() == null || request.solucao().isBlank()) {
            throw new IllegalArgumentException("A solu\u00e7\u00e3o \u00e9 obrigat\u00f3ria.");
        }

        chamadoMapper.aplicarSolucao(request, chamado);
        chamado.setStatus(Status.RESOLVIDO);
        chamado.setDataFechamento(LocalDateTime.now());
        return chamadoMapper.toResponse(chamadoRepository.save(chamado));
    }

    @Transactional
    public ChamadoResponse cancelar(Long chamadoId, Long solicitanteId) {
        Chamado chamado = obterParaAtualizacao(chamadoId);
        if (!chamado.getSolicitante().getId().equals(solicitanteId)) {
            throw new AccessDeniedException("Este chamado pertence a outro solicitante.");
        }
        if (chamado.getStatus() != Status.ABERTO) {
            throw new RegraNegocioException("Somente chamados com status ABERTO podem ser cancelados.");
        }
        chamado.setStatus(Status.CANCELADO);
        return chamadoMapper.toResponse(chamadoRepository.save(chamado));
    }

    @Transactional
    public InteracaoResponse registrarInteracao(Long chamadoId, InteracaoRequest request, Long autorId) {
        Chamado chamado = obterParaAtualizacao(chamadoId);
        boolean autorEhSolicitante = Objects.equals(chamado.getSolicitante().getId(), autorId);
        boolean autorEhTecnicoAtribuido = chamado.getTecnico() != null
                && Objects.equals(chamado.getTecnico().getId(), autorId);
        if (!autorEhSolicitante && !autorEhTecnicoAtribuido) {
            throw new AccessDeniedException("Somente participantes podem interagir com o chamado.");
        }
        if (chamado.getStatus() == Status.RESOLVIDO || chamado.getStatus() == Status.CANCELADO) {
            throw new RegraNegocioException("Chamados resolvidos ou cancelados n\u00e3o aceitam novas intera\u00e7\u00f5es.");
        }

        Usuario autor = usuarioRepository.findById(autorId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Usu\u00e1rio n\u00e3o encontrado: " + autorId));

        Interacao interacao = interacaoMapper.toEntity(request);
        interacao.setDataHora(LocalDateTime.now());
        interacao.setChamado(chamado);
        interacao.setAutor(autor);
        return interacaoMapper.toResponse(interacaoRepository.save(interacao));
    }

    @Transactional(readOnly = true)
    public Page<ChamadoResponse> listar(ChamadoFiltro filtro, Pageable pageable, UsuarioAutenticado usuario) {
        Long solicitanteAutenticado = escopoSolicitante(usuario);
        if (filtro.solicitanteId() != null) {
            exigirMesmoSolicitante(solicitanteAutenticado, filtro.solicitanteId());
        }
        Long solicitanteId = solicitanteAutenticado == null ? filtro.solicitanteId() : solicitanteAutenticado;
        validarPeriodo(filtro.dataInicio(), filtro.dataFim());
        Page<Chamado> chamados = chamadoRepository.buscarComFiltros(
                filtro.status(),
                filtro.prioridade(),
                filtro.setorId(),
                filtro.categoriaId(),
                solicitanteId,
                filtro.tecnicoId(),
                filtro.dataInicio(),
                filtro.dataFim(),
                pageable);
        return chamados.map(chamadoMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public ChamadoDetalheResponse buscarPorId(Long id, UsuarioAutenticado usuario) {
        Chamado chamado = chamadoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Chamado não encontrado: " + id));
        exigirMesmoSolicitante(escopoSolicitante(usuario), chamado.getSolicitante().getId());

        List<Interacao> interacoes = chamado.getInteracoes().stream()
                .sorted(Comparator.comparing(Interacao::getDataHora).thenComparing(Interacao::getId))
                .toList();
        return chamadoMapper.toDetalheResponse(chamado, interacoes);
    }

    @Transactional(readOnly = true)
    public Page<ChamadoResponse> listarPorUsuario(Long usuarioId, Status status, Pageable pageable,
            UsuarioAutenticado autenticado) {
        exigirMesmoSolicitante(escopoSolicitante(autenticado), usuarioId);
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado: " + usuarioId));

        Page<Chamado> chamados;
        if (usuario.getTipo() == TipoUsuario.SOLICITANTE) {
            chamados = status == null
                    ? chamadoRepository.findBySolicitante_Id(usuarioId, pageable)
                    : chamadoRepository.findBySolicitante_IdAndStatus(usuarioId, status, pageable);
        } else {
            chamados = status == null
                    ? chamadoRepository.findByTecnico_Id(usuarioId, pageable)
                    : chamadoRepository.findByTecnico_IdAndStatus(usuarioId, status, pageable);
        }
        return chamados.map(chamadoMapper::toResponse);
    }

    private Chamado obterParaAtualizacao(Long id) {
        return chamadoRepository.buscarParaAtualizacao(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Chamado não encontrado: " + id));
    }

    private Long escopoSolicitante(UsuarioAutenticado usuario) {
        return switch (usuario.perfil()) {
            case ADMIN -> null;
            case SOLICITANTE -> usuario.id();
            case TECNICO -> throw new AccessDeniedException("Perfil sem acesso a esta consulta.");
        };
    }

    private void exigirMesmoSolicitante(Long solicitanteAutenticado, Long solicitanteDoRecurso) {
        if (solicitanteAutenticado != null && !solicitanteAutenticado.equals(solicitanteDoRecurso)) {
            throw new AccessDeniedException("Este chamado pertence a outro solicitante.");
        }
    }

    private void validarPeriodo(LocalDateTime dataInicio, LocalDateTime dataFim) {
        if (dataInicio != null && dataFim != null && dataInicio.isAfter(dataFim)) {
            throw new IllegalArgumentException("A dataInicio deve ser anterior ou igual à dataFim.");
        }
    }
}
