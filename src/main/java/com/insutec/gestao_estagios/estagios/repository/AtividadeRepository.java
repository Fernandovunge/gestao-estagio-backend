package com.insutec.gestao_estagios.estagios.repository;

import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.AtividadeTarefa;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface AtividadeRepository extends JpaRepository<Atividade, Long> {

    List<Atividade> findByEstagio_IdOrderByPrazoAscOrdemAsc(Long estagioId);

    List<Atividade> findByEstagio_IdIn(Collection<Long> estagioIds);

    /** Tarefas feitas num intervalo [de, ate[, com a atividade carregada (diário, spec 2026-12-11). */
    @Query("""
            select t from AtividadeTarefa t join fetch t.atividade a
            where a.estagio.id = :estagioId and t.feita = true and t.feitaEm >= :de and t.feitaEm < :ate
            order by t.feitaEm""")
    List<AtividadeTarefa> tarefasFeitasEntre(@Param("estagioId") Long estagioId, @Param("de") Instant de,
                                             @Param("ate") Instant ate);

    /** Apaga na base (o histórico vai em cascata); só para atividades nunca submetidas, na preparação. */
    @Modifying(flushAutomatically = true)
    @Query("delete from Atividade a where a.id in :ids")
    void apagar(@Param("ids") Collection<Long> ids);

    /** Submetidas dos estágios em que o supervisor é o atual. */
    @EntityGraph(attributePaths = {"estagio.estudante.usuario", "submissoes"})
    @Query("""
            select a from Atividade a where a.estado = com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.SUBMETIDA
              and a.estagio.supervisor.id = :supervisorId""")
    List<Atividade> submetidasDoSupervisor(@Param("supervisorId") Long supervisorId);

    /** Submetidas dos estágios externos e internos do orientador (aí faz o papel do supervisor). */
    @EntityGraph(attributePaths = {"estagio.estudante.usuario", "submissoes"})
    @Query("""
            select a from Atividade a where a.estado = com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.SUBMETIDA
              and (a.estagio.externo = true or a.estagio.interno = true) and a.estagio.orientador.id = :orientadorId""")
    List<Atividade> submetidasDoOrientador(@Param("orientadorId") Long orientadorId);

    /** Ainda não entregues (pendentes, em execução, em correção) com o prazo já passado, de estágios em curso ou concluídos. */
    @Query("""
            select a from Atividade a where a.estado in (com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.POR_SUBMETER,
                                                         com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.EM_EXECUCAO,
                                                         com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.EM_CORRECAO)
              and a.prazo < :hoje and a.estagio.estado in (com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_CURSO,
                                                           com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.CONCLUIDO)""")
    List<Atividade> porSubmeterAtrasadas(@Param("hoje") LocalDate hoje);

    /** Ainda não entregues, sem lembrete, com o prazo entre hoje e o limite, de estágios em curso. */
    @Query("""
            select a from Atividade a where a.estado in (com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.POR_SUBMETER,
                                                         com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.EM_EXECUCAO,
                                                         com.insutec.gestao_estagios.estagios.entity.EstadoAtividade.EM_CORRECAO)
              and a.lembreteEnviado = false and a.prazo between :hoje and :limite
              and a.estagio.estado = com.insutec.gestao_estagios.estagios.entity.EstadoEstagio.EM_CURSO""")
    List<Atividade> paraLembrar(@Param("hoje") LocalDate hoje, @Param("limite") LocalDate limite);
}
