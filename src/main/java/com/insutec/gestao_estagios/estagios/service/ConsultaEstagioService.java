package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.documentos.service.DocumentacaoService;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.FiltroEstagios;
import com.insutec.gestao_estagios.estagios.dto.HistoricoEstagioResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoPedido;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.repository.HistoricoEstagioRepository;
import com.insutec.gestao_estagios.estagios.repository.PedidoInterrupcaoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import java.util.Map;
import java.util.HashMap;
import java.util.function.BiFunction;
import org.springframework.data.domain.PageRequest;

/** Leitura do estágio: lista por perfil, detalhe com pendências e histórico. */
@Service
public class ConsultaEstagioService {

    /** Sem limite de datas: um parâmetro nulo não tem tipo para o PostgreSQL. */
    private static final Instant SEMPRE = Instant.parse("9999-01-01T00:00:00Z");

    private final EstagioRepository estagioRepository;
    private final HistoricoEstagioRepository historicoRepository;
    private final PedidoInterrupcaoRepository pedidoRepository;
    private final DocumentacaoService documentacaoService;
    private final AcessoEstagio acesso;
    private final UsuarioAtual usuarioAtual;
    private final EmpresaAtual empresaAtual;
    private final ContaService contaService;
    private final ProntidaoPlano prontidaoPlano;
    private final RecalculoPrazos recalculo;
    private final Clock relogio;
    private final AnoLetivoRepository anos;
    private final AvaliacaoRepository avaliacoes;

    public ConsultaEstagioService(EstagioRepository estagioRepository,
                                  HistoricoEstagioRepository historicoRepository,
                                  PedidoInterrupcaoRepository pedidoRepository,
                                  DocumentacaoService documentacaoService,
                                  AcessoEstagio acesso,
                                  UsuarioAtual usuarioAtual,
                                  EmpresaAtual empresaAtual,
                                  ContaService contaService,
                                  ProntidaoPlano prontidaoPlano,
                                  RecalculoPrazos recalculo,
                                  Clock relogio,
                                  AnoLetivoRepository anos,
                                  AvaliacaoRepository avaliacoes) {
        this.anos = anos;
        this.avaliacoes = avaliacoes;
        this.recalculo = recalculo;
        this.estagioRepository = estagioRepository;
        this.historicoRepository = historicoRepository;
        this.pedidoRepository = pedidoRepository;
        this.documentacaoService = documentacaoService;
        this.acesso = acesso;
        this.usuarioAtual = usuarioAtual;
        this.empresaAtual = empresaAtual;
        this.contaService = contaService;
        this.prontidaoPlano = prontidaoPlano;
        this.relogio = relogio;
    }

    /** O âmbito vem do papel de quem pede. */
    @Transactional(readOnly = true)
    public Page<EstagioResponse> listar(Authentication autor, FiltroEstagios f, Pageable pageable) {
        Long estudante = null, empresa = null, supervisor = null, orientador = null, instituicao = null;
        if (UsuarioAtual.temPapel(autor, "ADMIN")) {
            // todos
        } else if (UsuarioAtual.temPapel(autor, "INSTITUICAO")) {
            instituicao = contaService.instituicaoDoAutor(autor).getId();
        } else if (UsuarioAtual.temPapel(autor, "EMPRESA")) {
            empresa = empresaAtual.obter(autor).getId();
        } else if (UsuarioAtual.temPapel(autor, "SUPERVISOR")) {
            supervisor = usuarioAtual.id(autor);
        } else if (UsuarioAtual.temPapel(autor, "ORIENTADOR")) {
            orientador = usuarioAtual.id(autor);
        } else {
            estudante = usuarioAtual.id(autor);
        }
        // Os filtros da coordenação só valem para a INSTITUICAO e o ADMIN; não alargam o âmbito dos outros.
        boolean gestao = UsuarioAtual.temPapel(autor, "INSTITUICAO") || UsuarioAtual.temPapel(autor, "ADMIN");
        if (gestao && f.empresaId() != null) {
            empresa = f.empresaId();
        }
        if (gestao && f.orientadorId() != null) {
            orientador = f.orientadorId();
        }
        // O ano letivo (listas com cartões): só sem datas explícitas, que mandam (as ligações do painel).
        Instant de = gestao && f.de() != null ? f.de().atStartOfDay(RegrasVaga.LUANDA).toInstant() : Instant.EPOCH;
        Instant ate = gestao && f.ate() != null ? f.ate().plusDays(1).atStartOfDay(RegrasVaga.LUANDA).toInstant() : SEMPRE;
        boolean incluirAtivos = false;
        if (gestao && f.anoLetivoId() != null && f.de() == null && f.ate() == null) {
            var ano = anos.findByIdAndInstituicao_Id(f.anoLetivoId(), contaService.instituicaoDoAutor(autor).getId())
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Ano letivo não encontrado."));
            de = ano.getInicio().atStartOfDay(RegrasVaga.LUANDA).toInstant();
            ate = ano.getFim().plusDays(1).atStartOfDay(RegrasVaga.LUANDA).toInstant();
            incluirAtivos = Boolean.TRUE.equals(ano.getAtivo());
        }
        Page<EstagioResponse> pagina = estagioRepository.pesquisar(estudante, empresa, supervisor, orientador, instituicao,
                        f.estado(), f.atrasado(), hoje(),
                        gestao && f.semOrientador(), gestao && f.interrupcaoPedida(),
                        gestao ? f.termoPesquisa() : null, gestao ? f.cursoId() : null,
                        gestao && f.tipo() != null ? f.tipo().name() : null, gestao && f.semInterrompidos(),
                        de, ate, gestao && f.aDecorrer(), gestao ? f.avaliacaoValida() : null, gestao && f.ultimo(),
                        incluirAtivos, pageable)
                .map(e -> paraResponse(e, autor));
        if (!gestao || pagina.isEmpty()) {
            return pagina;
        }
        // A nota final fechada, numa só consulta para a página.
        Map<Long, Double> notas = new HashMap<>();
        avaliacoes.findByEstagio_IdIn(pagina.getContent().stream().map(EstagioResponse::id).toList()).stream()
                .filter(a -> a.getEstado() == EstadoAvaliacao.FECHADA
                        && a.getNotaFinal() != null)
                .forEach(a -> notas.put(a.getEstagio().getId(), a.getNotaFinal().doubleValue()));
        return pagina.map(r -> notas.containsKey(r.id()) ? r.comNotaFinal(notas.get(r.id())) : r);
    }

