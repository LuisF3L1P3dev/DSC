package br.edu.ifrn.api_chamados_ifrn.config;

import br.edu.ifrn.api_chamados_ifrn.model.TipoUsuario;
import br.edu.ifrn.api_chamados_ifrn.model.Usuario;
import br.edu.ifrn.api_chamados_ifrn.repository.UsuarioRepository;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminInicializador implements ApplicationRunner {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;
    private final String email;
    private final String senha;

    public AdminInicializador(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder,
            Validator validator, @Value("${ADMIN_EMAIL:}") String email, @Value("${ADMIN_PASSWORD:}") String senha) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
        this.email = email.strip().toLowerCase(Locale.ROOT);
        this.senha = senha;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isEmpty() && senha.isEmpty()) {
            return;
        }
        if (!validator.validate(new Credenciais(email, senha)).isEmpty()) {
            throw new IllegalArgumentException("Configure ADMIN_EMAIL com um e-mail válido e ADMIN_PASSWORD com uma senha.");
        }
        if (senha.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("ADMIN_PASSWORD deve ter no máximo 72 bytes em UTF-8.");
        }

        var existente = usuarioRepository.findByEmailIgnoreCase(email);
        if (existente.isEmpty()) {
            usuarioRepository.inserirAdminInicial(email, passwordEncoder.encode(senha));
            existente = usuarioRepository.findByEmailIgnoreCase(email);
        }

        Usuario admin = existente.orElseThrow(() -> new IllegalStateException("Não foi possível criar o administrador inicial."));
        if (admin.getTipo() != TipoUsuario.ADMIN || !admin.isEnabled()) {
            throw new IllegalStateException("ADMIN_EMAIL já está em uso por uma conta sem acesso administrativo ativo.");
        }
    }

    private record Credenciais(@NotBlank @Email @Size(max = 255) String email, @NotBlank String senha) {
    }
}
