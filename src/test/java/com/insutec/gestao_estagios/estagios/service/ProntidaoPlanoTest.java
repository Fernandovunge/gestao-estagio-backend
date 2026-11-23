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
    private static final LocalDate HOJE = LocalDate.of(2027, 1, 20);

    private static Atividade atividade(LocalDate prazo, EstadoAtividade estado) {
        Atividade a = new Atividade();
        a.setPrazo(prazo);
        a.setEstado(estado);
        return a;
    }

    @Test
    void prontoComUmaAtividadeDentroDasDatas() {
        Estagio e = estagioPronto(1, INICIO, FIM);
        assertThat(ProntidaoPlano.pronto(e, HOJE, List.of(atividade(INICIO, EstadoAtividade.POR_SUBMETER),
                atividade(FIM, EstadoAtividade.POR_SUBMETER)))).isTrue();
    }

    @Test
    void prontidaoIgnoraPrazosCalculadosNoInterno() {
        Estagio e = estagioPronto(1, INICIO, FIM);
        e.setInterno(true);
        Atividade antes = atividade(HOJE.minusDays(3), EstadoAtividade.POR_SUBMETER);
        antes.setPrazoCalculado(true);
        Atividade depois = atividade(FIM.plusDays(5), EstadoAtividade.POR_SUBMETER);
        depois.setPrazoCalculado(true);
        assertThat(ProntidaoPlano.pronto(e, HOJE, List.of(antes, depois))).isTrue();
        // Um prazo posto à mão continua a ter de caber nas datas.
        depois.setPrazoCalculado(false);
        assertThat(ProntidaoPlano.pronto(e, HOJE, List.of(antes, depois))).isFalse();
    }

    @Test
    void naoProntoSemAtividadesOuSoCanceladas() {
        Estagio e = estagioPronto(1, INICIO, FIM);
        assertThat(ProntidaoPlano.pronto(e, HOJE, List.of())).isFalse();
        assertThat(ProntidaoPlano.pronto(e, HOJE, List.of(atividade(INICIO, EstadoAtividade.CANCELADA)))).isFalse();
    }

    @Test
    void naoProntoComPrazoForaDasDatas() {
        Estagio e = estagioPronto(1, INICIO, FIM);
        assertThat(ProntidaoPlano.pronto(e, HOJE, List.of(atividade(INICIO, EstadoAtividade.POR_SUBMETER),
                atividade(FIM.plusDays(1), EstadoAtividade.POR_SUBMETER)))).isFalse();
        assertThat(ProntidaoPlano.pronto(e, HOJE, List.of(atividade(INICIO.minusDays(1), EstadoAtividade.POR_SUBMETER)))).isFalse();
    }

    @Test
    void canceladaForaDasDatasNaoConta() {
        Estagio e = estagioPronto(1, INICIO, FIM);
        assertThat(ProntidaoPlano.pronto(e, HOJE, List.of(atividade(INICIO, EstadoAtividade.POR_SUBMETER),
                atividade(FIM.plusDays(9), EstadoAtividade.CANCELADA)))).isTrue();
    }

    @Test
    void naoProntoSemDatas() {
        assertThat(ProntidaoPlano.pronto(estagio(1), HOJE, List.of(atividade(INICIO, EstadoAtividade.POR_SUBMETER)))).isFalse();
    }

    @Test
    void naoProntoComPrazoPorSubmeterJaPassado() {
        // Estágio que arranca atrasado: uma atividade com prazo antes de hoje ficaria logo "não entregue".
        Estagio e = estagioPronto(1, INICIO, FIM);
        LocalDate depoisDoInicio = INICIO.plusDays(6);
        assertThat(ProntidaoPlano.pronto(e, depoisDoInicio, List.of(atividade(INICIO.plusDays(2), EstadoAtividade.POR_SUBMETER),
                atividade(FIM, EstadoAtividade.POR_SUBMETER)))).isFalse();
        assertThat(ProntidaoPlano.pronto(e, depoisDoInicio, List.of(atividade(depoisDoInicio, EstadoAtividade.POR_SUBMETER)))).isTrue();
    }
}
