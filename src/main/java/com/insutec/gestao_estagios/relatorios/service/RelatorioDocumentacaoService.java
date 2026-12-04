package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.modelo.Ambito;

import com.insutec.gestao_estagios.relatorios.service.RelatorioMapaService.LinhaMapa;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioDocumentacaoRepository;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioDocumentacaoRepository.Estagio;
import com.insutec.gestao_estagios.relatorios.repository.RelatorioDocumentacaoRepository.Tipo;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Os dados do Controlo de Documentação: os estudantes do mapa ({@link RelatorioMapaService}), com o estado de cada tipo de documento ativo
 * da instituição, do plano de atividades e do relatório final do estágio do ano.
 */
@Component
public class RelatorioDocumentacaoService {

    public static final String VALIDADO = "Validado";
    public static final String POR_VALIDAR = "Por validar";
    public static final String REJEITADO = "Rejeitado";
    public static final String EM_FALTA = "Em falta";
    public static final String NADA = "—";

    /** {@code documentos}: um estado por tipo, pela ordem de {@link Documentacao#tipos()}. */
    public record LinhaDocumentacao(String numero, String estudante, String curso, List<String> documentos, String plano,
                                    String relatorio) {
    }

    public record Documentacao(List<String> tipos, List<LinhaDocumentacao> linhas) {
    }

    private final RelatorioMapaService mapa;
    private final RelatorioDocumentacaoRepository repositorio;

    public RelatorioDocumentacaoService(RelatorioMapaService mapa, RelatorioDocumentacaoRepository repositorio) {
        this.mapa = mapa;
        this.repositorio = repositorio;
    }

    @Transactional(readOnly = true)
    public Documentacao recolher(Ambito a) {
        List<LinhaMapa> alunos = mapa.recolher(a);
        List<Tipo> tipos = repositorio.tiposAtivos(a.instituicaoId());
        Map<String, String> documentos = repositorio.documentos(a.instituicaoId());
        Map<Long, Estagio> estagios = repositorio.estagios(alunos.stream().map(LinhaMapa::estagioId).filter(Objects::nonNull).toList());

        List<LinhaDocumentacao> linhas = new ArrayList<>();
        for (LinhaMapa m : alunos) {
            List<String> estados = tipos.stream().map(t -> documento(documentos.get(RelatorioDocumentacaoRepository.chave(m.estudanteId(), t.id())), t.obrigatorio())).toList();
            Estagio s = m.estagioId() == null ? null : estagios.get(m.estagioId());
            linhas.add(new LinhaDocumentacao(m.numero(), m.estudante(), m.curso(), estados, plano(s), relatorio(s)));
        }
        return new Documentacao(tipos.stream().map(Tipo::nome).toList(), linhas);
    }

    private static String documento(String estado, boolean obrigatorio) {
        if (estado == null) {
            return obrigatorio ? EM_FALTA : NADA;
        }
        return switch (estado) {
            case "VALIDADO" -> VALIDADO;
            case "REJEITADO" -> REJEITADO;
            default -> POR_VALIDAR;
        };
    }

    private static String plano(Estagio s) {
        if (s == null || s.semAcompanhamento()) {
            return NADA;
        }
        return s.formalizado() ? "Formalizado" : "Por formalizar";
    }

    private static String relatorio(Estagio s) {
        if (s == null || !s.concluido()) {
            return NADA;
        }
        if (s.devolvido()) {
            return "Devolvido";
        }
        return s.relatorio() ? "Entregue" : EM_FALTA;
    }
}
