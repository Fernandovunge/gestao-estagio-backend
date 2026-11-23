package com.insutec.gestao_estagios.estagios.repository;

import java.util.Collection;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RegistoDiarioRepository extends JpaRepository<RegistoDiario, Long> {

    Optional<RegistoDiario> findByEstagio_IdAndData(Long estagioId, LocalDate data);

    List<RegistoDiario> findByEstagio_Id(Long estagioId);


    /** Fase 5B: soma das horas dos registos validados. */
    @Query("select coalesce(sum(r.horas), 0) from RegistoDiario r where r.estagio.id = :estagioId and r.estado = com.insutec.gestao_estagios.estagios.entity.EstadoRegisto.VALIDADO")
    java.math.BigDecimal horasValidadas(@Param("estagioId") Long estagioId);

    long countByEstagio_IdAndEstadoIn(Long estagioId, java.util.Collection<EstadoRegisto> estados);

    /** de/ate nunca null (quem chama usa 1900-01-01 / 2999-12-31); estado null não filtra. */
    @Query("""
            select r from RegistoDiario r
            where r.estagio.id = :estagioId
              and r.data >= :de and r.data <= :ate
              and (:estado is null or r.estado = :estado)
            """)
    Page<RegistoDiario> pesquisar(@Param("estagioId") Long estagioId,
                                  @Param("de") LocalDate de,
                                  @Param("ate") LocalDate ate,
                                  @Param("estado") EstadoRegisto estado,
                                  Pageable pageable);

    /** Os registos de vários estágios numa só consulta (acompanhamento do orientador). */
    List<RegistoDiario> findByEstagio_IdIn(Collection<Long> estagioIds);

    /** Fila "Por validar" do supervisor: os registos num estado, dos estágios em que é o supervisor atual. */
    @EntityGraph(attributePaths = {"estagio.estudante.usuario"})
    List<RegistoDiario> findByEstadoAndEstagio_Supervisor_IdOrderByDataAscIdAsc(EstadoRegisto estado, Long supervisorId);

    /** Fila "Por validar" do orientador: só os estágios externos e internos (nos outros decide o supervisor). */
    @EntityGraph(attributePaths = {"estagio.estudante.usuario"})
    @Query("""
            select r from RegistoDiario r
            where r.estado = :estado and (r.estagio.externo = true or r.estagio.interno = true)
              and r.estagio.orientador.id = :orientadorId
            order by r.data asc, r.id asc""")
    List<RegistoDiario> porValidarDoOrientador(@Param("estado") EstadoRegisto estado,
                                               @Param("orientadorId") Long orientadorId);

}
