package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.avaliacao.dto.ComentarioRequest;
import com.insutec.gestao_estagios.avaliacao.dto.DevolucaoRequest;
import com.insutec.gestao_estagios.avaliacao.dto.RelatorioResponse;
import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.EstadoAvaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.RelatorioEstagio;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.avaliacao.eventos.AvaliacaoRegistada;
import com.insutec.gestao_estagios.avaliacao.repository.ClassificacaoCriterioRepository;
import com.insutec.gestao_estagios.avaliacao.repository.FichaEmpresaRepository;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.service.AcessoEstagio;
import com.insutec.gestao_estagios.externos.repository.PedidoEstagioExternoRepository;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import com.insutec.gestao_estagios.shared.armazenamento.FicheiroResponse;
import com.insutec.gestao_estagios.shared.armazenamento.RespostaFicheiro;
import com.insutec.gestao_estagios.shared.armazenamento.ValidadorPdf;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Relatórios do estudante (spec Fase 5, §6): o final (PDF, classificado pelo
 * orientador) e o intercalar opcional (D10).
 */
@Service
public class RelatorioService {

    static final String PASTA = "relatorios";
    static final String NAO_ENCONTRADO = "Relatório não encontrado.";

    private final AcessoAvaliacao acesso;
    private final AcessoEstagio acessoEstagio;
    private final RelatorioEstagioRepository relatorioRepository;
    private final ClassificacaoCriterioRepository classificacaoRepository;
    private final FichaEmpresaRepository fichaRepository;
    private final PedidoEstagioExternoRepository pedidosExternos;
    private final ArmazenamentoFicheiros armazenamento;
    private final HistoricoAvaliacoes historico;
    private final UsuarioAtual usuarioAtual;
    private final AvaliacaoProperties propriedades;
    private final Clock relogio;
    private final ApplicationEventPublisher eventos;

