package com.insutec.gestao_estagios.vagas.service;

import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.ia.vetores.MarcadorVetores;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.dto.EditarVagaRequest;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.entity.VagaAlteracao;
import com.insutec.gestao_estagios.vagas.repository.VagaAlteracaoRepository;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import com.insutec.gestao_estagios.competencias.entity.Competencia;
import com.insutec.gestao_estagios.competencias.repository.CompetenciaRepository;
import com.insutec.gestao_estagios.cursos.entity.Curso;
import com.insutec.gestao_estagios.cursos.repository.CursoRepository;
import com.insutec.gestao_estagios.ia.compatibilidade.ServicoCompatibilidade;
import com.insutec.gestao_estagios.vagas.dto.VagaCompetenciaRequest;
import com.insutec.gestao_estagios.vagas.eventos.VagaAlterada;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EdicaoVagaServiceTest {

    @Mock private VagaRepository vagas;
    @Mock private EmpresaAtual empresaAtual;
    @Mock private CandidaturaRepository candidaturas;
    @Mock private VagaAlteracaoRepository alteracoes;
    @Mock private UsuarioRepository usuarios;
    @Mock private UsuarioAtual usuarioAtual;
    @Mock private MarcadorVetores marcador;
    @Mock private ApplicationEventPublisher eventos;
    @Mock private CompetenciaRepository catalogo;
    @Mock private CursoRepository cursosRepo;

    private EdicaoVagaService servico;
    private final Authentication rh = new TestingAuthenticationToken("5", null, "ROLE_EMPRESA");
    private Empresa empresa;
    private Vaga vaga;

    @BeforeEach
    void preparar() {
        servico = new EdicaoVagaService(vagas, empresaAtual, candidaturas, alteracoes, usuarios, usuarioAtual,
                new VagaService(null, null, null, null, null), new RequisitosVaga(catalogo, cursosRepo), marcador,
                org.mockito.Mockito.mock(ServicoCompatibilidade.class), eventos);
        empresa = new Empresa();
        empresa.setId(10L);
        empresa.setNome("Tech Angola");
        vaga = new Vaga();
        vaga.setId(3L);
        vaga.setEmpresa(empresa);
        vaga.setTitulo("Backend Java");
        vaga.setDescricao("APIs REST.");
        vaga.setRequisitos("Java");
        vaga.setAreaFormacao("Informática");
        vaga.setModalidade("REMOTO");
        vaga.setLocalizacao("Luanda");
        vaga.setNumeroVagas(2);
        vaga.setDataLimiteCandidatura(LocalDate.now().plusDays(10));
        vaga.setEstado(EstadoVaga.PUBLICADA);
        lenient().when(empresaAtual.obter(rh)).thenReturn(empresa);
        lenient().when(vagas.findByIdParaAtualizar(3L)).thenReturn(Optional.of(vaga));
        lenient().when(vagas.findById(3L)).thenReturn(Optional.of(vaga));
        lenient().when(usuarioAtual.id(rh)).thenReturn(5L);
        lenient().when(usuarios.getReferenceById(5L)).thenReturn(new Usuario());
    }

    private EditarVagaRequest pedido(String titulo, String descricao, String modalidade, int lugares, LocalDate limite, Boolean confirmar) {
        return new EditarVagaRequest(titulo, descricao, "Java", "Informática", modalidade, "Luanda", lugares, limite, confirmar, null, null, null, null, null);
    }

    private void ativas(long n) {
        lenient().when(candidaturas.countByVaga_IdAndEstadoIn(eq(3L), argThat((Collection<EstadoCandidatura> c) -> c != null && c.contains(EstadoCandidatura.SUBMETIDA))))
                .thenReturn(n);
    }

    private void ocupados(long n) {
        lenient().when(candidaturas.countByVaga_IdAndEstadoIn(eq(3L), argThat((Collection<EstadoCandidatura> c) -> c != null && c.contains(EstadoCandidatura.CONFIRMADA))))
                .thenReturn(n);
    }

    @SuppressWarnings("unchecked")
    private List<VagaAlteracao> gravadas() {
        ArgumentCaptor<Iterable<VagaAlteracao>> c = ArgumentCaptor.forClass(Iterable.class);
        verify(alteracoes).saveAll(c.capture());
        return (List<VagaAlteracao>) c.getValue();
    }

    @Test
    void editarRascunhoMudaTudoSemHistorico() {
        vaga.setEstado(EstadoVaga.RASCUNHO);
        var r = servico.editar(3L, pedido("Frontend", "Nova.", "PRESENCIAL", 5, LocalDate.now().plusDays(3), null), rh);
        assertThat(r.titulo()).isEqualTo("Frontend");
        assertThat(vaga.getModalidade()).isEqualTo("PRESENCIAL");
        assertThat(vaga.getDataLimiteCandidatura()).isEqualTo(LocalDate.now().plusDays(3));
        verify(alteracoes, never()).saveAll(anyIterable());
    }

    @Test
    void editarPublicadaSimplesGravaComHistorico() {
        ativas(4);
        ocupados(0);
        LocalDate depois = vaga.getDataLimiteCandidatura().plusDays(5);
        servico.editar(3L, pedido("Backend Java", "Outra descrição.", "REMOTO", 2, depois, null), rh);
        assertThat(gravadas()).extracting(VagaAlteracao::getCampo).containsExactly("descricao", "dataLimiteCandidatura");
        assertThat(gravadas().get(0).getAntes()).isEqualTo("APIs REST.");
        assertThat(gravadas().get(1).getDepois()).isEqualTo(depois.toString());
    }

    @Test
    void editarPublicadaCriticaComAtivasSemConfirmarDa409() {
        ativas(4);
        ocupados(0);
        assertThatThrownBy(() -> servico.editar(3L, pedido("Backend Sénior", "APIs REST.", "PRESENCIAL", 2, vaga.getDataLimiteCandidatura(), null), rh))
                .isInstanceOfSatisfying(AlteracoesCriticasException.class, e -> {
                    assertThat(e.getCamposCriticos()).containsExactly("titulo", "modalidade");
                    assertThat(e.getCandidatosAtivos()).isEqualTo(4);
                    assertThat(e.getMessage()).isEqualTo("Estas alterações vão ser comunicadas aos candidatos ativos.");
                });
        assertThat(vaga.getTitulo()).isEqualTo("Backend Java");
        verify(alteracoes, never()).saveAll(anyIterable());
    }

    @Test
    void editarPublicadaCriticaComConfirmarGrava() {
        ativas(4);
        ocupados(0);
        servico.editar(3L, pedido("Backend Sénior", "APIs REST.", "PRESENCIAL", 2, vaga.getDataLimiteCandidatura(), true), rh);
        assertThat(vaga.getTitulo()).isEqualTo("Backend Sénior");
        assertThat(gravadas()).extracting(VagaAlteracao::getCampo).containsExactly("titulo", "modalidade");
    }

    @Test
    void editarPublicadaCriticaSemAtivasGravaSemConfirmar() {
        ativas(0);
        ocupados(0);
        servico.editar(3L, pedido("Backend Sénior", "APIs REST.", "REMOTO", 2, vaga.getDataLimiteCandidatura(), null), rh);
        assertThat(vaga.getTitulo()).isEqualTo("Backend Sénior");
    }

    @Test
    void dataLimiteSoAdia() {
        ativas(0);
        ocupados(0);
        assertThatThrownBy(() -> servico.editar(3L, pedido("Backend Java", "APIs REST.", "REMOTO", 2, vaga.getDataLimiteCandidatura().minusDays(1), null), rh))
                .isInstanceOf(RegraNegocioException.class).hasMessage("A data-limite só pode ser adiada.");
    }

    @Test
    void lugaresNaoDescemAbaixoDeOfertasEConfirmadas() {
        ativas(0);
        ocupados(3);
        vaga.setNumeroVagas(5);
        assertThatThrownBy(() -> servico.editar(3L, pedido("Backend Java", "APIs REST.", "REMOTO", 2, vaga.getDataLimiteCandidatura(), null), rh))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Não pode ter menos lugares do que ofertas e confirmações (3).");
    }

    @Test
    void encerradaNaoSeAltera() {
        vaga.setEstado(EstadoVaga.ENCERRADA);
        assertThatThrownBy(() -> servico.editar(3L, pedido("X", "Y", "REMOTO", 2, vaga.getDataLimiteCandidatura(), null), rh))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Não é possível alterar uma vaga encerrada.");
    }

    @Test
    void outraEmpresa404() {
        Empresa outra = new Empresa();
        outra.setId(99L);
        when(empresaAtual.obter(rh)).thenReturn(outra);
        assertThatThrownBy(() -> servico.editar(3L, pedido("X", "Y", "REMOTO", 2, vaga.getDataLimiteCandidatura(), null), rh))
                .isInstanceOf(RecursoNaoEncontradoException.class).hasMessage("Vaga não encontrada.");
        assertThatThrownBy(() -> servico.obterMinha(3L, rh)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void obterMinhaEmRascunho() {
        vaga.setEstado(EstadoVaga.RASCUNHO);
        assertThat(servico.obterMinha(3L, rh).estado()).isEqualTo(EstadoVaga.RASCUNHO);
    }

    @Test
    void modalidadeInvalida() {
        vaga.setEstado(EstadoVaga.RASCUNHO);
        assertThatThrownBy(() -> servico.editar(3L, pedido("X", "Y", "voador", 2, vaga.getDataLimiteCandidatura(), null), rh))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Modalidade inválida. Utilize PRESENCIAL, REMOTO ou HIBRIDO.");
        verify(vagas, never()).save(any());
    }

    @Test
    void criticaConfirmadaPublicaEvento() {
        ativas(2);
        ocupados(0);
        servico.editar(3L, pedido("Backend Sénior", "APIs REST.", "PRESENCIAL", 2, vaga.getDataLimiteCandidatura(), true), rh);
        verify(eventos).publishEvent(new VagaAlterada(3L,
                List.of("título", "modalidade (Remoto → Presencial)"), 5L));
    }

    @Test
    void simplesNaoPublicaEvento() {
        ativas(2);
        ocupados(0);
        servico.editar(3L, pedido("Backend Java", "Outra.", "REMOTO", 2, vaga.getDataLimiteCandidatura(), null), rh);
        verify(eventos, never()).publishEvent(any());
    }

    @Test
    void criticaSemAtivasNaoPublicaEvento() {
        ativas(0);
        ocupados(0);
        servico.editar(3L, pedido("Backend Java", "APIs REST.", "HIBRIDO", 2, vaga.getDataLimiteCandidatura(), null), rh);
        verify(eventos, never()).publishEvent(any());
    }

    // ---------- revisão final: dados, competências e cursos numa só gravação ----------

    private EditarVagaRequest comListas(String titulo, String descricao, Boolean confirmar) {
        return new EditarVagaRequest(titulo, descricao, "Java", "Informática", "REMOTO", "Luanda", 2, vaga.getDataLimiteCandidatura(), confirmar,
                List.of(new VagaCompetenciaRequest(7L, true, 3)), List.of(1L),
                null, null, null);
    }

    private void catalogos() {
        var java = new Competencia();
        java.setId(7L);
        java.setNome("Java");
        lenient().when(catalogo.findAllById(anyIterable())).thenReturn(List.of(java));
        var inf = new Curso();
        inf.setId(1L);
        inf.setNome("Informática");
        inf.setAtivo(true);
        lenient().when(cursosRepo.findAllById(anyIterable())).thenReturn(List.of(inf));
    }

    @Test
    void criticasDosDadosCompetenciasECursosNumSo409SemGravarNada() {
        ativas(2);
        ocupados(0);
        catalogos();
        assertThatThrownBy(() -> servico.editar(3L, comListas("Backend Sénior", "Outra descrição.", null), rh))
                .isInstanceOfSatisfying(AlteracoesCriticasException.class,
                        e -> assertThat(e.getCamposCriticos()).containsExactly("titulo", "competencias", "cursosAlvo"));
        assertThat(vaga.getDescricao()).isEqualTo("APIs REST.");
        assertThat(vaga.getCompetencias()).isEmpty();
        assertThat(vaga.getCursosAlvo()).isEmpty();
        verify(alteracoes, never()).saveAll(anyIterable());
        verify(eventos, never()).publishEvent(any());
    }

    @Test
    void comConfirmarUmSoAvisoEUmaLinhaPorCampo() {
        ativas(2);
        ocupados(0);
        catalogos();
        servico.editar(3L, comListas("Backend Sénior", "Outra descrição.", true), rh);
        assertThat(gravadas()).extracting(VagaAlteracao::getCampo).containsExactly("titulo", "descricao", "competencias", "cursosAlvo");
        assertThat(gravadas().get(2).getDepois()).isEqualTo("Java (obrigatória, 3)");
        assertThat(vaga.getCursosAlvo()).extracting(c -> c.getNome()).containsExactly("Informática");
        verify(eventos, org.mockito.Mockito.times(1)).publishEvent(new VagaAlterada(3L,
                List.of("título", "competências obrigatórias", "cursos-alvo"), 5L));
    }

    @Test
    void competenciaInexistenteDa422AntesDoAviso() {
        ativas(2);
        ocupados(0);
        lenient().when(catalogo.findAllById(anyIterable())).thenReturn(List.of());
        assertThatThrownBy(() -> servico.editar(3L, comListas("Backend Java", "APIs REST.", null), rh))
                .isInstanceOf(RegraNegocioException.class).hasMessage("Competência 7 não existe.");
    }

    @Test
    void rascunhoGravaAsListasSemHistorico() {
        vaga.setEstado(EstadoVaga.RASCUNHO);
        catalogos();
        servico.editar(3L, comListas("Backend Java", "APIs REST.", null), rh);
        assertThat(vaga.getCompetencias()).hasSize(1);
        assertThat(vaga.getCursosAlvo()).hasSize(1);
        verify(alteracoes, never()).saveAll(anyIterable());
    }
}

