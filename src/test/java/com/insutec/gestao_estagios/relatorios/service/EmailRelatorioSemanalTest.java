package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.documento.DocumentoEmpresa;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa;

import com.insutec.gestao_estagios.notificacao.entity.Notificacao;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.service.Email;
import com.insutec.gestao_estagios.notificacao.service.ModeloEmail;
import com.insutec.gestao_estagios.relatorios.documento.ConversorPdf;
import com.insutec.gestao_estagios.relatorios.documento.FonteIdentidade;
import com.insutec.gestao_estagios.relatorios.documento.EscritorExcel;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.LinhaMovimento;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.Pendencia;
import com.insutec.gestao_estagios.relatorios.modelo.RelatorioEmpresa.Sintese;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static com.insutec.gestao_estagios.apoio.Fabrica.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EmailRelatorioSemanalTest {

    private static final LocalDate SEGUNDA = LocalDate.parse("2026-11-23");
    private static final LocalDate DOMINGO = LocalDate.parse("2026-11-29");

    private final RelatorioEmpresaService dados = mock(RelatorioEmpresaService.class);
    private final EmailRelatorioSemanal email = new EmailRelatorioSemanal(dados,
            new DocumentoEmpresa(new ConversorPdf(), new EscritorExcel()), new ModeloEmail("http://localhost:4200/"),
            () -> new FonteIdentidade.DadosIdentidade(null, "Instituto de Teste — IT", ""));

    private static RelatorioEmpresa relatorio(String nome, List<Pendencia> pendencias) {
        return new RelatorioEmpresa(527L, nome, "5417100001", SEGUNDA, DOMINGO, Instant.parse("2026-11-30T06:00:00Z"),
                new Sintese(2, 0, 0, 0, pendencias.size(), 0), pendencias, List.of(),
                List.of(new LinhaMovimento("Candidaturas recebidas", "1", "4", "8")), List.of());
    }

    private static final List<Pendencia> DUAS = List.of(
            new Pendencia("Candidaturas sem resposta (3)", "Vaga Desenvolvimento Web", "Pendentes há 7 dias", true),
            new Pendencia("Ficha de avaliação por preencher", "Ana Manuel", "Prazo a 5 dez.", false));

    private Email montar(String nome, List<Pendencia> pendencias) {
        when(dados.recolher(527L, SEGUNDA, DOMINGO)).thenReturn(relatorio(nome, pendencias));
        Notificacao n = new Notificacao();
        n.setTipo(TipoNotificacao.RELATORIO_SEMANAL);
        n.setReferencia(EmailRelatorioSemanal.referencia(527L, SEGUNDA));
        n.setDestinatario(usuario(9, "rh@kiandatech.ao", "EMPRESA"));
        return email.montar(n);
    }

    @Test
    void trataSoORelatorioSemanal() {
        assertThat(email.trata(TipoNotificacao.RELATORIO_SEMANAL)).isTrue();
        assertThat(email.trata(TipoNotificacao.REGISTO_DEVOLVIDO)).isFalse();
    }

    @Test
    void assunto() {
        Email e = montar("Kianda Tech, Lda", DUAS);

        assertThat(e.para()).isEqualTo("rh@kiandatech.ao");
        assertThat(e.assunto()).isEqualTo("Relatório semanal de estágios — Kianda Tech, Lda — 23 a 29 nov. 2026");
    }

    @Test
    void corpoNumeraPendentes() {
        Email e = montar("Kianda Tech, Lda", DUAS);

        assertThat(e.texto()).startsWith("Exmo.(a) Senhor(a) Responsável,")
                .contains("referente ao período de 23 a 29 nov. 2026")
                .contains("1. Candidaturas sem resposta (3) — Vaga Desenvolvimento Web (Pendentes há 7 dias)")
                .contains("2. Ficha de avaliação por preencher — Ana Manuel (Prazo a 5 dez.)")
                .contains("http://localhost:4200/empresa")
                .contains("Sistema de Gestão de Estágios do INSUTEC");
        assertThat(e.html()).contains("Exmo.(a) Senhor(a) Responsável,").contains("Aceder ao sistema").contains("#10437e").doesNotContain("#0e5a78")
                .contains("<ol");
        assertThat(e.html()).contains("Instituto de Teste — IT").doesNotContain("Tecnologias e Gestão");
    }

    @Test
    void semPendentes() {
        Email e = montar("Kianda Tech, Lda", List.of());

        assertThat(e.texto()).contains("Não há assuntos pendentes de decisão.").doesNotContain("1. ");
    }

    @Test
    void anexoComNomeSaneado() {
        Email e = montar("Kianda Tech, Lda", DUAS);

        assertThat(e.anexos()).hasSize(1);
        Email.Anexo a = e.anexos().get(0);
        assertThat(a.nome()).isEqualTo("Relatorio_Semanal_Kianda_Tech_Lda_2026-S48.pdf");
        assertThat(a.tipo()).isEqualTo("application/pdf");
        assertThat(new String(a.conteudo(), 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");

        assertThat(montar("Água & Sol / Lda", DUAS).anexos().get(0).nome()).isEqualTo("Relatorio_Semanal_Agua_Sol_Lda_2026-S48.pdf");
    }

    @Test
    void escapaONomeNoHtml() {
        assertThat(montar("Água & <Sol>", List.of()).html()).contains("Água &amp; &lt;Sol&gt;").doesNotContain("<Sol>");
    }

    @Test
    void referenciaIdaEVolta() {
        String ref = EmailRelatorioSemanal.referencia(527L, SEGUNDA);

        assertThat(ref).isEqualTo("relatorio-semanal:527:2026-11-23");
        assertThat(EmailRelatorioSemanal.empresa(ref)).isEqualTo(527L);
        assertThat(EmailRelatorioSemanal.segunda(ref)).isEqualTo(SEGUNDA);
    }
}
