package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioExterno;
import static org.assertj.core.api.Assertions.assertThat;

class EstagioMapperTest {

    @Test
    void estagioExternoSemVagaMapeiaComVagaNula() {
        var e = estagioExterno(1);
        e.setAcompanhamento("MONDAY,WEDNESDAY 17:00-18:00");

        EstagioResponse r = EstagioMapper.paraResponse(e, List.of(), false, false, true);

        assertThat(r.vaga()).isNull();
        assertThat(r.externo()).isTrue();
        assertThat(r.acompanhamento()).isEqualTo("MONDAY,WEDNESDAY 17:00-18:00");
        assertThat(r.empresa().nome()).isEqualTo("Empresa 3");
    }
}
