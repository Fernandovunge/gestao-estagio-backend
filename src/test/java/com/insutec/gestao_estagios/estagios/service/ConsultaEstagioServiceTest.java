package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.documentos.dto.SituacaoDocumental;
import com.insutec.gestao_estagios.documentos.service.DocumentacaoService;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estagios.dto.FiltroEstagios;
import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoPedido;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.repository.HistoricoEstagioRepository;
import com.insutec.gestao_estagios.estagios.repository.PedidoInterrupcaoRepository;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.*;
import com.insutec.gestao_estagios.estagios.CenarioEstagio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConsultaEstagioServiceTest {

    @Mock private EstagioRepository estagioRepository;
    @Mock private HistoricoEstagioRepository historicoRepository;
    @Mock private PedidoInterrupcaoRepository pedidoRepository;
    @Mock private DocumentacaoService documentacaoService;
    @Mock private EmpresaAtual empresaAtual;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ContaService contaService;
    @Mock private ProntidaoPlano prontidaoPlano;

    private ConsultaEstagioService consulta;

    @BeforeEach
    void preparar() {
        UsuarioAtual usuarioAtual = new UsuarioAtual(usuarioRepository);
        AcessoEstagio acesso = new AcessoEstagio(estagioRepository, usuarioAtual, empresaAtual, contaService);
        consulta = new ConsultaEstagioService(estagioRepository, historicoRepository, pedidoRepository,
                documentacaoService, acesso, usuarioAtual, empresaAtual, contaService, prontidaoPlano,
                org.mockito.Mockito.mock(RecalculoPrazos.class), relogio("2026-11-05T10:00:00Z"),
                org.mockito.Mockito.mock(com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository.class),
                org.mockito.Mockito.mock(com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository.class));
        lenient().when(documentacaoService.situacao(10L))
                .thenReturn(new SituacaoDocumental(true, false, List.of(), List.of("BI"), List.of()));
        lenient().when(prontidaoPlano.pronto(org.mockito.ArgumentMatchers.any())).thenReturn(true);
    }

    @Test
    void detalheTrazPendenciasEAtrasado() {
        Estagio e = estagioPronto(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        when(estagioRepository.findById(1L)).thenReturn(Optional.of(e));
        when(pedidoRepository.findByEstagio_IdAndEstado(1L, EstadoPedido.ABERTO)).thenReturn(Optional.empty());

        EstagioResponse r = consulta.detalhe(1L, autenticacao(10, "ESTUDANTE"));

        assertThat(r.pendencias()).containsExactly("Documentos por validar: BI");
        assertThat(r.atrasado()).isTrue();
        assertThat(r.estado()).isEqualTo(EstadoEstagio.EM_PREPARACAO);
        assertThat(r.supervisor().nome()).isEqualTo("Utilizador 20");
        assertThat(r.numeroEstudante()).isEqualTo("INF10");
    }

    @Test
    void emCursoNaoTemPendencias() {
        Estagio e = estagioEmCurso(1, LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 29));
        when(estagioRepository.findById(1L)).thenReturn(Optional.of(e));

        EstagioResponse r = consulta.detalhe(1L, autenticacao(10, "ESTUDANTE"));

        assertThat(r.pendencias()).isEmpty();
        assertThat(r.atrasado()).isFalse();
    }

    @Test
    void meuSemEstagioDa404() {
        when(estagioRepository.findFirstByEstudante_IdOrderByIdDesc(10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> consulta.meu(autenticacao(10, "ESTUDANTE")))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Ainda não tem um estágio.");
    }

    @Test
    void listarDaEmpresaPassaEmpresaIdAoRepositorio() {
        Authentication rh = autenticacao(40, "EMPRESA");
        when(empresaAtual.obter(rh)).thenReturn(empresa(3));
        Page<Estagio> vazia = new PageImpl<>(List.of());
        when(estagioRepository.pesquisar(isNull(), eq(3L), isNull(), isNull(), isNull(), eq(EstadoEstagio.EM_CURSO),
                eq(false), eq(LocalDate.of(2026, 11, 5)), eq(false), eq(false), isNull(), isNull(), isNull(), eq(false), any(), any(), eq(false), isNull(), eq(false), eq(false), any())).thenReturn(vazia);

        consulta.listar(rh, new FiltroEstagios(EstadoEstagio.EM_CURSO, false, false, false, null, null, null), PageRequest.of(0, 20));

        verify(estagioRepository).pesquisar(isNull(), eq(3L), isNull(), isNull(), isNull(),
                eq(EstadoEstagio.EM_CURSO), eq(false), eq(LocalDate.of(2026, 11, 5)), eq(false), eq(false), isNull(), isNull(), isNull(), eq(false), any(), any(), eq(false), isNull(), eq(false), eq(false), any());
    }

    @Test
    void coordenacaoPassaOsFiltrosNovos() {
        Authentication coord = autenticacao(50, "INSTITUICAO");
        when(contaService.instituicaoDoAutor(coord)).thenReturn(CenarioEstagio.INSUTEC);
        when(estagioRepository.pesquisar(any(), any(), any(), any(), any(), any(), anyBoolean(), any(), anyBoolean(), anyBoolean(), any(), any(), any(), anyBoolean(), any(), any(), anyBoolean(), any(), anyBoolean(), anyBoolean(), any()))
                .thenReturn(new PageImpl<>(List.of()));

        consulta.listar(coord, new FiltroEstagios(null, false, true, true, "  ANA ", 7L, 5L), PageRequest.of(0, 20));

        verify(estagioRepository).pesquisar(isNull(), isNull(), isNull(), eq(5L), eq(CenarioEstagio.INSUTEC.getId()),
                isNull(), eq(false), any(), eq(true), eq(true), eq("%ana%"), eq(7L), isNull(), eq(false), any(), any(), eq(false), isNull(), eq(false), eq(false), any());
    }

    @Test
    void orientadorNaoAlargaOAmbitoComOsFiltros() {
        Authentication ori = autenticacao(30, "ORIENTADOR");
        when(estagioRepository.pesquisar(any(), any(), any(), any(), any(), any(), anyBoolean(), any(), anyBoolean(), anyBoolean(), any(), any(), any(), anyBoolean(), any(), any(), anyBoolean(), any(), anyBoolean(), anyBoolean(), any()))
                .thenReturn(new PageImpl<>(List.of()));

        consulta.listar(ori, new FiltroEstagios(null, false, true, true, "", 7L, 99L), PageRequest.of(0, 20));

        // Os filtros da coordenação são ignorados; o orientador continua só com os seus.
        verify(estagioRepository).pesquisar(isNull(), isNull(), isNull(), eq(30L), isNull(),
                isNull(), eq(false), any(), eq(false), eq(false), isNull(), isNull(), isNull(), eq(false), any(), any(), eq(false), isNull(), eq(false), eq(false), any());
    }

    @Test
    void orientadorDoExternoVeOLocal() {
        Estagio e = CenarioEstagio.estagioExterno(2);
        when(estagioRepository.findById(2L)).thenReturn(Optional.of(e));
        assertThat(consulta.detalhe(2L, autenticacao(30, "ORIENTADOR")).local()).isNotNull();
    }
}