    public RelatorioService(AcessoAvaliacao acesso, AcessoEstagio acessoEstagio,
                            RelatorioEstagioRepository relatorioRepository,
                            ClassificacaoCriterioRepository classificacaoRepository, FichaEmpresaRepository fichaRepository,
                            ArmazenamentoFicheiros armazenamento, HistoricoAvaliacoes historico,
                            UsuarioAtual usuarioAtual, AvaliacaoProperties propriedades,
                            PedidoEstagioExternoRepository pedidosExternos, Clock relogio,
                            ApplicationEventPublisher eventos) {
        this.eventos = eventos;
        this.acesso = acesso;
        this.acessoEstagio = acessoEstagio;
        this.relatorioRepository = relatorioRepository;
        this.classificacaoRepository = classificacaoRepository;
        this.fichaRepository = fichaRepository;
        this.pedidosExternos = pedidosExternos;
        this.armazenamento = armazenamento;
        this.historico = historico;
        this.usuarioAtual = usuarioAtual;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    /** Substitui-se até o orientador começar a classificar. */
    @Transactional
    public RelatorioResponse entregarFinal(Long estagioId, MultipartFile ficheiro, Authentication autor) {
        Avaliacao a = acesso.doEstudante(estagioId, autor);
        acesso.exigirConcluido(a);
        acesso.exigirAberta(a);
        if (a.getEstagio().isSemAcompanhamento()) {
            // A coordenação já verificou o relatório do pedido: só se troca depois de o orientador o devolver.
            boolean devolvido = relatorioRepository.findByAvaliacao_IdAndTipo(a.getId(), TipoRelatorio.FINAL)
                    .map(r -> r.getDevolvidoEm() != null).orElse(false);
            if (!devolvido) {
                throw new RegraNegocioException("O relatório só se substitui quando o orientador o devolver.");
            }
        } else if (classificacaoRepository.existsByAvaliacao_Id(a.getId())) {
            throw new RegraNegocioException("O relatório já está a ser classificado.");
        }
        return entregar(a, TipoRelatorio.FINAL, ficheiro, prazo(a, TipoRelatorio.FINAL), autor);
    }

    /** Só com app.avaliacao.relatorio-intercalar ligado; substitui-se até ao comentário do orientador. */
    @Transactional
    public RelatorioResponse entregarIntercalar(Long estagioId, MultipartFile ficheiro, Authentication autor) {
        exigirIntercalarAtivo();
        Avaliacao a = acesso.doEstudante(estagioId, autor);
        if (a.getEstagio().isSemAcompanhamento()) {
            throw new RecursoNaoEncontradoException("O relatório intercalar não está ativo.");
        }
        acesso.exigirAberta(a);
        relatorioRepository.findByAvaliacao_IdAndTipo(a.getId(), TipoRelatorio.INTERCALAR)
                .filter(r -> r.getComentarioOrientador() != null)
                .ifPresent(r -> {
                    throw new RegraNegocioException("O relatório intercalar já foi comentado.");
                });
        return entregar(a, TipoRelatorio.INTERCALAR, ficheiro, prazo(a, TipoRelatorio.INTERCALAR), autor);
    }

    @Transactional
    public RelatorioResponse comentarIntercalar(Long estagioId, ComentarioRequest c, Authentication autor) {
        exigirIntercalarAtivo();
        Avaliacao a = acesso.doOrientador(estagioId, autor);
        RelatorioEstagio r = relatorioRepository.findByAvaliacao_IdAndTipo(a.getId(), TipoRelatorio.INTERCALAR)
                .orElseThrow(() -> new RecursoNaoEncontradoException("O relatório intercalar ainda não foi entregue."));
        r.setComentarioOrientador(c.comentario().trim());
        r.setComentadoEm(Instant.now(relogio));
        RelatorioEstagio gravado = relatorioRepository.save(r);
        eventos.publishEvent(new AvaliacaoRegistada(a.getId(), "INTERCALAR_COMENTADO", usuarioAtual.id(autor), null));
        return paraResponse(gravado, prazo(a, TipoRelatorio.INTERCALAR));
    }

    /**
     * Estágio sem acompanhamento: o orientador devolve o relatório (ficha em falta ou ilegível) antes de
     * transcrever a ficha. O estudante envia a nova versão por {@link #entregarFinal}.
     */
    @Transactional
    public RelatorioResponse devolver(Long estagioId, DevolucaoRequest d, Authentication autor) {
        Avaliacao a = acesso.doOrientador(estagioId, autor);
        if (!a.getEstagio().isSemAcompanhamento()) {
            throw new RecursoNaoEncontradoException(NAO_ENCONTRADO);
        }
        RelatorioEstagio r = relatorioRepository.findByAvaliacao_IdAndTipo(a.getId(), TipoRelatorio.FINAL)
                .orElseThrow(() -> new RecursoNaoEncontradoException(NAO_ENCONTRADO));
        boolean fichaSubmetida = fichaRepository.findByAvaliacao_Id(a.getId())
                .map(f -> f.getSubmetidaEm() != null).orElse(false);
        if (a.getEstado() == EstadoAvaliacao.FECHADA || fichaSubmetida || r.getDevolvidoEm() != null) {
            throw new RegraNegocioException("Já não é possível devolver o relatório.");
        }
        String motivo = d.motivo().trim();
        r.setDevolvidoEm(Instant.now(relogio));
        r.setMotivoDevolucao(motivo);
        RelatorioEstagio gravado = relatorioRepository.save(r);
        historico.registar(a, "RELATORIO_DEVOLVIDO", usuarioAtual.usuario(autor), motivo);
        return paraResponse(gravado, prazo(a, TipoRelatorio.FINAL));
    }

    /** O relatório é académico: o supervisor e a empresa não o descarregam. */
    @Transactional(readOnly = true)
    public ResponseEntity<Resource> descarregar(Long estagioId, TipoRelatorio tipo, Authentication autor) {
        if (tipo == TipoRelatorio.INTERCALAR) {
            exigirIntercalarAtivo();
        }
        Avaliacao a = acesso.paraLeitura(estagioId, autor);
        Estagio e = a.getEstagio();
        boolean pode = acessoEstagio.ehEstudante(e, autor) || UsuarioAtual.temPapel(autor, "ORIENTADOR")
                || UsuarioAtual.temPapel(autor, "INSTITUICAO") || UsuarioAtual.temPapel(autor, "ADMIN");
        if (!pode) {
            throw new RecursoNaoEncontradoException(NAO_ENCONTRADO);
        }
        RelatorioEstagio r = relatorioRepository.findByAvaliacao_IdAndTipo(a.getId(), tipo)
                .orElseThrow(() -> new RecursoNaoEncontradoException(NAO_ENCONTRADO));
        return RespostaFicheiro.pdf(r.getFicheiro(), armazenamento.ler(r.getFicheiro()));
    }

    public RelatorioResponse paraResponse(RelatorioEstagio r, LocalDate prazo) {
        return new RelatorioResponse(r.getTipo(), FicheiroResponse.de(r.getFicheiro()), r.getEntregueEm(),
                r.isNoPrazo(), prazo, r.getComentarioOrientador(), r.getComentadoEm(), r.getDevolvidoEm(),
                r.getMotivoDevolucao());
    }

    /** Sem prazo (null) num estágio sem acompanhamento: o relatório chegou com o pedido. */
    public LocalDate prazo(Avaliacao a, TipoRelatorio tipo) {
        Estagio e = a.getEstagio();
        if (e.isSemAcompanhamento()) {
            return null;
        }
        return tipo == TipoRelatorio.FINAL
                ? Prazos.relatorio(e.getDataFim(), propriedades)
                : Prazos.intercalar(e.getDataInicio(), e.getDataFim(), propriedades);
    }

    private RelatorioResponse entregar(Avaliacao a, TipoRelatorio tipo, MultipartFile ficheiro, LocalDate prazo,
                                       Authentication autor) {
        ValidadorPdf.validar(ficheiro);
        Instant agora = Instant.now(relogio);
        Ficheiro novo = armazenamento.guardarPdf(ficheiro, PASTA, a.getEstagio().getEstudante().getUsuario(),
                ArmazenamentoFicheiros.LIMITE_RELATORIO_BYTES);
        RelatorioEstagio r = relatorioRepository.findByAvaliacao_IdAndTipo(a.getId(), tipo).orElse(null);
        Ficheiro anterior = null;
        if (r == null) {
            r = new RelatorioEstagio();
            r.setAvaliacao(a);
            r.setTipo(tipo);
        } else {
            anterior = r.getFicheiro();
        }
        boolean reenvio = r.getDevolvidoEm() != null;
        r.setFicheiro(novo);
        r.setEntregueEm(agora);
        r.setDevolvidoEm(null);
        r.setMotivoDevolucao(null);
        r.setNoPrazo(prazo == null || !Prazos.passou(prazo, agora));
        r = relatorioRepository.save(r);
        // Sem acompanhamento, o relatório do pedido (verificado pela coordenação) nunca se apaga; as versões
        // intermédias sim.
        if (anterior != null && !(a.getEstagio().isSemAcompanhamento() && anterior.getId() != null
                && pedidosExternos.existsByRelatorio_Id(anterior.getId()))) {
            armazenamento.apagar(anterior);
        }
        historico.registar(a, reenvio ? "RELATORIO_REENVIADO" : "RELATORIO_ENTREGUE", usuarioAtual.usuario(autor),
                tipo + (r.isNoPrazo() ? "" : " (fora do prazo)"));
        return paraResponse(r, prazo);
    }

    private void exigirIntercalarAtivo() {
        if (!propriedades.isRelatorioIntercalar()) {
            throw new RecursoNaoEncontradoException("O relatório intercalar não está ativo.");
        }
    }
}
