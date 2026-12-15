package com.insutec.gestao_estagios.seguranca.bloqueio;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Login recusado por demasiadas falhas seguidas no mesmo identificador (resposta 429). Diz até quando, para a
 * pessoa não continuar a tentar às cegas. Não revela se o identificador tem conta: os que não existem também
 * ficam suspensos ao fim das mesmas falhas.
 */
public class AcessoSuspenso extends RuntimeException {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Africa/Luanda"));

    private final long segundos;

    public AcessoSuspenso(Suspensao suspensao) {
        super("Demasiadas tentativas falhadas. Por segurança, só pode tentar de novo às "
                + HORA.format(suspensao.ate()) + ".");
        this.segundos = suspensao.segundos();
    }

    public long getSegundos() {
        return segundos;
    }
}
