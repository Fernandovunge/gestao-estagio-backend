package com.insutec.gestao_estagios.estudantes.service;

import static org.mockito.Mockito.verify;
import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.documentos.service.DocumentacaoService;
import com.insutec.gestao_estagios.estudantes.dto.AtualizarPerfilRequest;
import com.insutec.gestao_estagios.estudantes.dto.IdiomaRequest;
import com.insutec.gestao_estagios.estudantes.dto.PerfilEstudanteResponse;
import com.insutec.gestao_estagios.estudantes.entity.Disponibilidade;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.entity.EstudanteIdioma;
import com.insutec.gestao_estagios.estudantes.entity.NivelIdioma;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import com.insutec.gestao_estagios.estudantes.repository.AreaInteresseRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class PerfilEstudanteServiceTest {

    @Mock private EstudanteAtual estudanteAtual;
    @Mock private EstudanteRepository estudanteRepository;
    @Mock private DocumentacaoService documentacaoService;
    @Mock private MarcadorVetores marcador;

    private PerfilEstudanteService servico;
    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private Estudante estudante;
    private Curso curso;

    @BeforeEach
    void preparar() {
        servico = new PerfilEstudanteService(estudanteAtual, estudanteRepository,
                documentacaoService, new EstudanteCompetenciaService(null, estudanteAtual, marcador), marcador,
                org.mockito.Mockito.mock(AreaInteresseRepository.class));
        estudante = new Estudante(usuario(10, "a@x.ao", "ESTUDANTE"), "INF1");
        estudante.setId(10L);
        curso = new Curso();
        curso.setId(7L);
        curso.setNome("Engenharia Informática");
        estudante.setCurso(curso);
        estudante.setAnoCurricular((short) 3);
        lenient().when(estudanteAtual.obter(aluno)).thenReturn(estudante);
        lenient().when(documentacaoService.situacao(anyLong()))
                .thenReturn(new SituacaoDocumental(true, true, List.of(), List.of(), List.of()));
    }

    private static AtualizarPerfilRequest pedido(String linkedin, List<IdiomaRequest> idiomas) {
        return new AtualizarPerfilRequest(" Gosto de backend. ", "Luanda", Disponibilidade.REMOTO,
                linkedin, null, idiomas, null, null);
    }

    @Test
    void atualizarSubstituiIdiomas() {
        estudante.getIdiomas().add(new EstudanteIdioma(estudante, "Francês", NivelIdioma.BASICO));
        estudante.getIdiomas().add(new EstudanteIdioma(estudante, "Inglês", NivelIdioma.BASICO));

        PerfilEstudanteResponse resposta = servico.atualizarMeu(aluno, pedido(null, List.of(
                new IdiomaRequest("Inglês", NivelIdioma.AVANCADO),
                new IdiomaRequest(" Português ", NivelIdioma.NATIVO))));

        assertThat(resposta.idiomas()).extracting("idioma", "nivel").containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple("Inglês", NivelIdioma.AVANCADO),
                org.assertj.core.groups.Tuple.tuple("Português", NivelIdioma.NATIVO));
        assertThat(resposta.resumo()).isEqualTo("Gosto de backend.");
        assertThat(resposta.disponibilidade()).isEqualTo(Disponibilidade.REMOTO);
    }

    @Test
    void idiomaRepetidoLancaRegraNegocio() {
        assertThatThrownBy(() -> servico.atualizarMeu(aluno, pedido(null, List.of(
                new IdiomaRequest("Inglês", NivelIdioma.BASICO),
                new IdiomaRequest("inglês", NivelIdioma.AVANCADO)))))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O idioma \"inglês\" está repetido.");
    }

    @Test
    void linkSemHttpsLancaRegraNegocio() {
        assertThatThrownBy(() -> servico.atualizarMeu(aluno,
                pedido("http://linkedin.com/in/aluno", List.of())))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O link do LinkedIn deve começar por https://.");
    }

    @Test
    void estudanteNaoAlteraCursoNemAno() {
        servico.atualizarMeu(aluno, pedido("https://linkedin.com/in/aluno", List.of()));

        assertThat(estudante.getCurso()).isSameAs(curso);
        assertThat(estudante.getAnoCurricular()).isEqualTo((short) 3);
    }

    @Test
    void perfilIncluiCompletudeESituacao() {
        PerfilEstudanteResponse resposta = servico.obterMeu(aluno);

        assertThat(resposta.curso().nome()).isEqualTo("Engenharia Informática");
        assertThat(resposta.completude().percentagem()).isBetween(0, 100);
        assertThat(resposta.documentacao().podeCandidatar()).isTrue();
    }

    @Test
    void gravaAceitaDeslocarEMarcaVetor() {
        PerfilEstudanteResponse resposta = servico.atualizarMeu(aluno, new AtualizarPerfilRequest(
                null, "Luanda", Disponibilidade.REMOTO, null, null, List.of(), true, null));

        assertThat(resposta.aceitaDeslocar()).isTrue();
        assertThat(estudante.isAceitaDeslocar()).isTrue();
        verify(marcador).estudante(10L);
    }

    @Test
    void aceitaDeslocarOmitidoFicaFalso() {
        estudante.setAceitaDeslocar(true);
        servico.atualizarMeu(aluno, pedido(null, List.of()));
        assertThat(estudante.isAceitaDeslocar()).isFalse();
    }
}
