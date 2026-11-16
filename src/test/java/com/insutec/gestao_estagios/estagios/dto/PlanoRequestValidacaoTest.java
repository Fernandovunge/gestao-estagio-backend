package com.insutec.gestao_estagios.estagios.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Os pedidos do plano e dos modelos dão 400 (e não 500) com itens nulos, e contam o título sem os espaços. */
class PlanoRequestValidacaoTest {

    private final Validator validador = Validation.buildDefaultValidatorFactory().getValidator();
    private static final LocalDate DIA = LocalDate.of(2027, 3, 1);

    @Test
    void itemNuloNoPlanoEhRecusado() {
        PlanoRequest r = new PlanoRequest(Arrays.asList((PlanoRequest.Item) null), null);
        assertThat(validador.validate(r)).isNotEmpty();
    }

    @Test
    void itemNuloNoModeloEhRecusado() {
        PlanoModeloRequest r = new PlanoModeloRequest("Web", null, Arrays.asList((PlanoModeloRequest.Item) null));
        assertThat(validador.validate(r)).isNotEmpty();
    }

    @Test
    void tituloComEspacosAVoltaContaSoOTexto() {
        assertThat(validador.validate(new PlanoRequest(List.of(new PlanoRequest.Item(null, "  ab  ", null, DIA)), null)))
                .extracting(v -> v.getMessage()).contains("O título deve ter entre 3 e 150 caracteres.");
        assertThat(validador.validate(new PlanoRequest(List.of(new PlanoRequest.Item(null, "  abc  ", null, DIA)), null))).isEmpty();
        assertThat(validador.validate(new PlanoModeloRequest("  ab ", null, List.of(new PlanoModeloRequest.Item(" xy ", null, 1)))))
                .extracting(v -> v.getMessage())
                .contains("O nome deve ter entre 3 e 120 caracteres.", "O título deve ter entre 3 e 150 caracteres.");
    }
}
