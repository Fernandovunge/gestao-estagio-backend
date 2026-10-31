package com.insutec.gestao_estagios.estagios.entity;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AvisosConverterTest {

    private final AvisosConverter conversor = new AvisosConverter();

    @Test
    void idaEVoltaPorOrdemDoEnum() {
        String texto = conversor.convertToDatabaseColumn(EnumSet.of(Aviso.FORA_DO_LOCAL, Aviso.ATRASO));
        assertThat(texto).isEqualTo("ATRASO,FORA_DO_LOCAL");
        assertThat(conversor.convertToEntityAttribute(texto)).containsExactlyInAnyOrder(Aviso.ATRASO, Aviso.FORA_DO_LOCAL);
    }

    @Test
    void vazioENull() {
        assertThat(conversor.convertToDatabaseColumn(Set.of())).isNull();
        assertThat(conversor.convertToDatabaseColumn(null)).isNull();
        assertThat(conversor.convertToEntityAttribute(null)).isEmpty();
        assertThat(conversor.convertToEntityAttribute("")).isEmpty();
    }
}
