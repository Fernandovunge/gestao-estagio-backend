package com.insutec.gestao_estagios.identity.repository;

import com.insutec.gestao_estagios.identity.entity.RedefinicaoSenha;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

public interface RedefinicaoSenhaRepository extends JpaRepository<RedefinicaoSenha, Long> {

    Optional<RedefinicaoSenha> findByTokenHash(String tokenHash);

    /** Um pedido novo, ou uma troca de senha, invalida os links ainda por usar do mesmo utilizador. */
    @Transactional
    @Modifying
    @Query("""
            update RedefinicaoSenha r set r.anuladoEm = :agora
            where r.usuario.id = :usuarioId and r.usadoEm is null and r.anuladoEm is null
            """)
    int anularPendentes(@Param("usuarioId") Long usuarioId, @Param("agora") Instant agora);
}
