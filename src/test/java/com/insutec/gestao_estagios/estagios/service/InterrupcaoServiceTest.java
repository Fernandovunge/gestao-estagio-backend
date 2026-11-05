package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.MotivoRequest;
import com.insutec.gestao_estagios.estagios.dto.RespostaRequest;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoPedido;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.entity.PedidoInterrupcao;
import com.insutec.gestao_estagios.estagios.repository.PedidoInterrupcaoRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InterrupcaoServiceTest {

    @Mock private AcessoEstagio acesso;
    @Mock private PedidoInterrupcaoRepository pedidoRepository;
    @Mock private HistoricoEstagios historico;
    @Mock private ConsultaEstagioService consulta;
    @Mock private UsuarioAtual usuarioAtual;
    @Mock private com.insutec.gestao_estagios.identity.service.ContaService contaService;

    private InterrupcaoService servico;
    private Estagio estagio;
    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private final Authentication coord = autenticacao(50, "INSTITUICAO");
    private final Usuario autor = usuario(50, "coord@x.ao", "INSTITUICAO");
    private static final MotivoRequest MOTIVO = new MotivoRequest("Mudança de cidade por motivos familiares.");

    @BeforeEach
    void preparar() {
        servico = new InterrupcaoService(acesso, pedidoRepository, historico, consulta, usuarioAtual, contaService,
                relogio("2026-11-10T10:00:00Z"));
        estagio = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        lenient().when(acesso.daCoordenacao(1L, coord)).thenReturn(estagio);
        lenient().when(acesso.doEstudanteOuEmpresa(1L, aluno)).thenReturn(estagio);
        lenient().when(acesso.ehEstudante(estagio, aluno)).thenReturn(true);
        lenient().when(usuarioAtual.usuario(any())).thenReturn(autor);
        lenient().when(pedidoRepository.save(any(PedidoInterrupcao.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(pedidoRepository.saveAndFlush(any(PedidoInterrupcao.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private PedidoInterrupcao pedidoAberto() {
        PedidoInterrupcao p = new PedidoInterrupcao();
        p.setId(7L);
        p.setEstagio(estagio);
        p.setOrigem(OrigemEstagio.ESTUDANTE);
        p.setMotivo(MOTIVO.motivo());
        p.setEstado(EstadoPedido.ABERTO);
        return p;
    }

    @Test
    void coordenacaoInterrompeComMotivo() {
        servico.interromper(1L, MOTIVO, coord);

        assertThat(estagio.getEstado()).isEqualTo(EstadoEstagio.INTERROMPIDO);
        assertThat(estagio.getMotivoInterrupcao()).isEqualTo(MOTIVO.motivo());
        assertThat(estagio.getInterrompidoEm()).isEqualTo(LocalDate.of(2026, 11, 10));
        verify(historico).registar(estagio, EventoEstagio.INTERROMPIDO, OrigemEstagio.COORDENACAO, autor,
                MOTIVO.motivo());
    }

    @Test
    void interromperAceitaPedidoAberto() {
        PedidoInterrupcao p = pedidoAberto();
        when(pedidoRepository.findByEstagio_IdAndEstado(1L, EstadoPedido.ABERTO)).thenReturn(Optional.of(p));

        servico.interromper(1L, MOTIVO, coord);

        assertThat(p.getEstado()).isEqualTo(EstadoPedido.ACEITE);
        assertThat(p.getResposta()).isEqualTo("Interrompido pela coordenação.");
        assertThat(p.getRespondidoEm()).isEqualTo(Instant.parse("2026-11-10T10:00:00Z"));
    }

    @Test
    void estudantePedeEEmpresaNaoPodeTerSegundoAberto() {
        when(pedidoRepository.findByEstagio_IdAndEstado(1L, EstadoPedido.ABERTO)).thenReturn(Optional.empty());

        var r = servico.pedir(1L, MOTIVO, aluno);

        assertThat(r.origem()).isEqualTo(OrigemEstagio.ESTUDANTE);
        assertThat(r.estado()).isEqualTo(EstadoPedido.ABERTO);
        verify(historico).registar(eq(estagio), eq(EventoEstagio.PEDIDO_INTERRUPCAO), eq(OrigemEstagio.ESTUDANTE),
                eq(autor), eq(MOTIVO.motivo()));

        Authentication rh = autenticacao(40, "EMPRESA");
        when(acesso.doEstudanteOuEmpresa(1L, rh)).thenReturn(estagio);
        when(pedidoRepository.findByEstagio_IdAndEstado(1L, EstadoPedido.ABERTO)).thenReturn(Optional.of(pedidoAberto()));
        assertThatThrownBy(() -> servico.pedir(1L, MOTIVO, rh))
                .isInstanceOf(RecursoDuplicadoException.class)
                .hasMessage("Já existe um pedido de interrupção aberto para este estágio.");
    }

    @Test
    void aceitarInterrompe() {
        PedidoInterrupcao p = pedidoAberto();
        when(pedidoRepository.findById(7L)).thenReturn(Optional.of(p));

        servico.aceitar(7L, null, coord);

        assertThat(p.getEstado()).isEqualTo(EstadoPedido.ACEITE);
        assertThat(p.getRespondidoPor()).isSameAs(autor);
        assertThat(estagio.getEstado()).isEqualTo(EstadoEstagio.INTERROMPIDO);
        assertThat(estagio.getMotivoInterrupcao()).isEqualTo(MOTIVO.motivo());
    }

    @Test
    void recusarExigeRespostaEMantemEstado() {
        PedidoInterrupcao p = pedidoAberto();
        when(pedidoRepository.findById(7L)).thenReturn(Optional.of(p));

        servico.recusar(7L, new RespostaRequest("Falta pouco para terminar."), coord);

        assertThat(p.getEstado()).isEqualTo(EstadoPedido.RECUSADO);
        assertThat(p.getResposta()).isEqualTo("Falta pouco para terminar.");
        assertThat(estagio.getEstado()).isEqualTo(EstadoEstagio.EM_CURSO);
        verify(historico).registar(estagio, EventoEstagio.PEDIDO_RECUSADO, OrigemEstagio.COORDENACAO, autor,
                "Falta pouco para terminar.");
    }

    @Test
    void pedidoJaRespondido() {
        PedidoInterrupcao p = pedidoAberto();
        p.setEstado(EstadoPedido.RECUSADO);
        when(pedidoRepository.findById(7L)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> servico.aceitar(7L, null, coord))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Este pedido já foi respondido.");
    }

    @Test
    void pedidoDeOutraInstituicaoDa404() {
        PedidoInterrupcao p = pedidoAberto();
        when(pedidoRepository.findById(7L)).thenReturn(Optional.of(p));
        Authentication outra = autenticacao(51, "INSTITUICAO");
        when(acesso.daCoordenacao(1L, outra)).thenThrow(new RecursoNaoEncontradoException("Estágio não encontrado."));

        assertThatThrownBy(() -> servico.aceitar(7L, null, outra))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Pedido não encontrado.");
    }

    @Test
    void naoSeInterrompeEstagioConcluido() {
        estagio.setEstado(EstadoEstagio.CONCLUIDO);
        assertThatThrownBy(() -> servico.interromper(1L, MOTIVO, coord))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O estágio já terminou.");
        assertThatThrownBy(() -> servico.pedir(1L, MOTIVO, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O estágio já terminou.");
        verify(pedidoRepository, never()).save(any());
    }

    @Test
    void supervisorNaoPodePedir() {
        Authentication sup = autenticacao(20, "SUPERVISOR");
        when(acesso.doEstudanteOuEmpresa(1L, sup)).thenThrow(new RecursoNaoEncontradoException("Estágio não encontrado."));
        assertThatThrownBy(() -> servico.pedir(1L, MOTIVO, sup)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    // ---------- fila da coordenação ----------

    private com.insutec.gestao_estagios.estagios.entity.PedidoInterrupcao pedidoDe(Estagio e, long id, String quando) {
        var p = new com.insutec.gestao_estagios.estagios.entity.PedidoInterrupcao();
        p.setId(id);
        p.setEstagio(e);
        p.setOrigem(com.insutec.gestao_estagios.estagios.entity.OrigemEstagio.EMPRESA);
        p.setPedidoPor(e.getEstudante().getUsuario());
        p.setMotivo("O estagiário deixou de comparecer.");
        p.setEstado(com.insutec.gestao_estagios.estagios.entity.EstadoPedido.ABERTO);
        p.setCriadoEm(java.time.Instant.parse(quando));
        return p;
    }

    @Test
    void filaSoDaInstituicaoEPorOrdem() {
        org.springframework.security.core.Authentication coord = autenticacao(50, "INSTITUICAO");
        when(contaService.instituicaoDoAutor(coord)).thenReturn(com.insutec.gestao_estagios.estagios.CenarioEstagio.INSUTEC);
        Estagio e = estagioEmCurso(7, java.time.LocalDate.of(2027, 1, 4), java.time.LocalDate.of(2027, 4, 30));
        when(pedidoRepository.findByEstagio_Estudante_Instituicao_IdAndEstadoOrderByCriadoEm(
                com.insutec.gestao_estagios.estagios.CenarioEstagio.INSUTEC.getId(), com.insutec.gestao_estagios.estagios.entity.EstadoPedido.ABERTO))
                .thenReturn(List.of(pedidoDe(e, 1, "2027-02-01T10:00:00Z"), pedidoDe(e, 2, "2027-02-02T10:00:00Z")));

        var fila = servico.fila(com.insutec.gestao_estagios.estagios.entity.EstadoPedido.ABERTO, coord);

        assertThat(fila).extracting(x -> x.id()).containsExactly(1L, 2L);
        assertThat(fila.get(0).estagioId()).isEqualTo(7L);
        assertThat(fila.get(0).numeroEstudante()).isEqualTo(e.getEstudante().getNumeroEstudante());
        assertThat(fila.get(0).empresa().nome()).isEqualTo(e.getEmpresa().getNome());
        assertThat(fila.get(0).origem()).isEqualTo(com.insutec.gestao_estagios.estagios.entity.OrigemEstagio.EMPRESA);
    }

    @Test
    void filaSemEstadoTrazTodos() {
        org.springframework.security.core.Authentication coord = autenticacao(50, "INSTITUICAO");
        when(contaService.instituicaoDoAutor(coord)).thenReturn(com.insutec.gestao_estagios.estagios.CenarioEstagio.INSUTEC);
        when(pedidoRepository.findByEstagio_Estudante_Instituicao_IdOrderByCriadoEm(
                com.insutec.gestao_estagios.estagios.CenarioEstagio.INSUTEC.getId())).thenReturn(List.of());
        assertThat(servico.fila(null, coord)).isEmpty();
    }
}
