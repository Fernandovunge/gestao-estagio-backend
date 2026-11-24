package com.insutec.gestao_estagios.painel.historico;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Guarda os totais dos meses fechados do histórico do ADMIN: no dia 1 às 01:30 (antes das limpezas das 03:00)
 * e ao arrancar, preenchendo os meses em falta desde a primeira conta. Nunca reescreve um mês guardado.
 */
@Component
public class HistoricoMensalJob {

    private static final Logger log = LoggerFactory.getLogger(HistoricoMensalJob.class);

    private final CalculoMes calculo;
    private final HistoricoMesRepository repositorio;
    private final JdbcTemplate jdbc;
    private final Clock relogio;

    public HistoricoMensalJob(CalculoMes calculo, HistoricoMesRepository repositorio, JdbcTemplate jdbc, Clock relogio) {
        this.calculo = calculo;
        this.repositorio = repositorio;
        this.jdbc = jdbc;
        this.relogio = relogio;
    }

    @Scheduled(cron = "${app.historico.cron:0 30 1 1 * *}", zone = "Africa/Luanda")
    public void fecharMes() {
        executar();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void aoArrancar() {
        executar();
    }

    private void executar() {
        try {
            int gravados = gravarEmFalta();
            if (gravados > 0) {
                log.info("Histórico: {} meses guardados", gravados);
            }
        } catch (RuntimeException e) {
            log.warn("Histórico: não foi possível guardar os meses fechados", e);
        }
    }

    /** O mês (Luanda) da conta ou empresa mais antiga; vazio numa base sem nenhuma. */
    public Optional<YearMonth> primeiroMes() {
        Timestamp primeira = jdbc.queryForObject(
                "select least((select min(criado_em) from usuario), (select min(criado_em) from empresa))", Timestamp.class);
        return Optional.ofNullable(primeira).map(p -> YearMonth.from(p.toInstant().atZone(CalculoMes.LUANDA)));
    }

    /** Grava os meses fechados em falta, da conta ou empresa mais antiga ao mês anterior; devolve quantos gravou. */
    public int gravarEmFalta() {
        Optional<YearMonth> primeiro = primeiroMes();
        if (primeiro.isEmpty()) {
            return 0;
        }
        Instant agora = Instant.now(relogio);
        YearMonth ultimo = YearMonth.from(agora.atZone(CalculoMes.LUANDA)).minusMonths(1);
        int gravados = 0;
        for (YearMonth mes = primeiro.get(); !mes.isAfter(ultimo); mes = mes.plusMonths(1)) {
            if (repositorio.entre(mes, mes).isEmpty() && repositorio.gravar(calculo.calcular(mes, agora), agora)) {
                gravados++;
            }
        }
        return gravados;
    }
}
