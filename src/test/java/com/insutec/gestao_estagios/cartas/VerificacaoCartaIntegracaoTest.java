package com.insutec.gestao_estagios.cartas;

import tools.jackson.databind.ObjectMapper;
import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.cartas.controller.VerificacaoCartaController;
import com.insutec.gestao_estagios.cartas.dto.VerificacaoCartaResponse;
import com.insutec.gestao_estagios.cartas.service.CoordenadorCursoService;
import com.insutec.gestao_estagios.cartas.service.EmissaoCartaService;
import com.insutec.gestao_estagios.cartas.service.PedidoCartaService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class VerificacaoCartaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_verificacao_carta";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private PedidoCartaService pedidos;
    @Autowired private EmissaoCartaService emissao;
    @Autowired private CoordenadorCursoService coordenadores;
    @Autowired private VerificacaoCartaController verificacao;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;

    private DadosCartas d;
    private long id;
    private String codigo;

    @BeforeEach
    void preparar() {
        d = new DadosCartas(jdbc, coordenadores);
        SecurityContextHolder.getContext().setAuthentication(d.coord);
        id = d.paraAssinar(pedidos, "UNITEL S.A.");
        emissao.assinar(id, d.coord);
        codigo = jdbc.queryForObject("select codigo from pedido_carta where id = ?", String.class, id);
        SecurityContextHolder.clearContext();
    }

    @Test
    void verificaSemLogin() {
        VerificacaoCartaResponse r = verificacao.verificar(codigo);
        assertThat(r.estado()).isEqualTo("VALIDA");
        assertThat(r.entidade()).isEqualTo("UNITEL S.A.");
        assertThat(r.destinatario()).isEqualTo("Departamento de Tecnologias da Informação");
        assertThat(r.estudante()).isEqualTo("Ana Lemos");
        assertThat(r.curso()).isEqualTo("Engenharia Informática");
        assertThat(r.signatario().nome()).isEqualTo("Rui Neto");
        assertThat(r.signatario().titulo()).isEqualTo("MSc.");
        assertThat(r.signatario().cargo()).isEqualTo("Coordenador dos Cursos das Engenharias");
        assertThat(r.numero()).startsWith("CE-");
    }

    @Test
    void soDadosMinimos() throws Exception {
        String texto = json.writeValueAsString(verificacao.verificar(codigo));
        assertThat(texto).doesNotContain("@").doesNotContain("Luís Almeida").doesNotContain("2022" + d.estudante);
    }

    @Test
    void anulada() {
        SecurityContextHolder.getContext().setAuthentication(d.coordenacao);
        emissao.anular(id, "Destinatário errado.", d.coordenacao);
        assertThat(verificacao.verificar(codigo).estado()).isEqualTo("ANULADA");
    }

    @Test
    void expirada() {
        jdbc.update("update pedido_carta set valida_ate = '2020-01-01' where id = ?", id);
        assertThat(verificacao.verificar(codigo).estado()).isEqualTo("EXPIRADA");
    }

    @Test
    void codigoNormalizado() {
        assertThat(verificacao.verificar(codigo.toLowerCase().replace("-", "")).numero()).startsWith("CE-");
        assertThat(verificacao.verificar(" " + codigo.toLowerCase() + " ").estado()).isEqualTo("VALIDA");
    }

    @Test
    void inexistente404() {
        assertThatThrownBy(() -> verificacao.verificar("AAAA-BBBB-CCCC")).isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Carta não encontrada.");
    }
}
