package com.insutec.gestao_estagios.avaliacao.service;

import com.insutec.gestao_estagios.estagios.entity.Estagio;

/**
 * Nos estágios externos não há ficha da empresa (decisão de 2026-12-16): nem o PDF assinado do estudante, nem a
 * transcrição do orientador. A nota sai só dos critérios a)–g), com os pesos deles (como "fechar sem a ficha").
 */
public final class FichaDaEmpresa {

    static final String NAO_HA = "Nos estágios externos não há ficha da empresa.";

    private FichaDaEmpresa() {
    }

    public static boolean dispensada(Estagio e) {
        return e.isExterno();
    }
}
