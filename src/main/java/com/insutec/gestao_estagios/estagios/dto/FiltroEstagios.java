package com.insutec.gestao_estagios.estagios.dto;

import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;

import java.time.LocalDate;
import com.insutec.gestao_estagios.shared.pesquisa.Pesquisa;

/**
 * Filtros da lista de estágios. Do semOrientador em diante só valem para a coordenação (e o ADMIN):
 * nos outros papéis são ignorados e o âmbito fica o do papel. tipo, semInterrompidos, de e ate são os
 * que o número "Estágios" do painel da coordenação abre (de e ate: dias de Luanda, os dois incluídos).
 */
public record FiltroEstagios(
        EstadoEstagio estado,
        boolean atrasado,
        boolean semOrientador,
        boolean interrupcaoPedida,
        String termo,
        Long cursoId,
        Long orientadorId,
        TipoEstagio tipo,
        boolean semInterrompidos,
        LocalDate de,
        LocalDate ate,
        /** Painel E4: os estágios de uma empresa (só para a gestão). */
        Long empresaId,
        /** Painel E4: só em preparação ou em curso. */
        boolean aDecorrer,
        /** Percurso: "fechada" (com a avaliação fechada) ou "pendente" (sem ela); outro valor = todos. */
        String avaliacao,
        /**
         * Percurso: só o estágio que conta no percurso dos estudantes — não interrompido, de estudantes com a conta ativa
         * e curso, criado no período ou (mesmo criado antes) ainda em preparação ou em curso.
         */
        boolean ultimo,
        /**
         * Listas com cartões: o ano letivo da instituição (null = todos os anos). No ano ativo também contam os estágios
         * ainda em preparação ou em curso criados antes; nos outros, só a data de criação. Com {@code de}/{@code ate}
         * explícitos o ano é ignorado (as datas mandam).
         */
        Long anoLetivoId) {

    public enum TipoEstagio { EMPRESA, INTERNO, EXTERNO }

    /** Os filtros de sempre, sem os do painel. */
    public FiltroEstagios(EstadoEstagio estado, boolean atrasado, boolean semOrientador, boolean interrupcaoPedida,
                          String termo, Long cursoId, Long orientadorId) {
        this(estado, atrasado, semOrientador, interrupcaoPedida, termo, cursoId, orientadorId, null, false, null, null);
    }

    /** Os filtros do painel antigo, sem empresa nem "a decorrer". */
    public FiltroEstagios(EstadoEstagio estado, boolean atrasado, boolean semOrientador, boolean interrupcaoPedida,
                          String termo, Long cursoId, Long orientadorId, TipoEstagio tipo, boolean semInterrompidos,
                          LocalDate de, LocalDate ate) {
        this(estado, atrasado, semOrientador, interrupcaoPedida, termo, cursoId, orientadorId, tipo, semInterrompidos,
                de, ate, null, false);
    }

    /** Os filtros do percurso, sem o ano letivo. */
    public FiltroEstagios(EstadoEstagio estado, boolean atrasado, boolean semOrientador, boolean interrupcaoPedida,
                          String termo, Long cursoId, Long orientadorId, TipoEstagio tipo, boolean semInterrompidos,
                          LocalDate de, LocalDate ate, Long empresaId, boolean aDecorrer, String avaliacao, boolean ultimo) {
        this(estado, atrasado, semOrientador, interrupcaoPedida, termo, cursoId, orientadorId, tipo, semInterrompidos,
                de, ate, empresaId, aDecorrer, avaliacao, ultimo, null);
    }

    /** O mesmo filtro com o estado (e a avaliação) de um cartão: as contagens correm a lista com cada um. */
    public FiltroEstagios comCartao(EstadoEstagio estadoDoCartao, String avaliacaoDoCartao) {
        return new FiltroEstagios(estadoDoCartao, atrasado, semOrientador, interrupcaoPedida, termo, cursoId, orientadorId,
                tipo, semInterrompidos, de, ate, empresaId, aDecorrer, avaliacaoDoCartao, ultimo, anoLetivoId);
    }

    /** Os filtros do painel E4, sem os do percurso. */
    public FiltroEstagios(EstadoEstagio estado, boolean atrasado, boolean semOrientador, boolean interrupcaoPedida,
                          String termo, Long cursoId, Long orientadorId, TipoEstagio tipo, boolean semInterrompidos,
                          LocalDate de, LocalDate ate, Long empresaId, boolean aDecorrer) {
        this(estado, atrasado, semOrientador, interrupcaoPedida, termo, cursoId, orientadorId, tipo, semInterrompidos,
                de, ate, empresaId, aDecorrer, null, false, null);
    }

    /** "fechada", "pendente" ou null (os outros valores não filtram). */
    public String avaliacaoValida() {
        return "fechada".equals(avaliacao) || "pendente".equals(avaliacao) ? avaliacao : null;
    }

    /** "  Ana " → "%ana%"; vazio → null. */
    public String termoPesquisa() {
        return Pesquisa.like(termo);
    }
}
