package com.insutec.gestao_estagios.relatorios.coordenacao;

import com.insutec.gestao_estagios.relatorios.base.ConversorPdf;
import com.insutec.gestao_estagios.relatorios.base.Cores;
import com.insutec.gestao_estagios.relatorios.base.EscritorExcel;
import com.insutec.gestao_estagios.relatorios.base.Formatos;
import com.insutec.gestao_estagios.relatorios.base.ModeloDocumento;
import com.insutec.gestao_estagios.relatorios.base.Tabela;
import com.insutec.gestao_estagios.relatorios.base.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.base.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.coordenacao.DadosMapa.LinhaMapa;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Mapa Geral de Estágios (spec 2026-12-04, secção 4.2, M): o estado de cada estudante no ano letivo, em A4 deitado. */
@Component
public class RelatorioMapa implements RelatorioCoordenacao {

    private final DadosMapa dados;
    private final ConversorPdf conversor;
    private final EscritorExcel excel;

    public RelatorioMapa(DadosMapa dados, ConversorPdf conversor, EscritorExcel excel) {
        this.dados = dados;
        this.conversor = conversor;
        this.excel = excel;
    }

    @Override
    public TipoRelatorioCoordenacao tipo() {
        return TipoRelatorioCoordenacao.MAPA;
    }

    @Override
    public byte[] pdf(Ambito a) {
        return conversor.converter(html(a));
    }

    String html(Ambito a) {
        List<LinhaMapa> linhas = dados.recolher(a);
        return new ModeloDocumento(Cores.COORDENACAO, RelatorioPauta.AREA, a.referencia(tipo()), tipo().titulo(), a.identificacao(),
                a.rodape())
                .paisagem()
                .paragrafo("1. Síntese", sintese(a, linhas))
                .tabela("2. Estudantes", estudantes(linhas), null)
                .tabela("3. Totais por estado", totais(linhas), null)
                .html();
    }

    @Override
    public byte[] xlsx(Ambito a) {
        List<LinhaMapa> linhas = dados.recolher(a);
        return excel.escrever(List.of(
                new EscritorExcel.Folha("Estudantes", tipo().titulo(), a.identificacao(), estudantes(linhas)),
                new EscritorExcel.Folha("Totais", "Totais por estado", a.identificacao(), totais(linhas))), Cores.COORDENACAO);
    }

    static String sintese(Ambito a, List<LinhaMapa> linhas) {
        if (linhas.isEmpty()) {
            return "No ano letivo " + a.anoDesignacao() + " não há estudantes a acompanhar.";
        }
        long emCurso = contar(linhas, "Em curso");
        long concluidos = contar(linhas, "Concluído");
        long semEstagio = contar(linhas, DadosMapa.EM_BUSCA) + contar(linhas, DadosMapa.A_AGUARDAR);
        List<String> partes = new ArrayList<>();
        if (emCurso > 0) partes.add(Formatos.extenso(emCurso) + " com estágio em curso");
        if (concluidos > 0) partes.add(Formatos.extenso(concluidos) + " com estágio concluído");
        if (semEstagio > 0) partes.add(Formatos.extenso(semEstagio) + " ainda sem estágio");
        String inicio = "O mapa abrange " + Formatos.extenso(linhas.size()) + (linhas.size() == 1 ? " estudante" : " estudantes")
                + " do ano letivo " + a.anoDesignacao();
        if (partes.isEmpty()) {
            return inicio + ".";
        }
        String lista = partes.size() == 1 ? partes.get(0)
                : String.join(", ", partes.subList(0, partes.size() - 1)) + " e " + partes.get(partes.size() - 1);
        return inicio + ": " + lista + ".";
    }

    private static long contar(List<LinhaMapa> linhas, String estado) {
        return linhas.stream().filter(l -> l.estado().equals(estado)).count();
    }

    private static Tabela estudantes(List<LinhaMapa> linhas) {
        List<List<Celula>> t = new ArrayList<>();
        for (LinhaMapa l : linhas) {
            t.add(List.of(Celula.de(l.numero()), Celula.de(l.estudante()), Celula.de(l.curso()),
                    "Reprovado".equals(l.estado()) ? Celula.alerta(l.estado()) : Celula.de(l.estado()),
                    Celula.de(ouTraco(l.entidade())), Celula.de(ouTraco(l.orientador())), Celula.de(data(l.inicio())),
                    Celula.de(data(l.fim()))));
        }
        return new Tabela(List.of(new Coluna("N.º", false), new Coluna("Estudante", false), new Coluna("Curso", false),
                new Coluna("Estado", false), new Coluna("Entidade", false), new Coluna("Orientador", false),
                new Coluna("Início", false), new Coluna("Fim", false)), t);
    }

    private static Tabela totais(List<LinhaMapa> linhas) {
        List<List<Celula>> t = new ArrayList<>();
        for (String estado : DadosMapa.ESTADOS) {
            t.add(List.of(Celula.de(estado), Celula.de(String.valueOf(contar(linhas, estado)))));
        }
        return new Tabela(List.of(new Coluna("Estado", false), new Coluna("Estudantes", true)), t);
    }

    private static String ouTraco(String s) {
        return s == null ? "—" : s;
    }

    private static String data(LocalDate d) {
        return d == null ? "—" : Formatos.data(d);
    }
}
