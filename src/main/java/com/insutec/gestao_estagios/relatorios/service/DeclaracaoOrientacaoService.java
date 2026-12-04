package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.relatorios.documento.ConversorPdf;
import com.insutec.gestao_estagios.relatorios.documento.DocumentoDeclaracao;
import com.insutec.gestao_estagios.relatorios.documento.DocumentoDeclaracao.LinhaDeclaracao;
import com.insutec.gestao_estagios.relatorios.modelo.Ambito;
import com.insutec.gestao_estagios.relatorios.repository.DeclaracaoOrientacaoRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Declaração de Orientação (spec 2026-12-04, secção 4.2, C): documento oficial, só em PDF, com os estágios do ano letivo que
 * um orientador da instituição acompanhou, concluídos e com a avaliação fechada. Consultas no
 * {@link DeclaracaoOrientacaoRepository}; o documento no {@link DocumentoDeclaracao}.
 */
@Component
public class DeclaracaoOrientacaoService {

    /** {@code pdf}: o documento; {@code orientador}: o nome, para o nome do ficheiro. */
    public record Emitida(String orientador, byte[] pdf) {
    }

    private final DeclaracaoOrientacaoRepository repositorio;
    private final ConversorPdf conversor;

    public DeclaracaoOrientacaoService(DeclaracaoOrientacaoRepository repositorio, ConversorPdf conversor) {
        this.repositorio = repositorio;
        this.conversor = conversor;
    }

    @Transactional(readOnly = true)
    public Emitida emitir(long orientadorId, Ambito a) {
        String nome = orientador(orientadorId, a);
        return new Emitida(nome, conversor.converter(DocumentoDeclaracao.html(nome, estagios(orientadorId, a), a)));
    }

    @Transactional(readOnly = true)
    String html(long orientadorId, Ambito a) {
        String nome = orientador(orientadorId, a);
        return DocumentoDeclaracao.html(nome, estagios(orientadorId, a), a);
    }

    private String orientador(long orientadorId, Ambito a) {
        return repositorio.nomeOrientador(orientadorId, a.instituicaoId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Orientador não encontrado."));
    }

    private List<LinhaDeclaracao> estagios(long orientadorId, Ambito a) {
        List<LinhaDeclaracao> linhas = repositorio.estagiosConcluidos(orientadorId, a).stream()
                .map(e -> new LinhaDeclaracao(e.estudante(), e.curso() == null ? RelatorioPautaService.SEM_CURSO : e.curso(),
                        e.entidade(), e.inicio(), e.fim(), e.nota())).toList();
        if (linhas.isEmpty()) {
            throw new RegraNegocioException("Este orientador não tem estágios concluídos e avaliados no ano letivo.");
        }
        return linhas;
    }
}
