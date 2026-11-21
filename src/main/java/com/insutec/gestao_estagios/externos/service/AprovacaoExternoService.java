package com.insutec.gestao_estagios.externos.service;

import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.RelatorioEstagio;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import com.insutec.gestao_estagios.candidaturas.service.EncerramentoCandidaturas;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.entity.EstadoAprovacaoEmpresa;
import com.insutec.gestao_estagios.empresas.entity.TipoEmpresa;
import com.insutec.gestao_estagios.empresas.repository.EmpresaRepository;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.service.HistoricoEstagios;
import com.insutec.gestao_estagios.estagios.service.PreparacaoEstagio;
import com.insutec.gestao_estagios.externos.dto.PedidoExternoCoordResponse;
import com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno;
import com.insutec.gestao_estagios.externos.entity.PedidoEstagioExterno;
import com.insutec.gestao_estagios.externos.eventos.PedidoExternoMudou;
import com.insutec.gestao_estagios.externos.repository.PedidoEstagioExternoRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.orientadores.entity.Orientador;
import com.insutec.gestao_estagios.orientadores.repository.OrientadorRepository;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.RespostaFicheiro;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** A coordenação decide os pedidos de estágio externo (spec 2026-11-01, Parte 2). */
@Service
public class AprovacaoExternoService {

    static final String RETIRADA = "Retirada: o estudante tem um estágio externo.";

    private final PedidoEstagioExternoRepository pedidos;
    private final EmpresaRepository empresas;
    private final EstagioRepository estagios;
    private final OrientadorRepository orientadores;
    private final EncerramentoCandidaturas encerramento;
    private final HistoricoEstagios historico;
    private final PreparacaoEstagio preparacao;
    private final ContaService contaService;
    private final UsuarioAtual usuarioAtual;
    private final ArmazenamentoFicheiros armazenamento;
    private final AvaliacaoRepository avaliacoes;
    private final RelatorioEstagioRepository relatorios;
    private final Clock relogio;
    private final ApplicationEventPublisher eventos;

    public AprovacaoExternoService(PedidoEstagioExternoRepository pedidos, EmpresaRepository empresas,
                                   EstagioRepository estagios, OrientadorRepository orientadores,
                                   EncerramentoCandidaturas encerramento, HistoricoEstagios historico,
                                   PreparacaoEstagio preparacao, ContaService contaService, UsuarioAtual usuarioAtual,
                                   ArmazenamentoFicheiros armazenamento, AvaliacaoRepository avaliacoes,
                                   RelatorioEstagioRepository relatorios, Clock relogio,
                                   ApplicationEventPublisher eventos) {
        this.avaliacoes = avaliacoes;
        this.relatorios = relatorios;
        this.eventos = eventos;
        this.pedidos = pedidos;
        this.empresas = empresas;
        this.estagios = estagios;
        this.orientadores = orientadores;
        this.encerramento = encerramento;
        this.historico = historico;
        this.preparacao = preparacao;
        this.contaService = contaService;
        this.usuarioAtual = usuarioAtual;
        this.armazenamento = armazenamento;
        this.relogio = relogio;
    }

    /** Fila da coordenação: os mais antigos primeiro; estado opcional. */
    @Transactional(readOnly = true)
    public Page<PedidoExternoCoordResponse> listar(EstadoPedidoExterno estado, Pageable pagina, Authentication autor) {
        Page<PedidoEstagioExterno> pagina2 = pedidos.daInstituicao(instituicao(autor), estado, pagina);
        // Uma só consulta para as empresas de todos os NIFs da página.
        Set<String> nifs = pagina2.stream().map(PedidoEstagioExterno::getEmpresaNif).collect(Collectors.toSet());
        Map<String, Empresa> porNif = nifs.isEmpty() ? Map.of()
                : empresas.findByNifIn(nifs).stream().collect(Collectors.toMap(Empresa::getNif, e -> e, (a, b) -> a));
        return pagina2.map(p -> PedidoExternoCoordResponse.de(p, aviso(porNif.get(p.getEmpresaNif()))));
    }

