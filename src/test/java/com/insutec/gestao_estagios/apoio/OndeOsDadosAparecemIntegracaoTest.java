package com.insutec.gestao_estagios.apoio;

import com.insutec.gestao_estagios.candidaturas.service.ConsultaCandidaturaService;
import com.insutec.gestao_estagios.estagios.DadosPlano;
import com.insutec.gestao_estagios.estagios.service.ConsultaEstagioService;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.vagas.service.VagaService;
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

import static com.insutec.gestao_estagios.apoio.Fabrica.autenticacao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Os contactos aparecem onde são precisos, e os dados sensíveis só a quem pode (spec 2026-11-21). */
@SpringBootTest
@Transactional
class OndeOsDadosAparecemIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_onde_dados";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
        registo.add("app.bootstrap-admin.nome", () -> "");
        registo.add("app.bootstrap-admin.email", () -> "");
        registo.add("app.bootstrap-admin.senha", () -> "");
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private jakarta.persistence.EntityManager em;
    @Autowired private VagaService vagas;
    @Autowired private ConsultaEstagioService estagios;
    @Autowired private ConsultaCandidaturaService candidaturas;
    @Autowired private tools.jackson.databind.ObjectMapper json;

    private DadosPlano dados;

    @BeforeEach
    void preparar() {
        dados = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");
        jdbc.update("update usuario set telefone = '+244 923 000 001' where id = ?", dados.estudante);
        jdbc.update("update usuario set telefone = '+244 923 000 002' where id = ?", dados.supervisor);
        jdbc.update("update usuario set telefone = '+244 923 000 003' where id = ?", dados.orientador);
        jdbc.update("""
                update estudante set numero_bi = '000000000LA000', turma = 'EISI 4.º A', turno = 'POS_LABORAL',
                       emergencia_nome = 'Rosa Silva', emergencia_parentesco = 'Mãe', emergencia_telefone = '+244 923 000 009'
                where usuario_id = ?""", dados.estudante);
    }

    private void estado(String estado) {
        em.flush();
        jdbc.update("update estagio set estado = ? where id = ?", estado, dados.estagio);
        em.clear();
    }

    @Test
    void vagaPublicaMostraOWebsiteDaEmpresaQuandoExiste() throws Exception {
        long vaga = jdbc.queryForObject("select vaga_id from estagio where id = ?", Long.class, dados.estagio);
        jdbc.update("update vaga set estado = 'PUBLICADA', data_publicacao = now() where id = ?", vaga);

        assertThat(json.writeValueAsString(vagas.obterVagaPublicada(vaga))).doesNotContain("websiteEmpresa");

        jdbc.update("update empresa set website = 'https://tech.ao' where id = ?", dados.empresaId);
        em.clear();
        assertThat(vagas.obterVagaPublicada(vaga).websiteEmpresa()).isEqualTo("https://tech.ao");
    }

    @Test
    void quemParticipaVeOsTelefonesEAEmergenciaDuranteOEstagio() {
        for (Authentication quem : new Authentication[]{dados.comoSupervisor(), dados.comoEmpresa(), dados.comoOrientador()}) {
            var c = estagios.detalhe(dados.estagio, quem).contactos();
            assertThat(c.estudante()).isEqualTo("+244 923 000 001");
            assertThat(c.supervisor()).isEqualTo("+244 923 000 002");
            assertThat(c.orientador()).isEqualTo("+244 923 000 003");
            assertThat(c.emergencia().nome()).isEqualTo("Rosa Silva");
            assertThat(c.emergencia().parentesco()).isEqualTo("Mãe");
            assertThat(c.emergencia().telefone()).isEqualTo("+244 923 000 009");
        }
        assertThat(estagios.detalhe(dados.estagio, dados.comoEstudante()).contactos().emergencia()).isNotNull();
    }

    @Test
    void depoisDeConcluidoSoOProprioEACoordenacaoVeemAEmergencia() {
        estado("CONCLUIDO");

        assertThat(estagios.detalhe(dados.estagio, dados.comoSupervisor()).contactos().emergencia()).isNull();
        assertThat(estagios.detalhe(dados.estagio, dados.comoEmpresa()).contactos().emergencia()).isNull();
        assertThat(estagios.detalhe(dados.estagio, dados.comoEstudante()).contactos().emergencia()).isNotNull();
        long inst = jdbc.queryForObject("select id from instituicao where sigla = 'INSUTEC'", Long.class);
        Authentication coordenacao = autenticacao(dados.usuario("Coordenação", inst), "INSTITUICAO");
        assertThat(estagios.detalhe(dados.estagio, coordenacao).contactos().emergencia()).isNotNull();
    }

    @Test
    void supervisorDeOutroEstagioNaoVe() {
        DadosPlano outro = new DadosPlano(jdbc).criar("EM_CURSO", "2027-02-01", "2027-03-31");

        assertThatThrownBy(() -> estagios.detalhe(dados.estagio, outro.comoSupervisor()))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void oBiNuncaChegaAEmpresaSupervisorOuOrientador() throws Exception {
        for (Authentication quem : new Authentication[]{dados.comoSupervisor(), dados.comoEmpresa(), dados.comoOrientador()}) {
            assertThat(json.writeValueAsString(estagios.detalhe(dados.estagio, quem))).doesNotContain("numeroBi")
                    .doesNotContain("000000000LA000");
        }
        long candidatura = jdbc.queryForObject("select candidatura_id from estagio where id = ?", Long.class, dados.estagio);
        assertThat(json.writeValueAsString(candidaturas.candidato(candidatura, dados.comoEmpresa())))
                .doesNotContain("numeroBi").doesNotContain("000000000LA000");
    }

    @Test
    void aEmpresaVeATurmaEOTurnoDoCandidato() {
        long candidatura = jdbc.queryForObject("select candidatura_id from estagio where id = ?", Long.class, dados.estagio);

        var perfil = candidaturas.candidato(candidatura, dados.comoEmpresa());
        assertThat(perfil.turma()).isEqualTo("EISI 4.º A");
        assertThat(perfil.turno()).isEqualTo("POS_LABORAL");
    }
}
