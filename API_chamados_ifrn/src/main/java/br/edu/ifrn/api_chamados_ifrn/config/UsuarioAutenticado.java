package br.edu.ifrn.api_chamados_ifrn.config;

import static br.edu.ifrn.api_chamados_ifrn.config.AutenticacaoConfig.CLAIM_PERFIL;
import static br.edu.ifrn.api_chamados_ifrn.config.AutenticacaoConfig.CLAIM_USUARIO_ID;

import br.edu.ifrn.api_chamados_ifrn.model.TipoUsuario;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

public record UsuarioAutenticado(Long id, TipoUsuario perfil) {

    public static UsuarioAutenticado doJwt(Jwt jwt) {
        if (jwt == null) {
            throw new AccessDeniedException("Identidade autenticada indisponível.");
        }
        return new UsuarioAutenticado(Long.valueOf(jwt.getClaimAsString(CLAIM_USUARIO_ID)),
                TipoUsuario.valueOf(jwt.getClaimAsString(CLAIM_PERFIL)));
    }
}
