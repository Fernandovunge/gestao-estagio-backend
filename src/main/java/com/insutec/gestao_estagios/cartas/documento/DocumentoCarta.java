package com.insutec.gestao_estagios.cartas.documento;

import com.insutec.gestao_estagios.cartas.modelo.DadosCarta;
import com.insutec.gestao_estagios.relatorios.documento.ConversorPdf;
import com.insutec.gestao_estagios.relatorios.documento.ModeloDocumento;
import com.insutec.gestao_estagios.relatorios.documento.Formatos;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.insutec.gestao_estagios.shared.armazenamento.TipoImagem;

/**
 * A carta de estágio (spec 2026-12-06, secção 6), segundo o modelo do INSUTEC: logótipo, caixa do destinatário, assunto,
 * texto, local e data, assinatura com o carimbo sobreposto e, no rodapé, o número, o código e o QR de verificação.
 */
@Component
public class DocumentoCarta {

    private static final String CSS = """
            @page { size: A4; margin: 18mm 20mm 16mm 22mm; }
            body { margin: 0; font-family: 'Public Sans', sans-serif; font-size: 10.5pt; color: #1a2433; }
            .topo { width: 100%; border-collapse: collapse; }
            .topo td { vertical-align: top; padding: 0; }
            .logo { height: 58px; }
            .nome { font-family: 'Source Serif 4', serif; font-weight: 600; font-size: 12pt; color: #10437e; width: 260px; }
            .destino { border: 1px solid #1a2433; padding: 10px 14px; text-align: center; text-transform: uppercase; line-height: 1.55;
                       font-size: 9.6pt; width: 220px; }
            .assunto { margin: 34px 0 22px; }
            .saudacao { margin: 0 0 10px; }
            p.texto { margin: 0 0 10px; text-align: justify; line-height: 1.55; }
            .fecho { margin: 22px 0 0; }
            .data { margin: 26px 0 0; text-align: right; }
            .assinatura { position: relative; width: 300px; margin: 6px 0 0 70px; height: 80px; }
            .assinatura img.ass { position: absolute; left: 40px; top: 0; height: 70px; }
            .assinatura img.carimbo { position: absolute; left: 175px; top: -10px; height: 92px; opacity: 0.9; }
            .linha { width: 300px; margin-left: 70px; border-top: 1px solid #1a2433; padding-top: 4px; text-align: center; line-height: 1.5; }
            .verificacao { position: fixed; bottom: 0; left: 0; right: 0; border-top: 1px solid #dbe2ec; padding-top: 8px;
                           font-size: 8pt; color: #55627a; }
            .verificacao table { border-collapse: collapse; }
            .verificacao td { vertical-align: middle; padding: 0 10px 0 0; }
            .verificacao img { width: 74px; height: 74px; }
            .verificacao b { color: #1a2433; }
            .verificacao .contactos { margin-top: 3px; }
            """;

    private final ConversorPdf conversor;

    public DocumentoCarta(ConversorPdf conversor) {
        this.conversor = conversor;
    }

    public byte[] pdf(DadosCarta d) {
        return conversor.converter(html(d));
    }

    public String html(DadosCarta d) {
        StringBuilder h = new StringBuilder("<!DOCTYPE html><html lang=\"pt\"><head><meta charset=\"UTF-8\"/><style>").append(CSS)
                .append("</style></head><body>");
        h.append("<table class=\"topo\"><tr><td>");
        if (d.logotipo() != null) {
            h.append(img(d.logotipo(), "logo"));
        } else {
            h.append("<div class=\"nome\">").append(e(d.instituicao())).append("</div>");
        }
        h.append("</td><td style=\"text-align: right\"><div class=\"destino\" style=\"margin-left: auto\">À Direção do<br/>")
                .append(e(d.destinatario())).append("<br/>da ").append(e(d.entidade())).append("</div></td></tr></table>");
        h.append("<p class=\"assunto\">Assunto: Solicitação de Estágio Académico</p><p class=\"saudacao\">Ilustríssimo Senhor(a),</p>");
        for (String p : d.paragrafos()) {
            h.append("<p class=\"texto\">").append(e(p)).append("</p>");
        }
        h.append("<p class=\"fecho\">Com os votos de mais elevada estima e consideração.</p>");
        h.append("<p class=\"data\">Luanda, aos ").append(d.data().getDayOfMonth()).append(" de ").append(Formatos.mesLongo(d.data()))
                .append(" de ").append(d.data().getYear()).append("</p>");
        h.append("<div class=\"assinatura\">");
        if (d.assinatura() != null) h.append(img(d.assinatura(), "ass"));
        if (d.carimbo() != null) h.append(img(d.carimbo(), "carimbo"));
        h.append("</div><div class=\"linha\">")
                .append(e((d.signatarioTitulo() == null ? "" : d.signatarioTitulo() + " ") + d.signatarioNome()))
                .append("<br/>").append(e(d.signatarioCargo())).append("</div>");
        h.append("<div class=\"verificacao\"><table><tr><td>").append(img(CodigoQr.png(d.url(), 220), "qr")).append("</td><td>")
                .append("Carta n.º <b>").append(e(d.numero())).append("</b> · Código de verificação <b>").append(e(d.codigo()))
                .append("</b><br/>Confirme a autenticidade desta carta lendo o QR ou em<br/>").append(e(d.url()))
                .append(ModeloDocumento.LUGAR_CONTACTOS).append("</td></tr></table></div>");
        return h.append("</body></html>").toString();
    }

    private static String img(byte[] imagem, String classe) {
        return "<img src=\"" + TipoImagem.dataUri(imagem) + "\" class=\"" + classe + "\"/>";
    }

    private static String e(String texto) {
        return HtmlUtils.htmlEscape(texto == null ? "" : texto, "UTF-8");
    }
}
