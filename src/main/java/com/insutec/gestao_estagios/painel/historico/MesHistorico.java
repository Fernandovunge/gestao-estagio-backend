package com.insutec.gestao_estagios.painel.historico;

import java.math.BigDecimal;
import java.time.YearMonth;

/**
 * Totais de um mês do histórico do ADMIN. Acessos e emails são {@code null} quando os registos detalhados desse mês
 * já podiam ter sido apagados (retenção), nunca 0.
 */
public record MesHistorico(YearMonth mes, int contasEstudantes, int contasEmpresas, int contasOutras,
                           int empresasRegistadas, int empresasAprovadas, BigDecimal diasAprovacaoSoma,
                           Integer entradas, Integer falhasLogin, Integer bloqueios,
                           Integer emailsEnviados, Integer emailsFalhados) {
}
