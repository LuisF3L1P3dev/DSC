package br.edu.ifrn.api_chamados_ifrn.config;

import static br.edu.ifrn.api_chamados_ifrn.config.AutenticacaoConfig.CLAIM_PERFIL;

import br.edu.ifrn.api_chamados_ifrn.dto.ErroResponse;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
public class SegurancaConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper json) throws Exception {
        AuthenticationEntryPoint entrada = (request, response, exception) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            escreverErro(json, request, response, HttpStatus.UNAUTHORIZED, "Token Bearer ausente ou inválido.");
        };
        var autoridades = new JwtGrantedAuthoritiesConverter();
        autoridades.setAuthoritiesClaimName(CLAIM_PERFIL);
        autoridades.setAuthorityPrefix("ROLE_");
        var conversorJwt = new JwtAuthenticationConverter();
        conversorJwt.setJwtGrantedAuthoritiesConverter(autoridades);

        return http
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(sessao -> sessao.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(regras -> regras
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/registrar", "/auth/login").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(erros -> erros
                        .authenticationEntryPoint(entrada)
                        .accessDeniedHandler((request, response, exception) -> escreverErro(
                                json, request, response, HttpStatus.FORBIDDEN, "Acesso negado.")))
                .oauth2ResourceServer(recursos -> recursos
                        .authenticationEntryPoint(entrada)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(conversorJwt)))
                .build();
    }

    private void escreverErro(ObjectMapper json, HttpServletRequest request, HttpServletResponse response,
            HttpStatus status, String mensagem) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(),
                new ErroResponse(Instant.now(), status.value(), mensagem, request.getRequestURI()));
    }
}
