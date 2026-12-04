package com.insutec.gestao_estagios.relatorios.controller;

import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.relatorios.base.Formatos;
import com.insutec.gestao_estagios.relatorios.empresa.DadosRelatorioEmpresa;
import com.insutec.gestao_estagios.relatorios.empresa.DocumentoEmpresa;
import com.insutec.gestao_estagios.relatorios.empresa.PreferenciaEnvioSemanal;
import com.insutec.gestao_estagios.relatorios.dto.EnvioSemanalRequest;
import com.insutec.gestao_estagios.relatorios.dto.EnvioSemanalResponse;
import jakarta.validation.Valid;
import com.insutec.gestao_estagios.relatorios.empresa.RelatorioEmpresa;
import com.insutec.gestao_estagios.seguranca.acessos.EventoAcesso;
import com.insutec.gestao_estagios.seguranca.acessos.RegistoAcessosService;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Relatórios para descarregar (spec 2026-12-04). Passo 1: o da empresa; passo 2: a preferência do envio semanal. */
@RestController
@RequestMapping("/api/relatorios")
public class RelatoriosController {

    /** Em minúsculas porque é o valor do parâmetro (?formato=pdf); outro valor dá 400. */
    public enum Formato { pdf, xlsx }

    static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final int MAXIMO_DIAS = 366;

    private final DadosRelatorioEmpresa dados;
    private final DocumentoEmpresa documento;
    private final EmpresaAtual empresaAtual;
    private final UsuarioAtual usuarioAtual;
    private final RegistoAcessosService acessos;
    private final Clock relogio;
    private final PreferenciaEnvioSemanal preferencia;

    public RelatoriosController(DadosRelatorioEmpresa dados, DocumentoEmpresa documento, EmpresaAtual empresaAtual,
                                UsuarioAtual usuarioAtual, RegistoAcessosService acessos, Clock relogio,
                                PreferenciaEnvioSemanal preferencia) {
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
