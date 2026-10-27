package com.insutec.gestao_estagios.ia.compatibilidade;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.entity.EstudanteCompetencia;
import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.ChaveComponente;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CompatibilidadeResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.ComponenteResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.EstadoCompatibilidade;
import com.insutec.gestao_estagios.ia.vetores.EstadoVetor;
import com.insutec.gestao_estagios.ia.vetores.RepositorioVetores;
import com.insutec.gestao_estagios.ia.vetores.TipoVetor;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.entity.VagaCompetencia;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ServicoCompatibilidadeTest {

    private final RepositorioVetores vetores = mock(RepositorioVetores.class);
    private final CandidaturaRepository candidaturas = mock(CandidaturaRepository.class);
    private final ServicoCompatibilidade servico = new ServicoCompatibilidade(
            vetores, new CalculadoraCompatibilidade(new IaProperties()), candidaturas);

    private Estudante estudante;
    private Vaga vaga;
    private Curso curso;

    @BeforeEach
    void preparar() {
        curso = new Curso();
        curso.setId(1L);
        curso.setNome("Engenharia Informática");
        estudante = new Estudante(usuario(5, "a@x.ao", "ESTUDANTE"), "INF5");
        estudante.setId(5L);
        estudante.setCurso(curso);
        Empresa empresa = new Empresa();
        empresa.setId(10L);
        vaga = new Vaga();
        vaga.setId(3L);
        vaga.setEmpresa(empresa);
        vaga.setAreaFormacao("Informática");
        vaga.setModalidade("PRESENCIAL");

        Competencia java = new Competencia();
        java.setId(7L);
        java.setNome("Java");
        vaga.getCompetencias().add(new VagaCompetencia(vaga, java, true, (short) 3));
        estudante.getCompetencias().add(new EstudanteCompetencia(estudante, java, (short) 4));

        lenient().when(vetores.estado(TipoVetor.ESTUDANTE, 5L)).thenReturn(Optional.of(EstadoVetor.ATUALIZADO));
        lenient().when(vetores.estado(TipoVetor.VAGA, 3L)).thenReturn(Optional.of(EstadoVetor.ATUALIZADO));
        lenient().when(vetores.semelhanca(TipoVetor.ESTUDANTE, 5L, TipoVetor.VAGA, 3L))
                .thenReturn(OptionalDouble.of(0.85));
        lenient().when(vetores.semelhanca(TipoVetor.CURSO, 1L, TipoVetor.VAGA_AREA, 3L))
                .thenReturn(OptionalDouble.of(0.85));
    }

    private static ComponenteResponse componente(CompatibilidadeResponse r, ChaveComponente chave) {
        return r.componentes().stream().filter(c -> c.chave() == chave).findFirst().orElseThrow();
    }

    @Test
    void vetorDoEstudantePendenteACalcular() {
        when(vetores.estado(TipoVetor.ESTUDANTE, 5L)).thenReturn(Optional.of(EstadoVetor.PENDENTE));
        assertThat(servico.calcular(estudante, vaga, Leitor.ESTUDANTE).estado())
                .isEqualTo(EstadoCompatibilidade.A_CALCULAR);
    }

    @Test
    void vetorDaVagaAusenteACalcular() {
        when(vetores.estado(TipoVetor.VAGA, 3L)).thenReturn(Optional.empty());
        assertThat(servico.calcular(estudante, vaga, Leitor.ESTUDANTE).estado())
                .isEqualTo(EstadoCompatibilidade.A_CALCULAR);
    }

    @Test
    void estudanteSemTextoCalculaSemSemantica() {
        when(vetores.estado(TipoVetor.ESTUDANTE, 5L)).thenReturn(Optional.of(EstadoVetor.SEM_TEXTO));
        CompatibilidadeResponse r = servico.calcular(estudante, vaga, Leitor.ESTUDANTE);
        assertThat(r.estado()).isEqualTo(EstadoCompatibilidade.CALCULADA);
        assertThat(componente(r, ChaveComponente.SEMANTICA).avaliado()).isFalse();
    }

    @Test
    void usaCompetenciasECursosAlvo() {
        vaga.getCursosAlvo().add(curso);
        CompatibilidadeResponse r = servico.calcular(estudante, vaga, Leitor.ESTUDANTE);
        assertThat(componente(r, ChaveComponente.COMPETENCIAS).percentagem()).isEqualTo(100);
        assertThat(componente(r, ChaveComponente.ACADEMICO).percentagem()).isEqualTo(100);
        assertThat(componente(r, ChaveComponente.ACADEMICO).explicacao()).contains("entre os cursos indicados");
        assertThat(componente(r, ChaveComponente.SEMANTICA).percentagem()).isEqualTo(100);
    }

    @Test
    void calcularParaVariasVagasUsaUmaConsulta() {
        Vaga outra = new Vaga();
        outra.setId(4L);
        outra.setEmpresa(vaga.getEmpresa());
        outra.setAreaFormacao("Saúde");
        outra.setModalidade("REMOTO");
        when(vetores.estado(TipoVetor.VAGA, 4L)).thenReturn(Optional.of(EstadoVetor.ATUALIZADO));
        when(vetores.semelhancasEstudanteVagas(eq(5L), anyCollection())).thenReturn(Map.of(3L, 0.85, 4L, 0.30));
        when(vetores.semelhanca(TipoVetor.CURSO, 1L, TipoVetor.VAGA_AREA, 4L)).thenReturn(OptionalDouble.empty());

        Map<Long, CompatibilidadeResponse> r = servico.calcularParaVagas(estudante, List.of(vaga, outra),
                Leitor.ESTUDANTE);

        assertThat(componente(r.get(3L), ChaveComponente.SEMANTICA).percentagem()).isEqualTo(100);
        assertThat(componente(r.get(4L), ChaveComponente.SEMANTICA).percentagem()).isZero();
        verify(vetores, org.mockito.Mockito.never()).semelhanca(TipoVetor.ESTUDANTE, 5L, TipoVetor.VAGA, 3L);
    }

    @Test
    void atualizarCandidaturasDaVagaGravaValorExato() {
        Candidatura c = Candidatura.nova(vaga, estudante, null, estudante.getUsuario());
        ReflectionTestUtils.setField(c, "id", 40L);
        when(candidaturas.findByVaga_IdAndEstadoIn(3L, EstadoCandidatura.ATIVOS)).thenReturn(List.of(c));

        servico.atualizarCandidaturasDaVaga(3L);

        // 100 (sem.) · 50 + 100 (comp.) · 30 + 100 (acad.) · 10 + preferências 100 · 10 → 100
        verify(candidaturas).gravarCompatibilidade(40L, new BigDecimal("100.00"));
    }

    @Test
    void atualizarCandidaturasDoEstudanteACalcularGravaNulo() {
        when(vetores.estado(TipoVetor.VAGA, 3L)).thenReturn(Optional.of(EstadoVetor.PENDENTE));
        Candidatura c = Candidatura.nova(vaga, estudante, null, estudante.getUsuario());
        ReflectionTestUtils.setField(c, "id", 41L);
        when(candidaturas.findByEstudante_IdAndEstadoIn(5L, EstadoCandidatura.ATIVOS)).thenReturn(List.of(c));

        servico.atualizarCandidaturasDoEstudante(5L);

        verify(candidaturas).gravarCompatibilidade(41L, null);
    }

    @Test
    void valorParaGravarArredondaADuasCasas() {
        CompatibilidadeResponse r = new CompatibilidadeResponse(EstadoCompatibilidade.CALCULADA, 86, List.of(),
                null, 85.555);
        assertThat(ServicoCompatibilidade.valorParaGravar(r)).isEqualTo(new BigDecimal("85.56"));
        assertThat(ServicoCompatibilidade.valorParaGravar(CompatibilidadeResponse.aCalcular())).isNull();
    }
}
