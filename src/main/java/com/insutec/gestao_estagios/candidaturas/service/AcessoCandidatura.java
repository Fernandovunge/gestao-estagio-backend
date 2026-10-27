package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Obtém a candidatura verificando quem pede. Quem não tem acesso recebe
 * 404, para não revelar que a candidatura existe.
 */
@Component
public class AcessoCandidatura {

    private final CandidaturaRepository candidaturaRepository;
    private final EmpresaAtual empresaAtual;
    private final UsuarioAtual usuarioAtual;
    private final ContaService contaService;

    public AcessoCandidatura(CandidaturaRepository candidaturaRepository, EmpresaAtual empresaAtual,
                             UsuarioAtual usuarioAtual, ContaService contaService) {
        this.candidaturaRepository = candidaturaRepository;
        this.empresaAtual = empresaAtual;
        this.usuarioAtual = usuarioAtual;
        this.contaService = contaService;
    }

    /** Candidatura a uma vaga da empresa do autor. */
    public Candidatura daEmpresa(Long id, Authentication autor) {
        Long empresaId = empresaAtual.obter(autor).getId();
        return obter(id, c -> c.getVaga().getEmpresa().getId().equals(empresaId));
    }

    /** Candidatura do próprio estudante autenticado. */
    public Candidatura doEstudante(Long id, Authentication autor) {
        Long usuarioId = usuarioAtual.id(autor);
        return obter(id, c -> c.getEstudante().getId().equals(usuarioId));
    }

    /** Leitura: o estudante dono, a empresa da vaga, ou a coordenação/orientador da instituição. */
    public Candidatura paraLeitura(Long id, Authentication autor) {
        if (UsuarioAtual.temPapel(autor, "ESTUDANTE")) {
            return doEstudante(id, autor);
        }
        if (UsuarioAtual.temPapel(autor, "EMPRESA")) {
            return daEmpresa(id, autor);
        }
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        return obter(id, c -> c.getEstudante().getInstituicao() != null
                && Objects.equals(c.getEstudante().getInstituicao().getId(), instituicaoId));
    }

    private Candidatura obter(Long id, java.util.function.Predicate<Candidatura> permitido) {
        return candidaturaRepository.findById(id)
                .filter(permitido)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Candidatura não encontrada."));
    }
}
