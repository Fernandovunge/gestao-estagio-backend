package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.documento.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.documento.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.modelo.TipoRelatorioCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.CursoSituacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.EntidadeTop;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.Geral;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.Movimento;
import com.insutec.gestao_estagios.relatorios.service.RelatorioGeralService.Pendencia;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Relatório Geral de Acompanhamento (spec 2026-12-04, secção 4.2, G): um mês, só em PDF. */
@Component
public class DocumentoGeral implements DocumentoCoordenacao {

    private final RelatorioGeralService dados;
    private final ConversorPdf conversor;

    public DocumentoGeral(RelatorioGeralService dados, ConversorPdf conversor) {
        this.dados = dados;
        this.conversor = conversor;
    }

    @Override
    public TipoRelatorioCoordenacao tipo() {
        return TipoRelatorioCoordenacao.GERAL;
    }

    @Override
    public boolean mensal() {
        return true;
    }

    @Override
    public boolean soPdf() {
        return true;
    }

    @Override
    public byte[] pdf(Ambito a) {
        return conversor.converter(html(a));
    }

    @Override
    public byte[] xlsx(Ambito a) {
        throw new UnsupportedOperationException("O Relatório Geral só existe em PDF.");
    }

    String html(Ambito a) {
        Geral g = dados.recolher(a);
        ModeloDocumento m = new ModeloDocumento(Cores.COORDENACAO, DocumentoPauta.AREA, a.referencia(tipo()), tipo().titulo(),
                a.identificacao(), a.rodape())
                .paragrafo("1. Síntese do período", sintese(a, g));
        if (g.pendencias().isEmpty()) {
            m.paragrafo("2. Assuntos pendentes da coordenação", "Não há assuntos pendentes da coordenação.");
        } else {
            m.tabela("2. Assuntos pendentes da coordenação", pendencias(g.pendencias()), null);
        }
        if (g.porCurso().isEmpty()) {
            m.paragrafo("3. Situação por curso", "Não há estudantes inscritos no âmbito escolhido.");
        } else {
            m.tabela("3. Situação por curso", porCurso(g.porCurso()), "Sem estágio: estudantes em busca de estágio ou a aguardar "
                    + "a aprovação de um pedido de estágio externo.");
        }
        m.tabela("4. Movimento de estágios e candidaturas", movimento(g), null);
        if (g.entidades().isEmpty()) {
            m.paragrafo("5. Entidades acolhedoras com mais estágios", "Não há estágios em curso.");
        } else {
            m.tabela("5. Entidades acolhedoras com mais estágios", entidades(g.entidades()), "Assiduidade média dos estágios em curso "
                    + "com acompanhamento; registos do diário submetidos e ainda por validar pela entidade.");
        }
        return m.html();
    }

    static String sintese(Ambito a, Geral g) {
        StringBuilder s = new StringBuilder("No período de ").append(Formatos.periodo(a.periodoInicio(), a.periodoFim())).append(' ')
                .append(g.iniciados() == 0 ? "não se iniciou nenhum estágio" : g.iniciados() == 1 ? "iniciou-se 1 estágio"
                        : "iniciaram-se " + g.iniciados() + " estágios")
                .append(", ")
                .append(g.concluidos() == 0 ? "não se concluiu nenhum" : g.concluidos() == 1 ? "concluiu-se 1" : "concluíram-se " + g.concluidos())
                .append(" e ")
                .append(g.interrompidos() == 0 ? "não foi interrompido nenhum" : g.interrompidos() == 1 ? "foi interrompido 1"
                        : "foram interrompidos " + g.interrompidos())
                .append(". À data de emissão ");
        if (g.emCurso() == 0) {
            s.append("não há estágios em curso");
        } else {
            s.append(g.emCurso() == 1 ? "encontra-se 1 estágio em curso" : "encontram-se " + g.emCurso() + " estágios em curso")
                    .append(", em ").append(g.entidadesEmCurso() == 1 ? "1 entidade acolhedora" : g.entidadesEmCurso() + " entidades acolhedoras");
        }
        s.append("; ").append(g.semEstagio() == 0 ? "todos os estudantes inscritos têm estágio"
                : g.semEstagio() == 1 ? "1 estudante inscrito permanece sem estágio"
                : g.semEstagio() + " estudantes inscritos permanecem sem estágio");
        int casos = g.casosPendentes();
        s.append(casos == 0 ? " e não há assuntos pendentes de decisão da coordenação."
                : casos == 1 ? " e há 1 assunto pendente de decisão da coordenação, descrito no ponto 2."
                : " e há " + casos + " assuntos pendentes de decisão da coordenação, descritos no ponto 2.");
        return s.toString();
    }

