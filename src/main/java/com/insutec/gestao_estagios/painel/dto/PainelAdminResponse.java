package com.insutec.gestao_estagios.painel.dto;

import com.insutec.gestao_estagios.ia.dto.EstadoIaResponse;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Números do painel do ADMIN. Séries de 7 dias (dias de Luanda, o mais antigo primeiro) e 24 horas. */
public record PainelAdminResponse(Empresas empresas, Contas contas, Acessos acessos, Email email, EstadoIaResponse ia,
                                  long falhasEmAberto) {

    public record EmpresaEspera(Long id, String nome, Instant desde) {
    }

    public record Empresas(long porAprovar, long ativas, long desativadas, long rejeitadas, long externas,
                           EmpresaEspera maisAntiga, List<Long> porAprovarUltimos7Dias) {
    }

    public record Contas(Map<String, Long> ativasPorPapel, long ativas, long inativas, long bloqueadasAgora,
                         long novasEstaSemana, long adminsAtivos, List<Long> ativasUltimos7Dias) {
    }

    public record Acessos(long falhas24h, long bloqueios24h, long limitesIp24h, double mediaFalhasDiaria7Dias,
                          List<Long> falhasPorHora24h, List<Long> falhasPorDia7Dias) {
    }

    public record Email(boolean ligado, long enviados7Dias, long falhados7Dias, long naFila, Instant ultimoEnvio) {
    }
}
