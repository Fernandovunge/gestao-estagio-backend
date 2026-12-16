package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.entity.CriterioRelatorio;
import java.util.Map;
import java.util.EnumMap;
import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.avaliacao.dto.AvaliacaoResponse;
import com.insutec.gestao_estagios.avaliacao.dto.AvaliacaoResumoResponse;
import com.insutec.gestao_estagios.avaliacao.dto.CriterioResponse;
import com.insutec.gestao_estagios.avaliacao.dto.HistoricoAvaliacaoResponse;
import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.FichaEmpresa;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.repository.ClassificacaoCriterioRepository;
import com.insutec.gestao_estagios.avaliacao.repository.FichaEmpresaRepository;
import com.insutec.gestao_estagios.avaliacao.repository.HistoricoAvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.service.AcessoEstagio;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/** Leitura da avaliação, filtrada por quem pede (spec Fase 5, §8). */
@Service
public class ConsultaAvaliacaoService {

    private static final BigDecimal QUATRO = BigDecimal.valueOf(4);

    private final AcessoAvaliacao acesso;
    private final AcessoEstagio acessoEstagio;
    private final AvaliacaoRepository avaliacaoRepository;
    private final ClassificacaoCriterioRepository classificacaoRepository;
    private final FichaEmpresaRepository fichaRepository;
    private final RelatorioEstagioRepository relatorioRepository;
    private final HistoricoAvaliacaoRepository historicoRepository;
    private final RelatorioService relatorioService;
    private final UsuarioAtual usuarioAtual;
    private final ContaService contaService;
    private final AvaliacaoProperties propriedades;
    private final Clock relogio;

