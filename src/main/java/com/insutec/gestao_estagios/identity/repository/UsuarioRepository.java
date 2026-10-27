package com.insutec.gestao_estagios.identity.repository;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
@Repository
public interface UsuarioRepository extends JpaRepository<Usuario,Long> {

    Optional<Usuario> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByPapeis_Nome(String nome);
    boolean existsByEmailAndIdNot(String email, Long id);

}
