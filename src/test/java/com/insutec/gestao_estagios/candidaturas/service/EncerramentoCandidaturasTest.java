package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.candidaturas.eventos.CandidaturaMudou;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.entity.OrigemTransicao;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.candidaturas.service.Cenario.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EncerramentoCandidaturasTest {

    @Mock private ApplicationEventPublisher eventos;
    @Mock private CandidaturaRepository candidaturaRepository;
    @InjectMocks private EncerramentoCandidaturas encerramento;

    private final Estudante estudante = estudante(10);
    private final Vaga vagaA = vaga(5, empresa(3), 1);
    private final Vaga vagaB = vaga(6, empresa(4), 1);

    @Test
    void retirarOutrasPassaAsAtivasDoEstudanteARetiradaPeloSistema() {
        Candidatura confirmada = candidatura(1, vagaA, estudante, EstadoCandidatura.APROVADA);
        confirmada.mudarPara(EstadoCandidatura.CONFIRMADA, "x", OrigemTransicao.ESTUDANTE, null, null);
        Candidatura outra = candidatura(2, vagaB, estudante, EstadoCandidatura.EM_ENTREVISTA);
        when(candidaturaRepository.findByEstudante_IdAndEstadoIn(10L, EstadoCandidatura.ATIVOS))
                .thenReturn(new ArrayList<>(List.of(outra)));

        encerramento.retirarOutras(confirmada);

        assertThat(outra.getEstado()).isEqualTo(EstadoCandidatura.RETIRADA);
        assertThat(outra.getHistorico().getLast().getOrigem()).isEqualTo(OrigemTransicao.SISTEMA);
        assertThat(outra.getHistorico().getLast().getObservacao())
                .isEqualTo("Retirada automaticamente: o estudante confirmou outro estágio.");
        assertThat(confirmada.getEstado()).isEqualTo(EstadoCandidatura.CONFIRMADA);
    }

    @Test
    void encerrarAtivasDaVaga() {
        Candidatura a = candidatura(2, vagaA, estudante(11), EstadoCandidatura.SUBMETIDA);
        Candidatura b = candidatura(3, vagaA, estudante(12), EstadoCandidatura.APROVADA);
        when(candidaturaRepository.findByVaga_IdAndEstadoIn(5L, EstadoCandidatura.ATIVOS)).thenReturn(List.of(a, b));

        encerramento.encerrarAtivasDaVaga(5L, "motivo");

        assertThat(a.getEstado()).isEqualTo(EstadoCandidatura.ENCERRADA);
        assertThat(b.getEstado()).isEqualTo(EstadoCandidatura.ENCERRADA);
    }

    @Test
    void expirarOfertasVencidasSoAsAprovadasComPrazoPassado() {
        Instant agora = Instant.now();
        Candidatura vencida = candidatura(2, vagaA, estudante, EstadoCandidatura.APROVADA);
        vencida.setPrazoResposta(agora.minusSeconds(1));
        when(candidaturaRepository.findByEstadoAndPrazoRespostaBefore(EstadoCandidatura.APROVADA, agora))
                .thenReturn(List.of(vencida));

        assertThat(encerramento.expirarOfertasVencidas(agora)).isEqualTo(1);
        assertThat(vencida.getEstado()).isEqualTo(EstadoCandidatura.EXPIRADA);
        assertThat(vencida.getHistorico().getLast().getObservacao())
                .isEqualTo("Expirada automaticamente: o prazo de resposta terminou.");
    }

    @Test
    void expirarSeVencidaIgnoraPrazoFuturo() {
        Candidatura c = candidatura(2, vagaA, estudante, EstadoCandidatura.APROVADA);
        c.setPrazoResposta(Instant.now().plusSeconds(60));

        assertThat(encerramento.expirarSeVencida(c, Instant.now())).isFalse();
        assertThat(c.getEstado()).isEqualTo(EstadoCandidatura.APROVADA);
    }

    @Test
    void expirarEmNovaTransacaoMudaAPersistida() {
        Candidatura c = candidatura(2, vagaA, estudante, EstadoCandidatura.APROVADA);
        c.setPrazoResposta(Instant.now().minusSeconds(60));
        when(candidaturaRepository.findById(2L)).thenReturn(Optional.of(c));

        encerramento.expirarEmNovaTransacao(2L);

        assertThat(c.getEstado()).isEqualTo(EstadoCandidatura.EXPIRADA);
    }

    @Test
    void expirarPublicaEventoDoSistema() {
        Candidatura c = candidatura(2, vagaA, estudante, EstadoCandidatura.APROVADA);
        c.setPrazoResposta(Instant.now().minusSeconds(60));

        encerramento.expirarSeVencida(c, Instant.now());

        verify(eventos).publishEvent(new CandidaturaMudou(2L, EstadoCandidatura.EXPIRADA, null));
    }
}
