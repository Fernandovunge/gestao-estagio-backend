package com.insutec.gestao_estagios.notificacao.repository;

import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificacaoRepository extends JpaRepository<Notificacao, Long> {

    Page<Notificacao> findByDestinatario_IdOrderByCriadaEmDescIdDesc(Long destinatarioId, Pageable pageable);

    Page<Notificacao> findByDestinatario_IdAndLidaEmIsNullOrderByCriadaEmDescIdDesc(Long destinatarioId,
                                                                                    Pageable pageable);

    long countByDestinatario_IdAndLidaEmIsNull(Long destinatarioId);

    Optional<Notificacao> findByIdAndDestinatario_Id(Long id, Long destinatarioId);

    boolean existsByDestinatario_IdAndTipoAndReferencia(Long destinatarioId, TipoNotificacao tipo, String referencia);

    boolean existsByTipoAndReferenciaAndCriadaEmAfter(TipoNotificacao tipo, String referencia, Instant desde);

    @Modifying
    @Query("update Notificacao n set n.lidaEm = :agora where n.destinatario.id = :destinatarioId and n.lidaEm is null")
    int marcarTodasLidas(@Param("destinatarioId") Long destinatarioId, @Param("agora") Instant agora);

    /** Avisos com email por enviar cuja próxima tentativa já chegou, os mais antigos primeiro. */
    @Query("""
            select n from Notificacao n join fetch n.destinatario
            where n.emailEstado = com.insutec.gestao_estagios.notificacao.entity.EstadoEmail.PENDENTE
              and n.emailProximaTentativa <= :agora
            order by n.emailProximaTentativa, n.id
            """)
    List<Notificacao> pendentesDeEmail(@Param("agora") Instant agora, Pageable pageable);

    /** Só os campos do email: não toca em lida_em (o utilizador pode ler o aviso durante o envio). */
    @Transactional
    @Modifying
    @Query("""
            update Notificacao n
            set n.emailEstado = :estado, n.emailTentativas = :tentativas, n.emailProximaTentativa = :proxima
            where n.id = :id
            """)
    int registarEmail(@Param("id") Long id, @Param("estado") com.insutec.gestao_estagios.notificacao.entity.EstadoEmail estado,
                      @Param("tentativas") short tentativas, @Param("proxima") Instant proxima);

    @Transactional
    @Modifying
    @Query("""
            update Notificacao n
            set n.emailEstado = com.insutec.gestao_estagios.notificacao.entity.EstadoEmail.NAO_APLICAVEL,
                n.emailProximaTentativa = null
            where n.emailEstado = com.insutec.gestao_estagios.notificacao.entity.EstadoEmail.PENDENTE
            """)
    int descartarPendentes();

    /** Apaga os avisos deste tipo cujo email ainda está na fila e cuja referência começa por {@code prefixo}. */
    @Transactional
    @Modifying
    @Query("""
            delete from Notificacao n
            where n.tipo = :tipo and n.referencia like :prefixo
              and n.emailEstado = com.insutec.gestao_estagios.notificacao.entity.EstadoEmail.PENDENTE
            """)
    int apagarEmailsPorEnviar(@Param("tipo") com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao tipo,
                              @Param("prefixo") String prefixo);

    @Transactional
    @Modifying
    @Query("delete from Notificacao n where n.lidaEm is not null and n.lidaEm < :limite")
    int apagarLidasAntesDe(@Param("limite") Instant limite);
}
