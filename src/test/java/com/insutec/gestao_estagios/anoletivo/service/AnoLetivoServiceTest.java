package com.insutec.gestao_estagios.anoletivo.service;

import com.insutec.gestao_estagios.anoletivo.dto.AnoLetivoRequest;
import com.insutec.gestao_estagios.anoletivo.dto.AnoLetivoResponse;
import com.insutec.gestao_estagios.anoletivo.dto.EtapaRequest;
import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.entity.TipoEtapa;
import com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.instituicao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnoLetivoServiceTest {

    @Mock private AnoLetivoRepository repositorio;
    @Mock private ContaService contaService;

    private final Instituicao insutec = instituicao(1, "INSUTEC");
    private final Authentication coordenacao = autenticacao(3, "INSTITUICAO");

    /** 30 out 2026, 10h00 em Luanda. */
    private AnoLetivoService servico(String instanteUtc) {
        return new AnoLetivoService(repositorio, contaService, Clock.fixed(Instant.parse(instanteUtc), ZoneOffset.UTC));
    }

    private static LocalDate d(String s) {
        return LocalDate.parse(s);
    }

    static List<EtapaRequest> etapas() {
        return new ArrayList<>(List.of(
                new EtapaRequest(TipoEtapa.REGISTO_DOCUMENTACAO, d("2026-09-15"), d("2026-10-31")),
                new EtapaRequest(TipoEtapa.CANDIDATURAS, d("2026-10-01"), d("2026-11-30"))));
    }

    static AnoLetivoRequest pedido(List<EtapaRequest> etapas) {
        return new AnoLetivoRequest("2026/2027", d("2026-09-15"), d("2027-07-31"), etapas, null, null, null);
    }

    static AnoLetivoRequest comMeta(Integer meta, LocalDate data) {
        return new AnoLetivoRequest("2026/2027", d("2026-09-15"), d("2027-07-31"), etapas(), meta, data, null);
    }

    static AnoLetivoRequest comNotas(LocalDate notas) {
        return new AnoLetivoRequest("2026/2027", d("2026-09-15"), d("2027-07-31"), etapas(), null, null, notas);
    }

    @Test
    void metaSemData_usaOFimDasCandidaturas() {
        AnoLetivoResponse r = servico("2026-10-30T09:00:00Z").criar(comMeta(80, null), coordenacao);
        assertThat(r.metaColocacao()).isEqualTo(80);
        assertThat(r.metaDataEfetiva()).isEqualTo(d("2026-11-30"));
        // O que se guardou continua vazio: o formulário não fixa a data, e ela acompanha o fim das candidaturas.
        assertThat(r.metaColocacaoData()).isNull();
    }

    @Test
    void metaComData_mantemAData() {
        AnoLetivoResponse r = servico("2026-10-30T09:00:00Z").criar(comMeta(75, d("2027-01-31")), coordenacao);
        assertThat(r.metaColocacaoData()).isEqualTo(d("2027-01-31"));
        assertThat(r.metaDataEfetiva()).isEqualTo(d("2027-01-31"));
    }

    @Test
    void semMeta_dataNula() {
        AnoLetivoResponse r = servico("2026-10-30T09:00:00Z").criar(comMeta(null, null), coordenacao);
        assertThat(r.metaColocacao()).isNull();
        assertThat(r.metaColocacaoData()).isNull();
    }

    @Test
    void metaForaDe1a100_recusada() {
        for (int m : new int[] {0, 101}) {
            assertThatThrownBy(() -> servico("2026-10-30T09:00:00Z").criar(comMeta(m, null), coordenacao))
                    .isInstanceOf(RegraNegocioException.class).hasMessage("A meta de colocação tem de estar entre 1% e 100%.");
        }
    }

    @Test
    void soDuasEtapas_aceites() {
        AnoLetivoResponse r = servico("2026-10-30T09:00:00Z").criar(pedido(etapas()), coordenacao);
        assertThat(r.etapas()).extracting(AnoLetivoResponse.Etapa::tipo)
                .containsExactly(TipoEtapa.REGISTO_DOCUMENTACAO, TipoEtapa.CANDIDATURAS);
    }

    @Test
    void notasFechadasAte_guardada() {
        AnoLetivoResponse r = servico("2026-10-30T09:00:00Z").criar(comNotas(d("2027-07-20")), coordenacao);
        assertThat(r.notasFechadasAte()).isEqualTo(d("2027-07-20"));
    }

    @Test
    void notasFechadasAteForaDoAno_recusada() {
        assertThatThrownBy(() -> servico("2026-10-30T09:00:00Z").criar(comNotas(d("2027-08-01")), coordenacao))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("A data das notas fechadas tem de ficar dentro do ano letivo.");
    }

    @Test
    void dataDaMetaForaDoAno_recusada() {
        assertThatThrownBy(() -> servico("2026-10-30T09:00:00Z").criar(comMeta(80, d("2027-08-01")), coordenacao))
                .isInstanceOf(RegraNegocioException.class).hasMessage("A data da meta tem de ficar dentro do ano letivo.");
    }

    @BeforeEach
    void preparar() {
        lenient().when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        lenient().when(repositorio.save(any(AnoLetivo.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private AnoLetivo ano() {
        return AnoLetivoService.novo(insutec, pedido(etapas()));
    }

    @Test
    void etapaAtualComSobreposicaoEscolheAQueComecouDepois() {
        assertThat(AnoLetivoService.etapaAtual(ano(), d("2026-10-30"))).map(e -> e.getTipo()).contains(TipoEtapa.CANDIDATURAS);
        assertThat(AnoLetivoService.etapaAtual(ano(), d("2026-09-20"))).map(e -> e.getTipo()).contains(TipoEtapa.REGISTO_DOCUMENTACAO);
    }

    @Test
    void etapaAtualNoUltimoDia() {
        assertThat(AnoLetivoService.etapaAtual(ano(), d("2026-11-30"))).map(e -> e.getTipo()).contains(TipoEtapa.CANDIDATURAS);
        assertThat(AnoLetivoService.etapaAtual(ano(), d("2026-12-01"))).isEmpty();
    }

    @Test
    void semEtapaHojeDaVazio() {
        assertThat(AnoLetivoService.etapaAtual(ano(), d("2027-01-16"))).isEmpty();
    }

    @Test
    void respostaTrazEtapaAtualEDiasNaHoraDeLuanda() {
        // 30 nov às 23h30 em Luanda = 22h30 UTC: ainda é a etapa de candidaturas, termina hoje.
        AnoLetivo a = ano();
        when(repositorio.findByInstituicao_IdAndAtivoTrue(1L)).thenReturn(Optional.of(a));

        AnoLetivoResponse r = servico("2026-11-30T22:30:00Z").atual(coordenacao);

        assertThat(r.etapaAtual()).isEqualTo(TipoEtapa.CANDIDATURAS);
        assertThat(r.diasAteFimEtapa()).isZero();
        assertThat(servico("2026-10-30T09:00:00Z").atual(coordenacao).diasAteFimEtapa()).isEqualTo(31);
    }

    @Test
    void criarSemUmaEtapaDa422() {
        List<EtapaRequest> e = etapas();
        e.removeIf(x -> x.tipo() == TipoEtapa.CANDIDATURAS);
        assertThatThrownBy(() -> servico("2026-10-30T09:00:00Z").criar(pedido(e), coordenacao))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Falta a etapa \"Candidaturas\".");
    }

    @Test
    void etapaForaDoAnoDa422() {
        List<EtapaRequest> e = etapas();
        e.set(1, new EtapaRequest(TipoEtapa.CANDIDATURAS, d("2026-10-01"), d("2027-08-15")));
        assertThatThrownBy(() -> servico("2026-10-30T09:00:00Z").criar(pedido(e), coordenacao))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("As datas da etapa \"Candidaturas\" têm de estar dentro do ano letivo.");
    }

    @Test
    void etapaComInicioDepoisDoFimDa422() {
        List<EtapaRequest> e = etapas();
        e.set(1, new EtapaRequest(TipoEtapa.CANDIDATURAS, d("2026-11-30"), d("2026-10-01")));
        assertThatThrownBy(() -> servico("2026-10-30T09:00:00Z").criar(pedido(e), coordenacao))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("A etapa \"Candidaturas\" começa depois de terminar.");
    }

    @Test
    void designacaoRepetidaDa409() {
        when(repositorio.existsByInstituicao_IdAndDesignacao(1L, "2026/2027")).thenReturn(true);
        assertThatThrownBy(() -> servico("2026-10-30T09:00:00Z").criar(pedido(etapas()), coordenacao))
                .isInstanceOf(RecursoDuplicadoException.class).hasMessage("Já existe o ano letivo 2026/2027.");
    }

    @Test
    void primeiroAnoFicaAtivo() {
        when(repositorio.findByInstituicao_IdAndAtivoTrue(1L)).thenReturn(Optional.empty());
        assertThat(servico("2026-10-30T09:00:00Z").criar(pedido(etapas()), coordenacao).ativo()).isTrue();
    }

    @Test
    void ativarDesativaOAnterior() {
        AnoLetivo antigo = ano();
        antigo.setId(1L);
        antigo.setAtivo(true);
        AnoLetivo novo = ano();
        novo.setId(2L);
        novo.setAtivo(false);
        when(repositorio.findByIdAndInstituicao_Id(2L, 1L)).thenReturn(Optional.of(novo));
        when(repositorio.findByInstituicao_IdAndAtivoTrue(1L)).thenReturn(Optional.of(antigo));

        servico("2026-10-30T09:00:00Z").ativar(2L, coordenacao);

        assertThat(antigo.getAtivo()).isFalse();
        assertThat(novo.getAtivo()).isTrue();
    }
}
