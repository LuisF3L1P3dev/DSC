package br.edu.ifrn.api_chamados_ifrn.service;

import br.edu.ifrn.api_chamados_ifrn.dto.SetorRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.SetorResponse;
import br.edu.ifrn.api_chamados_ifrn.exception.RecursoNaoEncontradoException;
import br.edu.ifrn.api_chamados_ifrn.exception.RegraNegocioException;
import br.edu.ifrn.api_chamados_ifrn.mapper.SetorMapper;
import br.edu.ifrn.api_chamados_ifrn.model.Setor;
import br.edu.ifrn.api_chamados_ifrn.repository.CategoriaRepository;
import br.edu.ifrn.api_chamados_ifrn.repository.ChamadoRepository;
import br.edu.ifrn.api_chamados_ifrn.repository.SetorRepository;
import br.edu.ifrn.api_chamados_ifrn.repository.UsuarioRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SetorService {

    private final SetorRepository setorRepository;
    private final CategoriaRepository categoriaRepository;
    private final ChamadoRepository chamadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final SetorMapper setorMapper;

    public SetorService(SetorRepository setorRepository, CategoriaRepository categoriaRepository,
            ChamadoRepository chamadoRepository, UsuarioRepository usuarioRepository, SetorMapper setorMapper) {
        this.setorRepository = setorRepository;
        this.categoriaRepository = categoriaRepository;
        this.chamadoRepository = chamadoRepository;
        this.usuarioRepository = usuarioRepository;
        this.setorMapper = setorMapper;
    }

    @Transactional
    public SetorResponse cadastrar(SetorRequest request) {
        validarDados(request.nome(), request.sigla());
        Setor setor = setorMapper.toEntity(request);
        return setorMapper.toResponse(setorRepository.save(setor));
    }

    @Transactional(readOnly = true)
    public SetorResponse buscarPorId(Long id) {
        return setorMapper.toResponse(obter(id));
    }

    @Transactional(readOnly = true)
    public Setor obter(Long id) {
        return setorRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Setor não encontrado: " + id));
    }

    @Transactional(readOnly = true)
    public Page<SetorResponse> listar(String nome, Pageable pageable) {
        if (nome == null || nome.isBlank()) {
            return setorRepository.findAll(pageable).map(setorMapper::toResponse);
        }
        return setorRepository.findByNomeContainingIgnoreCase(nome, pageable).map(setorMapper::toResponse);
    }

    @Transactional
    public SetorResponse atualizar(Long id, SetorRequest request) {
        validarDados(request.nome(), request.sigla());
        Setor setor = obter(id);
        setorMapper.atualizar(request, setor);
        return setorMapper.toResponse(setorRepository.save(setor));
    }

    @Transactional
    public void excluir(Long id) {
        Setor setor = obter(id);
        if (chamadoRepository.existsByCategoria_Setor_Id(id)) {
            throw new RegraNegocioException("Não é possível excluir um setor com chamados vinculados.");
        }
        if (categoriaRepository.existsBySetor_Id(id)) {
            throw new RegraNegocioException("Não é possível excluir um setor com categorias vinculadas.");
        }
        if (usuarioRepository.existsBySetor_Id(id)) {
            throw new RegraNegocioException("Não é possível excluir um setor com usuários vinculados.");
        }
        setorRepository.delete(setor);
    }

    private void validarDados(String nome, String sigla) {
        if (nome == null || nome.isBlank()) {
            throw new IllegalArgumentException("O nome do setor é obrigatório.");
        }
        if (sigla == null || sigla.isBlank()) {
            throw new IllegalArgumentException("A sigla do setor é obrigatória.");
        }
    }
}
