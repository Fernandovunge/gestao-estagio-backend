package com.insutec.gestao_estagios.notificacao.service;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * Envia emails por SMTP (Gmail com senha de aplicação). Sem spring.mail.host fica desligado:
 * nada sai e enviar devolve false, sem erro. Nunca escreve o corpo do email no log.
 */
@Component
public class EnvioEmail {

    private static final Logger log = LoggerFactory.getLogger(EnvioEmail.class);

    private final JavaMailSender servidor;
    private final String remetente;
    private final boolean ligado;

    @Autowired
    public EnvioEmail(ObjectProvider<JavaMailSender> servidor,
                      @Value("${app.email.remetente:}") String remetente,
                      @Value("${spring.mail.host:}") String host,
                      @Value("${spring.mail.username:}") String utilizador) {
        this(servidor.getIfAvailable(), remetente, host, utilizador);
    }

    EnvioEmail(JavaMailSender servidor, String remetente, String host, String utilizador) {
        this.servidor = servidor;
        this.remetente = remetente == null || remetente.isBlank() ? utilizador : remetente.trim();
        this.ligado = servidor != null && host != null && !host.isBlank();
    }

    public boolean ligado() {
        return ligado;
    }

    public boolean enviar(Email email) {
        if (!ligado) {
            return false;
        }
        try {
            MimeMessage mensagem = servidor.createMimeMessage();
            MimeMessageHelper m = new MimeMessageHelper(mensagem, true, "UTF-8");
            m.setFrom(remetente);
            m.setTo(email.para());
            m.setSubject(email.assunto());
            m.setText(email.texto(), email.html());
            for (Email.Anexo a : email.anexos()) {
                m.addAttachment(a.nome(), new ByteArrayResource(a.conteudo()), a.tipo());
            }
            servidor.send(mensagem);
            return true;
        } catch (Exception ex) {
            log.warn("Email para {} não enviado: {}", email.para(), ex.getMessage());
            return false;
        }
    }
}
