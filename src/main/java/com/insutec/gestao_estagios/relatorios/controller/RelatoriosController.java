package com.insutec.gestao_estagios.relatorios.controller;

import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.relatorios.documento.DocumentoDeclaracao;
import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEmpresaService;
import com.insutec.gestao_estagios.relatorios.documento.DocumentoEmpresa;
import com.insutec.gestao_estagios.relatorios.service.EnvioSemanalService;
import com.insutec.gestao_estagios.relatorios.dto.EnvioSemanalRequest;
import com.insutec.gestao_estagios.relatorios.dto.EnvioSemanalResponse;
import jakarta.validation.Valid;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.documento.DocumentoCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.DeclaracaoOrientacaoService;
import com.insutec.gestao_estagios.relatorios.service.AmbitoService;
import com.insutec.gestao_estagios.relatorios.modelo.TipoRelatorioCoordenacao;
import com.insutec.gestao_estagios.seguranca.acessos.EventoAcesso;
import com.insutec.gestao_estagios.seguranca.acessos.RegistoAcessosService;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.text.Normalizer;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Relatórios para descarregar (spec 2026-12-04). Passo 1: o da empresa; passo 2: a preferência do envio semanal;
 * passo 3: os da coordenação.
 */
@RestController
@RequestMapping("/api/relatorios")
public class RelatoriosController {

    /** Em minúsculas porque é o valor do parâmetro (?formato=pdf); outro valor dá 400. */
    public enum Formato { pdf, xlsx }

    static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final int MAXIMO_DIAS = 366;

    private final RelatorioEmpresaService dados;
    private final DocumentoEmpresa documento;
    private final EmpresaAtual empresaAtual;
    private final UsuarioAtual usuarioAtual;
    private final RegistoAcessosService acessos;
    private final Clock relogio;
    private final EnvioSemanalService preferencia;
    private final AmbitoService resolverAmbito;
    private final DeclaracaoOrientacaoService declaracao;
    private final Map<TipoRelatorioCoordenacao, DocumentoCoordenacao> coordenacao = new EnumMap<>(TipoRelatorioCoordenacao.class);

    public RelatoriosController(RelatorioEmpresaService dados, DocumentoEmpresa documento, EmpresaAtual empresaAtual,
                                UsuarioAtual usuarioAtual, RegistoAcessosService acessos, Clock relogio,
                                EnvioSemanalService preferencia, AmbitoService resolverAmbito,
                                List<DocumentoCoordenacao> relatoriosCoordenacao, DeclaracaoOrientacaoService declaracao) {
        this.resolverAmbito = resolverAmbito;
        this.declaracao = declaracao;
        relatoriosCoordenacao.forEach(r -> coordenacao.put(r.tipo(), r));
        this.dados = dados;
        this.documento = documento;
        this.empresaAtual = empresaAtual;
        this.usuarioAtual = usuarioAtual;
        this.acessos = acessos;
        this.relogio = relogio;
        this.preferencia = preferencia;
    }

    @GetMapping("/empresa")
    @PreAuthorize("hasRole('EMPRESA')")
    public ResponseEntity<byte[]> empresa(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                          @RequestParam(defaultValue = "pdf") Formato formato,
                                          Authentication autenticacao) {
        validarPeriodo(de, ate);
        RelatorioEmpresa r = dados.recolher(empresaAtual.obter(autenticacao).getId(), de, ate);
        byte[] conteudo = formato == Formato.pdf ? documento.pdf(r, false) : documento.xlsx(r);
        acessos.registar(EventoAcesso.RELATORIO_EMITIDO, usuarioAtual.id(autenticacao), "empresa:" + de + ":" + ate + ":" + formato);
        return ResponseEntity.ok()
                .contentType(formato == Formato.pdf ? MediaType.APPLICATION_PDF : XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(DocumentoEmpresa.nomeFicheiro(r, formato.name()), StandardCharsets.UTF_8).build().toString())
                .body(conteudo);
    }

    /**
     * Os dados do relatório da empresa em JSON, para a página de estatísticas: os mesmos números do PDF, sem gerar o
     * documento e sem registar emissão (ver o relatório não é emiti-lo).
     */
    @GetMapping("/empresa/estatisticas")
    @PreAuthorize("hasRole('EMPRESA')")
    public RelatorioEmpresa estatisticas(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                         Authentication autenticacao) {
        validarPeriodo(de, ate);
        return dados.recolher(empresaAtual.obter(autenticacao).getId(), de, ate);
    }

