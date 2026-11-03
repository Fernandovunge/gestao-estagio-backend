package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.RelatorioEstagio;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.estagios.repository.DiaEspecialRepository;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.repository.TarefaRepository;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioExterno;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioPronto;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcompanhamentoServiceTest {

    @Mock private EstagioRepository estagios;
    @Mock private RegistoDiarioRepository registos;
    @Mock private DiaEspecialRepository dias;
    @Mock private TarefaRepository tarefas;
    @Mock private AvaliacaoRepository avaliacoes;
    @Mock private RelatorioEstagioRepository relatorios;
    @Mock private UsuarioAtual usuarioAtual;

    private AcompanhamentoService servico;
    private final Authentication orientador = autenticacao(30, "ORIENTADOR");
    private final List<RegistoDiario> lista = new ArrayList<>();
    // hoje = quarta 3 fev. 2027 (Luanda)
    private static final LocalDate INICIO = LocalDate.of(2027, 1, 4);

    @BeforeEach
    void preparar() {
        servico = new AcompanhamentoService(estagios, registos, dias, tarefas, avaliacoes, relatorios, usuarioAtual,
                new EstagiosProperties(), relogio("2027-02-03T10:00:00Z"));
        lenient().when(usuarioAtual.id(orientador)).thenReturn(30L);
        lenient().when(registos.findByEstagio_IdIn(anyCollection())).thenReturn(lista);
        lenient().when(dias.findByEstagio_IdIn(anyCollection())).thenReturn(List.of());
        lenient().when(tarefas.findByEstagio_IdIn(anyCollection())).thenReturn(List.of());
        lenient().when(avaliacoes.findByEstagio_IdIn(anyCollection())).thenReturn(List.of());
        lenient().when(relatorios.findByAvaliacao_IdInAndTipo(anyCollection(), any())).thenReturn(List.of());
    }

    private void comEstagios(Estagio... e) {
        when(estagios.findByOrientador_IdOrderByDataInicio(30L)).thenReturn(List.of(e));
    }

    /** Validados de 4 a 22 jan. em dias de trabalho, horas por dia. */
    private void validados(Estagio e, LocalDate de, LocalDate ate, String horas) {
        for (LocalDate d = de; !d.isAfter(ate); d = d.plusDays(1)) {
            if (d.getDayOfWeek().getValue() <= 5) lista.add(registo(e, d, EstadoRegisto.VALIDADO, horas));
        }
    }

    private static RegistoDiario registo(Estagio e, LocalDate data, EstadoRegisto estado, String horas) {
        RegistoDiario r = new RegistoDiario();
        r.setEstagio(e);
        r.setData(data);
        r.setEstado(estado);
        r.setHoras(new BigDecimal(horas));
        r.setNoPrazo(true);
        r.setSubmetidoEm(java.time.Instant.parse("2027-02-01T10:00:00Z"));
        return r;
    }

    private static Estagio externoEmCurso(long id) {
        Estagio e = estagioExterno(id);
        e.setEstado(EstadoEstagio.EM_CURSO);
        e.setDataInicio(INICIO);
        e.setInicioEfetivo(INICIO);
        e.setHorasSemanais(new BigDecimal("40"));
        return e;
    }

    @Test
    void itemDoExternoComRegistosSubmetidos() {
        Estagio e = externoEmCurso(1);
        comEstagios(e);
        lista.add(registo(e, LocalDate.of(2027, 2, 1), EstadoRegisto.SUBMETIDO, "8"));
        lista.add(registo(e, LocalDate.of(2027, 2, 2), EstadoRegisto.SUBMETIDO, "8"));

        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);

        assertThat(a.externo()).isTrue();
        assertThat(a.registosPorValidar()).isEqualTo(2);
        assertThat(a.horarioPorConfirmar()).isTrue();
        assertThat(a.estudante().id()).isEqualTo(10L);
    }

    @Test
    void normalNaoContaPorValidar() {
        Estagio e = estagioEmCurso(2, INICIO, LocalDate.of(2027, 4, 30));
        comEstagios(e);
        lista.add(registo(e, LocalDate.of(2027, 2, 2), EstadoRegisto.SUBMETIDO, "8"));
        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.registosPorValidar()).isZero();
        assertThat(a.horarioPorConfirmar()).isFalse();
    }

    @Test
    void emRiscoPorHoras() {
        Estagio e = estagioEmCurso(3, INICIO, LocalDate.of(2027, 4, 30));
        comEstagios(e);
        // 4 a 8 jan. validados a 8 h = 40 h; esperado até hoje ≈ 177 h
        validados(e, INICIO, LocalDate.of(2027, 1, 8), "8");
        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.horasValidadas()).isEqualByComparingTo("40");
        assertThat(a.horasEsperadas()).isGreaterThan(new BigDecimal("150"));
        assertThat(a.emRisco()).isTrue();
        assertThat(a.motivoRisco()).isEqualTo("HORAS");
    }

    @Test
    void emRiscoPorAssiduidade() {
        Estagio e = estagioEmCurso(4, INICIO, LocalDate.of(2027, 4, 30));
        comEstagios(e);
        // Validados a 12 h em quase todos os dias (horas acima do esperado), mas com 5 dias em falta.
        validados(e, LocalDate.of(2027, 1, 11), LocalDate.of(2027, 2, 2), "12");
        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.assiduidade()).isLessThan(85.0);
        assertThat(a.emRisco()).isTrue();
        assertThat(a.motivoRisco()).isEqualTo("ASSIDUIDADE");
    }

    @Test
    void emPreparacaoNuncaEmRisco() {
        Estagio e = estagioPronto(5, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 5, 28));
        comEstagios(e);
        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.estado()).isEqualTo(EstadoEstagio.EM_PREPARACAO);
        assertThat(a.emRisco()).isFalse();
        assertThat(a.motivoRisco()).isNull();
        assertThat(a.horasPrevistas()).isGreaterThan(BigDecimal.ZERO);
    }

    @Test
    void semHorasSemanaisNaoFalha() {
        Estagio e = estagioPronto(6, null, null);
        e.setHorasSemanais(null);
        comEstagios(e);
        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.horasPrevistas()).isEqualByComparingTo("0");
        assertThat(a.horasEsperadas()).isEqualByComparingTo("0");
    }

    @Test
    void relatorioEntregueComAvaliacaoAberta() {
        Estagio e = estagioEmCurso(7, INICIO, LocalDate.of(2027, 1, 29));
        e.setEstado(EstadoEstagio.CONCLUIDO);
        comEstagios(e);
        Avaliacao av = new Avaliacao();
        av.setId(70L);
        av.setEstagio(e);
        av.setEstado(EstadoAvaliacao.EM_CURSO);
        when(avaliacoes.findByEstagio_IdIn(anyCollection())).thenReturn(List.of(av));
        RelatorioEstagio r = new RelatorioEstagio();
        r.setAvaliacao(av);
        r.setTipo(TipoRelatorio.FINAL);
        when(relatorios.findByAvaliacao_IdInAndTipo(anyCollection(), any())).thenReturn(List.of(r));

        AcompanhamentoResponse a = servico.listar(false, orientador).get(0);
        assertThat(a.relatorioEntregue()).isTrue();
        assertThat(a.avaliacaoEstado()).isEqualTo(EstadoAvaliacao.EM_CURSO);
        assertThat(a.emRisco()).isFalse();
    }

    @Test
    void porOmissaoSemFechadasNemInterrompidasETodosTraz() {
        Estagio interrompido = estagioEmCurso(8, INICIO, LocalDate.of(2027, 4, 30));
        interrompido.setEstado(EstadoEstagio.INTERROMPIDO);
        Estagio fechado = estagioEmCurso(9, INICIO, LocalDate.of(2027, 1, 29));
        fechado.setEstado(EstadoEstagio.CONCLUIDO);
        Estagio ativo = estagioEmCurso(10, INICIO, LocalDate.of(2027, 4, 30));
        Avaliacao av = new Avaliacao();
        av.setId(90L);
        av.setEstagio(fechado);
        av.setEstado(EstadoAvaliacao.FECHADA);
        when(avaliacoes.findByEstagio_IdIn(anyCollection())).thenReturn(List.of(av));
        when(estagios.findByOrientador_IdOrderByDataInicio(30L)).thenReturn(List.of(interrompido, fechado, ativo));

        assertThat(servico.listar(false, orientador)).extracting(AcompanhamentoResponse::estagioId).containsExactly(10L);
        assertThat(servico.listar(true, orientador)).extracting(AcompanhamentoResponse::estagioId).containsExactly(8L, 9L, 10L);
    }

    @Test
    void umaConsultaPorTabela() {
        comEstagios(estagioEmCurso(11, INICIO, LocalDate.of(2027, 4, 30)), externoEmCurso(12), estagioEmCurso(13, INICIO, LocalDate.of(2027, 4, 30)));
        servico.listar(false, orientador);
        verify(registos, times(1)).findByEstagio_IdIn(anyCollection());
        verify(dias, times(1)).findByEstagio_IdIn(anyCollection());
        verify(tarefas, times(1)).findByEstagio_IdIn(anyCollection());
    }

    @Test
    void semEstagiosDevolveListaVazia() {
        when(estagios.findByOrientador_IdOrderByDataInicio(30L)).thenReturn(List.of());
        assertThat(servico.listar(false, orientador)).isEmpty();
    }
}
