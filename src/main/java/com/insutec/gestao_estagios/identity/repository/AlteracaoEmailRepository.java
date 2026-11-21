package com.insutec.gestao_estagios.identity.repository;

import com.insutec.gestao_estagios.identity.entity.AlteracaoEmail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface AlteracaoEmailRepository extends JpaRepository<AlteracaoEmail, Long> {

    Optional<AlteracaoEmail> findByTokenHash(String tokenHash);

    /** O pedido ainda válido de uma conta (no máximo um: um pedido novo anula os anteriores). */
    @Query("""
            select a from AlteracaoEmail a
            where a.usuario.id = :usuarioId and a.confirmadoEm is null and a.anuladoEm is null and a.expiraEm > :agora
            order by a.criadoEm desc limit 1
            """)
    Optional<AlteracaoEmail> pendente(@Param("usuarioId") Long usuarioId, @Param("agora") Instant agora);

    /** Outra conta já pediu este email e o pedido ainda vale. */
    @Query("""
            select count(a) > 0 from AlteracaoEmail a
            where lower(a.emailNovo) = lower(:email) and a.usuario.id <> :usuarioId
              and a.confirmadoEm is null and a.anuladoEm is null and a.expiraEm > :agora
            """)
    boolean pedidoPorOutro(@Param("email") String email, @Param("usuarioId") Long usuarioId, @Param("agora") Instant agora);

    /** Os pedidos ainda por confirmar nem anulados de uma conta (para os anular). */
    java.util.List<AlteracaoEmail> findByUsuario_IdAndConfirmadoEmIsNullAndAnuladoEmIsNull(Long usuarioId);
}
