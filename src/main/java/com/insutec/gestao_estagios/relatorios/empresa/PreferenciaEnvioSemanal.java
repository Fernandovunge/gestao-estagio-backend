package com.insutec.gestao_estagios.relatorios.empresa;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.relatorios.dto.EnvioSemanalResponse;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ligar e desligar o envio semanal do relatório (relatórios, passo 2). */
@Service
public class PreferenciaEnvioSemanal {

    private final EmpresaAtual empresaAtual;

    public PreferenciaEnvioSemanal(EmpresaAtual empresaAtual) {
        this.empresaAtual = empresaAtual;
    }

    @Transactional(readOnly = true)
    public EnvioSemanalResponse obter(Authentication autenticacao) {
        return resposta(empresaAtual.obter(autenticacao));
    }

    @Transactional
    public EnvioSemanalResponse mudar(Authentication autenticacao, boolean ligado) {
        Empresa e = empresaAtual.obter(autenticacao);
        e.setRelatorioSemanal(ligado);
        return resposta(e);
    }

    private static EnvioSemanalResponse resposta(Empresa e) {
        return new EnvioSemanalResponse(e.isRelatorioSemanal(),
                e.getUsuarioResponsavel() == null ? e.getEmailContacto() : e.getUsuarioResponsavel().getEmail());
    }
}
