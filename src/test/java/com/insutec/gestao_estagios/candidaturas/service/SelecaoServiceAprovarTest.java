package com.insutec.gestao_estagios.candidaturas.service;

import static org.mockito.Mockito.mock;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.candidaturas.eventos.CandidaturaMudou;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.candidaturas.CandidaturasProperties;
import com.insutec.gestao_estagios.candidaturas.dto.AprovarRequest;
import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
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
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.candidaturas.service.Cenario.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.argThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SelecaoServiceAprovarTest {

    @Mock private ApplicationEventPublisher eventos;
    @Mock private CandidaturaRepository candidaturaRepository;
    @Mock private EmpresaAtual empresaAtual;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ContaService contaService;

    private SelecaoService servico;
    private final Authentication rh = autenticacao(20, "EMPRESA");
    private Candidatura candidatura;

    @BeforeEach
    void preparar() {
        UsuarioAtual usuarioAtual = new UsuarioAtual(usuarioRepository);
        servico = new SelecaoService(new AcessoCandidatura(candidaturaRepository, empresaAtual, usuarioAtual, contaService),
                candidaturaRepository, usuarioAtual, new CandidaturaMapper(mock(EstagioRepository.class)), new CandidaturasProperties(),
                new EncerramentoCandidaturas(candidaturaRepository, eventos), eventos);
        lenient().when(empresaAtual.obter(rh)).thenReturn(empresa(3));
        lenient().when(usuarioRepository.findById(20L)).thenReturn(Optional.of(usuario(20, "rh@x.ao", "EMPRESA")));
        lenient().when(candidaturaRepository.save(any(Candidatura.class))).thenAnswer(inv -> inv.getArgument(0));
        candidatura = candidatura(1, vaga(5, empresa(3), 2), estudante(10), EstadoCandidatura.EM_ENTREVISTA);
        lenient().when(candidaturaRepository.findById(1L)).thenReturn(Optional.of(candidatura));
    }

    private static Instant fimDoDia(LocalDate dia) {
        return dia.atTime(23, 59, 59).atZone(LUANDA).toInstant();
    }

    private CandidaturaResponse aprovar(LocalDate prazo) {
        return servico.aprovar(1L, new AprovarRequest(prazo, " Excelente entrevista. "), rh);
    }

    @Test
    void aprovarSemPrazoUsaCincoDias() {
        CandidaturaResponse r = aprovar(null);

        assertThat(r.estado()).isEqualTo(EstadoCandidatura.APROVADA);
        assertThat(r.prazoResposta()).isEqualTo(fimDoDia(LocalDate.now(LUANDA).plusDays(5)));
        assertThat(r.observacoesInternas()).isEqualTo("Excelente entrevista.");
    }

    @Test
    void aprovarComPrazoDaEmpresa() {
        LocalDate prazo = LocalDate.now(LUANDA).plusDays(12);

        assertThat(aprovar(prazo).prazoResposta()).isEqualTo(fimDoDia(prazo));
    }

    @Test
    void prazoNoPassadoOuAlemDeTrintaDiasLanca422() {
        LocalDate hoje = LocalDate.now(LUANDA);
        for (LocalDate prazo : new LocalDate[]{hoje.minusDays(1), hoje.plusDays(31)}) {
            assertThatThrownBy(() -> aprovar(prazo))
                    .isInstanceOf(RegraNegocioException.class)
                    .hasMessage("O prazo de resposta deve estar entre hoje e 30 dias.");
        }
    }

    @Test
    void prazoHojeETrintaDiasSaoAceites() {
        assertThatCode(() -> aprovar(LocalDate.now(LUANDA).plusDays(30))).doesNotThrowAnyException();
        candidatura = candidatura(1, vaga(5, empresa(3), 2), estudante(10), EstadoCandidatura.EM_ENTREVISTA);
        when(candidaturaRepository.findById(1L)).thenReturn(Optional.of(candidatura));
        assertThatCode(() -> aprovar(LocalDate.now(LUANDA))).doesNotThrowAnyException();
    }

    @Test
    void semLugaresContandoOfertasPendentesLanca422() {
        // 2 lugares: 1 confirmada + 1 oferta pendente
        when(candidaturaRepository.countByVaga_IdAndEstadoIn(5L,
                EnumSet.of(EstadoCandidatura.CONFIRMADA, EstadoCandidatura.APROVADA))).thenReturn(2L);

        assertThatThrownBy(() -> aprovar(null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Não há lugares disponíveis nesta vaga para mais ofertas.");
        assertThat(candidatura.getEstado()).isEqualTo(EstadoCandidatura.EM_ENTREVISTA);
    }

    @Test
    void aprovarDeSubmetidaLanca422() {
        candidatura = candidatura(1, vaga(5, empresa(3), 2), estudante(10), EstadoCandidatura.SUBMETIDA);
        when(candidaturaRepository.findById(1L)).thenReturn(Optional.of(candidatura));

        assertThatThrownBy(() -> aprovar(null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Não é possível aprovar uma candidatura no estado SUBMETIDA.");
    }

    @Test
    void ofertaVencidaExpiraAntesDeContarLugares() {
        // 1 lugar ocupado por uma oferta cujo prazo já passou (a tarefa de hora a hora ainda não correu)
        Candidatura vencida = candidatura(2, candidatura.getVaga(), estudante(11), EstadoCandidatura.APROVADA);
        vencida.setPrazoResposta(Instant.now().minusSeconds(60));
        when(candidaturaRepository.findByVaga_IdAndEstadoIn(5L, EnumSet.of(EstadoCandidatura.APROVADA)))
                .thenReturn(List.of(vencida));

        servico.aprovar(1L, new AprovarRequest(null, null), rh);

        assertThat(vencida.getEstado()).isEqualTo(EstadoCandidatura.EXPIRADA);
        assertThat(candidatura.getEstado()).isEqualTo(EstadoCandidatura.APROVADA);
    }

    @Test
    void aprovarPublicaEvento() {
        aprovar(null);

        verify(eventos).publishEvent(org.mockito.ArgumentMatchers.<Object>argThat(e -> e instanceof CandidaturaMudou m
                && m.estado() == EstadoCandidatura.APROVADA && Long.valueOf(20L).equals(m.autorId())));
    }
}
