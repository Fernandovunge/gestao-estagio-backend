package com.insutec.gestao_estagios.candidaturas.service;

import static org.mockito.Mockito.mock;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import com.insutec.gestao_estagios.candidaturas.dto.HistoricoResponse;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.entity.OrigemTransicao;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estudantes.dto.EstadoCv;
import com.insutec.gestao_estagios.estudantes.dto.CompletudeResponse;
import com.insutec.gestao_estagios.estudantes.dto.PerfilEstudanteResponse;
import com.insutec.gestao_estagios.estudantes.service.CvService;
import com.insutec.gestao_estagios.estudantes.service.PerfilEstudanteService;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.instituicao;
import static com.insutec.gestao_estagios.candidaturas.service.Cenario.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConsultaCandidaturaServiceTest {

    @Mock private CandidaturaRepository candidaturaRepository;
    @Mock private EmpresaAtual empresaAtual;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ContaService contaService;
    @Mock private PerfilEstudanteService perfilService;
    @Mock private CvService cvService;

    private ConsultaCandidaturaService servico;
    private Candidatura candidatura;

    private final Authentication aluno = autenticacao(10, "ESTUDANTE");
    private final Authentication rh = autenticacao(20, "EMPRESA");
    private final Authentication coordenacao = autenticacao(30, "INSTITUICAO");

    @BeforeEach
    void preparar() {
        UsuarioAtual usuarioAtual = new UsuarioAtual(usuarioRepository);
        AcessoCandidatura acesso = new AcessoCandidatura(candidaturaRepository, empresaAtual, usuarioAtual, contaService);
        servico = new ConsultaCandidaturaService(acesso, candidaturaRepository, new CandidaturaMapper(mock(EstagioRepository.class)),
                usuarioAtual, empresaAtual, contaService, perfilService, cvService,
                mock(com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository.class));

        candidatura = candidatura(1, vaga(5, empresa(3), 1), estudante(10), EstadoCandidatura.SUBMETIDA);
        candidatura.mudarPara(EstadoCandidatura.NAO_SELECIONADA, "x", OrigemTransicao.EMPRESA, null, "Perfil fraco.");
        candidatura.setObservacoesInternas("Perfil fraco.");
        lenient().when(candidaturaRepository.findById(1L)).thenReturn(Optional.of(candidatura));
        lenient().when(empresaAtual.obter(rh)).thenReturn(empresa(3));
        lenient().when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(INSUTEC);
    }

    @Test
    void estudanteNaoVeObservacoesInternas() {
        assertThat(servico.detalhe(1L, aluno).observacoesInternas()).isNull();
    }

    @Test
    void empresaVeObservacoes() {
        assertThat(servico.detalhe(1L, rh).observacoesInternas()).isEqualTo("Perfil fraco.");
    }

    @Test
    void coordenacaoVeObservacoes() {
        assertThat(servico.detalhe(1L, coordenacao).observacoesInternas()).isEqualTo("Perfil fraco.");
    }

    @Test
    void historicoParaEstudanteOmiteObservacoesDaEmpresa() {
        candidatura = candidatura(1, vaga(5, empresa(3), 1), estudante(10), EstadoCandidatura.SUBMETIDA);
        candidatura.mudarPara(EstadoCandidatura.EM_ENTREVISTA, "x", OrigemTransicao.EMPRESA, null, "Nota interna");
        candidatura.mudarPara(EstadoCandidatura.RETIRADA, "x", OrigemTransicao.SISTEMA, null, "Retirada pelo sistema");
        when(candidaturaRepository.findById(1L)).thenReturn(Optional.of(candidatura));

        List<HistoricoResponse> paraAluno = servico.historico(1L, aluno);
        List<HistoricoResponse> paraEmpresa = servico.historico(1L, rh);

        assertThat(paraAluno).extracting(HistoricoResponse::observacao)
                .containsExactly(null, null, "Retirada pelo sistema");
        assertThat(paraEmpresa).extracting(HistoricoResponse::observacao)
                .containsExactly(null, "Nota interna", "Retirada pelo sistema");
    }

    @Test
    void coordenacaoDeOutraInstituicaoRecebe404() {
        when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(instituicao(2, "OUTRA"));

        assertThatThrownBy(() -> servico.detalhe(1L, coordenacao))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void candidatoVemSemDocumentacao() {
        PerfilEstudanteResponse perfil = new PerfilEstudanteResponse(10L, "Aluno", "a@x.ao", "INF10", null, null,
                null, null, null, false, null, null, List.of(), List.of(), null,
                new SituacaoDocumental(true, false, List.of(), List.of("Declaração"), List.of()),
                new CompletudeResponse(50, List.of()), null, null, List.of(), EstadoCv.NAO_PARECE_CV);
        when(perfilService.obterDoEstudante(10L)).thenReturn(perfil);

        PerfilEstudanteResponse r = servico.candidato(1L, rh);

        assertThat(r.documentacao()).isNull();
        assertThat(r.cvEstado()).isNull();
        assertThat(r.nomeCompleto()).isEqualTo("Aluno");
        assertThat(r.completude().percentagem()).isEqualTo(50);
    }

    @Test
    void empresaDeFora404NoCandidato() {
        when(empresaAtual.obter(rh)).thenReturn(empresa(99));

        assertThatThrownBy(() -> servico.candidato(1L, rh))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void ordenarPorCompatibilidadeUsaConsultaPropria() {
        PageRequest pagina = PageRequest.of(0, 20);
        when(candidaturaRepository.daEmpresaPorCompatibilidade(3L, null, null, pagina)).thenReturn(Page.empty());
        servico.daEmpresa(null, null, "compatibilidade", pagina, rh);
        verify(candidaturaRepository).daEmpresaPorCompatibilidade(3L, null, null, pagina);
        verify(candidaturaRepository, never()).daEmpresa(any(), any(), any(), any());
    }

    @Test
    void semOrdenarUsaConsultaHabitual() {
        PageRequest pagina = PageRequest.of(0, 20);
        when(candidaturaRepository.daEmpresa(3L, null, null, pagina)).thenReturn(Page.empty());
        servico.daEmpresa(null, null, null, pagina, rh);
        verify(candidaturaRepository).daEmpresa(3L, null, null, pagina);
    }

    @Test
    void ordenacaoInvalida400() {
        assertThatThrownBy(() -> servico.daEmpresa(null, null, "xpto", PageRequest.of(0, 20), rh))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Ordenação inválida. Utilize compatibilidade.");
    }
}
