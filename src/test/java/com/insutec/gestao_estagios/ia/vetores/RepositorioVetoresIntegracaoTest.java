package com.insutec.gestao_estagios.ia.vetores;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.ia.IaProperties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** A fila dos vetores e o uso do vetor anterior enquanto o novo é calculado (perfil do estudante mais rápido). */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class RepositorioVetoresIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_vetores_fila";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private RepositorioVetores vetores;
    @Autowired private IaProperties propriedades;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate transacao;

    @BeforeEach
    void limpar() {
        jdbc.update("delete from vetor_ia");
    }

    private static String vetor(float valor) {
        float[] v = new float[ProcessadorVetores.DIMENSAO];
        Arrays.fill(v, valor);
        v[0] = 1;
        return Arrays.toString(v).replace(" ", "");
    }

    private void linha(String tipo, long id, String estado, String vetor, String modelo, String haQuanto) {
        jdbc.update("""
                insert into vetor_ia (tipo, entidade_id, vetor, estado, modelo, tentativas, atualizado_em)
                values (?, ?, cast(? as vector), ?, ?, 0, now() - cast(? as interval))
                """, tipo, id, vetor, estado, modelo, haQuanto);
    }

    @Test
    void oPerfilDoEstudantePassaAFrenteDasVagas() {
        linha("VAGA", 1, "PENDENTE", null, null, "10 minutes");
        linha("VAGA_AREA", 1, "PENDENTE", null, null, "10 minutes");
        linha("CURSO", 2, "PENDENTE", null, null, "9 minutes");
        linha("INTERESSES", 5, "PENDENTE", null, null, "1 minute");
        linha("ESTUDANTE", 5, "PENDENTE", null, null, "5 seconds");

        List<String> ordem = transacao.execute(s -> vetores.reservarPendentes(3)).stream()
                .map(l -> l.tipo() + ":" + l.entidadeId()).toList();

        assertThat(ordem).containsExactly("INTERESSES:5", "ESTUDANTE:5", "VAGA:1");
    }

    @Test
    void oVetorAnteriorContaEnquantoONovoECalculado() {
        String modelo = propriedades.getModelo();
        linha("ESTUDANTE", 5, "PENDENTE", vetor(0.5f), modelo, "5 seconds");
        linha("VAGA", 7, "ATUALIZADO", vetor(0.5f), modelo, "1 day");

        assertThat(vetores.semelhanca(TipoVetor.ESTUDANTE, 5, TipoVetor.VAGA, 7)).isPresent();
        assertThat(vetores.semelhancasEstudanteVagas(5, List.of(7L))).containsKey(7L);
        assertThat(vetores.temVetorDoModelo(TipoVetor.ESTUDANTE, 5)).isTrue();
    }

    @Test
    void umVetorDeOutroModeloOuSemVetorNaoConta() {
        linha("ESTUDANTE", 5, "PENDENTE", vetor(0.5f), "outro-modelo", "5 seconds");
        linha("ESTUDANTE", 6, "PENDENTE", null, null, "5 seconds");
        linha("VAGA", 7, "ATUALIZADO", vetor(0.5f), propriedades.getModelo(), "1 day");

        assertThat(vetores.semelhanca(TipoVetor.ESTUDANTE, 5, TipoVetor.VAGA, 7)).isEmpty();
        assertThat(vetores.temVetorDoModelo(TipoVetor.ESTUDANTE, 5)).isFalse();
        assertThat(vetores.temVetorDoModelo(TipoVetor.ESTUDANTE, 6)).isFalse();
    }

    @Test
    void perfilPorAtualizarSoComUmaAlteracaoRecente() {
        linha("ESTUDANTE", 5, "PENDENTE", null, null, "5 seconds");
        linha("INTERESSES", 6, "PENDENTE", null, null, "30 seconds");
        linha("ESTUDANTE", 7, "ATUALIZADO", vetor(0.5f), propriedades.getModelo(), "5 seconds");
        linha("ESTUDANTE", 8, "PENDENTE", null, null, "10 minutes");

        String porAtualizar = List.of(5L, 6L, 7L, 8L).stream().filter(vetores::perfilPorAtualizar)
                .map(String::valueOf).collect(Collectors.joining(","));
        assertThat(porAtualizar).isEqualTo("5,6");
    }
}
