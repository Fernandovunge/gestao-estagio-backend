package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.falhas.FalhasService;
import com.insutec.gestao_estagios.falhas.TipoFalha;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.entity.EstadoEmail;
import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Envia os emails dos avisos importantes. A fila está na base (email_estado), por isso sobrevive a um
 * reinício. Uma falha volta a ser tentada após 1 e 5 minutos; à terceira falha fica FALHOU.
 */
@Component
public class FilaEmailJob {

    private static final Logger log = LoggerFactory.getLogger(FilaEmailJob.class);

    static final int POR_RONDA = 20;
    static final List<Duration> ESPERAS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5));

    private final NotificacaoRepository repositorio;
    private final EnvioEmail envio;
    private final ModeloEmail modelo;
    private final FalhasService falhas;
    private final Clock relogio;
    private final List<EmailEspecial> especiais;

    public FilaEmailJob(NotificacaoRepository repositorio, EnvioEmail envio, ModeloEmail modelo, FalhasService falhas,
                        Clock relogio) {
        this(repositorio, envio, modelo, falhas, relogio, List.of());
    }

    @Autowired
    public FilaEmailJob(NotificacaoRepository repositorio, EnvioEmail envio, ModeloEmail modelo, FalhasService falhas,
                        Clock relogio, List<EmailEspecial> especiais) {
        this.especiais = List.copyOf(especiais);
        this.falhas = falhas;
        this.repositorio = repositorio;
        this.envio = envio;
        this.modelo = modelo;
        this.relogio = relogio;
    }

    @Scheduled(fixedDelayString = "${app.email.intervalo-ms:30000}",
            initialDelayString = "${app.email.atraso-inicial-ms:30000}")
    public void processar() {
        if (!envio.ligado()) {
            repositorio.descartarPendentes();
            return;
        }
        Instant agora = Instant.now(relogio);
        for (Notificacao n : repositorio.pendentesDeEmail(agora, PageRequest.of(0, POR_RONDA))) {
            boolean enviado;
            try {
                enviado = envio.enviar(montar(n));
            } catch (RuntimeException ex) {
                log.warn("Email do aviso {} não montado: {}", n.getId(), ex.getMessage());
                enviado = false;
            }
            registar(n, enviado, agora);
        }
    }

    private Email montar(Notificacao n) {
        for (EmailEspecial e : especiais) {
            if (e.trata(n.getTipo())) {
                return e.montar(n);
            }
        }
        return modelo.aviso(n);
    }

    /** Atualiza só os campos do email, para não desfazer uma leitura feita entretanto. */
    private void registar(Notificacao n, boolean enviado, Instant agora) {
        if (enviado) {
            repositorio.registarEmail(n.getId(), EstadoEmail.ENVIADO, n.getEmailTentativas(), null);
            return;
        }
        short tentativas = (short) (n.getEmailTentativas() + 1);
        if (tentativas > ESPERAS.size()) {
            repositorio.registarEmail(n.getId(), EstadoEmail.FALHOU, tentativas, null);
            // O aviso de uma falha que não segue não gera outra falha: seria um ciclo.
            if (n.getTipo() != TipoNotificacao.FALHA_SISTEMA) {
                String para = n.getDestinatario() == null ? "?" : n.getDestinatario().getEmail();
                falhas.registar(TipoFalha.EMAIL, "notificacao:" + n.getId(), "Email para " + para + ": " + n.getTitulo(),
                        "O email não foi entregue após " + tentativas + " tentativas.");
            }
        } else {
            repositorio.registarEmail(n.getId(), EstadoEmail.PENDENTE, tentativas,
                    agora.plus(ESPERAS.get(tentativas - 1)));
        }
    }
}
