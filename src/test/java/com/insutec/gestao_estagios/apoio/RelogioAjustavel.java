package com.insutec.gestao_estagios.apoio;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Relógio de teste que se pode acertar a meio do teste. */
public final class RelogioAjustavel extends Clock {

    private Instant agora;

    public RelogioAjustavel(String instante) {
        this.agora = Instant.parse(instante);
    }

    public void acertar(String instante) {
        this.agora = Instant.parse(instante);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zona) {
        RelogioAjustavel outro = this;
        return new Clock() {
            @Override
            public ZoneId getZone() {
                return zona;
            }

            @Override
            public Clock withZone(ZoneId z) {
                return outro.withZone(z);
            }

            @Override
            public Instant instant() {
                return outro.instant();
            }
        };
    }

    @Override
    public Instant instant() {
        return agora;
    }
}
