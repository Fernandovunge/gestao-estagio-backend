package com.insutec.gestao_estagios.estudantes.service;

import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.cursos.service.CursoService;
import com.insutec.gestao_estagios.estudantes.dto.AtualizarEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteRegistadoResponse;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteResponse;
import com.insutec.gestao_estagios.estudantes.dto.ResgistroEstudanteRequest;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.entity.Turno;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.*;
import com.insutec.gestao_estagios.identity.service.AlteracaoEmailConsulta;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EstudanteServiceTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private EstudanteRepository estudanteRepository;
    @Mock private ContaService contaService;
    @Mock private CursoService cursoService;
    @Mock private MarcadorVetores marcador;
    @Mock private AlteracaoEmailConsulta emailPendente;
    @InjectMocks private EstudanteService estudanteService;

    private final Instituicao insutec = instituicao(1, "INSUTEC");
    private final Authentication coordenacao = autenticacao(3, "INSTITUICAO");

    @BeforeEach
    void preparar() {
        lenient().when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(insutec);
        lenient().when(estudanteRepository.save(any(Estudante.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    private void contaCriadaCom(String senha) {
        Usuario usuario = usuario(10, "aluno@insutec.ao", "ESTUDANTE");
        when(contaService.criarConta(any())).thenReturn(new ContaService.ContaCriada(usuario, senha));
    }

    private Curso curso(long id, String nome) {
        Curso curso = new Curso();
        curso.setId(id);
        curso.setNome(nome);
        curso.setInstituicao(insutec);
        curso.setAtivo(true);
        return curso;
    }

    @Test
    void registoUsaSenhaTemporariaENaoONumero() {
        contaCriadaCom("Tmp7xKq2PzRb");

        EstudanteRegistadoResponse resposta = estudanteService.registarEstudante(
                new ResgistroEstudanteRequest("Aluno", "aluno@insutec.ao", "INF2024A01", null, null, null, null, null, null, null, null, null),
                coordenacao);

        ArgumentCaptor<ContaService.NovaConta> pedido = ArgumentCaptor.forClass(ContaService.NovaConta.class);
        verify(contaService).criarConta(pedido.capture());
        assertThat(pedido.getValue().papel()).isEqualTo("ESTUDANTE");
        assertThat(pedido.getValue().instituicao()).isSameAs(insutec);
        assertThat(resposta.senhaTemporaria()).isEqualTo("Tmp7xKq2PzRb")
                .isNotEqualTo("INF2024A01");
        assertThat(resposta.numeroEstudante()).isEqualTo("INF2024A01");
    }

    @Test
    void registoComCursoInativoLancaRegraNegocio() {
        when(cursoService.obterAtivo(7L, 1L))
                .thenThrow(new RegraNegocioException("O curso indicado não existe ou está inativo."));

        assertThatThrownBy(() -> estudanteService.registarEstudante(
                new ResgistroEstudanteRequest("Aluno", "aluno@insutec.ao", "INF1", 7L, (short) 2, null, null, null, null, null, null, null),
                coordenacao))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void registoComCursoGuardaCursoEAno() {
        contaCriadaCom("Tmp7xKq2PzRb");
        when(cursoService.obterAtivo(7L, 1L)).thenReturn(curso(7, "Engenharia Informática"));

        EstudanteRegistadoResponse resposta = estudanteService.registarEstudante(
                new ResgistroEstudanteRequest("Aluno", "aluno@insutec.ao", "INF1", 7L, (short) 3, null, null, null, null, null, null, null),
                coordenacao);

        assertThat(resposta.cursoId()).isEqualTo(7L);
        assertThat(resposta.cursoNome()).isEqualTo("Engenharia Informática");
        assertThat(resposta.anoCurricular()).isEqualTo((short) 3);
    }

    @Test
    void registoSemCursoEhPermitido() {
        contaCriadaCom("Tmp7xKq2PzRb");

        EstudanteRegistadoResponse resposta = estudanteService.registarEstudante(
                new ResgistroEstudanteRequest("Aluno", "aluno@insutec.ao", "INF1", null, null, null, null, null, null, null, null, null),
                coordenacao);

        assertThat(resposta.cursoId()).isNull();
    }

    @Test
    void atualizarMudaCursoEAno() {
        Usuario usuario = usuario(10, "aluno@insutec.ao", "ESTUDANTE");
        Estudante estudante = new Estudante(usuario, "INF1");
        estudante.setId(10L);
        estudante.setInstituicao(insutec);
        when(estudanteRepository.findById(10L)).thenReturn(Optional.of(estudante));
        when(cursoService.obterAtivo(8L, 1L)).thenReturn(curso(8, "Gestão"));

        EstudanteResponse resposta = estudanteService.atualizarEstudante(10L,
                new AtualizarEstudanteRequest("Aluno Novo", 8L, (short) 4, null, null, null, null, null, null, null));

        assertThat(resposta.cursoNome()).isEqualTo("Gestão");
        assertThat(resposta.anoCurricular()).isEqualTo((short) 4);
        assertThat(resposta.nomeCompleto()).isEqualTo("Aluno Novo");
    }

    @Test
    void atualizarSemCursoNemAnoMantemOsAtuais() {
        Usuario usuario = usuario(10, "aluno@insutec.ao", "ESTUDANTE");
        Estudante estudante = new Estudante(usuario, "INF1");
        estudante.setId(10L);
        estudante.setInstituicao(insutec);
        Curso atual = curso(7, "Engenharia Informática");
        estudante.setCurso(atual);
        estudante.setAnoCurricular((short) 3);
        when(estudanteRepository.findById(10L)).thenReturn(Optional.of(estudante));

        EstudanteResponse resposta = estudanteService.atualizarEstudante(10L,
                new AtualizarEstudanteRequest("Aluno Novo", null, null, null, null, null, null, null, null, null));

        assertThat(estudante.getCurso()).isSameAs(atual);
        assertThat(resposta.anoCurricular()).isEqualTo((short) 3);
        assertThat(resposta.nomeCompleto()).isEqualTo("Aluno Novo");
    }

    @Test
    void registoGuardaOsDadosOpcionais() {
        contaCriadaCom("Tmp7xKq2PzRb");
        ArgumentCaptor<Estudante> guardado = ArgumentCaptor.forClass(Estudante.class);

        estudanteService.registarEstudante(new ResgistroEstudanteRequest("Aluno", "aluno@insutec.ao", "INF1", null, null,
                "923456789", "000123456 lA 042", " EISI-4A ", Turno.POS_LABORAL, "Maria Vunge", "Mãe", "923456780"),
                coordenacao);

        verify(estudanteRepository).save(guardado.capture());
        Estudante e = guardado.getValue();
        assertThat(e.getUsuario().getTelefone()).isEqualTo("+244 923 456 789");
        assertThat(e.getNumeroBi()).isEqualTo("000123456LA042");
        assertThat(e.getTurma()).isEqualTo("EISI-4A");
        assertThat(e.getTurno()).isEqualTo(Turno.POS_LABORAL);
        assertThat(e.getEmergenciaNome()).isEqualTo("Maria Vunge");
        assertThat(e.getEmergenciaParentesco()).isEqualTo("Mãe");
        assertThat(e.getEmergenciaTelefone()).isEqualTo("+244 923 456 780");
    }

    @Test
    void registoComBiRepetidoRecusaSemCriarConta() {
        when(estudanteRepository.existsByNumeroBi("000123456LA042")).thenReturn(true);

        assertThatThrownBy(() -> estudanteService.registarEstudante(new ResgistroEstudanteRequest("Aluno", "aluno@insutec.ao",
                "INF1", null, null, null, "000123456la042", null, null, null, null, null), coordenacao))
                .isInstanceOf(RecursoDuplicadoException.class)
                .hasMessage("Já existe um estudante com este n.º do BI.");
        verify(contaService, org.mockito.Mockito.never()).criarConta(any());
    }

    @Test
    void registoMarcaVetor() {
        contaCriadaCom("Tmp7xKq2PzRb");
        EstudanteRegistadoResponse resposta = estudanteService.registarEstudante(
                new ResgistroEstudanteRequest("Aluno", "aluno@insutec.ao", "INF1", null, null, null, null, null, null, null, null, null), coordenacao);
        assertThat(resposta.numeroEstudante()).isEqualTo("INF1");
        verify(marcador).estudante(10L);
    }

    @Test
    void atualizarMarcaVetor() {
        Estudante estudante = new Estudante(usuario(10, "aluno@insutec.ao", "ESTUDANTE"), "INF1");
        estudante.setId(10L);
        estudante.setInstituicao(insutec);
        when(estudanteRepository.findById(10L)).thenReturn(Optional.of(estudante));
        estudanteService.atualizarEstudante(10L,
                new AtualizarEstudanteRequest("Aluno", null, null, null, null, null, null, null, null, null));
        verify(marcador).estudante(10L);
    }
}
