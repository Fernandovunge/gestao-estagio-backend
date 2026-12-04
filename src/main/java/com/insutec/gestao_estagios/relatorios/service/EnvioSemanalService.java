package com.insutec.gestao_estagios.relatorios.service;

import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.relatorios.dto.EnvioSemanalResponse;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import com.insutec.gestao_estagios.notificacao.repository.NotificacaoRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ligar e desligar o envio semanal do relatório (relatórios, passo 2). */
@Service
public class EnvioSemanalService {

    private final EmpresaAtual empresaAtual;

    private final NotificacaoRepository avisos;

    public EnvioSemanalService(EmpresaAtual empresaAtual, NotificacaoRepository avisos) {
        this.empresaAtual = empresaAtual;
        this.avisos = avisos;
    }

    @Transactional(readOnly = true)
    public EnvioSemanalResponse obter(Authentication autenticacao) {
        return resposta(empresaAtual.obter(autenticacao));
    }

    @Transactional
    public EnvioSemanalResponse mudar(Authentication autenticacao, boolean ligado) {
        Empresa e = empresaAtual.obter(autenticacao);
        e.setRelatorioSemanal(ligado);
        if (!ligado) {
            // O relatório desta semana que ainda está na fila também não segue (nem fica o aviso no sino).
            avisos.apagarEmailsPorEnviar(TipoNotificacao.RELATORIO_SEMANAL, EmailRelatorioSemanal.prefixo(e.getId()));
        }
        return resposta(e);
    }

    private static EnvioSemanalResponse resposta(Empresa e) {
        return new EnvioSemanalResponse(e.isRelatorioSemanal(),
                e.getUsuarioResponsavel() == null ? e.getEmailContacto() : e.getUsuarioResponsavel().getEmail());
    }
}
