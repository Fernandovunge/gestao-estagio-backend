package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.DiaEspecialRequest;
import com.insutec.gestao_estagios.estagios.entity.DiaEspecial;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.estagios.entity.TipoDiaEspecial;
import com.insutec.gestao_estagios.estagios.repository.DiaEspecialRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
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

import java.time.LocalDate;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estagioEmCurso;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DiaEspecialServiceTest {

    @Mock private AcessoEstagio acesso;
    @Mock private DiaEspecialRepository diaRepository;
    @Mock private RegistoDiarioRepository registoRepository;
    @Mock private UsuarioAtual usuarioAtual;

    private DiaEspecialService servico;
    private Estagio estagio;
    private final Authentication sup = autenticacao(20, "SUPERVISOR");
    private static final LocalDate NATAL = LocalDate.of(2026, 12, 25);

    @BeforeEach
    void preparar() {
        servico = new DiaEspecialService(acesso, diaRepository, registoRepository, usuarioAtual,
                org.mockito.Mockito.mock(RecalculoPrazos.class), relogio("2026-11-10T10:00:00Z"));
        estagio = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        lenient().when(acesso.doAcompanhante(1L, sup)).thenReturn(estagio);
        lenient().when(diaRepository.findByEstagio_IdAndData(anyLong(), any())).thenReturn(Optional.empty());
        lenient().when(registoRepository.findByEstagio_IdAndData(anyLong(), any())).thenReturn(Optional.empty());
        lenient().when(diaRepository.saveAndFlush(any(DiaEspecial.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(usuarioAtual.usuario(any())).thenReturn(usuario(20, "sup@x.ao", "SUPERVISOR"));
    }

    private static DiaEspecialRequest feriado(LocalDate data) {
        return new DiaEspecialRequest(data, TipoDiaEspecial.FERIADO_DISPENSA, "Natal");
    }

    private static void falha(Runnable r, Class<? extends RuntimeException> tipo, String mensagem) {
        assertThatThrownBy(r::run).isInstanceOf(tipo).hasMessage(mensagem);
    }

    @Test
    void marcaFeriadoFuturo() {
        var r = servico.marcar(1L, feriado(NATAL), sup);
        assertThat(r.data()).isEqualTo(NATAL);
        assertThat(r.tipo()).isEqualTo(TipoDiaEspecial.FERIADO_DISPENSA);
        assertThat(r.nota()).isEqualTo("Natal");
    }

    @Test
    void foraDoPeriodoRecusado() {
        falha(() -> servico.marcar(1L, feriado(LocalDate.of(2027, 2, 1)), sup),
                RegraNegocioException.class, "A data está fora do período do estágio.");
        falha(() -> servico.marcar(1L, feriado(LocalDate.of(2026, 11, 1)), sup),
                RegraNegocioException.class, "A data está fora do período do estágio.");
    }

    @Test
    void emPreparacaoUsaADataDeInicio() {
        estagio.setEstado(EstadoEstagio.EM_PREPARACAO);
        estagio.setInicioEfetivo(null);
        servico.marcar(1L, feriado(LocalDate.of(2026, 11, 2)), sup);
    }

    @Test
    void diaRepetido409() {
        when(diaRepository.findByEstagio_IdAndData(1L, NATAL)).thenReturn(Optional.of(new DiaEspecial()));
        falha(() -> servico.marcar(1L, feriado(NATAL), sup), RecursoDuplicadoException.class, "Este dia já está marcado.");
    }

    @Test
    void diaComRegistoRecusado() {
        RegistoDiario r = new RegistoDiario();
        r.setEstado(EstadoRegisto.SUBMETIDO);
        when(registoRepository.findByEstagio_IdAndData(1L, LocalDate.of(2026, 11, 5))).thenReturn(Optional.of(r));
        falha(() -> servico.marcar(1L, feriado(LocalDate.of(2026, 11, 5)), sup),
                RegraNegocioException.class, "Este dia já tem um registo.");
    }

    @Test
    void apagarEmEstagioTerminadoRecusado() {
        DiaEspecial d = new DiaEspecial();
        d.setId(4L);
        d.setEstagio(estagio);
        when(diaRepository.findById(4L)).thenReturn(Optional.of(d));
        estagio.setEstado(EstadoEstagio.CONCLUIDO);

        falha(() -> servico.apagar(4L, sup), RegraNegocioException.class, "O estágio já terminou.");
        verify(diaRepository, never()).delete(any());

        estagio.setEstado(EstadoEstagio.EM_CURSO);
        servico.apagar(4L, sup);
        verify(diaRepository).delete(d);
    }

    @Test
    void orientadorNaoMarca() {
        Authentication ori = autenticacao(30, "ORIENTADOR");
        when(acesso.doAcompanhante(1L, ori)).thenThrow(new RecursoNaoEncontradoException("Estágio não encontrado."));
        assertThatThrownBy(() -> servico.marcar(1L, feriado(NATAL), ori)).isInstanceOf(RecursoNaoEncontradoException.class);
    }
}
