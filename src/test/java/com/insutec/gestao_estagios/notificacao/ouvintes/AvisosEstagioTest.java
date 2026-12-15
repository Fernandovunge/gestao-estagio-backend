package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.estagios.entity.*;
import com.insutec.gestao_estagios.estagios.eventos.EstagioRegistado;
import com.insutec.gestao_estagios.estagios.eventos.RegistoAvaliado;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.repository.PedidoInterrupcaoRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.CanalTempoReal;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import com.insutec.gestao_estagios.estagios.CenarioEstagio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AvisosEstagioTest {

    private final EstagioRepository estagios = mock(EstagioRepository.class);
    private final RegistoDiarioRepository registos = mock(RegistoDiarioRepository.class);
    private final PedidoInterrupcaoRepository pedidos = mock(PedidoInterrupcaoRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final NotificacaoService notificacoes = mock(NotificacaoService.class);
    private final CanalTempoReal canal = mock(CanalTempoReal.class);
    private final AvisosEstagio ouvinte = new AvisosEstagio(mock(PlatformTransactionManager.class), estagios,
            registos, pedidos, usuarios, notificacoes, canal);

    private Estagio e;

    @BeforeEach
    void preparar() {
        e = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        e.getEstudante().getUsuario().setNomeCompleto("Ana Silva");
        e.getEmpresa().setNome("Empresa X");
        e.getSupervisor().getUsuario().setNomeCompleto("Rui Neto");
        e.getOrientador().getUsuario().setNomeCompleto("Carlos Mendes");
        when(estagios.findById(1L)).thenReturn(Optional.of(e));
    }

    private List<Aviso> avisos(Runnable acao, Long autor) {
        acao.run();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Aviso>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificacoes).notificar(captor.capture(), eq(autor));
        return captor.getValue();
    }

    private List<Aviso> doEstagio(EventoEstagio evento, Long autor, String detalhe) {
        return avisos(() -> ouvinte.aoRegistar(new EstagioRegistado(1L, evento, autor, detalhe)), autor);
    }

    @Test
    void iniciadoAvisaEstudanteSupervisorEOrientador() {
        List<Aviso> a = doEstagio(EventoEstagio.INICIADO, null, null);

        assertThat(a).extracting(Aviso::destinatarioId).containsExactly(10L, 20L, 30L);
        assertThat(a).extracting(Aviso::tipo).containsOnly(TipoNotificacao.ESTAGIO_INICIADO);
        assertThat(a).extracting(Aviso::link)
                .containsExactly("/estudante/estagio", "/supervisor/estagios/1", "/orientador/estagios/1");
        assertThat(a.getFirst().mensagem()).isEqualTo("O estágio de Ana Silva na Empresa X começou hoje.");
        assertThat(a).allMatch(Aviso::email);
    }

    @Test
    void semSupervisorNemOrientadorSoAvisaOEstudante() {
        e.setSupervisor(null);
        e.setOrientador(null);

        assertThat(doEstagio(EventoEstagio.INICIADO, null, null)).extracting(Aviso::destinatarioId)
                .containsExactly(10L);
    }

    @Test
    void internoCriadoAvisaEstudanteEProfessor() {
        e.setInterno(true);
        e.setSetor("Departamento de Informática");
        e.getEmpresa().setNome("INSUTEC");

        List<Aviso> a = doEstagio(EventoEstagio.CRIADO, 40L, "Estágio interno: Departamento de Informática");

        assertThat(a).extracting(Aviso::destinatarioId).containsExactly(10L, 30L);
        assertThat(a).extracting(Aviso::tipo).containsExactly(TipoNotificacao.ESTAGIO_INTERNO, TipoNotificacao.ORIENTADOR_ATRIBUIDO);
        assertThat(a.getFirst().mensagem()).isEqualTo("O seu estágio no INSUTEC · Departamento de Informática começa a 02/11/2026.");
        assertThat(a.get(1).mensagem())
                .isEqualTo("Foi atribuído como orientador do estágio interno de Ana Silva (Departamento de Informática).");
        assertThat(a).extracting(Aviso::link).containsExactly("/estudante/estagio", "/orientador/estagios/1");
    }

    @Test
    void criadoNumaEmpresaNaoAvisa() {
        ouvinte.aoRegistar(new EstagioRegistado(1L, EventoEstagio.CRIADO, 40L, null));
        org.mockito.Mockito.verify(notificacoes, org.mockito.Mockito.never()).notificar(org.mockito.ArgumentMatchers.anyList(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void orientadorAtribuidoAvisaOOrientadorEOEstudante() {
        List<Aviso> a = doEstagio(EventoEstagio.ORIENTADOR_ATRIBUIDO, 40L, null);
        assertThat(a).extracting(Aviso::destinatarioId).containsExactly(30L, 10L);
        assertThat(a).extracting(Aviso::tipo).containsOnly(TipoNotificacao.ORIENTADOR_ATRIBUIDO);
        assertThat(a.getFirst().mensagem()).isEqualTo("Foi atribuído como orientador do estágio de Ana Silva na Empresa X.");
        assertThat(a.get(1).titulo()).isEqualTo("Orientador atribuído");
        assertThat(a.get(1).mensagem()).isEqualTo("O seu orientador é Carlos Mendes.");
        assertThat(a.get(1).link()).isEqualTo("/estudante/estagio");
        assertThat(a).noneMatch(Aviso::email);
    }

    @Test
    void supervisorTrocadoAvisaOSupervisorEOEstudante() {
        List<Aviso> a = doEstagio(EventoEstagio.SUPERVISOR_TROCADO, 50L, null);
        assertThat(a).extracting(Aviso::destinatarioId).containsExactly(20L, 10L);
        assertThat(a).extracting(Aviso::tipo).containsOnly(TipoNotificacao.SUPERVISOR_ATRIBUIDO);
        assertThat(a.getFirst().mensagem()).isEqualTo("Passou a supervisionar o estágio de Ana Silva.");
        assertThat(a.get(1).titulo()).isEqualTo("Supervisor alterado");
        assertThat(a.get(1).mensagem()).isEqualTo("O seu supervisor passou a ser Rui Neto.");
    }

    @Test
    void preparadoPelaEmpresaDizAoEstudanteQuemEOSupervisor() {
        assertThat(doEstagio(EventoEstagio.PREPARADO, 50L, null)).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(10L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.SUPERVISOR_ATRIBUIDO);
            assertThat(x.titulo()).isEqualTo("Supervisor indicado");
            assertThat(x.mensagem()).isEqualTo("O seu supervisor na Empresa X é Rui Neto. O estágio começa a 02/11/2026.");
            assertThat(x.email()).isFalse();
        });
    }

    @Test
    void preparadoSemSupervisorOuNumExternoNaoAvisa() {
        e.setSupervisor(null);
        ouvinte.aoRegistar(new EstagioRegistado(1L, EventoEstagio.PREPARADO, 50L, null));
        e.setSupervisor(CenarioEstagio.supervisor(20, e.getEmpresa()));
        e.setExterno(true);
        ouvinte.aoRegistar(new EstagioRegistado(1L, EventoEstagio.PREPARADO, 30L, "Horário confirmado: 08:00–16:00"));
        verify(notificacoes, never()).notificar(anyList(), any());
    }

    @Test
    void cadaMudancaAvisaAPaginaDoEstudanteEmTempoReal() {
        ouvinte.aoRegistar(new EstagioRegistado(1L, EventoEstagio.ACOMPANHAMENTO_DEFINIDO, 30L, null));
        ouvinte.aoRegistar(new EstagioRegistado(1L, EventoEstagio.INICIADO, null, null));
        verify(canal, times(2)).sinal(10L, "estagio", java.util.Map.of("id", 1L));
    }

    @Test
    void horarioEDataFimAlterados() {
        assertThat(doEstagio(EventoEstagio.HORARIO_ALTERADO, 20L, null)).singleElement().satisfies(x -> {
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.ESTAGIO_ALTERADO);
            assertThat(x.mensagem()).isEqualTo("O horário do seu estágio foi alterado.");
        });
        reset(notificacoes);
        assertThat(doEstagio(EventoEstagio.DATA_FIM_ALTERADA, 20L, null).getFirst().mensagem())
                .isEqualTo("A data de fim do seu estágio passou para 29/01/2027.");
    }

    @Test
    void pedidoDeInterrupcaoAvisaACoordenacao() {
        when(usuarios.findByInstituicao_IdAndPapeis_NomeAndContaAtivaTrue(1L, "INSTITUICAO"))
                .thenReturn(List.of(usuario(60, "c1@x.ao", "INSTITUICAO"), usuario(61, "c2@x.ao", "INSTITUICAO")));

        List<Aviso> a = doEstagio(EventoEstagio.PEDIDO_INTERRUPCAO, 20L, "Mudou de cidade");

        assertThat(a).extracting(Aviso::destinatarioId).containsExactly(60L, 61L);
        assertThat(a.getFirst().tipo()).isEqualTo(TipoNotificacao.INTERRUPCAO_PEDIDA);
        assertThat(a.getFirst().mensagem()).isEqualTo("Pedido de interrupção do estágio de Ana Silva.");
        assertThat(a.getFirst().link()).isEqualTo("/coordenacao");
    }

    private static PedidoInterrupcao pedido(long usuarioId, String papel, EstadoPedido estado) {
        PedidoInterrupcao p = new PedidoInterrupcao();
        p.setPedidoPor(usuario(usuarioId, "p@x.ao", papel));
        p.setEstado(estado);
        return p;
    }

    private void pedidos(PedidoInterrupcao... maisRecentesPrimeiro) {
        when(pedidos.findByEstagio_IdOrderByCriadoEmDesc(1L)).thenReturn(List.of(maisRecentesPrimeiro));
    }

    @Test
    void interrupcaoDiretaNaoDizQueUmPedidoRecusadoFoiAceite() {
        pedidos(pedido(20, "SUPERVISOR", EstadoPedido.RECUSADO));

        assertThat(doEstagio(EventoEstagio.INTERROMPIDO, 60L, "Decisão da coordenação"))
                .extracting(Aviso::destinatarioId).containsExactly(10L);
    }

    @Test
    void recusaVaiParaQuemFezOPedidoRecusado() {
        pedidos(pedido(30, "ORIENTADOR", EstadoPedido.ABERTO), pedido(20, "SUPERVISOR", EstadoPedido.RECUSADO));

        assertThat(doEstagio(EventoEstagio.PEDIDO_RECUSADO, 60L, "Não")).extracting(Aviso::destinatarioId)
                .containsExactly(20L);
    }

    @Test
    void pedidoRecusadoAvisaQuemPediu() {
        pedidos(pedido(20, "SUPERVISOR", EstadoPedido.RECUSADO));

        assertThat(doEstagio(EventoEstagio.PEDIDO_RECUSADO, 60L, "Não")).singleElement().satisfies(x -> {
            assertThat(x.destinatarioId()).isEqualTo(20L);
            assertThat(x.tipo()).isEqualTo(TipoNotificacao.INTERRUPCAO_RESPONDIDA);
            assertThat(x.mensagem()).isEqualTo("O pedido de interrupção do estágio de Ana Silva foi recusado.");
        });
    }

    @Test
    void interrompidoAvisaEstudanteEQuemPediu() {
        pedidos(pedido(20, "SUPERVISOR", EstadoPedido.ACEITE));

        List<Aviso> a = doEstagio(EventoEstagio.INTERROMPIDO, 60L, "Mudou de cidade");

        assertThat(a).extracting(Aviso::destinatarioId).containsExactly(10L, 20L);
        assertThat(a).extracting(Aviso::tipo)
                .containsExactly(TipoNotificacao.ESTAGIO_INTERROMPIDO, TipoNotificacao.INTERRUPCAO_RESPONDIDA);
        assertThat(a.get(0).mensagem()).isEqualTo("O seu estágio na Empresa X foi interrompido.");
        assertThat(a.get(1).mensagem()).isEqualTo("O pedido de interrupção do estágio de Ana Silva foi aceite.");
    }

    @Test
    void interrompidoPorPedidoDoEstudanteNaoDuplica() {
        pedidos(pedido(10, "ESTUDANTE", EstadoPedido.ACEITE));

        assertThat(doEstagio(EventoEstagio.INTERROMPIDO, 60L, "x")).extracting(Aviso::destinatarioId)
                .containsExactly(10L);
    }

    @Test
    void concluidoOrientadorSemEmail() {
        List<Aviso> a = doEstagio(EventoEstagio.CONCLUIDO, null, null);

        assertThat(a).extracting(Aviso::destinatarioId).containsExactly(10L, 30L);
        assertThat(a).extracting(Aviso::email).containsExactly(true, false);
        assertThat(a.getFirst().mensagem()).isEqualTo("O estágio de Ana Silva na Empresa X terminou.");
    }

    @Test
    void eventosForaDoCatalogoIgnorados() {
        ouvinte.aoRegistar(new EstagioRegistado(1L, EventoEstagio.CRIADO, null, null));
        ouvinte.aoRegistar(new EstagioRegistado(1L, EventoEstagio.ACOMPANHAMENTO_DEFINIDO, 30L, null));

        verify(notificacoes, never()).notificar(anyList(), any());
    }

    private void registo(String comentario) {
        RegistoDiario r = new RegistoDiario();
        r.setId(5L);
        r.setEstagio(e);
        r.setData(LocalDate.of(2026, 11, 10));
        r.setComentarioDevolucao(comentario);
        when(registos.findById(5L)).thenReturn(Optional.of(r));
    }

    @Test
    void registoDevolvidoLevaOMotivo() {
        registo("Falta detalhe.");

        assertThat(avisos(() -> ouvinte.aoAvaliarRegisto(new RegistoAvaliado(5L, false, 20L)), 20L))
                .singleElement().satisfies(x -> {
                    assertThat(x.tipo()).isEqualTo(TipoNotificacao.REGISTO_DEVOLVIDO);
                    assertThat(x.mensagem()).isEqualTo("O registo de 10/11/2026 foi devolvido: Falta detalhe.");
                    assertThat(x.email()).isTrue();
                });
    }

    @Test
    void motivoLongoECortadoA200() {
        registo("x".repeat(500));

        String m = avisos(() -> ouvinte.aoAvaliarRegisto(new RegistoAvaliado(5L, false, 20L)), 20L)
                .getFirst().mensagem();
        assertThat(m.length()).isLessThanOrEqualTo(500);
        assertThat(m).endsWith("…");
    }

    @Test
    void faltaMarcada() {
        registo(null);

        assertThat(avisos(() -> ouvinte.aoAvaliarRegisto(new RegistoAvaliado(5L, true, 20L)), 20L))
                .singleElement().satisfies(x -> {
                    assertThat(x.tipo()).isEqualTo(TipoNotificacao.FALTA_MARCADA);
                    assertThat(x.mensagem()).isEqualTo("Foi marcada falta no dia 10/11/2026.");
                });
    }

    @Test
    void ouvinteEngoleErros() {
        when(estagios.findById(1L)).thenThrow(new IllegalStateException("base em baixo"));

        assertThatCode(() -> ouvinte.aoRegistar(new EstagioRegistado(1L, EventoEstagio.INICIADO, null, null)))
                .doesNotThrowAnyException();
    }
}