    static String antiguidade(Pendencia p) {
        String dias = p.dias() == 0 ? "Hoje" : p.dias() == 1 ? "1 dia" : p.dias() + " dias";
        return p.casos() > 1 && p.dias() > 0 ? "Até " + dias : dias;
    }

    private static Tabela pendencias(List<Pendencia> lista) {
        List<List<Celula>> linhas = new ArrayList<>();
        for (int i = 0; i < lista.size(); i++) {
            Pendencia p = lista.get(i);
            linhas.add(List.of(Celula.de("2." + (i + 1)), Celula.de(p.assunto() + " (" + p.casos() + ")"), Celula.de(p.referencia()),
                    Celula.de(antiguidade(p)), p.alta() ? Celula.alerta("Alta") : Celula.de("Média")));
        }
        return new Tabela(List.of(new Coluna("N.º", false), new Coluna("Assunto", false), new Coluna("Referência", false),
                new Coluna("Antiguidade", false), new Coluna("Prioridade", false)), linhas);
    }

    private static Tabela porCurso(List<CursoSituacao> cursos) {
        List<List<Celula>> linhas = new ArrayList<>();
        cursos.forEach(c -> linhas.add(celulas(c)));
        linhas.add(celulas(new CursoSituacao("Total", cursos.stream().mapToInt(CursoSituacao::emPreparacao).sum(),
                cursos.stream().mapToInt(CursoSituacao::emCurso).sum(), cursos.stream().mapToInt(CursoSituacao::concluidos).sum(),
                cursos.stream().mapToInt(CursoSituacao::desistentes).sum(), cursos.stream().mapToInt(CursoSituacao::semEstagio).sum())));
        return new Tabela(List.of(new Coluna("Curso", false), new Coluna("Em preparação", true), new Coluna("Em curso", true),
                new Coluna("Concluídos", true), new Coluna("Desistentes", true), new Coluna("Sem estágio", true)), linhas);
    }

    private static List<Celula> celulas(CursoSituacao c) {
        return List.of(Celula.de(c.curso()), n(c.emPreparacao()), n(c.emCurso()), n(c.concluidos()), n(c.desistentes()), n(c.semEstagio()));
    }

    private static Tabela movimento(Geral g) {
        return new Tabela(List.of(new Coluna("Indicador", false), new Coluna(g.mes(), true),
                new Coluna(g.mesAnterior() == null ? "Mês anterior" : g.mesAnterior(), true), new Coluna("Acumulado do ano letivo", true)),
                g.movimento().stream().map((Movimento x) -> List.of(Celula.de(x.indicador()), n(x.mes()),
                        x.anterior() == null ? Celula.de("—") : n(x.anterior()), n(x.acumulado()))).toList());
    }

    private static Tabela entidades(List<EntidadeTop> lista) {
        return new Tabela(List.of(new Coluna("Entidade", false), new Coluna("Em curso", true), new Coluna("Vagas abertas", true),
                new Coluna("Assiduidade média", true), new Coluna("Diário por validar", true)),
                lista.stream().map(e -> List.of(Celula.de(e.entidade()), n(e.emCurso()), n(e.vagasAbertas()),
                        Celula.de(e.assiduidade() == null ? "—" : e.assiduidade() + " %"), n(e.registosPorValidar()))).toList());
    }

    private static Celula n(int v) {
        return Celula.de(String.valueOf(v));
    }
}
