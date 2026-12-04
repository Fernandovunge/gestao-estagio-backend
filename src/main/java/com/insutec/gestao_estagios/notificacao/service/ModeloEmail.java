package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Texto dos emails: curto, com um botão para a aplicação. */
@Component
public class ModeloEmail {

    private static final String SISTEMA = "Gestão de Estágios — INSUTEC";
    private static final DateTimeFormatter DATA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("Africa/Luanda"));

    private final String urlFrontend;

    public ModeloEmail(@Value("${app.frontend.url}") String urlFrontend) {
        this.urlFrontend = urlFrontend.endsWith("/") ? urlFrontend.substring(0, urlFrontend.length() - 1)
                : urlFrontend;
    }

    public Email aviso(Notificacao n) {
        String link = urlFrontend + (n.getLink() == null ? "/inicio" : n.getLink());
        String texto = n.getMensagem() + "\n\nAbrir na aplicação: " + link + "\n\n" + SISTEMA;
        return new Email(n.getDestinatario().getEmail(), n.getTitulo(), texto,
                html(n.getTitulo(), "<p>" + e(n.getMensagem()) + "</p>", "Abrir na aplicação", link));
    }

    public Email senhaTemporaria(String para, String nome, String senha) {
        String login = urlFrontend + "/login";
        String texto = "Olá " + nome + ",\n\nA sua conta no sistema de gestão de estágios do INSUTEC está pronta.\n"
                + "Email: " + para + "\nSenha temporária: " + senha + "\n\n"
                + "No primeiro acesso vai ter de escolher uma senha nova.\nEntrar: " + login + "\n\n" + SISTEMA;
        String corpo = "<p>Olá " + e(nome) + ",</p>"
                + "<p>A sua conta no sistema de gestão de estágios do INSUTEC está pronta.</p>"
                + "<p>Email: <strong>" + e(para) + "</strong><br>Senha temporária: <strong>" + e(senha)
                + "</strong></p><p>No primeiro acesso vai ter de escolher uma senha nova.</p>";
        return new Email(para, "A sua conta na Gestão de Estágios", texto,
                html("A sua conta está pronta", corpo, "Entrar", login));
    }

    public Email senhaReposta(String para, String nome, String senha) {
        String login = urlFrontend + "/login";
        String texto = "Olá " + nome + ",\n\nA sua senha na Gestão de Estágios do INSUTEC foi reposta.\n"
                + "Nova senha temporária: " + senha + "\n\n"
                + "A senha anterior deixou de funcionar. No próximo acesso vai ter de escolher uma senha nova.\n"
                + "Entrar: " + login + "\n\n" + SISTEMA;
        String corpo = "<p>Olá " + e(nome) + ",</p>"
                + "<p>A sua senha na Gestão de Estágios do INSUTEC foi reposta.</p>"
                + "<p>Nova senha temporária: <strong>" + e(senha) + "</strong></p>"
                + "<p>A senha anterior deixou de funcionar. No próximo acesso vai ter de escolher uma senha nova.</p>";
        return new Email(para, "Nova senha temporária", texto, html("A sua senha foi reposta", corpo, "Entrar", login));
    }

    /** Base do frontend, para links criados fora deste modelo. */
    public String urlFrontend() {
        return urlFrontend;
    }

    public Email linkRedefinicao(String para, String nome, String link, Instant expiraEm) {
        String validade = DATA_HORA.format(expiraEm);
        String texto = "Olá " + nome + ",\n\nFoi pedida uma nova senha para a sua conta de administração na Gestão de Estágios do INSUTEC.\n"
                + "Defina-a neste link (uso único, válido até " + validade + "):\n" + link + "\n\n"
                + "Até lá, a senha atual continua a funcionar. Se não esperava este email, avise outro administrador.\n\n" + SISTEMA;
        String corpo = "<p>Olá " + e(nome) + ",</p>"
                + "<p>Foi pedida uma nova senha para a sua conta de administração na Gestão de Estágios do INSUTEC.</p>"
                + "<p>O link é de uso único e vale até " + validade + ". Até lá, a senha atual continua a funcionar.</p>"
                + "<p>Se não esperava este email, avise outro administrador.</p>";
        return new Email(para, "Definir uma nova senha", texto, html("Definir uma nova senha", corpo, "Definir a senha", link));
    }

    /** Link de confirmação, enviado ao email novo (spec 2026-11-21). */
    public Email linkConfirmacaoEmail(String para, String nome, String link, Instant expiraEm) {
        String validade = DATA_HORA.format(expiraEm);
        String texto = "Olá " + nome + ",\n\nFoi pedido que este passe a ser o email da sua conta na Gestão de Estágios do INSUTEC.\n"
                + "Confirme neste link (uso único, válido até " + validade + "):\n" + link + "\n\n"
                + "Até confirmar, a conta continua a entrar com o email antigo. Se não reconhece este pedido, ignore este email.\n\n" + SISTEMA;
        String corpo = "<p>Olá " + e(nome) + ",</p>"
                + "<p>Foi pedido que este passe a ser o email da sua conta na Gestão de Estágios do INSUTEC.</p>"
                + "<p>O link é de uso único e vale até " + validade + ". Até confirmar, a conta continua a entrar com o email antigo.</p>"
                + "<p>Se não reconhece este pedido, ignore este email.</p>";
        return new Email(para, "Confirmar o novo email", texto, html("Confirmar o novo email", corpo, "Confirmar o email", link));
    }

    /** Aviso ao email antigo de que foi pedida a mudança. */
    public Email avisoAlteracaoEmail(String para, String nome, String emailNovoMascarado, String quem) {
        String texto = "Olá " + nome + ",\n\nFoi pedida a alteração do email da sua conta para " + emailNovoMascarado
                + " por " + quem + ".\nSe não reconhece este pedido, contacte " + quem + " ou a coordenação.\n\n" + SISTEMA;
        String corpo = "<p>Olá " + e(nome) + ",</p>"
                + "<p>Foi pedida a alteração do email da sua conta para <strong>" + e(emailNovoMascarado) + "</strong> por "
                + e(quem) + ".</p><p>Se não reconhece este pedido, contacte " + e(quem) + " ou a coordenação.</p>";
        return new Email(para, "Pedido de alteração do email", texto, html("Pedido de alteração do email", corpo, "Entrar", urlFrontend + "/login"));
    }

    /** Registo aprovado: a empresa entra com o email de contacto e a senha que escolheu no registo (2026-12-04). */
    public Email empresaAprovada(String para, String nomeEmpresa) {
        String texto = "O registo da " + nomeEmpresa + " na Gestão de Estágios do INSUTEC foi aprovado.\n"
                + "Já pode entrar com o email de contacto da empresa e a senha que escolheu no registo:\n"
                + urlFrontend + "/login\n\n" + SISTEMA;
        String corpo = "<p>O registo da <strong>" + e(nomeEmpresa)
                + "</strong> na Gestão de Estágios do INSUTEC foi aprovado.</p>"
                + "<p>Já pode entrar com o email de contacto da empresa e a senha que escolheu no registo.</p>";
        return new Email(para, "Registo da " + nomeEmpresa + " aprovado", texto,
                html("Registo aprovado", corpo, "Entrar", urlFrontend + "/login"));
    }

    public Email conviteEmpresa(String para, String nomeEmpresa, String link, Instant expiraEm) {
        String validade = DATA_HORA.format(expiraEm);
        String texto = "O registo da " + nomeEmpresa + " na Gestão de Estágios do INSUTEC foi aprovado.\n"
                + "Defina a senha da conta neste link (válido até " + validade + "):\n" + link + "\n\n" + SISTEMA;
        String corpo = "<p>O registo da <strong>" + e(nomeEmpresa)
                + "</strong> na Gestão de Estágios do INSUTEC foi aprovado.</p>"
                + "<p>Defina a senha da conta (link válido até " + validade + ").</p>";
        return new Email(para, "Ative a conta da " + nomeEmpresa, texto,
                html("Registo aprovado", corpo, "Definir a senha", link));
    }

    private static String html(String titulo, String corpo, String botao, String link) {
        return "<!doctype html><html><body style=\"margin:0;background:#f4f5f7;font-family:Arial,sans-serif\">"
                + "<div style=\"max-width:560px;margin:24px auto;background:#fff;border-radius:8px;padding:24px\">"
                + "<p style=\"color:#6b7280;font-size:13px;margin:0 0 16px\">" + SISTEMA + "</p>"
                + "<h2 style=\"color:#111827;font-size:20px;margin:0 0 12px\">" + e(titulo) + "</h2>"
                + "<div style=\"color:#374151;font-size:15px;line-height:1.5\">" + corpo + "</div>"
                + "<p style=\"margin:24px 0 0\"><a href=\"" + e(link) + "\" style=\"background:#1d4ed8;color:#fff;"
                + "padding:10px 18px;border-radius:6px;text-decoration:none\">" + e(botao) + "</a></p>"
                + "</div></body></html>";
    }

    private static String e(String texto) {
        return HtmlUtils.htmlEscape(texto == null ? "" : texto, "UTF-8");
    }
}
