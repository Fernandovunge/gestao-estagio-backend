package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.falhas.FalhasService;
import com.insutec.gestao_estagios.falhas.TipoFalha;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.EnvioEmail;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioEmpresaRepository.DestinatarioSemanal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

/**
 * Relatório semanal da empresa (spec 2026-12-04, secção 5): à segunda-feira, a partir das 07:00 de Luanda, põe na fila
 * de emails o relatório da semana anterior de cada empresa com processos a decorrer. Corre de hora a hora até às 23:00
 * para recuperar um servidor em baixo às 07:00; o índice único da V30 garante um só envio por empresa e semana.
 */
@Component
public class EnvioSemanalJob {

    private static final Logger log = LoggerFactory.getLogger(EnvioSemanalJob.class);

    private final RelatorioEmpresaService dados;
    private final NotificacaoRepository avisos;
    private final NotificacaoService notificacoes;
    private final EnvioEmail envio;
    private final FalhasService falhas;
    private final Clock relogio;

    public EnvioSemanalJob(RelatorioEmpresaService dados, NotificacaoRepository avisos,
                           NotificacaoService notificacoes, EnvioEmail envio, FalhasService falhas, Clock relogio) {
        this.dados = dados;
        this.avisos = avisos;
        this.notificacoes = notificacoes;
        this.envio = envio;
        this.falhas = falhas;
        this.relogio = relogio;
    }

    @Scheduled(cron = "${app.relatorios.semanal-cron:0 0 7-23 * * MON}", zone = "Africa/Luanda")
    public void enviar() {
        if (!envio.ligado()) {
            return;
        }
        LocalDate segunda = LocalDate.now(relogio.withZone(Formatos.LUANDA))
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);
        LocalDate domingo = segunda.plusDays(6);
        for (DestinatarioSemanal d : dados.empresasComProcessos(segunda, domingo)) {
            try {
                enviar(d, segunda, domingo);
            } catch (DataIntegrityViolationException ex) {
                log.debug("Relatório semanal da empresa {} já estava na fila.", d.empresaId());
            } catch (RuntimeException ex) {
                log.warn("Relatório semanal da empresa {} não posto na fila: {}", d.empresaId(), ex.getMessage());
                falhas.registar(TipoFalha.RELATORIO_SEMANAL, "empresa:" + d.empresaId(), "Relatório semanal de " + d.nome(),
                        ex.getMessage());
            }
        }
    }

    private void enviar(DestinatarioSemanal d, LocalDate segunda, LocalDate domingo) {
        String ref = EmailRelatorioSemanal.referencia(d.empresaId(), segunda);
        if (avisos.existsByDestinatario_IdAndTipoAndReferencia(d.responsavelId(), TipoNotificacao.RELATORIO_SEMANAL, ref)) {
            return;
        }
        notificacoes.notificar(List.of(Aviso.de(d.responsavelId(), TipoNotificacao.RELATORIO_SEMANAL, "Relatório semanal enviado",
                "O relatório de " + Formatos.periodo(segunda, domingo) + " foi enviado para " + d.email() + ".",
                "/empresa/relatorios", ref)), null);
    }
}
