package com.insutec.gestao_estagios.relatorios.documento;

import java.util.List;

/** Uma tabela de relatório, igual no PDF e no Excel. */
public record Tabela(List<Coluna> colunas, List<List<Celula>> linhas) {

    /** {@code numerica}: alinhada à direita no PDF e gravada como número no Excel quando possível. */
    public record Coluna(String titulo, boolean numerica) {
    }

    /** {@code destaque}: a vermelho e a 600 (prioridade Alta, valores fora do limite). */
    public record Celula(String texto, boolean destaque) {

        public static Celula de(String texto) {
            return new Celula(texto, false);
        }

        public static Celula alerta(String texto) {
            return new Celula(texto, true);
        }
    }
}
