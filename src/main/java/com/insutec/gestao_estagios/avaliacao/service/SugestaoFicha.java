package com.insutec.gestao_estagios.avaliacao.service;

import java.util.List;

/** Sugestão de 1 a 5 a partir de uma percentagem (D3): ≥95→5, ≥85→4, ≥75→3, ≥60→2, abaixo→1. */
public final class SugestaoFicha {

    private SugestaoFicha() {
    }

    public static Integer de(Double percentagem, List<Integer> escaloes) {
        if (percentagem == null) {
            return null;
        }
        for (int i = 0; i < escaloes.size(); i++) {
            if (percentagem >= escaloes.get(i)) {
                return 5 - i;
            }
        }
        return 1;
    }
}
