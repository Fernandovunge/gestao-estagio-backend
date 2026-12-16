package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.ia.vetores.CompatibilidadeRecalculada;
import com.insutec.gestao_estagios.notificacao.service.CanalTempoReal;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Map;

/**
 * Avisa as páginas abertas do estudante (evento "compatibilidade", sem aviso no sino) de que o perfil dele foi
 * recalculado: as vagas recomendadas e as percentagens atualizam-se sem recarregar.
 */
@Component
public class SinalCompatibilidade {

    private final CanalTempoReal canal;

    public SinalCompatibilidade(CanalTempoReal canal) {
        this.canal = canal;
    }

    @TransactionalEventListener
    public void aoRecalcular(CompatibilidadeRecalculada e) {
        e.estudantes().forEach(id -> canal.sinal(id, "compatibilidade", Map.of()));
    }
}
