package br.edu.ifrn.api_chamados_ifrn.service;

import static br.edu.ifrn.api_chamados_ifrn.config.AutenticacaoConfig.CLAIM_PERFIL;
import static br.edu.ifrn.api_chamados_ifrn.config.AutenticacaoConfig.CLAIM_USUARIO_ID;
import static br.edu.ifrn.api_chamados_ifrn.config.AutenticacaoConfig.EMISSOR_JWT;

import br.edu.ifrn.api_chamados_ifrn.dto.LoginRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.RegistroRequest;
import br.edu.ifrn.api_chamados_ifrn.dto.TokenResponse;
import br.edu.ifrn.api_chamados_ifrn.dto.UsuarioResponse;
import br.edu.ifrn.api_chamados_ifrn.model.Usuario;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class AutenticacaoService {

    private final UsuarioService usuarioService;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtEncoder jwtEncoder;
    private final long expiracaoSegundos;

    public AutenticacaoService(UsuarioService usuarioService, PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager, JwtEncoder jwtEncoder,
            @Value("${JWT_EXPIRATION_SECONDS:3600}") long expiracaoSegundos) {
        if (expiracaoSegundos <= 0) {
            throw new IllegalArgumentException("JWT_EXPIRATION_SECONDS deve ser positivo.");
        }
        this.usuarioService = usuarioService;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtEncoder = jwtEncoder;
        this.expiracaoSegundos = expiracaoSegundos;
    }

    public UsuarioResponse registrar(RegistroRequest request) {
        validarTamanhoSenha(request.senha());
        return usuarioService.registrarSolicitante(request, passwordEncoder.encode(request.senha()));
    }

    public TokenResponse login(LoginRequest request) {
        validarTamanhoSenha(request.senha());
        var autenticacao = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.email(), request.senha()));
        Usuario usuario = (Usuario) autenticacao.getPrincipal();
        Instant agora = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant expiraEm = agora.plusSeconds(expiracaoSegundos);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(EMISSOR_JWT)
                .subject(usuario.getEmail())
                .issuedAt(agora)
                .expiresAt(expiraEm)
                .claim(CLAIM_PERFIL, usuario.getTipo().name())
                .claim(CLAIM_USUARIO_ID, usuario.getId().toString())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new TokenResponse(token, "Bearer", expiraEm);
    }

    private void validarTamanhoSenha(String senha) {
        if (senha.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("A senha deve ter no máximo 72 bytes em UTF-8.");
        }
    }
}
