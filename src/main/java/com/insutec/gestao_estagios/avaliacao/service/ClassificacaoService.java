package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.avaliacao.dto.AvaliacaoResponse;
import com.insutec.gestao_estagios.avaliacao.dto.ClassificacaoRequest;
import com.insutec.gestao_estagios.avaliacao.dto.FechoRequest;
import com.insutec.gestao_estagios.avaliacao.dto.MotivoReaberturaRequest;
import com.insutec.gestao_estagios.avaliacao.entity.*;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.repository.ClassificacaoCriterioRepository;
import com.insutec.gestao_estagios.avaliacao.repository.FichaEmpresaRepository;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Classificação do relatório pelo orientador (critérios a–g), fecho com a
 * nota (h = ficha × 4) e reabertura pela coordenação (spec Fase 5, §7; D1, D12–D14).
 */
@Service
public class ClassificacaoService {

    private static final BigDecimal VINTE = BigDecimal.valueOf(20);
    private static final BigDecimal QUATRO = BigDecimal.valueOf(4);
    private static final int PARECER_MINIMO = 20;

    private final AcessoAvaliacao acesso;
    private final AvaliacaoRepository avaliacaoRepository;
    private final ClassificacaoCriterioRepository classificacaoRepository;
    private final FichaEmpresaRepository fichaRepository;
    private final RelatorioEstagioRepository relatorioRepository;
    private final RegistoDiarioRepository registoRepository;
    private final HistoricoAvaliacoes historico;
    private final UsuarioAtual usuarioAtual;
    private final AvaliacaoProperties propriedades;
    private final ConsultaAvaliacaoService consulta;
    private final Clock relogio;

    public ClassificacaoService(AcessoAvaliacao acesso, AvaliacaoRepository avaliacaoRepository,
                                ClassificacaoCriterioRepository classificacaoRepository,
                                FichaEmpresaRepository fichaRepository,
                                RelatorioEstagioRepository relatorioRepository,
                                RegistoDiarioRepository registoRepository, HistoricoAvaliacoes historico,
                                UsuarioAtual usuarioAtual, AvaliacaoProperties propriedades,
                                ConsultaAvaliacaoService consulta, Clock relogio) {
        this.acesso = acesso;
        this.avaliacaoRepository = avaliacaoRepository;
        this.classificacaoRepository = classificacaoRepository;
        this.fichaRepository = fichaRepository;
        this.relatorioRepository = relatorioRepository;
        this.registoRepository = registoRepository;
        this.historico = historico;
        this.usuarioAtual = usuarioAtual;
        this.propriedades = propriedades;
        this.consulta = consulta;
        this.relogio = relogio;
    }

    /** Guarda critérios (parciais) e o parecer; pode voltar-se a guardar até fechar. */
    @Transactional
    public AvaliacaoResponse guardar(Long estagioId, ClassificacaoRequest r, Authentication autor) {
        Avaliacao a = acesso.doOrientador(estagioId, autor);
        acesso.exigirConcluido(a);
        acesso.exigirAberta(a);
        DevolucaoRelatorio.exigirNaoDevolvido(a, relatorioRepository);
        Map<CriterioRelatorio, BigDecimal> notas = r.criterios() == null ? Map.of() : r.criterios();
        if (notas.values().stream().anyMatch(n -> !valida(n))) {
            throw new RegraNegocioException("Cada critério tem de ser de 0 a 20, em meios valores.");
        }
        // Classificar antes da entrega bloquearia o relatório (já não se substitui depois da 1.ª classificação).
        if (!notas.isEmpty()
                && relatorioRepository.findByAvaliacao_IdAndTipo(a.getId(), TipoRelatorio.FINAL).isEmpty()) {
            throw new RegraNegocioException("O relatório final ainda não foi entregue.");
        }
        boolean primeira = !classificacaoRepository.existsByAvaliacao_Id(a.getId());

        Map<CriterioRelatorio, ClassificacaoCriterio> existentes = new EnumMap<>(CriterioRelatorio.class);
        classificacaoRepository.findByAvaliacao_IdOrderByCriterio(a.getId())
                .forEach(c -> existentes.put(c.getCriterio(), c));
        notas.forEach((criterio, nota) -> {
            ClassificacaoCriterio c = existentes.computeIfAbsent(criterio, k -> {
                ClassificacaoCriterio novo = new ClassificacaoCriterio();
                novo.setAvaliacao(a);
                novo.setCriterio(k);
                return novo;
            });
            c.setNota(nota);
            classificacaoRepository.save(c);
        });
        if (r.comentarios() != null) {
            r.comentarios().forEach((criterio, comentario) -> {
                ClassificacaoCriterio c = existentes.get(criterio);
                if (c != null) {
                    c.setComentario(comentario == null || comentario.isBlank() ? null : comentario.trim());
                    classificacaoRepository.save(c);
                }
            });
        }
        if (r.parecer() != null) {
            a.setParecer(r.parecer().isBlank() ? null : r.parecer().trim());
        }
        avaliacaoRepository.save(a);
        if (primeira && !notas.isEmpty()) {
            historico.registar(a, "CLASSIFICACAO_GUARDADA", usuarioAtual.usuario(autor), null);
        }
        return consulta.paraResponse(a, autor);
    }

