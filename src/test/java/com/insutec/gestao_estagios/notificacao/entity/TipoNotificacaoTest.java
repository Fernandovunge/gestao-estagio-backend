package com.insutec.gestao_estagios.notificacao.entity;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumSet;

import static com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao.*;
import static org.assertj.core.api.Assertions.assertThat;

class TipoNotificacaoTest {

    @Test
    void soOsImportantesVaoPorEmail() {
        assertThat(Arrays.stream(TipoNotificacao.values()).filter(TipoNotificacao::email))
                .containsExactlyInAnyOrderElementsOf(EnumSet.of(
                        ENTREVISTA_MARCADA, OFERTA_RECEBIDA, OFERTA_A_EXPIRAR, VAGA_ALTERADA, DOCUMENTO_REJEITADO, DOCUMENTO_PEDIDO,
                        ESTAGIO_INICIADO, REGISTO_DEVOLVIDO, ATIVIDADE_PRAZO, ATIVIDADE_DECIDIDA, ATIVIDADE_NOVO_PRAZO,
                        ESTAGIO_INTERROMPIDO, ESTAGIO_CONCLUIDO,
                        NOTA_FECHADA, EXTERNO_RESPONDIDO, FALHA_SISTEMA, RELATORIO_SEMANAL, ATIVIDADE_CORRECAO,
                        EXTERNO_PARA_AVALIAR, RELATORIO_DEVOLVIDO, RELATORIO_REENVIADO, ESTAGIO_INTERNO,
                        CARTA_PARA_ASSINAR, CARTA_RECUSADA, CARTA_EMITIDA, CARTA_ANULADA));
        assertThat(TipoNotificacao.values()).hasSize(49);
    }
}
