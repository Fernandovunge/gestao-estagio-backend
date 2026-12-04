package com.insutec.gestao_estagios.relatorios.coordenacao;

import com.insutec.gestao_estagios.relatorios.base.Formatos;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Sobre o que é um relatório da coordenação: a instituição, o ano letivo (com o início da etapa de Preparação, se houver)
 * e o curso ({@code cursoId} nulo = todos), mais quem o pediu e quando.
 */
public record Ambito(long instituicaoId, long anoLetivoId, String anoDesignacao, LocalDate inicio, LocalDate fim,
                     LocalDate inicioPreparacao, Long cursoId, String cursoNome, String pedidoPor, Instant emitidoEm) {

    public List<String[]> identificacao() {
        return List.of(
                new String[]{"Âmbito", "Ano letivo " + anoDesignacao + " — " + (cursoId == null ? "Todos os cursos" : cursoNome)},
                new String[]{"Período", Formatos.periodo(inicio, fim)},
                new String[]{"Pedido por", pedidoPor},
                new String[]{"Emitido em", Formatos.dataHora(emitidoEm)});
    }

    public String referencia(TipoRelatorioCoordenacao tipo) {
        return referencia(tipo.codigo());
    }

    /** "RC-<código>-<ano>-<mês>"; também para a declaração de orientação (C), que não é um {@link TipoRelatorioCoordenacao}. */
    public String referencia(String codigo) {
        LocalDate dia = Formatos.dia(emitidoEm);
        return String.format("RC-%s-%d-%02d", codigo, dia.getYear(), dia.getMonthValue());
    }

    /** O primeiro instante do ano letivo (00:00 de Luanda do primeiro dia). */
    public Timestamp de() {
        return Timestamp.from(Formatos.inicio(inicio));
    }

    /** O fim exclusivo do ano letivo (00:00 de Luanda do dia a seguir ao último). */
    public Timestamp ate() {
        return Timestamp.from(Formatos.inicio(fim.plusDays(1)));
    }

    public String rodape() {
        return "Documento emitido pelo Sistema de Gestão de Estágios do INSUTEC.";
    }
}
