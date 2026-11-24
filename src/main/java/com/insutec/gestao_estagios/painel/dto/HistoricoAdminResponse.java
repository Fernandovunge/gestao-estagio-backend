package com.insutec.gestao_estagios.painel.dto;

import java.util.List;

/** Histórico do ADMIN: um elemento por mês (o último é o corrente), o resumo dos cartões e desde quando há totais completos. */
public record HistoricoAdminResponse(List<Mes> meses, Resumo resumo, String guardadoDesde) {

    /** {@code contas}/{@code empresas} nulos = mês sem dados; acessos/emails nulos = registos já apagados. */
    public record Mes(String mes, boolean fechado, Contas contas, Empresas empresas, Integer entradas, Integer falhasLogin,
                      Integer bloqueios, Integer emailsEnviados, Integer emailsFalhados) {
    }

    public record Contas(int estudantes, int empresas, int outras) {
    }

    public record Empresas(int registadas, int aprovadas) {
    }

    public record Resumo(Integer contasNovas, Integer contasPeriodoAnterior, Integer empresasAprovadas,
                         Double diasMediosAprovacao, Integer falhasLogin, PicoFalhas mesPicoFalhas, Integer entradas,
                         Integer bloqueios, Integer emailsEnviados, Integer emailsFalhados, Double percentagemFalhados) {
    }

    public record PicoFalhas(String mes, int falhas, Integer bloqueios) {
    }
}
