package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.documento.Cores;
import com.insutec.gestao_estagios.relatorios.documento.DocumentoEmpresa;
import com.insutec.gestao_estagios.relatorios.documento.FonteIdentidade;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa;

import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.Email;
import com.insutec.gestao_estagios.notificacao.service.EmailEspecial;
import com.insutec.gestao_estagios.notificacao.service.ModeloEmail;
import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.Pendencia;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.List;

/**
 * O email do relatório semanal da empresa (spec 2026-12-04, secção 5), montado pela fila no momento do envio
 * a partir da referência do aviso: carta formal com os assuntos pendentes numerados e o PDF resumido em anexo.
 */
@Component
public class EmailRelatorioSemanal implements EmailEspecial {

    private static final String PREFIXO = "relatorio-semanal:";
    private static final String COR = Cores.INSUTEC.papel();
    private static final String ASSINATURA = "Sistema de Gestão de Estágios do INSUTEC";

    private final RelatorioEmpresaService dados;
    private final DocumentoEmpresa documento;
    private final ModeloEmail modelo;
    private final FonteIdentidade identidade;

    public EmailRelatorioSemanal(RelatorioEmpresaService dados, DocumentoEmpresa documento, ModeloEmail modelo,
                                 FonteIdentidade identidade) {
        this.dados = dados;
        this.documento = documento;
        this.modelo = modelo;
        this.identidade = identidade;
    }

    /** "relatorio-semanal:<empresa>:<segunda-feira>", única por empresa e semana (índice da V30). */
    public static String referencia(long empresaId, LocalDate segunda) {
        return PREFIXO + empresaId + ":" + segunda;
    }

    /** O início das referências desta empresa, para um {@code like}. */
    public static String prefixo(long empresaId) {
        return PREFIXO + empresaId + ":%";
    }

    static long empresa(String referencia) {
        return Long.parseLong(partes(referencia)[1]);
    }

    static LocalDate segunda(String referencia) {
        return LocalDate.parse(partes(referencia)[2]);
    }

    private static String[] partes(String referencia) {
        if (referencia == null || !referencia.startsWith(PREFIXO)) {
            throw new IllegalArgumentException("Referência de relatório semanal inválida: " + referencia);
        }
        return referencia.split(":");
    }

    @Override
    public boolean trata(TipoNotificacao tipo) {
        return tipo == TipoNotificacao.RELATORIO_SEMANAL;
    }

    @Override
    public Email montar(Notificacao n) {
        LocalDate de = segunda(n.getReferencia());
        RelatorioEmpresa r = dados.recolher(empresa(n.getReferencia()), de, de.plusDays(6));
        String periodo = Formatos.periodo(r.de(), r.ate());
        String link = modelo.urlFrontend() + "/empresa";
        String assunto = "Relatório semanal de estágios — " + r.nomeEmpresa() + " — " + periodo;
        Email.Anexo anexo = new Email.Anexo(nomeAnexo(r), "application/pdf", documento.pdf(r, true));
        return new Email(n.getDestinatario().getEmail(), assunto, texto(r, periodo, link), html(r, periodo, link), List.of(anexo));
    }

    /** Relatorio_Semanal_<Empresa>_<ano>-S<semana>.pdf, com o ano e a semana ISO da segunda-feira. */
    static String nomeAnexo(RelatorioEmpresa r) {
        return "Relatorio_Semanal_" + DocumentoEmpresa.saneado(r.nomeEmpresa()) + "_" + r.de().get(IsoFields.WEEK_BASED_YEAR)
                + "-S" + String.format("%02d", r.de().get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)) + ".pdf";
    }

    private static String abertura(RelatorioEmpresa r, String periodo) {
        return "Remetemos em anexo o Relatório de Acompanhamento de Estágios da " + r.nomeEmpresa()
                + ", referente ao período de " + periodo + ".";
    }

    private static String item(Pendencia p) {
        return p.assunto() + " — " + p.referencia() + " (" + p.prazo() + ")";
    }

    private static String texto(RelatorioEmpresa r, String periodo, String link) {
        StringBuilder t = new StringBuilder("Exmo.(a) Senhor(a) Responsável,\n\n").append(abertura(r, periodo)).append("\n\n");
        if (r.pendencias().isEmpty()) {
            t.append("Não há assuntos pendentes de decisão.\n");
        } else {
            t.append("Encontram-se pendentes de decisão os seguintes assuntos:\n");
            for (int i = 0; i < r.pendencias().size(); i++) {
                t.append(i + 1).append(". ").append(item(r.pendencias().get(i))).append('\n');
            }
        }
        return t.append("\nAceder ao sistema: ").append(link)
                .append("\n\nCom os melhores cumprimentos,\n").append(ASSINATURA)
                .append("\n\nPode deixar de receber este relatório na página Relatórios do sistema.").toString();
    }

    private String html(RelatorioEmpresa r, String periodo, String link) {
        StringBuilder corpo = new StringBuilder();
        corpo.append(p("Exmo.(a) Senhor(a) Responsável,")).append(p(abertura(r, periodo)));
        if (r.pendencias().isEmpty()) {
            corpo.append(p("Não há assuntos pendentes de decisão."));
        } else {
            corpo.append(p("Encontram-se pendentes de decisão os seguintes assuntos:"))
                    .append("<ol style=\"margin:0 0 14px;padding-left:22px\">");
            for (Pendencia pd : r.pendencias()) {
                corpo.append("<li style=\"margin:0 0 6px\">").append(e(item(pd))).append("</li>");
            }
            corpo.append("</ol>");
        }
        return "<!doctype html><html><body style=\"margin:0;background:#f4f6fa;font-family:Arial,Helvetica,sans-serif;color:#1a2433\">"
                + "<div style=\"max-width:600px;margin:24px auto;background:#fff;border:1px solid #dbe2ec\">"
                + "<div style=\"padding:18px 28px;border-bottom:2px solid " + COR + "\">"
                + "<div style=\"font-family:Georgia,serif;font-size:16px;font-weight:bold;color:" + COR + "\">"
                + e(identidade.atual().nomeCompleto()) + "</div>"
                + "<div style=\"font-size:12px;color:#55627a;margin-top:2px\">Sistema de Gestão de Estágios</div></div>"
                + "<div style=\"padding:24px 28px;font-size:14px;line-height:1.55\">" + corpo
                + "<p style=\"margin:22px 0\"><a href=\"" + e(link) + "\" style=\"background:" + COR + ";color:#fff;"
                + "padding:10px 20px;text-decoration:none;font-weight:bold;display:inline-block\">Aceder ao sistema</a></p>"
                + p("Com os melhores cumprimentos,") + "<p style=\"margin:0\">" + e(ASSINATURA) + "</p></div>"
                + "<div style=\"padding:12px 28px;border-top:1px solid #dbe2ec;font-size:11px;color:#55627a\">"
                + "Pode deixar de receber este relatório na página Relatórios do sistema.</div>"
                + "</div></body></html>";
    }

    private static String p(String texto) {
        return "<p style=\"margin:0 0 14px\">" + e(texto) + "</p>";
    }

    private static String e(String texto) {
        return HtmlUtils.htmlEscape(texto == null ? "" : texto, "UTF-8");
    }
}
