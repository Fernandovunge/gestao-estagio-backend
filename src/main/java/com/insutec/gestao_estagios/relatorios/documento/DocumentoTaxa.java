package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.modelo.TipoRelatorioCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioTaxaService;

import com.insutec.gestao_estagios.relatorios.documento.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.documento.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.service.RelatorioTaxaService.Evolucao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioTaxaService.LinhaCurso;
import com.insutec.gestao_estagios.relatorios.service.RelatorioTaxaService.Taxa;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Taxa de Aprovação e Aproveitamento (spec 2026-12-04, secção 4.2, T): por curso e a evolução em até três anos anteriores. */
@Component
public class DocumentoTaxa implements DocumentoCoordenacao {

    private final RelatorioTaxaService dados;
    private final ConversorPdf conversor;
    private final EscritorExcel excel;

    public DocumentoTaxa(RelatorioTaxaService dados, ConversorPdf conversor, EscritorExcel excel) {
        this.dados = dados;
        this.conversor = conversor;
        this.excel = excel;
    }

    @Override
    public TipoRelatorioCoordenacao tipo() {
        return TipoRelatorioCoordenacao.TAXA;
    }

    @Override
    public byte[] pdf(Ambito a) {
        return conversor.converter(html(a));
    }

    String html(Ambito a) {
        Taxa t = dados.recolher(a);
        return new ModeloDocumento(Cores.COORDENACAO, DocumentoPauta.AREA, a.referencia(tipo()), tipo().titulo(), a.identificacao(),
                a.rodape())
                .paragrafo("1. Síntese", sintese(a, t))
                .tabela("2. Por curso", porCurso(t), null)
                .tabela("3. Evolução da taxa de aprovação", evolucao(t, l -> l.taxa() == null ? "—" : l.taxa() + " %"), null)
                .tabela("4. Evolução da média final", evolucao(t, l -> Formatos.umaCasa(l.media())), null)
                .html();
    }

    @Override
    public byte[] xlsx(Ambito a) {
        Taxa t = dados.recolher(a);
        return excel.escrever(List.of(
                new EscritorExcel.Folha("Por curso", tipo().titulo(), a.identificacao(), porCurso(t)),
                new EscritorExcel.Folha("Evolução da taxa", "Evolução da taxa de aprovação", a.identificacao(),
                        evolucao(t, l -> l.taxa() == null ? "—" : l.taxa() + " %")),
                new EscritorExcel.Folha("Evolução da média", "Evolução da média final", a.identificacao(),
                        evolucao(t, l -> Formatos.umaCasa(l.media())))), Cores.COORDENACAO);
    }

    static String sintese(Ambito a, Taxa t) {
        LinhaCurso total = t.total();
        if (total.avaliados() == 0) {
            return "No ano letivo " + a.anoDesignacao() + " ainda não há estágios avaliados.";
        }
        StringBuilder s = new StringBuilder("No ano letivo ").append(a.anoDesignacao());
        if (total.avaliados() == 1) {
            s.append(" foi avaliado um estágio (").append(total.aprovados() == 1 ? "aprovado" : "não aprovado")
                    .append("), com nota final de ").append(Formatos.umaCasa(total.media())).append(" valores.");
        } else {
            s.append(" foram avaliados ").append(Formatos.extenso(total.avaliados())).append(" estágios, ")
                    .append(Formatos.extenso(total.aprovados())).append(" dos quais aprovados (taxa de aprovação de ")
                    .append(total.taxa()).append(" %), com média final de ").append(Formatos.umaCasa(total.media())).append(" valores.");
        }
        if (total.desistentes() > 0) {
            s.append(total.desistentes() == 1 ? " Um estágio foi interrompido." : " " + capital(Formatos.extenso(total.desistentes()))
                    + " estágios foram interrompidos.");
        }
        if (t.anos().size() >= 2) {
            int anterior = t.anos().size() - 2;
            int av = 0, ap = 0;
            for (Evolucao e : t.evolucao()) {
                av += e.porAno().get(anterior).avaliados();
                ap += e.porAno().get(anterior).aprovados();
            }
            if (av > 0) {
                s.append(" No ano letivo anterior (").append(t.anos().get(anterior)).append("), a taxa de aprovação foi de ")
                        .append(Math.round(100.0 * ap / av)).append(" %.");
            }
        }
        return s.toString();
    }

    static String capital(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static Tabela porCurso(Taxa t) {
        List<List<Celula>> linhas = new ArrayList<>();
        for (LinhaCurso l : t.porCurso()) {
            linhas.add(celulas(l));
        }
        if (!t.porCurso().isEmpty()) {
            linhas.add(celulas(t.total()));
        }
        return new Tabela(List.of(new Coluna("Curso", false), new Coluna("Avaliados", true), new Coluna("Aprovados", true),
                new Coluna("Reprovados", true), new Coluna("Desistentes", true), new Coluna("Taxa de aprovação", true),
                new Coluna("Média final", true)), linhas);
    }

    private static List<Celula> celulas(LinhaCurso l) {
        return List.of(Celula.de(l.curso()), Celula.de(String.valueOf(l.avaliados())), Celula.de(String.valueOf(l.aprovados())),
                Celula.de(String.valueOf(l.reprovados())), Celula.de(String.valueOf(l.desistentes())),
                Celula.de(l.taxa() == null ? "—" : l.taxa() + " %"), Celula.de(Formatos.umaCasa(l.media())));
    }

    private static Tabela evolucao(Taxa t, Function<LinhaCurso, String> valor) {
        List<Coluna> colunas = new ArrayList<>(List.of(new Coluna("Curso", false)));
        t.anos().forEach(ano -> colunas.add(new Coluna(ano, true)));
        List<List<Celula>> linhas = new ArrayList<>();
        for (Evolucao e : t.evolucao()) {
            List<Celula> l = new ArrayList<>(List.of(Celula.de(e.curso())));
            e.porAno().forEach(x -> l.add(Celula.de(valor.apply(x))));
            linhas.add(l);
        }
        return new Tabela(colunas, linhas);
    }
}
