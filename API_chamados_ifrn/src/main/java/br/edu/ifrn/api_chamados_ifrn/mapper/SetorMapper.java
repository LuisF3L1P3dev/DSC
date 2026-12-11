package br.edu.ifrn.api_chamados_ifrn.mapper;

import br.edu.ifrn.api_chamados_ifrn.dto.SetorRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.SetorResponse;
import br.edu.ifrn.api_chamados_ifrn.model.Setor;
import org.mapstruct.InheritConfiguration;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface SetorMapper {

    SetorResponse toResponse(Setor setor);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "categorias", ignore = true)
    @Mapping(target = "usuarios", ignore = true)
    Setor toEntity(SetorRequest request);

    @InheritConfiguration(name = "toEntity")
    void atualizar(SetorRequest request, @MappingTarget Setor setor);
}
