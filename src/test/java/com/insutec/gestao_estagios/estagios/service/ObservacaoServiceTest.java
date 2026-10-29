package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.ObservacaoRequest;
import com.insutec.gestao_estagios.estagios.dto.ObservacaoResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.Observacao;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.estagios.repository.ObservacaoRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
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
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ObservacaoServiceTest {

    @Mock private AcessoEstagio acesso;
    @Mock private ObservacaoRepository observacaoRepository;
    @Mock private RegistoDiarioRepository registoRepository;
    @Mock private UsuarioAtual usuarioAtual;

    private final Authentication ori = autenticacao(30, "ORIENTADOR");
    private final Usuario orientador = usuario(30, "ori@x.ao", "ORIENTADOR");
    private Estagio estagio;

    @BeforeEach
    void preparar() {
        estagio = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        lenient().when(acesso.doOrientador(1L, ori)).thenReturn(estagio);
        lenient().when(usuarioAtual.usuario(ori)).thenReturn(orientador);
        lenient().when(usuarioAtual.id(ori)).thenReturn(30L);
        lenient().when(observacaoRepository.save(any(Observacao.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private ObservacaoService em(String instante) {
        return new ObservacaoService(acesso, observacaoRepository, registoRepository, usuarioAtual,
                new EstagiosProperties(), relogio(instante));
    }

    private RegistoDiario registo(long id, Estagio e) {
        RegistoDiario r = new RegistoDiario();
        r.setId(id);
        r.setEstagio(e);
        return r;
    }

    private Observacao existente() {
        Observacao o = new Observacao();
        o.setId(8L);
        o.setEstagio(estagio);
        o.setAutor(orientador);
        o.setTexto("Bom começo.");
        o.setCriadoEm(Instant.parse("2026-11-10T10:00:00Z"));
        when(observacaoRepository.findById(8L)).thenReturn(Optional.of(o));
        return o;
    }

    @Test
    void orientadorObservaEstagioERegisto() {
        ObservacaoResponse geral = em("2026-11-10T10:00:00Z").criar(1L, new ObservacaoRequest("  Bom começo.  ", null), ori);
        assertThat(geral.texto()).isEqualTo("Bom começo.");
        assertThat(geral.registoId()).isNull();
        assertThat(geral.podeAlterarAte()).isEqualTo(Instant.parse("2026-11-11T10:00:00Z"));

        when(registoRepository.findById(5L)).thenReturn(Optional.of(registo(5, estagio)));
        ObservacaoResponse doDia = em("2026-11-10T10:00:00Z").criar(1L, new ObservacaoRequest("Detalhe bom.", 5L), ori);
        assertThat(doDia.registoId()).isEqualTo(5L);
    }

    @Test
    void registoDeOutroEstagio404() {
        when(registoRepository.findById(5L))
                .thenReturn(Optional.of(registo(5, estagioEmCurso(2, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29)))));
        assertThatThrownBy(() -> em("2026-11-10T10:00:00Z").criar(1L, new ObservacaoRequest("Texto.", 5L), ori))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Registo não encontrado.");
    }

    @Test
    void editarAte24h() {
        Observacao o = existente();
        em("2026-11-11T09:59:59Z").editar(8L, new ObservacaoRequest("Corrigido.", null), ori);
        assertThat(o.getTexto()).isEqualTo("Corrigido.");
        assertThat(o.getEditadoEm()).isEqualTo(Instant.parse("2026-11-11T09:59:59Z"));

        assertThatThrownBy(() -> em("2026-11-11T10:00:00Z").editar(8L, new ObservacaoRequest("Outra vez.", null), ori))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Só pode alterar as suas observações nas primeiras 24 horas.");
        assertThatThrownBy(() -> em("2026-11-11T10:00:00Z").apagar(8L, ori))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void apagarDentroDoPrazo() {
        Observacao o = existente();
        em("2026-11-10T12:00:00Z").apagar(8L, ori);
        verify(observacaoRepository).delete(o);
    }

    @Test
    void outroOrientadorNaoEdita() {
        existente();
        Authentication outro = autenticacao(31, "ORIENTADOR");
        when(usuarioAtual.id(outro)).thenReturn(31L);
        assertThatThrownBy(() -> em("2026-11-10T12:00:00Z").editar(8L, new ObservacaoRequest("Texto.", null), outro))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Observação não encontrada.");
    }

    @Test
    void observaEstagioConcluido() {
        estagio.setEstado(EstadoEstagio.CONCLUIDO);
        em("2027-02-10T10:00:00Z").criar(1L, new ObservacaoRequest("Parecer final positivo.", null), ori);
    }

    @Test
    void estudanteLeObservacoes() {
        Authentication aluno = autenticacao(10, "ESTUDANTE");
        when(acesso.paraLeitura(1L, aluno)).thenReturn(estagio);
        Observacao o = new Observacao();
        o.setId(8L);
        o.setEstagio(estagio);
        o.setAutor(orientador);
        o.setTexto("Bom começo.");
        o.setCriadoEm(Instant.parse("2026-11-10T10:00:00Z"));
        when(observacaoRepository.findByEstagio_IdOrderByCriadoEmDesc(1L)).thenReturn(List.of(o));

        assertThat(em("2026-11-12T10:00:00Z").listar(1L, null, aluno)).extracting(ObservacaoResponse::texto)
                .containsExactly("Bom começo.");
    }
}
