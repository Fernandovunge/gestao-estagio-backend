package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** De hora a hora: avisa o estudante quando a oferta expira nas próximas 24 h (uma vez por oferta). */
@Component
public class LembreteOfertasJob {

    static final Duration ANTECEDENCIA = Duration.ofHours(24);
    private static final DateTimeFormatter DATA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("Africa/Luanda"));

    private final CandidaturaRepository candidaturas;
    private final NotificacaoRepository repositorio;
    private final NotificacaoService notificacoes;
    private final Clock relogio;

    public LembreteOfertasJob(CandidaturaRepository candidaturas, NotificacaoRepository repositorio,
                              NotificacaoService notificacoes, Clock relogio) {
        this.candidaturas = candidaturas;
        this.repositorio = repositorio;
        this.notificacoes = notificacoes;
        this.relogio = relogio;
    }

    @Scheduled(cron = "${app.candidaturas.expiracao-cron}", zone = "Africa/Luanda")
    @Transactional
    public void lembrar() {
        Instant agora = Instant.now(relogio);
        for (Candidatura c : candidaturas.ofertasAExpirar(agora, agora.plus(ANTECEDENCIA))) {
            Long estudante = c.getEstudante().getUsuario().getId();
            String ref = "candidatura:" + c.getId();
            if (repositorio.existsByDestinatario_IdAndTipoAndReferencia(estudante, TipoNotificacao.OFERTA_A_EXPIRAR,
                    ref)) {
                continue;
            }
            notificacoes.notificar(List.of(Aviso.de(estudante, TipoNotificacao.OFERTA_A_EXPIRAR,
                    "A oferta expira em breve", "A oferta para «" + c.getVaga().getTitulo() + "» expira a "
                            + DATA_HORA.format(c.getPrazoResposta()) + ".", "/estudante/candidaturas", ref)), null);
        }
    }
}
