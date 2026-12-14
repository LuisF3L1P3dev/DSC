package br.edu.ifrn.api_chamados_ifrn.mapper;

import br.edu.ifrn.api_chamados_ifrn.dto.CategoriaRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.CategoriaResponse;
import br.edu.ifrn.api_chamados_ifrn.model.Categoria;
import org.mapstruct.InheritConfiguration;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface CategoriaMapper {

    @Mapping(target = "setorId", source = "setor.id")
    CategoriaResponse toResponse(Categoria categoria);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "setor", ignore = true)
    Categoria toEntity(CategoriaRequest request);

    @InheritConfiguration(name = "toEntity")
    void atualizar(CategoriaRequest request, @MappingTarget Categoria categoria);
}
