package com.insutec.gestao_estagios.instituicao;

import com.insutec.gestao_estagios.instituicao.dto.DefinicoesInstituicao;
import com.insutec.gestao_estagios.instituicao.service.DefinicoesService;
import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.apoio.Fabrica;
import jakarta.validation.Validation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/** O limite de estagiários por orientador fica na instituição do autor. */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
class DefinicoesIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_definicoes";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private DefinicoesService definicoes;

    private Authentication coordenacao;

    @BeforeEach
    void preparar() {
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        long u = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values ('Coord', 'coord-def@x.ao', 'hash', true, true, false, ?, now(), now()) returning id""", Long.class, inst);
        coordenacao = Fabrica.autenticacao(u, "INSTITUICAO");
    }

    @Test
    void guardaELeOLimite() {
        assertThat(definicoes.ler(coordenacao).limiteEstagiariosOrientador()).isNull();
        definicoes.guardar(new DefinicoesInstituicao(15), coordenacao);
        assertThat(definicoes.ler(coordenacao).limiteEstagiariosOrientador()).isEqualTo(15);
        definicoes.guardar(new DefinicoesInstituicao(null), coordenacao);
        assertThat(definicoes.ler(coordenacao).limiteEstagiariosOrientador()).isNull();
    }

    @Test
    void limiteForaDe1a99_invalido() {
        try (var fabrica = Validation.buildDefaultValidatorFactory()) {
            var v = fabrica.getValidator();
            assertThat(v.validate(new DefinicoesInstituicao(0))).isNotEmpty();
            assertThat(v.validate(new DefinicoesInstituicao(100))).isNotEmpty();
            assertThat(v.validate(new DefinicoesInstituicao(15))).isEmpty();
            assertThat(v.validate(new DefinicoesInstituicao(null))).isEmpty();
        }
    }
}
