package com.insutec.gestao_estagios.anoletivo.service;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;

/** Para testes de outros pacotes: o ano letivo 2026/2027 com as cinco etapas. */
public final class AnoLetivoServiceFabrica {

    private AnoLetivoServiceFabrica() {
    }

    public static AnoLetivo ano2026(Instituicao instituicao) {
        return AnoLetivoService.novo(instituicao, AnoLetivoServiceTest.pedido(AnoLetivoServiceTest.etapas()));
    }
}
