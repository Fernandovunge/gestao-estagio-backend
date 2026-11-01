package com.insutec.gestao_estagios.ia.controller;

import com.insutec.gestao_estagios.ia.compatibilidade.dto.CompatibilidadeResponse;
import com.insutec.gestao_estagios.ia.recomendacoes.RecomendacaoService;
import com.insutec.gestao_estagios.ia.recomendacoes.RecomendacoesResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Recomendações de vagas e detalhe da compatibilidade. */
@RestController
@RequestMapping("/api")
public class CompatibilidadeController {

    private final RecomendacaoService servico;
    private final com.insutec.gestao_estagios.externos.service.EstagioExternoAtivo externo;

    public CompatibilidadeController(RecomendacaoService servico,
                                     com.insutec.gestao_estagios.externos.service.EstagioExternoAtivo externo) {
        this.servico = servico;
        this.externo = externo;
    }

    @GetMapping("/vagas/recomendadas")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public RecomendacoesResponse recomendadas(@RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "10") int size,
                                              Authentication autenticacao) {
        externo.exigirSemExternoSeEstudante(autenticacao);
        return servico.recomendadas(autenticacao, page, size);
    }

    @GetMapping("/vagas/{id}/compatibilidade")
    @PreAuthorize("hasRole('ESTUDANTE')")
    public CompatibilidadeResponse daVaga(@PathVariable Long id, Authentication autenticacao) {
        externo.exigirSemExternoSeEstudante(autenticacao);
        return servico.compatibilidadeDaVaga(id, autenticacao);
    }

    @GetMapping("/candidaturas/{id}/compatibilidade")
    @PreAuthorize("hasAnyRole('ESTUDANTE', 'EMPRESA', 'ADMIN', 'INSTITUICAO', 'ORIENTADOR')")
    public CompatibilidadeResponse daCandidatura(@PathVariable Long id, Authentication autenticacao) {
        return servico.compatibilidadeDaCandidatura(id, autenticacao);
    }
}
