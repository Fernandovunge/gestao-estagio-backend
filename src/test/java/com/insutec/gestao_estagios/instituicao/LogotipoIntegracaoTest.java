package com.insutec.gestao_estagios.instituicao;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.apoio.Fabrica;
import com.insutec.gestao_estagios.cartas.service.CartaConfiguracaoService;
import com.insutec.gestao_estagios.instituicao.controller.LogotipoController;
import com.insutec.gestao_estagios.instituicao.service.LogotipoService;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** O logótipo da instituição: a coordenação carrega-o; aparece no menu, nas páginas públicas, nos PDF e na carta. */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
class LogotipoIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_logotipo";
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};
    static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 5, 6, 7, 8};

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
    @Autowired private EntityManager em;
    @Autowired private LogotipoService logotipo;
    @Autowired private LogotipoController controlador;
    @Autowired private CartaConfiguracaoService carta;

    private long inst;
    private Authentication coordenacao;

    @BeforeEach
    void preparar() {
        inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        long u = jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values ('Coord', 'coord-logo@x.ao', 'hash', true, true, false, ?, now(), now()) returning id""", Long.class, inst);
        coordenacao = Fabrica.autenticacao(u, "INSTITUICAO");
    }

    private static MockMultipartFile ficheiro(String nome, byte[] bytes) {
        return new MockMultipartFile("ficheiro", nome, "application/octet-stream", bytes);
    }

    @Test
    void semLogotipo_aIdentidadeDizQueNaoHaEOPublicoDa404() {
        assertThat(logotipo.identidade().logotipo()).isNull();
        assertThat(controlador.logotipoPublico().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(logotipo.daInstituicao(inst)).isNull();
    }

    @Test
    void aCoordenacaoCarregaUmPng_eFicaVisivelSemLoginNaCartaENosPdf() {
        Long versao = logotipo.guardar(ficheiro("logo.png", PNG), coordenacao).logotipo();

        assertThat(versao).isNotNull();
        assertThat(logotipo.identidade().logotipo()).isEqualTo(versao);
        var resposta = controlador.logotipoPublico();
        assertThat(resposta.getBody()).isEqualTo(PNG);
        assertThat(resposta.getHeaders().getContentType()).hasToString("image/png");
        assertThat(resposta.getHeaders().getCacheControl()).contains("max-age");
        assertThat(carta.imagens(inst)[1]).isEqualTo(PNG);
        assertThat(logotipo.daInstituicaoPrincipal()).isEqualTo(PNG);
    }

    @Test
    void aceitaJpg_eTrocarApagaOAntigo() {
        Long primeiro = logotipo.guardar(ficheiro("logo.png", PNG), coordenacao).logotipo();
        Long segundo = logotipo.guardar(ficheiro("logo.jpg", JPG), coordenacao).logotipo();

        assertThat(segundo).isNotEqualTo(primeiro);
        assertThat(ficheirosCom(primeiro)).isZero();
        var resposta = controlador.logotipoPublico();
        assertThat(resposta.getBody()).isEqualTo(JPG);
        assertThat(resposta.getHeaders().getContentType()).hasToString("image/jpeg");
    }

    @Test
    void recusaOutrosFormatosEFicheirosGrandes() {
        assertThatThrownBy(() -> logotipo.guardar(ficheiro("logo.gif", "GIF89a....".getBytes()), coordenacao))
                .isInstanceOf(RegraNegocioException.class).hasMessage("O logótipo tem de ser uma imagem PNG ou JPG.");
        byte[] grande = new byte[1024 * 1024 + 1];
        System.arraycopy(PNG, 0, grande, 0, PNG.length);
        assertThatThrownBy(() -> logotipo.guardar(ficheiro("logo.png", grande), coordenacao))
                .hasMessageContaining("1 MB");
        assertThat(logotipo.identidade().logotipo()).isNull();
    }

    @Test
    void removerVoltaAoSeloEApagaOFicheiro() {
        Long versao = logotipo.guardar(ficheiro("logo.png", PNG), coordenacao).logotipo();

        assertThat(logotipo.remover(coordenacao).logotipo()).isNull();
        assertThat(logotipo.identidade().logotipo()).isNull();
        assertThat(ficheirosCom(versao)).isZero();
        assertThat(carta.imagens(inst)[1]).isNull();
    }

    /** Quantos ficheiros há com este id, depois de gravar na base o que a sessão tem pendente. */
    private int ficheirosCom(Long id) {
        em.flush();
        return jdbc.queryForObject("select count(*) from ficheiro where id = ?", Integer.class, id);
    }
}
