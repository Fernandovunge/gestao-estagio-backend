package com.insutec.gestao_estagios.externos.service;

import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.externos.eventos.PedidoExternoMudou;
import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.HorarioEstagio;
import com.insutec.gestao_estagios.estagios.dto.LocalRequest;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.service.PreparacaoEstagio;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.service.EstudanteAtual;
import com.insutec.gestao_estagios.externos.dto.PedidoExternoRequest;
import com.insutec.gestao_estagios.externos.dto.PedidoExternoResponse;
import com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno;
import com.insutec.gestao_estagios.externos.entity.PedidoEstagioExterno;
import com.insutec.gestao_estagios.externos.repository.PedidoEstagioExternoRepository;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estudante;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PedidoExternoServiceTest {

    @Mock private ApplicationEventPublisher eventos;
    @Mock private PedidoEstagioExternoRepository repositorio;
    @Mock private EstudanteAtual estudanteAtual;
    @Mock private EstagioRepository estagioRepository;
    @Mock private ArmazenamentoFicheiros armazenamento;

    private PedidoExternoService servico;
    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private final MockMultipartFile comprovativo =
            new MockMultipartFile("comprovativo", "declaracao.pdf", "application/pdf", com.insutec.gestao_estagios.apoio.PdfDeTeste.VALIDO);
    private Estudante estudante;

    @BeforeEach
    void preparar() {
        servico = new PedidoExternoService(repositorio, estudanteAtual, estagioRepository, armazenamento,
                new PreparacaoEstagio(new EstagiosProperties(), new AvaliacaoProperties()), relogio("2026-11-01T10:00:00Z"), eventos);
        estudante = estudante(10);
        lenient().when(estudanteAtual.obter(aluno)).thenReturn(estudante);
        lenient().when(repositorio.save(any(PedidoEstagioExterno.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(repositorio.saveAndFlush(any(PedidoEstagioExterno.class))).thenAnswer(inv -> inv.getArgument(0));
        Ficheiro f = new Ficheiro();
        f.setId(7L);
        f.setNomeOriginal("declaracao.pdf");
        f.setTamanhoBytes(8L);
        lenient().when(armazenamento.guardarPdf(any(), eq("externos"), any())).thenReturn(f);
    }

    /** Seg–sex 09:00–17:00 com 1 h de pausa, presencial, fevereiro a abril de 2027 (bem acima das 80 h). */
    static HorarioEstagio horario(LocalDate fim, Modalidade modalidade, LocalRequest local) {
        return new HorarioEstagio(LocalDate.of(2027, 2, 1), fim,
                List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                LocalTime.of(9, 0), LocalTime.of(17, 0), 60, modalidade, null, local);
    }

    static PedidoExternoRequest pedido(HorarioEstagio h) {
        return new PedidoExternoRequest("Família & Filhos, Lda", " 5417 000 999 ", "rh@familia.ao", "Luanda",
                "Comércio", "PRIVADA", "Maria Lopes", "Diretora", h);
    }

    static final LocalRequest LOCAL = new LocalRequest(-8.81, 13.23, 300);

    @Test
    void criarGuardaPendenteComComprovativo() {
        PedidoExternoResponse r = servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL)), comprovativo, aluno);

        assertThat(r.estado()).isEqualTo(EstadoPedidoExterno.PENDENTE);
        assertThat(r.empresaNif()).isEqualTo("5417000999");
        assertThat(r.comprovativo().id()).isEqualTo(7L);
        assertThat(r.horaEntrada()).isEqualTo(LocalTime.of(9, 0));
        org.mockito.Mockito.verify(eventos).publishEvent(org.mockito.ArgumentMatchers.<Object>argThat(ev -> ev instanceof PedidoExternoMudou));
    }

    @Test
    void segundoPendenteDa422() {
        when(repositorio.existsByEstudante_IdAndEstadoIn(eq(10L), anyCollection())).thenReturn(true);
        assertThatThrownBy(() -> servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL)), comprovativo, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Já tem um pedido por decidir.");
        verify(armazenamento, never()).guardarPdf(any(), any(), any());
    }

    @Test
    void comEstagioDa422() {
        when(estagioRepository.existsByEstudante_IdAndEstadoNot(10L, EstadoEstagio.INTERROMPIDO)).thenReturn(true);
        assertThatThrownBy(() -> servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL)), comprovativo, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Já tem um estágio.");
    }

    @Test
    void horarioAbaixoDas80HorasDa422() {
        // 01/02 a 10/02/2027: 8 dias úteis × 7 h = 56 h.
        assertThatThrownBy(() -> servico.criar(pedido(horario(LocalDate.of(2027, 2, 10), Modalidade.PRESENCIAL, LOCAL)), comprovativo, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O estágio prevê 56 horas; o mínimo é 80.");
    }

    @Test
    void presencialSemLocalDa422() {
        assertThatThrownBy(() -> servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, null)), comprovativo, aluno))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O local do estágio é obrigatório para estágios presenciais ou híbridos.");
    }

    @Test
    void remotoNaoPrecisaDeLocal() {
        PedidoExternoResponse r = servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.REMOTO, null)), comprovativo, aluno);
        assertThat(r.modalidade()).isEqualTo(Modalidade.REMOTO);
    }

    private PedidoEstagioExterno existente(EstadoPedidoExterno estado) {
        PedidoEstagioExterno p = new PedidoEstagioExterno();
        p.setId(4L);
        p.setEstudante(estudante);
        p.setEstado(estado);
        when(repositorio.findByIdParaAtualizar(4L)).thenReturn(Optional.of(p));
        return p;
    }

    @Test
    void cancelarPendente() {
        PedidoEstagioExterno p = existente(EstadoPedidoExterno.PENDENTE);
        servico.cancelar(4L, aluno);
        assertThat(p.getEstado()).isEqualTo(EstadoPedidoExterno.CANCELADO);
    }

    @Test
    void cancelarAprovadoDa422() {
        existente(EstadoPedidoExterno.APROVADO);
        assertThatThrownBy(() -> servico.cancelar(4L, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Só pode cancelar um pedido por decidir.");
    }

    @Test
    void cancelarPedidoDeOutroEstudanteDa404() {
        PedidoEstagioExterno p = existente(EstadoPedidoExterno.PENDENTE);
        p.setEstudante(estudante(11));
        assertThatThrownBy(() -> servico.cancelar(4L, aluno)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void contactoQueNaoEEmailNemTelefoneDa422() {
        PedidoExternoRequest r = pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL));
        PedidoExternoRequest longo = new PedidoExternoRequest(r.empresaNome(), r.empresaNif(),
                "Sr. João Manuel — 923 456 789 / 222 333 444", null, null, null, null, null, r.horario());
        assertThatThrownBy(() -> servico.criar(longo, comprovativo, aluno))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Indique um email ou um telefone (até 30 caracteres) da empresa.");
    }

    @Test
    void emailDoContactoFicaEmMinusculas() {
        PedidoExternoRequest r = pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL));
        PedidoExternoRequest maiusculas = new PedidoExternoRequest(r.empresaNome(), r.empresaNif(),
                " RH@Familia.AO ", null, null, null, null, null, r.horario());
        assertThat(servico.criar(maiusculas, comprovativo, aluno).empresaContacto()).isEqualTo("rh@familia.ao");
    }

    private PedidoExternoRequest comNif(String nif) {
        PedidoExternoRequest r = pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL));
        return new PedidoExternoRequest(r.empresaNome(), nif, r.empresaContacto(), null, null, null, null, null, r.horario());
    }

    @Test
    void nifDeBiEmMinusculasFicaEmMaiusculas() {
        assertThat(servico.criar(comNif(" 123456789la123 "), comprovativo, aluno).empresaNif()).isEqualTo("123456789LA123");
    }

    @Test
    void nifComFormatoInvalidoDa422() {
        assertThatThrownBy(() -> servico.criar(comNif("ABC"), comprovativo, aluno))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageStartingWith("NIF inválido.");
        verify(armazenamento, never()).guardarPdf(any(), any(), any());
    }

    @Test
    void nifComMaisDe30CaracteresFalhaNaValidacao() {
        try (var fabrica = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var erros = fabrica.getValidator().validate(comNif("1".repeat(31)));
            assertThat(erros).extracting(jakarta.validation.ConstraintViolation::getMessage)
                    .contains("O NIF não pode exceder 30 caracteres.");
        }
    }

    @Test
    void doisPedidosAoMesmoTempoDao422EmVezDe409() {
        when(repositorio.saveAndFlush(any(PedidoEstagioExterno.class)))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("uk_pedido_externo_pendente"));
        assertThatThrownBy(() -> servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL)), comprovativo, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Já tem um pedido por decidir.");
    }
}
