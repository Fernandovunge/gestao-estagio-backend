package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.DecisaoAtividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.SubmissaoAtividade;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeDecidida;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeNaoEntregue;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeNovoPrazo;
import com.insutec.gestao_estagios.estagios.eventos.AtividadePrazoProximo;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeSubmetida;
import com.insutec.gestao_estagios.estagios.eventos.PlanoAlterado;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioExterno;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeCorrecaoPedida;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AvisosAtividadesTest {

    private final AtividadeRepository atividades = mock(AtividadeRepository.class);
    private final EstagioRepository estagios = mock(EstagioRepository.class);
    private final NotificacaoService notificacoes = mock(NotificacaoService.class);
    private final AvisosAtividades ouvinte = new AvisosAtividades(mock(PlatformTransactionManager.class), atividades,
            estagios, notificacoes);

    private Estagio e;
    private Atividade a;

    @BeforeEach
    void preparar() {
        e = estagioEmCurso(1, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 3, 31));
        e.getEstudante().getUsuario().setNomeCompleto("Ana Silva");
        a = atividade(e);
        when(atividades.findById(7L)).thenReturn(Optional.of(a));
        when(estagios.findById(1L)).thenReturn(Optional.of(e));
    }

    private static Atividade atividade(Estagio e) {
        Atividade a = new Atividade();
        a.setId(7L);
        a.setEstagio(e);
        a.setTitulo("Ecrã de login");
        a.setPrazo(LocalDate.of(2027, 2, 13));
        a.setEstado(EstadoAtividade.SUBMETIDA);
        return a;
    }

    private List<Aviso> avisos(Runnable acao, Long autor) {
        acao.run();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Aviso>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificacoes).notificar(captor.capture(), eq(autor));
        return captor.getValue();
    }

    @Test
    void planoAlteradoAvisaOEstagiarioSemEmail() {
        List<Aviso> r = avisos(() -> ouvinte.aoAlterarPlano(new PlanoAlterado(1L, 5L)), 5L);

        assertThat(r).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(10L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.PLANO_ALTERADO);
            assertThat(x.titulo()).isEqualTo("Plano de atividades atualizado");
            assertThat(x.mensagem()).isEqualTo("O plano de atividades do seu estágio foi atualizado.");
            assertThat(x.link()).isEqualTo("/estudante/estagio");
            assertThat(x.referencia()).isEqualTo("plano:1");
            assertThat(x.email()).isFalse();
        });
    }

    @Test
    void planoAlteradoNaPreparacaoNaoAvisaOEstagiario() {
        e.setEstado(EstadoEstagio.EM_PREPARACAO);

        ouvinte.aoAlterarPlano(new PlanoAlterado(1L, 5L));

        org.mockito.Mockito.verifyNoInteractions(notificacoes);
    }

    @Test
    void prazoProximoComEmail() {
        List<Aviso> r = avisos(() -> ouvinte.aoAproximarPrazo(new AtividadePrazoProximo(7L)), null);

        assertThat(r).singleElement().satisfies(x -> {
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.ATIVIDADE_PRAZO);
            assertThat(x.titulo()).isEqualTo("Prazo a terminar");
            assertThat(x.mensagem()).isEqualTo("«Ecrã de login» termina a 13/02.");
            assertThat(x.referencia()).isEqualTo("atividade:7");
            assertThat(x.email()).isTrue();
        });
    }

    @Test
    void submetidaVaiParaOSupervisorSemEmail() {
        List<Aviso> r = avisos(() -> ouvinte.aoSubmeter(new AtividadeSubmetida(7L, 10L)), 10L);

        assertThat(r).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(20L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.ATIVIDADE_SUBMETIDA);
            assertThat(x.mensagem()).isEqualTo("Ana Silva submeteu «Ecrã de login».");
            assertThat(x.link()).isEqualTo("/supervisor/estagios/1");
            assertThat(x.email()).isFalse();
        });
    }

    @Test
    void novaVersaoTemOutroTexto() {
        a.getSubmissoes().add(new SubmissaoAtividade());
        a.getSubmissoes().add(new SubmissaoAtividade());

        List<Aviso> r = avisos(() -> ouvinte.aoSubmeter(new AtividadeSubmetida(7L, 10L)), 10L);

        assertThat(r.getFirst().titulo()).isEqualTo("Nova versão submetida");
        assertThat(r.getFirst().mensagem()).isEqualTo("Ana Silva enviou uma nova versão de «Ecrã de login».");
    }

    @Test
    void correcaoPedidaAvisaComEmail() {
        SubmissaoAtividade s = new SubmissaoAtividade();
        s.setDecisao(DecisaoAtividade.CORRECAO);
        s.setComentario("Documente o PUT.");
        a.getSubmissoes().add(s);
        a.setEstado(EstadoAtividade.EM_CORRECAO);
        a.setPrazo(LocalDate.of(2027, 2, 20));

        List<Aviso> r = avisos(() -> ouvinte.aoPedirCorrecoes(
                new AtividadeCorrecaoPedida(7L, 20L)), 20L);

        assertThat(r).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(10L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.ATIVIDADE_CORRECAO);
            assertThat(x.titulo()).isEqualTo("Correções pedidas");
            assertThat(x.mensagem()).isEqualTo("«Ecrã de login»: Documente o PUT. Envie a nova versão até 20/02.");
            assertThat(x.email()).isTrue();
        });
    }

    @Test
    void submetidaNoExternoVaiParaOOrientador() {
        Estagio ext = estagioExterno(2);
        ext.getEstudante().getUsuario().setNomeCompleto("Bruno");
        Atividade b = atividade(ext);
        when(atividades.findById(8L)).thenReturn(Optional.of(b));

        List<Aviso> r = avisos(() -> ouvinte.aoSubmeter(new AtividadeSubmetida(8L, 10L)), 10L);

        assertThat(r).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(30L);
            assertThat(x.link()).isEqualTo("/orientador/estagios/2");
        });
    }

    @Test
    void submetidaNoInternoVaiParaOProfessor() {
        Estagio interno = estagioEmCurso(3, java.time.LocalDate.of(2027, 2, 1), java.time.LocalDate.of(2027, 2, 18));
        interno.setInterno(true);
        interno.setSupervisor(null);
        Atividade c = atividade(interno);
        when(atividades.findById(8L)).thenReturn(Optional.of(c));

        List<Aviso> r = avisos(() -> ouvinte.aoSubmeter(new AtividadeSubmetida(8L, 10L)), 10L);

        assertThat(r).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(30L);
            assertThat(x.link()).isEqualTo("/orientador/estagios/3");
        });
    }

    @Test
    void decididaValidadaERejeitadaComEmail() {
        SubmissaoAtividade s = new SubmissaoAtividade();
        s.setDecisao(DecisaoAtividade.REJEITADA);
        s.setComentario("Falta a ligação à API.");
        a.getSubmissoes().add(s);
        a.setEstado(EstadoAtividade.REJEITADA);

        List<Aviso> r = avisos(() -> ouvinte.aoDecidir(new AtividadeDecidida(7L, 20L)), 20L);

        assertThat(r).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(10L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.ATIVIDADE_DECIDIDA);
            assertThat(x.titulo()).isEqualTo("Atividade não validada");
            assertThat(x.mensagem()).isEqualTo("«Ecrã de login» não foi validada: Falta a ligação à API.");
            assertThat(x.email()).isTrue();
        });
    }

    @Test
    void validadaTemOutroTitulo() {
        SubmissaoAtividade s = new SubmissaoAtividade();
        s.setDecisao(DecisaoAtividade.VALIDADA);
        a.getSubmissoes().add(s);
        a.setEstado(EstadoAtividade.VALIDADA);

        List<Aviso> r = avisos(() -> ouvinte.aoDecidir(new AtividadeDecidida(7L, 20L)), 20L);

        assertThat(r.getFirst().titulo()).isEqualTo("Atividade concluída");
        assertThat(r.getFirst().mensagem()).isEqualTo("«Ecrã de login» foi validada e está concluída.");
    }

    @Test
    void naoEntregueAvisaEstagiarioESupervisor() {
        List<Aviso> r = avisos(() -> ouvinte.aoFalharPrazo(new AtividadeNaoEntregue(7L)), null);

        assertThat(r).extracting(Aviso::destinatarioId).containsExactly(10L, 20L);
        assertThat(r).extracting(Aviso::tipo).containsOnly(TipoNotificacao.ATIVIDADE_NAO_ENTREGUE);
        assertThat(r).extracting(Aviso::link).containsExactly("/estudante/estagio", "/supervisor/estagios/1");
        assertThat(r.getFirst().mensagem()).isEqualTo("«Ecrã de login» não foi entregue até 13/02.");
        assertThat(r).noneMatch(Aviso::email);
    }

    @Test
    void novoPrazoComEmail() {
        a.setPrazo(LocalDate.of(2027, 2, 20));

        List<Aviso> r = avisos(() -> ouvinte.aoDarNovoPrazo(new AtividadeNovoPrazo(7L, 20L)), 20L);

        assertThat(r).singleElement().satisfies(x -> {
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.ATIVIDADE_NOVO_PRAZO);
            assertThat(x.titulo()).isEqualTo("Novo prazo");
            assertThat(x.mensagem()).isEqualTo("«Ecrã de login»: novo prazo até 20/02.");
            assertThat(x.email()).isTrue();
        });
    }
}
