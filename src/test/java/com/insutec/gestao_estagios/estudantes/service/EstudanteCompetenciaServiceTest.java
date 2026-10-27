package com.insutec.gestao_estagios.estudantes.service;

import static org.mockito.Mockito.verify;
import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.competencias.NormalizadorCompetencia;
import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.competencias.service.CompetenciaService;
import com.insutec.gestao_estagios.estudantes.dto.CompetenciaNivelRequest;
import com.insutec.gestao_estagios.estudantes.dto.CompetenciaNivelResponse;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.entity.EstudanteCompetencia;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class EstudanteCompetenciaServiceTest {

    @Mock private CompetenciaService competenciaService;
    @Mock private MarcadorVetores marcador;
    @InjectMocks private EstudanteCompetenciaService servico;

    private Estudante estudante;
    private final AtomicLong ids = new AtomicLong(100);

    @BeforeEach
    void preparar() {
        estudante = new Estudante(usuario(10, "aluno@x.ao", "ESTUDANTE"), "INF1");
        estudante.setId(10L);
        // Catálogo falso: a mesma chave devolve sempre a mesma competência.
        List<Competencia> catalogo = new ArrayList<>();
        lenient().when(competenciaService.obterOuCriar(anyString())).thenAnswer(inv -> {
            String chave = NormalizadorCompetencia.chave(inv.getArgument(0));
            return catalogo.stream().filter(c -> c.getNomeNormalizado().equals(chave)).findFirst()
                    .orElseGet(() -> {
                        Competencia c = new Competencia();
                        c.setId(ids.incrementAndGet());
                        c.setNome(NormalizadorCompetencia.nomeVisivel(inv.getArgument(0)));
                        c.setNomeNormalizado(chave);
                        catalogo.add(c);
                        return c;
                    });
        });
    }

    private static CompetenciaNivelRequest c(String nome, int nivel) {
        return new CompetenciaNivelRequest(nome, nivel);
    }

    @Test
    void substituirGuardaCompetenciasComNivel() {
        List<CompetenciaNivelResponse> resposta =
                servico.substituir(estudante, List.of(c("Java", 4), c("Docker", 2)));

        assertThat(resposta).extracting(CompetenciaNivelResponse::nome, CompetenciaNivelResponse::nivel)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("Java", 4),
                        org.assertj.core.groups.Tuple.tuple("Docker", 2));
        assertThat(estudante.getCompetencias()).hasSize(2);
    }

    @Test
    void substituirAtualizaNivelSemRecriarARelacao() {
        servico.substituir(estudante, List.of(c("Java", 2)));
        EstudanteCompetencia original = estudante.getCompetencias().iterator().next();

        servico.substituir(estudante, List.of(c("java", 5)));

        assertThat(estudante.getCompetencias()).containsExactly(original);
        assertThat(original.getNivel()).isEqualTo((short) 5);
    }

    @Test
    void substituirRejeitaRepetidasQueSoDiferemEmAcentos() {
        assertThatThrownBy(() -> servico.substituir(estudante,
                List.of(c("Comunicação", 3), c("comunicacao", 4))))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("A competência \"comunicacao\" está repetida.");
    }

    @Test
    void substituirRejeitaMaisDeTrinta() {
        List<CompetenciaNivelRequest> muitas = new ArrayList<>();
        for (int i = 0; i < 31; i++) {
            muitas.add(c("Competência " + i, 3));
        }

        assertThatThrownBy(() -> servico.substituir(estudante, muitas))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("Pode indicar no máximo 30 competências.");
    }

    @Test
    void substituirComListaVaziaRemoveTodas() {
        servico.substituir(estudante, List.of(c("Java", 3)));

        servico.substituir(estudante, List.of());

        assertThat(estudante.getCompetencias()).isEmpty();
    }

    @Test
    void substituirMarcaVetor() {
        servico.substituir(estudante, List.of(c("Java", 2)));
        verify(marcador).estudante(10L);
    }
}
