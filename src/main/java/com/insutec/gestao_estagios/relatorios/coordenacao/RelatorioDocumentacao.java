package com.insutec.gestao_estagios.relatorios.coordenacao;

import com.insutec.gestao_estagios.relatorios.base.ConversorPdf;
import com.insutec.gestao_estagios.relatorios.base.Cores;
import com.insutec.gestao_estagios.relatorios.base.EscritorExcel;
import com.insutec.gestao_estagios.relatorios.base.Formatos;
import com.insutec.gestao_estagios.relatorios.base.ModeloDocumento;
import com.insutec.gestao_estagios.relatorios.base.Tabela;
import com.insutec.gestao_estagios.relatorios.base.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.base.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.coordenacao.DadosDocumentacao.Documentacao;
import com.insutec.gestao_estagios.relatorios.coordenacao.DadosDocumentacao.LinhaDocumentacao;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

import static com.insutec.gestao_estagios.relatorios.coordenacao.DadosDocumentacao.EM_FALTA;
import static com.insutec.gestao_estagios.relatorios.coordenacao.DadosDocumentacao.POR_VALIDAR;
import static com.insutec.gestao_estagios.relatorios.coordenacao.DadosDocumentacao.REJEITADO;
import static com.insutec.gestao_estagios.relatorios.coordenacao.DadosDocumentacao.VALIDADO;

/** Controlo de Documentação (spec 2026-12-04, secção 4.2, D): por estudante e por tipo de documento, A4 deitado. */
@Component
public class RelatorioDocumentacao implements RelatorioCoordenacao {

    private final DadosDocumentacao dados;
    private final ConversorPdf conversor;
    private final EscritorExcel excel;

    public RelatorioDocumentacao(DadosDocumentacao dados, ConversorPdf conversor, EscritorExcel excel) {
        this.dados = dados;
        this.conversor = conversor;
        this.excel = excel;
    }

    @Override
    public TipoRelatorioCoordenacao tipo() {
        return TipoRelatorioCoordenacao.DOCUMENTACAO;
    }

    @Override
    public byte[] pdf(Ambito a) {
        return conversor.converter(html(a));
    }

    String html(Ambito a) {
        Documentacao d = dados.recolher(a);
        return new ModeloDocumento(Cores.COORDENACAO, RelatorioPauta.AREA, a.referencia(tipo()), tipo().titulo(), a.identificacao(),
                a.rodape())
                .paisagem()
                .paragrafo("1. Síntese", sintese(a, d))
                .tabela("2. Por estudante", porEstudante(d), "Documentos: os tipos ativos que a coordenação configurou; "
                        + "\"—\" num documento não obrigatório que não foi enviado. O relatório final só conta no estágio concluído.")
                .tabela("3. Por tipo de documento", porTipo(d), null)
                .html();
    }

    @Override
    public byte[] xlsx(Ambito a) {
        Documentacao d = dados.recolher(a);
        return excel.escrever(List.of(
                new EscritorExcel.Folha("Estudantes", tipo().titulo(), a.identificacao(), porEstudante(d)),
                new EscritorExcel.Folha("Por documento", "Por tipo de documento", a.identificacao(), porTipo(d))), Cores.COORDENACAO);
    }

    private static boolean problema(String estado) {
        return REJEITADO.equals(estado) || EM_FALTA.equals(estado);
    }

    static String sintese(Ambito a, Documentacao d) {
        if (d.linhas().isEmpty()) {
            return "No ano letivo " + a.anoDesignacao() + " não há estudantes a acompanhar.";
        }
        int n = d.linhas().size();
        long comProblema = d.linhas().stream()
                .filter(l -> l.documentos().stream().anyMatch(RelatorioDocumentacao::problema) || EM_FALTA.equals(l.relatorio())).count();
        long emDia = d.linhas().stream().filter(l -> l.documentos().stream().allMatch(x -> !problema(x) && !POR_VALIDAR.equals(x))
                && !EM_FALTA.equals(l.relatorio())).count();
        long porValidar = d.linhas().stream().flatMap(l -> l.documentos().stream()).filter(POR_VALIDAR::equals).count();
        StringBuilder s = new StringBuilder();
        if (n == 1) {
            s.append(emDia == 1 ? "Há um estudante, com a documentação em dia."
                    : comProblema == 1 ? "Há um estudante, com documentos rejeitados ou em falta." : "Há um estudante, com documentos por validar.");
        } else {
            s.append("Dos ").append(Formatos.extenso(n)).append(" estudantes, ").append(quantos(emDia)).append(emDia <= 1 ? " tem" : " têm")
                    .append(" a documentação em dia e ").append(quantos(comProblema)).append(comProblema <= 1 ? " tem" : " têm")
                    .append(" documentos rejeitados ou em falta.");
        }
        if (porValidar > 0) {
            s.append(porValidar == 1 ? " Há um documento por validar." : " Há " + Formatos.extenso(porValidar) + " documentos por validar.");
        }
        return s.toString();
    }

    private static String quantos(long n) {
        return n == 0 ? "nenhum" : Formatos.extenso(n);
    }

    private static Tabela porEstudante(Documentacao d) {
        List<Coluna> colunas = new ArrayList<>(List.of(new Coluna("N.º", false), new Coluna("Estudante", false), new Coluna("Curso", false)));
        d.tipos().forEach(t -> colunas.add(new Coluna(t, false)));
        colunas.add(new Coluna("Plano de atividades", false));
        colunas.add(new Coluna("Relatório final", false));
        List<List<Celula>> linhas = new ArrayList<>();
        for (LinhaDocumentacao l : d.linhas()) {
            List<Celula> c = new ArrayList<>(List.of(Celula.de(l.numero()), Celula.de(l.estudante()), Celula.de(l.curso())));
            l.documentos().forEach(x -> c.add(new Celula(x, problema(x))));
            c.add(Celula.de(l.plano()));
            c.add(new Celula(l.relatorio(), EM_FALTA.equals(l.relatorio())));
            linhas.add(c);
        }
        return new Tabela(colunas, linhas);
    }

    private static Tabela porTipo(Documentacao d) {
        List<List<Celula>> linhas = new ArrayList<>();
        for (int i = 0; i < d.tipos().size(); i++) {
            int indice = i;
            List<String> estados = d.linhas().stream().map(l -> l.documentos().get(indice)).toList();
            linhas.add(List.of(Celula.de(d.tipos().get(i)), contar(estados, VALIDADO), contar(estados, POR_VALIDAR),
                    contar(estados, REJEITADO), contar(estados, EM_FALTA)));
        }
        return new Tabela(List.of(new Coluna("Documento", false), new Coluna("Validados", true), new Coluna("Por validar", true),
                new Coluna("Rejeitados", true), new Coluna("Em falta", true)), linhas);
    }

    private static Celula contar(List<String> estados, String estado) {
        return Celula.de(String.valueOf(estados.stream().filter(estado::equals).count()));
    }
}
