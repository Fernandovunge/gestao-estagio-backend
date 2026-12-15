package com.insutec.gestao_estagios.cursos.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.cursos.dto.CursoRequest;
import com.insutec.gestao_estagios.cursos.dto.CursoResponse;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.cursos.repository.CursoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.instituicao;
import com.insutec.gestao_estagios.apoio.Fabrica;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CursoServiceTest {

    @Mock private CursoRepository cursoRepository;
    @Mock private ContaService contaService;
    @Mock private MarcadorVetores marcador;
    @InjectMocks private CursoService cursoService;

    private final Instituicao insutec = instituicao(1, "INSUTEC");
    private final Authentication coordenacao = autenticacao(3, "INSTITUICAO");

    @BeforeEach
    void preparar() {
        lenient().when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
    }

    private Curso curso(long id, Instituicao instituicao, boolean ativo) {
        Curso curso = new Curso();
        curso.setId(id);
        curso.setNome("Curso " + id);
        curso.setInstituicao(instituicao);
        curso.setAtivo(ativo);
        return curso;
    }

    @Test
    void criarCursoDuplicadoNaMesmaInstituicaoLancaDuplicado() {
        when(cursoRepository.existsByInstituicao_IdAndNomeIgnoreCase(1L, "Engenharia Informática"))
                .thenReturn(true);

        assertThatThrownBy(() -> cursoService.criar(
                new CursoRequest("  Engenharia Informática ", "EI"), coordenacao))
                .isInstanceOf(RecursoDuplicadoException.class);
    }

    @Test
    void obterAtivoRejeitaCursoInativo() {
        when(cursoRepository.findById(7L)).thenReturn(Optional.of(curso(7, insutec, false)));

        assertThatThrownBy(() -> cursoService.obterAtivo(7L, 1L))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O curso indicado não existe ou está inativo.");
    }

    @Test
    void obterAtivoRejeitaCursoDeOutraInstituicao() {
        when(cursoRepository.findById(7L))
                .thenReturn(Optional.of(curso(7, instituicao(2, "OUTRA"), true)));

        assertThatThrownBy(() -> cursoService.obterAtivo(7L, 1L))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void listarDevolveSoAtivos() {
        when(cursoRepository.findByInstituicao_IdAndAtivoTrueOrderByNome(1L))
                .thenReturn(List.of(curso(7, insutec, true)));

        List<CursoResponse> cursos = cursoService.listar(coordenacao, false);

        assertThat(cursos).extracting(CursoResponse::id).containsExactly(7L);
    }

    @Test
    void coordenacaoPedeTodosIncluindoInativos() {
        when(cursoRepository.findByInstituicao_IdOrderByNome(1L))
                .thenReturn(List.of(curso(7, insutec, true), curso(8, insutec, false)));

        assertThat(cursoService.listar(coordenacao, true)).extracting(CursoResponse::id).containsExactly(7L, 8L);
    }

    @Test
    void estudanteQuePedeTodosSoVeAtivos() {
        org.springframework.security.core.Authentication aluno = Fabrica.autenticacao(10, "ESTUDANTE");
        when(contaService.instituicaoDoAutor(aluno)).thenReturn(insutec);
        when(cursoRepository.findByInstituicao_IdAndAtivoTrueOrderByNome(1L)).thenReturn(List.of(curso(7, insutec, true)));

        assertThat(cursoService.listar(aluno, true)).extracting(CursoResponse::id).containsExactly(7L);
    }

    @Test
    void atualizarSemSiglaMantemASiglaAtual() {
        Curso curso = curso(7, insutec, true);
        curso.setSigla("EI");
        when(cursoRepository.findById(7L)).thenReturn(Optional.of(curso));
        when(cursoRepository.save(curso)).thenReturn(curso);

        cursoService.atualizar(7L, new CursoRequest("Engenharia Informática", null), coordenacao);

        assertThat(curso.getSigla()).isEqualTo("EI");
        assertThat(curso.getNome()).isEqualTo("Engenharia Informática");
    }

    @Test
    void atualizarComSiglaVaziaRetiraASigla() {
        Curso curso = curso(7, insutec, true);
        curso.setSigla("EI");
        when(cursoRepository.findById(7L)).thenReturn(Optional.of(curso));
        when(cursoRepository.save(curso)).thenReturn(curso);

        cursoService.atualizar(7L, new CursoRequest("Engenharia Informática", " "), coordenacao);

        assertThat(curso.getSigla()).isNull();
    }

    @Test
    void criarMarcaVetor() {
        when(cursoRepository.save(any(Curso.class))).thenAnswer(inv -> {
            Curso c = inv.getArgument(0);
            c.setId(12L);
            return c;
        });
        cursoService.criar(new CursoRequest("Enfermagem", "ENF"), coordenacao);
        verify(marcador).curso(12L);
    }

    @Test
    void atualizarMarcaVetor() {
        when(cursoRepository.findById(7L)).thenReturn(java.util.Optional.of(curso(7, insutec, true)));
        when(cursoRepository.save(any(Curso.class))).thenAnswer(inv -> inv.getArgument(0));
        cursoService.atualizar(7L, new CursoRequest("Enfermagem Geral", "ENF"), coordenacao);
        verify(marcador).curso(7L);
    }
}
