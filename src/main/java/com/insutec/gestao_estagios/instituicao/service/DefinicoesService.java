package com.insutec.gestao_estagios.instituicao.service;

import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.dto.DefinicoesInstituicao;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.instituicao.repository.InstituicaoRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lê e grava as definições da instituição do autor. */
@Service
public class DefinicoesService {

    private final ContaService contaService;
    private final InstituicaoRepository instituicoes;

    public DefinicoesService(ContaService contaService, InstituicaoRepository instituicoes) {
        this.contaService = contaService;
        this.instituicoes = instituicoes;
    }

    @Transactional(readOnly = true)
    public DefinicoesInstituicao ler(Authentication autor) {
        return de(contaService.instituicaoDoAutor(autor));
    }

    @Transactional
    public DefinicoesInstituicao guardar(DefinicoesInstituicao pedido, Authentication autor) {
        Instituicao i = instituicoes.findById(contaService.instituicaoDoAutor(autor).getId()).orElseThrow();
        i.setLimiteEstagiariosOrientador(pedido.limiteEstagiariosOrientador());
        return de(instituicoes.save(i));
    }

    private static DefinicoesInstituicao de(Instituicao i) {
        return new DefinicoesInstituicao(i.getLimiteEstagiariosOrientador());
    }
}
