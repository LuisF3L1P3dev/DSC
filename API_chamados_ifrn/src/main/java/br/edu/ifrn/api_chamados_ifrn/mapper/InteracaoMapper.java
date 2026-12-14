package br.edu.ifrn.api_chamados_ifrn.mapper;

import br.edu.ifrn.api_chamados_ifrn.dto.InteracaoRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.InteracaoResponse;
import br.edu.ifrn.api_chamados_ifrn.model.Interacao;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface InteracaoMapper {

    @Mapping(target = "autorId", source = "autor.id")
    InteracaoResponse toResponse(Interacao interacao);

    List<InteracaoResponse> toResponseList(List<Interacao> interacoes);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "dataHora", ignore = true)
    @Mapping(target = "chamado", ignore = true)
    @Mapping(target = "autor", ignore = true)
    Interacao toEntity(InteracaoRequest request);
}
