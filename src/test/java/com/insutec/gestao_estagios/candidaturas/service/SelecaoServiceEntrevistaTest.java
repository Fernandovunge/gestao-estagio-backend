package com.insutec.gestao_estagios.candidaturas.service;

import static org.mockito.Mockito.mock;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.candidaturas.eventos.CandidaturaMudou;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.candidaturas.CandidaturasProperties;
import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.dto.DecisaoRequest;
import com.insutec.gestao_estagios.candidaturas.dto.EntrevistaRequest;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.entity.FormatoEntrevista;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.OffsetDateTime;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.candidaturas.service.Cenario.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class SelecaoServiceEntrevistaTest {

    @Mock private ApplicationEventPublisher eventos;
    @Mock private CandidaturaRepository candidaturaRepository;
    @Mock private EmpresaAtual empresaAtual;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ContaService contaService;

    private SelecaoService servico;
    private final Authentication rh = autenticacao(20, "EMPRESA");

    @BeforeEach
    void preparar() {
        UsuarioAtual usuarioAtual = new UsuarioAtual(usuarioRepository);
        AcessoCandidatura acesso = new AcessoCandidatura(candidaturaRepository, empresaAtual, usuarioAtual, contaService);
        servico = new SelecaoService(acesso, candidaturaRepository, usuarioAtual, new CandidaturaMapper(mock(EstagioRepository.class)),
                new CandidaturasProperties(), new EncerramentoCandidaturas(candidaturaRepository, eventos), eventos);
        lenient().when(empresaAtual.obter(rh)).thenReturn(empresa(3));
        lenient().when(usuarioRepository.findById(20L)).thenReturn(Optional.of(usuario(20, "rh@x.ao", "EMPRESA")));
        lenient().when(candidaturaRepository.save(any(Candidatura.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private Candidatura existente(EstadoCandidatura estado, long empresaId) {
        Candidatura c = candidatura(1, vaga(5, empresa(empresaId), 1), estudante(10), estado);
        lenient().when(candidaturaRepository.findById(1L)).thenReturn(Optional.of(c));
        return c;
    }

    private static EntrevistaRequest presencial(OffsetDateTime quando, String local) {
        return new EntrevistaRequest(quando, FormatoEntrevista.PRESENCIAL, local, null, "Traga o BI.");
    }

    private static OffsetDateTime amanha() {
        return OffsetDateTime.now().plusDays(1);
    }

    @Test
    void marcarEntrevistaPassaAEmEntrevista() {
        Candidatura c = existente(EstadoCandidatura.SUBMETIDA, 3);

        CandidaturaResponse r = servico.marcarEntrevista(1L, presencial(amanha(), " Sede, Luanda "), rh);

        assertThat(r.estado()).isEqualTo(EstadoCandidatura.EM_ENTREVISTA);
        assertThat(r.entrevista().local()).isEqualTo("Sede, Luanda");
        assertThat(r.entrevista().notas()).isEqualTo("Traga o BI.");
        assertThat(c.getHistorico().getLast().getAutor().getId()).isEqualTo(20L);
    }

    @Test
    void reagendarMantemEstadoEAcrescentaHistorico() {
        Candidatura c = existente(EstadoCandidatura.SUBMETIDA, 3);
        servico.marcarEntrevista(1L, presencial(amanha(), "Sede"), rh);
        OffsetDateTime novaData = amanha().plusDays(2);

        CandidaturaResponse r = servico.marcarEntrevista(1L,
                new EntrevistaRequest(novaData, FormatoEntrevista.ONLINE, null, "https://meet.x/abc", null), rh);

        assertThat(r.estado()).isEqualTo(EstadoCandidatura.EM_ENTREVISTA);
        assertThat(r.entrevista().formato()).isEqualTo(FormatoEntrevista.ONLINE);
        assertThat(r.entrevista().dataHora()).isEqualTo(novaData.toInstant());
        assertThat(c.getHistorico().getLast().getObservacao()).isEqualTo("Entrevista reagendada.");
    }

    @Test
    void entrevistaNoPassadoLanca422() {
        existente(EstadoCandidatura.SUBMETIDA, 3);

        assertThatThrownBy(() -> servico.marcarEntrevista(1L, presencial(OffsetDateTime.now().minusHours(1), "Sede"), rh))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("A entrevista tem de ser marcada para uma data futura.");
    }

    @Test
    void presencialSemLocalLanca422() {
        existente(EstadoCandidatura.SUBMETIDA, 3);

        assertThatThrownBy(() -> servico.marcarEntrevista(1L, presencial(amanha(), " "), rh))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Indique o local da entrevista presencial.");
    }

    @Test
    void onlineSemLinkOuComHttpLanca422() {
        existente(EstadoCandidatura.SUBMETIDA, 3);

        for (String link : new String[]{null, "http://meet.x/abc"}) {
            assertThatThrownBy(() -> servico.marcarEntrevista(1L,
                    new EntrevistaRequest(amanha(), FormatoEntrevista.ONLINE, null, link, null), rh))
                    .isInstanceOf(RegraNegocioException.class)
                    .hasMessage("Indique um link https:// para a entrevista online.");
        }
    }

    @Test
    void marcarEntrevistaDeReprovadaLanca422() {
        existente(EstadoCandidatura.REPROVADA, 3);

        assertThatThrownBy(() -> servico.marcarEntrevista(1L, presencial(amanha(), "Sede"), rh))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Não é possível marcar a entrevista de uma candidatura no estado REPROVADA.");
    }

    @Test
    void empresaDeOutraVagaRecebe404() {
        existente(EstadoCandidatura.SUBMETIDA, 99);

        assertThatThrownBy(() -> servico.marcarEntrevista(1L, presencial(amanha(), "Sede"), rh))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Candidatura não encontrada.");
    }

    @Test
    void naoSelecionarGuardaObservacoesInternas() {
        Candidatura c = existente(EstadoCandidatura.SUBMETIDA, 3);

        CandidaturaResponse r = servico.naoSelecionar(1L, new DecisaoRequest("  Perfil muito júnior. "), rh);

        assertThat(r.estado()).isEqualTo(EstadoCandidatura.NAO_SELECIONADA);
        assertThat(r.observacoesInternas()).isEqualTo("Perfil muito júnior.");
        assertThat(c.getHistorico().getLast().getObservacao()).isEqualTo("Perfil muito júnior.");
    }

    @Test
    void reprovarDepoisDaEntrevista() {
        existente(EstadoCandidatura.EM_ENTREVISTA, 3);

        assertThat(servico.reprovar(1L, new DecisaoRequest(null), rh).estado())
                .isEqualTo(EstadoCandidatura.REPROVADA);
    }

    @Test
    void reprovarDeSubmetidaLanca422() {
        existente(EstadoCandidatura.SUBMETIDA, 3);

        assertThatThrownBy(() -> servico.reprovar(1L, new DecisaoRequest(null), rh))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Não é possível reprovar uma candidatura no estado SUBMETIDA.");
    }

    @Test
    void marcarEntrevistaPublicaEvento() {
        existente(EstadoCandidatura.SUBMETIDA, 3);

        servico.marcarEntrevista(1L, presencial(amanha(), "Sede"), rh);

        verify(eventos).publishEvent(new CandidaturaMudou(1L, EstadoCandidatura.EM_ENTREVISTA, 20L));
    }

    @Test
    void reagendarTambemPublicaEvento() {
        existente(EstadoCandidatura.EM_ENTREVISTA, 3);

        servico.marcarEntrevista(1L, presencial(amanha(), "Sede"), rh);

        verify(eventos).publishEvent(new CandidaturaMudou(1L, EstadoCandidatura.EM_ENTREVISTA, 20L));
    }

    @Test
    void naoSelecionarPublicaEvento() {
        existente(EstadoCandidatura.SUBMETIDA, 3);

        servico.naoSelecionar(1L, new DecisaoRequest(null), rh);

        verify(eventos).publishEvent(new CandidaturaMudou(1L, EstadoCandidatura.NAO_SELECIONADA, 20L));
    }
}
