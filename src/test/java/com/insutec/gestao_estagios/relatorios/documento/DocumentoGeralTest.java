package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.service.DadosCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.CursoSituacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.EntidadeTop;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.Geral;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.Movimento;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.Pendencia;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentoGeralTest {

    private static final Ambito NOVEMBRO = DadosCoordenacao.ambito(1, 7, "2026-10-01", "2027-07-31", null, null, null)
            .comMes(YearMonth.of(2026, 11));

    private static final Geral GERAL = new Geral(58, 14, 19, 7, 2, 41,
            List.of(new Pendencia("Documentos de estudantes por validar", 5, "4 estudantes", 6, true),
                    new Pendencia("Pedidos de interrupção por decidir", 1, "Carla Nzinga — Kianda Tech", 2, false)),
            List.of(new CursoSituacao("Engenharia Informática", 6, 24, 4, 1, 12)),
            "Novembro", "Outubro",
            List.of(new Movimento("Candidaturas submetidas", 214, 176, 512), new Movimento("Estágios iniciados", 19, 11, 36)),
            List.of(new EntidadeTop("Unitel, S.A.", 9, 2, 96, 0), new EntidadeTop("Kianda Tech, Lda.", 6, 3, null, 4)));

    private static DocumentoGeral relatorio(Geral g) {
        RelatorioGeralService dados = mock(RelatorioGeralService.class);
        when(dados.recolher(any())).thenReturn(g);
        return new DocumentoGeral(dados, new ConversorPdf());
    }

    @Test
    void html() {
        String html = relatorio(GERAL).html(NOVEMBRO);
        assertThat(html).contains("RC-G-2026-11").contains("Relatório Geral de Acompanhamento").contains("1 a 30 nov. 2026")
                .contains("1. Síntese do período").contains("2. Assuntos pendentes da coordenação").contains("3. Situação por curso")
                .contains("4. Movimento de estágios e candidaturas").contains("5. Entidades acolhedoras com mais estágios")
                .contains("No período de 1 a 30 nov. 2026 iniciaram-se 19 estágios, concluíram-se 7 e foram interrompidos 2. "
                        + "À data de emissão encontram-se 58 estágios em curso, em 14 entidades acolhedoras; 41 estudantes inscritos "
                        + "permanecem sem estágio e há 6 assuntos pendentes de decisão da coordenação, descritos no ponto 2.")
                .contains("<td>2.1</td><td>Documentos de estudantes por validar (5)</td><td>4 estudantes</td><td>Até 6 dias</td><td class=\"alerta\">Alta</td>")
                .contains("<td>2.2</td><td>Pedidos de interrupção por decidir (1)</td><td>Carla Nzinga — Kianda Tech</td><td>2 dias</td><td>Média</td>")
                .contains("<th class=\"n\">Novembro</th><th class=\"n\">Outubro</th><th class=\"n\">Acumulado do ano letivo</th>")
                .contains("<td>Total</td>")
                .contains("<td class=\"n\">96 %</td>").contains("<td class=\"n\">—</td>");
    }

    @Test
    void semPendenciasNemEntidadesNemAnterior() {
        Geral vazio = new Geral(0, 0, 1, 0, 0, 3, List.of(), List.of(new CursoSituacao("Gestão", 0, 0, 0, 0, 3)), "Outubro", null,
                List.of(new Movimento("Estágios iniciados", 1, null, 1)), List.of());
        String html = relatorio(vazio).html(NOVEMBRO);
        assertThat(html).contains("Não há assuntos pendentes da coordenação.").contains("Não há estágios em curso.")
                .contains("<th class=\"n\">Mês anterior</th>").contains("<td class=\"n\">—</td>")
                .contains("No período de 1 a 30 nov. 2026 iniciou-se 1 estágio, não se concluiu nenhum e não foi interrompido nenhum. "
                        + "À data de emissão não há estágios em curso; 3 estudantes inscritos permanecem sem estágio e não há assuntos "
                        + "pendentes de decisão da coordenação.");
    }

    @Test
    void pdf() {
        assertThat(new String(relatorio(GERAL).pdf(NOVEMBRO), 0, 5)).isEqualTo("%PDF-");
    }

    @Test
    void soPdfEMensal() {
        assertThat(relatorio(GERAL).soPdf()).isTrue();
        assertThat(relatorio(GERAL).mensal()).isTrue();
    }
}
