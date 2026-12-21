package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.modelo.TipoRelatorioCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioSemEstagioService;

import com.insutec.gestao_estagios.relatorios.documento.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.documento.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.service.RelatorioSemEstagioService.LinhaAlerta;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Estudantes sem Estágio (spec 2026-12-04, secção 4.2, A): quem ainda não tem estágio depois do fim das Candidaturas. */
@Component
public class DocumentoSemEstagio implements DocumentoCoordenacao {

    private final RelatorioSemEstagioService dados;
    private final ConversorPdf conversor;
    private final EscritorExcel excel;

    public DocumentoSemEstagio(RelatorioSemEstagioService dados, ConversorPdf conversor, EscritorExcel excel) {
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
        return new ModeloDocumento(Cores.COORDENACAO, DocumentoPauta.AREA, a.referencia(tipo()), tipo().titulo(), a.identificacao(),
                a.rodape())
                .paragrafo("1. Síntese", sintese(a, linhas))
                .tabela("2. Estudantes em alerta", estudantes(linhas), notaAnoPassado(a))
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

    /** Num ano terminado: os documentos não guardam a história, por isso os motivos ligados a eles são os de hoje. */
    static String notaAnoPassado(Ambito a) {
        return a.fim().isBefore(Formatos.dia(a.emitidoEm()))
                ? "O ano letivo já terminou: os motivos ligados aos documentos mostram a situação à data de emissão, não a do fim do ano."
                : null;
    }

    static String sintese(Ambito a, List<LinhaAlerta> linhas) {
        String inicio = Formatos.data(RelatorioSemEstagioService.inicioAlertas(a));
        if (Formatos.dia(a.emitidoEm()).isBefore(RelatorioSemEstagioService.inicioAlertas(a))) {
            return "As Candidaturas terminam a " + Formatos.data(a.fimCandidaturas()) + "; ainda não há estudantes em alerta.";
        }
        String desde = a.fimCandidaturas() != null
                ? "desde o fim das Candidaturas (" + Formatos.data(a.fimCandidaturas()) + ")."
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
        for (String motivo : RelatorioSemEstagioService.MOTIVOS) {
            long n = linhas.stream().filter(l -> l.motivo().equals(motivo)).count();
            if (n > 0) {
                t.add(List.of(Celula.de(motivo), Celula.de(String.valueOf(n))));
            }
        }
        return new Tabela(List.of(new Coluna("Motivo", false), new Coluna("Estudantes", true)), t);
    }
}
