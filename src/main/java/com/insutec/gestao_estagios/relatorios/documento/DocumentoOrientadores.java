package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.documento.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.documento.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.modelo.TipoRelatorioCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService.Carga;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService.CursoOrientadores;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService.Orientadores;
import com.insutec.gestao_estagios.relatorios.service.RelatorioOrientadoresService.PendenciaOrientador;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Relatório de Professores-Orientadores (spec 2026-12-04, secção 4.2, O): um mês, em PDF e Excel. */
@Component
public class DocumentoOrientadores implements DocumentoCoordenacao {

    private final RelatorioOrientadoresService dados;
    private final ConversorPdf conversor;
    private final EscritorExcel excel;

    public DocumentoOrientadores(RelatorioOrientadoresService dados, ConversorPdf conversor, EscritorExcel excel) {
        this.dados = dados;
        this.conversor = conversor;
        this.excel = excel;
    }

    @Override
    public TipoRelatorioCoordenacao tipo() {
        return TipoRelatorioCoordenacao.ORIENTADORES;
    }

    @Override
    public boolean mensal() {
        return true;
    }

    @Override
    public byte[] pdf(Ambito a) {
        return conversor.converter(html(a));
    }

    String html(Ambito a) {
        Orientadores o = dados.recolher(a);
        ModeloDocumento m = new ModeloDocumento(Cores.COORDENACAO, DocumentoPauta.AREA, a.referencia(tipo()), tipo().titulo(),
                a.identificacao(), a.rodape())
                .paragrafo("1. Síntese", sintese(o));
        if (o.carga().isEmpty()) {
            m.paragrafo("2. Carga e acompanhamento por orientador", "Não há orientadores no âmbito escolhido.");
        } else {
            m.tabela("2. Carga e acompanhamento por orientador", carga(o.carga()), "Em curso e em preparação: os estágios de agora; "
                    + "concluídos: os do ano letivo. Tempo médio de classificação: da entrega do relatório final ao fecho da avaliação, "
                    + "nas avaliações fechadas no período.");
        }
        if (o.pendencias().isEmpty()) {
            m.paragrafo("3. Pendências por orientador", "Não há pendências dos orientadores.");
        } else {
            m.tabela("3. Pendências por orientador", pendencias(o.pendencias(), true), null);
        }
        if (o.porCurso().isEmpty()) {
            m.paragrafo("4. Distribuição por curso", "Não há estágios em preparação ou em curso.");
        } else {
            m.tabela("4. Distribuição por curso", porCurso(o), "Estágios acompanhados: em preparação ou em curso, com orientador.");
        }
        return m.html();
    }

    @Override
    public byte[] xlsx(Ambito a) {
        Orientadores o = dados.recolher(a);
        return excel.escrever(List.of(
                new EscritorExcel.Folha("Por orientador", "Carga e acompanhamento por orientador", a.identificacao(), carga(o.carga())),
                new EscritorExcel.Folha("Pendências", "Pendências por orientador", a.identificacao(), pendencias(o.pendencias(), false)),
                new EscritorExcel.Folha("Por curso", "Distribuição por curso", a.identificacao(), porCurso(o))), Cores.COORDENACAO);
    }

    static String sintese(Orientadores o) {
        StringBuilder s = new StringBuilder(o.ativos() == 0 ? "Não há professores-orientadores ativos."
                : o.ativos() == 1 ? "Está ativo 1 professor-orientador." : "Estão ativos " + o.ativos() + " professores-orientadores.");
        if (o.acompanhados() > 0) {
            s.append(o.acompanhados() == 1 ? " Acompanha-se 1 estágio" : " Acompanham-se " + o.acompanhados() + " estágios");
            if (o.ativos() > 0) {
                s.append(" (média de ").append(Formatos.umaCasa(BigDecimal.valueOf(o.acompanhados())
                        .divide(BigDecimal.valueOf(o.ativos()), 1, RoundingMode.HALF_UP))).append(" por orientador ativo)");
            }
            s.append('.');
        }
        s.append(o.semOrientador() == 0 ? " Todos os estágios em preparação ou em curso têm orientador."
                : o.semOrientador() == 1 ? " 1 estágio aguarda a atribuição de orientador."
                : " " + o.semOrientador() + " estágios aguardam a atribuição de orientador.");
        if (o.porClassificar() == 0) {
            s.append(" Não há relatórios finais por classificar.");
        } else {
            s.append(o.porClassificar() == 1 ? " Encontra-se 1 relatório final por classificar" + (o.porClassificarAtrasados() == 1
                    ? ", há mais de sete dias" : "") : " Encontram-se " + o.porClassificar() + " relatórios finais por classificar"
                    + (o.porClassificarAtrasados() > 0 ? ", dos quais " + o.porClassificarAtrasados() + " há mais de sete dias" : "")).append('.');
        }
        if (o.tempoMedio() != null) {
            s.append(" O tempo médio de classificação no período foi de ").append(dias(o.tempoMedio())).append('.');
        }
        return s.toString();
    }

