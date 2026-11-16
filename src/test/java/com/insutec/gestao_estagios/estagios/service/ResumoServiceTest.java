package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.repository.DiaEspecialRepository;
import com.insutec.gestao_estagios.estagios.repository.ObservacaoRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.LocalDate;
import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ResumoServiceTest {

    @Mock private AcessoEstagio acesso;
    @Mock private RegistoDiarioRepository registoRepository;
    @Mock private DiaEspecialRepository diaRepository;
    @Mock private AtividadeRepository atividadeRepository;
    @Mock private ObservacaoRepository observacaoRepository;

    private ResumoService servico() {
        return new ResumoService(acesso, registoRepository, diaRepository, atividadeRepository, observacaoRepository,
                new EstagiosProperties(), relogio("2026-11-04T10:00:00Z"));
    }

    @Test
    void usaOsDadosDoEstagio() {
        Authentication aluno = autenticacao(10, "ESTUDANTE");
        when(acesso.paraLeitura(1L, aluno)).thenReturn(estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29)));
        when(registoRepository.findByEstagio_Id(1L)).thenReturn(List.of());
        when(diaRepository.findByEstagio_IdOrderByData(1L)).thenReturn(List.of());
        when(atividadeRepository.findByEstagio_IdOrderByPrazoAscOrdemAsc(1L)).thenReturn(List.of());
        when(observacaoRepository.countByEstagio_Id(1L)).thenReturn(3L);

        var r = servico().resumo(1L, aluno);

        assertThat(r.diasPrevistos()).isEqualTo(3);
        assertThat(r.observacoes()).isEqualTo(3);
    }

    @Test
    void supervisorDeOutroEstagio404() {
        Authentication outro = autenticacao(21, "SUPERVISOR");
        when(acesso.paraLeitura(1L, outro)).thenThrow(new RecursoNaoEncontradoException("Estágio não encontrado."));
        assertThatThrownBy(() -> servico().resumo(1L, outro)).isInstanceOf(RecursoNaoEncontradoException.class);
    }
}
