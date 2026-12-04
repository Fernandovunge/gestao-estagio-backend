package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.falhas.FalhasService;
import com.insutec.gestao_estagios.falhas.TipoFalha;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.mockito.Mockito.verifyNoInteractions;

import com.insutec.gestao_estagios.notificacao.entity.EstadoEmail;
import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class FilaEmailJobTest {

    private static final Instant AGORA = Instant.parse("2026-11-04T10:00:00Z");

    private final NotificacaoRepository repositorio = mock(NotificacaoRepository.class);
    private final EnvioEmail envio = mock(EnvioEmail.class);
    private final ModeloEmail modelo = mock(ModeloEmail.class);
    private final FalhasService falhas = mock(FalhasService.class);
    private FilaEmailJob job;

    @BeforeEach
    void preparar() {
        job = new FilaEmailJob(repositorio, envio, modelo, falhas, Clock.fixed(AGORA, ZoneOffset.UTC));
        when(envio.ligado()).thenReturn(true);
        when(modelo.aviso(any())).thenReturn(new Email("a@x.ao", "T", "t", "h"));
    }

    private Notificacao pendente(int tentativas) {
        Notificacao n = new Notificacao();
        n.setId(1L);
        n.setEmailEstado(EstadoEmail.PENDENTE);
        n.setEmailTentativas((short) tentativas);
        n.setEmailProximaTentativa(AGORA);
        n.setTipo(TipoNotificacao.REGISTO_DEVOLVIDO);
        n.setTitulo("Registo devolvido");
        n.setDestinatario(usuario(9, "ana@x.ao", "ESTUDANTE"));
        when(repositorio.pendentesDeEmail(eq(AGORA), any())).thenReturn(List.of(n));
        return n;
    }

    @Test
    void sucessoMarcaEnviado() {
        Notificacao n = pendente(0);
        when(envio.enviar(any())).thenReturn(true);

        job.processar();

        verify(repositorio).registarEmail(1L, EstadoEmail.ENVIADO, (short) 0, null);
    }

    @Test
    void primeiraFalhaReagendaUmMinuto() {
        Notificacao n = pendente(0);

        job.processar();

        verify(repositorio).registarEmail(1L, EstadoEmail.PENDENTE, (short) 1, AGORA.plus(Duration.ofMinutes(1)));
    }

    @Test
    void segundaFalhaCincoMinutos() {
        Notificacao n = pendente(1);

        job.processar();

        verify(repositorio).registarEmail(1L, EstadoEmail.PENDENTE, (short) 2, AGORA.plus(Duration.ofMinutes(5)));
    }

    @Test
    void terceiraFalhaMarcaFalhou() {
        Notificacao n = pendente(2);

        job.processar();

        verify(repositorio).registarEmail(1L, EstadoEmail.FALHOU, (short) 3, null);
    }

    @Test
    void pedeNoMaximo20PorRonda() {
        pendente(0);

        job.processar();

        verify(repositorio).pendentesDeEmail(eq(AGORA), argThat(p -> p.getPageSize() == 20));
    }

    @Test
    void naoGravaOAvisoInteiro() {
        pendente(0);
        when(envio.enviar(any())).thenReturn(true);

        job.processar();

        // Gravar a entidade inteira desfaria uma leitura feita durante o envio (lida_em voltava a NULL).
        verify(repositorio, never()).save(any());
    }

    @Test
    void desligadoLimpaAFila() {
        when(envio.ligado()).thenReturn(false);

        job.processar();

        verify(repositorio).descartarPendentes();
        verify(repositorio, never()).pendentesDeEmail(any(), any());
    }

    @Test
    void erroAMontarUmEmailNaoParaOsOutros() {
        Notificacao a = new Notificacao();
        a.setId(1L);
        a.setEmailEstado(EstadoEmail.PENDENTE);
        Notificacao b = new Notificacao();
        b.setId(2L);
        b.setEmailEstado(EstadoEmail.PENDENTE);
        when(repositorio.pendentesDeEmail(eq(AGORA), any())).thenReturn(List.of(a, b));
        when(modelo.aviso(a)).thenThrow(new IllegalStateException("sem destinatário"));
        when(modelo.aviso(b)).thenReturn(new Email("b@x.ao", "T", "t", "h"));
        when(envio.enviar(any())).thenReturn(true);

        job.processar();

        verify(repositorio).registarEmail(eq(1L), eq(EstadoEmail.PENDENTE), eq((short) 1), any());
        verify(repositorio).registarEmail(2L, EstadoEmail.ENVIADO, (short) 0, null);
    }

    @Test
    void emailQueEsgotaTentativasRegistaFalha() {
        pendente(2);

        job.processar();

        verify(falhas).registar(TipoFalha.EMAIL, "notificacao:1", "Email para ana@x.ao: Registo devolvido",
                "O email não foi entregue após 3 tentativas.");
    }

    @Test
    void emailQueAindaVaiRepetirNaoRegista() {
        pendente(1);

        job.processar();

        verifyNoInteractions(falhas);
    }

    @Test
    void avisoDeFalhaQueNaoSegueNaoGeraNovaFalha() {
        pendente(2).setTipo(TipoNotificacao.FALHA_SISTEMA);

        job.processar();

        verify(repositorio).registarEmail(1L, EstadoEmail.FALHOU, (short) 3, null);
        verifyNoInteractions(falhas);
    }

    private static EmailEspecial especial(java.util.function.Function<Notificacao, Email> montar) {
        return new EmailEspecial() {
            @Override
            public boolean trata(TipoNotificacao tipo) {
                return tipo == TipoNotificacao.RELATORIO_SEMANAL;
            }

            @Override
            public Email montar(Notificacao n) {
                return montar.apply(n);
            }
        };
    }

    @Test
    void usaOEmailEspecial() {
        Email doEspecial = new Email("rh@x.ao", "Relatório semanal", "t", "h");
        job = new FilaEmailJob(repositorio, envio, modelo, falhas, Clock.fixed(AGORA, ZoneOffset.UTC), List.of(especial(n -> doEspecial)));
        Notificacao n = pendente(0);
        n.setTipo(TipoNotificacao.RELATORIO_SEMANAL);
        when(envio.enviar(doEspecial)).thenReturn(true);

        job.processar();

        verify(envio).enviar(doEspecial);
        verify(modelo, never()).aviso(any());
        verify(repositorio).registarEmail(1L, EstadoEmail.ENVIADO, (short) 0, null);
    }

    @Test
    void falhaAMontarContaComoTentativa() {
        job = new FilaEmailJob(repositorio, envio, modelo, falhas, Clock.fixed(AGORA, ZoneOffset.UTC),
                List.of(especial(n -> { throw new IllegalStateException("Empresa não encontrada."); })));
        Notificacao relatorio = new Notificacao();
        relatorio.setId(1L);
        relatorio.setEmailEstado(EstadoEmail.PENDENTE);
        relatorio.setTipo(TipoNotificacao.RELATORIO_SEMANAL);
        relatorio.setTitulo("Relatório semanal enviado");
        relatorio.setDestinatario(usuario(9, "rh@x.ao", "EMPRESA"));
        Notificacao outro = new Notificacao();
        outro.setId(2L);
        outro.setEmailEstado(EstadoEmail.PENDENTE);
        outro.setTipo(TipoNotificacao.REGISTO_DEVOLVIDO);
        outro.setTitulo("Registo devolvido");
        outro.setDestinatario(usuario(10, "ana@x.ao", "ESTUDANTE"));
        when(repositorio.pendentesDeEmail(eq(AGORA), any())).thenReturn(List.of(relatorio, outro));
        when(envio.enviar(any())).thenReturn(true);

        job.processar();

        verify(repositorio).registarEmail(1L, EstadoEmail.PENDENTE, (short) 1, AGORA.plus(Duration.ofMinutes(1)));
        verify(repositorio).registarEmail(2L, EstadoEmail.ENVIADO, (short) 0, null);
    }
}
