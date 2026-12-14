package br.edu.ifrn.api_chamados_ifrn.mapper;

import br.edu.ifrn.api_chamados_ifrn.dto.RegistroRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.UsuarioRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.UsuarioResponse;
import br.edu.ifrn.api_chamados_ifrn.model.Usuario;
import org.mapstruct.InheritConfiguration;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface UsuarioMapper {

    @Mapping(target = "setorId", source = "setor.id")
    UsuarioResponse toResponse(Usuario usuario);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "setor", ignore = true)
    @Mapping(target = "senhaHash", ignore = true)
    @Mapping(target = "ativo", ignore = true)
    @Mapping(target = "authorities", ignore = true)
    @Mapping(target = "tipo", constant = "TECNICO")
    Usuario toEntity(UsuarioRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "setor", ignore = true)
    @Mapping(target = "senhaHash", ignore = true)
    @Mapping(target = "ativo", ignore = true)
    @Mapping(target = "authorities", ignore = true)
    @Mapping(target = "tipo", constant = "SOLICITANTE")
    Usuario toEntity(RegistroRequest request);

    @InheritConfiguration(name = "toEntity")
    @Mapping(target = "tipo", ignore = true)
    void atualizar(UsuarioRequest request, @MappingTarget Usuario usuario);
}
