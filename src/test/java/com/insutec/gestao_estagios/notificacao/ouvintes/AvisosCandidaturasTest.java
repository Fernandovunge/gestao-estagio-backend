package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.Entrevista;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.eventos.CandidaturaMudou;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AvisosCandidaturasTest {

    private final CandidaturaRepository repositorio = mock(CandidaturaRepository.class);
    private final NotificacaoService notificacoes = mock(NotificacaoService.class);
    private final AvisosCandidaturas ouvinte =
            new AvisosCandidaturas(mock(PlatformTransactionManager.class), repositorio, notificacoes);

    private Candidatura c;

    @BeforeEach
    void preparar() {
        Empresa empresa = new Empresa();
        empresa.setId(3L);
        empresa.setNome("Empresa X");
        empresa.setUsuarioResponsavel(usuario(30, "rh@x.ao", "EMPRESA"));
        Vaga vaga = new Vaga();
        vaga.setId(5L);
        vaga.setTitulo("Programador Java");
        vaga.setEmpresa(empresa);
        Estudante estudante = new Estudante(usuario(10, "ana@x.ao", "ESTUDANTE"), "INF10");
        estudante.getUsuario().setNomeCompleto("Ana Silva");
        c = Candidatura.nova(vaga, estudante, null, estudante.getUsuario());
        ReflectionTestUtils.setField(c, "id", 1L);
        when(repositorio.findById(1L)).thenReturn(Optional.of(c));
    }

    private void estado(EstadoCandidatura e) {
        ReflectionTestUtils.setField(c, "estado", e);
    }

    private List<Aviso> avisos(EstadoCandidatura estado, Long autor) {
        ouvinte.aoMudar(new CandidaturaMudou(1L, estado, autor));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Aviso>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificacoes).notificar(captor.capture(), eq(autor));
        return captor.getValue();
    }

    @Test
    void submetidaAvisaAEmpresa() {
        List<Aviso> a = avisos(EstadoCandidatura.SUBMETIDA, 10L);

        assertThat(a).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(30L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.CANDIDATURA_NOVA);
            assertThat(x.mensagem()).isEqualTo("Ana Silva candidatou-se a «Programador Java».");
            assertThat(x.link()).isEqualTo("/empresa/candidaturas");
            assertThat(x.referencia()).isEqualTo("candidatura:1");
        });
    }

    @Test
    void entrevistaAvisaOEstudanteComADataDeLuanda() {
        Entrevista e = new Entrevista();
        e.setDataHora(Instant.parse("2026-11-10T08:30:00Z"));
        c.setEntrevista(e);

        List<Aviso> a = avisos(EstadoCandidatura.EM_ENTREVISTA, 30L);

        assertThat(a).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(10L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.ENTREVISTA_MARCADA);
            assertThat(x.mensagem()).isEqualTo("Entrevista para «Programador Java» em 10/11/2026 09:30.");
            assertThat(x.link()).isEqualTo("/estudante/candidaturas");
            assertThat(x.email()).isTrue();
        });
    }

    @Test
    void aprovadaEnviaOfertaComPrazo() {
        c.setPrazoResposta(Instant.parse("2026-11-09T22:59:59Z"));

        List<Aviso> a = avisos(EstadoCandidatura.APROVADA, 30L);

        assertThat(a).singleElement().satisfies(x -> {
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.OFERTA_RECEBIDA);
            assertThat(x.mensagem())
                    .isEqualTo("A Empresa X aprovou-o para «Programador Java». Responda até 09/11/2026 23:59.");
        });
    }

    @Test
    void naoSelecionadaEReprovadaAvisamOEstudante() {
        assertThat(avisos(EstadoCandidatura.NAO_SELECIONADA, 30L)).singleElement().satisfies(x -> {
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.CANDIDATURA_NAO_SELECIONADA);
            assertThat(x.mensagem()).isEqualTo("A candidatura a «Programador Java» não avançou.");
        });
        reset(notificacoes);
        assertThat(avisos(EstadoCandidatura.REPROVADA, 30L)).singleElement()
                .extracting(Aviso::tipo).isEqualTo(TipoNotificacao.CANDIDATURA_NAO_SELECIONADA);
    }

    @Test
    void expiradaAvisaEstudanteEEmpresa() {
        List<Aviso> a = avisos(EstadoCandidatura.EXPIRADA, null);

        assertThat(a).extracting(Aviso::destinatarioId).containsExactly(10L, 30L);
        assertThat(a).extracting(Aviso::tipo).containsOnly(TipoNotificacao.OFERTA_EXPIRADA);
        assertThat(a.getFirst().mensagem()).isEqualTo("O prazo de resposta da oferta para «Programador Java» terminou.");
    }

    @Test
    void respostaDoEstudanteAvisaAEmpresa() {
        assertThat(avisos(EstadoCandidatura.CONFIRMADA, 10L)).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(30L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.OFERTA_RESPONDIDA);
            assertThat(x.mensagem()).isEqualTo("Ana Silva confirmou a oferta de «Programador Java».");
        });
        reset(notificacoes);
        assertThat(avisos(EstadoCandidatura.RECUSADA, 10L).getFirst().mensagem())
                .isEqualTo("Ana Silva recusou a oferta de «Programador Java».");
        reset(notificacoes);
        assertThat(avisos(EstadoCandidatura.DESISTIU, 10L).getFirst().mensagem())
                .isEqualTo("Ana Silva desistiu de «Programador Java».");
    }

    @Test
    void estadosForaDoCatalogoIgnorados() {
        ouvinte.aoMudar(new CandidaturaMudou(1L, EstadoCandidatura.RETIRADA, null));
        ouvinte.aoMudar(new CandidaturaMudou(1L, EstadoCandidatura.ENCERRADA, null));

        verify(notificacoes, never()).notificar(anyList(), any());
    }

    @Test
    void ouvinteEngoleErros() {
        when(repositorio.findById(1L)).thenThrow(new IllegalStateException("base em baixo"));

        assertThatCode(() -> ouvinte.aoMudar(new CandidaturaMudou(1L, EstadoCandidatura.SUBMETIDA, 10L)))
                .doesNotThrowAnyException();
    }

    @Test
    void candidaturaInexistenteNaoAvisa() {
        when(repositorio.findById(1L)).thenReturn(Optional.empty());

        ouvinte.aoMudar(new CandidaturaMudou(1L, EstadoCandidatura.SUBMETIDA, 10L));

        verify(notificacoes, never()).notificar(anyList(), any());
    }
}
