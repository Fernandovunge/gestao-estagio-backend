package com.insutec.gestao_estagios.notificacao.ouvintes;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Base dos ouvintes: correm depois do commit da operação, numa transação nova. Um erro aqui fica
 * no log e nunca chega ao pedido original (que já foi gravado).
 */
abstract class OuvinteAvisos {

    private static final Logger log = LoggerFactory.getLogger(OuvinteAvisos.class);
    private static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(LUANDA);
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final TransactionTemplate transacao;

    protected OuvinteAvisos(PlatformTransactionManager transacoes) {
        this.transacao = new TransactionTemplate(transacoes);
        this.transacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    protected void executar(Object evento, Runnable trabalho) {
        try {
            transacao.executeWithoutResult(estado -> trabalho.run());
        } catch (RuntimeException ex) {
            log.error("Avisos de {} não criados", evento, ex);
        }
    }

    protected static String dataHora(Instant instante) {
        return instante == null ? "data por confirmar" : DATA_HORA.format(instante);
    }

    protected static String data(LocalDate dia) {
        return dia == null ? "" : DATA.format(dia);
    }

    protected static String curto(String texto, int maximo) {
        if (texto == null) {
            return "";
        }
        String t = texto.trim();
        return t.length() <= maximo ? t : t.substring(0, maximo - 1) + "…";
    }
}
