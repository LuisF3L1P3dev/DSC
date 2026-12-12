package br.edu.ifrn.api_chamados_ifrn.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.edu.ifrn.api_chamados_ifrn.model.Usuario;
import br.edu.ifrn.api_chamados_ifrn.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class UsuarioDetailsServiceTest {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private UserDetailsService usuarioDetailsService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void autenticaPorEmailSemDiferenciarMaiusculasEConfereSenhaComBCrypt() {
        Usuario tecnico = usuarioRepository.findByEmailIgnoreCase("carlos@example.com").orElseThrow();
        String senha = "Senha-teste-2026";
        String hash = passwordEncoder.encode(senha);
        tecnico.setSenhaHash(hash);
        usuarioRepository.saveAndFlush(tecnico);

        var provider = new DaoAuthenticationProvider(usuarioDetailsService);
        provider.setPasswordEncoder(passwordEncoder);

        Authentication autenticacao = provider.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("CARLOS@EXAMPLE.COM", senha));

        assertThat(hash).startsWith("$2");
        assertThat(autenticacao.isAuthenticated()).isTrue();
        assertThat(autenticacao.getName()).isEqualTo("carlos@example.com");
        assertThat(autenticacao.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .contains("ROLE_TECNICO");
        assertThatThrownBy(() -> provider.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("carlos@example.com", "senha-incorreta")))
                .isInstanceOf(BadCredentialsException.class);

        tecnico.setAtivo(false);
        usuarioRepository.saveAndFlush(tecnico);

        assertThatThrownBy(() -> provider.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("carlos@example.com", senha)))
                .isInstanceOf(DisabledException.class);
    }

    @Test
    void contaSemCredencialNaoEstaHabilitadaParaAutenticacao() {
        var usuario = usuarioDetailsService.loadUserByUsername("ana@example.com");

        assertThat(usuario.getPassword()).isNull();
        assertThat(usuario.isEnabled()).isFalse();
        assertThatThrownBy(() -> usuarioDetailsService.loadUserByUsername("ausente@example.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