    @GetMapping("/empresa/envio-semanal")
    @PreAuthorize("hasRole('EMPRESA')")
    public EnvioSemanalResponse envioSemanal(Authentication autenticacao) {
        return preferencia.obter(autenticacao);
    }

    @PutMapping("/empresa/envio-semanal")
    @PreAuthorize("hasRole('EMPRESA')")
    public EnvioSemanalResponse mudarEnvioSemanal(@Valid @RequestBody EnvioSemanalRequest pedido, Authentication autenticacao) {
        return preferencia.mudar(autenticacao, pedido.ligado());
    }

    /**
     * Relatórios da coordenação, do ano letivo (por omissão o ativo) e de um curso ou de todos. Os mensais (geral,
     * estudantes, orientadores) são de um mês do ano ({@code mes=AAAA-MM}, por omissão o atual); os outros ignoram o mês.
     */
    @GetMapping("/coordenacao/{tipo}")
    @PreAuthorize("hasRole('INSTITUICAO')")
    public ResponseEntity<byte[]> coordenacao(@PathVariable String tipo, @RequestParam(required = false) Long anoLetivoId,
                                              @RequestParam(required = false) Long cursoId,
                                              @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth mes,
                                              @RequestParam(defaultValue = "pdf") Formato formato, Authentication autenticacao) {
        DocumentoCoordenacao relatorio = TipoRelatorioCoordenacao.deCaminho(tipo).map(coordenacao::get)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Relatório desconhecido."));
        if (relatorio.soPdf() && formato != Formato.pdf) {
            throw new RegraNegocioException("Este relatório só existe em PDF.");
        }
        Ambito a = resolverAmbito.resolver(autenticacao, anoLetivoId, cursoId);
        if (relatorio.mensal()) {
            a = AmbitoService.doMes(a, mes);
        }
        byte[] conteudo = formato == Formato.pdf ? relatorio.pdf(a) : relatorio.xlsx(a);
        acessos.registar(EventoAcesso.RELATORIO_EMITIDO, usuarioAtual.id(autenticacao), "coordenacao:" + tipo + ":"
                + a.anoLetivoId() + ":" + (cursoId == null ? "todos" : cursoId) + ":" + formato + (a.mes() == null ? "" : ":" + a.mes()));
        String nome = saneado(relatorio.tipo().titulo()) + "_" + (a.mes() == null ? a.anoDesignacao().replace('/', '-') : a.mes().toString())
                + (a.cursoNome() == null ? "" : "_" + saneado(a.cursoNome())) + "." + formato.name();
        return ResponseEntity.ok()
                .contentType(formato == Formato.pdf ? MediaType.APPLICATION_PDF : XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(nome, StandardCharsets.UTF_8).build().toString())
                .body(conteudo);
    }

    /** Declaração de Orientação de um orientador da instituição, no ano letivo (por omissão o ativo); só PDF. */
    @GetMapping("/coordenacao/declaracao-orientacao/{orientadorId}")
    @PreAuthorize("hasRole('INSTITUICAO')")
    public ResponseEntity<byte[]> declaracaoOrientacao(@PathVariable long orientadorId, @RequestParam(required = false) Long anoLetivoId,
                                                       Authentication autenticacao) {
        Ambito a = resolverAmbito.resolver(autenticacao, anoLetivoId, null);
        DeclaracaoOrientacaoService.Emitida d = declaracao.emitir(orientadorId, a);
        acessos.registar(EventoAcesso.RELATORIO_EMITIDO, usuarioAtual.id(autenticacao), "coordenacao:declaracao:" + orientadorId + ":"
                + a.anoLetivoId() + ":pdf");
        String nome = saneado(DocumentoDeclaracao.TITULO) + "_" + saneado(d.orientador()) + "_" + a.anoDesignacao().replace('/', '-') + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(nome, StandardCharsets.UTF_8).build().toString())
                .body(d.pdf());
    }

    private static String saneado(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
    }

    private void validarPeriodo(LocalDate de, LocalDate ate) {
        if (de.isAfter(ate)) {
            throw new RegraNegocioException("A data de início tem de ser anterior ou igual à data de fim.");
        }
        if (ChronoUnit.DAYS.between(de, ate) + 1 > MAXIMO_DIAS) {
            throw new RegraNegocioException("O período não pode passar de um ano.");
        }
        if (ate.isAfter(LocalDate.now(relogio.withZone(Formatos.LUANDA)))) {
            throw new RegraNegocioException("O período não pode terminar depois de hoje.");
        }
    }
}
