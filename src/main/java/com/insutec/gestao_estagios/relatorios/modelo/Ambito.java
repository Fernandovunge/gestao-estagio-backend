package com.insutec.gestao_estagios.relatorios.modelo;

import com.insutec.gestao_estagios.relatorios.documento.Formatos;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Sobre o que é um relatório da coordenação: a instituição, o ano letivo (com o início da etapa de Preparação, se houver)
 * e o curso ({@code cursoId} nulo = todos), mais quem o pediu e quando. {@code mes}: o mês escolhido nos relatórios
 * mensais (G, E, O); nulo nos do ano letivo inteiro.
 */
public record Ambito(long instituicaoId, long anoLetivoId, String anoDesignacao, LocalDate inicio, LocalDate fim,
                     LocalDate inicioPreparacao, Long cursoId, String cursoNome, String pedidoPor, Instant emitidoEm,
                     YearMonth mes) {

    /** Um âmbito do ano letivo inteiro (sem mês). */
    public Ambito(long instituicaoId, long anoLetivoId, String anoDesignacao, LocalDate inicio, LocalDate fim,
                  LocalDate inicioPreparacao, Long cursoId, String cursoNome, String pedidoPor, Instant emitidoEm) {
        this(instituicaoId, anoLetivoId, anoDesignacao, inicio, fim, inicioPreparacao, cursoId, cursoNome, pedidoPor, emitidoEm, null);
    }

    public Ambito comMes(YearMonth m) {
        return new Ambito(instituicaoId, anoLetivoId, anoDesignacao, inicio, fim, inicioPreparacao, cursoId, cursoNome, pedidoPor,
                emitidoEm, m);
    }

    public List<String[]> identificacao() {
        return List.of(
                new String[]{"Âmbito", "Ano letivo " + anoDesignacao + " — " + (cursoId == null ? "Todos os cursos" : cursoNome)},
                new String[]{"Período", mes == null ? Formatos.periodo(inicio, fim) : Formatos.periodo(periodoInicio(), periodoFim())},
                new String[]{"Pedido por", pedidoPor},
                new String[]{"Emitido em", Formatos.dataHora(emitidoEm)});
    }

    public String referencia(TipoRelatorioCoordenacao tipo) {
        return referencia(tipo.codigo());
    }

    /**
     * "RC-<código>-<ano>-<mês>": o mês do relatório nos mensais, senão o da emissão; também para a declaração de
     * orientação (C), que não é um {@link TipoRelatorioCoordenacao}.
     */
    public String referencia(String codigo) {
        YearMonth m = mes != null ? mes : YearMonth.from(Formatos.dia(emitidoEm));
        return String.format("RC-%s-%d-%02d", codigo, m.getYear(), m.getMonthValue());
    }

    /** O primeiro instante do ano letivo (00:00 de Luanda do primeiro dia). */
    public Timestamp de() {
        return Timestamp.from(Formatos.inicio(inicio));
    }

    /** O fim exclusivo do ano letivo (00:00 de Luanda do dia a seguir ao último). */
    public Timestamp ate() {
        return Timestamp.from(Formatos.inicio(fim.plusDays(1)));
    }

    /** O primeiro dia do período: o do mês, ou o início do ano letivo se este começa a meio do mês. */
    public LocalDate periodoInicio() {
        LocalDate d = mes.atDay(1);
        return d.isBefore(inicio) ? inicio : d;
    }

    /** O último dia do período: o do mês, cortado ao fim do ano letivo e ao dia da emissão. */
    public LocalDate periodoFim() {
        LocalDate d = mes.atEndOfMonth();
        if (d.isAfter(fim)) d = fim;
        LocalDate hoje = Formatos.dia(emitidoEm);
        return d.isAfter(hoje) ? hoje : d;
    }

    public Timestamp dePeriodo() {
        return Timestamp.from(Formatos.inicio(periodoInicio()));
    }

    /** Fim exclusivo do período. */
    public Timestamp atePeriodo() {
        return Timestamp.from(Formatos.inicio(periodoFim().plusDays(1)));
    }

    /** O mês anterior, cortado ao início do ano letivo; nulo se o mês escolhido é o primeiro do ano. */
    public Ambito mesAnterior() {
        YearMonth anterior = mes.minusMonths(1);
        return anterior.atEndOfMonth().isBefore(inicio) ? null : comMes(anterior);
    }

    public String rodape() {
        return "Documento emitido pelo Sistema de Gestão de Estágios do INSUTEC.";
    }
}
