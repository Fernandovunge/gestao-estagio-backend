package com.insutec.gestao_estagios.relatorios.coordenacao;

import com.insutec.gestao_estagios.relatorios.base.ConversorPdf;
import com.insutec.gestao_estagios.relatorios.base.Cores;
import com.insutec.gestao_estagios.relatorios.base.EscritorExcel;
import com.insutec.gestao_estagios.relatorios.base.Formatos;
import com.insutec.gestao_estagios.relatorios.base.ModeloDocumento;
import com.insutec.gestao_estagios.relatorios.base.Tabela;
import com.insutec.gestao_estagios.relatorios.base.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.base.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.coordenacao.DadosHoras.LinhaHoras;
import org.springframework.stereotype.Component;

import java.util.List;

/** Assiduidade e Cumprimento de Horas (spec 2026-12-04, secção 4.2, H): por estudante, A4 deitado. */
@Component
public class RelatorioHoras implements RelatorioCoordenacao {

    private final DadosHoras dados;
    private final ConversorPdf conversor;
    private final EscritorExcel excel;

    public RelatorioHoras(DadosHoras dados, ConversorPdf conversor, EscritorExcel excel) {
        this.dados = dados;
        this.conversor = conversor;
        this.excel = excel;
    }

    @Override
    public TipoRelatorioCoordenacao tipo() {
        return TipoRelatorioCoordenacao.HORAS;
    }

    @Override
    public byte[] pdf(Ambito a) {
        return conversor.converter(html(a));
    }

    String html(Ambito a) {
        List<LinhaHoras> linhas = dados.recolher(a);
        return new ModeloDocumento(Cores.COORDENACAO, RelatorioPauta.AREA, a.referencia(tipo()), tipo().titulo(), a.identificacao(),
                a.rodape())
                .paisagem()
                .paragrafo("1. Síntese", sintese(a, linhas))
                .tabela("2. Por estudante", tabela(linhas), "Horas exigidas: 80 h do regulamento; no estágio interno, as do plano do curso, "
                        + "se forem mais. Horas cumpridas: as validadas na avaliação; antes disso, as validadas no diário (ou as declaradas, "
                        + "no estágio externo já terminado).")
                .html();
    }

    @Override
    public byte[] xlsx(Ambito a) {
        return excel.escrever(List.of(new EscritorExcel.Folha("Por estudante", tipo().titulo(), a.identificacao(),
                tabela(dados.recolher(a)))), Cores.COORDENACAO);
    }

    static String sintese(Ambito a, List<LinhaHoras> linhas) {
        if (linhas.isEmpty()) {
            return "No ano letivo " + a.anoDesignacao() + " ainda não há estágios a decorrer ou terminados.";
        }
        int n = linhas.size();
        long concluidos = linhas.stream().filter(l -> DadosHoras.CONCLUIDO.equals(l.estado())).count();
        long semHoras = linhas.stream().filter(LinhaHoras::alertaCumprimento).count();
        long interrompidos = linhas.stream().filter(l -> "Interrompido".equals(l.estado())).count();
        long assiduidade = linhas.stream().filter(LinhaHoras::alertaAssiduidade).count();
        StringBuilder s = new StringBuilder();
        if (n == 1) {
            s.append("Há um estágio");
            s.append(concluidos == 0 ? ", ainda por terminar." : semHoras > 0 ? ", já terminado sem as horas exigidas." : ", já terminado com as horas exigidas.");
        } else {
            s.append("Dos ").append(Formatos.extenso(n)).append(" estágios, ");
            if (concluidos == 0) {
                s.append("nenhum terminou ainda.");
            } else {
                s.append(concluidos == 1 ? "um já terminou" : Formatos.extenso(concluidos) + " já terminaram");
                if (semHoras == 0) {
                    s.append(concluidos == 1 ? ", com as horas exigidas." : ", todos com as horas exigidas.");
                } else {
                    s.append("; ").append(semHoras == 1 ? "um deles terminou" : Formatos.extenso(semHoras) + " deles terminaram")
                            .append(" sem as horas exigidas.");
                }
            }
        }
        if (interrompidos > 0) {
            s.append(interrompidos == 1 ? " Um foi interrompido." : " " + RelatorioTaxa.capital(Formatos.extenso(interrompidos)) + " foram interrompidos.");
        }
        if (assiduidade > 0) {
            s.append(assiduidade == 1 ? " Um estágio tem" : " " + RelatorioTaxa.capital(Formatos.extenso(assiduidade)) + " estágios têm")
                    .append(" a assiduidade abaixo de 85 %.");
        }
        return s.toString();
    }

    private static Tabela tabela(List<LinhaHoras> linhas) {
        return new Tabela(List.of(new Coluna("N.º", false), new Coluna("Estudante", false), new Coluna("Curso", false),
                new Coluna("Entidade", false), new Coluna("Estado", false), new Coluna("Horas exigidas", true),
                new Coluna("Horas cumpridas", true), new Coluna("Cumprimento", true), new Coluna("Assiduidade", true)),
                linhas.stream().map(l -> List.of(Celula.de(l.numero()), Celula.de(l.estudante()), Celula.de(l.curso()),
                        Celula.de(l.entidade()), Celula.de(l.estado()), Celula.de(Formatos.umaCasa(l.exigidas())),
                        Celula.de(Formatos.umaCasa(l.cumpridas())),
                        new Celula(l.cumprimento() + " %", l.alertaCumprimento()),
                        new Celula(l.assiduidade() == null ? "—" : Math.round(l.assiduidade()) + " %", l.alertaAssiduidade())))
                        .toList());
    }
}
