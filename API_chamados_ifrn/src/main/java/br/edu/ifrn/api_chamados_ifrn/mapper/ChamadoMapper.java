package br.edu.ifrn.api_chamados_ifrn.mapper;

import br.edu.ifrn.api_chamados_ifrn.dto.ChamadoDetalheResponse;
import br.edu.ifrn.api_chamados_ifrn.dto.ChamadoRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.ChamadoResponse;
import br.edu.ifrn.api_chamados_ifrn.dto.ResolverChamadoRequest;
import br.edu.ifrn.api_chamados_ifrn.model.Chamado;
import br.edu.ifrn.api_chamados_ifrn.model.Interacao;
import java.util.List;
import org.mapstruct.BeanMapping;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR, uses = InteracaoMapper.class,
        injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface ChamadoMapper {

    @Mapping(target = "solicitanteId", source = "solicitante.id")
    @Mapping(target = "categoriaId", source = "categoria.id")
    @Mapping(target = "tecnicoId", source = "tecnico.id")
    ChamadoResponse toResponse(Chamado chamado);

    @Mapping(target = "chamado", source = "chamado")
    @Mapping(target = "interacoes", source = "interacoes")
    ChamadoDetalheResponse toDetalheResponse(Chamado chamado, List<Interacao> interacoes);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "dataAbertura", ignore = true)
    @Mapping(target = "dataFechamento", ignore = true)
    @Mapping(target = "solucao", ignore = true)
    @Mapping(target = "solicitante", ignore = true)
    @Mapping(target = "categoria", ignore = true)
    @Mapping(target = "tecnico", ignore = true)
    @Mapping(target = "interacoes", ignore = true)
    @Mapping(target = "prioridade", defaultValue = "MEDIA")
    Chamado toEntity(ChamadoRequest request);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "solucao", source = "solucao")
    void aplicarSolucao(ResolverChamadoRequest request, @MappingTarget Chamado chamado);
}
