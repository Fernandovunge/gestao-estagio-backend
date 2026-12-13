package com.insutec.gestao_estagios.shared.validacao;

import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** As regras de formato dos campos (spec 2026-12-13). @Pattern usa matches(): a regra cobre o texto todo. */
class RegrasTest {

    private static boolean ok(String regra, String valor) {
        return Pattern.compile(regra).matcher(valor).matches();
    }

    @Test
    void nomeDePessoaPedeNomeEApelidoSoComLetras() {
        for (String v : new String[]{"Fernando Vunge", "Ana-Maria D'Almeida", "João da Silva", " Inês Muteka "}) {
            assertThat(ok(Regras.NOME_PESSOA, v)).as(v).isTrue();
        }
        for (String v : new String[]{"Aghahwhwhwbwbwbwbb", "Carlos Junior 123", "1313u3ou3o", "Ana@ Lopes", "Ana - Lopes",
                "Coordenação (demonstração)", "", "Ana -"}) {
            assertThat(ok(Regras.NOME_PESSOA, v)).as(v).isFalse();
        }
    }

    @Test
    void nomeDePessoaOpcionalAceitaVazio() {
        assertThat(ok(Regras.NOME_PESSOA_OPCIONAL, "")).isTrue();
        assertThat(ok(Regras.NOME_PESSOA_OPCIONAL, "   ")).isTrue();
        assertThat(ok(Regras.NOME_PESSOA_OPCIONAL, "Maria Vunge")).isTrue();
        assertThat(ok(Regras.NOME_PESSOA_OPCIONAL, "Aghahwhwhwbwbwbwbb")).isFalse();
    }

    @Test
    void emailComecaPorLetra() {
        assertThat(ok(Regras.EMAIL_INICIO, "ana.lopes@insutec.ao")).isTrue();
        assertThat(ok(Regras.EMAIL_INICIO, "1223@ao")).isFalse();
        assertThat(ok(Regras.EMAIL_INICIO, "35536@insutec.ao")).isFalse();
        assertThat(ok(Regras.EMAIL_INICIO, "_ana@x.ao")).isFalse();
    }

    @Test
    void turma() {
        for (String v : new String[]{"", "EISI-4A", "4A", "Turma B"}) assertThat(ok(Regras.TURMA, v)).as(v).isTrue();
        for (String v : new String[]{"#@€@%@^", "4A!", "-"}) assertThat(ok(Regras.TURMA, v)).as(v).isFalse();
    }

    @Test
    void localizacao() {
        for (String v : new String[]{"", "Luanda", "Luanda, Talatona", "Uíge", "Lobito - Benguela"}) {
            assertThat(ok(Regras.LOCALIZACAO, v)).as(v).isTrue();
        }
        for (String v : new String[]{"LDA", "Rua 21", "#Luanda", "..."}) assertThat(ok(Regras.LOCALIZACAO, v)).as(v).isFalse();
    }

    @Test
    void resumoTemPeloMenos30CaracteresQuandoPreenchido() {
        assertThat(ok(Regras.RESUMO, "")).isTrue();
        assertThat(ok(Regras.RESUMO, "hvh")).isFalse();
        assertThat(ok(Regras.RESUMO, "Gosto de redes e de resolver problemas.")).isTrue();
        assertThat(ok(Regras.RESUMO, "Primeira linha com texto\nsegunda linha também.")).isTrue();
    }

    @Test
    void numeroDeEstudante() {
        for (String v : new String[]{"EISI26001", "ERT26003", "INF2026A01"}) assertThat(ok(Regras.NUMERO_ESTUDANTE, v)).as(v).isTrue();
        for (String v : new String[]{"1234", "EISI", "EISI-26", ""}) assertThat(ok(Regras.NUMERO_ESTUDANTE, v)).as(v).isFalse();
    }

    @Test
    void nomeDeCompetencia() {
        for (String v : new String[]{"Excel", "C++", "C#", "Node.js", "HTML5", "TCP/IP", "Trabalho em equipa", "Power-BI"}) {
            assertThat(ok(Regras.COMPETENCIA, v)).as(v).isTrue();
        }
        for (String v : new String[]{"#@€", "123", "++", " "}) assertThat(ok(Regras.COMPETENCIA, v)).as(v).isFalse();
    }

    @Test
    void textoSoComLetrasParaCargosSetoresEOutros() {
        for (String v : new String[]{"", "Técnico de Redes", "Director-Geral", "Banca e Seguros", "Petróleo & Gás", "Eng.º Civil",
                "TI", "RH", "Mãe", "Comércio, Indústria"}) {
            assertThat(ok(Regras.TEXTO_LETRAS, v)).as(v).isTrue();
        }
        for (String v : new String[]{"123", "abc123", "Gestor 2", "#@!", "x", "-TI", "..."}) {
            assertThat(ok(Regras.TEXTO_LETRAS, v)).as(v).isFalse();
        }
    }
}
