package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.DiaEspecialLoteRequest;
import com.insutec.gestao_estagios.estagios.dto.DiaEspecialRequest;
import com.insutec.gestao_estagios.estagios.dto.TarefaLoteRequest;
import com.insutec.gestao_estagios.estagios.dto.TarefaRequest;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.TipoDiaEspecial;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.LocalDate;
import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoteServiceTest {

    @Mock private TarefaService tarefas;
    @Mock private DiaEspecialService dias;
    @Mock private AcessoEstagio acesso;

    private LoteService servico;
    private final Authentication sup = autenticacao(20, "SUPERVISOR");
    private static final LocalDate DATA = LocalDate.of(2027, 2, 10);

    @BeforeEach
    void preparar() {
        servico = new LoteService(tarefas, dias, acesso);
        for (long id = 1; id <= 3; id++) {
            Estagio e = estagioEmCurso(id, LocalDate.of(2027, 1, 4), LocalDate.of(2027, 4, 30));
            e.getEstudante().getUsuario().setNomeCompleto(id == 2 ? "Bruno Costa" : "Estudante " + id);
            lenient().when(acesso.paraLeitura(id, sup)).thenReturn(e);
        }
    }

    @Test
    void tarefaParaTres() {
        var r = servico.tarefas(new TarefaLoteRequest(List.of(1L, 2L, 3L), "Relatório semanal", "Resumo.", DATA), sup);
        verify(tarefas, times(3)).criar(any(), eq(new TarefaRequest("Relatório semanal", "Resumo.", DATA)), eq(sup));
        assertThat(r).hasSize(3);
    }

    @Test
    void idsRepetidosContamUmaVez() {
        servico.tarefas(new TarefaLoteRequest(List.of(1L, 1L, 2L), "Relatório semanal", null, DATA), sup);
        verify(tarefas, times(2)).criar(any(), any(), eq(sup));
    }

    @Test
    void diaComUmForaDoPeriodoFalhaTudoComONome() {
        var pedido = new DiaEspecialRequest(DATA, TipoDiaEspecial.values()[0], null);
        lenient().when(dias.marcar(2L, pedido, sup)).thenThrow(new RegraNegocioException("A data está fora do período do estágio."));

        assertThatThrownBy(() -> servico.dias(new DiaEspecialLoteRequest(List.of(1L, 2L, 3L), DATA, pedido.tipo(), null), sup))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Bruno Costa: A data está fora do período do estágio.");
        // Tenta todos para dizer, de uma vez, em quais não dá.
        verify(dias, times(3)).marcar(any(), any(), eq(sup));
    }

    @Test
    void estagioForaDoAlcanceNaoMostraONome() {
        lenient().when(tarefas.criar(eq(3L), any(), eq(sup))).thenThrow(new RecursoNaoEncontradoException("Estágio não encontrado."));
        assertThatThrownBy(() -> servico.tarefas(new TarefaLoteRequest(List.of(1L, 3L), "Relatório semanal", null, DATA), sup))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Estágio 3: Estágio não encontrado.");
    }
}
