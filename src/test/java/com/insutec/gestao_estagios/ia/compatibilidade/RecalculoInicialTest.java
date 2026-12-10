package com.insutec.gestao_estagios.ia.compatibilidade;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.vetores.RepositorioVetores;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RecalculoInicialTest {

    private final RepositorioVetores vetores = mock(RepositorioVetores.class);
    private final CandidaturaRepository candidaturas = mock(CandidaturaRepository.class);
    private final ServicoCompatibilidade servico = new ServicoCompatibilidade(
            vetores, new CalculadoraCompatibilidade(new IaProperties()), candidaturas);

    @Test
    void recalculoInicialPreencheElegivelNull() throws Exception {
        Estudante e = new Estudante(usuario(5, "a@x.ao", "ESTUDANTE"), "INF5");
        e.setId(5L);
        e.setAnoCurricular((short) 3);
        Empresa empresa = new Empresa();
        empresa.setId(10L);
        Vaga v = new Vaga();
        v.setId(3L);
        v.setEmpresa(empresa);
        v.setModalidade("PRESENCIAL");
        v.setAnoMinimo((short) 4);
        Candidatura c = Candidatura.nova(v, e, null, e.getUsuario());
        ReflectionTestUtils.setField(c, "id", 40L);
        when(vetores.estado(any(), anyLong())).thenReturn(Optional.empty());
        when(candidaturas.findByElegivelIsNullAndEstadoIn(EstadoCandidatura.ATIVOS)).thenReturn(List.of(c));

        new RecalculoInicial(servico).run(null);

        verify(candidaturas).gravarResultado(40L, null, false);
    }

    @Test
    void semNadaPorPreencherNaoGrava() {
        when(candidaturas.findByElegivelIsNullAndEstadoIn(EstadoCandidatura.ATIVOS)).thenReturn(List.of());
        assertThat(servico.recalcularSemElegibilidade()).isZero();
    }
}
