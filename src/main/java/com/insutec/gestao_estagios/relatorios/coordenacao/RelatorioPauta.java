package com.insutec.gestao_estagios.relatorios.coordenacao;

import com.insutec.gestao_estagios.relatorios.base.ConversorPdf;
import com.insutec.gestao_estagios.relatorios.base.Cores;
import com.insutec.gestao_estagios.relatorios.base.EscritorExcel;
import com.insutec.gestao_estagios.relatorios.base.Formatos;
import com.insutec.gestao_estagios.relatorios.base.ModeloDocumento;
import com.insutec.gestao_estagios.relatorios.base.Tabela;
import com.insutec.gestao_estagios.relatorios.base.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.base.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.coordenacao.DadosPauta.BlocoCurso;
import com.insutec.gestao_estagios.relatorios.coordenacao.DadosPauta.LinhaPauta;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Pauta Consolidada por Curso (spec 2026-12-04, secção 4.2, P): as avaliações dos estágios terminados, curso a curso. */
@Component
public class RelatorioPauta implements RelatorioCoordenacao {

    static final String AREA = "Coordenação de Estágios";
    private static final List<Coluna> COLUNAS = List.of(new Coluna("N.º", false), new Coluna("Estudante", false),
            new Coluna("Entidade", false), new Coluna("Ficha da empresa", true), new Coluna("Relatório", true),
            new Coluna("Horas validadas", true), new Coluna("Classificação final", true), new Coluna("Resultado", false));

    private final DadosPauta dados;
    private final ConversorPdf conversor;
    private final EscritorExcel excel;

    public RelatorioPauta(DadosPauta dados, ConversorPdf conversor, EscritorExcel excel) {
        this.dados = dados;
        this.conversor = conversor;
        this.excel = excel;
    }

    @Override
    public TipoRelatorioCoordenacao tipo() {
        return TipoRelatorioCoordenacao.PAUTA;
    }

    @Override
    public byte[] pdf(Ambito a) {
        return conversor.converter(html(a));
    }

    String html(Ambito a) {
        List<BlocoCurso> blocos = dados.recolher(a);
        ModeloDocumento m = new ModeloDocumento(Cores.COORDENACAO, AREA, a.referencia(tipo()), tipo().titulo(), a.identificacao(),
                a.rodape());
        m.paragrafo("1. Síntese", sintese(a, blocos.stream().flatMap(b -> b.linhas().stream()).toList()));
        int n = 2;
        for (BlocoCurso b : blocos) {
            m.tabela(n++ + ". " + b.curso(), tabela(b), totais(b.linhas()));
        }
        return m.html();
    }

    @Override
    public byte[] xlsx(Ambito a) {
        List<EscritorExcel.Folha> folhas = new ArrayList<>();
        for (BlocoCurso b : dados.recolher(a)) {
            folhas.add(new EscritorExcel.Folha(b.curso(), tipo().titulo() + " — " + b.curso(), a.identificacao(), tabela(b)));
        }
        if (folhas.isEmpty()) {
            folhas.add(new EscritorExcel.Folha("Pauta", tipo().titulo(), a.identificacao(), new Tabela(COLUNAS, List.of())));
        }
        return excel.escrever(folhas, Cores.COORDENACAO);
    }

    static String sintese(Ambito a, List<LinhaPauta> linhas) {
        if (linhas.isEmpty()) {
            return "No ano letivo " + a.anoDesignacao() + " ainda não há estágios terminados.";
        }
        List<LinhaPauta> avaliados = linhas.stream().filter(LinhaPauta::avaliado).toList();
        long aprovados = avaliados.stream().filter(l -> "Aprovado".equals(l.resultado())).count();
        String inicio = "No ano letivo " + a.anoDesignacao();
        if (avaliados.isEmpty()) {
            return inicio + " terminaram " + Formatos.extenso(linhas.size()) + (linhas.size() == 1 ? " estágio" : " estágios")
                    + ", ainda sem avaliação fechada.";
        }
        if (avaliados.size() == 1) {
            return inicio + " foi avaliado um estágio (" + (aprovados == 1 ? "aprovado" : "não aprovado") + "), com nota final de "
                    + Formatos.umaCasa(media(avaliados)) + " valores.";
        }
        return inicio + " foram avaliados " + Formatos.extenso(avaliados.size()) + " estágios, " + Formatos.extenso(aprovados)
                + " dos quais aprovados (taxa de aprovação de " + Math.round(100.0 * aprovados / avaliados.size())
                + " %), com média final de " + Formatos.umaCasa(media(avaliados)) + " valores.";
    }

    static String totais(List<LinhaPauta> linhas) {
        List<LinhaPauta> avaliados = linhas.stream().filter(LinhaPauta::avaliado).toList();
        long aprovados = avaliados.stream().filter(l -> "Aprovado".equals(l.resultado())).count();
        return "Avaliados " + avaliados.size() + " · Aprovados " + aprovados + " · Reprovados " + (avaliados.size() - aprovados)
                + " · Média " + Formatos.umaCasa(avaliados.isEmpty() ? null : media(avaliados));
    }

    private static BigDecimal media(List<LinhaPauta> avaliados) {
        BigDecimal soma = avaliados.stream().map(LinhaPauta::nota).reduce(BigDecimal.ZERO, BigDecimal::add);
        return soma.divide(BigDecimal.valueOf(avaliados.size()), 1, RoundingMode.HALF_UP);
    }

    private static Tabela tabela(BlocoCurso b) {
        List<List<Celula>> linhas = new ArrayList<>();
        for (LinhaPauta l : b.linhas()) {
            linhas.add(List.of(Celula.de(l.numero()), Celula.de(l.estudante()), Celula.de(l.entidade()),
                    Celula.de(Formatos.umaCasa(l.ficha())), Celula.de(Formatos.umaCasa(l.relatorio())),
                    Celula.de(Formatos.umaCasa(l.horas())), Celula.de(Formatos.umaCasa(l.nota())),
                    l.alerta() ? Celula.alerta(l.resultado()) : Celula.de(l.resultado())));
        }
        return new Tabela(COLUNAS, linhas);
    }
}