    /** Regras de fecho pela ordem da spec §7. */
    @Transactional
    public AvaliacaoResponse fechar(Long estagioId, FechoRequest f, Authentication autor) {
        Avaliacao a = acesso.doOrientador(estagioId, autor);
        acesso.exigirConcluido(a);
        acesso.exigirAberta(a);
        DevolucaoRelatorio.exigirNaoDevolvido(a, relatorioRepository);
        Estagio e = a.getEstagio();
        Instant agora = Instant.now(relogio);
        // Sem acompanhamento não há prazos: o relatório existe sempre e a ficha transcreve-se dele.
        boolean semAcompanhamento = e.isSemAcompanhamento();
        boolean semFichaPedido = !semAcompanhamento && f != null && Boolean.TRUE.equals(f.semFicha());
        boolean semRelatorioPedido = !semAcompanhamento && f != null && Boolean.TRUE.equals(f.semRelatorio());

        long porDecidir = registoRepository.countByEstagio_IdAndEstadoIn(e.getId(),
                EnumSet.of(EstadoRegisto.SUBMETIDO, EstadoRegisto.ABERTO));
        if (porDecidir > 0) {
            throw new RegraNegocioException("Há " + porDecidir + " registos por decidir.");
        }

        // Externo: não há ficha da empresa; a nota sai só de a)–g).
        boolean dispensada = FichaDaEmpresa.dispensada(e);
        FichaEmpresa ficha = dispensada ? null : fichaRepository.findByAvaliacao_Id(a.getId())
                .filter(x -> x.getSubmetidaEm() != null).orElse(null);
        boolean semFicha = dispensada;
        if (ficha == null && !dispensada) {
            if (!semFichaPedido || !Prazos.passou(Prazos.ficha(e.getDataFim(), propriedades), agora)) {
                throw new RegraNegocioException("A ficha da empresa ainda não foi submetida.");
            }
            semFicha = true;
        }

        BigDecimal horas = semAcompanhamento ? e.getHorasDeclaradas() : registoRepository.horasValidadas(e.getId());
        if (relatorioRepository.findByAvaliacao_IdAndTipo(a.getId(), TipoRelatorio.FINAL).isEmpty()) {
            if (!semRelatorioPedido || !Prazos.passou(Prazos.relatorio(e.getDataFim(), propriedades), agora)) {
                throw new RegraNegocioException("O relatório final ainda não foi entregue.");
            }
            return fecharComo(a, null, ResultadoAvaliacao.REPROVADO, "Relatório não entregue.", semFicha, horas,
                    agora, autor);
        }

        Map<CriterioRelatorio, BigDecimal> notas = new EnumMap<>(CriterioRelatorio.class);
        classificacaoRepository.findByAvaliacao_IdOrderByCriterio(a.getId())
                .forEach(c -> notas.put(c.getCriterio(), c.getNota()));
        String emFalta = Arrays.stream(CriterioRelatorio.values())
                .filter(c -> !notas.containsKey(c))
                .map(Enum::name)
                .collect(Collectors.joining(", "));
        if (!emFalta.isEmpty()) {
            throw new RegraNegocioException("Faltam critérios por classificar: " + emFalta + ".");
        }
        if (a.getParecer() == null || a.getParecer().trim().length() < PARECER_MINIMO) {
            throw new RegraNegocioException("O parecer é obrigatório.");
        }

        BigDecimal h = semFicha ? null : ficha.getResultado().multiply(QUATRO);
        BigDecimal nota = NotaFinal.calcular(notas, h, propriedades.getPesos());
        ResultadoAvaliacao resultado = NotaFinal.resultado(nota, propriedades.getNotaAprovacao());
        String motivo = null;
        if (horas.compareTo(BigDecimal.valueOf(propriedades.getHorasMinimas())) < 0) {
            resultado = ResultadoAvaliacao.REPROVADO;
            motivo = "Horas insuficientes (" + horas.setScale(1).toPlainString().replace('.', ',') + " de "
                    + propriedades.getHorasMinimas() + ").";
        }
        return fecharComo(a, nota, resultado, motivo, semFicha, horas, agora, autor);
    }

    @Transactional
    public AvaliacaoResponse reabrir(Long estagioId, MotivoReaberturaRequest r, Authentication autor) {
        Avaliacao a = acesso.daCoordenacao(estagioId, autor);
        if (a.getEstado() != EstadoAvaliacao.FECHADA) {
            throw new RegraNegocioException("Só é possível reabrir uma avaliação fechada.");
        }
        a.setEstado(EstadoAvaliacao.REABERTA);
        a.setFechadaEm(null);
        avaliacaoRepository.save(a);
        historico.registar(a, "REABERTA", usuarioAtual.usuario(autor), r.motivo().trim());
        return consulta.paraResponse(a, autor);
    }

    private AvaliacaoResponse fecharComo(Avaliacao a, BigDecimal nota, ResultadoAvaliacao resultado, String motivo,
                                         boolean semFicha, BigDecimal horas, Instant agora, Authentication autor) {
        a.setEstado(EstadoAvaliacao.FECHADA);
        a.setNotaFinal(nota);
        a.setResultado(resultado);
        a.setMotivoResultado(motivo);
        a.setSemFicha(semFicha);
        a.setHorasValidadas(horas);
        a.setFechadaEm(agora);
        a.setFechadaPor(usuarioAtual.usuario(autor));
        avaliacaoRepository.save(a);
        historico.registar(a, "FECHADA", a.getFechadaPor(),
                (nota == null ? "Sem nota" : "Nota " + nota.toPlainString().replace('.', ',')) + " — " + resultado
                        + (motivo == null ? "" : " (" + motivo + ")"));
        return consulta.paraResponse(a, autor);
    }

    /** 0 a 20, em meios valores. */
    private static boolean valida(BigDecimal n) {
        return n != null && n.signum() >= 0 && n.compareTo(VINTE) <= 0
                && n.multiply(BigDecimal.valueOf(2)).stripTrailingZeros().scale() <= 0;
    }
}