    /**
     * Os números dos cartões da lista: a mesma lista, com os mesmos filtros e o estado (e a avaliação) de cada cartão.
     * Por construção, cada número é igual à lista que o cartão abre.
     */
    @Transactional(readOnly = true)
    public EstagioResponse.Contagens contagens(Authentication autor, FiltroEstagios f) {
        var um = PageRequest.of(0, 1);
        BiFunction<EstadoEstagio, String, Long> total =
                (estado, avaliacao) -> listar(autor, f.comCartao(estado, avaliacao), um).getTotalElements();
        return new EstagioResponse.Contagens(total.apply(EstadoEstagio.EM_PREPARACAO, null),
                total.apply(EstadoEstagio.EM_CURSO, null), total.apply(EstadoEstagio.CONCLUIDO, "pendente"),
                total.apply(EstadoEstagio.CONCLUIDO, "fechada"), total.apply(EstadoEstagio.INTERROMPIDO, null));
    }

    @Transactional(readOnly = true)
    public EstagioResponse meu(Authentication autor) {
        return estagioRepository.findFirstByEstudante_IdOrderByIdDesc(usuarioAtual.id(autor))
                .map(e -> paraResponse(e, autor))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Ainda não tem um estágio."));
    }

    @Transactional(readOnly = true)
    public EstagioResponse detalhe(Long id, Authentication autor) {
        return paraResponse(acesso.paraLeitura(id, autor), autor);
    }

    @Transactional(readOnly = true)
    public List<HistoricoEstagioResponse> historico(Long id, Authentication autor) {
        Estagio e = acesso.paraLeitura(id, autor);
        return historicoRepository.findByEstagio_IdOrderByCriadoEmAscIdAsc(e.getId()).stream()
                .map(EstagioMapper::paraResponse)
                .toList();
    }

    /**
     * Resposta completa; as pendências só se calculam em preparação. O local
     * do estágio só vai para a empresa, o supervisor, a coordenação e o ADMIN.
     */
    public EstagioResponse paraResponse(Estagio e, Authentication autor) {
        List<String> pendencias = e.getEstado() == EstadoEstagio.EM_PREPARACAO
                ? Pendencias.de(e, documentacaoService.situacao(e.getEstudante().getId()), prontidaoPlano.pronto(e))
                : List.of();
        boolean pedidoAberto = !e.getEstado().finalizado()
                && pedidoRepository.findByEstagio_IdAndEstado(e.getId(), EstadoPedido.ABERTO).isPresent();
        boolean verLocal = autor == null || UsuarioAtual.temPapel(autor, "EMPRESA") || UsuarioAtual.temPapel(autor, "SUPERVISOR")
                || UsuarioAtual.temPapel(autor, "INSTITUICAO") || UsuarioAtual.temPapel(autor, "ADMIN")
                // O orientador de um externo confirma o horário e o local.
                || acesso.ehAcompanhante(e, autor);
        // A emergência: o próprio, a coordenação e o ADMIN sempre; quem participa só em preparação ou em curso.
        boolean verEmergencia = autor == null || UsuarioAtual.temPapel(autor, "INSTITUICAO") || UsuarioAtual.temPapel(autor, "ADMIN")
                || acesso.ehEstudante(e, autor)
                || e.getEstado() == EstadoEstagio.EM_PREPARACAO || e.getEstado() == EstadoEstagio.EM_CURSO;
        return EstagioMapper.paraResponse(e, pendencias, Pendencias.atrasado(e, pendencias, hoje()), pedidoAberto,
                verLocal, verEmergencia, recalculo.fimDoPlano(e));
    }

    private LocalDate hoje() {
        return LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
    }
}
