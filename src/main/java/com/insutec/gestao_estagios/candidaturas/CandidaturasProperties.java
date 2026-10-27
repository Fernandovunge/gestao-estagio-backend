package com.insutec.gestao_estagios.candidaturas;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.candidaturas")
public class CandidaturasProperties {
    /** Candidaturas ativas (submetida, em entrevista, aprovada) por estudante. */
    private int maxAtivas = 5;
    /** Prazo de resposta a uma oferta quando a empresa não indica outro. */
    private int prazoRespostaPadraoDias = 5;
    private int prazoRespostaMaximoDias = 30;
    /** Verificação das ofertas expiradas (por omissão, de hora a hora). */
    private String expiracaoCron = "0 0 * * * *";
}