    @Transactional(readOnly = true)
    public PedidoExternoCoordResponse obter(Long id, Authentication autor) {
        return resposta(daInstituicao(id, autor, false));
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> comprovativo(Long id, Authentication autor) {
        PedidoEstagioExterno p = daInstituicao(id, autor, false);
        return RespostaFicheiro.pdf(p.getComprovativo(), armazenamento.ler(p.getComprovativo()));
    }

    /** O relatório final de um pedido de estágio já concluído (a coordenação confirma a ficha e as horas). */
    @Transactional(readOnly = true)
    public ResponseEntity<Resource> relatorio(Long id, Authentication autor) {
        PedidoEstagioExterno p = daInstituicao(id, autor, false);
        if (p.getRelatorio() == null) {
            throw new RecursoNaoEncontradoException("Pedido não encontrado.");
        }
        return RespostaFicheiro.pdf(p.getRelatorio(), armazenamento.ler(p.getRelatorio()));
    }

    /**
     * Cria (ou reutiliza, pelo NIF) a empresa, cria o estágio externo com o orientador e o horário do pedido,
     * e retira as candidaturas ativas do estudante. A avaliação nasce no arranque, como nos outros estágios; num
     * estágio já concluído, nasce logo, com o relatório do pedido (spec 2026-11-21).
     */
    @Transactional
    public PedidoExternoCoordResponse aprovar(Long id, Long orientadorId, Authentication autor) {
        PedidoEstagioExterno p = pendente(id, autor);
        if (estagios.existsByEstudante_IdAndEstadoNot(p.getEstudante().getId(), EstadoEstagio.INTERROMPIDO)) {
            throw new RegraNegocioException("O estudante já tem um estágio.");
        }
        Orientador orientador = orientadores.findByIdAndUsuario_Instituicao_Id(orientadorId, instituicao(autor))
                .filter(o -> Boolean.TRUE.equals(o.getUsuario().getContaAtiva()))
                .orElseThrow(() -> new RegraNegocioException(
                        "O orientador tem de ser um orientador ativo da instituição do estudante."));

        Estagio e = new Estagio();
        e.setExterno(true);
        e.setEstudante(p.getEstudante());
        e.setEmpresa(empresas.findByNif(p.getEmpresaNif()).orElseGet(() -> empresas.save(empresaExterna(p))));
        e.setOrientador(orientador);
        var quem = usuarioAtual.usuario(autor);
        Estagio guardado;
        if (p.isConcluido()) {
            guardado = estagioConcluido(e, p, quem);
        } else {
            e.setEstado(EstadoEstagio.EM_PREPARACAO);
            e.setConfirmadoEm(relogio.instant());
            preparacao.aplicar(e, new PreparacaoEstagio.Horario(p.getDataInicio(), p.getDataFim(),
                    EnumSet.copyOf(p.getDiasTrabalho()), p.getHoraEntrada(), p.getHoraSaida(), p.getPausaMinutos(),
                    PreparacaoEstagio.horasSemanais(p.getHoraEntrada(), p.getHoraSaida(), p.getPausaMinutos(), p.getDiasTrabalho()),
                    p.getModalidade(), copia(p), p.getLocal()));
            guardado = estagios.save(e);
            historico.registar(guardado, EventoEstagio.CRIADO, OrigemEstagio.COORDENACAO, quem,
                    "Estágio externo: " + p.getEmpresaNome());
        }

        encerramento.retirarAtivasDoEstudante(p.getEstudante().getId(), RETIRADA);

        p.setEstado(EstadoPedidoExterno.APROVADO);
        p.setDecididoPor(quem);
        p.setDecididoEm(relogio.instant());
        p.setEstagio(guardado);
        PedidoEstagioExterno gravado = pedidos.save(p);
        eventos.publishEvent(new PedidoExternoMudou(p.getId(),
                p.getDecididoPor() == null ? null : p.getDecididoPor().getId()));
        return resposta(gravado);
    }

    @Transactional
    public PedidoExternoCoordResponse rejeitar(Long id, String motivo, Authentication autor) {
        PedidoEstagioExterno p = pendente(id, autor);
        p.setEstado(EstadoPedidoExterno.REJEITADO);
        p.setMotivoRejeicao(motivo.trim());
        p.setDecididoPor(usuarioAtual.usuario(autor));
        p.setDecididoEm(relogio.instant());
        PedidoEstagioExterno gravado = pedidos.save(p);
        eventos.publishEvent(new PedidoExternoMudou(p.getId(),
                p.getDecididoPor() == null ? null : p.getDecididoPor().getId()));
        return resposta(gravado);
    }

    /**
     * Estágio já terminado (spec 2026-11-21): nasce CONCLUIDO, sem horário nem acompanhamento, com a avaliação
     * aberta e o relatório do pedido como relatório final. Conta nas estatísticas pelo ano em que terminou.
     */
    private Estagio estagioConcluido(Estagio e, PedidoEstagioExterno p, Usuario quem) {
        e.setSemAcompanhamento(true);
        e.setHorasDeclaradas(p.getHorasTotais());
        e.setDataInicio(p.getDataInicio());
        e.setDataFim(p.getDataFim());
        e.setInicioEfetivo(p.getDataInicio());
        e.setEstado(EstadoEstagio.CONCLUIDO);
        e.setConfirmadoEm(p.getDataFim().plusDays(1).atStartOfDay(RegrasVaga.LUANDA).toInstant());
        Estagio guardado = estagios.save(e);
        historico.registar(guardado, EventoEstagio.CRIADO, OrigemEstagio.COORDENACAO, quem,
                "Estágio externo concluído: " + p.getEmpresaNome());
        historico.registar(guardado, EventoEstagio.CONCLUIDO, OrigemEstagio.COORDENACAO, quem, null);

        Avaliacao a = new Avaliacao();
        a.setEstagio(guardado);
        a.setEstado(EstadoAvaliacao.EM_CURSO);
        a.setCriadaEm(relogio.instant());
        Avaliacao av = avaliacoes.save(a);
        RelatorioEstagio r = new RelatorioEstagio();
        r.setAvaliacao(av);
        r.setTipo(TipoRelatorio.FINAL);
        r.setFicheiro(p.getRelatorio());
        r.setEntregueEm(p.getCriadoEm());
        r.setNoPrazo(true);
        relatorios.save(r);
        return guardado;
    }

    private static EnumSet<java.time.DayOfWeek> copia(PedidoEstagioExterno p) {
        return p.getDiasPresenciais() == null || p.getDiasPresenciais().isEmpty()
                ? EnumSet.noneOf(java.time.DayOfWeek.class) : EnumSet.copyOf(p.getDiasPresenciais());
    }

    /** Sem conta: só os dados para o estágio e para o cabeçalho da ficha oficial. */
    private static Empresa empresaExterna(PedidoEstagioExterno p) {
        Empresa e = new Empresa();
        e.setNome(p.getEmpresaNome());
        e.setNif(p.getEmpresaNif());
        String contacto = p.getEmpresaContacto();
        if (contacto.contains("@")) {
            e.setEmailContacto(contacto);
        } else {
            e.setEmailContacto("");
            e.setTelefone(contacto);
        }
        e.setLocalidade(p.getEmpresaLocalidade());
        e.setSetorAtividade(p.getEmpresaSetor());
        e.setTipo(p.getEmpresaTipo() == null ? null : TipoEmpresa.valueOf(p.getEmpresaTipo()));
        e.setEstadoAprovacao(EstadoAprovacaoEmpresa.EXTERNA);
        e.setContaAtiva(false);
        return e;
    }

    private PedidoExternoCoordResponse resposta(PedidoEstagioExterno p) {
        return PedidoExternoCoordResponse.de(p, aviso(empresas.findByNif(p.getEmpresaNif()).orElse(null)));
    }

    /** Aviso quando o NIF já é de uma empresa registada (a aprovação liga o estágio a essa empresa). */
    static String aviso(Empresa e) {
        if (e == null || e.getEstadoAprovacao() == EstadoAprovacaoEmpresa.EXTERNA) {
            return null;
        }
        String base = "Esta empresa já está registada no sistema (" + e.getNome() + ")";
        return switch (e.getEstadoAprovacao()) {
            case PENDENTE -> base + ", com o registo por aprovar.";
            case REJEITADA -> base + ", com o registo rejeitado.";
            default -> base + ".";
        };
    }

    private PedidoEstagioExterno pendente(Long id, Authentication autor) {
        PedidoEstagioExterno p = daInstituicao(id, autor, true);
        if (p.getEstado() != EstadoPedidoExterno.PENDENTE) {
            throw new RegraNegocioException("O pedido já foi decidido.");
        }
        return p;
    }

    /** Bloqueia a linha só para decidir (numa leitura, um SELECT FOR UPDATE falha em transação só de leitura). */
    private PedidoEstagioExterno daInstituicao(Long id, Authentication autor, boolean paraDecidir) {
        Long inst = instituicao(autor);
        return (paraDecidir ? pedidos.findByIdParaAtualizar(id) : pedidos.findById(id))
                .filter(p -> p.getEstudante().getInstituicao() != null
                        && Objects.equals(p.getEstudante().getInstituicao().getId(), inst))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido não encontrado."));
    }

    private Long instituicao(Authentication autor) {
        return contaService.instituicaoDoAutor(autor).getId();
    }
}
