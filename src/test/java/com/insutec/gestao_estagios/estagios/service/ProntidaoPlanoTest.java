package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagio;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioPronto;
import static org.assertj.core.api.Assertions.assertThat;

class ProntidaoPlanoTest {

    private static final LocalDate INICIO = LocalDate.of(2027, 2, 1);
    private static final LocalDate FIM = LocalDate.of(2027, 3, 31);

    private static Atividade atividade(LocalDate prazo, EstadoAtividade estado) {
        Atividade a = new Atividade();
        a.setPrazo(prazo);
        a.setEstado(estado);
        return a;
    }

    @Test
    void prontoComUmaAtividadeDentroDasDatas() {
        Estagio e = estagioPronto(1, INICIO, FIM);
        assertThat(ProntidaoPlano.pronto(e, List.of(atividade(INICIO, EstadoAtividade.POR_SUBMETER),
                atividade(FIM, EstadoAtividade.POR_SUBMETER)))).isTrue();
    }

    @Test
    void naoProntoSemAtividadesOuSoCanceladas() {
        Estagio e = estagioPronto(1, INICIO, FIM);
        assertThat(ProntidaoPlano.pronto(e, List.of())).isFalse();
        assertThat(ProntidaoPlano.pronto(e, List.of(atividade(INICIO, EstadoAtividade.CANCELADA)))).isFalse();
    }

    @Test
    void naoProntoComPrazoForaDasDatas() {
        Estagio e = estagioPronto(1, INICIO, FIM);
        assertThat(ProntidaoPlano.pronto(e, List.of(atividade(INICIO, EstadoAtividade.POR_SUBMETER),
                atividade(FIM.plusDays(1), EstadoAtividade.POR_SUBMETER)))).isFalse();
        assertThat(ProntidaoPlano.pronto(e, List.of(atividade(INICIO.minusDays(1), EstadoAtividade.POR_SUBMETER)))).isFalse();
    }

    @Test
    void canceladaForaDasDatasNaoConta() {
        Estagio e = estagioPronto(1, INICIO, FIM);
        assertThat(ProntidaoPlano.pronto(e, List.of(atividade(INICIO, EstadoAtividade.POR_SUBMETER),
                atividade(FIM.plusDays(9), EstadoAtividade.CANCELADA)))).isTrue();
    }

    @Test
    void naoProntoSemDatas() {
        assertThat(ProntidaoPlano.pronto(estagio(1), List.of(atividade(INICIO, EstadoAtividade.POR_SUBMETER)))).isFalse();
    }
}
