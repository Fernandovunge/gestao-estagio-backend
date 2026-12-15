package com.insutec.gestao_estagios.vagas.service;

import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.competencias.repository.CompetenciaRepository;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.cursos.repository.CursoRepository;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estudantes.dto.CursoResumo;
import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.dto.SubstituirCursosAlvoRequest;
import com.insutec.gestao_estagios.vagas.dto.SubstituirVagaCompetenciasRequest;
import com.insutec.gestao_estagios.vagas.dto.VagaCompetenciaRequest;
import com.insutec.gestao_estagios.vagas.dto.VagaCompetenciaResponse;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.entity.VagaCompetencia;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.eventos.VagaAlterada;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VagaRequisitosServiceTest {

    @Mock private VagaRepository vagaRepository;
    @Mock private EmpresaAtual empresaAtual;
    @Mock private CompetenciaRepository competenciaRepository;
    @Mock private CursoRepository cursoRepository;
    @Mock private MarcadorVetores marcador;
    @Mock private EdicaoVagaService edicao;
    @Mock private UsuarioAtual usuarioAtual;
    @Mock private org.springframework.context.ApplicationEventPublisher eventos;
    @InjectMocks private VagaRequisitosService servico;

    private final Authentication empresaAuth = autenticacao(5, "EMPRESA");
    private final Validator validador = Validation.buildDefaultValidatorFactory().getValidator();
    private Empresa empresa;
    private Vaga vaga;

    @BeforeEach
    void preparar() {
        empresa = new Empresa();
        empresa.setId(10L);
        vaga = new Vaga();
        vaga.setId(3L);
        vaga.setEmpresa(empresa);
        vaga.setEstado(EstadoVaga.PUBLICADA);
        lenient().when(empresaAtual.obter(empresaAuth)).thenReturn(empresa);
        lenient().when(vagaRepository.findById(3L)).thenReturn(Optional.of(vaga));
    }

    private static Competencia competencia(long id, String nome) {
        Competencia c = new Competencia();
        c.setId(id);
        c.setNome(nome);
        return c;
    }

    private static Curso curso(long id, String nome, boolean ativo) {
        Curso c = new Curso();
        c.setId(id);
        c.setNome(nome);
        c.setAtivo(ativo);
        return c;
    }

    private static SubstituirVagaCompetenciasRequest pedido(VagaCompetenciaRequest... itens) {
        return new SubstituirVagaCompetenciasRequest(List.of(itens));
    }

    @Test
    void vagaDeOutraEmpresaNaoEncontrada() {
        Empresa outra = new Empresa();
        outra.setId(99L);
        vaga.setEmpresa(outra);
        assertThatThrownBy(() -> servico.substituirCompetencias(3L, pedido(), empresaAuth))
                .isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.substituirCursosAlvo(3L, new SubstituirCursosAlvoRequest(List.of()),
                empresaAuth)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void vagaEncerradaNaoAltera() {
        vaga.setEstado(EstadoVaga.ENCERRADA);
        assertThatThrownBy(() -> servico.substituirCompetencias(3L, pedido(), empresaAuth))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Não é possível alterar uma vaga encerrada.");
    }

    @Test
    void competenciaInexistente() {
        when(competenciaRepository.findAllById(anyIterable())).thenReturn(List.of());
        assertThatThrownBy(() -> servico.substituirCompetencias(3L,
                pedido(new VagaCompetenciaRequest(99L, true, 3)), empresaAuth))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Competência 99 não existe.");
    }

    @Test
    void competenciaRepetida() {
        when(competenciaRepository.findAllById(anyIterable())).thenReturn(List.of(competencia(1, "Java")));
        assertThatThrownBy(() -> servico.substituirCompetencias(3L, pedido(
                new VagaCompetenciaRequest(1L, true, 3), new VagaCompetenciaRequest(1L, false, 2)), empresaAuth))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Competência repetida: Java.");
    }

    @Test
    void validacoesDoPedido() {
        var demasiadas = new SubstituirVagaCompetenciasRequest(
                Collections.nCopies(31, new VagaCompetenciaRequest(1L, true, 3)));
        assertThat(validador.validate(demasiadas)).extracting("message")
                .contains("Pode indicar no máximo 30 competências.");
        assertThat(validador.validate(pedido(new VagaCompetenciaRequest(1L, true, 0)))).extracting("message")
                .contains("O nível mínimo deve estar entre 1 e 5.");
        assertThat(validador.validate(pedido(new VagaCompetenciaRequest(1L, true, 6)))).extracting("message")
                .contains("O nível mínimo deve estar entre 1 e 5.");
    }

    @Test
    void substituicaoMantemNoSitioEMarcaVetor() {
        Competencia java = competencia(1, "Java");
        VagaCompetencia existente = new VagaCompetencia(vaga, java, false, (short) 1);
        vaga.getCompetencias().add(existente);
        vaga.getCompetencias().add(new VagaCompetencia(vaga, competencia(2, "PHP"), true, (short) 2));
        when(competenciaRepository.findAllById(anyIterable()))
                .thenReturn(List.of(java, competencia(3, "Docker")));

        List<VagaCompetenciaResponse> resposta = servico.substituirCompetencias(3L, pedido(
                new VagaCompetenciaRequest(1L, true, 4), new VagaCompetenciaRequest(3L, false, 2)), empresaAuth);

        assertThat(vaga.getCompetencias()).hasSize(2).contains(existente);
        assertThat(existente.isObrigatoria()).isTrue();
        assertThat(existente.getNivelMinimo()).isEqualTo((short) 4);
        assertThat(resposta).containsExactly(
                new VagaCompetenciaResponse(3L, "Docker", false, 2),
                new VagaCompetenciaResponse(1L, "Java", true, 4));
        verify(marcador).vaga(3L);
    }

    @Test
    void listaVaziaApagaCompetencias() {
        vaga.getCompetencias().add(new VagaCompetencia(vaga, competencia(2, "PHP"), true, (short) 2));
        assertThat(servico.substituirCompetencias(3L, pedido(), empresaAuth)).isEmpty();
        assertThat(vaga.getCompetencias()).isEmpty();
    }

    @Test
    void cursoInativoOuInexistente() {
        when(cursoRepository.findAllById(anyIterable())).thenReturn(List.of(curso(1, "Gestão", false)));
        assertThatThrownBy(() -> servico.substituirCursosAlvo(3L, new SubstituirCursosAlvoRequest(List.of(1L)),
                empresaAuth))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Curso 1 não existe ou está inativo.");
        assertThatThrownBy(() -> servico.substituirCursosAlvo(3L, new SubstituirCursosAlvoRequest(List.of(8L)),
                empresaAuth))
                .hasMessage("Curso 8 não existe ou está inativo.");
        verify(marcador, never()).vaga(3L);
    }

    @Test
    void cursosAlvoSubstituidosEMarcados() {
        vaga.getCursosAlvo().add(curso(9, "Direito", true));
        when(cursoRepository.findAllById(anyIterable())).thenReturn(
                List.of(curso(1, "Engenharia Informática", true), curso(4, "Contabilidade", true)));

        List<CursoResumo> resposta = servico.substituirCursosAlvo(3L,
                new SubstituirCursosAlvoRequest(List.of(1L, 4L)), empresaAuth);

        assertThat(resposta).containsExactly(new CursoResumo(4L, "Contabilidade"),
                new CursoResumo(1L, "Engenharia Informática"));
        assertThat(vaga.getCursosAlvo()).extracting(Curso::getId).containsExactlyInAnyOrder(1L, 4L);
        verify(marcador).vaga(3L);
    }

    @Test
    void cursosAlvoVazioApaga() {
        vaga.getCursosAlvo().add(curso(9, "Direito", true));
        assertThat(servico.substituirCursosAlvo(3L, new SubstituirCursosAlvoRequest(List.of()), empresaAuth))
                .isEmpty();
        assertThat(vaga.getCursosAlvo()).isEmpty();
    }

    // ---------- Fase 4 C: competências obrigatórias e cursos são críticos numa vaga publicada ----------

    private void comJava(boolean obrigatoria, int nivel) {
        vaga.getCompetencias().add(new VagaCompetencia(vaga, competencia(7, "Java"), obrigatoria, (short) nivel));
        lenient().when(competenciaRepository.findAllById(anyIterable())).thenReturn(List.of(competencia(7, "Java"), competencia(9, "Docker")));
        lenient().when(usuarioAtual.id(empresaAuth)).thenReturn(5L);
    }

    @Test
    void competenciasObrigatoriasNaPublicadaComAtivasDa409() {
        comJava(true, 3);
        when(edicao.exigirConfirmacao(3L, List.of("competencias"), false))
                .thenThrow(new AlteracoesCriticasException(List.of("competencias"), 2));
        assertThatThrownBy(() -> servico.substituirCompetencias(3L, pedido(new VagaCompetenciaRequest(7L, true, 4)), false, empresaAuth))
                .isInstanceOf(AlteracoesCriticasException.class);
    }

    @Test
    void soDesejaveisNaoPedeConfirmacao() {
        comJava(true, 3);
        servico.substituirCompetencias(3L, pedido(new VagaCompetenciaRequest(7L, true, 3), new VagaCompetenciaRequest(9L, false, 2)), false, empresaAuth);
        verify(edicao, never()).exigirConfirmacao(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyList(), org.mockito.ArgumentMatchers.any());
        verify(edicao).registarAlteracoes(vaga, 5L, List.of(new Mudanca("competencias", "Java (obrigatória, 3)", "Docker (2), Java (obrigatória, 3)")));
        verify(eventos, never()).publishEvent(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void comConfirmarGravaHistoricoEPublicaEvento() {
        comJava(true, 3);
        when(edicao.exigirConfirmacao(3L, List.of("competencias"), true)).thenReturn(2L);
        servico.substituirCompetencias(3L, pedido(new VagaCompetenciaRequest(7L, false, 3)), true, empresaAuth);
        verify(edicao).registarAlteracoes(vaga, 5L, List.of(new Mudanca("competencias", "Java (obrigatória, 3)", "Java (3)")));
        verify(eventos).publishEvent(new VagaAlterada(3L, List.of("competências obrigatórias"), 5L));
    }

    @Test
    void cursosNaPublicadaComAtivasDa409() {
        lenient().when(usuarioAtual.id(empresaAuth)).thenReturn(5L);
        when(cursoRepository.findAllById(anyIterable())).thenReturn(List.of(curso(1, "Informática", true)));
        when(edicao.exigirConfirmacao(3L, List.of("cursosAlvo"), false))
                .thenThrow(new AlteracoesCriticasException(List.of("cursosAlvo"), 1));
        assertThatThrownBy(() -> servico.substituirCursosAlvo(3L, new SubstituirCursosAlvoRequest(List.of(1L)), false, empresaAuth))
                .isInstanceOf(AlteracoesCriticasException.class);
    }

    @Test
    void cursosSemAtivosGravaHistoricoSemEvento() {
        lenient().when(usuarioAtual.id(empresaAuth)).thenReturn(5L);
        when(cursoRepository.findAllById(anyIterable())).thenReturn(List.of(curso(1, "Informática", true)));
        when(edicao.exigirConfirmacao(3L, List.of("cursosAlvo"), false)).thenReturn(0L);
        servico.substituirCursosAlvo(3L, new SubstituirCursosAlvoRequest(List.of(1L)), false, empresaAuth);
        verify(edicao).registarAlteracoes(vaga, 5L, List.of(new Mudanca("cursosAlvo", null, "Informática")));
        verify(eventos, never()).publishEvent(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rascunhoSemHistoricoNemEvento() {
        vaga.setEstado(EstadoVaga.RASCUNHO);
        comJava(true, 3);
        servico.substituirCompetencias(3L, pedido(new VagaCompetenciaRequest(7L, true, 5)), false, empresaAuth);
        verify(edicao, never()).registarAlteracoes(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyList());
        verify(eventos, never()).publishEvent(org.mockito.ArgumentMatchers.any());
    }
}

