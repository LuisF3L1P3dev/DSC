package br.edu.ifrn.api_chamados_ifrn.repository;

import br.edu.ifrn.api_chamados_ifrn.model.TipoUsuario;
import br.edu.ifrn.api_chamados_ifrn.model.Usuario;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    boolean existsBySetor_Id(Long setorId);

    Optional<Usuario> findByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT usuario FROM Usuario usuario WHERE usuario.id = :id")
    Optional<Usuario> buscarParaAtualizacao(@Param("id") Long id);

    @Modifying
    @Query(value = """
            INSERT INTO usuario (nome, email, matricula, tipo, senha_hash)
            VALUES ('Administrador', :email, 'ADMIN', 'ADMIN', :senhaHash)
            ON CONFLICT (email) DO NOTHING
            """, nativeQuery = true)
    void inserirAdminInicial(@Param("email") String email, @Param("senhaHash") String senhaHash);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    Page<Usuario> findByNomeContainingIgnoreCase(String nome, Pageable pageable);

    Page<Usuario> findByTipo(TipoUsuario tipo, Pageable pageable);

    Page<Usuario> findBySetor_Id(Long setorId, Pageable pageable);

    Page<Usuario> findByNomeContainingIgnoreCaseAndTipo(
            String nome, TipoUsuario tipo, Pageable pageable);

    Page<Usuario> findByNomeContainingIgnoreCaseAndSetor_Id(
            String nome, Long setorId, Pageable pageable);

    Page<Usuario> findByTipoAndSetor_Id(
            TipoUsuario tipo, Long setorId, Pageable pageable);

    Page<Usuario> findByNomeContainingIgnoreCaseAndTipoAndSetor_Id(
            String nome, TipoUsuario tipo, Long setorId, Pageable pageable);
}
