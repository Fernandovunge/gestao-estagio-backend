package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.avaliacao.dto.AvaliacaoResponse;
import com.insutec.gestao_estagios.avaliacao.entity.*;
import com.insutec.gestao_estagios.avaliacao.repository.*;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.service.AcessoEstagio;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConsultaAvaliacaoServiceTest {

    @Mock private AcessoEstagio acessoEstagio;
    @Mock private AvaliacaoRepository avaliacaoRepository;
    @Mock private ClassificacaoCriterioRepository classificacaoRepository;
    @Mock private FichaEmpresaRepository fichaRepository;
    @Mock private RelatorioEstagioRepository relatorioRepository;
    @Mock private HistoricoAvaliacaoRepository historicoRepository;
    @Mock private RelatorioService relatorioService;
    @Mock private UsuarioAtual usuarioAtual;
    @Mock private ContaService contaService;

    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private final Authentication sup = autenticacao(20, "SUPERVISOR");
    private Estagio estagio;
    private Avaliacao avaliacao;

    @BeforeEach
    void preparar() {
        estagio = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2026, 12, 31));
        estagio.setEstado(EstadoEstagio.CONCLUIDO);
        avaliacao = new Avaliacao();
        avaliacao.setId(9L);
        avaliacao.setEstagio(estagio);
        avaliacao.setEstado(EstadoAvaliacao.EM_CURSO);
        avaliacao.setNotaFinal(new BigDecimal("14.3"));
        avaliacao.setResultado(ResultadoAvaliacao.APROVADO);
        avaliacao.setParecer("Parecer do orientador sobre o estágio.");
        ClassificacaoCriterio a = new ClassificacaoCriterio();
        a.setCriterio(CriterioRelatorio.A);
        a.setNota(new BigDecimal("14"));
        lenient().when(acessoEstagio.paraLeitura(any(), any())).thenReturn(estagio);
        lenient().when(acessoEstagio.ehEstudante(estagio, aluno)).thenReturn(true);
        lenient().when(avaliacaoRepository.findByEstagio_Id(1L)).thenReturn(Optional.of(avaliacao));
        lenient().when(classificacaoRepository.findByAvaliacao_IdOrderByCriterio(9L)).thenReturn(List.of(a));
        lenient().when(fichaRepository.findByAvaliacao_Id(9L)).thenReturn(Optional.empty());
        lenient().when(relatorioRepository.findByAvaliacao_IdAndTipo(any(), any())).thenReturn(Optional.empty());
        lenient().when(historicoRepository.findByAvaliacao_IdOrderByCriadoEmAscIdAsc(9L)).thenReturn(List.of());
    }

    private ConsultaAvaliacaoService servico() {
        return servico("2027-01-05T10:00:00Z");
    }

    private ConsultaAvaliacaoService servico(String agora) {
        return new ConsultaAvaliacaoService(new AcessoAvaliacao(acessoEstagio, avaliacaoRepository), acessoEstagio,
                avaliacaoRepository, classificacaoRepository, fichaRepository, relatorioRepository, historicoRepository,
                relatorioService, usuarioAtual, contaService, new AvaliacaoProperties(),
                relogio(agora));
    }

    @Test
    void estudanteNaoVeNotaAntesDoFecho() {
        AvaliacaoResponse r = servico().detalhe(1L, aluno);
        assertThat(r.notaFinal()).isNull();
        assertThat(r.criterios()).isNull();
        assertThat(r.parecer()).isNull();
        assertThat(r.prazoRelatorio()).isEqualTo(LocalDate.of(2027, 1, 15));
    }

    @Test
    void estudanteVeTudoDepoisDoFecho() {
        avaliacao.setEstado(EstadoAvaliacao.FECHADA);
        avaliacao.setFechadaEm(Instant.parse("2027-01-04T10:00:00Z"));
        AvaliacaoResponse r = servico().detalhe(1L, aluno);
        assertThat(r.notaFinal()).isEqualByComparingTo("14.3");
        assertThat(r.criterios()).hasSize(1);
        assertThat(r.parecer()).isNotNull();
    }

    @Test
    void supervisorNuncaVeNota() {
        avaliacao.setEstado(EstadoAvaliacao.FECHADA);
        AvaliacaoResponse r = servico().detalhe(1L, sup);
        assertThat(r.notaFinal()).isNull();
        assertThat(r.resultado()).isNull();
        assertThat(r.relatorioFinal()).isNull();
    }

    @Test
    void listaPendentesDoOrientador() {
        Authentication ori = autenticacao(30, "ORIENTADOR");
        when(usuarioAtual.id(ori)).thenReturn(30L);
        Avaliacao fechada = new Avaliacao();
        fechada.setId(10L);
        fechada.setEstagio(estagio);
        fechada.setEstado(EstadoAvaliacao.FECHADA);
        when(avaliacaoRepository.pesquisar(eq(30L), isNull(), isNull(), any()))
                .thenReturn(new PageImpl<>(List.of(avaliacao, fechada)));
        when(fichaRepository.findByAvaliacao_Id(10L)).thenReturn(Optional.empty());

        var pagina = servico().listar(ori, null, true, PageRequest.of(0, 20));

        // a aberta: prazo do relatório (2027-01-15) ainda não passou e falta ficha e relatório → não está pendente
        assertThat(pagina.getTotalElements()).isZero();

        var todas = servico().listar(ori, null, false, PageRequest.of(0, 20));
        assertThat(todas.getTotalElements()).isEqualTo(2);
    }

    private final Authentication orientador = autenticacao(30, "ORIENTADOR");

    /** Os 7 critérios a)–g) com a nota 14. */
    private void todosOsCriterios() {
        List<ClassificacaoCriterio> l = new java.util.ArrayList<>();
        for (CriterioRelatorio c : CriterioRelatorio.values()) {
            ClassificacaoCriterio x = new ClassificacaoCriterio();
            x.setCriterio(c);
            x.setNota(new BigDecimal("14"));
            l.add(x);
        }
        lenient().when(classificacaoRepository.findByAvaliacao_IdOrderByCriterio(9L)).thenReturn(l);
    }

    private void fichaSubmetida(String resultado) {
        com.insutec.gestao_estagios.avaliacao.entity.FichaEmpresa f = new com.insutec.gestao_estagios.avaliacao.entity.FichaEmpresa();
        f.setSubmetidaEm(Instant.parse("2027-01-03T10:00:00Z"));
        f.setResultado(new BigDecimal(resultado));
        when(fichaRepository.findByAvaliacao_Id(9L)).thenReturn(Optional.of(f));
    }

    @Test
    void notaPrevistaComTudo() {
        todosOsCriterios();
        fichaSubmetida("4.0");
        // (14 × 7 + 16) ÷ 8 = 14,25 → 14,3
        assertThat(servico().detalhe(1L, orientador).notaPrevista()).isEqualByComparingTo("14.3");
    }

    @Test
    void notaPrevistaNulaComCriterioEmFalta() {
        fichaSubmetida("4.0");
        assertThat(servico().detalhe(1L, orientador).notaPrevista()).isNull();
    }

    @Test
    void notaPrevistaSemFichaDepoisDoPrazo() {
        todosOsCriterios();
        assertThat(servico().detalhe(1L, orientador).notaPrevista()).isNull();
        // prazo da ficha: 31 dez. + 7 = 7 jan.
        assertThat(servico("2027-01-10T10:00:00Z").detalhe(1L, orientador).notaPrevista()).isEqualByComparingTo("14.0");
    }

    @Test
    void notaPrevistaNulaParaOEstudante() {
        todosOsCriterios();
        fichaSubmetida("4.0");
        assertThat(servico().detalhe(1L, aluno).notaPrevista()).isNull();
    }

    @Test
    void notaPrevistaNulaComAvaliacaoFechada() {
        todosOsCriterios();
        fichaSubmetida("4.0");
        avaliacao.setEstado(EstadoAvaliacao.FECHADA);
        assertThat(servico().detalhe(1L, orientador).notaPrevista()).isNull();
    }

    // ---- estágio sem acompanhamento (externo já concluído, spec 2026-11-21) ----

    private void semAcompanhamento() {
        estagio.setExterno(true);
        estagio.setSemAcompanhamento(true);
        estagio.setHorasDeclaradas(new BigDecimal("120.0"));
    }

    @Test
    void consultaSemAcompanhamentoTemPrazosNulos() {
        semAcompanhamento();
        AvaliacaoResponse r = servico().detalhe(1L, orientador);
        assertThat(r.prazoFicha()).isNull();
        assertThat(r.prazoRelatorio()).isNull();
        assertThat(r.prazoIntercalar()).isNull();
        assertThat(r.semAcompanhamento()).isTrue();
    }

    @Test
    void notaPrevistaSemAcompanhamentoPrecisaDaFicha() {
        semAcompanhamento();
        todosOsCriterios();
        assertThat(servico("2027-06-10T10:00:00Z").detalhe(1L, orientador).notaPrevista()).isNull();
    }

    @Test
    void pendentesIncluiSemAcompanhamentoSemPrazo() {
        semAcompanhamento();
        Authentication ori = autenticacao(30, "ORIENTADOR");
        when(usuarioAtual.id(ori)).thenReturn(30L);
        when(avaliacaoRepository.pesquisar(eq(30L), isNull(), isNull(), any())).thenReturn(new PageImpl<>(List.of(avaliacao)));
        when(relatorioRepository.findByAvaliacao_IdAndTipo(9L, com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio.FINAL))
                .thenReturn(Optional.of(new com.insutec.gestao_estagios.avaliacao.entity.RelatorioEstagio()));

        var pagina = servico().listar(ori, null, true, PageRequest.of(0, 20));

        assertThat(pagina.getTotalElements()).isEqualTo(1);
        assertThat(pagina.getContent().getFirst().prazoRelatorio()).isNull();
    }

    @Test
    void pendentesExcluiSemAcompanhamentoComRelatorioDevolvido() {
        semAcompanhamento();
        Authentication ori = autenticacao(30, "ORIENTADOR");
        when(usuarioAtual.id(ori)).thenReturn(30L);
        when(avaliacaoRepository.pesquisar(eq(30L), isNull(), isNull(), any())).thenReturn(new PageImpl<>(List.of(avaliacao)));
        var devolvido = new com.insutec.gestao_estagios.avaliacao.entity.RelatorioEstagio();
        devolvido.setDevolvidoEm(Instant.parse("2027-01-04T10:00:00Z"));
        when(relatorioRepository.findByAvaliacao_IdAndTipo(9L, com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio.FINAL))
                .thenReturn(Optional.of(devolvido));

        assertThat(servico().listar(ori, null, true, PageRequest.of(0, 20)).getTotalElements()).isZero();
    }
}
