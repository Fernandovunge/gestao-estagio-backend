package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface EstagioRepository extends JpaRepository<Estagio, Long> {

    Optional<Estagio> findByCandidatura_Id(Long candidaturaId);

    /** "Estágio ativo" para a regra da Fase 2: qualquer um que não foi interrompido. */
    boolean existsByEstudante_IdAndEstadoNot(Long estudanteId, EstadoEstagio estado);

    Optional<Estagio> findFirstByEstudante_IdOrderByIdDesc(Long estudanteId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Estagio e where e.id = :id")
    Optional<Estagio> findByIdParaAtualizar(@Param("id") Long id);

    @Query("select e.id from Estagio e where e.estado = :estado order by e.id")
    List<Long> idsPorEstado(@Param("estado") EstadoEstagio estado);

    /**
     * Cada filtro null não filtra. atrasado = em preparação com a data de
     * início já passada (a regra completa, com pendências, fica no detalhe).
     */
    @Query("""
            select e from Estagio e
            where (:estudanteId is null or e.estudante.id = :estudanteId)
              and (:empresaId is null or e.empresa.id = :empresaId)
              and (:supervisorId is null or e.supervisor.id = :supervisorId)
              and (:orientadorId is null or e.orientador.id = :orientadorId)
              and (:instituicaoId is null or e.estudante.instituicao.id = :instituicaoId)
              and (:estado is null or e.estado = :estado)
              and (:atrasado = false or (e.estado = com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_PREPARACAO
                                         and e.dataInicio < :hoje))
            """)
    Page<Estagio> pesquisar(@Param("estudanteId") Long estudanteId,
                            @Param("empresaId") Long empresaId,
                            @Param("supervisorId") Long supervisorId,
                            @Param("orientadorId") Long orientadorId,
                            @Param("instituicaoId") Long instituicaoId,
                            @Param("estado") EstadoEstagio estado,
                            @Param("atrasado") boolean atrasado,
                            @Param("hoje") LocalDate hoje,
                            Pageable pageable);

    /** Os estágios em que é o orientador atual, com o estudante, o curso e a empresa na mesma consulta. */
    @EntityGraph(attributePaths = {"estudante.usuario", "estudante.curso", "empresa"})
    List<Estagio> findByOrientador_IdOrderByDataInicio(Long orientadorId);

    /** Os estágios em que é o supervisor atual, com o estudante, o curso e a empresa na mesma consulta. */
    @EntityGraph(attributePaths = {"estudante.usuario", "estudante.curso", "empresa"})
    List<Estagio> findBySupervisor_IdOrderByDataInicio(Long supervisorId);

}