    public ConsultaAvaliacaoService(AcessoAvaliacao acesso, AcessoEstagio acessoEstagio,
                                    AvaliacaoRepository avaliacaoRepository,
                                    ClassificacaoCriterioRepository classificacaoRepository,
                                    FichaEmpresaRepository fichaRepository,
                                    RelatorioEstagioRepository relatorioRepository,
                                    HistoricoAvaliacaoRepository historicoRepository,
                                    RelatorioService relatorioService, UsuarioAtual usuarioAtual,
                                    ContaService contaService, AvaliacaoProperties propriedades, Clock relogio) {
        this.acesso = acesso;
        this.acessoEstagio = acessoEstagio;
        this.avaliacaoRepository = avaliacaoRepository;
        this.classificacaoRepository = classificacaoRepository;
        this.fichaRepository = fichaRepository;
        this.relatorioRepository = relatorioRepository;
        this.historicoRepository = historicoRepository;
        this.relatorioService = relatorioService;
        this.usuarioAtual = usuarioAtual;
        this.contaService = contaService;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public AvaliacaoResponse detalhe(Long estagioId, Authentication autor) {
        return paraResponse(acesso.paraLeitura(estagioId, autor), autor);
    }

    /** Orientador: os seus; coordenação: da instituição; ADMIN: todas. Só estágios concluídos. */
    @Transactional(readOnly = true)
    public Page<AvaliacaoResumoResponse> listar(Authentication autor, EstadoAvaliacao estado, boolean pendentes,
                                                Pageable pageable) {
        Long orientador = null, instituicao = null;
        if (!UsuarioAtual.temPapel(autor, "ADMIN")) {
            if (UsuarioAtual.temPapel(autor, "INSTITUICAO")) {
                instituicao = contaService.instituicaoDoAutor(autor).getId();
            } else {
                orientador = usuarioAtual.id(autor);
            }
        }
        if (!pendentes) {
            return avaliacaoRepository.pesquisar(orientador, instituicao, estado, pageable).map(this::resumo);
        }
        // Pendentes: filtro em memória (poucas avaliações por orientador/instituição).
        List<AvaliacaoResumoResponse> todas = avaliacaoRepository
                .pesquisar(orientador, instituicao, estado, Pageable.unpaged()).stream()
                .filter(a -> a.getEstado() != EstadoAvaliacao.FECHADA)
                .filter(a -> !a.getEstagio().isSemAcompanhamento() || relatorioPorAvaliar(a))
                .map(a -> Map.entry(FichaDaEmpresa.dispensada(a.getEstagio()), resumo(a)))
                .filter(x -> x.getValue().prazoRelatorio() == null
                        || ((x.getKey() || x.getValue().fichaSubmetida()) && x.getValue().relatorioEntregue())
                        || Prazos.passou(x.getValue().prazoRelatorio(), Instant.now(relogio)))
                .map(Map.Entry::getValue)
                .toList();
        int inicio = (int) Math.min(pageable.isPaged() ? pageable.getOffset() : 0, todas.size());
        int fim = pageable.isPaged() ? Math.min(inicio + pageable.getPageSize(), todas.size()) : todas.size();
        return new PageImpl<>(todas.subList(inicio, fim), pageable, todas.size());
    }

    /** Sem acompanhamento, está pendente logo que tenha o relatório e enquanto não o tiver devolvido. */
    private boolean relatorioPorAvaliar(Avaliacao a) {
        return relatorioRepository.findByAvaliacao_IdAndTipo(a.getId(), TipoRelatorio.FINAL)
                .map(r -> r.getDevolvidoEm() == null).orElse(false);
    }

    public AvaliacaoResponse paraResponse(Avaliacao a, Authentication autor) {
        Estagio e = a.getEstagio();
        boolean gestor = UsuarioAtual.temPapel(autor, "ORIENTADOR") || UsuarioAtual.temPapel(autor, "INSTITUICAO")
                || UsuarioAtual.temPapel(autor, "ADMIN");
        boolean estudante = acessoEstagio.ehEstudante(e, autor);
        boolean verNotas = gestor || (estudante && a.getEstado() == EstadoAvaliacao.FECHADA);
        boolean verRelatorios = gestor || estudante;

        boolean dispensada = FichaDaEmpresa.dispensada(e);
        FichaEmpresa ficha = dispensada ? null : fichaRepository.findByAvaliacao_Id(a.getId()).orElse(null);
        boolean fichaSubmetida = ficha != null && ficha.getSubmetidaEm() != null;
        var relFinal = verRelatorios ? relatorioRepository.findByAvaliacao_IdAndTipo(a.getId(), TipoRelatorio.FINAL)
                .map(r -> relatorioService.paraResponse(r, relatorioService.prazo(a, TipoRelatorio.FINAL)))
                .orElse(null) : null;
        var relIntercalar = verRelatorios && propriedades.isRelatorioIntercalar()
                ? relatorioRepository.findByAvaliacao_IdAndTipo(a.getId(), TipoRelatorio.INTERCALAR)
                .map(r -> relatorioService.paraResponse(r, relatorioService.prazo(a, TipoRelatorio.INTERCALAR)))
                .orElse(null) : null;

        return new AvaliacaoResponse(
                e.getId(),
                a.getEstado(),
                e.isSemAcompanhamento() || dispensada ? null : Prazos.ficha(e.getDataFim(), propriedades),
                e.isSemAcompanhamento() ? null : Prazos.relatorio(e.getDataFim(), propriedades),
                e.isSemAcompanhamento() ? null : Prazos.intercalar(e.getDataInicio(), e.getDataFim(), propriedades),
                fichaSubmetida,
                relFinal,
                relIntercalar,
                verNotas ? classificacaoRepository.findByAvaliacao_IdOrderByCriterio(a.getId()).stream()
                        .map(c -> new CriterioResponse(c.getCriterio(), c.getNota(), c.getComentario())).toList() : null,
                verNotas && fichaSubmetida ? ficha.getResultado().multiply(QUATRO) : null,
                verNotas ? a.getNotaFinal() : null,
                gestor ? notaPrevista(a, e, fichaSubmetida ? ficha.getResultado().multiply(QUATRO) : null) : null,
                verNotas ? a.getResultado() : null,
                verNotas ? a.getMotivoResultado() : null,
                a.isSemFicha() || (dispensada && a.getEstado() != EstadoAvaliacao.FECHADA),
                verNotas ? a.getParecer() : null,
                a.getHorasValidadas(),
                a.getFechadaEm(),
                verNotas ? historicoRepository.findByAvaliacao_IdOrderByCriadoEmAscIdAsc(a.getId()).stream()
                        .map(h -> new HistoricoAvaliacaoResponse(h.getEvento(), Ref.de(h.getAutor()), h.getDetalhe(),
                                h.getCriadoEm())).toList() : List.of(),
                e.isSemAcompanhamento());
    }

    /**
     * A nota que o fecho daria agora: os 7 critérios a)–g) e h) (ou, depois do prazo da ficha ou num externo, sem h),
     * com os pesos configurados. null com a avaliação fechada ou com algo em falta.
     */
    private BigDecimal notaPrevista(Avaliacao a, Estagio e, BigDecimal h) {
        if (a.getEstado() == EstadoAvaliacao.FECHADA) {
            return null;
        }
        Map<CriterioRelatorio, BigDecimal> notas = new EnumMap<>(CriterioRelatorio.class);
        for (var c : classificacaoRepository.findByAvaliacao_IdOrderByCriterio(a.getId())) {
            if (c.getNota() != null) {
                notas.put(c.getCriterio(), c.getNota());
            }
        }
        if (notas.size() < CriterioRelatorio.values().length) {
            return null;
        }
        if (h == null && !FichaDaEmpresa.dispensada(e) && (e.isSemAcompanhamento()
                || !Prazos.passou(Prazos.ficha(e.getDataFim(), propriedades), Instant.now(relogio)))) {
            return null;
        }
        return NotaFinal.calcular(notas, h, propriedades.getPesos());
    }

    private AvaliacaoResumoResponse resumo(Avaliacao a) {
        Estagio e = a.getEstagio();
        boolean ficha = fichaRepository.findByAvaliacao_Id(a.getId()).map(f -> f.getSubmetidaEm() != null).orElse(false);
        boolean relatorio = relatorioRepository.findByAvaliacao_IdAndTipo(a.getId(), TipoRelatorio.FINAL).isPresent();
        return new AvaliacaoResumoResponse(e.getId(), Ref.de(e.getEstudante().getUsuario()),
                e.getEstudante().getNumeroEstudante(), new Ref(e.getEmpresa().getId(), e.getEmpresa().getNome()),
                a.getEstado(), ficha, relatorio,
                e.isSemAcompanhamento() ? null : Prazos.relatorio(e.getDataFim(), propriedades), a.getNotaFinal(),
                a.getResultado());
    }
}
