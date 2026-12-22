package com.insutec.gestao_estagios.candidaturas.repository;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface CandidaturaRepository extends JpaRepository<Candidatura, Long> {

    boolean existsByVaga_IdAndEstudante_Id(Long vagaId, Long estudanteId);

    long countByEstudante_IdAndEstadoIn(Long estudanteId, Collection<EstadoCandidatura> estados);

    long countByVaga_IdAndEstadoIn(Long vagaId, Collection<EstadoCandidatura> estados);

    /** [vagaId, estado, total] para as vagas dadas (o funil de /vagas/minhas numa só consulta). */
    @Query("select c.vaga.id, c.estado, count(c) from Candidatura c where c.vaga.id in :ids group by c.vaga.id, c.estado")
    List<Object[]> contarPorVagaEEstado(@Param("ids") Collection<Long> ids);

    List<Candidatura> findByEstudante_IdOrderBySubmetidaEmDesc(Long estudanteId);

    List<Candidatura> findByEstudante_IdAndEstadoIn(Long estudanteId, Collection<EstadoCandidatura> estados);

    List<Candidatura> findByVaga_IdAndEstadoIn(Long vagaId, Collection<EstadoCandidatura> estados);

    /** Todas, em qualquer estado: a compatibilidade gravada acompanha sempre os dados atuais. */
    List<Candidatura> findByEstudante_Id(Long estudanteId);

    List<Candidatura> findByVaga_Id(Long vagaId);

    /** As que ainda não foram calculadas (elegivel por preencher), em qualquer estado. */
    List<Candidatura> findByElegivelIsNull();

    List<Candidatura> findByEstadoAndPrazoRespostaBefore(EstadoCandidatura estado, Instant limite);

    /** estado null = todos; mais recentes primeiro. */
    @Query("""
            select c from Candidatura c
            where c.estudante.id = :estudanteId
              and (:estado is null or c.estado = :estado)
            order by c.submetidaEm desc, c.id desc
            """)
    Page<Candidatura> doEstudante(@Param("estudanteId") Long estudanteId,
                                  @Param("estado") EstadoCandidatura estado,
                                  Pageable pageable);

    /** Candidaturas às vagas de uma empresa; vagaId/estado null = sem filtro. */
    @Query("""
            select c from Candidatura c
            where c.vaga.empresa.id = :empresaId
              and (:vagaId is null or c.vaga.id = :vagaId)
              and (:estado is null or c.estado = :estado)
            order by c.atualizadaEm desc, c.id desc
            """)
    Page<Candidatura> daEmpresa(@Param("empresaId") Long empresaId,
                                @Param("vagaId") Long vagaId,
                                @Param("estado") EstadoCandidatura estado,
                                Pageable pageable);

    /** Como daEmpresa, mas da maior compatibilidade para a menor; quem não cumpre os requisitos e sem valor no fim. */
    @Query("""
            select c from Candidatura c
            where c.vaga.empresa.id = :empresaId
              and (:vagaId is null or c.vaga.id = :vagaId)
              and (:estado is null or c.estado = :estado)
            order by c.elegivel desc nulls last, c.compatibilidade desc nulls last, c.submetidaEm asc, c.id asc
            """)
    Page<Candidatura> daEmpresaPorCompatibilidade(@Param("empresaId") Long empresaId,
                                                  @Param("vagaId") Long vagaId,
                                                  @Param("estado") EstadoCandidatura estado,
                                                  Pageable pageable);

    /**
     * Candidaturas dos estudantes de uma instituição, nos estados dados e submetidas em [de, ate[;
     * os outros filtros null = sem filtro.
     */
    @Query("""
            select c from Candidatura c
            where c.estudante.instituicao.id = :instituicaoId
              and c.estado in :estados
              and (:vagaId is null or c.vaga.id = :vagaId)
              and (:estudanteId is null or c.estudante.id = :estudanteId)
              and (:cursoId is null or c.estudante.curso.id = :cursoId)
              and c.submetidaEm >= :de and c.submetidaEm < :ate
              and (:termo is null or lower(c.estudante.usuario.nomeCompleto) like :termo escape '\\'
                   or lower(c.estudante.numeroEstudante) like :termo escape '\\' or lower(c.vaga.titulo) like :termo escape '\\')
              and (:empresaId is null or c.vaga.empresa.id = :empresaId)
            order by c.atualizadaEm desc, c.id desc
            """)
    Page<Candidatura> daInstituicao(@Param("instituicaoId") Long instituicaoId,
                                    @Param("estados") Collection<EstadoCandidatura> estados,
                                    @Param("vagaId") Long vagaId,
                                    @Param("estudanteId") Long estudanteId,
                                    @Param("cursoId") Long cursoId,
                                    @Param("de") Instant de,
                                    @Param("ate") Instant ate,
                                    @Param("termo") String termo,
                                    @Param("empresaId") Long empresaId,
                                    Pageable pageable);

    /** Grava só a compatibilidade e a elegibilidade (atualização em massa: não mexe na versão da candidatura). */
    @Modifying
    @Query("update Candidatura c set c.compatibilidade = :valor, c.elegivel = :elegivel where c.id = :id")
    int gravarResultado(@Param("id") Long id, @Param("valor") BigDecimal valor, @Param("elegivel") Boolean elegivel);

    /** Ofertas por responder cujo prazo termina entre agora e o limite (lembrete das 24 h). */
    @Query("""
            select c from Candidatura c join fetch c.estudante e join fetch e.usuario join fetch c.vaga
            where c.estado = com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura.APROVADA
              and c.prazoResposta > :agora and c.prazoResposta <= :limite
            """)
    List<Candidatura> ofertasAExpirar(@Param("agora") Instant agora, @Param("limite") Instant limite);
}
