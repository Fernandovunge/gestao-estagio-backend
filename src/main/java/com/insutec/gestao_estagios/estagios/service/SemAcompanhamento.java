package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;

/** Estágio externo registado depois de terminar: não há diário, atividades nem tarefas (spec 2026-11-21). */
public final class SemAcompanhamento {

    public static final String MENSAGEM = "Este estágio foi registado depois de terminar; não tem acompanhamento.";

    private SemAcompanhamento() {
    }

    public static void exigirAcompanhamento(Estagio e) {
        if (e.isSemAcompanhamento()) {
            throw new RegraNegocioException(MENSAGEM);
        }
    }
}
