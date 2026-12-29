package com.insutec.gestao_estagios.instituicao;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.apoio.Fabrica;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.dto.ContactosInstituicao;
import com.insutec.gestao_estagios.instituicao.dto.IdentidadeInstituicao;
import com.insutec.gestao_estagios.instituicao.dto.NomeInstituicao;
import com.insutec.gestao_estagios.instituicao.service.IdentidadeService;
import com.insutec.gestao_estagios.relatorios.documento.FonteIdentidade;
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

/** Os dados da instituição: o admin muda o nome e a sigla; a coordenação os contactos; todos os veem sem sessão. */
@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
@Transactional
class IdentidadeIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_identidade";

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
    @Autowired private IdentidadeService identidade;
    @Autowired private FonteIdentidade fonte;
    @Autowired private ContaService contas;

    private long inst;
    private Authentication coordenacao;
    private Authentication admin;

    @BeforeEach
    void preparar() {
        inst = jdbc.queryForObject("select id from instituicao order by id limit 1", Long.class);
        coordenacao = Fabrica.autenticacao(conta("coord-id@x.ao", inst), "INSTITUICAO");
        admin = Fabrica.autenticacao(conta("admin-id@x.ao", null), "ADMIN");
    }

    private long conta(String email, Long instituicao) {
        return jdbc.queryForObject("""
                insert into usuario (nome_completo, email, hash_senha, conta_ativa, conta_nao_bloqueada,
                                     alteracao_senha_obrigatoria, instituicao_id, criado_em, atualizado_em)
                values ('Pessoa', ?, 'hash', true, true, false, ?, now(), now()) returning id""", Long.class, email, instituicao);
    }

    @Test
    void aIdentidadePublicaTrazONomeASiglaEOsContactos() {
        IdentidadeInstituicao i = identidade.publica();
        assertThat(i.sigla()).isEqualTo("INSUTEC");
        assertThat(i.nome()).isNotBlank();
        assertThat(i.logotipo()).isNull();
    }

    @Test
    void oAdminMudaONomeEASigla_eOResto_doSistemaContinuaAEncontrarAInstituicao() {
        IdentidadeInstituicao i = identidade.mudarNome(new NomeInstituicao("  Instituto Superior de Teste  ", " ist "));

        assertThat(i.nome()).isEqualTo("Instituto Superior de Teste");
        assertThat(i.sigla()).isEqualTo("IST");
        assertThat(identidade.publica().sigla()).isEqualTo("IST");
        // Quem não tem instituição na conta (o admin) continua a dar com ela, sem depender da sigla.
        assertThat(contas.instituicaoDoAutor(admin).getId()).isEqualTo(inst);
        assertThat(fonte.atual().nomeCompleto()).isEqualTo("Instituto Superior de Teste — IST");
    }

    @Test
    void aCoordenacaoGuardaOsContactos_eVazioApaga() {
        IdentidadeInstituicao i = identidade.guardarContactos(
                new ContactosInstituicao(" estagios@insutec.ao ", "923456789", "  Rua da Missão, Luanda "), coordenacao);

        assertThat(i.email()).isEqualTo("estagios@insutec.ao");
        assertThat(i.telefone()).isEqualTo("+244 923 456 789");
        assertThat(i.morada()).isEqualTo("Rua da Missão, Luanda");
        assertThat(fonte.atual().contactos()).isEqualTo("estagios@insutec.ao · +244 923 456 789 · Rua da Missão, Luanda");

        IdentidadeInstituicao vazio = identidade.guardarContactos(new ContactosInstituicao("", " ", null), coordenacao);
        assertThat(vazio.email()).isNull();
        assertThat(vazio.telefone()).isNull();
        assertThat(vazio.morada()).isNull();
        assertThat(fonte.atual().contactos()).isEmpty();
    }
}
