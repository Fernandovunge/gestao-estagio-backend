package com.insutec.gestao_estagios.notificacao.service;

import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EnvioEmailTest {

    private static final Email EMAIL = new Email("aluno@x.ao", "Assunto", "texto", "<p>html</p>");

    private static JavaMailSender servidor() {
        JavaMailSender s = mock(JavaMailSender.class);
        when(s.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        return s;
    }

    @Test
    void desligadoNaoEnviaNemFalha() {
        EnvioEmail envio = new EnvioEmail((JavaMailSender) null, "", "", "");

        assertThat(envio.ligado()).isFalse();
        assertThat(envio.enviar(EMAIL)).isFalse();
    }

    @Test
    void hostVazioContaComoDesligado() {
        JavaMailSender s = servidor();
        EnvioEmail envio = new EnvioEmail(s, "", " ", "conta@gmail.com");

        assertThat(envio.ligado()).isFalse();
        assertThat(envio.enviar(EMAIL)).isFalse();
        verify(s, never()).send(any(MimeMessage.class));
    }

    @Test
    void falhaDoServidorDevolveFalse() {
        JavaMailSender s = servidor();
        doThrow(new MailSendException("recusado")).when(s).send(any(MimeMessage.class));

        assertThat(new EnvioEmail(s, "", "smtp.gmail.com", "conta@gmail.com").enviar(EMAIL)).isFalse();
    }

    @Test
    void enviaComRemetenteConfigurado() throws Exception {
        JavaMailSender s = servidor();

        boolean enviado = new EnvioEmail(s, "Estágios INSUTEC <estagios@gmail.com>", "smtp.gmail.com",
                "conta@gmail.com").enviar(EMAIL);

        ArgumentCaptor<MimeMessage> m = ArgumentCaptor.forClass(MimeMessage.class);
        verify(s).send(m.capture());
        assertThat(enviado).isTrue();
        assertThat(((InternetAddress) m.getValue().getFrom()[0]).getAddress()).isEqualTo("estagios@gmail.com");
        assertThat(m.getValue().getAllRecipients()[0].toString()).isEqualTo("aluno@x.ao");
        assertThat(m.getValue().getSubject()).isEqualTo("Assunto");
    }

    @Test
    void semRemetenteUsaAContaSmtp() throws Exception {
        JavaMailSender s = servidor();

        new EnvioEmail(s, "", "smtp.gmail.com", "conta@gmail.com").enviar(EMAIL);

        ArgumentCaptor<MimeMessage> m = ArgumentCaptor.forClass(MimeMessage.class);
        verify(s).send(m.capture());
        assertThat(((InternetAddress) m.getValue().getFrom()[0]).getAddress()).isEqualTo("conta@gmail.com");
    }

    @Test
    void juntaOAnexo() throws Exception {
        JavaMailSender s = servidor();
        Email comAnexo = new Email("rh@x.ao", "Relatório", "texto", "<p>html</p>",
                java.util.List.of(new Email.Anexo("a.pdf", "application/pdf", "%PDF-1.4".getBytes())));

        assertThat(new EnvioEmail(s, "", "smtp.x.ao", "conta@x.ao").enviar(comAnexo)).isTrue();

        ArgumentCaptor<MimeMessage> m = ArgumentCaptor.forClass(MimeMessage.class);
        verify(s).send(m.capture());
        jakarta.mail.Multipart partes = (jakarta.mail.Multipart) m.getValue().getContent();
        boolean temAnexo = false;
        for (int i = 0; i < partes.getCount(); i++) {
            temAnexo |= "a.pdf".equals(partes.getBodyPart(i).getFileName());
        }
        assertThat(temAnexo).isTrue();
    }
}
