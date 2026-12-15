package br.edu.ifrn.api_chamados_ifrn.config;

import static br.edu.ifrn.api_chamados_ifrn.config.AutenticacaoConfig.CLAIM_PERFIL;

import br.edu.ifrn.api_chamados_ifrn.dto.ErroResponse;
import br.edu.ifrn.api_chamados_ifrn.model.TipoUsuario;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.BearerTokenErrorCodes;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SegurancaConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper json) throws Exception {
        AuthenticationEntryPoint entrada = (request, response, exception) -> {
            boolean tokenInvalido = exception instanceof OAuth2AuthenticationException oauth
                    && BearerTokenErrorCodes.INVALID_TOKEN.equals(oauth.getError().getErrorCode());
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, tokenInvalido ? "Bearer error=\"invalid_token\"" : "Bearer");
            escreverErro(json, request, response, HttpStatus.UNAUTHORIZED, "Token Bearer ausente ou inválido.");
        };
        var autoridades = new JwtGrantedAuthoritiesConverter();
        autoridades.setAuthoritiesClaimName(CLAIM_PERFIL);
        autoridades.setAuthorityPrefix("ROLE_");
        var conversorJwt = new JwtAuthenticationConverter();
        conversorJwt.setJwtGrantedAuthoritiesConverter(autoridades);
        String[] cadastros = {"/setores/**", "/categorias/**"};
        String admin = TipoUsuario.ADMIN.name();
        String solicitante = TipoUsuario.SOLICITANTE.name();
        String tecnico = TipoUsuario.TECNICO.name();

        return http
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(sessao -> sessao.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(regras -> regras
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/registrar", "/auth/login").permitAll()
                        .requestMatchers(HttpMethod.POST, cadastros).hasRole(admin)
                        .requestMatchers(HttpMethod.PUT, cadastros).hasRole(admin)
                        .requestMatchers(HttpMethod.DELETE, cadastros).hasRole(admin)
                        .requestMatchers(HttpMethod.GET, "/usuarios/*/chamados").hasAnyRole(admin, solicitante, tecnico)
                        .requestMatchers(HttpMethod.HEAD, "/usuarios/*/chamados").hasAnyRole(admin, solicitante, tecnico)
                        .requestMatchers("/usuarios/**").hasRole(admin)
                        .requestMatchers(HttpMethod.GET, "/chamados/**").hasAnyRole(admin, solicitante, tecnico)
                        .requestMatchers(HttpMethod.HEAD, "/chamados/**").hasAnyRole(admin, solicitante, tecnico)
                        .requestMatchers(HttpMethod.POST, "/chamados").hasRole(solicitante)
                        .requestMatchers(HttpMethod.PATCH, "/chamados/*/assumir", "/chamados/*/resolver").hasRole(tecnico)
                        .requestMatchers(HttpMethod.PATCH, "/chamados/*/cancelar").hasRole(solicitante)
                        .requestMatchers(HttpMethod.POST, "/chamados/*/interacoes").hasAnyRole(solicitante, tecnico)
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
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        json.writeValue(response.getOutputStream(),
                new ErroResponse(Instant.now(), status.value(), mensagem, request.getRequestURI()));
    }
}
