package com.insutec.gestao_estagios.painel.service;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.entity.TipoEtapa;
import com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository;
import com.insutec.gestao_estagios.anoletivo.service.AnoLetivoService;
import com.insutec.gestao_estagios.anoletivo.service.AnoLetivoServiceFabrica;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.painel.dto.PainelCoordenacaoResponse;
import com.insutec.gestao_estagios.painel.repository.ConsultasPainel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.instituicao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PainelCoordenacaoServiceTest {

    @Mock private ConsultasPainel consultas;
    @Mock private AnoLetivoRepository anoRepositorio;
    @Mock private ContaService contaService;

    private final Instituicao insutec = instituicao(1, "INSUTEC");
    private final Authentication coordenacao = autenticacao(3, "INSTITUICAO");
    private PainelCoordenacaoService servico;

    @BeforeEach
    void preparar() {
        Clock relogio = Clock.fixed(Instant.parse("2026-10-30T09:00:00Z"), ZoneOffset.UTC);
        servico = new PainelCoordenacaoService(consultas, new AnoLetivoService(anoRepositorio, contaService, relogio), anoRepositorio, contaService);
        when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        lenient().when(consultas.cursosAtivos(1L)).thenReturn(List.of(
                new ConsultasPainel.Curso(1L, "Engenharia Informática"), new ConsultasPainel.Curso(2L, "Gestão")));
        lenient().when(consultas.empresas()).thenReturn(12L);
        lenient().when(consultas.empresasAprovadas()).thenReturn(9L);
        lenient().when(consultas.candidaturasPorEstado(eq(1L), any(), any())).thenReturn(Map.of(
                EstadoCandidatura.SUBMETIDA, 29L, EstadoCandidatura.EM_ENTREVISTA, 8L,
                EstadoCandidatura.APROVADA, 26L, EstadoCandidatura.CONFIRMADA, 21L, EstadoCandidatura.RECUSADA, 4L));
        lenient().when(consultas.documentosPorEstado(1L, EstadoDocumento.PENDENTE)).thenReturn(2L);
        lenient().when(consultas.estagiosSemOrientador(1L)).thenReturn(3L);
        lenient().when(consultas.pedidosInterrupcao(1L)).thenReturn(2L);
        lenient().when(consultas.estudantesAtivosPorCurso(1L)).thenReturn(Map.of(1L, 92L, 2L, 41L));
        lenient().when(consultas.aptosPorCurso(1L)).thenReturn(Map.of(1L, 70L));
        lenient().when(consultas.candidaturasPorCurso(eq(1L), any(), any())).thenReturn(Map.of(1L, 48L, 2L, 19L));
        lenient().when(consultas.estagiosPorCurso(eq(1L), any(), any())).thenReturn(Map.of(1L, new PainelCoordenacaoResponse.EstagiosPorTipo(9, 1, 2)));
    }

    @Test
    void semAnoLetivoDevolveAnoLetivoNullEContaTudo() {
        when(anoRepositorio.findByInstituicao_IdAndAtivoTrue(1L)).thenReturn(Optional.empty());

        PainelCoordenacaoResponse r = servico.resumo(coordenacao);

        assertThat(r.anoLetivo()).isNull();
        verify(consultas).candidaturasPorEstado(eq(1L), isNull(), isNull());
        assertThat(r.candidaturas()).isEqualTo(new PainelCoordenacaoResponse.Candidaturas(29, 8, 26, 21));
        assertThat(r.totais()).isEqualTo(new PainelCoordenacaoResponse.Totais(2, 12, 9));
    }

    @Test
    void comAnoLetivoTrazEtapaAtualEDiasELimitaAsDatas() {
        AnoLetivo ano = AnoLetivoServiceFabrica.ano2026(insutec);
        when(anoRepositorio.findByInstituicao_IdAndAtivoTrue(1L)).thenReturn(Optional.of(ano));

        PainelCoordenacaoResponse r = servico.resumo(coordenacao);

        assertThat(r.anoLetivo().etapaAtual()).isEqualTo(TipoEtapa.CANDIDATURAS);
        assertThat(r.anoLetivo().diasAteFimEtapa()).isEqualTo(31);
        // 15 set 2026 00h00 em Luanda = 14 set 23h00 UTC; fim exclusivo: 1 ago 2027 00h00 em Luanda
        verify(consultas).candidaturasPorEstado(1L, Instant.parse("2026-09-14T23:00:00Z"), Instant.parse("2027-07-31T23:00:00Z"));
    }

    @Test
    void pendentesSaoOsQuatroNumeros() {
        when(anoRepositorio.findByInstituicao_IdAndAtivoTrue(1L)).thenReturn(Optional.empty());

        PainelCoordenacaoResponse.Pendentes p = servico.resumo(coordenacao).pendentes();

        assertThat(p).isEqualTo(new PainelCoordenacaoResponse.Pendentes(2, 3, 2));
    }

    @Test
    void porCursoSoCursosAtivosComZeroOndeNaoHaDados() {
        when(anoRepositorio.findByInstituicao_IdAndAtivoTrue(1L)).thenReturn(Optional.empty());

        List<PainelCoordenacaoResponse.PorCurso> c = servico.resumo(coordenacao).porCurso();

        assertThat(c).containsExactly(
                new PainelCoordenacaoResponse.PorCurso(1L, "Engenharia Informática", 92, 70, 48, 12, new PainelCoordenacaoResponse.EstagiosPorTipo(9, 1, 2)),
                new PainelCoordenacaoResponse.PorCurso(2L, "Gestão", 41, 0, 19, 0, PainelCoordenacaoResponse.EstagiosPorTipo.NENHUM));
    }

    @Test
    void emCandidaturas_oPrazoMostraQuemAindaNaoTemEstagio() {
        when(anoRepositorio.findByInstituicao_IdAndAtivoTrue(1L)).thenReturn(Optional.of(AnoLetivoServiceFabrica.ano2026(insutec)));
        when(consultas.comEstagioPorCurso(eq(1L), any(), any())).thenReturn(Map.of(1L, 3L));
        when(consultas.semEstagioPorCurso(eq(1L), any(), any())).thenReturn(Map.of(1L, 5L, 2L, 2L));

        PainelCoordenacaoResponse r = servico.resumo(coordenacao);

        assertThat(r.prazo().etapa()).isEqualTo(TipoEtapa.CANDIDATURAS);
        assertThat(r.prazo().emCurso()).isTrue();
        assertThat(r.prazo().numero()).isEqualTo(7L);
        assertThat(r.resumo().taxa()).isEqualTo(30.0);
        assertThat(r.resumo().estudantes()).isEqualTo(10);
        assertThat(r.colocacaoPorCurso()).extracting(c -> c.taxa()).containsExactly(37.5, 0.0);
        assertThat(r.resumo().diferencaAnoAnterior()).isNull();
    }
}