    private static String dias(BigDecimal d) {
        return Formatos.umaCasa(d) + (d.compareTo(BigDecimal.ONE) == 0 ? " dia" : " dias");
    }

    private static Tabela carga(List<Carga> lista) {
        return new Tabela(List.of(new Coluna("Orientador", false), new Coluna("Departamento", false), new Coluna("Em curso", true),
                new Coluna("Em preparação", true), new Coluna("Concluídos", true), new Coluna("Relatórios por classificar", true),
                new Coluna("Tempo médio de classificação", true)),
                lista.stream().map(c -> List.of(Celula.de(c.orientador()), Celula.de(c.departamento() == null ? "—" : c.departamento()),
                        n(c.emCurso()), n(c.emPreparacao()), n(c.concluidos()),
                        c.atrasado() ? Celula.alerta(String.valueOf(c.porClassificar())) : n(c.porClassificar()),
                        Celula.de(c.tempoMedio() == null ? "—" : dias(c.tempoMedio())))).toList());
    }

    private static Tabela pendencias(List<PendenciaOrientador> lista, boolean numerar) {
        List<List<Celula>> linhas = new ArrayList<>();
        for (int i = 0; i < lista.size(); i++) {
            PendenciaOrientador p = lista.get(i);
            String antiguidade = p.dias() == 0 ? "Hoje" : p.dias() == 1 ? "1 dia" : p.dias() + " dias";
            List<Celula> l = new ArrayList<>();
            if (numerar) l.add(Celula.de("3." + (i + 1)));
            l.addAll(List.of(Celula.de(p.orientador()), Celula.de(p.pendencia()), Celula.de(p.estudante()),
                    p.alerta() ? Celula.alerta(antiguidade) : Celula.de(antiguidade)));
            linhas.add(l);
        }
        List<Coluna> colunas = new ArrayList<>();
        if (numerar) colunas.add(new Coluna("N.º", false));
        colunas.addAll(List.of(new Coluna("Orientador", false), new Coluna("Pendência", false), new Coluna("Estudante", false),
                new Coluna("Antiguidade", false)));
        return new Tabela(colunas, linhas);
    }

    private static Tabela porCurso(Orientadores o) {
        List<List<Celula>> linhas = new ArrayList<>();
        for (CursoOrientadores c : o.porCurso()) {
            linhas.add(List.of(Celula.de(c.curso()), n(c.orientadores()), n(c.acompanhados()), umaCasa(c.porOrientador()),
                    c.semOrientador() > 0 ? Celula.alerta(String.valueOf(c.semOrientador())) : n(c.semOrientador())));
        }
        if (!o.porCurso().isEmpty()) {
            CursoOrientadores t = new CursoOrientadores("Total", o.totalOrientadores(), o.porCurso().stream().mapToInt(CursoOrientadores::acompanhados).sum(),
                    o.porCurso().stream().mapToInt(CursoOrientadores::semOrientador).sum());
            linhas.add(List.of(Celula.de(t.curso()), n(t.orientadores()), n(t.acompanhados()), umaCasa(t.porOrientador()), n(t.semOrientador())));
        }
        return new Tabela(List.of(new Coluna("Curso", false), new Coluna("Orientadores", true), new Coluna("Estágios acompanhados", true),
                new Coluna("Estágios por orientador", true), new Coluna("Sem orientador", true)), linhas);
    }

    private static Celula umaCasa(BigDecimal v) {
        return Celula.de(Formatos.umaCasa(v));
    }

    private static Celula n(int v) {
        return Celula.de(String.valueOf(v));
    }
}
