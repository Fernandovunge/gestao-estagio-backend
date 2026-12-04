package com.insutec.gestao_estagios.relatorios.coordenacao;

import com.insutec.gestao_estagios.relatorios.base.ConversorPdf;
import com.insutec.gestao_estagios.relatorios.base.Cores;
import com.insutec.gestao_estagios.relatorios.base.EscritorExcel;
import com.insutec.gestao_estagios.relatorios.base.Formatos;
import com.insutec.gestao_estagios.relatorios.base.ModeloDocumento;
import com.insutec.gestao_estagios.relatorios.base.Tabela;
import com.insutec.gestao_estagios.relatorios.base.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.base.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.coordenacao.DadosSemEstagio.LinhaAlerta;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Estudantes sem Estágio (spec 2026-12-04, secção 4.2, A): quem ainda não tem estágio depois do início da Preparação. */
@Component
public class RelatorioSemEstagio implements RelatorioCoordenacao {

    private final DadosSemEstagio dados;
    private final ConversorPdf conversor;
    private final EscritorExcel excel;

    public RelatorioSemEstagio(DadosSemEstagio dados, ConversorPdf conversor, EscritorExcel excel) {
        this.dados = dados;
        this.conversor = conversor;
        this.excel = excel;
    }

    @Override
    public TipoRelatorioCoordenacao tipo() {
        return TipoRelatorioCoordenacao.SEM_ESTAGIO;
    }

    @Override
    public byte[] pdf(Ambito a) {
        return conversor.converter(html(a));
    }

    String html(Ambito a) {
        List<LinhaAlerta> linhas = dados.recolher(a);
        return new ModeloDocumento(Cores.COORDENACAO, RelatorioPauta.AREA, a.referencia(tipo()), tipo().titulo(), a.identificacao(),
                a.rodape())
                .paragrafo("1. Síntese", sintese(a, linhas))
                .tabela("2. Estudantes em alerta", estudantes(linhas), null)
                .tabela("3. Por motivo", porMotivo(linhas), null)
                .html();
    }

    @Override
    public byte[] xlsx(Ambito a) {
        List<LinhaAlerta> linhas = dados.recolher(a);
        return excel.escrever(List.of(
                new EscritorExcel.Folha("Estudantes", tipo().titulo(), a.identificacao(), estudantes(linhas)),
                new EscritorExcel.Folha("Por motivo", "Estudantes sem estágio por motivo", a.identificacao(), porMotivo(linhas))),
                Cores.COORDENACAO);
    }

    static String sintese(Ambito a, List<LinhaAlerta> linhas) {
        String inicio = Formatos.data(DadosSemEstagio.inicioAlertas(a));
        if (Formatos.dia(a.emitidoEm()).isBefore(DadosSemEstagio.inicioAlertas(a))) {
            return "A etapa de Preparação dos estágios começa a " + inicio + "; ainda não há estudantes em alerta.";
        }
        String desde = a.inicioPreparacao() != null
                ? "desde o início da Preparação dos estágios (" + inicio + ")."
                : "desde o início do ano letivo (" + inicio + ").";
        if (linhas.isEmpty()) {
            return "Não há estudantes sem estágio " + desde;
        }
        return "Há " + Formatos.extenso(linhas.size()) + (linhas.size() == 1 ? " estudante" : " estudantes") + " sem estágio " + desde;
    }

    private static Tabela estudantes(List<LinhaAlerta> linhas) {
        List<List<Celula>> t = new ArrayList<>();
        for (LinhaAlerta l : linhas) {
            t.add(List.of(Celula.de(l.numero()), Celula.de(l.estudante()), Celula.de(l.curso()), Celula.alerta(l.motivo()),
                    Celula.de(String.valueOf(l.candidaturas())),
                    Celula.de(l.ultimaAtividade() == null ? "—" : Formatos.data(Formatos.dia(l.ultimaAtividade())))));
        }
        return new Tabela(List.of(new Coluna("N.º", false), new Coluna("Estudante", false), new Coluna("Curso", false),
                new Coluna("Motivo", false), new Coluna("Candidaturas no ano", true), new Coluna("Última atividade", false)), t);
    }

    private static Tabela porMotivo(List<LinhaAlerta> linhas) {
        List<List<Celula>> t = new ArrayList<>();
        for (String motivo : DadosSemEstagio.MOTIVOS) {
            long n = linhas.stream().filter(l -> l.motivo().equals(motivo)).count();
            if (n > 0) {
                t.add(List.of(Celula.de(motivo), Celula.de(String.valueOf(n))));
            }
        }
        return new Tabela(List.of(new Coluna("Motivo", false), new Coluna("Estudantes", true)), t);
    }
}
