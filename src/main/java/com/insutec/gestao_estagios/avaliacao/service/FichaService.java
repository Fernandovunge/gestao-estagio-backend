package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.shared.armazenamento.FicheiroResponse;
import com.insutec.gestao_estagios.shared.armazenamento.RespostaFicheiro;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.avaliacao.dto.DadosEmpresaRequest;
import com.insutec.gestao_estagios.avaliacao.dto.FichaRequest;
import com.insutec.gestao_estagios.avaliacao.dto.FichaResponse;
import com.insutec.gestao_estagios.avaliacao.dto.ProvaPresenca;
import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.entity.CriterioFicha;
import com.insutec.gestao_estagios.avaliacao.entity.FichaEmpresa;
import com.insutec.gestao_estagios.avaliacao.repository.FichaEmpresaRepository;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.estagios.dto.ResumoResponse;
import com.insutec.gestao_estagios.estagios.entity.Aviso;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.service.AcessoEstagio;
import com.insutec.gestao_estagios.estagios.service.ResumoService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Ficha oficial de avaliação pela empresa (spec Fase 5, §5; D2, D3, D11):
 * o supervisor preenche os 8 critérios com sugestões automáticas.
 */
@Service
public class FichaService {

    private final AcessoAvaliacao acesso;
    private final AcessoEstagio acessoEstagio;
    private final FichaEmpresaRepository fichaRepository;
    private final HistoricoAvaliacoes historico;
    private final ResumoService resumoService;
    private final RegistoDiarioRepository registoRepository;
    private final UsuarioAtual usuarioAtual;
    private final AvaliacaoProperties propriedades;
    private final ArmazenamentoFicheiros armazenamento;
    private final RelatorioEstagioRepository relatorioRepository;
    private final Clock relogio;

    public FichaService(AcessoAvaliacao acesso, AcessoEstagio acessoEstagio, FichaEmpresaRepository fichaRepository,
                        HistoricoAvaliacoes historico, ResumoService resumoService,
                        RegistoDiarioRepository registoRepository, UsuarioAtual usuarioAtual,
                        AvaliacaoProperties propriedades,
                        ArmazenamentoFicheiros armazenamento,
                        RelatorioEstagioRepository relatorioRepository,
                        Clock relogio) {
        this.relatorioRepository = relatorioRepository;
        this.acesso = acesso;
        this.acessoEstagio = acessoEstagio;
        this.fichaRepository = fichaRepository;
        this.historico = historico;
        this.resumoService = resumoService;
        this.registoRepository = registoRepository;
        this.usuarioAtual = usuarioAtual;
        this.propriedades = propriedades;
        this.armazenamento = armazenamento;
        this.relogio = relogio;
    }

    /** O supervisor vê sempre; os outros só depois de submetida. */
    @Transactional(readOnly = true)
    public FichaResponse obter(Long estagioId, Authentication autor) {
        Avaliacao a = acesso.paraLeitura(estagioId, autor);
        FichaEmpresa ficha = fichaRepository.findByAvaliacao_Id(a.getId()).orElse(null);
        boolean supervisor = acessoEstagio.ehAcompanhante(a.getEstagio(), autor)
                // No externo, o estudante acompanha a ficha que ele próprio enviou.
                || (a.getEstagio().isExterno() && acessoEstagio.ehEstudante(a.getEstagio(), autor));
        if (!supervisor && (ficha == null || ficha.getSubmetidaEm() == null)) {
            throw new RecursoNaoEncontradoException("A ficha ainda não foi submetida.");
        }
        return paraResponse(a, ficha);
    }

    @Transactional
    public FichaResponse guardar(Long estagioId, FichaRequest r, Authentication autor) {
        Avaliacao a = acesso.doAcompanhante(estagioId, autor);
        acesso.exigirConcluido(a);
        acesso.exigirAberta(a);
        DevolucaoRelatorio.exigirNaoDevolvido(a, relatorioRepository);
        Map<CriterioFicha, Integer> criterios = r.criterios() == null ? Map.of() : r.criterios();
        if (criterios.values().stream().anyMatch(v -> v == null || v < 1 || v > 5)) {
            throw new RegraNegocioException("Cada critério tem de estar entre 1 e 5.");
        }

        FichaEmpresa ficha = fichaRepository.findByAvaliacao_Id(a.getId()).orElseGet(() -> nova(a));
        criterios.forEach(ficha::definir);
        if (r.comentario() != null) {
            ficha.setComentario(r.comentario().isBlank() ? null : r.comentario().trim());
        }
        // A empresa da instituição (interno) é de todos os internos: os dados dela não mudam a partir de uma ficha.
        if (!a.getEstagio().isInterno()) {
            preencherEmpresa(a.getEstagio().getEmpresa(), r.dadosEmpresa());
        }
        ficha.setSupervisor(usuarioAtual.usuario(autor));
        ficha.setAtualizadaEm(Instant.now(relogio));
        if (ficha.getSubmetidaEm() != null) {
            ficha.setResultado(media(ficha));
            historico.registar(a, "FICHA_ALTERADA", ficha.getSupervisor(), resumoCriterios(ficha));
        }
        return paraResponse(a, fichaRepository.save(ficha));
    }

