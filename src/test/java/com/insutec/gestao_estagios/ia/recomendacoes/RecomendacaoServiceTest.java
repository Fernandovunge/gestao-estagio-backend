package com.insutec.gestao_estagios.ia.recomendacoes;

import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.candidaturas.service.AcessoCandidatura;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.service.EstudanteAtual;
import com.insutec.gestao_estagios.ia.IaProperties;
import com.insutec.gestao_estagios.ia.compatibilidade.Leitor;
import com.insutec.gestao_estagios.ia.compatibilidade.ServicoCompatibilidade;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.CompatibilidadeResponse;
import com.insutec.gestao_estagios.ia.compatibilidade.dto.EstadoCompatibilidade;
import com.insutec.gestao_estagios.ia.vetores.EstadoVetor;
import com.insutec.gestao_estagios.ia.vetores.RepositorioVetores;
import com.insutec.gestao_estagios.ia.vetores.TipoVetor;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.vagas.dto.VagaResponse;
import com.insutec.gestao_estagios.vagas.entity.EstadoVaga;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import com.insutec.gestao_estagios.vagas.repository.VagaRepository;
import com.insutec.gestao_estagios.vagas.service.VagaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RecomendacaoServiceTest {

    private final EstudanteAtual estudanteAtual = mock(EstudanteAtual.class);
    private final CandidaturaRepository candidaturas = mock(CandidaturaRepository.class);
    private final VagaRepository vagaRepository = mock(VagaRepository.class);
    private final RepositorioVetores vetores = mock(RepositorioVetores.class);
    private final ServicoCompatibilidade compatibilidade = mock(ServicoCompatibilidade.class);
    private final VagaService vagaService = mock(VagaService.class);
    private final AcessoCandidatura acesso = mock(AcessoCandidatura.class);
    private final EstagioRepository estagios = mock(EstagioRepository.class);
    private final RecomendacaoService servico = new RecomendacaoService(estudanteAtual, candidaturas, vagaRepository,
            vetores, compatibilidade, vagaService, acesso, new IaProperties(), estagios);

    private final Authentication aluno = autenticacao(5, "ESTUDANTE");
    private Estudante estudante;
    private Empresa empresa;

    @BeforeEach
    void preparar() {
        estudante = new Estudante(usuario(5, "a@x.ao", "ESTUDANTE"), "INF5");
        estudante.setId(5L);
        empresa = new Empresa();
        empresa.setId(10L);
        empresa.setContaAtiva(true);
        empresa.setEstadoAprovacao(EstadoAprovacaoEmpresa.APROVADA);
        lenient().when(estudanteAtual.obter(aluno)).thenReturn(estudante);
        lenient().when(vetores.estado(TipoVetor.ESTUDANTE, 5L)).thenReturn(Optional.of(EstadoVetor.ATUALIZADO));
        lenient().when(vagaService.paraRespostaPublica(any())).thenAnswer(inv -> {
            Vaga v = inv.getArgument(0);
            return new VagaResponse(v.getId(), 10L, "Empresa", v.getTitulo(), null, null, null, null, null, 1,
                    v.getDataPublicacao(), null, v.getEstado(), null, null, List.of(), List.of(), null, null, null, false, null, false);
        });
    }

    private Vaga vaga(long id, int diasDesdePublicacao) {
        Vaga v = new Vaga();
        v.setId(id);
        v.setTitulo("Vaga " + id);
        v.setEmpresa(empresa);
        v.setEstado(EstadoVaga.PUBLICADA);
        v.setDataLimiteCandidatura(LocalDate.now(ZoneId.of("Africa/Luanda")).plusDays(5));
        v.setDataPublicacao(Instant.parse("2026-10-20T10:00:00Z").minusSeconds(86400L * diasDesdePublicacao));
        return v;
    }

    private static CompatibilidadeResponse com(Integer valor) {
        return new CompatibilidadeResponse(EstadoCompatibilidade.CALCULADA, valor, true, List.of(), null,
                List.of(), null, List.of(), Instant.now(), valor == null ? null : valor.doubleValue());
    }

    private void tresVagas() {
        Vaga v1 = vaga(1, 0);   // 60
        Vaga v2 = vaga(2, 5);   // 90, mais antiga
        Vaga v3 = vaga(3, 1);   // 90, mais recente
        when(vetores.vagasAbertasMaisProximas(eq(5L), any(LocalDate.class), eq(100))).thenReturn(List.of(1L, 2L, 3L));
        when(vagaRepository.findAllById(anyIterable())).thenReturn(List.of(v1, v2, v3));
        Map<Long, CompatibilidadeResponse> m = new HashMap<>();
        m.put(1L, com(60));
        m.put(2L, com(90));
        m.put(3L, com(90));
        when(compatibilidade.calcularParaVagas(eq(estudante), any(), eq(Leitor.ESTUDANTE))).thenReturn(m);
    }

    @Test
    void jaConfirmou() {
        when(estagios.existsByEstudante_IdAndEstadoNot(5L, EstadoEstagio.INTERROMPIDO)).thenReturn(true);
        RecomendacoesResponse r = servico.recomendadas(aluno, 0, 10);
        assertThat(r.estado()).isEqualTo(EstadoRecomendacoes.JA_CONFIRMOU);
        assertThat(r.itens()).isEmpty();
        assertThat(r.total()).isZero();
    }

    @Test
    void estagioInterrompidoVoltaATerRecomendacoes() {
        when(estagios.existsByEstudante_IdAndEstadoNot(5L, EstadoEstagio.INTERROMPIDO)).thenReturn(false);

        assertThat(servico.recomendadas(aluno, 0, 10).estado()).isNotEqualTo(EstadoRecomendacoes.JA_CONFIRMOU);
    }

    @Test
    void vetorPendenteACalcular() {
        when(vetores.estado(TipoVetor.ESTUDANTE, 5L)).thenReturn(Optional.of(EstadoVetor.PENDENTE));
        RecomendacoesResponse r = servico.recomendadas(aluno, 0, 10);
        assertThat(r.estado()).isEqualTo(EstadoRecomendacoes.A_CALCULAR);
        assertThat(r.itens()).isEmpty();
    }

    @Test
    void ordenaPorCompatibilidadeEDepoisPorPublicacao() {
        tresVagas();
        RecomendacoesResponse r = servico.recomendadas(aluno, 0, 10);
        assertThat(r.estado()).isEqualTo(EstadoRecomendacoes.PRONTO);
        assertThat(r.itens()).extracting(i -> i.vaga().id()).containsExactly(3L, 2L, 1L);
        assertThat(r.total()).isEqualTo(3);
        assertThat(r.pagina()).isZero();
        assertThat(r.tamanho()).isEqualTo(10);
    }

    @Test
    void pagina() {
        tresVagas();
        RecomendacoesResponse r = servico.recomendadas(aluno, 1, 2);
        assertThat(r.itens()).extracting(i -> i.vaga().id()).containsExactly(1L);
        assertThat(r.total()).isEqualTo(3);
    }

    @Test
    void vetorPendenteComOAnteriorMostraAsRecomendacoes() {
        when(vetores.estado(TipoVetor.ESTUDANTE, 5L)).thenReturn(Optional.of(EstadoVetor.PENDENTE));
        when(vetores.temVetorDoModelo(TipoVetor.ESTUDANTE, 5L)).thenReturn(true);
        tresVagas();
        RecomendacoesResponse r = servico.recomendadas(aluno, 0, 10);
        assertThat(r.estado()).isEqualTo(EstadoRecomendacoes.PRONTO);
        assertThat(r.itens()).extracting(i -> i.vaga().id()).containsExactly(3L, 2L, 1L);
    }

    @Test
    void avisaQueOPerfilEstaAAtualizarSoComAIaLigada() {
        tresVagas();
        when(vetores.perfilPorAtualizar(5L)).thenReturn(true);
        assertThat(servico.recomendadas(aluno, 0, 10).aAtualizar()).isFalse();

        IaProperties ligada = new IaProperties();
        ligada.setChave("x");
        RecomendacaoService comIa = new RecomendacaoService(estudanteAtual, candidaturas, vagaRepository, vetores,
                compatibilidade, vagaService, acesso, ligada, estagios);
        assertThat(comIa.recomendadas(aluno, 0, 10).aAtualizar()).isTrue();
    }

    @Test
    void semTextoUsaRecentes() {
        when(vetores.estado(TipoVetor.ESTUDANTE, 5L)).thenReturn(Optional.of(EstadoVetor.SEM_TEXTO));
        when(vetores.vagasAbertasRecentes(eq(5L), any(LocalDate.class), eq(100))).thenReturn(List.of());
        when(vagaRepository.findAllById(anyIterable())).thenReturn(List.of());
        when(compatibilidade.calcularParaVagas(any(), any(), any())).thenReturn(Map.of());
        RecomendacoesResponse r = servico.recomendadas(aluno, 0, 10);
        assertThat(r.estado()).isEqualTo(EstadoRecomendacoes.PRONTO);
        verify(vetores, never()).vagasAbertasMaisProximas(anyLong(), any(), anyInt());
    }

    @Test
    void tamanhoForaDoLimite() {
        assertThatThrownBy(() -> servico.recomendadas(aluno, 0, 51))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("O tamanho da página deve estar entre 1 e 50.");
        assertThatThrownBy(() -> servico.recomendadas(aluno, 0, 0)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> servico.recomendadas(aluno, -1, 10)).isInstanceOf(ResponseStatusException.class);
    }

    // ---- Compatibilidade de uma vaga ----

    @Test
    void vagaFechadaSemCandidatura404() {
        Vaga v = vaga(7, 0);
        v.setEstado(EstadoVaga.ENCERRADA);
        when(vagaRepository.findById(7L)).thenReturn(Optional.of(v));
        assertThatThrownBy(() -> servico.compatibilidadeDaVaga(7L, aluno))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void vagaFechadaComCandidaturaDoEstudante() {
        Vaga v = vaga(7, 0);
        v.setEstado(EstadoVaga.ENCERRADA);
        when(vagaRepository.findById(7L)).thenReturn(Optional.of(v));
        when(candidaturas.existsByVaga_IdAndEstudante_Id(7L, 5L)).thenReturn(true);
        when(compatibilidade.calcular(estudante, v, Leitor.ESTUDANTE)).thenReturn(com(70));
        assertThat(servico.compatibilidadeDaVaga(7L, aluno).compatibilidade()).isEqualTo(70);
    }

    @Test
    void vagaAberta() {
        Vaga v = vaga(7, 0);
        when(vagaRepository.findById(7L)).thenReturn(Optional.of(v));
        when(compatibilidade.calcular(estudante, v, Leitor.ESTUDANTE)).thenReturn(com(70));
        assertThat(servico.compatibilidadeDaVaga(7L, aluno).compatibilidade()).isEqualTo(70);
    }

    // ---- Compatibilidade de uma candidatura ----

    private Candidatura candidatura(EstadoCandidatura estado, String guardado) {
        Vaga v = vaga(7, 0);
        Candidatura c = Candidatura.nova(v, estudante, null, estudante.getUsuario());
        ReflectionTestUtils.setField(c, "id", 40L);
        ReflectionTestUtils.setField(c, "estado", estado);
        ReflectionTestUtils.setField(c, "compatibilidade", guardado == null ? null : new BigDecimal(guardado));
        c.setElegivel(true);
        return c;
    }

    @Test
    void candidaturaAtualizaValorGuardadoQuandoDifere() {
        Authentication empresaAuth = autenticacao(9, "EMPRESA");
        Candidatura c = candidatura(EstadoCandidatura.SUBMETIDA, "50.00");
        when(acesso.paraLeitura(40L, empresaAuth)).thenReturn(c);
        when(compatibilidade.calcular(estudante, c.getVaga(), Leitor.EMPRESA)).thenReturn(com(80));

        assertThat(servico.compatibilidadeDaCandidatura(40L, empresaAuth).compatibilidade()).isEqualTo(80);
        verify(candidaturas).gravarResultado(40L, new BigDecimal("80.00"), true);
    }

    @Test
    void candidaturaComValorIgualNaoGrava() {
        Candidatura c = candidatura(EstadoCandidatura.SUBMETIDA, "80.00");
        when(acesso.paraLeitura(40L, aluno)).thenReturn(c);
        when(compatibilidade.calcular(estudante, c.getVaga(), Leitor.ESTUDANTE)).thenReturn(com(80));

        servico.compatibilidadeDaCandidatura(40L, aluno);
        verify(candidaturas, never()).gravarResultado(anyLong(), any(), any());
    }

    @Test
    void candidaturaConfirmadaTambemGrava() {
        // Decisão de 2026-12-12: a lista da empresa (valor gravado) bate sempre com o painel (calculado na hora).
        Candidatura c = candidatura(EstadoCandidatura.CONFIRMADA, "50.00");
        when(acesso.paraLeitura(40L, aluno)).thenReturn(c);
        when(compatibilidade.calcular(estudante, c.getVaga(), Leitor.ESTUDANTE)).thenReturn(com(80));

        servico.compatibilidadeDaCandidatura(40L, aluno);
        verify(candidaturas).gravarResultado(40L, new BigDecimal("80.00"), true);
    }

    private static CompatibilidadeResponse excluida() {
        return new CompatibilidadeResponse(EstadoCompatibilidade.CALCULADA, null, false,
                List.of("A vaga exige o 5.º ano; indicou o 4.º."), null, List.of(), null, List.of(), Instant.now(),
                null);
    }

    @Test
    void recomendacoesExcluemNaoElegiveis() {
        Vaga v1 = vaga(1, 0);
        Vaga v2 = vaga(2, 0);
        when(vetores.vagasAbertasMaisProximas(eq(5L), any(LocalDate.class), eq(100))).thenReturn(List.of(1L, 2L));
        when(vagaRepository.findAllById(anyIterable())).thenReturn(List.of(v1, v2));
        when(compatibilidade.calcularParaVagas(eq(estudante), any(), eq(Leitor.ESTUDANTE)))
                .thenReturn(Map.of(1L, com(60), 2L, excluida()));

        RecomendacoesResponse r = servico.recomendadas(aluno, 0, 10);

        assertThat(r.itens()).extracting(i -> i.vaga().id()).containsExactly(1L);
        assertThat(r.total()).isEqualTo(1);
    }

    @Test
    void candidaturaGravaElegibilidadeQuandoMuda() {
        Candidatura c = candidatura(EstadoCandidatura.SUBMETIDA, null);
        when(acesso.paraLeitura(40L, aluno)).thenReturn(c);
        when(compatibilidade.calcular(estudante, c.getVaga(), Leitor.ESTUDANTE)).thenReturn(excluida());

        servico.compatibilidadeDaCandidatura(40L, aluno);
        verify(candidaturas).gravarResultado(40L, null, false);
    }
}
