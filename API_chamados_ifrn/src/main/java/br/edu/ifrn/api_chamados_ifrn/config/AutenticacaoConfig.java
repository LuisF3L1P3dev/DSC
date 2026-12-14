package br.edu.ifrn.api_chamados_ifrn.config;

import br.edu.ifrn.api_chamados_ifrn.model.TipoUsuario;
import br.edu.ifrn.api_chamados_ifrn.repository.UsuarioRepository;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
public class AutenticacaoConfig {

    public static final String EMISSOR_JWT = "api-chamados-ifrn";
    public static final String CLAIM_PERFIL = "perfil";
    public static final String CLAIM_USUARIO_ID = "uid";

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder) {
        var provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    public SecretKey jwtSigningKey(@Value("${JWT_SECRET:}") String segredoBase64) {
        byte[] chave;
        if (segredoBase64.isEmpty()) {
            chave = new byte[32];
            new SecureRandom().nextBytes(chave);
        } else {
            chave = Base64.getDecoder().decode(segredoBase64);
            if (chave.length < 32) {
                throw new IllegalArgumentException("JWT_SECRET deve conter pelo menos 32 bytes em Base64.");
            }
        }
        return new SecretKeySpec(chave, "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
        return NimbusJwtEncoder.withSecretKey(jwtSigningKey).algorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey jwtSigningKey, UsuarioRepository usuarioRepository) {
        var decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey).macAlgorithm(MacAlgorithm.HS256).build();
        var validade = new JwtTimestampValidator(Duration.ZERO);
        validade.setAllowEmptyExpiryClaim(false);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                validade,
                new JwtIssuerValidator(EMISSOR_JWT),
                new JwtClaimValidator<>(JwtClaimNames.SUB,
                        valor -> valor instanceof String email && StringUtils.hasText(email)),
                new JwtClaimValidator<>(CLAIM_PERFIL,
                        valor -> Arrays.stream(TipoUsuario.values()).anyMatch(tipo -> tipo.name().equals(valor))),
                jwt -> validarConta(jwt, usuarioRepository)));
        return decoder;
    }

    private OAuth2TokenValidatorResult validarConta(Jwt jwt, UsuarioRepository usuarioRepository) {
        if (jwt.getClaims().get(JwtClaimNames.SUB) instanceof String email
                && jwt.getClaims().get(CLAIM_USUARIO_ID) instanceof String id
                && usuarioRepository.findByEmailIgnoreCase(email)
                        .filter(usuario -> usuario.getId().toString().equals(id) && usuario.isEnabled()
                                && usuario.getTipo().name().equals(jwt.getClaims().get(CLAIM_PERFIL)))
                        .isPresent()) {
            return OAuth2TokenValidatorResult.success();
        }
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
    }
}