    @Transactional
    public FichaResponse submeter(Long estagioId, Authentication autor) {
        Avaliacao a = acesso.doAcompanhante(estagioId, autor);
        acesso.exigirConcluido(a);
        acesso.exigirAberta(a);
        DevolucaoRelatorio.exigirNaoDevolvido(a, relatorioRepository);
        FichaEmpresa ficha = fichaRepository.findByAvaliacao_Id(a.getId()).orElseGet(() -> nova(a));
        boolean semAcompanhamento = a.getEstagio().isSemAcompanhamento();
        // Sem acompanhamento, a ficha vem anexada ao relatório final (não há PDF à parte).
        if (a.getEstagio().isExterno() && !semAcompanhamento && ficha.getFicheiro() == null) {
            throw new RegraNegocioException("Envie primeiro a ficha assinada pela empresa.");
        }
        String emFalta = Arrays.stream(CriterioFicha.values())
                .filter(c -> !ficha.criterios().containsKey(c))
                .map(Enum::name)
                .collect(Collectors.joining(", "));
        if (!emFalta.isEmpty()) {
            throw new RegraNegocioException("Faltam critérios na ficha: " + emFalta + ".");
        }
        Empresa empresa = a.getEstagio().getEmpresa();
        if (empresa.getTipo() == null || vazio(empresa.getSetorAtividade()) || vazio(empresa.getLocalidade())) {
            throw new RegraNegocioException("Faltam dados da empresa: tipo, setor ou localidade.");
        }
        Instant agora = Instant.now(relogio);
        ficha.setResultado(media(ficha));
        ficha.setHorasTotal(semAcompanhamento ? a.getEstagio().getHorasDeclaradas()
                : registoRepository.horasValidadas(a.getEstagio().getId()));
        ficha.setSubmetidaEm(agora);
        ficha.setForaDoPrazo(!semAcompanhamento
                && Prazos.passou(Prazos.ficha(a.getEstagio().getDataFim(), propriedades), agora));
        ficha.setSupervisor(usuarioAtual.usuario(autor));
        ficha.setAtualizadaEm(agora);
        historico.registar(a, "FICHA_SUBMETIDA", ficha.getSupervisor(), "Resultado " + ficha.getResultado());
        return paraResponse(a, fichaRepository.save(ficha));
    }

    /**
     * Estágio externo: o estudante envia a ficha oficial assinada e carimbada pela empresa (PDF, 5 MB);
     * o orientador transcreve as notas. Enviar de novo substitui o PDF.
     */
    @Transactional
    public FichaResponse enviarFicheiro(Long estagioId, org.springframework.web.multipart.MultipartFile ficheiro,
                                        Authentication autor) {
        Avaliacao a = acesso.doEstudante(estagioId, autor);
        if (!a.getEstagio().isExterno() || a.getEstagio().isSemAcompanhamento()) {
            throw new RecursoNaoEncontradoException("Ficha não encontrada.");
        }
        acesso.exigirConcluido(a);
        acesso.exigirAberta(a);
        FichaEmpresa ficha = fichaRepository.findByAvaliacao_Id(a.getId()).orElseGet(() -> nova(a));
        if (ficha.getSubmetidaEm() != null) {
            throw new RegraNegocioException("A ficha já foi submetida; já não se troca o PDF.");
        }
        var anterior = ficha.getFicheiro();
        ficha.setFicheiro(armazenamento.guardarPdf(ficheiro, "fichas", usuarioAtual.usuario(autor)));
        ficha.setAtualizadaEm(Instant.now(relogio));
        FichaEmpresa guardada = fichaRepository.save(ficha);
        if (anterior != null) {
            armazenamento.apagar(anterior);
        }
        return paraResponse(a, guardada);
    }

