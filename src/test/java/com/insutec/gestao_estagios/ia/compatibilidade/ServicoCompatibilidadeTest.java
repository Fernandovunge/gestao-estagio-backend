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
import com.insutec.gestao_estagios.estudantes.entity.AreaInteresse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CodigoCriterio;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CompatibilidadeResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CriterioResponse;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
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

    private static CriterioResponse criterio(CompatibilidadeResponse r, CodigoCriterio codigo) {
        return r.criterios().stream().filter(c -> c.codigo() == codigo).findFirst().orElseThrow();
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
        assertThat(r.semantica().avaliada()).isFalse();
    }

    @Test
    void usaCompetenciasECursosAlvo() {
        vaga.getCursosAlvo().add(curso);
        CompatibilidadeResponse r = servico.calcular(estudante, vaga, Leitor.ESTUDANTE);
        assertThat(criterio(r, CodigoCriterio.CC02).valor()).isEqualTo(100);
        assertThat(criterio(r, CodigoCriterio.CC01).valor()).isEqualTo(100);
        assertThat(r.semantica().valor()).isEqualTo(100);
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

        assertThat(r.get(3L).semantica().valor()).isEqualTo(100);
        assertThat(r.get(4L).semantica().valor()).isZero();
        verify(vetores, org.mockito.Mockito.never()).semelhanca(TipoVetor.ESTUDANTE, 5L, TipoVetor.VAGA, 3L);
    }

    @Test
    void atualizarCandidaturasDaVagaGravaValorExato() {
        Candidatura c = Candidatura.nova(vaga, estudante, null, estudante.getUsuario());
        ReflectionTestUtils.setField(c, "id", 40L);
        when(candidaturas.findByVaga_Id(3L)).thenReturn(List.of(c));

        servico.atualizarCandidaturasDaVaga(3L);

        // CC01 100 × 25 + CC02 100 × 30; ano, áreas e preferências em falta contam 0 → P = 55; S = 100
        // → Score = 0,6 × 55 + 0,4 × 100 = 73
        verify(candidaturas).gravarResultado(40L, new BigDecimal("73.00"), true);
    }

    @Test
    void atualizarCandidaturasDoEstudanteACalcularGravaNulo() {
        when(vetores.estado(TipoVetor.VAGA, 3L)).thenReturn(Optional.of(EstadoVetor.PENDENTE));
        Candidatura c = Candidatura.nova(vaga, estudante, null, estudante.getUsuario());
        ReflectionTestUtils.setField(c, "id", 41L);
        when(candidaturas.findByEstudante_Id(5L)).thenReturn(List.of(c));

        servico.atualizarCandidaturasDoEstudante(5L);

        verify(candidaturas).gravarResultado(41L, null, true);
    }

    @Test
    void candidaturaFechadaTambemERecalculada() {
        // 2026-12-12: a lista da empresa mostrava 0,9 % (gravado ao candidatar-se, sem o ano) e o painel 13 %
        // (calculado com o ano já indicado): a candidatura confirmada tinha deixado de ser recalculada.
        Candidatura c = Candidatura.nova(vaga, estudante, null, estudante.getUsuario());
        ReflectionTestUtils.setField(c, "id", 42L);
        ReflectionTestUtils.setField(c, "estado", EstadoCandidatura.CONFIRMADA);
        when(candidaturas.findByEstudante_Id(5L)).thenReturn(List.of(c));

        servico.atualizarCandidaturasDoEstudante(5L);

        verify(candidaturas).gravarResultado(42L, new BigDecimal("73.00"), true);
    }

    @Test
    void valorParaGravarArredondaADuasCasas() {
        CompatibilidadeResponse r = new CompatibilidadeResponse(EstadoCompatibilidade.CALCULADA, 86, true, List.of(),
                null, List.of(), null, List.of(), null, 85.555);
        assertThat(ServicoCompatibilidade.valorParaGravar(r)).isEqualTo(new BigDecimal("85.56"));
        assertThat(ServicoCompatibilidade.valorParaGravar(CompatibilidadeResponse.aCalcular())).isNull();
    }

    @Test
    void areaInteresseUsaVetorInteresses() {
        estudante.getAreasInteresse().add(new AreaInteresse(1L, "Informática"));
        when(vetores.semelhanca(TipoVetor.INTERESSES, 5L, TipoVetor.VAGA_AREA, 3L)).thenReturn(OptionalDouble.of(0.85));

        CompatibilidadeResponse r = servico.calcular(estudante, vaga, Leitor.ESTUDANTE);

        assertThat(criterio(r, CodigoCriterio.CC04).avaliado()).isTrue();
        assertThat(criterio(r, CodigoCriterio.CC04).valor()).isEqualTo(100);
    }

    @Test
    void semAreasNaoConsultaVetorInteresses() {
        CompatibilidadeResponse r = servico.calcular(estudante, vaga, Leitor.ESTUDANTE);

        assertThat(criterio(r, CodigoCriterio.CC04).avaliado()).isFalse();
        verify(vetores, org.mockito.Mockito.never()).semelhanca(eq(TipoVetor.INTERESSES), eq(5L), any(), org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void estudanteMudaAnoPassaAElegivel() {
        vaga.setAnoMinimo((short) 5);
        estudante.setAnoCurricular((short) 4);
        CompatibilidadeResponse antes = servico.calcular(estudante, vaga, Leitor.ESTUDANTE);
        assertThat(antes.elegivel()).isFalse();
        assertThat(antes.motivos()).anyMatch(m -> m.contains("5.º ano"));
        assertThat(servico.elegibilidade(estudante, vaga, Leitor.ESTUDANTE).elegivel()).isFalse();

        estudante.setAnoCurricular((short) 5);
        assertThat(servico.calcular(estudante, vaga, Leitor.ESTUDANTE).elegivel()).isTrue();
        assertThat(servico.elegibilidade(estudante, vaga, Leitor.ESTUDANTE).elegivel()).isTrue();
    }

    @Test
    void vetoresPorCalcularGravamElegibilidadeNaMesma() {
        vaga.setAnoMinimo((short) 5);
        estudante.setAnoCurricular((short) 4);
        when(vetores.estado(TipoVetor.VAGA, 3L)).thenReturn(Optional.of(EstadoVetor.PENDENTE));
        Candidatura c = Candidatura.nova(vaga, estudante, null, estudante.getUsuario());
        ReflectionTestUtils.setField(c, "id", 42L);
        when(candidaturas.findByVaga_Id(3L)).thenReturn(List.of(c));

        servico.atualizarCandidaturasDaVaga(3L);

        verify(candidaturas).gravarResultado(42L, null, false);
    }

    @Test
    void textoDoPerfilJuntaResumoECv() {
        estudante.setResumo("Trabalhei com Spring.");
        estudante.setCvTexto("Docker e SQL.");
        Competencia docker = new Competencia();
        docker.setId(8L);
        docker.setNome("Docker");
        vaga.getCompetencias().add(new VagaCompetencia(vaga, docker, false, (short) 2));

        CompatibilidadeResponse r = servico.calcular(estudante, vaga, Leitor.ESTUDANTE);

        assertThat(r.semantica().pistasTem()).contains("Docker");
    }
}
