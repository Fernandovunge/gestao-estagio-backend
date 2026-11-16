package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.notificacao.entity.EstadoEmail;
import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificacaoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-11-04T10:00:00Z");

    @Mock private NotificacaoRepository repositorio;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private CanalTempoReal canal;

    private NotificacaoService servico;

    @BeforeEach
    void preparar() {
        servico = new NotificacaoService(repositorio, usuarioRepository, canal, Clock.fixed(AGORA, ZoneOffset.UTC));
        lenient().when(repositorio.save(any(Notificacao.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private Usuario conta(long id, boolean ativa) {
        Usuario u = usuario(id, "u" + id + "@x.ao", "ESTUDANTE");
        u.setContaAtiva(ativa);
        lenient().when(usuarioRepository.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    private static Aviso aviso(long para, TipoNotificacao tipo) {
        return Aviso.de(para, tipo, "Título", "Mensagem", "/estudante/candidaturas", "candidatura:1");
    }

    private List<Notificacao> gravadas() {
        ArgumentCaptor<Notificacao> captor = ArgumentCaptor.forClass(Notificacao.class);
        verify(repositorio, atLeast(0)).save(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void quemFezAAcaoNaoRecebe() {
        conta(10, true);
        conta(20, true);

        servico.notificar(List.of(aviso(10, TipoNotificacao.CANDIDATURA_NOVA), aviso(20, TipoNotificacao.CANDIDATURA_NOVA)), 20L);

        assertThat(gravadas()).extracting(n -> n.getDestinatario().getId()).containsExactly(10L);
    }

    @Test
    void avisoImportanteFicaPendente() {
        conta(10, true);

        servico.notificar(List.of(aviso(10, TipoNotificacao.OFERTA_RECEBIDA)), null);

        Notificacao n = gravadas().getFirst();
        assertThat(n.getEmailEstado()).isEqualTo(EstadoEmail.PENDENTE);
        assertThat(n.getEmailProximaTentativa()).isEqualTo(AGORA);
        assertThat(n.getCriadaEm()).isEqualTo(AGORA);
        assertThat(n.getTitulo()).isEqualTo("Título");
        assertThat(n.getReferencia()).isEqualTo("candidatura:1");
    }

    @Test
    void contaDesativadaNaoRecebeEmail() {
        conta(10, false);

        servico.notificar(List.of(aviso(10, TipoNotificacao.OFERTA_RECEBIDA)), null);

        Notificacao n = gravadas().getFirst();
        assertThat(n.getEmailEstado()).isEqualTo(EstadoEmail.NAO_APLICAVEL);
        assertThat(n.getEmailProximaTentativa()).isNull();
    }

    @Test
    void avisoNormalSemEmail() {
        conta(10, true);

        servico.notificar(List.of(aviso(10, TipoNotificacao.CANDIDATURA_NOVA)), null);

        assertThat(gravadas().getFirst().getEmailEstado()).isEqualTo(EstadoEmail.NAO_APLICAVEL);
    }

    @Test
    void semEmailIgnoraOTipo() {
        conta(10, true);

        servico.notificar(List.of(aviso(10, TipoNotificacao.ESTAGIO_CONCLUIDO).semEmail()), null);

        assertThat(gravadas().getFirst().getEmailEstado()).isEqualTo(EstadoEmail.NAO_APLICAVEL);
    }

    @Test
    void repetidosNaMesmaChamadaContamUmaVez() {
        conta(10, true);

        servico.notificar(List.of(aviso(10, TipoNotificacao.CANDIDATURA_NOVA), aviso(10, TipoNotificacao.CANDIDATURA_NOVA)), null);

        assertThat(gravadas()).hasSize(1);
    }

    @Test
    void destinatarioInexistenteOuNuloIgnorado() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        servico.notificar(List.of(aviso(99, TipoNotificacao.CANDIDATURA_NOVA),
                Aviso.de(null, TipoNotificacao.CANDIDATURA_NOVA, "T", "M", null, null)), null);

        assertThat(gravadas()).isEmpty();
    }

    @Test
    void semTransacaoEntregaLogoNoCanal() {
        conta(10, true);

        servico.notificar(List.of(aviso(10, TipoNotificacao.CANDIDATURA_NOVA)), null);

        verify(canal).enviar(eq(10L), any());
    }

    @Test
    void marcarLidaDeOutroDa404() {
        when(repositorio.findByIdAndDestinatario_Id(5L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico.marcarLida(10L, 5L))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Notificação não encontrada.");
    }

    @Test
    void marcarLidaGuardaAHora() {
        Notificacao n = new Notificacao();
        when(repositorio.findByIdAndDestinatario_Id(5L, 10L)).thenReturn(Optional.of(n));

        servico.marcarLida(10L, 5L);

        assertThat(n.getLidaEm()).isEqualTo(AGORA);
    }

    @Test
    void listaLimitaTamanhoA50() {
        when(repositorio.findByDestinatario_IdOrderByCriadaEmDescIdDesc(eq(10L), any())).thenReturn(Page.empty());

        servico.listar(10L, false, 0, 200);

        ArgumentCaptor<Pageable> p = ArgumentCaptor.forClass(Pageable.class);
        verify(repositorio).findByDestinatario_IdOrderByCriadaEmDescIdDesc(eq(10L), p.capture());
        assertThat(p.getValue().getPageSize()).isEqualTo(50);
    }

    @Test
    void listaApenasNaoLidas() {
        when(repositorio.findByDestinatario_IdAndLidaEmIsNullOrderByCriadaEmDescIdDesc(eq(10L), any()))
                .thenReturn(Page.empty());

        servico.listar(10L, true, 0, 20);

        verify(repositorio).findByDestinatario_IdAndLidaEmIsNullOrderByCriadaEmDescIdDesc(eq(10L), any());
    }
}