    /** O PDF da ficha assinada (estágio externo), para quem pode ver a ficha. */
    @Transactional(readOnly = true)
    public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> ficheiro(Long estagioId,
                                                                                                 Authentication autor) {
        Avaliacao a = acesso.paraLeitura(estagioId, autor);
        FichaEmpresa ficha = fichaRepository.findByAvaliacao_Id(a.getId())
                .filter(f -> f.getFicheiro() != null)
                .orElseThrow(() -> new RecursoNaoEncontradoException("A ficha assinada ainda não foi enviada."));
        return RespostaFicheiro.pdf(ficha.getFicheiro(),
                armazenamento.ler(ficha.getFicheiro()));
    }

    private FichaResponse paraResponse(Avaliacao a, FichaEmpresa ficha) {
        Estagio e = a.getEstagio();
        Empresa empresa = e.getEmpresa();
        ResumoResponse resumo = resumoService.calcular(e);
        ProvaPresenca prova = new ProvaPresenca(resumo.diasPrevistos(), resumo.diasComRegisto(), resumo.diasEmFalta(),
                resumo.faltasJustificadas(), resumo.avisos().getOrDefault(Aviso.ATRASO, 0), resumo.avisos(),
                resumo.horasValidadas());
        BigDecimal horas = ficha != null && ficha.getHorasTotal() != null ? ficha.getHorasTotal()
                : e.isSemAcompanhamento() ? e.getHorasDeclaradas() : registoRepository.horasValidadas(e.getId());
        return new FichaResponse(
                e.getEstudante().getUsuario().getNomeCompleto(),
                e.getEstudante().getNumeroEstudante(),
                new Ref(empresa.getId(), empresa.getNome()),
                empresa.getTipo(),
                // Interno: o setor do INSUTEC e o professor-orientador no lugar do supervisor (spec 2026-11-23, secção 5).
                e.isInterno() && e.getSetor() != null ? e.getSetor() : empresa.getSetorAtividade(),
                empresa.getLocalidade(),
                e.isInterno() && e.getOrientador() != null ? Ref.de(e.getOrientador().getUsuario())
                        : e.getSupervisor() == null ? null : Ref.de(e.getSupervisor().getUsuario()),
                horas,
                ficha == null ? Map.of() : ficha.criterios(),
                SugestaoFicha.de(resumo.assiduidade(), propriedades.getEscaloesSugestao()),
                SugestaoFicha.de(resumo.pontualidadeChegada(), propriedades.getEscaloesSugestao()),
                prova,
                resumo.atividades(),
                ficha == null ? null : ficha.getComentario(),
                ficha == null ? null : ficha.getResultado(),
                ficha == null ? null : ficha.getSubmetidaEm(),
                ficha != null && ficha.isForaDoPrazo(),
                e.isSemAcompanhamento() ? null : Prazos.ficha(e.getDataFim(), propriedades),
                e.isExterno(),
                ficha == null ? null : FicheiroResponse.de(ficha.getFicheiro()),
                e.isInterno());
    }

    private FichaEmpresa nova(Avaliacao a) {
        FichaEmpresa f = new FichaEmpresa();
        f.setAvaliacao(a);
        return f;
    }

    /** Só preenche os campos que a empresa ainda não tem. */
    private static void preencherEmpresa(Empresa empresa, DadosEmpresaRequest d) {
        if (d == null) {
            return;
        }
        if (empresa.getTipo() == null && d.tipo() != null) {
            empresa.setTipo(d.tipo());
        }
        if (vazio(empresa.getSetorAtividade()) && !vazio(d.setorAtividade())) {
            empresa.setSetorAtividade(d.setorAtividade().trim());
        }
        if (vazio(empresa.getLocalidade()) && !vazio(d.localidade())) {
            empresa.setLocalidade(d.localidade().trim());
        }
    }

    /** Média dos critérios presentes, 1 casa decimal (resultado final da ficha, 1 a 5). */
    private static BigDecimal media(FichaEmpresa f) {
        Map<CriterioFicha, Integer> c = f.criterios();
        if (c.isEmpty()) {
            return null;
        }
        int soma = c.values().stream().mapToInt(Integer::intValue).sum();
        return BigDecimal.valueOf(soma).divide(BigDecimal.valueOf(c.size()), 1, RoundingMode.HALF_UP);
    }

    private static String resumoCriterios(FichaEmpresa f) {
        return f.criterios().entrySet().stream()
                .map(e -> e.getKey().name() + "=" + e.getValue())
                .collect(Collectors.joining(", "));
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }
}
