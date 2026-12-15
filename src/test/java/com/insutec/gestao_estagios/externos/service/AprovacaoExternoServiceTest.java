package com.insutec.gestao_estagios.externos.service;

import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.externos.eventos.PedidoExternoMudou;
import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.candidaturas.service.EncerramentoCandidaturas;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.LocalEstagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.service.HistoricoEstagios;
import com.insutec.gestao_estagios.estagios.service.PreparacaoEstagio;
import com.insutec.gestao_estagios.externos.dto.PedidoExternoCoordResponse;
import com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno;
import com.insutec.gestao_estagios.externos.entity.PedidoEstagioExterno;
import com.insutec.gestao_estagios.externos.repository.PedidoEstagioExternoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.orientadores.repository.OrientadorRepository;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.INSUTEC;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.OUTRA;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.estudante;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.orientador;
import static com.insutec.gestao_estagios.estagios.CenarioEstagio.relogio;
import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.RelatorioEstagio;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AprovacaoExternoServiceTest {

    @Mock private ApplicationEventPublisher eventos;
    @Mock private PedidoEstagioExternoRepository pedidos;
    @Mock private EmpresaRepository empresas;
    @Mock private EstagioRepository estagios;
    @Mock private OrientadorRepository orientadores;
    @Mock private EncerramentoCandidaturas encerramento;
    @Mock private HistoricoEstagios historico;
    @Mock private ContaService contaService;
    @Mock private UsuarioAtual usuarioAtual;
    @Mock private ArmazenamentoFicheiros armazenamento;
    @Mock private AvaliacaoRepository avaliacoes;
    @Mock private RelatorioEstagioRepository relatorios;

    private AprovacaoExternoService servico;
    private final Authentication coordenacao = autenticacao(3, "INSTITUICAO");

    @BeforeEach
    void preparar() {
        servico = new AprovacaoExternoService(pedidos, empresas, estagios, orientadores, encerramento, historico,
                new PreparacaoEstagio(new EstagiosProperties(), new AvaliacaoProperties()), contaService, usuarioAtual,
                armazenamento, avaliacoes, relatorios, relogio("2026-11-01T10:00:00Z"), eventos);
        lenient().when(avaliacoes.save(any(Avaliacao.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        lenient().when(contaService.instituicaoDoAutor(coordenacao)).thenReturn(INSUTEC);
        lenient().when(usuarioAtual.usuario(coordenacao)).thenReturn(usuario(3, "coord@x.ao", "INSTITUICAO"));
        lenient().when(empresas.save(any(Empresa.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(estagios.save(any(Estagio.class))).thenAnswer(inv -> {
            Estagio e = inv.getArgument(0);
            e.setId(50L);
            return e;
        });
        lenient().when(pedidos.save(any(PedidoEstagioExterno.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(orientadores.findByIdAndUsuario_Instituicao_Id(30L, 1L)).thenReturn(Optional.of(orientador(30, INSUTEC)));
    }

    private PedidoEstagioExterno pedido(EstadoPedidoExterno estado) {
        PedidoEstagioExterno p = new PedidoEstagioExterno();
        p.setId(4L);
        p.setEstudante(estudante(10));
        p.setEmpresaNome("Família & Filhos, Lda");
        p.setEmpresaNif("5417000999");
        p.setEmpresaContacto("rh@familia.ao");
        p.setEmpresaLocalidade("Luanda");
        p.setEmpresaTipo("PRIVADA");
        p.setDataInicio(LocalDate.of(2027, 2, 1));
        p.setDataFim(LocalDate.of(2027, 4, 30));
        p.setModalidade(Modalidade.PRESENCIAL);
        p.setDiasTrabalho(EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY));
        p.setHoraEntrada(LocalTime.of(9, 0));
        p.setHoraSaida(LocalTime.of(17, 0));
        p.setPausaMinutos(60);
        p.setLocal(new LocalEstagio(-8.81, 13.23, 300));
        Ficheiro f = new Ficheiro();
        f.setId(7L);
        f.setTamanhoBytes(8L);
        p.setComprovativo(f);
        p.setEstado(estado);
        lenient().when(pedidos.findByIdParaAtualizar(4L)).thenReturn(Optional.of(p));
        lenient().when(pedidos.findById(4L)).thenReturn(Optional.of(p));
        return p;
    }

    private PedidoEstagioExterno pedidoConcluido() {
        PedidoEstagioExterno p = pedido(EstadoPedidoExterno.PENDENTE);
        p.setConcluido(true);
        p.setDataInicio(LocalDate.of(2026, 7, 1));
        p.setDataFim(LocalDate.of(2026, 10, 31));
        p.setModalidade(null);
        p.setDiasTrabalho(null);
        p.setHoraEntrada(null);
        p.setHoraSaida(null);
        p.setPausaMinutos(null);
        p.setLocal(null);
        p.setHorasTotais(new java.math.BigDecimal("120.0"));
        Ficheiro rel = new Ficheiro();
        rel.setId(8L);
        rel.setTamanhoBytes(9L);
        p.setRelatorio(rel);
        org.springframework.test.util.ReflectionTestUtils.setField(p, "criadoEm", java.time.Instant.parse("2026-11-01T08:00:00Z"));
        return p;
    }

    @Test
    void aprovarConcluidoCriaEstagioConcluidoComAvaliacaoERelatorio() {
        pedidoConcluido();
        when(empresas.findByNif("5417000999")).thenReturn(Optional.empty());

        servico.aprovar(4L, 30L, coordenacao);

        ArgumentCaptor<Estagio> estagio = ArgumentCaptor.forClass(Estagio.class);
        verify(estagios).save(estagio.capture());
        Estagio e = estagio.getValue();
        assertThat(e.getEstado()).isEqualTo(EstadoEstagio.CONCLUIDO);
        assertThat(e.isExterno()).isTrue();
        assertThat(e.isSemAcompanhamento()).isTrue();
        assertThat(e.getHorasDeclaradas()).isEqualByComparingTo("120");
        assertThat(e.getDataInicio()).isEqualTo(LocalDate.of(2026, 7, 1));
        assertThat(e.getInicioEfetivo()).isEqualTo(LocalDate.of(2026, 7, 1));
        assertThat(e.getDataFim()).isEqualTo(LocalDate.of(2026, 10, 31));
        // Conta nas estatísticas pelo ano em que terminou: o dia seguinte ao fim, 00:00 de Luanda.
        assertThat(e.getConfirmadoEm()).isEqualTo(java.time.Instant.parse("2026-10-31T23:00:00Z"));
        assertThat(e.getHoraEntrada()).isNull();
        assertThat(e.getModalidade()).isNull();
        verify(historico).registar(eq(e), eq(EventoEstagio.CRIADO), eq(OrigemEstagio.COORDENACAO), any(),
                eq("Estágio externo concluído: Família & Filhos, Lda"));
        verify(historico).registar(eq(e), eq(EventoEstagio.CONCLUIDO), eq(OrigemEstagio.COORDENACAO), any(), any());

        ArgumentCaptor<Avaliacao> av =
                ArgumentCaptor.forClass(Avaliacao.class);
        verify(avaliacoes).save(av.capture());
        assertThat(av.getValue().getEstado()).isEqualTo(EstadoAvaliacao.EM_CURSO);
        assertThat(av.getValue().getEstagio()).isSameAs(e);

        ArgumentCaptor<RelatorioEstagio> rel =
                ArgumentCaptor.forClass(RelatorioEstagio.class);
        verify(relatorios).save(rel.capture());
        assertThat(rel.getValue().getTipo()).isEqualTo(TipoRelatorio.FINAL);
        assertThat(rel.getValue().getFicheiro().getId()).isEqualTo(8L);
        assertThat(rel.getValue().isNoPrazo()).isTrue();
        assertThat(rel.getValue().getEntregueEm()).isEqualTo(java.time.Instant.parse("2026-11-01T08:00:00Z"));
        verify(encerramento).retirarAtivasDoEstudante(10L, "Retirada: o estudante tem um estágio externo.");
    }

    @Test
    void aprovarNaoConcluidoNaoCriaAvaliacao() {
        pedido(EstadoPedidoExterno.PENDENTE);
        when(empresas.findByNif("5417000999")).thenReturn(Optional.empty());
        servico.aprovar(4L, 30L, coordenacao);
        verify(avaliacoes, never()).save(any());
        verify(relatorios, never()).save(any());
    }

    @Test
    void relatorioDePedidoSemRelatorioDa404() {
        pedido(EstadoPedidoExterno.PENDENTE);
        assertThatThrownBy(() -> servico.relatorio(4L, coordenacao)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void relatorioDoPedidoParaCoordenacao() {
        pedidoConcluido();
        when(armazenamento.ler(any())).thenReturn(new org.springframework.core.io.ByteArrayResource(new byte[]{1}));
        assertThat(servico.relatorio(4L, coordenacao).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void relatorioDePedidoDeOutraInstituicaoDa404() {
        pedidoConcluido().getEstudante().setInstituicao(OUTRA);
        assertThatThrownBy(() -> servico.relatorio(4L, coordenacao)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void aprovarCriaEmpresaExternaEEstagioSemCandidatura() {
        PedidoEstagioExterno p = pedido(EstadoPedidoExterno.PENDENTE);
        when(empresas.findByNif("5417000999")).thenReturn(Optional.empty());

        PedidoExternoCoordResponse r = servico.aprovar(4L, 30L, coordenacao);

        ArgumentCaptor<Empresa> empresa = ArgumentCaptor.forClass(Empresa.class);
        verify(empresas).save(empresa.capture());
        assertThat(empresa.getValue().getEstadoAprovacao()).isEqualTo(EstadoAprovacaoEmpresa.EXTERNA);
        assertThat(empresa.getValue().getContaAtiva()).isFalse();
        assertThat(empresa.getValue().getEmailContacto()).isEqualTo("rh@familia.ao");

        ArgumentCaptor<Estagio> estagio = ArgumentCaptor.forClass(Estagio.class);
        verify(estagios).save(estagio.capture());
        Estagio e = estagio.getValue();
        assertThat(e.isExterno()).isTrue();
        assertThat(e.getCandidatura()).isNull();
        assertThat(e.getVaga()).isNull();
        assertThat(e.getEstado()).isEqualTo(EstadoEstagio.EM_PREPARACAO);
        assertThat(e.getOrientador().getId()).isEqualTo(30L);
        assertThat(e.getHorasSemanais()).isEqualByComparingTo("35");
        assertThat(e.getHorarioConfirmadoEm()).isNull();

        assertThat(p.getEstado()).isEqualTo(EstadoPedidoExterno.APROVADO);
        assertThat(r.pedido().estagioId()).isEqualTo(50L);
        verify(historico).registar(eq(e), eq(EventoEstagio.CRIADO), eq(OrigemEstagio.COORDENACAO), any(), any());
        org.mockito.Mockito.verify(eventos).publishEvent(org.mockito.ArgumentMatchers.<Object>argThat(ev -> ev instanceof PedidoExternoMudou m && m.pedidoId() == 4L && m.autorId() == 3L));
    }

    @Test
    void aprovarReutilizaEmpresaPeloNif() {
        pedido(EstadoPedidoExterno.PENDENTE);
        Empresa existente = new Empresa();
        existente.setId(9L);
        existente.setEstadoAprovacao(EstadoAprovacaoEmpresa.EXTERNA);
        when(empresas.findByNif("5417000999")).thenReturn(Optional.of(existente));

        servico.aprovar(4L, 30L, coordenacao);

        verify(empresas, never()).save(any());
        ArgumentCaptor<Estagio> estagio = ArgumentCaptor.forClass(Estagio.class);
        verify(estagios).save(estagio.capture());
        assertThat(estagio.getValue().getEmpresa()).isSameAs(existente);
    }

    @Test
    void contactoTelefonicoVaiParaOTelefone() {
        PedidoEstagioExterno p = pedido(EstadoPedidoExterno.PENDENTE);
        p.setEmpresaContacto("+244 923 000 000");
        when(empresas.findByNif("5417000999")).thenReturn(Optional.empty());

        servico.aprovar(4L, 30L, coordenacao);

        ArgumentCaptor<Empresa> empresa = ArgumentCaptor.forClass(Empresa.class);
        verify(empresas).save(empresa.capture());
        assertThat(empresa.getValue().getTelefone()).isEqualTo("+244 923 000 000");
    }

    @Test
    void aprovarRetiraCandidaturasAtivas() {
        pedido(EstadoPedidoExterno.PENDENTE);
        when(empresas.findByNif("5417000999")).thenReturn(Optional.empty());

        servico.aprovar(4L, 30L, coordenacao);

        verify(encerramento).retirarAtivasDoEstudante(10L, "Retirada: o estudante tem um estágio externo.");
    }

    @Test
    void aprovarPedidoNaoPendenteDa422() {
        pedido(EstadoPedidoExterno.REJEITADO);
        assertThatThrownBy(() -> servico.aprovar(4L, 30L, coordenacao))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O pedido já foi decidido.");
    }

    @Test
    void aprovarComOrientadorDeOutraInstituicaoDa422() {
        pedido(EstadoPedidoExterno.PENDENTE);
        assertThatThrownBy(() -> servico.aprovar(4L, 31L, coordenacao))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O orientador tem de ser um orientador ativo da instituição do estudante.");
        verify(estagios, never()).save(any());
    }

    @Test
    void pedidoDeOutraInstituicaoDa404() {
        PedidoEstagioExterno p = pedido(EstadoPedidoExterno.PENDENTE);
        p.getEstudante().setInstituicao(OUTRA);
        assertThatThrownBy(() -> servico.aprovar(4L, 30L, coordenacao)).isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> servico.comprovativo(4L, coordenacao)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void rejeitarGuardaMotivo() {
        PedidoEstagioExterno p = pedido(EstadoPedidoExterno.PENDENTE);
        servico.rejeitar(4L, "  O comprovativo não tem carimbo.  ", coordenacao);
        assertThat(p.getEstado()).isEqualTo(EstadoPedidoExterno.REJEITADO);
        assertThat(p.getMotivoRejeicao()).isEqualTo("O comprovativo não tem carimbo.");
        assertThat(p.getDecididoEm()).isNotNull();
        org.mockito.Mockito.verify(eventos).publishEvent(org.mockito.ArgumentMatchers.<Object>argThat(ev -> ev instanceof PedidoExternoMudou m && m.pedidoId() == 4L));
    }

    @Test
    void listaAvisaNifRegistado() {
        PedidoEstagioExterno p = pedido(EstadoPedidoExterno.PENDENTE);
        Empresa parceira = new Empresa();
        parceira.setNome("Tech Angola");
        parceira.setNif("5417000999");
        parceira.setEstadoAprovacao(EstadoAprovacaoEmpresa.APROVADA);
        when(empresas.findByNifIn(java.util.Set.of("5417000999"))).thenReturn(List.of(parceira));
        when(pedidos.daInstituicao(1L, EstadoPedidoExterno.PENDENTE, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(p)));

        var pagina = servico.listar(EstadoPedidoExterno.PENDENTE, PageRequest.of(0, 20), coordenacao);

        assertThat(pagina.getContent().get(0).avisoNif()).isEqualTo("Esta empresa já está registada no sistema (Tech Angola).");
    }

    @Test
    void listaPedeAsEmpresasDeTodosOsNifsNumaSoConsulta() {
        PedidoEstagioExterno a = pedido(EstadoPedidoExterno.PENDENTE);
        PedidoEstagioExterno b = pedido(EstadoPedidoExterno.PENDENTE);
        b.setEmpresaNif("5417000111");
        when(empresas.findByNifIn(java.util.Set.of("5417000999", "5417000111"))).thenReturn(List.of());
        when(pedidos.daInstituicao(1L, null, PageRequest.of(0, 20))).thenReturn(new PageImpl<>(List.of(a, b)));

        servico.listar(null, PageRequest.of(0, 20), coordenacao);

        verify(empresas, never()).findByNif(any());
    }

    @Test
    void avisoDizQueORegistoEstaPorAprovarOuRejeitado() {
        PedidoEstagioExterno p = pedido(EstadoPedidoExterno.PENDENTE);
        Empresa e = new Empresa();
        e.setNome("Tech Angola");
        e.setNif("5417000999");
        e.setEstadoAprovacao(EstadoAprovacaoEmpresa.PENDENTE);
        when(empresas.findByNif("5417000999")).thenReturn(Optional.of(e));
        assertThat(servico.obter(4L, coordenacao).avisoNif())
                .isEqualTo("Esta empresa já está registada no sistema (Tech Angola), com o registo por aprovar.");
        e.setEstadoAprovacao(EstadoAprovacaoEmpresa.REJEITADA);
        assertThat(servico.obter(4L, coordenacao).avisoNif())
                .isEqualTo("Esta empresa já está registada no sistema (Tech Angola), com o registo rejeitado.");
    }

    @Test
    void empresaExternaComOMesmoNifNaoGeraAviso() {
        PedidoEstagioExterno p = pedido(EstadoPedidoExterno.PENDENTE);
        Empresa externa = new Empresa();
        externa.setNome("Família & Filhos, Lda");
        externa.setEstadoAprovacao(EstadoAprovacaoEmpresa.EXTERNA);
        externa.setNif("5417000999");
        when(empresas.findByNifIn(java.util.Set.of("5417000999"))).thenReturn(List.of(externa));
        when(pedidos.daInstituicao(1L, null, PageRequest.of(0, 20))).thenReturn(new PageImpl<>(List.of(p)));

        assertThat(servico.listar(null, PageRequest.of(0, 20), coordenacao).getContent().get(0).avisoNif()).isNull();
    }

    @Test
    void aprovarComEstagioJaExistenteDa422() {
        pedido(EstadoPedidoExterno.PENDENTE);
        when(estagios.existsByEstudante_IdAndEstadoNot(10L, EstadoEstagio.INTERROMPIDO)).thenReturn(true);
        assertThatThrownBy(() -> servico.aprovar(4L, 30L, coordenacao))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O estudante já tem um estágio.");
        verify(estagios, never()).save(any());
    }
}
