package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.eventos.AvaliacaoRegistada;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AvisosAvaliacaoTest {

    private final AvaliacaoRepository repositorio = mock(AvaliacaoRepository.class);
    private final NotificacaoService notificacoes = mock(NotificacaoService.class);
    private final AvisosAvaliacao ouvinte =
            new AvisosAvaliacao(mock(PlatformTransactionManager.class), repositorio, notificacoes);

    @BeforeEach
    void preparar() {
        Estagio e = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        e.getEstudante().getUsuario().setNomeCompleto("Ana Silva");
        Avaliacao a = new Avaliacao();
        ReflectionTestUtils.setField(a, "id", 9L);
        a.setEstagio(e);
        when(repositorio.findById(9L)).thenReturn(Optional.of(a));
    }

    private List<Aviso> avisos(String evento, Long autor, String detalhe) {
        ouvinte.aoRegistar(new AvaliacaoRegistada(9L, evento, autor, detalhe));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Aviso>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificacoes).notificar(captor.capture(), eq(autor));
        return captor.getValue();
    }

    @Test
    void fichaSubmetidaAvisaOOrientador() {
        assertThat(avisos("FICHA_SUBMETIDA", 20L, "Resultado 4")).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(30L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.FICHA_SUBMETIDA);
            assertThat(x.mensagem()).isEqualTo("A ficha de avaliação de Ana Silva foi submetida.");
            assertThat(x.link()).isEqualTo("/orientador/estagios/1");
        });
    }

    @Test
    void relatorioFinalEntregueAvisaOOrientador() {
        assertThat(avisos("RELATORIO_ENTREGUE", 10L, "FINAL")).singleElement().satisfies(x -> {
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.RELATORIO_ENTREGUE);
            assertThat(x.mensagem()).isEqualTo("Ana Silva entregou o relatório final.");
        });
    }

    @Test
    void relatorioIntercalarEntregueIgnorado() {
        ouvinte.aoRegistar(new AvaliacaoRegistada(9L, "RELATORIO_ENTREGUE", 10L, "INTERCALAR"));

        verify(notificacoes, never()).notificar(anyList(), any());
    }

    @Test
    void comentarioNoIntercalarAvisaOEstudante() {
        assertThat(avisos("INTERCALAR_COMENTADO", 30L, null)).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(10L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.RELATORIO_COMENTADO);
            assertThat(x.mensagem()).isEqualTo("O orientador comentou o seu relatório intercalar.");
            assertThat(x.link()).isEqualTo("/estudante/estagio");
        });
    }

    @Test
    void notaFechadaAvisaOEstudantePorEmail() {
        assertThat(avisos("FECHADA", 30L, null)).singleElement().satisfies(x -> {
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.NOTA_FECHADA);
            assertThat(x.mensagem()).isEqualTo("A nota final do seu estágio já está disponível.");
            assertThat(x.email()).isTrue();
        });
    }

    @Test
    void outrosEventosIgnorados() {
        ouvinte.aoRegistar(new AvaliacaoRegistada(9L, "FICHA_ALTERADA", 20L, null));
        ouvinte.aoRegistar(new AvaliacaoRegistada(9L, "CLASSIFICACAO_GUARDADA", 30L, null));
        ouvinte.aoRegistar(new AvaliacaoRegistada(9L, "REABERTA", 30L, null));

        verify(notificacoes, never()).notificar(anyList(), any());
    }

    @Test
    void ouvinteEngoleErros() {
        when(repositorio.findById(9L)).thenThrow(new IllegalStateException("x"));

        assertThatCode(() -> ouvinte.aoRegistar(new AvaliacaoRegistada(9L, "FECHADA", 30L, null)))
                .doesNotThrowAnyException();
    }

    @Test
    void devolucaoAvisaOEstudante() {
        assertThat(avisos("RELATORIO_DEVOLVIDO", 30L, "Falta a ficha da empresa.")).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(10L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.RELATORIO_DEVOLVIDO);
            assertThat(x.titulo()).isEqualTo("Relatório devolvido");
            assertThat(x.mensagem()).isEqualTo("O orientador devolveu o seu relatório: Falta a ficha da empresa.");
            assertThat(x.link()).isEqualTo("/estudante/estagio");
        });
    }

    @Test
    void reenvioAvisaOOrientador() {
        assertThat(avisos("RELATORIO_REENVIADO", 10L, "FINAL")).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(30L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.RELATORIO_REENVIADO);
            assertThat(x.titulo()).isEqualTo("Relatório corrigido");
            assertThat(x.mensagem()).isEqualTo("Ana Silva enviou o relatório corrigido.");
            assertThat(x.link()).isEqualTo("/orientador/estagios/1");
        });
    }
}
