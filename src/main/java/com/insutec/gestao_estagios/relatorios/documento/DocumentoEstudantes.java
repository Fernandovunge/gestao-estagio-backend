package com.insutec.gestao_estagios.relatorios.documento;

import com.insutec.gestao_estagios.relatorios.documento.Tabela.Celula;
import com.insutec.gestao_estagios.relatorios.documento.Tabela.Coluna;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.modelo.TipoRelatorioCoordenacao;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService.CursoEstudantes;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService.Estudantes;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService.Resultado;
import com.insutec.gestao_estagios.relatorios.service.RelatorioEstudantesService.Situacao;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Relatório de Estudantes (spec 2026-12-04, secção 4.2, E): um mês, só em PDF. */
@Component
public class DocumentoEstudantes implements DocumentoCoordenacao {

    private final RelatorioEstudantesService dados;
    private final ConversorPdf conversor;

    public DocumentoEstudantes(RelatorioEstudantesService dados, ConversorPdf conversor) {
        this.dados = dados;
        this.conversor = conversor;
    }

    @Override
    public TipoRelatorioCoordenacao tipo() {
        return TipoRelatorioCoordenacao.ESTUDANTES;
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
        throw new UnsupportedOperationException("O Relatório de Estudantes só existe em PDF.");
    }

    String html(Ambito a) {
        Estudantes e = dados.recolher(a);
        ModeloDocumento m = new ModeloDocumento(Cores.COORDENACAO, DocumentoPauta.AREA, a.referencia(tipo()), tipo().titulo(),
                a.identificacao(), a.rodape())
                .paragrafo("1. Síntese", sintese(e));
        if (e.porCurso().isEmpty()) {
            m.paragrafo("2. Situação dos estudantes por curso", "Não há estudantes inscritos no âmbito escolhido.");
        } else {
            m.tabela("2. Situação dos estudantes por curso", porCurso(e), "Estudantes inscritos: os ativos ainda sem aprovação num "
                    + "estágio e os que têm um estágio do ano letivo. Colocação: com estágio ou concluído, sobre os inscritos.");
        }
        if (e.acompanhamento().isEmpty()) {
            m.paragrafo("3. Estudantes que requerem acompanhamento", "Nenhum estudante requer acompanhamento.");
        } else {
            m.tabela("3. Estudantes que requerem acompanhamento", acompanhamento(e.acompanhamento()), null);
        }
        if (e.documentacao().tipos().isEmpty()) {
            m.paragrafo("4. Situação documental", "A instituição não tem tipos de documento ativos.");
        } else {
            m.tabela("4. Situação documental", DocumentoDocumentacao.porTipo(e.documentacao()), null);
        }
        if (e.resultados().isEmpty()) {
            m.paragrafo("5. Resultados dos estágios concluídos", "Ainda não há estágios avaliados no ano letivo.");
        } else {
            m.tabela("5. Resultados dos estágios concluídos", resultados(e.resultados()), "Estágios do ano letivo com a avaliação fechada.");
        }
        return m.html();
    }

    static String sintese(Estudantes e) {
        CursoEstudantes t = e.total();
        if (t.inscritos() == 0) {
            return "Não há estudantes inscritos no âmbito escolhido.";
        }
        List<String> partes = new ArrayList<>();
        if (t.comEstagio() > 0) {
            partes.add((t.comEstagio() == 1 ? "1 tem" : t.comEstagio() + " têm") + " estágio atribuído (" + e.emPreparacao()
                    + " em preparação, " + e.emCurso() + " em curso)");
        }
        if (t.concluidos() > 0) {
            partes.add(t.concluidos() == 1 ? "1 já concluiu o estágio" : t.concluidos() + " já concluíram o estágio");
        }
        if (t.desistentes() > 0) {
            partes.add(t.desistentes() == 1 ? "1 desistiu do estágio" : t.desistentes() + " desistiram do estágio");
        }
        if (t.emCandidatura() > 0) {
            partes.add(t.emCandidatura() == 1 ? "1 encontra-se em processo de candidatura"
                    : t.emCandidatura() + " encontram-se em processo de candidatura");
        }
        if (t.semCandidatura() > 0) {
            partes.add(t.semCandidatura() == 1 ? "1 ainda não submeteu qualquer candidatura"
                    : t.semCandidatura() + " ainda não submeteram qualquer candidatura");
        }
        StringBuilder s = new StringBuilder(t.inscritos() == 1 ? "Está inscrito 1 estudante." : "Estão inscritos " + t.inscritos() + " estudantes.");
        if (!partes.isEmpty()) {
            String lista = partes.size() == 1 ? partes.getFirst()
                    : String.join(", ", partes.subList(0, partes.size() - 1)) + " e " + partes.getLast();
            s.append(" Destes, ").append(lista).append('.');
        }
        s.append(" A taxa de colocação no ano letivo é de ").append(t.colocacao()).append(" %.");
        int n = e.requeremAcompanhamento();
        s.append(n == 0 ? " Nenhum estudante requer acompanhamento."
                : n == 1 ? " 1 estudante requer acompanhamento, identificado no ponto 3."
                : " " + n + " estudantes requerem acompanhamento, identificados no ponto 3.");
        return s.toString();
    }

    private static Tabela porCurso(Estudantes e) {
        List<List<Celula>> linhas = new ArrayList<>();
        e.porCurso().forEach(c -> linhas.add(celulas(c)));
        linhas.add(celulas(e.total()));
        return new Tabela(List.of(new Coluna("Curso", false), new Coluna("Inscritos", true), new Coluna("Sem candidatura", true),
                new Coluna("Em candidatura", true), new Coluna("Com estágio", true), new Coluna("Concluídos", true),
                new Coluna("Desistentes", true), new Coluna("Colocação", true)), linhas);
    }

    private static List<Celula> celulas(CursoEstudantes c) {
        return List.of(Celula.de(c.curso()), n(c.inscritos()), n(c.semCandidatura()), n(c.emCandidatura()), n(c.comEstagio()),
                n(c.concluidos()), n(c.desistentes()), Celula.de(c.colocacao() == null ? "—" : c.colocacao() + " %"));
    }

    private static Tabela acompanhamento(List<Situacao> lista) {
        return new Tabela(List.of(new Coluna("Estudante", false), new Coluna("N.º", false), new Coluna("Curso", false),
                new Coluna("Situação", false), new Coluna("Desde", false)),
                lista.stream().map(s -> List.of(Celula.de(s.estudante()), Celula.de(s.numero()), Celula.de(s.curso()),
                        s.alerta() ? Celula.alerta(s.situacao()) : Celula.de(s.situacao()), Celula.de(Formatos.data(s.desde())))).toList());
    }

    private static Tabela resultados(List<Resultado> lista) {
        return new Tabela(List.of(new Coluna("Curso", false), new Coluna("Avaliados", true), new Coluna("Média final", true),
                new Coluna("Classificação de 14 ou mais", true), new Coluna("Classificação abaixo de 10", true)),
                lista.stream().map(r -> List.of(Celula.de(r.curso()), n(r.avaliados()), Celula.de(Formatos.umaCasa(r.media())),
                        n(r.catorzeOuMais()), n(r.menosDeDez()))).toList());
    }

    private static Celula n(int v) {
        return Celula.de(String.valueOf(v));
    }
}
