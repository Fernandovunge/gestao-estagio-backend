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
    @Mock private com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository anosLetivos;

    private PedidoExternoService servico;
    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private final MockMultipartFile comprovativo =
            new MockMultipartFile("comprovativo", "declaracao.pdf", "application/pdf", com.insutec.gestao_estagios.apoio.PdfDeTeste.VALIDO);
    private Estudante estudante;

    @BeforeEach
    void preparar() {
        servico = new PedidoExternoService(repositorio, estudanteAtual, estagioRepository, armazenamento,
                new PreparacaoEstagio(new EstagiosProperties(), new AvaliacaoProperties()), anosLetivos,
                new AvaliacaoProperties(), relogio("2026-11-01T10:00:00Z"), eventos);
        estudante = estudante(10);
        lenient().when(estudanteAtual.obter(aluno)).thenReturn(estudante);
        lenient().when(repositorio.save(any(PedidoEstagioExterno.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(repositorio.saveAndFlush(any(PedidoEstagioExterno.class))).thenAnswer(inv -> inv.getArgument(0));
        Ficheiro f = new Ficheiro();
        f.setId(7L);
        f.setNomeOriginal("declaracao.pdf");
        f.setTamanhoBytes(8L);
        lenient().when(armazenamento.guardarPdf(any(), eq("externos"), any())).thenReturn(f);
        Ficheiro rel = new Ficheiro();
        rel.setId(8L);
        rel.setNomeOriginal("relatorio.pdf");
        rel.setTamanhoBytes(9L);
        lenient().when(armazenamento.guardarPdf(any(), eq("externos"), any(), eq(ArmazenamentoFicheiros.LIMITE_RELATORIO_BYTES)))
                .thenReturn(rel);
        // Ano ativo 2026/2027 e o anterior 2025/2026 (o limite é o início do anterior).
        lenient().when(anosLetivos.findByInstituicao_IdAndAtivoTrue(any()))
                .thenReturn(Optional.of(ano(1L, "2026-09-15", "2027-07-31", true)));
        lenient().when(anosLetivos.findByInstituicao_IdOrderByInicioDesc(any())).thenReturn(List.of(
                ano(1L, "2026-09-15", "2027-07-31", true), ano(2L, "2025-09-15", "2026-07-31", false),
                ano(3L, "2024-09-15", "2025-07-31", false)));
    }

    private final MockMultipartFile relatorio =
            new MockMultipartFile("relatorio", "relatorio.pdf", "application/pdf", com.insutec.gestao_estagios.apoio.PdfDeTeste.VALIDO);

    private static com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo ano(Long id, String inicio, String fim, boolean ativo) {
        var a = new com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo();
        a.setId(id);
        a.setInicio(LocalDate.parse(inicio));
        a.setFim(LocalDate.parse(fim));
        a.setAtivo(ativo);
        return a;
    }

    @Test
    void concluidoGuardaDatasHorasERelatorio() {
        PedidoExternoResponse r = servico.criar(concluido(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 10, 31), "120"),
                comprovativo, relatorio, aluno);
        assertThat(r.concluido()).isTrue();
        assertThat(r.horasTotais()).isEqualByComparingTo("120");
        assertThat(r.relatorio().id()).isEqualTo(8L);
        assertThat(r.comprovativo().id()).isEqualTo(7L);
        assertThat(r.horaEntrada()).isNull();
        assertThat(r.modalidade()).isNull();
        assertThat(r.dataFim()).isEqualTo(LocalDate.of(2026, 10, 31));
    }

    @Test
    void concluidoComFimHojeDa422() {
        assertThatThrownBy(() -> servico.criar(concluido(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 11, 1), "120"),
                comprovativo, relatorio, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("A data de fim tem de ser anterior a hoje.");
    }

    @Test
    void concluidoComInicioDepoisDoFimDa422() {
        assertThatThrownBy(() -> servico.criar(concluido(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 9, 1), "120"),
                comprovativo, relatorio, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("A data de início tem de ser anterior à data de fim.");
    }

    @Test
    void concluidoSemDatasDa422() {
        assertThatThrownBy(() -> servico.criar(concluido(null, LocalDate.of(2026, 9, 1), "120"), comprovativo, relatorio, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Indique as datas de início e de fim.");
    }

    @Test
    void concluidoForaDoAnoLetivoAnteriorDa422() {
        assertThatThrownBy(() -> servico.criar(concluido(LocalDate.of(2025, 3, 1), LocalDate.of(2025, 6, 30), "120"),
                comprovativo, relatorio, aluno))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Só são aceites estágios terminados no ano letivo atual ou no anterior.");
    }

    @Test
    void concluidoNoAnoAnteriorAceita() {
        assertThat(servico.criar(concluido(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 6, 30), "120"),
                comprovativo, relatorio, aluno).concluido()).isTrue();
    }

    @Test
    void semAnoAnteriorOLimiteEOInicioDoAtivo() {
        when(anosLetivos.findByInstituicao_IdOrderByInicioDesc(any()))
                .thenReturn(List.of(ano(1L, "2026-09-15", "2027-07-31", true)));
        assertThatThrownBy(() -> servico.criar(concluido(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 6, 30), "120"),
                comprovativo, relatorio, aluno))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Só são aceites estágios terminados no ano letivo atual ou no anterior.");
    }

    @Test
    void concluidoSemAnoLetivoAtivoDa422() {
        when(anosLetivos.findByInstituicao_IdAndAtivoTrue(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servico.criar(concluido(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 10, 31), "120"),
                comprovativo, relatorio, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Não há um ano letivo ativo.");
    }

    @Test
    void concluidoComMenosDe80HorasDa422() {
        assertThatThrownBy(() -> servico.criar(concluido(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 10, 31), "72.5"),
                comprovativo, relatorio, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O estágio tem 72,5 horas; o mínimo é 80.");
    }

    @Test
    void concluidoSemHorasDa422() {
        assertThatThrownBy(() -> servico.criar(concluido(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 10, 31), null),
                comprovativo, relatorio, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Indique as horas totais do estágio.");
    }

    @Test
    void concluidoSemRelatorioDa422() {
        assertThatThrownBy(() -> servico.criar(concluido(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 10, 31), "120"),
                comprovativo, null, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Envie o relatório final.");
        verify(armazenamento, never()).guardarPdf(any(), any(), any());
    }

    @Test
    void concluidoComHorarioDa422() {
        PedidoExternoRequest c = concluido(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 10, 31), "120");
        PedidoExternoRequest comHorario = new PedidoExternoRequest(c.empresaNome(), c.empresaNif(), c.empresaContacto(),
                null, null, null, null, null, horario(LocalDate.of(2027, 4, 30), Modalidade.REMOTO, null), true,
                c.dataInicio(), c.dataFim(), c.horasTotais());
        assertThatThrownBy(() -> servico.criar(comHorario, comprovativo, relatorio, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Num estágio já concluído não se indica o horário.");
    }

    @Test
    void naoConcluidoComHorasDa422() {
        PedidoExternoRequest r = pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.REMOTO, null));
        PedidoExternoRequest comHoras = new PedidoExternoRequest(r.empresaNome(), r.empresaNif(), r.empresaContacto(),
                null, null, null, null, null, r.horario(), null, null, null, new java.math.BigDecimal("120"));
        assertThatThrownBy(() -> servico.criar(comHoras, comprovativo, null, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Estes dados só se indicam num estágio já concluído.");
        assertThatThrownBy(() -> servico.criar(r, comprovativo, relatorio, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Estes dados só se indicam num estágio já concluído.");
    }

    @Test
    void naoConcluidoSemHorarioDa422() {
        PedidoExternoRequest r = pedido(null);
        assertThatThrownBy(() -> servico.criar(r, comprovativo, null, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Indique as datas e o horário do estágio.");
    }

    @Test
    void pedidoSemConcluidoContinuaComoAntes() {
        PedidoExternoResponse r = servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.REMOTO, null)),
                comprovativo, null, aluno);
        assertThat(r.concluido()).isFalse();
        assertThat(r.horasTotais()).isNull();
        assertThat(r.relatorio()).isNull();
        assertThat(r.horaEntrada()).isEqualTo(LocalTime.of(9, 0));
    }

    @Test
    void meuRelatorioDeOutroEstudanteDa404() {
        PedidoEstagioExterno p = new PedidoEstagioExterno();
        p.setId(5L);
        p.setEstudante(estudante(11));
        when(repositorio.findById(5L)).thenReturn(Optional.of(p));
        assertThatThrownBy(() -> servico.meuRelatorio(5L, aluno)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void meuRelatorioSemRelatorioDa404() {
        PedidoEstagioExterno p = new PedidoEstagioExterno();
        p.setId(5L);
        p.setEstudante(estudante);
        when(repositorio.findById(5L)).thenReturn(Optional.of(p));
        assertThatThrownBy(() -> servico.meuRelatorio(5L, aluno)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    /** Seg–sex 09:00–17:00 com 1 h de pausa, presencial, fevereiro a abril de 2027 (bem acima das 80 h). */
    static HorarioEstagio horario(LocalDate fim, Modalidade modalidade, LocalRequest local) {
        return new HorarioEstagio(LocalDate.of(2027, 2, 1), fim,
                List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                LocalTime.of(9, 0), LocalTime.of(17, 0), 60, modalidade, null, local);
    }

    static PedidoExternoRequest pedido(HorarioEstagio h) {
        return new PedidoExternoRequest("Família & Filhos, Lda", " 5417 000 999 ", "rh@familia.ao", "Luanda",
                "Comércio", "PRIVADA", "Maria Lopes", "Diretora", h, null, null, null, null);
    }

    /** Estágio já concluído: datas sem horário, horas totais e relatório. */
    static PedidoExternoRequest concluido(LocalDate inicio, LocalDate fim, String horas) {
        return new PedidoExternoRequest("Família & Filhos, Lda", "5417000999", "rh@familia.ao", "Luanda",
                "Comércio", "PRIVADA", "Maria Lopes", "Diretora", null, true, inicio, fim,
                horas == null ? null : new java.math.BigDecimal(horas));
    }

    static final LocalRequest LOCAL = new LocalRequest(-8.81, 13.23, 300);

    @Test
    void criarGuardaPendenteComComprovativo() {
        PedidoExternoResponse r = servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL)), comprovativo, null, aluno);

        assertThat(r.estado()).isEqualTo(EstadoPedidoExterno.PENDENTE);
        assertThat(r.empresaNif()).isEqualTo("5417000999");
        assertThat(r.comprovativo().id()).isEqualTo(7L);
        assertThat(r.horaEntrada()).isEqualTo(LocalTime.of(9, 0));
        org.mockito.Mockito.verify(eventos).publishEvent(org.mockito.ArgumentMatchers.<Object>argThat(ev -> ev instanceof PedidoExternoMudou));
    }

    @Test
    void segundoPendenteDa422() {
        when(repositorio.existsByEstudante_IdAndEstadoIn(eq(10L), anyCollection())).thenReturn(true);
        assertThatThrownBy(() -> servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL)), comprovativo, null, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Já tem um pedido por decidir.");
        verify(armazenamento, never()).guardarPdf(any(), any(), any());
    }

    @Test
    void comEstagioDa422() {
        when(estagioRepository.existsByEstudante_IdAndEstadoNot(10L, EstadoEstagio.INTERROMPIDO)).thenReturn(true);
        assertThatThrownBy(() -> servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL)), comprovativo, null, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Já tem um estágio.");
    }

    @Test
    void horarioAbaixoDas80HorasDa422() {
        // 01/02 a 10/02/2027: 8 dias úteis × 7 h = 56 h.
        assertThatThrownBy(() -> servico.criar(pedido(horario(LocalDate.of(2027, 2, 10), Modalidade.PRESENCIAL, LOCAL)), comprovativo, null, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O estágio prevê 56 horas; o mínimo é 80.");
    }

    @Test
    void presencialSemLocalDa422() {
        assertThatThrownBy(() -> servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, null)), comprovativo, null, aluno))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O local do estágio é obrigatório para estágios presenciais ou híbridos.");
    }

    @Test
    void remotoNaoPrecisaDeLocal() {
        PedidoExternoResponse r = servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.REMOTO, null)), comprovativo, null, aluno);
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
                "Sr. João Manuel — 923 456 789 / 222 333 444", null, null, null, null, null, r.horario(), null, null, null, null);
        assertThatThrownBy(() -> servico.criar(longo, comprovativo, null, aluno))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Indique um email ou um telefone (até 30 caracteres) da empresa.");
    }

    @Test
    void emailDoContactoFicaEmMinusculas() {
        PedidoExternoRequest r = pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL));
        PedidoExternoRequest maiusculas = new PedidoExternoRequest(r.empresaNome(), r.empresaNif(),
                " RH@Familia.AO ", null, null, null, null, null, r.horario(), null, null, null, null);
        assertThat(servico.criar(maiusculas, comprovativo, null, aluno).empresaContacto()).isEqualTo("rh@familia.ao");
    }

    private PedidoExternoRequest comNif(String nif) {
        PedidoExternoRequest r = pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL));
        return new PedidoExternoRequest(r.empresaNome(), nif, r.empresaContacto(), null, null, null, null, null, r.horario(), null, null, null, null);
    }

    @Test
    void nifDeBiEmMinusculasFicaEmMaiusculas() {
        assertThat(servico.criar(comNif(" 123456789la123 "), comprovativo, null, aluno).empresaNif()).isEqualTo("123456789LA123");
    }

    @Test
    void nifComFormatoInvalidoDa422() {
        assertThatThrownBy(() -> servico.criar(comNif("ABC"), comprovativo, null, aluno))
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
        assertThatThrownBy(() -> servico.criar(pedido(horario(LocalDate.of(2027, 4, 30), Modalidade.PRESENCIAL, LOCAL)), comprovativo, null, aluno))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Já tem um pedido por decidir.");
    }

    @Test
    void horasQueNaoCabemNoPeriodoDa422() {
        // 1 a 5 de outubro: 5 dias × 12 h = 60 h no máximo.
        assertThatThrownBy(() -> servico.criar(concluido(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 5), "100"),
                comprovativo, relatorio, aluno))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("As horas totais não cabem no período indicado (no máximo 60 horas).");
    }
}
