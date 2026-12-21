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

    /** "Estágio ativo" para a regra da Fase 2: qualquer um que não foi interrompido. */
    boolean existsByEstudante_IdAndEstadoNot(Long estudanteId, EstadoEstagio estado);

    java.util.List<Estagio> findByEstudante_IdOrderByConfirmadoEmDesc(Long estudanteId);

    boolean existsByEstudante_IdAndEstadoIn(Long estudanteId, java.util.Collection<EstadoEstagio> estados);

    Optional<Estagio> findFirstByEstudante_IdOrderByIdDesc(Long estudanteId);

    /** O estágio que nasceu desta candidatura (para o estudante saber se foi interrompido). */
    Optional<Estagio> findByCandidatura_Id(Long candidaturaId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Estagio e where e.id = :id")
    Optional<Estagio> findByIdParaAtualizar(@Param("id") Long id);

    @Query("select e.id from Estagio e where e.estado = :estado order by e.id")
    List<Long> idsPorEstado(@Param("estado") EstadoEstagio estado);

    /** Em preparação e a começar no dia indicado: a volta de cada minuto só olha para estes. */
    @Query("select e.id from Estagio e where e.estado = com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_PREPARACAO"
            + " and e.dataInicio = :dia order by e.id")
    List<Long> idsEmPreparacaoComInicioEm(@Param("dia") java.time.LocalDate dia);

    /**
     * Cada filtro null não filtra. atrasado = em preparação com a data de
     * início já passada (a regra completa, com pendências, fica no detalhe). tipo = EMPRESA, INTERNO ou
     * EXTERNO; [de, ate[ limita a data de criação (sem limite: Instant.EPOCH e um ano muito distante).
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
              and (:semOrientador = false or (e.orientador is null
                   and e.estado in (com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_PREPARACAO,
                                    com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_CURSO)))
              and (:interrupcaoPedida = false or exists (
                   select p from PedidoInterrupcao p where p.estagio = e
                     and p.estado = com.insutec.gestao_estagios.estagios.entity.EstadoPedido.ABERTO))
              and (:termo is null or lower(e.estudante.usuario.nomeCompleto) like :termo
                   or lower(e.estudante.numeroEstudante) like :termo)
              and (:cursoId is null or e.estudante.curso.id = :cursoId)
              and (:tipo is null
                   or (:tipo = 'EXTERNO' and e.externo = true)
                   or (:tipo = 'INTERNO' and e.externo = false and e.interno = true)
                   or (:tipo = 'EMPRESA' and e.externo = false and e.interno = false))
              and (:semInterrompidos = false
                   or e.estado <> com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.INTERROMPIDO)
              and (:aDecorrer = false
                   or e.estado in (com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_PREPARACAO,
                                   com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_CURSO))
              and e.criadoEm >= :de and e.criadoEm < :ate
              and (:avaliacao is null
                   or (:avaliacao = 'fechada' and exists (select a from Avaliacao a where a.estagio = e
                        and a.estado = com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao.FECHADA))
                   or (:avaliacao = 'pendente' and not exists (select a from Avaliacao a where a.estagio = e
                        and a.estado = com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao.FECHADA)))
              and (:ultimo = false
                   or (e.estudante.usuario.contaAtiva = true and e.estudante.curso is not null
                       and e.estado <> com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.INTERROMPIDO
                       and not exists (select s2 from Estagio s2 where s2.estudante = e.estudante
                            and s2.estado <> com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.INTERROMPIDO
                            and s2.criadoEm >= :de and s2.criadoEm < :ate
                            and (s2.criadoEm > e.criadoEm or (s2.criadoEm = e.criadoEm and s2.id > e.id)))))
            """)
    @EntityGraph(attributePaths = {"estudante.usuario", "estudante.curso", "empresa", "orientador.usuario", "supervisor.usuario"})
    Page<Estagio> pesquisar(@Param("estudanteId") Long estudanteId,
                            @Param("empresaId") Long empresaId,
                            @Param("supervisorId") Long supervisorId,
                            @Param("orientadorId") Long orientadorId,
                            @Param("instituicaoId") Long instituicaoId,
                            @Param("estado") EstadoEstagio estado,
                            @Param("atrasado") boolean atrasado,
                            @Param("hoje") LocalDate hoje,
                            @Param("semOrientador") boolean semOrientador,
                            @Param("interrupcaoPedida") boolean interrupcaoPedida,
                            @Param("termo") String termo,
                            @Param("cursoId") Long cursoId,
                            @Param("tipo") String tipo,
                            @Param("semInterrompidos") boolean semInterrompidos,
                            @Param("de") java.time.Instant de,
                            @Param("ate") java.time.Instant ate,
                            @Param("aDecorrer") boolean aDecorrer,
                            @Param("avaliacao") String avaliacao,
                            @Param("ultimo") boolean ultimo,
                            Pageable pageable);

    /** Os estágios em que é o orientador atual, com o estudante, o curso e a empresa na mesma consulta. */
    @EntityGraph(attributePaths = {"estudante.usuario", "estudante.curso", "empresa", "supervisor.usuario"})
    List<Estagio> findByOrientador_IdOrderByDataInicio(Long orientadorId);

    /** Os estágios em que é o supervisor atual, com o estudante, o curso e a empresa na mesma consulta. */
    @EntityGraph(attributePaths = {"estudante.usuario", "estudante.curso", "empresa", "supervisor.usuario"})
    List<Estagio> findBySupervisor_IdOrderByDataInicio(Long supervisorId);

    /** Os estágios da empresa, sem os externos (esses não têm supervisor nem preparação pela empresa). */
    @EntityGraph(attributePaths = {"estudante.usuario", "estudante.curso", "empresa", "supervisor.usuario"})
    List<Estagio> findByEmpresa_IdAndExternoFalseOrderByDataInicio(Long empresaId);


    /** Quantos estágios em preparação ou em curso acompanha cada orientador: [orientadorId, total]. */
    @Query("""
            select e.orientador.id, count(e) from Estagio e
            where e.orientador.id in :ids
              and e.estado in (com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_PREPARACAO,
                               com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_CURSO)
            group by e.orientador.id
            """)
    List<Object[]> contarAtivosPorOrientador(@Param("ids") java.util.Collection<Long> ids);
}
